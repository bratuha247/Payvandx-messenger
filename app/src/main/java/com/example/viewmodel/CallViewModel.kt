package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppPreferencesRepository
import com.example.data.CallSignalingRepository
import com.example.data.TurnConfig
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.rtc.RtcConnectionState
import com.example.rtc.WebRtcManager
import com.example.service.CallForegroundService
import com.example.util.unwrapFirestoreError
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.webrtc.SurfaceViewRenderer

data class ActiveCallUiState(
    val call: CallSession? = null,
    val incomingCall: CallSession? = null,
    val isOutgoing: Boolean = false,
    val durationSeconds: Long = 0L,
    val isUsingTurnRelay: Boolean = false,
    val connectionTimedOut: Boolean = false,
    val errorMessage: String? = null,
)

class CallViewModel(
    private val currentUserId: String,
    private val appContext: Context,
    private val signalingRepo: CallSignalingRepository,
    private val prefsRepo: AppPreferencesRepository,
    val webRtcManager: WebRtcManager,
) : ViewModel() {

    val callHistory: StateFlow<List<CallSession>> = signalingRepo.observeMyCalls()
        .catch { it.unwrapFirestoreError(); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val connectionState: StateFlow<RtcConnectionState> = webRtcManager.connectionState
    val isUsingTurnRelay: StateFlow<Boolean> = webRtcManager.isUsingTurnRelay
    val isMicMuted: StateFlow<Boolean> = webRtcManager.isMicMuted
    val isCameraEnabled: StateFlow<Boolean> = webRtcManager.isCameraEnabled
    val isFrontCamera: StateFlow<Boolean> = webRtcManager.isFrontCamera
    val isSpeakerOn: StateFlow<Boolean> = webRtcManager.isSpeakerOn

    private val _callUiState = MutableStateFlow(ActiveCallUiState())
    val callUiState: StateFlow<ActiveCallUiState> = _callUiState.asStateFlow()

    private var activeCallObserverJob: Job? = null
    private var iceObserverJob: Job? = null
    private var timerJob: Job? = null
    private var connectionWatchdogJob: Job? = null
    private var lastOfferSdp: String? = null
    private var lastAnswerSdp: String? = null
    private val processedIceIds = mutableSetOf<String>()

    init {
        observeIncomingRingingCalls()
        observeRtcConnectionState()
    }

    private fun observeRtcConnectionState() {
        viewModelScope.launch {
            connectionState.collect { state ->
                when (state) {
                    RtcConnectionState.CONNECTED -> {
                        connectionWatchdogJob?.cancel()
                        connectionWatchdogJob = null
                        _callUiState.value = _callUiState.value.copy(
                            connectionTimedOut = false,
                            errorMessage = null
                        )
                    }
                    RtcConnectionState.FAILED -> {
                        connectionWatchdogJob?.cancel()
                        connectionWatchdogJob = null
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun observeIncomingRingingCalls() {
        viewModelScope.launch {
            callHistory.collect { calls ->
                val activeId = _callUiState.value.call?.id
                val incoming = calls.firstOrNull { call ->
                    call.calleeId == currentUserId &&
                        call.status == CallStatus.RINGING.wire &&
                        call.id != activeId
                }
                if (_callUiState.value.call == null) {
                    _callUiState.value = _callUiState.value.copy(incomingCall = incoming)
                }
            }
        }
    }

    fun startOutgoingCall(
        calleeId: String,
        callerName: String,
        calleeName: String,
        callType: CallType,
    ) {
        viewModelScope.launch {
            val turnConfig: TurnConfig = prefsRepo.preferencesFlow.first().turnConfig
            val res = signalingRepo.createCallSession(calleeId, callerName, calleeName, callType)
            val callId = res.getOrElse { err ->
                _callUiState.value = _callUiState.value.copy(errorMessage = err.localizedMessage)
                return@launch
            }
            val participants = listOf(currentUserId, calleeId)
            lastOfferSdp = null
            lastAnswerSdp = null
            processedIceIds.clear()

            webRtcManager.startPeerSession(
                isVideoCall = callType == CallType.VIDEO,
                turnConfig = turnConfig,
                onLocalIceCandidate = { cand ->
                    viewModelScope.launch {
                        signalingRepo.addIceCandidate(
                            callId = callId,
                            participantIds = participants,
                            sdpMid = cand.sdpMid ?: "0",
                            sdpMLineIndex = cand.sdpMLineIndex,
                            candidate = cand.sdp,
                        )
                    }
                }
            )

            CallForegroundService.start(appContext, calleeName, callType == CallType.VIDEO)

            webRtcManager.createOffer(
                isVideoCall = callType == CallType.VIDEO,
                onSuccess = { offerSdp ->
                    lastOfferSdp = offerSdp
                    viewModelScope.launch {
                        signalingRepo.publishOffer(callId, offerSdp)
                    }
                },
                onError = { err ->
                    _callUiState.value = _callUiState.value.copy(errorMessage = err)
                }
            )

            _callUiState.value = ActiveCallUiState(
                call = CallSession(
                    id = callId,
                    callerId = currentUserId,
                    calleeId = calleeId,
                    callerName = callerName,
                    calleeName = calleeName,
                    participantIds = participants,
                    callType = callType.wire,
                    status = CallStatus.RINGING.wire,
                ),
                isOutgoing = true,
                isUsingTurnRelay = webRtcManager.isUsingTurnRelay.value,
            )
            observeActiveCallSession(callId, isCaller = true)
        }
    }

    fun acceptIncomingCall(call: CallSession) {
        viewModelScope.launch {
            val turnConfig = prefsRepo.preferencesFlow.first().turnConfig
            val isVideo = CallType.fromWire(call.callType) == CallType.VIDEO
            lastOfferSdp = null
            lastAnswerSdp = null
            processedIceIds.clear()

            webRtcManager.startPeerSession(
                isVideoCall = isVideo,
                turnConfig = turnConfig,
                onLocalIceCandidate = { cand ->
                    viewModelScope.launch {
                        signalingRepo.addIceCandidate(
                            callId = call.id,
                            participantIds = call.participantIds,
                            sdpMid = cand.sdpMid ?: "0",
                            sdpMLineIndex = cand.sdpMLineIndex,
                            candidate = cand.sdp,
                        )
                    }
                }
            )

            CallForegroundService.start(appContext, call.callerName, isVideo)
            _callUiState.value = ActiveCallUiState(
                call = call,
                incomingCall = null,
                isOutgoing = false,
                isUsingTurnRelay = webRtcManager.isUsingTurnRelay.value,
            )

            val offer = call.offerSdp
            if (!offer.isNullOrBlank()) {
                lastOfferSdp = offer
                webRtcManager.setRemoteOfferAndCreateAnswer(
                    offerSdp = offer,
                    isVideoCall = isVideo,
                    onAnswerCreated = { answerSdp ->
                        lastAnswerSdp = answerSdp
                        viewModelScope.launch {
                            signalingRepo.acceptCallAndPublishAnswer(call.id, answerSdp)
                            startConnectionWatchdog()
                        }
                    },
                    onError = { err ->
                        _callUiState.value = _callUiState.value.copy(errorMessage = err)
                    }
                )
            }
            observeActiveCallSession(call.id, isCaller = false)
        }
    }

    fun rejectIncomingCall(call: CallSession) {
        viewModelScope.launch {
            signalingRepo.updateCallStatus(call.id, CallStatus.REJECTED)
            _callUiState.value = _callUiState.value.copy(incomingCall = null)
        }
    }

    private fun observeActiveCallSession(callId: String, isCaller: Boolean) {
        activeCallObserverJob?.cancel()
        iceObserverJob?.cancel()

        activeCallObserverJob = viewModelScope.launch {
            signalingRepo.observeCall(callId)
                .catch { it.unwrapFirestoreError() }
                .collect { updated ->
                    if (updated == null) return@collect
                    _callUiState.value = _callUiState.value.copy(call = updated)

                    val status = CallStatus.fromWire(updated.status)
                    val isVideo = CallType.fromWire(updated.callType) == CallType.VIDEO

                    // Caller receives initial or ICE-restarted answer
                    if (isCaller && status == CallStatus.ACCEPTED &&
                        !updated.answerSdp.isNullOrBlank() && updated.answerSdp != lastAnswerSdp
                    ) {
                        lastAnswerSdp = updated.answerSdp
                        webRtcManager.setRemoteAnswer(updated.answerSdp) { err ->
                            _callUiState.value = _callUiState.value.copy(errorMessage = err)
                        }
                        startCallTimer()
                        startConnectionWatchdog()
                    }

                    // Callee receives initial (if delayed) or ICE-restarted offer
                    if (!isCaller && status != CallStatus.ENDED && status != CallStatus.REJECTED &&
                        !updated.offerSdp.isNullOrBlank() && updated.offerSdp != lastOfferSdp
                    ) {
                        lastOfferSdp = updated.offerSdp
                        webRtcManager.setRemoteOfferAndCreateAnswer(
                            offerSdp = updated.offerSdp,
                            isVideoCall = isVideo,
                            onAnswerCreated = { answerSdp ->
                                lastAnswerSdp = answerSdp
                                viewModelScope.launch {
                                    signalingRepo.acceptCallAndPublishAnswer(updated.id, answerSdp)
                                    startConnectionWatchdog()
                                }
                            },
                            onError = { err ->
                                _callUiState.value = _callUiState.value.copy(errorMessage = err)
                            }
                        )
                    }

                    if (!isCaller && status == CallStatus.ACCEPTED && timerJob == null) {
                        startCallTimer()
                        startConnectionWatchdog()
                    }
                    if (status == CallStatus.ENDED || status == CallStatus.REJECTED || status == CallStatus.MISSED) {
                        cleanupLocalCall()
                    }
                }
        }

        iceObserverJob = viewModelScope.launch {
            signalingRepo.observeIceCandidates(callId)
                .catch { it.unwrapFirestoreError() }
                .collect { list ->
                    list.forEach { cand ->
                        if (cand.senderId != currentUserId && cand.id !in processedIceIds) {
                            processedIceIds.add(cand.id)
                            webRtcManager.addRemoteIceCandidate(
                                sdpMid = cand.sdpMid,
                                sdpMLineIndex = cand.sdpMLineIndex.toInt(),
                                candidateStr = cand.candidate,
                            )
                        }
                    }
                }
        }
    }

    fun retryConnection() {
        val state = _callUiState.value
        val active = state.call ?: return
        val isVideo = CallType.fromWire(active.callType) == CallType.VIDEO
        _callUiState.value = state.copy(connectionTimedOut = false, errorMessage = null)

        if (state.isOutgoing) {
            webRtcManager.restartIceAndCreateOffer(
                isVideoCall = isVideo,
                onSuccess = { offerSdp ->
                    lastOfferSdp = offerSdp
                    viewModelScope.launch {
                        signalingRepo.publishOffer(active.id, offerSdp)
                        startConnectionWatchdog()
                    }
                },
                onError = { err ->
                    _callUiState.value = _callUiState.value.copy(
                        connectionTimedOut = true,
                        errorMessage = err
                    )
                }
            )
        } else {
            val latestOffer = active.offerSdp
            if (!latestOffer.isNullOrBlank()) {
                webRtcManager.setRemoteOfferAndCreateAnswer(
                    offerSdp = latestOffer,
                    isVideoCall = isVideo,
                    onAnswerCreated = { answerSdp ->
                        lastAnswerSdp = answerSdp
                        viewModelScope.launch {
                            signalingRepo.acceptCallAndPublishAnswer(active.id, answerSdp)
                            startConnectionWatchdog()
                        }
                    },
                    onError = { err ->
                        _callUiState.value = _callUiState.value.copy(
                            connectionTimedOut = true,
                            errorMessage = err
                        )
                    }
                )
            } else {
                startConnectionWatchdog()
            }
        }
    }

    private fun startConnectionWatchdog() {
        connectionWatchdogJob?.cancel()
        if (connectionState.value == RtcConnectionState.CONNECTED) return
        connectionWatchdogJob = viewModelScope.launch {
            delay(ICE_CONNECT_TIMEOUT_MS)
            if (connectionState.value != RtcConnectionState.CONNECTED && _callUiState.value.call != null) {
                _callUiState.value = _callUiState.value.copy(connectionTimedOut = true)
            }
        }
    }

    private fun startCallTimer() {
        if (timerJob != null) return
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                _callUiState.value = _callUiState.value.copy(
                    durationSeconds = _callUiState.value.durationSeconds + 1L
                )
            }
        }
    }

    fun endActiveCall() {
        val active = _callUiState.value.call
        viewModelScope.launch {
            if (active != null && active.status !in listOf(CallStatus.ENDED.wire, CallStatus.REJECTED.wire)) {
                signalingRepo.updateCallStatus(active.id, CallStatus.ENDED)
            }
            cleanupLocalCall()
        }
    }

    private fun cleanupLocalCall() {
        activeCallObserverJob?.cancel()
        iceObserverJob?.cancel()
        timerJob?.cancel()
        timerJob = null
        connectionWatchdogJob?.cancel()
        connectionWatchdogJob = null
        lastOfferSdp = null
        lastAnswerSdp = null
        webRtcManager.endSession()
        CallForegroundService.stop(appContext)
        _callUiState.value = ActiveCallUiState()
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer) = webRtcManager.attachLocalRenderer(renderer)
    fun attachRemoteRenderer(renderer: SurfaceViewRenderer) = webRtcManager.attachRemoteRenderer(renderer)
    fun toggleMute() { webRtcManager.toggleMute() }
    fun toggleCamera() { webRtcManager.toggleCamera() }
    fun switchCamera() { webRtcManager.switchCamera() }
    fun toggleSpeaker() { webRtcManager.toggleSpeaker() }

    override fun onCleared() {
        super.onCleared()
        cleanupLocalCall()
        webRtcManager.releaseAll()
    }

    private companion object {
        const val ICE_CONNECT_TIMEOUT_MS = 20_000L
    }
}
