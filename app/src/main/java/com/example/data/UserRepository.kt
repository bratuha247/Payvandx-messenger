package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import com.example.R
import com.example.model.BlockedUserEntry
import com.example.model.ContactEntry
import com.example.model.UserPrivate
import com.example.model.UserPublic
import com.example.util.OperationType
import com.example.util.PhoneCountryData
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.google.firebase.messaging.messaging
import com.google.firebase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

class UserRepository(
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
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")

    fun observeUser(userId: String): Flow<UserPublic?> =
        db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObject(UserPublic::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observePrivateInfo(userId: String): Flow<UserPrivate?> =
        db.collection("users").document(userId).collection("private").document("info")
            .snapshots()
            .map { snapshot ->
                snapshot.toObject(UserPrivate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    suspend fun getUser(userId: String): UserPublic? = try {
        db.collection("users").document(userId).get().await()
            .toObject(UserPublic::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.GET, "users/$userId")
        null
    }

    suspend fun isUsernameAvailable(username: String, currentUserId: String): Boolean {
        val clean = username.trim().removePrefix("@").lowercase()
        if (clean.length < 3) return false
        return try {
            val snap = db.collection("users")
                .whereEqualTo("phoneVerified", true)
                .whereEqualTo("usernameLower", clean)
                .limit(5)
                .get()
                .await()
            snap.documents.none { it.id != currentUserId }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users")
            true
        }
    }

    suspend fun saveCompleteProfile(
        fullName: String,
        username: String,
        bio: String,
        e164Phone: String,
        photoUri: Uri?,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val cleanUsername = username.trim().removePrefix("@")
            require(fullName.trim().isNotEmpty()) { "Full name is required" }
            require(cleanUsername.length in 3..32) { "Username must be 3-32 characters" }
            require(PhoneCountryData.isValidE164(e164Phone)) { "Verified phone number is required" }

            var uploadedPhotoUrl: String? = null
            if (photoUri != null) {
                uploadedPhotoUrl = uploadMedia(photoUri, "avatars/$uid/${UUID.randomUUID()}.jpg").getOrNull()
            }

            val existing = db.collection("users").document(uid).get().await()
            val phoneHash = PhoneCountryData.sha256PhoneHash(e164Phone)
            val phoneLast4 = e164Phone.takeLast(4)

            if (!existing.exists()) {
                val model = UserPublic(
                    userId = uid,
                    fullName = fullName.trim().take(80),
                    username = cleanUsername,
                    usernameLower = cleanUsername.lowercase(),
                    phoneHash = phoneHash,
                    phoneLast4 = phoneLast4,
                    phoneVerified = true,
                    photoUrl = uploadedPhotoUrl ?: auth.currentUser?.photoUrl?.toString(),
                    bio = bio.trim().takeIf { it.isNotEmpty() }?.take(300),
                    online = true,
                    privacyLastSeen = "everyone",
                    privacyStories = "everyone",
                )
                db.collection("users").document(uid).set(model.toCreateMap()).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "fullName" to fullName.trim().take(80),
                    "username" to cleanUsername,
                    "usernameLower" to cleanUsername.lowercase(),
                    "phoneHash" to phoneHash,
                    "phoneLast4" to phoneLast4,
                    "phoneVerified" to true,
                    "online" to true,
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (uploadedPhotoUrl != null) updates["photoUrl"] = uploadedPhotoUrl
                val trimmedBio = bio.trim().take(300)
                if (trimmedBio.isNotEmpty()) updates["bio"] = trimmedBio
                db.collection("users").document(uid).update(updates).await()
            }

            val fcmToken = try {
                Firebase.messaging.token.await()
            } catch (_: Exception) {
                null
            }
            val privateRef = db.collection("users").document(uid).collection("private").document("info")
            val privateModel = UserPrivate(
                userId = uid,
                phoneNumber = e164Phone,
                email = auth.currentUser?.email,
                fcmToken = fcmToken,
            )
            privateRef.set(privateModel.toMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        fullName: String,
        username: String,
        bio: String,
        photoUri: Uri?,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val cleanUsername = username.trim().removePrefix("@")
            require(fullName.trim().isNotEmpty()) { "Full name is required" }
            require(cleanUsername.length in 3..32) { "Username must be 3-32 characters" }
            val updates = mutableMapOf<String, Any>(
                "fullName" to fullName.trim().take(80),
                "username" to cleanUsername,
                "usernameLower" to cleanUsername.lowercase(),
                "bio" to bio.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (photoUri != null) {
                val url = uploadMedia(photoUri, "avatars/$uid/${UUID.randomUUID()}.jpg").getOrNull()
                if (url != null) updates["photoUrl"] = url
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePrivacy(lastSeenPrivacy: String, storiesPrivacy: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "privacyLastSeen" to lastSeenPrivacy,
                    "privacyStories" to storiesPrivacy,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun setOnlineStatus(online: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        try {
            db.collection("users").document(uid).update(
                mapOf(
                    "online" to online,
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (_: Exception) {
            // Presence update is best-effort
        }
        try {
            val rtdbRef = FirebaseDatabase.getInstance().getReference("presence/$uid")
            rtdbRef.onDisconnect().setValue(mapOf("online" to false, "lastSeen" to System.currentTimeMillis()))
            rtdbRef.setValue(mapOf("online" to online, "lastSeen" to System.currentTimeMillis()))
        } catch (_: Exception) {
            // RTDB may not be enabled in Firebase Console yet; Firestore presence remains active
        }
    }

    suspend fun saveFcmToken(token: String) {
        val uid = auth.currentUser?.uid ?: return
        try {
            db.collection("users").document(uid).collection("private").document("info")
                .update(
                    mapOf(
                        "fcmToken" to token,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
        } catch (_: Exception) {
            // Ignore if profile not yet created
        }
    }

    suspend fun searchUsers(query: String): Result<List<UserPublic>> {
        val q = query.trim()
        if (q.isEmpty()) {
            return try {
                val snap = db.collection("users")
                    .whereEqualTo("phoneVerified", true)
                    .limit(20)
                    .get()
                    .await()
                val uid = auth.currentUser?.uid
                Result.success(
                    snap.toObjects(UserPublic::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.userId != uid }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.LIST, "users")
                Result.failure(e)
            }
        }
        return try {
            val uid = auth.currentUser?.uid
            val results = linkedMapOf<String, UserPublic>()
            val cleanHandle = q.removePrefix("@").lowercase()
            if (cleanHandle.length >= 2) {
                val byUsername = db.collection("users")
                    .whereEqualTo("phoneVerified", true)
                    .whereGreaterThanOrEqualTo("usernameLower", cleanHandle)
                    .whereLessThanOrEqualTo("usernameLower", "$cleanHandle\uf8ff")
                    .limit(15)
                    .get()
                    .await()
                byUsername.toObjects(UserPublic::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.userId != uid }
                    .forEach { results[it.userId] = it }
            }
            val e164Candidate = if (q.startsWith("+") || q.all { it.isDigit() || it == ' ' || it == '-' }) {
                if (q.startsWith("+")) PhoneCountryData.normalizeE164("", q)
                else PhoneCountryData.normalizeE164("+992", q)
            } else ""
            if (PhoneCountryData.isValidE164(e164Candidate)) {
                val hash = PhoneCountryData.sha256PhoneHash(e164Candidate)
                val byPhone = db.collection("users")
                    .whereEqualTo("phoneVerified", true)
                    .whereEqualTo("phoneHash", hash)
                    .limit(10)
                    .get()
                    .await()
                byPhone.toObjects(UserPublic::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.userId != uid }
                    .forEach { results[it.userId] = it }
            }
            Result.success(results.values.toList())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users")
            Result.failure(e)
        }
    }

    suspend fun findUsersFromDeviceContacts(context: Context): Result<List<UserPublic>> = withContext(Dispatchers.IO) {
        try {
            val uid = requireUserId()
            val hashes = mutableSetOf<String>()
            val cursor = context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                null,
                null,
                null
            )
            cursor?.use {
                val idx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (it.moveToNext() && hashes.size < 30) {
                    if (idx >= 0) {
                        val raw = it.getString(idx) ?: continue
                        val e164 = if (raw.trim().startsWith("+")) {
                            PhoneCountryData.normalizeE164("", raw)
                        } else {
                            PhoneCountryData.normalizeE164("+992", raw)
                        }
                        if (PhoneCountryData.isValidE164(e164)) {
                            hashes.add(PhoneCountryData.sha256PhoneHash(e164))
                        }
                    }
                }
            }
            if (hashes.isEmpty()) return@withContext Result.success(emptyList())
            val found = mutableListOf<UserPublic>()
            for (chunk in hashes.chunked(10)) {
                val snap = db.collection("users")
                    .whereEqualTo("phoneVerified", true)
                    .whereIn("phoneHash", chunk)
                    .limit(20)
                    .get()
                    .await()
                found.addAll(
                    snap.toObjects(UserPublic::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.userId != uid }
                )
            }
            Result.success(found.distinctBy { it.userId })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users")
            Result.failure(e)
        }
    }

    fun observeContacts(ownerId: String): Flow<List<ContactEntry>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("contacts")
                .whereEqualTo("ownerId", uid)
                .snapshots()
                .map { it.toObjects(ContactEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<Exception>().firstOrNull()
                    if (fsErr != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr, OperationType.LIST, "contacts")
                    }
                    throw error
                }
        )
    }

    suspend fun addContact(contactUserId: String, alias: String? = null): Result<Unit> {
        val path = "contacts"
        return try {
            val uid = requireUserId()
            val docId = "${uid}_${contactUserId}"
            val payload = mapOf(
                "ownerId" to uid,
                "contactUserId" to contactUserId,
                "alias" to alias?.trim()?.takeIf { it.isNotEmpty() }?.take(80),
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }.mapValues { it.value!! }
            db.collection("contacts").document(docId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeBlockedUsers(ownerId: String): Flow<List<BlockedUserEntry>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("blocked_users")
                .whereEqualTo("ownerId", uid)
                .snapshots()
                .map { it.toObjects(BlockedUserEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )
    }

    suspend fun blockUser(blockedUserId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docId = "${uid}_${blockedUserId}"
            db.collection("blocked_users").document(docId).set(
                mapOf(
                    "ownerId" to uid,
                    "blockedUserId" to blockedUserId,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "blocked_users")
            Result.failure(e)
        }
    }

    suspend fun unblockUser(blockedUserId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docId = "${uid}_${blockedUserId}"
            db.collection("blocked_users").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "blocked_users")
            Result.failure(e)
        }
    }

    suspend fun uploadMedia(uri: Uri, storagePath: String): Result<String> {
        return try {
            val ref = Firebase.storage.reference.child(storagePath)
            ref.putFile(uri).await()
            val downloadUrl = ref.downloadUrl.await().toString()
            Result.success(downloadUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
