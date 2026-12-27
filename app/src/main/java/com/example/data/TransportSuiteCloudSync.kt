package com.example.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

data class TransportSyncedPolicy(
    val allowTransportCommunityChat: Boolean = true,
    val allowTransportOfflineGame: Boolean = true,
    val studyToolsEnabled: Boolean = true,
    val uiPattern: String = "AURORA_GLASS",
    val announcementBanner: String = ""
)

data class TransportChecklistResource(
    val id: String,
    val title: String,
    val routeTag: String,
    val steps: List<String>,
    val authorName: String
)

data class TransportDispatchMessage(
    val id: String,
    val authorName: String,
    val authorRole: String,
    val groupTag: String,
    val message: String
)

data class TransportVideoRoom(
    val id: String,
    val topic: String,
    val roomCode: String,
    val joinUrl: String
)

object TransportSuiteCloudSync {

    private fun currentUid(): String = runCatching {
        FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    }.getOrDefault("")

    private fun dbOrNull(): FirebaseFirestore? = runCatching {
        FirebaseFirestore.getInstance()
    }.getOrNull()

    suspend fun fetchSuitePolicy(orgId: String): Result<TransportSyncedPolicy> {
        if (orgId.isBlank()) return Result.success(TransportSyncedPolicy())
        val db = dbOrNull() ?: return Result.failure(IllegalStateException("offline"))
        return suspendCancellableCoroutine { cont ->
            db.collection("organisations").document(orgId)
                .collection("suitePolicies").document("default")
                .get()
                .addOnSuccessListener { snap ->
                    if (!cont.isActive) return@addOnSuccessListener
                    if (!snap.exists()) {
                        cont.resume(Result.success(TransportSyncedPolicy()))
                    } else {
                        cont.resume(
                            Result.success(
                                TransportSyncedPolicy(
                                    allowTransportCommunityChat = snap.getBoolean("allowTransportCommunityChat") ?: true,
                                    allowTransportOfflineGame = snap.getBoolean("allowTransportOfflineGame") ?: true,
                                    studyToolsEnabled = snap.getBoolean("studyToolsEnabled") ?: true,
                                    uiPattern = snap.getString("uiPattern").orEmpty().ifBlank { "AURORA_GLASS" },
                                    announcementBanner = snap.getString("announcementBanner").orEmpty()
                                )
                            )
                        )
                    }
                }
                .addOnFailureListener { err -> if (cont.isActive) cont.resume(Result.failure(err)) }
        }
    }

    suspend fun fetchDriverChecklists(orgId: String): Result<List<TransportChecklistResource>> {
        if (orgId.isBlank()) return Result.success(emptyList())
        val db = dbOrNull() ?: return Result.failure(IllegalStateException("offline"))
        return suspendCancellableCoroutine { cont ->
            db.collection("organisations").document(orgId)
                .collection("studyResources")
                .orderBy("createdAtMs", Query.Direction.DESCENDING)
                .limit(15)
                .get()
                .addOnSuccessListener { snap ->
                    if (!cont.isActive) return@addOnSuccessListener
                    val items = snap.documents.mapNotNull { doc ->
                        val audience = doc.getString("targetAudience").orEmpty().uppercase()
                        if (audience == "PARENT") return@mapNotNull null
                        val title = doc.getString("title")?.trim().orEmpty()
                        val body = doc.getString("body")?.trim().orEmpty()
                        if (title.isBlank() || body.isBlank()) return@mapNotNull null
                        val parsedSteps = body.split("\n", ";", ",")
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .ifEmpty { listOf(body) }
                        TransportChecklistResource(
                            id = doc.id,
                            title = title,
                            routeTag = doc.getString("subjectOrRoute").orEmpty().ifBlank { "All Routes" },
                            steps = parsedSteps,
                            authorName = doc.getString("createdByName").orEmpty().ifBlank { "Transport Desk" }
                        )
                    }
                    cont.resume(Result.success(items))
                }
                .addOnFailureListener { err -> if (cont.isActive) cont.resume(Result.failure(err)) }
        }
    }

    suspend fun fetchDispatchMessages(orgId: String): Result<List<TransportDispatchMessage>> {
        if (orgId.isBlank()) return Result.success(emptyList())
        val db = dbOrNull() ?: return Result.failure(IllegalStateException("offline"))
        return suspendCancellableCoroutine { cont ->
            db.collection("organisations").document(orgId)
                .collection("communityPosts")
                .orderBy("createdAtMs", Query.Direction.DESCENDING)
                .limit(15)
                .get()
                .addOnSuccessListener { snap ->
                    if (!cont.isActive) return@addOnSuccessListener
                    val items = snap.documents.mapNotNull { doc ->
                        val ch = doc.getString("channel").orEmpty()
                        if (ch != "transport" && ch != "campus") return@mapNotNull null
                        val msg = doc.getString("message")?.trim().orEmpty()
                        if (msg.isBlank()) return@mapNotNull null
                        TransportDispatchMessage(
                            id = doc.id,
                            authorName = doc.getString("authorName").orEmpty().ifBlank { "Dispatch" },
                            authorRole = doc.getString("authorRole").orEmpty().ifBlank { "Staff" },
                            groupTag = doc.getString("groupTag").orEmpty().ifBlank { "All Routes" },
                            message = msg
                        )
                    }
                    cont.resume(Result.success(items))
                }
                .addOnFailureListener { err -> if (cont.isActive) cont.resume(Result.failure(err)) }
        }
    }

    suspend fun publishDispatchMessage(
        orgId: String,
        routeTag: String,
        driverName: String,
        message: String
    ): Result<String> {
        val uid = currentUid()
        if (orgId.isBlank() || uid.isBlank()) return Result.failure(IllegalStateException("Sign in required"))
        val db = dbOrNull() ?: return Result.failure(IllegalStateException("offline"))
        val cleanMsg = message.trim().take(800)
        if (cleanMsg.isBlank()) return Result.failure(IllegalArgumentException("Empty message"))
        val col = db.collection("organisations").document(orgId).collection("communityPosts")
        val docId = col.document().id
        val payload = hashMapOf<String, Any>(
            "channel" to "transport",
            "groupTag" to routeTag.trim().ifBlank { "Route" }.take(60),
            "authorName" to driverName.trim().ifBlank { "Driver" }.take(80),
            "authorRole" to "Driver",
            "authorUid" to uid,
            "message" to cleanMsg,
            "likesCount" to 0L,
            "isCrossSchool" to false,
            "createdAtMs" to System.currentTimeMillis(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        return suspendCancellableCoroutine { cont ->
            col.document(docId).set(payload)
                .addOnSuccessListener { if (cont.isActive) cont.resume(Result.success(docId)) }
                .addOnFailureListener { err -> if (cont.isActive) cont.resume(Result.failure(err)) }
        }
    }

    suspend fun fetchActiveVideoRooms(orgId: String): Result<List<TransportVideoRoom>> {
        if (orgId.isBlank()) return Result.success(emptyList())
        val db = dbOrNull() ?: return Result.failure(IllegalStateException("offline"))
        return suspendCancellableCoroutine { cont ->
            db.collection("organisations").document(orgId)
                .collection("videoRooms")
                .orderBy("createdAtMs", Query.Direction.DESCENDING)
                .limit(6)
                .get()
                .addOnSuccessListener { snap ->
                    if (!cont.isActive) return@addOnSuccessListener
                    val rooms = snap.documents.mapNotNull { doc ->
                        val active = doc.getBoolean("active") ?: true
                        val role = doc.getString("targetRole").orEmpty().uppercase()
                        if (!active || (role != "ALL" && role != "TRANSPORT")) return@mapNotNull null
                        val topic = doc.getString("topic")?.trim().orEmpty()
                        val url = doc.getString("joinUrl")?.trim().orEmpty()
                        if (topic.isBlank() || url.isBlank()) return@mapNotNull null
                        TransportVideoRoom(
                            id = doc.id,
                            topic = topic,
                            roomCode = doc.getString("roomCode").orEmpty(),
                            joinUrl = url
                        )
                    }
                    cont.resume(Result.success(rooms))
                }
                .addOnFailureListener { err -> if (cont.isActive) cont.resume(Result.failure(err)) }
        }
    }
}
