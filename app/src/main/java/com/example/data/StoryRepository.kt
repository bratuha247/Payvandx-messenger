package com.example.data

import android.content.Context
import android.net.Uri
import com.example.R
import com.example.model.AppNotification
import com.example.model.Story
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
import java.util.Date
import java.util.UUID

class StoryRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in")

    fun observeActiveStories(): Flow<List<Story>> = flow {
        requireUserId()
        emitAll(
            db.collection("stories")
                .whereEqualTo("privacy", "everyone")
                .snapshots()
                .map { snapshot ->
                    val now = Date()
                    snapshot.toObjects(Story::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { story ->
                            val exp = story.expiresAt?.toDate()
                            exp == null || exp.after(now)
                        }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
        )
    }

    fun observeMyStories(ownerId: String): Flow<List<Story>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("stories")
                .whereEqualTo("ownerId", uid)
                .snapshots()
                .map { snapshot ->
                    val now = Date()
                    snapshot.toObjects(Story::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { story ->
                            val exp = story.expiresAt?.toDate()
                            exp == null || exp.after(now)
                        }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
        )
    }

    suspend fun uploadStory(
        ownerName: String,
        ownerAvatarUrl: String?,
        mediaUri: Uri,
        mediaType: String, // "image" | "video"
        caption: String,
        privacy: String,
        contactUserIds: List<String>,
    ): Result<Unit> {
        val storyId = "st_${UUID.randomUUID().toString().replace("-", "").take(22)}"
        return try {
            val uid = requireUserId()
            val ext = if (mediaType == "video") "mp4" else "jpg"
            val storageRef = Firebase.storage.reference.child("stories/$uid/$storyId.$ext")
            storageRef.putFile(mediaUri).await()
            val mediaUrl = storageRef.downloadUrl.await().toString()

            val expiresAt = Timestamp(Date(System.currentTimeMillis() + 24L * 60L * 60L * 1000L))
            val viewerIds = (contactUserIds + uid).distinct().take(50)

            val payload = mapOf(
                "ownerId" to uid,
                "ownerName" to ownerName.trim().take(80).ifBlank { "PayvandX" },
                "ownerAvatarUrl" to ownerAvatarUrl,
                "mediaUrl" to mediaUrl,
                "mediaType" to mediaType,
                "caption" to caption.trim().takeIf { it.isNotEmpty() }?.take(300),
                "privacy" to privacy,
                "viewerIds" to viewerIds,
                "reactions" to emptyMap<String, String>(),
                "expiresAt" to expiresAt,
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }.mapValues { it.value!! }

            db.collection("stories").document(storyId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "stories/$storyId")
            Result.failure(e)
        }
    }

    suspend fun reactToStory(storyId: String, emoji: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("stories").document(storyId)
                .update("reactions.$uid", emoji.take(12))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "stories/$storyId")
            Result.failure(e)
        }
    }

    suspend fun deleteStory(storyId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("stories").document(storyId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "stories/$storyId")
            Result.failure(e)
        }
    }

    fun observeNotifications(): Flow<List<AppNotification>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("notifications")
                .whereEqualTo("recipientId", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
        )
    }

    suspend fun markNotificationRead(notificationId: String) {
        try {
            db.collection("notifications").document(notificationId)
                .update("read", true)
                .await()
        } catch (_: Exception) {
        }
    }
}
