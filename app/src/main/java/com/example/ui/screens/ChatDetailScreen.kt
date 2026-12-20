package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Forward
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.media.VoiceAudioManager
import com.example.model.ChatMessage
import com.example.model.Group
import com.example.model.MessageType
import com.example.model.UserPublic
import com.example.ui.components.OnlinePulseAvatar
import com.example.ui.components.PayvandBackdrop
import com.example.ui.components.formatCallDuration
import com.example.ui.components.formatTimeShort
import com.example.ui.theme.ElectricTeal
import com.example.ui.theme.LocalPayvandColors
import com.example.ui.theme.RoyalIndigo
import com.example.util.LocalStrings
import com.example.util.UiState
import com.example.viewmodel.MessengerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    currentUserId: String,
    messengerVm: MessengerViewModel,
    onBack: () -> Unit,
    onOpenCamera: () -> Unit,
    pendingCameraUri: Uri?,
    onClearPendingCameraUri: () -> Unit,
    onStartVoiceCall: (UserPublic) -> Unit,
    onStartVideoCall: (UserPublic) -> Unit,
) {
    BackHandler { onBack() }
    val strings = LocalStrings.current
    val colors = LocalPayvandColors.current
    val context = LocalContext.current

    val conversation by messengerVm.activeConversation.collectAsStateWithLifecycle()
    val messages by messengerVm.activeMessages.collectAsStateWithLifecycle()
    val userCache by messengerVm.userCache.collectAsStateWithLifecycle()
    val groups by messengerVm.groupsState.collectAsStateWithLifecycle()
    val convsState by messengerVm.conversationsState.collectAsStateWithLifecycle()
    val allUsers by messengerVm.searchResults.collectAsStateWithLifecycle()

    val voiceManager = remember { VoiceAudioManager(context) }
    val playingMsgId by voiceManager.playingMessageId.collectAsStateWithLifecycle()
    DisposableEffect(Unit) {
        onDispose {
            voiceManager.stopPlayback()
            voiceManager.cancelRecording()
        }
    }

    LaunchedEffect(pendingCameraUri) {
        if (pendingCameraUri != null) {
            messengerVm.sendAttachment(MessageType.IMAGE, pendingCameraUri, "camera_${System.currentTimeMillis()}.jpg")
            onClearPendingCameraUri()
        }
    }

    var textInput by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedMenuMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showEmojiBar by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var showGroupInfo by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                val mime = context.contentResolver.getType(uri).orEmpty()
                val msgType = if (mime.startsWith("video")) MessageType.VIDEO else MessageType.IMAGE
                val name = if (msgType == MessageType.VIDEO) "video_${System.currentTimeMillis()}.mp4" else "photo_${System.currentTimeMillis()}.jpg"
                messengerVm.sendAttachment(msgType, uri, name)
            }
        }
    )

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                messengerVm.sendAttachment(MessageType.DOCUMENT, uri, "doc_${System.currentTimeMillis()}.pdf")
            }
        }
    )

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                voiceManager.startRecording()
                isRecordingVoice = true
            }
        }
    )

    val conv = conversation
    val isGroup = conv?.type == "group"
    val otherId = conv?.participantIds?.firstOrNull { it != currentUserId }
    val peer = otherId?.let { userCache[it] }
    val activeGroup: Group? = if (isGroup) groups.firstOrNull { it.id == conv?.groupId } else null

    val title = if (isGroup) activeGroup?.name ?: conv?.title ?: "Group" else peer?.fullName ?: "PayvandX"
    val isTyping = conv?.typingUsers?.any { it != currentUserId } == true
    val subtitle = when {
        isTyping -> strings.typing
        isGroup -> "${conv?.participantIds?.size ?: 1} members"
        peer?.online == true -> strings.online
        peer?.lastSeen != null && peer.privacyLastSeen != "nobody" -> strings.lastSeenAt.format(formatTimeShort(peer.lastSeen))
        else -> strings.offline
    }

    PayvandBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.glassSurface),
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_btn")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.cancel)
                        }
                    },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OnlinePulseAvatar(
                                name = title,
                                photoUrl = if (isGroup) activeGroup?.photoUrl ?: conv?.photoUrl else peer?.photoUrl,
                                isOnline = !isGroup && peer?.online == true,
                                size = 40.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isTyping || peer?.online == true) colors.tealAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        if (!isGroup && peer != null) {
                            IconButton(
                                onClick = { onStartVoiceCall(peer) },
                                modifier = Modifier.testTag("chat_voice_call_btn")
                            ) {
                                Icon(Icons.Default.Call, contentDescription = strings.voiceCall, tint = colors.tealAccent)
                            }
                            IconButton(
                                onClick = { onStartVideoCall(peer) },
                                modifier = Modifier.testTag("chat_video_call_btn")
                            ) {
                                Icon(Icons.Default.Videocam, contentDescription = strings.videoCall, tint = RoyalIndigo)
                            }
                        } else if (isGroup) {
                            IconButton(
                                onClick = { showGroupInfo = true },
                                modifier = Modifier.testTag("group_info_btn")
                            ) {
                                Icon(Icons.Default.Info, contentDescription = strings.groupInfo)
                            }
                        }
                    }
                )
            },
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.glassSurface)
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    // Reply preview banner
                    replyTarget?.let { reply ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.tealAccent.copy(alpha = 0.12f))
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.replyPrefix, style = MaterialTheme.typography.labelSmall, color = colors.tealAccent)
                                Text(reply.text.ifBlank { reply.fileName ?: reply.type }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { replyTarget = null }) {
                                Icon(Icons.Default.Close, contentDescription = strings.cancel)
                            }
                        }
                    }

                    // Emoji quick picker
                    AnimatedVisibility(visible = showEmojiBar) {
                        val emojis = listOf("😊", "😂", "❤️", "👍", "🔥", "🎉", "🙏", "😎", "🤝", "🇹🇯")
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            items(emojis) { em ->
                                Text(
                                    text = em,
                                    style = MaterialTheme.typography.headlineSmall,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { textInput += em }
                                        .padding(4.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        IconButton(onClick = { showEmojiBar = !showEmojiBar }) {
                            Icon(Icons.Default.EmojiEmotions, contentDescription = "Emoji")
                        }
                        Box {
                            IconButton(
                                onClick = { showAttachMenu = true },
                                modifier = Modifier.testTag("chat_attach_btn")
                            ) {
                                Icon(Icons.Default.AttachFile, contentDescription = "Attach")
                            }
                            DropdownMenu(
                                expanded = showAttachMenu,
                                onDismissRequest = { showAttachMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("${strings.photo} / ${strings.video}") },
                                    leadingIcon = { Icon(Icons.Default.PhotoCamera, contentDescription = null) },
                                    onClick = {
                                        showAttachMenu = false
                                        mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.camera) },
                                    leadingIcon = { Icon(Icons.Default.PhotoCamera, contentDescription = null) },
                                    onClick = {
                                        showAttachMenu = false
                                        onOpenCamera()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.document) },
                                    leadingIcon = { Icon(Icons.Default.Description, contentDescription = null) },
                                    onClick = {
                                        showAttachMenu = false
                                        docPicker.launch(arrayOf("*/*"))
                                    }
                                )
                            }
                        }

                        if (isRecordingVoice) {
                            Surface(
                                color = Color(0xFFEF4444).copy(alpha = 0.16f),
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier.weight(1f).padding(horizontal = 6.dp)
                            ) {
                                Text(
                                    text = "🎤 ${strings.recordingVoice}",
                                    color = Color(0xFFEF4444),
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    isRecordingVoice = false
                                    voiceManager.stopRecording()?.let { (file, dur) ->
                                        messengerVm.sendVoiceNote(file, dur)
                                    }
                                },
                                modifier = Modifier.testTag("stop_send_voice_btn")
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = strings.send, tint = colors.tealAccent)
                            }
                        } else {
                            OutlinedTextField(
                                value = textInput,
                                onValueChange = {
                                    textInput = it
                                    messengerVm.onTypingChanged(it)
                                },
                                placeholder = { Text(strings.typeMessageHint) },
                                maxLines = 4,
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_message_input")
                            )

                            if (textInput.isBlank()) {
                                IconButton(
                                    onClick = {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context, Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            voiceManager.startRecording()
                                            isRecordingVoice = true
                                        } else {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    },
                                    modifier = Modifier.testTag("record_voice_btn")
                                ) {
                                    Icon(Icons.Default.Mic, contentDescription = strings.voiceNote, tint = colors.tealAccent)
                                }
                            } else {
                                IconButton(
                                    onClick = {
                                        messengerVm.sendTextMessage(textInput, replyTarget)
                                        textInput = ""
                                        replyTarget = null
                                    },
                                    modifier = Modifier.testTag("send_message_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = strings.send, tint = colors.tealAccent)
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isMine = msg.senderId == currentUserId
                    val isReadByOther = msg.readBy.any { it != currentUserId }
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn() + slideInVertically(animationSpec = spring(dampingRatio = 0.8f))
                    ) {
                        MessageBubble(
                            message = msg,
                            isMine = isMine,
                            isGroup = isGroup,
                            senderName = userCache[msg.senderId]?.fullName ?: "",
                            isRead = isReadByOther,
                            isPlayingVoice = playingMsgId == msg.id,
                            onPlayVoice = { url -> voiceManager.togglePlayUrl(msg.id, url) },
                            onLongClick = { selectedMenuMessage = msg }
                        )
                    }
                }
            }
        }
    }

    selectedMenuMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { selectedMenuMessage = null },
            title = { Text(msg.text.ifBlank { msg.fileName ?: msg.type }.take(40)) },
            text = {
                Column {
                    TextButton(onClick = {
                        replyTarget = msg
                        selectedMenuMessage = null
                    }) {
                        Text(strings.reply)
                    }
                    TextButton(onClick = {
                        forwardTarget = msg
                        selectedMenuMessage = null
                    }) {
                        Text(strings.forward)
                    }
                    TextButton(onClick = {
                        messengerVm.deleteMessageForMe(msg.id)
                        selectedMenuMessage = null
                    }) {
                        Text(strings.deleteForMe)
                    }
                    if (msg.senderId == currentUserId && !msg.deletedForAll) {
                        TextButton(onClick = {
                            messengerVm.deleteMessageForEveryone(msg.id)
                            selectedMenuMessage = null
                        }) {
                            Text(strings.deleteForEveryone, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedMenuMessage = null }) { Text(strings.cancel) }
            }
        )
    }

    forwardTarget?.let { msg ->
        val conversations = (convsState as? UiState.Success)?.data.orEmpty()
        AlertDialog(
            onDismissRequest = { forwardTarget = null },
            title = { Text(strings.forward) },
            text = {
                LazyColumn(modifier = Modifier.height(260.dp)) {
                    items(conversations, key = { it.id }) { targetConv ->
                        val peerId = targetConv.participantIds.firstOrNull { it != currentUserId }
                        val label = targetConv.title ?: userCache[peerId]?.fullName ?: "Chat"
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    messengerVm.forwardMessage(msg, targetConv.id, targetConv.participantIds)
                                    forwardTarget = null
                                }
                                .padding(12.dp)
                        ) {
                            Icon(Icons.Default.Forward, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { forwardTarget = null }) { Text(strings.cancel) }
            }
        )
    }

    if (showGroupInfo && activeGroup != null) {
        GroupInfoDialog(
            currentUserId = currentUserId,
            group = activeGroup,
            userCache = userCache,
            allUsers = allUsers,
            onAddMember = { messengerVm.addGroupMember(activeGroup.id, it) },
            onRemoveMember = { messengerVm.removeGroupMember(activeGroup.id, it) },
            onMakeAdmin = { messengerVm.promoteGroupAdmin(activeGroup.id, it) },
            onDismiss = { showGroupInfo = false }
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: ChatMessage,
    isMine: Boolean,
    isGroup: Boolean,
    senderName: String,
    isRead: Boolean,
    isPlayingVoice: Boolean,
    onPlayVoice: (String) -> Unit,
    onLongClick: () -> Unit,
) {
    val strings = LocalStrings.current
    val colors = LocalPayvandColors.current
    val bubbleShape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = if (isMine) 20.dp else 6.dp,
        bottomEnd = if (isMine) 6.dp else 20.dp
    )

    Column(
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 290.dp)
                .clip(bubbleShape)
                .then(
                    if (isMine) Modifier.background(colors.outgoingBubbleGradient)
                    else Modifier.background(colors.incomingBubbleColor)
                )
                .combinedClickable(
                    onClick = {
                        if (message.type == MessageType.VOICE.wireValue && !message.mediaUrl.isNullOrBlank()) {
                            onPlayVoice(message.mediaUrl)
                        }
                    },
                    onLongClick = onLongClick
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            val contentColor = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface
            Column {
                if (isGroup && !isMine && senderName.isNotBlank()) {
                    Text(
                        text = senderName,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.tealAccent,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (!message.forwardedFrom.isNullOrBlank()) {
                    Text(
                        text = "${strings.forwardedFrom} ${message.forwardedFrom}",
                        style = MaterialTheme.typography.labelSmall,
                        fontStyle = FontStyle.Italic,
                        color = contentColor.copy(alpha = 0.75f)
                    )
                }
                if (!message.replyPreview.isNullOrBlank()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                    ) {
                        Text(
                            text = message.replyPreview,
                            style = MaterialTheme.typography.bodySmall,
                            color = contentColor.copy(alpha = 0.9f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                if (message.deletedForAll) {
                    Text(
                        text = strings.deletedMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = contentColor.copy(alpha = 0.7f)
                    )
                } else {
                    when (MessageType.fromWire(message.type)) {
                        MessageType.IMAGE -> {
                            if (!message.mediaUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = message.mediaUrl,
                                    contentDescription = strings.photo,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                            if (message.text.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(message.text, color = contentColor)
                            }
                        }
                        MessageType.VIDEO -> {
                            Text("🎥 ${message.fileName ?: strings.video}", color = contentColor, fontWeight = FontWeight.SemiBold)
                        }
                        MessageType.DOCUMENT -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Description, contentDescription = null, tint = contentColor)
                                Spacer(Modifier.width(8.dp))
                                Text(message.fileName ?: strings.document, color = contentColor)
                            }
                        }
                        MessageType.VOICE -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (isPlayingVoice) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = strings.voiceNote,
                                    tint = contentColor
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${strings.voiceNote} (${formatCallDuration((message.durationMs ?: 1000L) / 1000L)})",
                                    color = contentColor
                                )
                            }
                        }
                        MessageType.TEXT -> {
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = contentColor
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(
                        text = formatTimeShort(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.7f)
                    )
                    if (isMine) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = if (isRead) Icons.Default.DoneAll else Icons.Default.Done,
                            contentDescription = null,
                            tint = if (isRead) ElectricTeal else contentColor.copy(alpha = 0.7f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupInfoDialog(
    currentUserId: String,
    group: Group,
    userCache: Map<String, UserPublic>,
    allUsers: List<UserPublic>,
    onAddMember: (String) -> Unit,
    onRemoveMember: (String) -> Unit,
    onMakeAdmin: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    val isAdmin = currentUserId in group.adminIds

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(group.name) },
        text = {
            Column {
                if (!group.description.isNullOrBlank()) {
                    Text(group.description, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                }
                LazyColumn(modifier = Modifier.height(220.dp)) {
                    items(group.memberIds) { memberId ->
                        val member = userCache[memberId] ?: allUsers.firstOrNull { it.userId == memberId }
                        val memberIsAdmin = memberId in group.adminIds
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                        ) {
                            Text(
                                text = member?.fullName ?: memberId.take(10),
                                modifier = Modifier.weight(1f)
                            )
                            if (memberIsAdmin) {
                                Text(strings.adminBadge, color = ElectricTeal, style = MaterialTheme.typography.labelSmall)
                            } else if (isAdmin) {
                                TextButton(onClick = { onMakeAdmin(memberId) }) {
                                    Text(strings.makeAdmin)
                                }
                            }
                            if (isAdmin && memberId != currentUserId) {
                                IconButton(onClick = { onRemoveMember(memberId) }) {
                                    Icon(Icons.Default.Delete, contentDescription = strings.removeMember)
                                }
                            }
                        }
                    }
                    if (isAdmin) {
                        val nonMembers = allUsers.filter { it.userId !in group.memberIds }
                        if (nonMembers.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(8.dp))
                                Text(strings.addMember, fontWeight = FontWeight.Bold)
                            }
                            items(nonMembers, key = { it.userId }) { candidate ->
                                TextButton(onClick = { onAddMember(candidate.userId) }) {
                                    Text("+ ${candidate.fullName}")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("OK") }
        }
    )
}
