package com.example.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChatRepository
import com.example.data.StoryRepository
import com.example.data.UserRepository
import com.example.model.AppNotification
import com.example.model.BlockedUserEntry
import com.example.model.ChatMessage
import com.example.model.ContactEntry
import com.example.model.Conversation
import com.example.model.Group
import com.example.model.MessageType
import com.example.model.Story
import com.example.model.UserPrivate
import com.example.model.UserPublic
import com.example.util.UiState
import com.example.util.unwrapFirestoreError
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class MessengerViewModel(
    private val currentUserId: String,
    private val userRepository: UserRepository,
    private val chatRepository: ChatRepository,
    private val storyRepository: StoryRepository,
) : ViewModel() {

    val currentUser: StateFlow<UserPublic?> = userRepository.observeUser(currentUserId)
        .catch { it.unwrapFirestoreError(); emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val privateInfo: StateFlow<UserPrivate?> = userRepository.observePrivateInfo(currentUserId)
        .catch { it.unwrapFirestoreError(); emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val conversationsState: StateFlow<UiState<List<Conversation>>> = chatRepository.observeConversations()
        .map<List<Conversation>, UiState<List<Conversation>>> { UiState.Success(it) }
        .catch { emit(UiState.Error(it.unwrapFirestoreError().message ?: "Failed to load chats")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val groupsState: StateFlow<List<Group>> = chatRepository.observeGroups()
        .catch { it.unwrapFirestoreError(); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val storiesState: StateFlow<UiState<List<Story>>> = storyRepository.observeActiveStories()
        .map<List<Story>, UiState<List<Story>>> { UiState.Success(it) }
        .catch { emit(UiState.Error(it.unwrapFirestoreError().message ?: "Failed to load stories")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val contactsState: StateFlow<List<ContactEntry>> = userRepository.observeContacts(currentUserId)
        .catch { it.unwrapFirestoreError(); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val blockedUsersState: StateFlow<List<BlockedUserEntry>> = userRepository.observeBlockedUsers(currentUserId)
        .catch { it.unwrapFirestoreError(); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notificationsState: StateFlow<List<AppNotification>> = storyRepository.observeNotifications()
        .catch { it.unwrapFirestoreError(); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _userCache = MutableStateFlow<Map<String, UserPublic>>(emptyMap())
    val userCache: StateFlow<Map<String, UserPublic>> = _userCache.asStateFlow()

    private val _searchResults = MutableStateFlow<List<UserPublic>>(emptyList())
    val searchResults: StateFlow<List<UserPublic>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _activeMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val activeMessages: StateFlow<List<ChatMessage>> = _activeMessages.asStateFlow()

    private val _activeConversation = MutableStateFlow<Conversation?>(null)
    val activeConversation: StateFlow<Conversation?> = _activeConversation.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    private val _actionStatus = MutableStateFlow<String?>(null)
    val actionStatus: StateFlow<String?> = _actionStatus.asStateFlow()

    private var messagesJob: Job? = null
    private var convJob: Job? = null
    private var typingDebounceJob: Job? = null

    init {
        viewModelScope.launch {
            userRepository.setOnlineStatus(true)
            searchUsers("")
        }
    }

    fun setPresence(online: Boolean) {
        viewModelScope.launch {
            userRepository.setOnlineStatus(online)
        }
    }

    fun ensureUsersLoaded(userIds: List<String>) {
        val missing = userIds.distinct().filter { it.isNotBlank() && it !in _userCache.value }
        if (missing.isEmpty()) return
        viewModelScope.launch {
            val loaded = mutableMapOf<String, UserPublic>()
            missing.forEach { uid ->
                userRepository.getUser(uid)?.let { loaded[uid] = it }
            }
            if (loaded.isNotEmpty()) {
                _userCache.value = _userCache.value + loaded
            }
        }
    }

    fun searchUsers(query: String) {
        viewModelScope.launch {
            _isSearching.value = true
            userRepository.searchUsers(query).onSuccess { list ->
                _searchResults.value = list
                val map = list.associateBy { it.userId }
                _userCache.value = _userCache.value + map
            }.onFailure { err ->
                _actionError.value = err.localizedMessage
            }
            _isSearching.value = false
        }
    }

    fun syncPhoneContacts(context: Context) {
        viewModelScope.launch {
            _isSearching.value = true
            userRepository.findUsersFromDeviceContacts(context).onSuccess { list ->
                _searchResults.value = list
                _userCache.value = _userCache.value + list.associateBy { it.userId }
                list.forEach { userRepository.addContact(it.userId) }
            }.onFailure { err ->
                _actionError.value = err.localizedMessage
            }
            _isSearching.value = false
        }
    }

    fun addFriend(user: UserPublic) {
        viewModelScope.launch {
            userRepository.addContact(user.userId, user.fullName)
                .onSuccess { _actionStatus.value = "${user.fullName} added" }
                .onFailure { _actionError.value = it.localizedMessage }
        }
    }

    fun blockUser(targetUserId: String) {
        viewModelScope.launch {
            userRepository.blockUser(targetUserId)
                .onFailure { _actionError.value = it.localizedMessage }
        }
    }

    fun unblockUser(targetUserId: String) {
        viewModelScope.launch {
            userRepository.unblockUser(targetUserId)
                .onFailure { _actionError.value = it.localizedMessage }
        }
    }

    fun openPrivateChat(otherUserId: String, onOpened: (String) -> Unit) {
        viewModelScope.launch {
            chatRepository.getOrCreatePrivateConversation(otherUserId)
                .onSuccess { convId ->
                    openConversation(convId)
                    onOpened(convId)
                }
                .onFailure { _actionError.value = it.localizedMessage }
        }
    }

    fun openConversation(conversationId: String) {
        _activeConversationId.value = conversationId
        messagesJob?.cancel()
        convJob?.cancel()
        convJob = viewModelScope.launch {
            chatRepository.observeConversation(conversationId)
                .catch { it.unwrapFirestoreError() }
                .collect { conv ->
                    _activeConversation.value = conv
                    conv?.participantIds?.let { ensureUsersLoaded(it) }
                }
        }
        messagesJob = viewModelScope.launch {
            chatRepository.observeMessages(conversationId)
                .catch { it.unwrapFirestoreError() }
                .collect { list ->
                    _activeMessages.value = list
                    chatRepository.markMessagesRead(list)
                }
        }
    }

    fun closeConversation() {
        val convId = _activeConversationId.value
        if (convId != null) {
            viewModelScope.launch { chatRepository.setTyping(convId, false) }
        }
        messagesJob?.cancel()
        convJob?.cancel()
        _activeConversationId.value = null
        _activeMessages.value = emptyList()
        _activeConversation.value = null
    }

    fun onTypingChanged(text: String) {
        val convId = _activeConversationId.value ?: return
        typingDebounceJob?.cancel()
        typingDebounceJob = viewModelScope.launch {
            chatRepository.setTyping(convId, text.isNotBlank())
            if (text.isNotBlank()) {
                delay(3000L)
                chatRepository.setTyping(convId, false)
            }
        }
    }

    fun sendTextMessage(text: String, replyTo: ChatMessage? = null) {
        val conv = _activeConversation.value ?: return
        if (text.isBlank()) return
        val senderName = currentUser.value?.fullName ?: "PayvandX"
        viewModelScope.launch {
            chatRepository.sendMessage(
                conversationId = conv.id,
                participantIds = conv.participantIds,
                senderDisplayName = senderName,
                type = MessageType.TEXT,
                text = text,
                replyTo = replyTo,
            ).onFailure { _actionError.value = it.localizedMessage }
        }
    }

    fun forwardMessage(message: ChatMessage, targetConversationId: String, targetParticipants: List<String>) {
        val senderName = currentUser.value?.fullName ?: "PayvandX"
        val originalAuthor = _userCache.value[message.senderId]?.fullName ?: "PayvandX"
        viewModelScope.launch {
            chatRepository.sendMessage(
                conversationId = targetConversationId,
                participantIds = targetParticipants,
                senderDisplayName = senderName,
                type = MessageType.fromWire(message.type),
                text = message.text,
                mediaUrl = message.mediaUrl,
                fileName = message.fileName,
                durationMs = message.durationMs,
                forwardedFrom = originalAuthor,
            ).onSuccess {
                _actionStatus.value = "Forwarded"
            }.onFailure {
                _actionError.value = it.localizedMessage
            }
        }
    }

    fun sendAttachment(type: MessageType, uri: Uri, fileName: String) {
        val conv = _activeConversation.value ?: return
        val senderName = currentUser.value?.fullName ?: "PayvandX"
        viewModelScope.launch {
            chatRepository.uploadAttachmentAndSend(
                conversationId = conv.id,
                participantIds = conv.participantIds,
                senderDisplayName = senderName,
                type = type,
                uri = uri,
                fileName = fileName,
            ).onFailure {
                _actionError.value = "Upload failed (verify Firebase Storage is enabled): ${it.localizedMessage}"
            }
        }
    }

    fun sendVoiceNote(file: File, durationMs: Long) {
        val conv = _activeConversation.value ?: return
        val senderName = currentUser.value?.fullName ?: "PayvandX"
        viewModelScope.launch {
            chatRepository.uploadFileAndSendVoice(
                conversationId = conv.id,
                participantIds = conv.participantIds,
                senderDisplayName = senderName,
                file = file,
                durationMs = durationMs,
            ).onFailure {
                _actionError.value = "Voice upload failed (verify Firebase Storage is enabled): ${it.localizedMessage}"
            }
        }
    }

    fun deleteMessageForMe(messageId: String) {
        viewModelScope.launch {
            chatRepository.deleteMessageForMe(messageId)
                .onFailure { _actionError.value = it.localizedMessage }
        }
    }

    fun deleteMessageForEveryone(messageId: String) {
        viewModelScope.launch {
            chatRepository.deleteMessageForEveryone(messageId)
                .onFailure { _actionError.value = it.localizedMessage }
        }
    }

    fun createGroup(name: String, description: String, memberIds: List<String>, photoUri: Uri?, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            chatRepository.createGroup(name, description, memberIds, photoUri)
                .onSuccess { convId ->
                    openConversation(convId)
                    onCreated(convId)
                }
                .onFailure { _actionError.value = it.localizedMessage }
        }
    }

    fun addGroupMember(groupId: String, userId: String) {
        viewModelScope.launch {
            chatRepository.addGroupMember(groupId, userId)
                .onFailure { _actionError.value = it.localizedMessage }
        }
    }

    fun removeGroupMember(groupId: String, userId: String) {
        viewModelScope.launch {
            chatRepository.removeGroupMember(groupId, userId)
                .onFailure { _actionError.value = it.localizedMessage }
        }
    }

    fun promoteGroupAdmin(groupId: String, userId: String) {
        viewModelScope.launch {
            chatRepository.promoteGroupAdmin(groupId, userId)
                .onFailure { _actionError.value = it.localizedMessage }
        }
    }

    fun publishStory(uri: Uri, mediaType: String, caption: String, privacy: String) {
        val me = currentUser.value ?: return
        val contactIds = contactsState.value.map { it.contactUserId }
        viewModelScope.launch {
            storyRepository.uploadStory(
                ownerName = me.fullName,
                ownerAvatarUrl = me.photoUrl,
                mediaUri = uri,
                mediaType = mediaType,
                caption = caption,
                privacy = privacy,
                contactUserIds = contactIds,
            ).onSuccess {
                _actionStatus.value = "Story published"
            }.onFailure {
                _actionError.value = "Story upload failed (verify Firebase Storage is enabled): ${it.localizedMessage}"
            }
        }
    }

    fun reactToStory(storyId: String, emoji: String) {
        viewModelScope.launch {
            storyRepository.reactToStory(storyId, emoji)
        }
    }

    fun deleteStory(storyId: String) {
        viewModelScope.launch {
            storyRepository.deleteStory(storyId)
        }
    }

    fun updateProfile(fullName: String, username: String, bio: String, photoUri: Uri?) {
        viewModelScope.launch {
            val available = userRepository.isUsernameAvailable(username, currentUserId)
            if (!available) {
                _actionError.value = "@${username.trim().removePrefix("@")} is taken"
                return@launch
            }
            userRepository.updateProfile(fullName, username, bio, photoUri)
                .onSuccess { _actionStatus.value = "Profile updated" }
                .onFailure { _actionError.value = it.localizedMessage }
        }
    }

    fun updatePrivacy(lastSeen: String, stories: String) {
        viewModelScope.launch {
            userRepository.updatePrivacy(lastSeen, stories)
                .onSuccess { _actionStatus.value = "Privacy updated" }
                .onFailure { _actionError.value = it.localizedMessage }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { storyRepository.markNotificationRead(id) }
    }

    fun clearFeedback() {
        _actionError.value = null
        _actionStatus.value = null
    }
}
