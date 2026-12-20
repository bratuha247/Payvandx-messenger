package com.example.rtc

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.util.Log
import com.example.data.TurnConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule

enum class RtcConnectionState {
    IDLE,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    DISCONNECTED,
    FAILED
}

class WebRtcManager(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    val eglBase: EglBase = EglBase.create()
    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null

    private var localRenderer: SurfaceViewRenderer? = null
    private var remoteRenderer: SurfaceViewRenderer? = null
    private var remoteVideoTrack: VideoTrack? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private val _connectionState = MutableStateFlow(RtcConnectionState.IDLE)
    val connectionState: StateFlow<RtcConnectionState> = _connectionState.asStateFlow()

    private val _isMicMuted = MutableStateFlow(false)
    val isMicMuted: StateFlow<Boolean> = _isMicMuted.asStateFlow()

    private val _isCameraEnabled = MutableStateFlow(true)
    val isCameraEnabled: StateFlow<Boolean> = _isCameraEnabled.asStateFlow()

    private val _isFrontCamera = MutableStateFlow(true)
    val isFrontCamera: StateFlow<Boolean> = _isFrontCamera.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(false)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    private val pendingRemoteIce = mutableListOf<IceCandidate>()
    private val iceLock = Any()
    @Volatile
    private var hasRemoteSdp = false

    private val _isUsingTurnRelay = MutableStateFlow(false)
    val isUsingTurnRelay: StateFlow<Boolean> = _isUsingTurnRelay.asStateFlow()

    fun initializeFactory() {
        if (factory != null) return
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(appContext)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
        )
        audioDeviceModule = JavaAudioDeviceModule.builder(appContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()

        val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)

        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioDeviceModule)
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
    }

    fun startPeerSession(
        isVideoCall: Boolean,
        turnConfig: TurnConfig = TurnConfig(),
        onLocalIceCandidate: (IceCandidate) -> Unit,
    ) {
        initializeFactory()
        val f = factory ?: return
        synchronized(iceLock) {
            hasRemoteSdp = false
            pendingRemoteIce.clear()
        }
        _connectionState.value = RtcConnectionState.CONNECTING
        _isMicMuted.value = false
        _isCameraEnabled.value = isVideoCall
        _isFrontCamera.value = true
        setSpeakerphone(isVideoCall)
        configureAudioFocus(true)

        val iceServers = DEFAULT_STUN_SERVERS.map { stunUrl ->
            PeerConnection.IceServer.builder(stunUrl).createIceServer()
        }.toMutableList()

        var turnAdded = false
        if (turnConfig.isConfigured) {
            try {
                val turnBuilder = PeerConnection.IceServer.builder(turnConfig.url.trim())
                if (turnConfig.username.isNotBlank()) turnBuilder.setUsername(turnConfig.username.trim())
                if (turnConfig.credential.isNotBlank()) turnBuilder.setPassword(turnConfig.credential.trim())
                iceServers.add(turnBuilder.createIceServer())
                turnAdded = true
            } catch (e: Exception) {
                Log.w(TAG, "Ignoring invalid optional TURN config; continuing with Google STUN only", e)
            }
        }
        _isUsingTurnRelay.value = turnAdded

        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            iceTransportsType = PeerConnection.IceTransportsType.ALL
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        peerConnection = f.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                Log.d(TAG, "ICE state: $newState (turn=$turnAdded)")
                _connectionState.value = when (newState) {
                    PeerConnection.IceConnectionState.CHECKING -> RtcConnectionState.CONNECTING
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> RtcConnectionState.CONNECTED
                    PeerConnection.IceConnectionState.DISCONNECTED -> RtcConnectionState.RECONNECTING
                    PeerConnection.IceConnectionState.FAILED -> RtcConnectionState.FAILED
                    PeerConnection.IceConnectionState.CLOSED -> RtcConnectionState.DISCONNECTED
                    else -> _connectionState.value
                }
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                Log.d(TAG, "PeerConnection state: $newState")
                when (newState) {
                    PeerConnection.PeerConnectionState.CONNECTING -> {
                        if (_connectionState.value != RtcConnectionState.CONNECTED) {
                            _connectionState.value = RtcConnectionState.CONNECTING
                        }
                    }
                    PeerConnection.PeerConnectionState.CONNECTED -> _connectionState.value = RtcConnectionState.CONNECTED
                    PeerConnection.PeerConnectionState.DISCONNECTED -> _connectionState.value = RtcConnectionState.RECONNECTING
                    PeerConnection.PeerConnectionState.FAILED -> _connectionState.value = RtcConnectionState.FAILED
                    PeerConnection.PeerConnectionState.CLOSED -> _connectionState.value = RtcConnectionState.DISCONNECTED
                    else -> Unit
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {}

            override fun onIceCandidate(candidate: IceCandidate?) {
                candidate?.let(onLocalIceCandidate)
            }

            override fun onIceCandidateError(event: org.webrtc.IceCandidateErrorEvent?) {
                if (event != null) {
                    Log.w(TAG, "ICE candidate error (${event.errorCode}): ${event.errorText} @ ${event.url}")
                }
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(channel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack) {
                    remoteVideoTrack = track
                    remoteRenderer?.let { renderer ->
                        track.addSink(renderer)
                    }
                }
            }

            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    remoteVideoTrack = track
                    remoteRenderer?.let { renderer ->
                        track.addSink(renderer)
                    }
                }
            }
        })

        // Local Audio
        audioSource = f.createAudioSource(MediaConstraints())
        localAudioTrack = f.createAudioTrack("ARDAMSa0", audioSource).apply {
            setEnabled(true)
        }
        peerConnection?.addTrack(localAudioTrack, listOf("payvandx_stream"))

        // Local Video (if video call)
        if (isVideoCall) {
            startLocalVideo(f)
        }
    }

    private fun startLocalVideo(f: PeerConnectionFactory) {
        val enumerator = Camera2Enumerator(appContext)
        val deviceNames = enumerator.deviceNames
        val cameraName = deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: deviceNames.firstOrNull()
        if (cameraName == null) {
            Log.w(TAG, "No camera found on device")
            return
        }
        videoCapturer = enumerator.createCapturer(cameraName, null)
        surfaceTextureHelper = SurfaceTextureHelper.create("PayvandCapture", eglBase.eglBaseContext)
        videoSource = f.createVideoSource(videoCapturer?.isScreencast == true)
        videoCapturer?.initialize(surfaceTextureHelper, appContext, videoSource?.capturerObserver)
        try {
            videoCapturer?.startCapture(720, 1280, 30)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start camera capture", e)
        }
        localVideoTrack = f.createVideoTrack("ARDAMSv0", videoSource).apply {
            setEnabled(true)
        }
        localRenderer?.let { localVideoTrack?.addSink(it) }
        peerConnection?.addTrack(localVideoTrack, listOf("payvandx_stream"))
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer) {
        if (localRenderer === renderer) return
        localRenderer = renderer
        localVideoTrack?.addSink(renderer)
    }

    fun attachRemoteRenderer(renderer: SurfaceViewRenderer) {
        if (remoteRenderer === renderer) return
        remoteRenderer = renderer
        remoteVideoTrack?.addSink(renderer)
    }

    fun createOffer(isVideoCall: Boolean, onSuccess: (String) -> Unit, onError: (String) -> Unit) {
        createOfferInternal(isVideoCall = isVideoCall, iceRestart = false, onSuccess = onSuccess, onError = onError)
    }

    fun restartIceAndCreateOffer(isVideoCall: Boolean, onSuccess: (String) -> Unit, onError: (String) -> Unit) {
        val pc = peerConnection ?: return onError("PeerConnection not initialized")
        _connectionState.value = RtcConnectionState.RECONNECTING
        pc.restartIce()
        createOfferInternal(isVideoCall = isVideoCall, iceRestart = true, onSuccess = onSuccess, onError = onError)
    }

    private fun createOfferInternal(
        isVideoCall: Boolean,
        iceRestart: Boolean,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        val pc = peerConnection ?: return onError("PeerConnection not initialized")
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCall) "true" else "false"))
            if (iceRestart) {
                mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
            }
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                if (sdp == null) {
                    onError("Null SDP offer")
                    return
                }
                pc.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() = onSuccess(sdp.description)
                    override fun onSetFailure(err: String?) = onError(err ?: "Failed to set local SDP")
                }, sdp)
            }

            override fun onCreateFailure(err: String?) = onError(err ?: "Failed to create offer")
        }, constraints)
    }

    fun setRemoteOfferAndCreateAnswer(
        offerSdp: String,
        isVideoCall: Boolean,
        onAnswerCreated: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val pc = peerConnection ?: return onError("PeerConnection not initialized")
        val remoteSdp = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                hasRemoteSdp = true
                flushPendingIceCandidates()
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCall) "true" else "false"))
                }
                pc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(answer: SessionDescription?) {
                        if (answer == null) {
                            onError("Null answer SDP")
                            return
                        }
                        pc.setLocalDescription(object : SimpleSdpObserver() {
                            override fun onSetSuccess() = onAnswerCreated(answer.description)
                            override fun onSetFailure(err: String?) = onError(err ?: "Failed to set local answer")
                        }, answer)
                    }

                    override fun onCreateFailure(err: String?) = onError(err ?: "Failed to create answer")
                }, constraints)
            }

            override fun onSetFailure(err: String?) = onError(err ?: "Failed to set remote offer")
        }, remoteSdp)
    }

    fun setRemoteAnswer(answerSdp: String, onError: (String) -> Unit = {}) {
        val pc = peerConnection ?: return
        val remoteSdp = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                hasRemoteSdp = true
                flushPendingIceCandidates()
            }

            override fun onSetFailure(err: String?) = onError(err ?: "Failed to set remote answer")
        }, remoteSdp)
    }

    fun addRemoteIceCandidate(sdpMid: String, sdpMLineIndex: Int, candidateStr: String) {
        val candidate = IceCandidate(sdpMid, sdpMLineIndex, candidateStr)
        synchronized(iceLock) {
            if (!hasRemoteSdp || peerConnection == null) {
                pendingRemoteIce.add(candidate)
            } else {
                peerConnection?.addIceCandidate(candidate)
            }
        }
    }

    private fun flushPendingIceCandidates() {
        val toAdd: List<IceCandidate>
        val pc = peerConnection ?: return
        synchronized(iceLock) {
            toAdd = pendingRemoteIce.toList()
            pendingRemoteIce.clear()
        }
        toAdd.forEach { pc.addIceCandidate(it) }
    }

    fun toggleMute(): Boolean {
        val next = !_isMicMuted.value
        _isMicMuted.value = next
        localAudioTrack?.setEnabled(!next)
        return next
    }

    fun toggleCamera(): Boolean {
        val next = !_isCameraEnabled.value
        _isCameraEnabled.value = next
        localVideoTrack?.setEnabled(next)
        return next
    }

    fun switchCamera() {
        videoCapturer?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFront: Boolean) {
                _isFrontCamera.value = isFront
                localRenderer?.setMirror(isFront)
            }

            override fun onCameraSwitchError(errorDescription: String?) {
                Log.w(TAG, "Camera switch error: $errorDescription")
            }
        })
    }

    fun toggleSpeaker(): Boolean {
        val next = !_isSpeakerOn.value
        setSpeakerphone(next)
        return next
    }

    @Suppress("DEPRECATION")
    private fun setSpeakerphone(enabled: Boolean) {
        _isSpeakerOn.value = enabled
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val targetType = if (enabled) AudioDeviceInfo.TYPE_BUILTIN_SPEAKER else AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
            val device = audioManager.availableCommunicationDevices.firstOrNull { it.type == targetType }
            if (device != null) {
                audioManager.setCommunicationDevice(device)
            } else {
                audioManager.isSpeakerphoneOn = enabled
            }
        } else {
            audioManager.isSpeakerphoneOn = enabled
        }
    }

    @Suppress("DEPRECATION")
    private fun configureAudioFocus(acquire: Boolean) {
        if (acquire) {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .build()
                audioFocusRequest = req
                audioManager.requestAudioFocus(req)
            }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                audioManager.isSpeakerphoneOn = false
            }
            audioManager.mode = AudioManager.MODE_NORMAL
        }
    }

    fun endSession() {
        configureAudioFocus(false)
        try {
            localRenderer?.let { localVideoTrack?.removeSink(it) }
            remoteRenderer?.let { remoteVideoTrack?.removeSink(it) }
        } catch (_: Exception) {
        }
        localRenderer = null
        remoteRenderer = null
        remoteVideoTrack = null

        try {
            videoCapturer?.stopCapture()
        } catch (_: Exception) {
        }
        videoCapturer?.dispose()
        videoCapturer = null

        localVideoTrack?.dispose()
        localVideoTrack = null
        videoSource?.dispose()
        videoSource = null

        surfaceTextureHelper?.dispose()
        surfaceTextureHelper = null

        localAudioTrack?.dispose()
        localAudioTrack = null
        audioSource?.dispose()
        audioSource = null

        peerConnection?.close()
        peerConnection?.dispose()
        peerConnection = null

        synchronized(iceLock) {
            pendingRemoteIce.clear()
            hasRemoteSdp = false
        }
        _isUsingTurnRelay.value = false
        _connectionState.value = RtcConnectionState.IDLE
    }

    fun releaseAll() {
        endSession()
        audioDeviceModule?.release()
        audioDeviceModule = null
        factory?.dispose()
        factory = null
        eglBase.release()
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(err: String?) {}
        override fun onSetFailure(err: String?) {}
    }

    companion object {
        const val TAG = "PayvandWebRTC"
        const val PRIMARY_STUN_SERVER = "stun:stun.l.google.com:19302"
        val DEFAULT_STUN_SERVERS = listOf(
            PRIMARY_STUN_SERVER,
            "stun:stun1.l.google.com:19302",
            "stun:stun2.l.google.com:19302",
        )
    }
}
