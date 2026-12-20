package com.example.data

import android.content.Context
import android.net.Uri
import com.example.R
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.Group
import com.example.model.GroupMember
import com.example.model.MessageType
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.google.firebase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.UUID

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing chats.")

    fun observeConversations(): Flow<List<Conversation>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("conversations")
                .whereArrayContains("participantIds", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: Timestamp(0, 0) }
                }
        )
    }

    fun observeConversation(conversationId: String): Flow<Conversation?> =
        db.collection("conversations").document(conversationId)
            .snapshots()
            .map { it.toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeMessages(conversationId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("messages")
                .whereEqualTo("conversationId", conversationId)
                .whereArrayContains("participantIds", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { uid !in it.deletedFor }
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
        )
    }

    fun observeGroups(): Flow<List<Group>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("groups")
                .whereArrayContains("memberIds", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Group::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
                }
        )
    }

    fun observeGroup(groupId: String): Flow<Group?> =
        db.collection("groups").document(groupId)
            .snapshots()
            .map { it.toObject(Group::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    suspend fun getOrCreatePrivateConversation(otherUserId: String): Result<String> {
        return try {
            val uid = requireUserId()
            val sorted = listOf(uid, otherUserId).sorted()
            val convId = "conv_${sorted[0]}_${sorted[1]}".take(128)
            val docRef = db.collection("conversations").document(convId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "type" to "private",
                    "participantIds" to sorted,
                    "lastMessageText" to "",
                    "lastMessageType" to "none",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "typingUsers" to emptyList<String>(),
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "conversations")
            Result.failure(e)
        }
    }

    suspend fun createGroup(
        name: String,
        description: String,
        memberIds: List<String>,
        photoUri: Uri?,
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(100)
            require(cleanName.isNotEmpty()) { "Group name required" }
            val allMembers = (memberIds + uid).distinct().take(50)
            val groupId = "grp_${UUID.randomUUID().toString().replace("-", "").take(20)}"
            val convId = "conv_$groupId"

            var photoUrl: String? = null
            if (photoUri != null) {
                photoUrl = uploadUri(photoUri, "groups/$groupId/avatar.jpg").getOrNull()
            }

            val convPayload = mapOf(
                "type" to "group",
                "participantIds" to allMembers,
                "title" to cleanName,
                "photoUrl" to photoUrl,
                "groupId" to groupId,
                "lastMessageText" to cleanName,
                "lastMessageType" to "none",
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "typingUsers" to emptyList<String>(),
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }.mapValues { it.value!! }
            db.collection("conversations").document(convId).set(convPayload).await()

            val groupPayload = mapOf(
                "name" to cleanName,
                "description" to description.trim().takeIf { it.isNotEmpty() }?.take(500),
                "photoUrl" to photoUrl,
                "createdBy" to uid,
                "adminIds" to listOf(uid),
                "memberIds" to allMembers,
                "conversationId" to convId,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }.mapValues { it.value!! }
            db.collection("groups").document(groupId).set(groupPayload).await()

            allMembers.forEach { memberUid ->
                val role = if (memberUid == uid) "admin" else "member"
                val membershipId = "${groupId}_${memberUid}".take(128)
                db.collection("group_members").document(membershipId).set(
                    mapOf(
                        "groupId" to groupId,
                        "userId" to memberUid,
                        "memberIds" to allMembers,
                        "role" to role,
                        "joinedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "groups")
            Result.failure(e)
        }
    }

    suspend fun addGroupMember(groupId: String, newUserId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val group = db.collection("groups").document(groupId).get().await()
                .toObject(Group::class.java) ?: return Result.failure(IllegalStateException("Group not found"))
            check(uid in group.adminIds) { "Only admins can add members" }
            val updatedMembers = (group.memberIds + newUserId).distinct().take(50)
            db.collection("groups").document(groupId).update(
                mapOf("memberIds" to updatedMembers, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            db.collection("conversations").document(group.conversationId).update(
                mapOf("participantIds" to updatedMembers, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            db.collection("group_members").document("${groupId}_${newUserId}".take(128)).set(
                mapOf(
                    "groupId" to groupId,
                    "userId" to newUserId,
                    "memberIds" to updatedMembers,
                    "role" to "member",
                    "joinedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "groups/$groupId")
            Result.failure(e)
        }
    }

    suspend fun removeGroupMember(groupId: String, targetUserId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val group = db.collection("groups").document(groupId).get().await()
                .toObject(Group::class.java) ?: return Result.failure(IllegalStateException("Group not found"))
            check(uid in group.adminIds || uid == targetUserId) { "Not authorized" }
            val updatedMembers = group.memberIds.filter { it != targetUserId }
            val updatedAdmins = group.adminIds.filter { it != targetUserId }
            if (updatedMembers.isNotEmpty()) {
                val updates = mutableMapOf<String, Any>(
                    "memberIds" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (uid in group.adminIds && updatedAdmins.isNotEmpty()) {
                    updates["adminIds"] = updatedAdmins
                }
                db.collection("groups").document(groupId).update(updates).await()
                db.collection("conversations").document(group.conversationId).update(
                    mapOf("participantIds" to updatedMembers, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
            db.collection("group_members").document("${groupId}_${targetUserId}".take(128)).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "groups/$groupId")
            Result.failure(e)
        }
    }

    suspend fun promoteGroupAdmin(groupId: String, targetUserId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val group = db.collection("groups").document(groupId).get().await()
                .toObject(Group::class.java) ?: return Result.failure(IllegalStateException("Group not found"))
            check(uid in group.adminIds) { "Only admins can promote" }
            val updatedAdmins = (group.adminIds + targetUserId).distinct().take(20)
            db.collection("groups").document(groupId).update(
                mapOf("adminIds" to updatedAdmins, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            db.collection("group_members").document("${groupId}_${targetUserId}".take(128)).update(
                mapOf("role" to "admin")
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "groups/$groupId")
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        conversationId: String,
        participantIds: List<String>,
        senderDisplayName: String,
        type: MessageType,
        text: String,
        mediaUrl: String? = null,
        fileName: String? = null,
        durationMs: Long? = null,
        replyTo: ChatMessage? = null,
        forwardedFrom: String? = null,
    ): Result<Unit> {
        val msgId = "msg_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(4000)
            val payload = mapOf(
                "conversationId" to conversationId,
                "senderId" to uid,
                "participantIds" to participantIds,
                "type" to type.wireValue,
                "text" to cleanText,
                "mediaUrl" to mediaUrl,
                "fileName" to fileName?.take(255),
                "durationMs" to durationMs,
                "replyToMessageId" to replyTo?.id,
                "replyPreview" to replyTo?.text?.take(180)?.ifBlank { replyTo.fileName ?: replyTo.type },
                "forwardedFrom" to forwardedFrom?.take(100),
                "readBy" to listOf(uid),
                "deletedFor" to emptyList<String>(),
                "deletedForAll" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }.mapValues { it.value!! }

            db.collection("messages").document(msgId).set(payload).await()

            val preview = when (type) {
                MessageType.TEXT -> cleanText.take(120)
                MessageType.IMAGE -> "📷 ${fileName ?: "Photo"}"
                MessageType.VIDEO -> "🎥 ${fileName ?: "Video"}"
                MessageType.DOCUMENT -> "📄 ${fileName ?: "Document"}"
                MessageType.VOICE -> "🎤 Voice message"
            }

            db.collection("conversations").document(conversationId).update(
                mapOf(
                    "lastMessageText" to preview.take(500),
                    "lastMessageType" to type.wireValue,
                    "lastMessageSenderId" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "typingUsers" to FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            // Create Firestore notifications for other participants
            participantIds.filter { it != uid }.forEach { recipient ->
                val notifId = "ntf_${UUID.randomUUID().toString().replace("-", "").take(20)}"
                db.collection("notifications").document(notifId).set(
                    mapOf(
                        "recipientId" to recipient,
                        "senderId" to uid,
                        "type" to "message",
                        "title" to senderDisplayName.take(120).ifBlank { "PayvandX" },
                        "body" to preview.take(300).ifBlank { "New message" },
                        "targetId" to conversationId,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "messages/$msgId")
            Result.failure(e)
        }
    }

    suspend fun uploadAttachmentAndSend(
        conversationId: String,
        participantIds: List<String>,
        senderDisplayName: String,
        type: MessageType,
        uri: Uri,
        fileName: String,
        durationMs: Long? = null,
        caption: String = "",
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val ext = fileName.substringAfterLast('.', "bin").take(10)
            val path = "chats/$conversationId/$uid/${UUID.randomUUID()}.$ext"
            val url = uploadUri(uri, path).getOrElse { return Result.failure(it) }
            sendMessage(
                conversationId = conversationId,
                participantIds = participantIds,
                senderDisplayName = senderDisplayName,
                type = type,
                text = caption,
                mediaUrl = url,
                fileName = fileName,
                durationMs = durationMs,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadFileAndSendVoice(
        conversationId: String,
        participantIds: List<String>,
        senderDisplayName: String,
        file: File,
        durationMs: Long,
    ): Result<Unit> {
        return uploadAttachmentAndSend(
            conversationId = conversationId,
            participantIds = participantIds,
            senderDisplayName = senderDisplayName,
            type = MessageType.VOICE,
            uri = Uri.fromFile(file),
            fileName = file.name,
            durationMs = durationMs,
            caption = "",
        )
    }

    suspend fun markMessagesRead(messages: List<ChatMessage>) {
        val uid = auth.currentUser?.uid ?: return
        messages.filter { uid !in it.readBy && it.senderId != uid }.take(25).forEach { msg ->
            try {
                db.collection("messages").document(msg.id).update(
                    mapOf(
                        "readBy" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } catch (_: Exception) {
                // Ignore transient errors
            }
        }
    }

    suspend fun setTyping(conversationId: String, isTyping: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        try {
            val op = if (isTyping) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid)
            db.collection("conversations").document(conversationId).update(
                mapOf(
                    "typingUsers" to op,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (_: Exception) {
        }
    }

    suspend fun deleteMessageForMe(messageId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("messages").document(messageId).update(
                mapOf(
                    "deletedFor" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "messages/$messageId")
            Result.failure(e)
        }
    }

    suspend fun deleteMessageForEveryone(messageId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("messages").document(messageId).update(
                mapOf(
                    "deletedForAll" to true,
                    "text" to "",
                    "mediaUrl" to "",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "messages/$messageId")
            Result.failure(e)
        }
    }

    private suspend fun uploadUri(uri: Uri, storagePath: String): Result<String> {
        return try {
            val ref = Firebase.storage.reference.child(storagePath)
            ref.putFile(uri).await()
            Result.success(ref.downloadUrl.await().toString())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
