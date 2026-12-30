package com.example.data

import com.example.domain.TransportServiceMode
import com.example.domain.TransportServiceModeResolver
import com.example.model.BusSummary
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import com.example.ui.i18n.transportUiStr

data class TransportSyncedPolicy(
    val allowTransportCommunityChat: Boolean = false,
    val allowTransportOfflineGame: Boolean = false,
    val studyToolsEnabled: Boolean = true,
    val uiPattern: String = "AURORA_GLASS",
    val announcementBanner: String = ""
)

data class TransportChecklistResource(
    val id: String,
    val kind: String = "STUDY_CARD",
    val targetAudience: String = "ALL",
    val title: String,
    val routeTag: String,
    val body: String = "",
    val steps: List<String>,
    val authorName: String
)

data class TransportDispatchMessage(
    val id: String,
    val channel: String = "transport",
    val authorName: String,
    val authorRole: String,
    val groupTag: String,
    val message: String,
    val createdAtMs: Long = 0L
)

data class TransportVideoRoom(
    val id: String,
    val topic: String,
    val roomCode: String,
    val joinUrl: String
)

object TransportSuiteCloudSync {

    fun isAudioRoomTopic(topic: String): Boolean =
        topic.contains("[Audio", ignoreCase = true)

    fun roomModeLabel(topic: String, isHindi: Boolean): String = when {
        isAudioRoomTopic(topic) -> transportUiStr(isHindi, "ऑडियो कॉल", "Audio Call")
        topic.contains("[Live", ignoreCase = true) -> transportUiStr(isHindi, "लाइव क्लास", "Live Class")
        else -> transportUiStr(isHindi, "वीडियो कॉल", "Video Call")
    }

    fun resolveLaunchUriString(topic: String, joinUrl: String): String {
        val clean = joinUrl.trim()
        if (clean.isBlank()) return ""
        val parsed = runCatching { android.net.Uri.parse(clean) }.getOrNull() ?: return ""
        val isHttps = parsed.scheme.equals("https", ignoreCase = true) && !parsed.host.isNullOrBlank()
        if (!isHttps) return ""
        return if (isAudioRoomTopic(topic) && !clean.contains("#config.")) {
            "$clean#config.startWithVideoMuted=true"
        } else {
            clean
        }
    }

    private fun dbOrNull(context: android.content.Context?): FirebaseFirestore? = if (context != null) {
        FirebaseRuntime.firestoreOrNull(context)
    } else {
        runCatching { FirebaseFirestore.getInstance() }.getOrNull()
    }

    suspend fun fetchSuitePolicy(orgId: String, context: android.content.Context? = null): Result<TransportSyncedPolicy> {
        if (orgId.isBlank()) return Result.success(TransportSyncedPolicy())
        val db = dbOrNull(context) ?: return Result.failure(IllegalStateException("offline"))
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
                                    allowTransportCommunityChat = snap.getBoolean("allowTransportCommunityChat") ?: false,
                                    allowTransportOfflineGame = snap.getBoolean("allowTransportOfflineGame") ?: false,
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

    suspend fun fetchDriverChecklists(orgId: String, context: android.content.Context? = null): Result<List<TransportChecklistResource>> {
        if (orgId.isBlank()) return Result.success(emptyList())
        val db = dbOrNull(context) ?: return Result.failure(IllegalStateException("offline"))
        return suspendCancellableCoroutine { cont ->
            db.collection("organisations").document(orgId)
                .collection("studyResources")
                .orderBy("createdAtMs", Query.Direction.DESCENDING)
                .limit(24)
                .get()
                .addOnSuccessListener { snap ->
                    if (!cont.isActive) return@addOnSuccessListener
                    val items = snap.documents.mapNotNull { doc ->
                        val audience = doc.getString("targetAudience").orEmpty().uppercase().ifBlank { "ALL" }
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
                            kind = doc.getString("kind").orEmpty().ifBlank { "STUDY_CARD" },
                            targetAudience = audience,
                            title = title,
                            routeTag = doc.getString("subjectOrRoute").orEmpty().ifBlank { "All Routes" },
                            body = body,
                            steps = parsedSteps,
                            authorName = doc.getString("createdByName").orEmpty().ifBlank { "Transport Desk" }
                        )
                    }
                    cont.resume(Result.success(items))
                }
                .addOnFailureListener { err -> if (cont.isActive) cont.resume(Result.failure(err)) }
        }
    }

    suspend fun fetchDispatchMessages(orgId: String, context: android.content.Context? = null): Result<List<TransportDispatchMessage>> {
        if (orgId.isBlank()) return Result.success(emptyList())
        val db = dbOrNull(context) ?: return Result.failure(IllegalStateException("offline"))
        return suspendCancellableCoroutine { cont ->
            db.collection("organisations").document(orgId)
                .collection("communityPosts")
                .orderBy("createdAtMs", Query.Direction.DESCENDING)
                .limit(24)
                .get()
                .addOnSuccessListener { snap ->
                    if (!cont.isActive) return@addOnSuccessListener
                    val items = snap.documents.mapNotNull { doc ->
                        val ch = doc.getString("channel").orEmpty().lowercase()
                        if (ch != "transport" && ch != "campus") return@mapNotNull null
                        val msg = doc.getString("message")?.trim().orEmpty()
                        if (msg.isBlank()) return@mapNotNull null
                        TransportDispatchMessage(
                            id = doc.id,
                            channel = ch,
                            authorName = doc.getString("authorName").orEmpty().ifBlank { "Dispatch" },
                            authorRole = doc.getString("authorRole").orEmpty().ifBlank { "Staff" },
                            groupTag = doc.getString("groupTag").orEmpty().ifBlank { "All Routes" },
                            message = msg,
                            createdAtMs = doc.getLong("createdAtMs") ?: 0L
                        )
                    }.sortedByDescending { it.createdAtMs }
                    cont.resume(Result.success(items))
                }
                .addOnFailureListener { err -> if (cont.isActive) cont.resume(Result.failure(err)) }
        }
    }

    suspend fun fetchActiveVideoRooms(orgId: String, context: android.content.Context? = null): Result<List<TransportVideoRoom>> {
        if (orgId.isBlank()) return Result.success(emptyList())
        val db = dbOrNull(context) ?: return Result.failure(IllegalStateException("offline"))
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

    /**
     * Resolves the joined school/institute's operating mode ([TransportServiceMode]) automatically
     * from Firestore `organisations/{orgId}/schools/{schoolId}`, falling back cleanly to bus/batch
     * route signals when offline or school doc access is restricted.
     */
    suspend fun fetchSyncedServiceMode(
        orgId: String,
        schoolId: String,
        fallbackBus: BusSummary? = null,
        context: android.content.Context? = null
    ): Result<TransportServiceMode> {
        val fallbackMode = TransportServiceModeResolver.inferFromBusSummary(fallbackBus)
        if (orgId.isBlank() || schoolId.isBlank()) {
            return Result.success(fallbackMode)
        }
        val db = dbOrNull(context) ?: return Result.success(fallbackMode)
        return suspendCancellableCoroutine { cont ->
            db.collection("organisations").document(orgId)
                .collection("schools").document(schoolId)
                .get()
                .addOnSuccessListener { snap ->
                    if (!cont.isActive) return@addOnSuccessListener
                    if (!snap.exists()) {
                        cont.resume(Result.success(fallbackMode))
                        return@addOnSuccessListener
                    }
                    val env = snap.getString("institutionEnvironment")
                    val templateKeys = (snap.get("classGroups") as? List<*>)
                        ?.mapNotNull { (it as? Map<*, *>)?.get("templateKey")?.toString() }
                        .orEmpty()
                    cont.resume(
                        Result.success(
                            TransportServiceModeResolver.resolveFromCloudFields(
                                institutionEnvironment = env,
                                classGroupTemplateKeys = templateKeys
                            )
                        )
                    )
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(Result.success(fallbackMode))
                }
        }
    }
}
