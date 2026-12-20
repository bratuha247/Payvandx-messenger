package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.CallSession
import com.example.model.CallType
import com.example.rtc.RtcConnectionState
import com.example.ui.components.OnlinePulseAvatar
import com.example.ui.components.PayvandBackdrop
import com.example.ui.components.PayvandGlassCard
import com.example.ui.components.formatCallDuration
import com.example.ui.theme.CallAcceptGreen
import com.example.ui.theme.CallRejectRed
import com.example.ui.theme.CosmicIndigoDark
import com.example.ui.theme.ElectricTeal
import com.example.ui.theme.RoyalIndigo
import com.example.util.LocalStrings
import com.example.viewmodel.ActiveCallUiState
import com.example.viewmodel.CallViewModel
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import kotlin.math.roundToInt

@Composable
fun IncomingCallOverlay(
    call: CallSession,
    onAccept: () -> Unit,
    onReject: () -> Unit,
) {
    val strings = LocalStrings.current
    val isVideo = CallType.fromWire(call.callType) == CallType.VIDEO
    val pulse = rememberInfiniteTransition(label = "ring_pulse")
    val scale by pulse.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "ring_scale"
    )

    PayvandBackdrop {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(28.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(24.dp))
                Text(
                    text = if (isVideo) strings.videoCall else strings.voiceCall,
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricTeal
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = strings.incomingCall,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
            }

            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(164.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(listOf(ElectricTeal.copy(alpha = 0.35f), Color.Transparent))
                        )
                )
                OnlinePulseAvatar(
                    name = call.callerName,
                    photoUrl = null,
                    isOnline = true,
                    size = 112.dp
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = call.callerName,
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(36.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallCircleAction(
                        icon = Icons.Default.CallEnd,
                        label = strings.reject,
                        containerColor = CallRejectRed,
                        onClick = onReject,
                        modifier = Modifier.testTag("reject_call_btn")
                    )
                    CallCircleAction(
                        icon = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                        label = strings.accept,
                        containerColor = CallAcceptGreen,
                        onClick = onAccept,
                        modifier = Modifier.testTag("accept_call_btn")
                    )
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
fun ActiveCallScreen(
    currentUserId: String,
    callVm: CallViewModel,
    callUiState: ActiveCallUiState,
) {
    BackHandler { callVm.endActiveCall() }
    val strings = LocalStrings.current
    val call = callUiState.call ?: return
    val isVideo = CallType.fromWire(call.callType) == CallType.VIDEO
    val peerName = if (call.callerId == currentUserId) call.calleeName else call.callerName

    val connState by callVm.connectionState.collectAsStateWithLifecycle()
    val isMicMuted by callVm.isMicMuted.collectAsStateWithLifecycle()
    val isCamEnabled by callVm.isCameraEnabled.collectAsStateWithLifecycle()
    val isFrontCam by callVm.isFrontCamera.collectAsStateWithLifecycle()
    val isSpeakerOn by callVm.isSpeakerOn.collectAsStateWithLifecycle()

    val hasConnectionFailure = connState == RtcConnectionState.FAILED || callUiState.connectionTimedOut
    val statusText = when {
        connState == RtcConnectionState.CONNECTED -> "${strings.connected} • ${formatCallDuration(callUiState.durationSeconds)}"
        hasConnectionFailure -> strings.callFailedTitle
        connState == RtcConnectionState.RECONNECTING -> strings.reconnecting
        else -> strings.connecting
    }

    var pipOffsetX by remember { mutableFloatStateOf(0f) }
    var pipOffsetY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CosmicIndigoDark)
    ) {
        if (isVideo) {
            // Remote full-screen WebRTC Video Renderer
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).apply {
                        init(callVm.webRtcManager.eglBase.eglBaseContext, null)
                        setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                        setEnableHardwareScaler(true)
                        setMirror(false)
                        callVm.attachRemoteRenderer(this)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Draggable Local PiP Renderer
            if (isCamEnabled) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.5.dp, ElectricTeal),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .safeDrawingPadding()
                        .padding(top = 72.dp, end = 16.dp)
                        .offset { IntOffset(pipOffsetX.roundToInt(), pipOffsetY.roundToInt()) }
                        .size(width = 112.dp, height = 164.dp)
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                pipOffsetX += dragAmount.x
                                pipOffsetY += dragAmount.y
                            }
                        }
                ) {
                    AndroidView(
                        factory = { ctx ->
                            SurfaceViewRenderer(ctx).apply {
                                init(callVm.webRtcManager.eglBase.eglBaseContext, null)
                                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                setZOrderMediaOverlay(true)
                                setMirror(isFrontCam)
                                callVm.attachLocalRenderer(this)
                            }
                        },
                        update = { it.setMirror(isFrontCam) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        } else {
            // Voice call animated backdrop
            PayvandBackdrop {
                val pulse = rememberInfiniteTransition(label = "voice_wave")
                val waveScale by pulse.animateFloat(
                    initialValue = 0.9f,
                    targetValue = 1.18f,
                    animationSpec = infiniteRepeatable(tween(1300), RepeatMode.Reverse),
                    label = "wave"
                )
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .size(200.dp)
                            .graphicsLayer {
                                scaleX = waveScale
                                scaleY = waveScale
                            }
                            .clip(CircleShape)
                            .background(Brush.radialGradient(listOf(RoyalIndigo.copy(alpha = 0.45f), Color.Transparent)))
                    )
                    OnlinePulseAvatar(
                        name = peerName,
                        photoUrl = null,
                        isOnline = connState == RtcConnectionState.CONNECTED,
                        size = 128.dp
                    )
                }
            }
        }

        // Top call header
        PayvandGlassCard(
            cornerRadius = 20.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = peerName,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = when {
                    connState == RtcConnectionState.CONNECTED -> ElectricTeal
                    hasConnectionFailure -> CallRejectRed
                    else -> Color.White.copy(alpha = 0.85f)
                }
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (callUiState.isUsingTurnRelay) "STUN + TURN" else "STUN",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.7f)
            )
        }

        if (hasConnectionFailure) {
            PayvandGlassCard(
                cornerRadius = 24.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
                    .testTag("call_connection_failed_card")
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Icon(
                        imageVector = Icons.Default.WifiOff,
                        contentDescription = strings.callFailedTitle,
                        tint = CallRejectRed,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = strings.callFailedTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (callUiState.isUsingTurnRelay) strings.callFailedTurnHint else strings.callFailedStunHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { callVm.retryConnection() },
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricTeal, contentColor = Color(0xFF0B1026)),
                            modifier = Modifier.weight(1f).testTag("call_retry_btn")
                        ) {
                            Text(strings.retry)
                        }
                        OutlinedButton(
                            onClick = { callVm.endActiveCall() },
                            border = BorderStroke(1.dp, CallRejectRed),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier.weight(1f).testTag("call_fail_end_btn")
                        ) {
                            Text(strings.endCall)
                        }
                    }
                }
            }
        }

        // Bottom glass control dock
        PayvandGlassCard(
            cornerRadius = 28.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
                .padding(16.dp)
                .fillMaxWidth()
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                CallCircleAction(
                    icon = if (isMicMuted) Icons.Default.MicOff else Icons.Default.Mic,
                    label = if (isMicMuted) strings.unmute else strings.mute,
                    containerColor = if (isMicMuted) Color.White.copy(alpha = 0.25f) else RoyalIndigo.copy(alpha = 0.65f),
                    onClick = { callVm.toggleMute() },
                    modifier = Modifier.testTag("call_mute_btn")
                )
                if (isVideo) {
                    CallCircleAction(
                        icon = if (isCamEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                        label = strings.cameraOff,
                        containerColor = if (!isCamEnabled) Color.White.copy(alpha = 0.25f) else RoyalIndigo.copy(alpha = 0.65f),
                        onClick = { callVm.toggleCamera() },
                        modifier = Modifier.testTag("call_camera_toggle_btn")
                    )
                    CallCircleAction(
                        icon = Icons.Default.Cameraswitch,
                        label = strings.flipCamera,
                        containerColor = RoyalIndigo.copy(alpha = 0.65f),
                        onClick = { callVm.switchCamera() },
                        modifier = Modifier.testTag("call_flip_cam_btn")
                    )
                }
                CallCircleAction(
                    icon = if (isSpeakerOn) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                    label = strings.speaker,
                    containerColor = if (isSpeakerOn) ElectricTeal.copy(alpha = 0.75f) else RoyalIndigo.copy(alpha = 0.65f),
                    onClick = { callVm.toggleSpeaker() },
                    modifier = Modifier.testTag("call_speaker_btn")
                )
                CallCircleAction(
                    icon = Icons.Default.CallEnd,
                    label = strings.endCall,
                    containerColor = CallRejectRed,
                    onClick = { callVm.endActiveCall() },
                    modifier = Modifier.testTag("call_end_btn")
                )
            }
        }
    }
}

@Composable
private fun CallCircleAction(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = containerColor,
            modifier = modifier.size(54.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(26.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 1
        )
    }
}
