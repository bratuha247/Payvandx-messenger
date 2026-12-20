package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserPublic(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val username: String = "",
    val usernameLower: String = "",
    val phoneHash: String = "",
    val phoneLast4: String = "",
    val phoneVerified: Boolean = false,
    val photoUrl: String? = null,
    val bio: String? = null,
    val online: Boolean = false,
    @ServerTimestamp val lastSeen: Timestamp? = null,
    val privacyLastSeen: String = "everyone",
    val privacyStories: String = "everyone",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "fullName" to fullName,
        "username" to username,
        "usernameLower" to usernameLower,
        "phoneHash" to phoneHash,
        "phoneLast4" to phoneLast4,
        "phoneVerified" to phoneVerified,
        "photoUrl" to photoUrl,
        "bio" to bio,
        "online" to online,
        "lastSeen" to FieldValue.serverTimestamp(),
        "privacyLastSeen" to privacyLastSeen,
        "privacyStories" to privacyStories,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class UserPrivate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val phoneNumber: String = "",
    val email: String? = null,
    val fcmToken: String? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "phoneNumber" to phoneNumber,
        "email" to email,
        "fcmToken" to fcmToken,
        "updatedAt" to FieldValue.serverTimestamp(),
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val type: String = "private", // "private" | "group"
    val participantIds: List<String> = emptyList(),
    val title: String? = null,
    val photoUrl: String? = null,
    val groupId: String? = null,
    val lastMessageText: String = "",
    val lastMessageType: String = "none", // text, image, video, document, voice, none
    val lastMessageSenderId: String? = null,
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val typingUsers: List<String> = emptyList(),
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

enum class MessageType(val wireValue: String) {
    TEXT("text"),
    IMAGE("image"),
    VIDEO("video"),
    DOCUMENT("document"),
    VOICE("voice");

    companion object {
        fun fromWire(value: String?): MessageType =
            entries.firstOrNull { it.wireValue == value } ?: TEXT
    }
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val senderId: String = "",
    val participantIds: List<String> = emptyList(),
    val type: String = "text",
    val text: String = "",
    val mediaUrl: String? = null,
    val fileName: String? = null,
    val durationMs: Long? = null,
    val replyToMessageId: String? = null,
    val replyPreview: String? = null,
    val forwardedFrom: String? = null,
    val readBy: List<String> = emptyList(),
    val deletedFor: List<String> = emptyList(),
    val deletedForAll: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Group(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String? = null,
    val photoUrl: String? = null,
    val createdBy: String = "",
    val adminIds: List<String> = emptyList(),
    val memberIds: List<String> = emptyList(),
    val conversationId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GroupMember(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val userId: String = "",
    val memberIds: List<String> = emptyList(),
    val role: String = "member", // "admin" | "member"
    @ServerTimestamp val joinedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Story(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val ownerAvatarUrl: String? = null,
    val mediaUrl: String = "",
    val mediaType: String = "image", // "image" | "video"
    val caption: String? = null,
    val privacy: String = "everyone", // "everyone" | "contacts"
    val viewerIds: List<String> = emptyList(),
    val reactions: Map<String, String> = emptyMap(),
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

enum class CallType(val wire: String) {
    AUDIO("audio"),
    VIDEO("video");

    companion object {
        fun fromWire(v: String?): CallType = entries.firstOrNull { it.wire == v } ?: VIDEO
    }
}

enum class CallStatus(val wire: String) {
    RINGING("ringing"),
    ACCEPTED("accepted"),
    REJECTED("rejected"),
    ENDED("ended"),
    MISSED("missed");

    companion object {
        fun fromWire(v: String?): CallStatus = entries.firstOrNull { it.wire == v } ?: RINGING
    }
}

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val callerId: String = "",
    val calleeId: String = "",
    val callerName: String = "",
    val calleeName: String = "",
    val participantIds: List<String> = emptyList(),
    val callType: String = "video",
    val status: String = "ringing",
    val offerSdp: String? = null,
    val answerSdp: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class IceCandidateDoc(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val participantIds: List<String> = emptyList(),
    val sdpMid: String = "",
    val sdpMLineIndex: Long = 0L,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val recipientId: String = "",
    val senderId: String = "",
    val type: String = "message",
    val title: String = "",
    val body: String = "",
    val targetId: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ContactEntry(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val contactUserId: String = "",
    val alias: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BlockedUserEntry(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val blockedUserId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)
