package com.example.data

import com.example.domain.LinkErrorCode
import com.example.domain.LinkErrorMapper
import com.example.domain.LinkFailure
import com.example.domain.PingPolicy
import com.example.domain.TimeProvider
import com.example.model.BusLiveSnapshot
import com.example.model.BusLiveStatusCode
import com.example.model.BusLiveStatusNoteCode
import com.example.model.BusSummary
import com.example.model.LiveTripStatus
import com.example.model.RouteShift
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.security.SecureRandom
import kotlin.math.roundToInt

data class BusLiveStartPayload(
    val orgId: String,
    val busKey: String,
    val driverUid: String,
    val tripId: String,
    val shift: RouteShift,
    val lat: Double,
    val lng: Double,
    val accuracyM: Int,
    val speedKmh: Int? = null,
    val headingDeg: Int? = null,
    val nextStopOrder: Int? = null,
    val atStop: Boolean? = null,
    val startedAtMs: Long,
    val updatedAtMs: Long,
    val statusCode: BusLiveStatusCode = BusLiveStatusCode.RUNNING,
    val statusNoteCode: BusLiveStatusNoteCode? = null
)

data class BusLivePingPayload(
    val orgId: String,
    val busKey: String,
    val driverUid: String,
    val tripId: String,
    val lat: Double,
    val lng: Double,
    val accuracyM: Int,
    val speedKmh: Int? = null,
    val headingDeg: Int? = null,
    val nextStopOrder: Int? = null,
    val atStop: Boolean? = null,
    val updatedAtMs: Long,
    val statusCode: BusLiveStatusCode = BusLiveStatusCode.RUNNING,
    val statusNoteCode: BusLiveStatusNoteCode? = null
)

sealed interface BusLiveWriteResult {
    data object Success : BusLiveWriteResult
    data object OfflineSkipped : BusLiveWriteResult
    data object StaleDiscarded : BusLiveWriteResult
    data class QueuedOfflineEnd(val pending: PendingEndWrite) : BusLiveWriteResult
    data class Failure(val failure: LinkFailure) : BusLiveWriteResult
}

interface BusLiveStore {
    suspend fun getLiveDoc(orgId: String, busKey: String): Map<String, Any?>?
    suspend fun setStartDoc(orgId: String, busKey: String, fields: Map<String, Any>)
    suspend fun updatePingDoc(orgId: String, busKey: String, fields: Map<String, Any>)
    suspend fun updateEndDoc(orgId: String, busKey: String, fields: Map<String, Any>)
}

/**
 * Real Firestore adapter for busLive writes.
 * Note on future 7-day history (T3+ extension point):
 * DO NOT add subcollection/history writes here in T2; only overwrite busLive/{busKey}.
 */
class FirestoreBusLiveStore(
    private val dbProvider: () -> FirebaseFirestore?
) : BusLiveStore {
    private fun docRef(orgId: String, busKey: String) =
        (dbProvider() ?: throw IllegalStateException("FIREBASE_NOT_CONFIGURED"))
            .collection("organisations")
            .document(orgId)
            .collection("busLive")
            .document(busKey)

    override suspend fun getLiveDoc(orgId: String, busKey: String): Map<String, Any?>? {
        val db = dbProvider() ?: return null
        val snap = try {
            db.collection("organisations")
                .document(orgId)
                .collection("busLive")
                .document(busKey)
                .get(Source.SERVER)
                .await()
        } catch (_: Exception) {
            db.collection("organisations")
                .document(orgId)
                .collection("busLive")
                .document(busKey)
                .get()
                .await()
        }
        return if (snap.exists()) snap.data else null
    }

    override suspend fun setStartDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
        docRef(orgId, busKey).set(fields).await()
    }

    override suspend fun updatePingDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
        docRef(orgId, busKey).update(fields).await()
    }

    override suspend fun updateEndDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
        docRef(orgId, busKey).update(fields).await()
    }
}

/**
 * ONLY second file in app/src/main permitted to invoke Firestore write operations (besides DriverLinkRepository.kt).
 * Writes ONLY to organisations/{orgId}/busLive/{busKey}:
 *  (a) startTrip -> set full doc (status = "RUNNING")
 *  (b) sendPing -> update ONLY lat, lng, accuracyM, speedKmh, headingDeg, nextStopOrder, atStop, updatedAtMs, serverTime
 *  (c) endTrip -> update ONLY status = "ENDED", updatedAtMs, serverTime + FieldValue.delete() on location fields.
 */
class BusLiveRepository(
    private val store: BusLiveStore,
    private val timeProvider: TimeProvider,
    private val isOnlineProvider: () -> Boolean,
    private val serverTimestampToken: () -> Any = { FieldValue.serverTimestamp() },
    private val deleteFieldToken: () -> Any = { FieldValue.delete() },
    private val onWritePermissionDenied: (orgId: String, collectionPath: String) -> Unit = { _, _ -> },
    private val contractV11EnabledProvider: () -> Boolean = { false }
) {
    private val writeMutex = Mutex()

    @Volatile
    private var activeTripGeneration: Long = 0L

    @Volatile
    private var activeTripId: String? = null

    suspend fun fetchLiveStatus(orgId: String, busKey: String): Result<BusLiveSnapshot?> {
        if (orgId.isBlank() || busKey.isBlank()) return Result.success(null)
        return try {
            val raw = withTimeout(OPERATION_TIMEOUT_MS) {
                store.getLiveDoc(orgId, busKey)
            }
            Result.success(raw?.let { mapSnapshot(orgId, busKey, it) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "organisations/$orgId/busLive/$busKey")
            Result.failure(e)
        }
    }

    suspend fun startTrip(bus: BusSummary, payload: BusLiveStartPayload): BusLiveWriteResult {
        if (payload.driverUid.isBlank() || payload.driverUid !in bus.driverUids) {
            return BusLiveWriteResult.Failure(
                LinkErrorMapper.fromLinkStatus(LinkErrorCode.PERMISSION_DENIED, "DRIVER_NOT_LINKED")
            )
        }
        if (payload.orgId != bus.orgId || payload.busKey != bus.busKey) {
            return BusLiveWriteResult.Failure(
                LinkErrorMapper.fromLinkStatus(LinkErrorCode.WRONG_ORG, "BUS_ORG_MISMATCH")
            )
        }
        if (!PingPolicy.isValidCoordinate(payload.lat, payload.lng) || payload.accuracyM !in 0..1000) {
            return BusLiveWriteResult.Failure(
                LinkErrorMapper.fromLinkStatus(LinkErrorCode.UNKNOWN, "INVALID_START_LOCATION")
            )
        }
        if (!isOnlineProvider()) {
            return BusLiveWriteResult.Failure(LinkErrorMapper.fromLinkStatus(LinkErrorCode.OFFLINE))
        }

        val docFields = buildStartFields(payload)
        return writeMutex.withLock {
            try {
                withTimeout(OPERATION_TIMEOUT_MS) {
                    store.setStartDoc(payload.orgId, payload.busKey, docFields)
                }
                activeTripGeneration++
                activeTripId = payload.tripId
                BusLiveWriteResult.Success
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, "organisations/${payload.orgId}/busLive/${payload.busKey}")
                val failure = FirestoreThrowableMapper.fromWriteThrowable(e)
                if (failure.code == LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP) {
                    onWritePermissionDenied(payload.orgId, "organisations/{orgId}/busLive")
                }
                BusLiveWriteResult.Failure(failure)
            }
        }
    }

    suspend fun sendPing(
        bus: BusSummary,
        payload: BusLivePingPayload,
        expectedGeneration: Long? = null
    ): BusLiveWriteResult {
        if (payload.driverUid.isBlank() || payload.driverUid !in bus.driverUids) {
            return BusLiveWriteResult.Failure(
                LinkErrorMapper.fromLinkStatus(LinkErrorCode.PERMISSION_DENIED, "DRIVER_NOT_LINKED")
            )
        }
        if (!PingPolicy.isValidCoordinate(payload.lat, payload.lng) || payload.accuracyM !in 0..1000) {
            return BusLiveWriteResult.Failure(
                LinkErrorMapper.fromLinkStatus(LinkErrorCode.UNKNOWN, "INVALID_PING_BOUNDS")
            )
        }
        // Offline: NEVER queue stale pings into Firestore offline cache
        if (!isOnlineProvider()) {
            return BusLiveWriteResult.OfflineSkipped
        }

        // Reject if trip already ended or generation changed
        val currentId = activeTripId
        if (currentId != null && currentId != payload.tripId) {
            return BusLiveWriteResult.StaleDiscarded
        }
        if (expectedGeneration != null && expectedGeneration != activeTripGeneration) {
            return BusLiveWriteResult.StaleDiscarded
        }

        val fields = buildPingFields(payload)
        if (!writeMutex.tryLock()) {
            // Another write or end-trip is executing right now; skip stale concurrent ping
            return BusLiveWriteResult.StaleDiscarded
        }
        return try {
            val activeNow = activeTripId
            if ((activeNow != null && activeNow != payload.tripId) ||
                (expectedGeneration != null && expectedGeneration != activeTripGeneration) ||
                !isOnlineProvider()
            ) {
                if (!isOnlineProvider()) BusLiveWriteResult.OfflineSkipped else BusLiveWriteResult.StaleDiscarded
            } else {
                withTimeout(PING_TIMEOUT_MS) {
                    store.updatePingDoc(payload.orgId, payload.busKey, fields)
                }
                BusLiveWriteResult.Success
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "organisations/${payload.orgId}/busLive/${payload.busKey}")
            val failure = FirestoreThrowableMapper.fromWriteThrowable(e)
            if (failure.code == LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP) {
                onWritePermissionDenied(payload.orgId, "organisations/{orgId}/busLive")
            }
            BusLiveWriteResult.Failure(failure)
        } finally {
            writeMutex.unlock()
        }
    }

    suspend fun endTrip(
        orgId: String,
        busKey: String,
        driverUid: String,
        busDriverUids: List<String>,
        tripId: String
    ): BusLiveWriteResult {
        if (driverUid.isBlank() || driverUid !in busDriverUids) {
            return BusLiveWriteResult.Failure(
                LinkErrorMapper.fromLinkStatus(LinkErrorCode.PERMISSION_DENIED, "DRIVER_NOT_LINKED")
            )
        }
        val nowMs = timeProvider.nowMs()
        // Advance generation and clear activeTripId immediately so no queued coroutine ping can fire after end
        return writeMutex.withLock {
            activeTripGeneration++
            activeTripId = null

            val fields = buildEndFields(nowMs)
            if (!isOnlineProvider()) {
                return@withLock BusLiveWriteResult.QueuedOfflineEnd(
                    PendingEndWrite(
                        orgId = orgId,
                        busKey = busKey,
                        driverUid = driverUid,
                        tripId = tripId,
                        updatedAtMs = nowMs
                    )
                )
            }

            var lastError: Exception? = null
            for (delayMs in END_BACKOFF_MS) {
                if (delayMs > 0L) delay(delayMs)
                if (!isOnlineProvider()) {
                    return@withLock BusLiveWriteResult.QueuedOfflineEnd(
                        PendingEndWrite(orgId, busKey, driverUid, tripId, nowMs)
                    )
                }
                try {
                    withTimeout(OPERATION_TIMEOUT_MS) {
                        store.updateEndDoc(orgId, busKey, fields)
                    }
                    return@withLock BusLiveWriteResult.Success
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                    handleFirestoreError(e, OperationType.UPDATE, "organisations/$orgId/busLive/$busKey")
                    val immediate = FirestoreThrowableMapper.fromWriteThrowable(e)
                    if (immediate.code == LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP) {
                        onWritePermissionDenied(orgId, "organisations/{orgId}/busLive")
                        return@withLock BusLiveWriteResult.Failure(immediate)
                    }
                    if (isPermanentEndTripFailure(immediate)) {
                        return@withLock BusLiveWriteResult.Failure(immediate)
                    }
                }
            }

            // Network/transient failure after retries -> queue single pending end write;
            // permanent error -> surface Failure immediately without offline queuing.
            val err = lastError
            val mapped = err?.let { FirestoreThrowableMapper.fromWriteThrowable(it) }
                ?: LinkErrorMapper.fromLinkStatus(LinkErrorCode.UNKNOWN)
            if (!isPermanentEndTripFailure(mapped)) {
                BusLiveWriteResult.QueuedOfflineEnd(
                    PendingEndWrite(orgId, busKey, driverUid, tripId, nowMs)
                )
            } else {
                BusLiveWriteResult.Failure(mapped)
            }
        }
    }

    suspend fun flushPendingEndWrite(pending: PendingEndWrite, busDriverUids: List<String>): BusLiveWriteResult {
        return endTrip(
            orgId = pending.orgId,
            busKey = pending.busKey,
            driverUid = pending.driverUid,
            busDriverUids = busDriverUids,
            tripId = pending.tripId
        )
    }

    fun currentGeneration(): Long = activeTripGeneration

    fun markExternalTripSession(tripId: String?) {
        activeTripGeneration++
        activeTripId = tripId
    }

    fun buildStartFields(
        payload: BusLiveStartPayload,
        includeContractV11: Boolean = contractV11EnabledProvider()
    ): Map<String, Any> {
        val map = LinkedHashMap<String, Any>()
        map["schemaVersion"] = 1
        map["orgId"] = payload.orgId
        map["busKey"] = payload.busKey
        map["driverUid"] = payload.driverUid
        map["tripId"] = payload.tripId
        map["shift"] = payload.shift.name
        map["status"] = STATUS_RUNNING
        map["lat"] = payload.lat
        map["lng"] = payload.lng
        map["accuracyM"] = payload.accuracyM.coerceIn(0, 1000)
        payload.speedKmh?.let { map["speedKmh"] = it.coerceIn(0, 150) }
        payload.headingDeg?.let { map["headingDeg"] = it.coerceIn(0, 359) }
        payload.nextStopOrder?.let { map["nextStopOrder"] = it }
        payload.atStop?.let { map["atStop"] = it }
        map["startedAtMs"] = payload.startedAtMs
        map["updatedAtMs"] = payload.updatedAtMs
        map["serverTime"] = serverTimestampToken()
        if (includeContractV11) {
            val safeCode = BusLiveStatusCode.sanitizeActive(payload.statusCode)
            map["statusCode"] = safeCode.name
            BusLiveStatusNoteCode.sanitize(safeCode, payload.statusNoteCode)?.let {
                map["statusNoteCode"] = it.name
            }
        }
        return map
    }

    fun buildPingFields(
        payload: BusLivePingPayload,
        includeContractV11: Boolean = contractV11EnabledProvider()
    ): Map<String, Any> {
        val map = LinkedHashMap<String, Any>()
        map["lat"] = payload.lat
        map["lng"] = payload.lng
        map["accuracyM"] = payload.accuracyM.coerceIn(0, 1000)
        payload.speedKmh?.let { map["speedKmh"] = it.coerceIn(0, 150) }
        payload.headingDeg?.let { map["headingDeg"] = it.coerceIn(0, 359) }
        payload.nextStopOrder?.let { map["nextStopOrder"] = it }
        payload.atStop?.let { map["atStop"] = it }
        map["updatedAtMs"] = payload.updatedAtMs
        map["serverTime"] = serverTimestampToken()
        if (includeContractV11) {
            val safeCode = BusLiveStatusCode.sanitizeActive(payload.statusCode)
            map["statusCode"] = safeCode.name
            val safeNote = BusLiveStatusNoteCode.sanitize(safeCode, payload.statusNoteCode)
            map["statusNoteCode"] = safeNote?.name ?: deleteFieldToken()
        }
        return map
    }

    /**
     * Explicit choice documented in docs/DRIVER_DATA_CONTRACT_V1.md and docs/BUS_CONTRACT_V1_1_ADOPTION.md:
     * On ENDED, remove transient telemetry fields via FieldValue.delete() so no stale coordinates remain.
     * With v1.1 enabled, writes `statusCode = "ENDED"` and deletes `statusNoteCode` so the resulting
     * ENDED document contains exactly the 10 legacy keys + `statusCode` (11 keys total).
     */
    fun buildEndFields(
        updatedAtMs: Long,
        includeContractV11: Boolean = contractV11EnabledProvider()
    ): Map<String, Any> {
        val map = LinkedHashMap<String, Any>()
        val deleteToken = deleteFieldToken()
        map["status"] = STATUS_ENDED
        map["updatedAtMs"] = updatedAtMs
        map["serverTime"] = serverTimestampToken()
        map["lat"] = deleteToken
        map["lng"] = deleteToken
        map["accuracyM"] = deleteToken
        map["speedKmh"] = deleteToken
        map["headingDeg"] = deleteToken
        map["nextStopOrder"] = deleteToken
        map["atStop"] = deleteToken
        if (includeContractV11) {
            map["statusCode"] = STATUS_ENDED
            map["statusNoteCode"] = deleteToken
        }
        return map
    }

    private fun mapSnapshot(orgId: String, busKey: String, raw: Map<String, Any?>): BusLiveSnapshot {
        val statusRaw = (raw["status"] as? String)?.trim()?.uppercase()
        val status = when (statusRaw) {
            STATUS_RUNNING -> LiveTripStatus.RUNNING
            STATUS_ENDED -> LiveTripStatus.ENDED
            else -> LiveTripStatus.UNKNOWN
        }
        val shiftRaw = (raw["shift"] as? String)?.trim()?.uppercase()
        val shift = enumValues<RouteShift>().firstOrNull { it.name == shiftRaw } ?: RouteShift.BOTH
        val updatedAtMs = (raw["updatedAtMs"] as? Number)?.toLong()
        val startedAtMs = (raw["startedAtMs"] as? Number)?.toLong()
        val nextStopOrder = (raw["nextStopOrder"] as? Number)?.toDouble()?.roundToInt()
        val atStop = raw["atStop"] as? Boolean
        return BusLiveSnapshot(
            busKey = (raw["busKey"] as? String)?.takeIf { it.isNotBlank() } ?: busKey,
            orgId = (raw["orgId"] as? String)?.takeIf { it.isNotBlank() } ?: orgId,
            driverUid = (raw["driverUid"] as? String).orEmpty(),
            tripId = (raw["tripId"] as? String).orEmpty(),
            shift = shift,
            status = status,
            updatedAtMs = updatedAtMs,
            startedAtMs = startedAtMs,
            nextStopOrder = nextStopOrder,
            atStop = atStop
        )
    }

    companion object {
        const val STATUS_RUNNING = "RUNNING"
        const val STATUS_ENDED = "ENDED"
        private const val OPERATION_TIMEOUT_MS = 10_000L
        private const val PING_TIMEOUT_MS = 8_000L
        private val END_BACKOFF_MS = longArrayOf(0L, 400L, 1_200L)
        private const val TRIP_ID_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val RANDOM = SecureRandom()

        fun isPermanentEndTripFailure(failure: LinkFailure): Boolean {
            return when (failure.code) {
                LinkErrorCode.OFFLINE,
                LinkErrorCode.TIMEOUT -> false
                LinkErrorCode.PERMISSION_DENIED,
                LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP,
                LinkErrorCode.UNAUTHENTICATED,
                LinkErrorCode.DRIVER_LIMIT_REACHED,
                LinkErrorCode.BUS_NOT_FOUND,
                LinkErrorCode.INVALID_TOKEN,
                LinkErrorCode.WRONG_ORG,
                LinkErrorCode.CODE_NOT_FOUND,
                LinkErrorCode.CODE_EXPIRED,
                LinkErrorCode.CODE_USED_UP,
                LinkErrorCode.CODE_REVOKED,
                LinkErrorCode.ALREADY_LINKED,
                LinkErrorCode.BARE_CODE_NO_ORG -> true
                LinkErrorCode.UNKNOWN -> {
                    val diag = failure.diagnosticCode.uppercase()
                    diag.startsWith("FIRESTORE_INVALID_ARGUMENT") ||
                        diag.startsWith("FIRESTORE_UNIMPLEMENTED") ||
                        diag.startsWith("FIRESTORE_OUT_OF_RANGE") ||
                        diag.startsWith("FIRESTORE_DATA_LOSS") ||
                        diag == "DRIVER_NOT_LINKED" ||
                        diag == "FIREBASE_NOT_CONFIGURED"
                }
            }
        }

        fun generateTripId(): String {
            val sb = StringBuilder(12)
            repeat(12) {
                sb.append(TRIP_ID_ALPHABET[RANDOM.nextInt(TRIP_ID_ALPHABET.length)])
            }
            return sb.toString()
        }

        /**
         * Publishes a driver dispatch/delay update to `organisations/{orgId}/communityPosts`
         * inside the whitelisted [BusLiveRepository] writer so all Firestore writes stay centralized.
         */
        suspend fun publishDispatchMessage(
            orgId: String,
            routeTag: String,
            driverName: String,
            message: String,
            context: android.content.Context? = null
        ): Result<String> {
            val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid.orEmpty() }.getOrDefault("")
            if (orgId.isBlank() || uid.isBlank()) {
                return Result.failure(IllegalStateException("Sign in required"))
            }
            val db = if (context != null) {
                FirebaseRuntime.firestoreOrNull(context)
            } else {
                runCatching { FirebaseFirestore.getInstance() }.getOrNull()
            } ?: return Result.failure(IllegalStateException("offline"))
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
    }
}
