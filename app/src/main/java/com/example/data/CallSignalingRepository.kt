package com.example.data

import android.content.Context
import com.example.R
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.model.IceCandidateDoc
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class CallSignalingRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in before calling")

    fun observeMyCalls(): Flow<List<CallSession>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("calls")
                .whereArrayContains("participantIds", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
        )
    }

    fun observeCall(callId: String): Flow<CallSession?> =
        db.collection("calls").document(callId)
            .snapshots()
            .map { it.toObject(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeIceCandidates(callId: String): Flow<List<IceCandidateDoc>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("calls").document(callId).collection("candidates")
                .whereArrayContains("participantIds", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(IceCandidateDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        )
    }

    suspend fun createCallSession(
        calleeId: String,
        callerName: String,
        calleeName: String,
        callType: CallType,
    ): Result<String> {
        val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(22)}"
        return try {
            val uid = requireUserId()
            val payload = mapOf(
                "callerId" to uid,
                "calleeId" to calleeId,
                "callerName" to callerName.trim().take(80).ifBlank { "PayvandX" },
                "calleeName" to calleeName.trim().take(80).ifBlank { "User" },
                "participantIds" to listOf(uid, calleeId),
                "callType" to callType.wire,
                "status" to CallStatus.RINGING.wire,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("calls").document(callId).set(payload).await()

            val notifId = "ntf_${UUID.randomUUID().toString().replace("-", "").take(20)}"
            db.collection("notifications").document(notifId).set(
                mapOf(
                    "recipientId" to calleeId,
                    "senderId" to uid,
                    "type" to if (callType == CallType.VIDEO) "call_video" else "call_audio",
                    "title" to callerName.trim().take(120).ifBlank { "PayvandX" },
                    "body" to if (callType == CallType.VIDEO) "Incoming video call" else "Incoming voice call",
                    "targetId" to callId,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            Result.success(callId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls/$callId")
            Result.failure(e)
        }
    }

    suspend fun publishOffer(callId: String, offerSdp: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("calls").document(callId).update(
                mapOf(
                    "offerSdp" to offerSdp.take(20000),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }
    }

    suspend fun acceptCallAndPublishAnswer(callId: String, answerSdp: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("calls").document(callId).update(
                mapOf(
                    "answerSdp" to answerSdp.take(20000),
                    "status" to CallStatus.ACCEPTED.wire,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }
    }

    suspend fun updateCallStatus(callId: String, status: CallStatus): Result<Unit> {
        return try {
            requireUserId()
            db.collection("calls").document(callId).update(
                mapOf(
                    "status" to status.wire,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }
    }

    suspend fun addIceCandidate(
        callId: String,
        participantIds: List<String>,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String,
    ): Result<Unit> {
        val candId = "ice_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        return try {
            val uid = requireUserId()
            db.collection("calls").document(callId).collection("candidates").document(candId).set(
                mapOf(
                    "senderId" to uid,
                    "participantIds" to participantIds,
                    "sdpMid" to sdpMid.take(64),
                    "sdpMLineIndex" to sdpMLineIndex,
                    "candidate" to candidate.take(2000),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls/$callId/candidates/$candId")
            Result.failure(e)
        }
    }
}
