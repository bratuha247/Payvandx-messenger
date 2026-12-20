package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.TurnConfig
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.model.Conversation
import com.example.model.Story
import com.example.model.UserPublic
import com.example.ui.components.OnlinePulseAvatar
import com.example.ui.components.PayvandBackdrop
import com.example.ui.components.PayvandGlassCard
import com.example.ui.components.formatTimeShort
import com.example.ui.theme.CallAcceptGreen
import com.example.ui.theme.CallRejectRed
import com.example.ui.theme.ElectricTeal
import com.example.ui.theme.LocalPayvandColors
import com.example.ui.theme.RoyalIndigo
import com.example.util.LocalStrings
import com.example.util.UiState
import com.example.viewmodel.CallViewModel
import com.example.viewmodel.MessengerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainTabsScreen(
    currentUserId: String,
    messengerVm: MessengerViewModel,
    callVm: CallViewModel,
    turnConfig: TurnConfig,
    onOpenChat: (String) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCameraForStory: () -> Unit,
    pendingStoryUri: Uri?,
    onClearPendingStoryUri: () -> Unit,
    onStartVoiceCall: (UserPublic) -> Unit,
    onStartVideoCall: (UserPublic) -> Unit,
) {
    val strings = LocalStrings.current
    val colors = LocalPayvandColors.current
    val context = LocalContext.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var activeStory by remember { mutableStateOf<Story?>(null) }
    var pendingStoryComposeUri by remember { mutableStateOf<Pair<Uri, String>?>(null) }

    LaunchedEffect(pendingStoryUri) {
        if (pendingStoryUri != null) {
            pendingStoryComposeUri = pendingStoryUri to "image"
            onClearPendingStoryUri()
        }
    }

    val me by messengerVm.currentUser.collectAsStateWithLifecycle()
    val convState by messengerVm.conversationsState.collectAsStateWithLifecycle()
    val storiesState by messengerVm.storiesState.collectAsStateWithLifecycle()
    val callHistory by callVm.callHistory.collectAsStateWithLifecycle()
    val notifications by messengerVm.notificationsState.collectAsStateWithLifecycle()
    val userCache by messengerVm.userCache.collectAsStateWithLifecycle()
    val searchResults by messengerVm.searchResults.collectAsStateWithLifecycle()
    val isSearching by messengerVm.isSearching.collectAsStateWithLifecycle()
    val contacts by messengerVm.contactsState.collectAsStateWithLifecycle()
    val blockedUsers by messengerVm.blockedUsersState.collectAsStateWithLifecycle()

    val unreadNotifCount = notifications.count { !it.read }

    val storyMediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                val mime = context.contentResolver.getType(uri).orEmpty()
                val mediaType = if (mime.startsWith("video")) "video" else "image"
                pendingStoryComposeUri = uri to mediaType
            }
        }
    )

    PayvandBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable(onClick = onOpenProfile)
                                .padding(vertical = 4.dp, horizontal = 4.dp)
                                .testTag("header_profile_button")
                        ) {
                            OnlinePulseAvatar(
                                name = me?.fullName ?: "PayvandX",
                                photoUrl = me?.photoUrl,
                                isOnline = true,
                                size = 38.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = when (selectedTab) {
                                        0 -> strings.tabChats
                                        1 -> strings.tabStories
                                        2 -> strings.tabCalls
                                        else -> strings.tabPeople
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = me?.username?.let { "@$it" } ?: strings.slogan,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.tealAccent
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showNotificationsDialog = true },
                            modifier = Modifier.testTag("notifications_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadNotifCount > 0) {
                                        Badge { Text(unreadNotifCount.toString()) }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Notifications, contentDescription = strings.notificationsTitle)
                            }
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("settings_button")
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = strings.settingsTitle)
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = colors.glassSurface,
                    modifier = Modifier.navigationBarsPadding()
                ) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = strings.tabChats) },
                        label = { Text(strings.tabChats, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("tab_chats")
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.AutoAwesome, contentDescription = strings.tabStories) },
                        label = { Text(strings.tabStories, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("tab_stories")
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Default.Call, contentDescription = strings.tabCalls) },
                        label = { Text(strings.tabCalls, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("tab_calls")
                    )
                    NavigationBarItem(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        icon = { Icon(Icons.Default.People, contentDescription = strings.tabPeople) },
                        label = { Text(strings.tabPeople, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("tab_people")
                    )
                }
            },
            floatingActionButton = {
                when (selectedTab) {
                    0 -> FloatingActionButton(
                        onClick = { showCreateGroupDialog = true },
                        containerColor = colors.tealAccent,
                        contentColor = Color(0xFF0B1026),
                        modifier = Modifier.testTag("fab_new_group")
                    ) {
                        Icon(Icons.Default.GroupAdd, contentDescription = strings.newGroup)
                    }
                    1 -> FloatingActionButton(
                        onClick = {
                            storyMediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        },
                        containerColor = RoyalIndigo,
                        contentColor = Color.White,
                        modifier = Modifier.testTag("fab_add_story")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = strings.addStory)
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    0 -> ChatsTabContent(
                        currentUserId = currentUserId,
                        convState = convState,
                        userCache = userCache,
                        blockedIds = blockedUsers.map { it.blockedUserId }.toSet(),
                        onEnsureUsers = { messengerVm.ensureUsersLoaded(it) },
                        onOpenChat = onOpenChat,
                        onGoToPeople = { selectedTab = 3 }
                    )

                    1 -> StoriesTabContent(
                        storiesState = storiesState,
                        onPickFromGallery = {
                            storyMediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        },
                        onOpenCamera = onOpenCameraForStory,
                        onOpenStory = { activeStory = it }
                    )

                    2 -> CallsTabContent(
                        currentUserId = currentUserId,
                        calls = callHistory,
                        turnConfig = turnConfig,
                        userCache = userCache,
                        onEnsureUsers = { messengerVm.ensureUsersLoaded(it) },
                        onOpenNetworkSettings = onOpenSettings,
                        onRedial = { targetId, isVideo ->
                            val user = userCache[targetId] ?: UserPublic(userId = targetId, fullName = "User")
                            if (isVideo) onStartVideoCall(user) else onStartVoiceCall(user)
                        }
                    )

                    3 -> PeopleTabContent(
                        searchResults = searchResults,
                        isSearching = isSearching,
                        contactIds = contacts.map { it.contactUserId }.toSet(),
                        blockedIds = blockedUsers.map { it.blockedUserId }.toSet(),
                        onSearch = { messengerVm.searchUsers(it) },
                        onSyncContacts = { messengerVm.syncPhoneContacts(context) },
                        onAddFriend = { messengerVm.addFriend(it) },
                        onBlockToggle = { targetId, currentlyBlocked ->
                            if (currentlyBlocked) messengerVm.unblockUser(targetId)
                            else messengerVm.blockUser(targetId)
                        },
                        onStartChat = { user ->
                            messengerVm.openPrivateChat(user.userId, onOpenChat)
                        },
                        onStartVoiceCall = onStartVoiceCall,
                        onStartVideoCall = onStartVideoCall,
                    )
                }
            }
        }
    }

    activeStory?.let { story ->
        StoryViewerDialog(
            story = story,
            isMine = story.ownerId == currentUserId,
            onReact = { emoji -> messengerVm.reactToStory(story.id, emoji) },
            onDelete = {
                messengerVm.deleteStory(story.id)
                activeStory = null
            },
            onDismiss = { activeStory = null }
        )
    }

    pendingStoryComposeUri?.let { (uri, mediaType) ->
        StoryPublishDialog(
            uri = uri,
            mediaType = mediaType,
            onPublish = { caption, privacy ->
                messengerVm.publishStory(uri, mediaType, caption, privacy)
                pendingStoryComposeUri = null
            },
            onDismiss = { pendingStoryComposeUri = null }
        )
    }

    if (showCreateGroupDialog) {
        CreateGroupDialog(
            candidates = searchResults,
            onCreate = { name, desc, members, photoUri ->
                messengerVm.createGroup(name, desc, members, photoUri) { convId ->
                    showCreateGroupDialog = false
                    onOpenChat(convId)
                }
            },
            onDismiss = { showCreateGroupDialog = false }
        )
    }

    if (showNotificationsDialog) {
        AlertDialog(
            onDismissRequest = { showNotificationsDialog = false },
            title = { Text(strings.notificationsTitle) },
            text = {
                if (notifications.isEmpty()) {
                    Text(strings.noResults)
                } else {
                    LazyColumn(modifier = Modifier.height(320.dp)) {
                        items(notifications, key = { it.id }) { item ->
                            Surface(
                                onClick = {
                                    messengerVm.markNotificationRead(item.id)
                                    if (item.type == "message") {
                                        showNotificationsDialog = false
                                        onOpenChat(item.targetId)
                                    }
                                },
                                color = if (item.read) Color.Transparent else colors.tealAccent.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            ) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(item.title, fontWeight = FontWeight.Bold)
                                    Text(item.body, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotificationsDialog = false }) { Text("OK") }
            }
        )
    }
}

@Composable
private fun ChatsTabContent(
    currentUserId: String,
    convState: UiState<List<Conversation>>,
    userCache: Map<String, UserPublic>,
    blockedIds: Set<String>,
    onEnsureUsers: (List<String>) -> Unit,
    onOpenChat: (String) -> Unit,
    onGoToPeople: () -> Unit,
) {
    val strings = LocalStrings.current
    val colors = LocalPayvandColors.current
    var filterQuery by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = filterQuery,
            onValueChange = { filterQuery = it },
            placeholder = { Text(strings.searchChatsHint) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth().testTag("chats_search_input")
        )
        Spacer(Modifier.height(12.dp))

        when (convState) {
            is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.tealAccent)
            }
            is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(convState.message, color = MaterialTheme.colorScheme.error)
            }
            is UiState.Success -> {
                val allParticipantIds = convState.data.flatMap { it.participantIds }.filter { it != currentUserId }
                LaunchedEffect(allParticipantIds) { onEnsureUsers(allParticipantIds) }

                val filtered = convState.data.filter { conv ->
                    val otherId = conv.participantIds.firstOrNull { it != currentUserId }
                    if (conv.type == "private" && otherId in blockedIds) return@filter false
                    val peerName = conv.title ?: userCache[otherId]?.fullName ?: "PayvandX"
                    filterQuery.isBlank() || peerName.contains(filterQuery, ignoreCase = true) ||
                        conv.lastMessageText.contains(filterQuery, ignoreCase = true)
                }

                if (filtered.isEmpty()) {
                    PayvandGlassCard(modifier = Modifier.fillMaxWidth().padding(top = 24.dp)) {
                        Text(strings.noChatsYet, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(strings.noChatsHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(14.dp))
                        OutlinedButton(onClick = onGoToPeople) {
                            Text(strings.tabPeople)
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 88.dp)
                    ) {
                        items(filtered, key = { it.id }) { conv ->
                            val otherId = conv.participantIds.firstOrNull { it != currentUserId }
                            val peer = otherId?.let { userCache[it] }
                            val displayName = if (conv.type == "group") conv.title ?: "Group" else peer?.fullName ?: "PayvandX User"
                            val avatar = if (conv.type == "group") conv.photoUrl else peer?.photoUrl
                            val isOnline = conv.type == "private" && (peer?.online == true)
                            val isTyping = conv.typingUsers.any { it != currentUserId }

                            Surface(
                                onClick = { onOpenChat(conv.id) },
                                shape = RoundedCornerShape(20.dp),
                                color = colors.glassSurface,
                                border = BorderStroke(1.dp, colors.glassBorder),
                                modifier = Modifier.fillMaxWidth().testTag("conversation_card_${conv.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(14.dp)
                                ) {
                                    OnlinePulseAvatar(
                                        name = displayName,
                                        photoUrl = avatar,
                                        isOnline = isOnline,
                                        size = 52.dp
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = displayName,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = formatTimeShort(conv.lastMessageAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = if (isTyping) strings.typing else conv.lastMessageText.ifBlank { strings.newChat },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isTyping) colors.tealAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StoriesTabContent(
    storiesState: UiState<List<Story>>,
    onPickFromGallery: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenStory: (Story) -> Unit,
) {
    val strings = LocalStrings.current
    val colors = LocalPayvandColors.current

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        PayvandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(strings.myStory, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onOpenCamera,
                    modifier = Modifier.weight(1f).testTag("story_camera_button")
                ) {
                    Text(strings.camera)
                }
                OutlinedButton(
                    onClick = onPickFromGallery,
                    modifier = Modifier.weight(1f).testTag("story_gallery_button")
                ) {
                    Text(strings.gallery)
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        when (storiesState) {
            is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.tealAccent)
            }
            is UiState.Error -> Text(storiesState.message, color = MaterialTheme.colorScheme.error)
            is UiState.Success -> {
                if (storiesState.data.isEmpty()) {
                    PayvandGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(strings.noStoriesYet, style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(storiesState.data, key = { it.id }) { story ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(82.dp)
                                    .clickable { onOpenStory(story) }
                                    .testTag("story_ring_${story.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .border(
                                            width = 2.5.dp,
                                            brush = Brush.linearGradient(listOf(RoyalIndigo, ElectricTeal)),
                                            shape = CircleShape
                                        )
                                        .padding(4.dp)
                                ) {
                                    AsyncImage(
                                        model = story.mediaUrl,
                                        contentDescription = story.ownerName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = story.ownerName,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CallsTabContent(
    currentUserId: String,
    calls: List<CallSession>,
    turnConfig: TurnConfig,
    userCache: Map<String, UserPublic>,
    onEnsureUsers: (List<String>) -> Unit,
    onOpenNetworkSettings: () -> Unit,
    onRedial: (peerId: String, isVideo: Boolean) -> Unit,
) {
    val strings = LocalStrings.current
    val colors = LocalPayvandColors.current

    val peerIds = calls.map { if (it.callerId == currentUserId) it.calleeId else it.callerId }
    LaunchedEffect(peerIds) { onEnsureUsers(peerIds) }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Surface(
            onClick = onOpenNetworkSettings,
            shape = RoundedCornerShape(16.dp),
            color = colors.glassSurface,
            border = BorderStroke(1.dp, colors.glassBorder),
            modifier = Modifier.fillMaxWidth().testTag("turn_status_banner")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (turnConfig.isConfigured) CallAcceptGreen else ElectricTeal)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (turnConfig.isConfigured) {
                        strings.callStunTurnActive
                    } else {
                        strings.callStunReady
                    },
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }

        Spacer(Modifier.height(12.dp))

        if (calls.isEmpty()) {
            PayvandGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(strings.noCallsYet, style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 88.dp)
            ) {
                items(calls, key = { it.id }) { call ->
                    val isOutgoing = call.callerId == currentUserId
                    val peerId = if (isOutgoing) call.calleeId else call.callerId
                    val peerName = userCache[peerId]?.fullName ?: if (isOutgoing) call.calleeName else call.callerName
                    val isVideo = CallType.fromWire(call.callType) == CallType.VIDEO
                    val isMissed = call.status == CallStatus.MISSED.wire || call.status == CallStatus.REJECTED.wire

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.glassSurface,
                        border = BorderStroke(1.dp, colors.glassBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            OnlinePulseAvatar(
                                name = peerName,
                                photoUrl = userCache[peerId]?.photoUrl,
                                isOnline = userCache[peerId]?.online == true,
                                size = 46.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peerName, style = MaterialTheme.typography.titleMedium)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = when {
                                            isMissed -> Icons.AutoMirrored.Filled.CallMissed
                                            isOutgoing -> Icons.AutoMirrored.Filled.CallMade
                                            else -> Icons.AutoMirrored.Filled.CallReceived
                                        },
                                        contentDescription = null,
                                        tint = if (isMissed) CallRejectRed else CallAcceptGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "${if (isVideo) strings.videoCall else strings.voiceCall} • ${formatTimeShort(call.createdAt)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { onRedial(peerId, false) }) {
                                Icon(Icons.Default.Call, contentDescription = strings.voiceCall, tint = colors.tealAccent)
                            }
                            IconButton(onClick = { onRedial(peerId, true) }) {
                                Icon(Icons.Default.Videocam, contentDescription = strings.videoCall, tint = RoyalIndigo)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeopleTabContent(
    searchResults: List<UserPublic>,
    isSearching: Boolean,
    contactIds: Set<String>,
    blockedIds: Set<String>,
    onSearch: (String) -> Unit,
    onSyncContacts: () -> Unit,
    onAddFriend: (UserPublic) -> Unit,
    onBlockToggle: (String, Boolean) -> Unit,
    onStartChat: (UserPublic) -> Unit,
    onStartVoiceCall: (UserPublic) -> Unit,
    onStartVideoCall: (UserPublic) -> Unit,
) {
    val strings = LocalStrings.current
    val colors = LocalPayvandColors.current
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> if (granted) onSyncContacts() }
    )

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = {
                query = it
                onSearch(it)
            },
            placeholder = { Text(strings.searchByUsernameOrPhone) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth().testTag("people_search_input")
        )
        Spacer(Modifier.height(10.dp))

        OutlinedButton(
            onClick = {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                    PackageManager.PERMISSION_GRANTED
                if (granted) onSyncContacts()
                else contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
            },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("sync_contacts_button")
        ) {
            Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(strings.syncDeviceContacts)
        }

        Spacer(Modifier.height(12.dp))

        if (isSearching) {
            Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.tealAccent)
            }
        }

        if (!isSearching && searchResults.isEmpty()) {
            PayvandGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(strings.noResults, style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 88.dp)
            ) {
                items(searchResults, key = { it.userId }) { user ->
                    val isBlocked = user.userId in blockedIds
                    val isFriend = user.userId in contactIds

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.glassSurface,
                        border = BorderStroke(1.dp, colors.glassBorder),
                        modifier = Modifier.fillMaxWidth().testTag("person_card_${user.userId}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            OnlinePulseAvatar(
                                name = user.fullName,
                                photoUrl = user.photoUrl,
                                isOnline = user.online,
                                size = 48.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(user.fullName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "@${user.username} • •••${user.phoneLast4}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.tealAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!isFriend) {
                                IconButton(onClick = { onAddFriend(user) }) {
                                    Icon(Icons.Default.PersonAdd, contentDescription = strings.addFriend)
                                }
                            }
                            IconButton(onClick = { onStartChat(user) }) {
                                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = strings.newChat)
                            }
                            IconButton(onClick = { onStartVoiceCall(user) }) {
                                Icon(Icons.Default.Call, contentDescription = strings.voiceCall, tint = colors.tealAccent)
                            }
                            IconButton(onClick = { onStartVideoCall(user) }) {
                                Icon(Icons.Default.Videocam, contentDescription = strings.videoCall, tint = RoyalIndigo)
                            }
                            IconButton(onClick = { onBlockToggle(user.userId, isBlocked) }) {
                                Icon(
                                    Icons.Default.Block,
                                    contentDescription = if (isBlocked) strings.unblockUser else strings.blockUser,
                                    tint = if (isBlocked) CallRejectRed else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
