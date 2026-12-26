package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.BusTripMapper
import com.example.domain.IstDateClassifier
import com.example.domain.LinkErrorCode
import com.example.domain.TimeProvider
import com.example.model.BusContractCaps
import com.example.model.BusTripSummary
import com.example.model.RouteShift
import com.example.model.StopArrivalRecord
import com.example.model.TripEndedBy
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date
import kotlin.math.roundToLong

private val Context.tripHistoryDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "bus_trip_history_cache"
)

data class TripHistoryDiagnostics(
    val pendingTripsCount: Int = 0,
    val totalTripsWritten: Int = 0,
    val lastSyncTimeMs: Long? = null,
    val lastErrorCode: String? = null,
    val isPausedForAccess: Boolean = false,
    val trimmedCount: Int = 0
)

interface BusTripStore {
    suspend fun createTripSummary(orgId: String, docId: String, fields: Map<String, Any>)
    suspend fun fetchRecentTrips(
        orgId: String,
        busKey: String,
        cutoffDateIso: String
    ): List<Pair<String, Map<String, Any?>>>
}

/**
 * Real Firestore adapter for organisations/{orgId}/busTrips/{busKey}_{tripId}.
 */
class FirestoreBusTripStore(
    private val dbProvider: () -> FirebaseFirestore?
) : BusTripStore {

    override suspend fun createTripSummary(orgId: String, docId: String, fields: Map<String, Any>) {
        val db = dbProvider() ?: throw IllegalStateException("FIREBASE_NOT_CONFIGURED")
        db.collection("organisations")
            .document(orgId)
            .collection("busTrips")
            .document(docId)
            .set(fields)
            .await()
    }

    override suspend fun fetchRecentTrips(
        orgId: String,
        busKey: String,
        cutoffDateIso: String
    ): List<Pair<String, Map<String, Any?>>> {
        val db = dbProvider() ?: return emptyList()
        val query = db.collection("organisations")
            .document(orgId)
            .collection("busTrips")
            .whereEqualTo("busKey", busKey)
            .whereGreaterThanOrEqualTo("date", cutoffDateIso)
            .orderBy("date", Query.Direction.DESCENDING)
            .limit(30)
        val snap = try {
            query.get(Source.SERVER).await()
        } catch (_: Exception) {
            query.get().await()
        }
        return snap.documents.map { it.id to it.data.orEmpty() }
    }
}

interface TripHistoryLocalStore {
    suspend fun loadPendingTrips(): List<BusTripSummary>
    suspend fun savePendingTrips(trips: List<BusTripSummary>)
    suspend fun loadCachedHistory(busKey: String): List<BusTripSummary>
    suspend fun saveCachedHistory(busKey: String, trips: List<BusTripSummary>)
    suspend fun loadMeta(): Triple<Int, Long?, String?>
    suspend fun saveMeta(totalWritten: Int, lastSyncMs: Long?, lastError: String?)
    suspend fun loadTrimmedCount(): Int = 0
    suspend fun saveTrimmedCount(count: Int) {}
    suspend fun clearAll()
}

class InMemoryTripHistoryLocalStore : TripHistoryLocalStore {
    private var pending: List<BusTripSummary> = emptyList()
    private val cachedByBus = LinkedHashMap<String, List<BusTripSummary>>()
    private var totalWritten: Int = 0
    private var lastSyncMs: Long? = null
    private var lastError: String? = null
    private var trimmedCount: Int = 0

    override suspend fun loadPendingTrips(): List<BusTripSummary> = pending

    override suspend fun savePendingTrips(trips: List<BusTripSummary>) {
        pending = trips
    }

    override suspend fun loadCachedHistory(busKey: String): List<BusTripSummary> =
        cachedByBus[busKey].orEmpty()

    override suspend fun saveCachedHistory(busKey: String, trips: List<BusTripSummary>) {
        cachedByBus[busKey] = trips
    }

    override suspend fun loadMeta(): Triple<Int, Long?, String?> =
        Triple(totalWritten, lastSyncMs, lastError)

    override suspend fun saveMeta(totalWritten: Int, lastSyncMs: Long?, lastError: String?) {
        this.totalWritten = totalWritten
        this.lastSyncMs = lastSyncMs
        this.lastError = lastError
    }

    override suspend fun loadTrimmedCount(): Int = trimmedCount

    override suspend fun saveTrimmedCount(count: Int) {
        this.trimmedCount = count.coerceAtLeast(0)
    }

    override suspend fun clearAll() {
        pending = emptyList()
        cachedByBus.clear()
        totalWritten = 0
        lastSyncMs = null
        lastError = null
        trimmedCount = 0
    }
}

class DataStoreTripHistoryLocalStore internal constructor(
    private val store: DataStore<Preferences>
) : TripHistoryLocalStore {
    constructor(context: Context) : this(context.applicationContext.tripHistoryDataStore)

    override suspend fun loadPendingTrips(): List<BusTripSummary> {
        val raw = store.data.first()[KEY_PENDING_TRIPS] ?: return emptyList()
        return decodeTripList(raw)
    }

    override suspend fun savePendingTrips(trips: List<BusTripSummary>) {
        val encoded = encodeTripList(trips)
        store.edit { prefs -> prefs[KEY_PENDING_TRIPS] = encoded }
    }

    override suspend fun loadCachedHistory(busKey: String): List<BusTripSummary> {
        val prefs = store.data.first()
        if (prefs[KEY_CACHED_BUS_KEY] != busKey) return emptyList()
        val raw = prefs[KEY_CACHED_TRIPS] ?: return emptyList()
        return decodeTripList(raw)
    }

    override suspend fun saveCachedHistory(busKey: String, trips: List<BusTripSummary>) {
        val encoded = encodeTripList(trips.take(30))
        store.edit { prefs ->
            prefs[KEY_CACHED_BUS_KEY] = busKey
            prefs[KEY_CACHED_TRIPS] = encoded
        }
    }

    override suspend fun loadMeta(): Triple<Int, Long?, String?> {
        val prefs = store.data.first()
        return Triple(
            prefs[KEY_TOTAL_WRITTEN] ?: 0,
            prefs[KEY_LAST_SYNC_MS]?.takeIf { it > 0L },
            prefs[KEY_LAST_ERROR]?.takeIf { it.isNotBlank() }
        )
    }

    override suspend fun saveMeta(totalWritten: Int, lastSyncMs: Long?, lastError: String?) {
        store.edit { prefs ->
            prefs[KEY_TOTAL_WRITTEN] = totalWritten
            if (lastSyncMs != null) prefs[KEY_LAST_SYNC_MS] = lastSyncMs else prefs.remove(KEY_LAST_SYNC_MS)
            if (!lastError.isNullOrBlank()) prefs[KEY_LAST_ERROR] = lastError else prefs.remove(KEY_LAST_ERROR)
        }
    }

    override suspend fun loadTrimmedCount(): Int =
        (store.data.first()[KEY_TRIMMED_COUNT] ?: 0).coerceAtLeast(0)

    override suspend fun saveTrimmedCount(count: Int) {
        store.edit { prefs -> prefs[KEY_TRIMMED_COUNT] = count.coerceAtLeast(0) }
    }

    override suspend fun clearAll() {
        store.edit { prefs -> prefs.clear() }
    }

    private fun encodeTripList(trips: List<BusTripSummary>): String = encodeTripListJson(trips)

    private fun decodeTripList(raw: String): List<BusTripSummary> = try {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val shift = enumValues<RouteShift>()
                    .firstOrNull { it.name == obj.optString("shift") } ?: RouteShift.MORNING
                val endedBy = enumValues<TripEndedBy>()
                    .firstOrNull { it.name == obj.optString("endedBy") } ?: TripEndedBy.DRIVER
                val stopsArr = obj.optJSONArray("stopsReached")
                val stops = mutableListOf<StopArrivalRecord>()
                if (stopsArr != null) {
                    for (j in 0 until stopsArr.length()) {
                        val sObj = stopsArr.optJSONObject(j) ?: continue
                        stops += StopArrivalRecord(
                            order = sObj.optInt("order"),
                            arrivedAtMs = sObj.optLong("arrivedAtMs"),
                            departedAtMs = if (sObj.has("departedAtMs") && !sObj.isNull("departedAtMs")) {
                                sObj.optLong("departedAtMs")
                            } else {
                                null
                            }
                        )
                    }
                }
                add(
                    BusTripSummary(
                        orgId = obj.optString("orgId"),
                        busKey = obj.optString("busKey"),
                        tripId = obj.optString("tripId"),
                        driverUid = obj.optString("driverUid"),
                        shift = shift,
                        date = obj.optString("date"),
                        startedAtMs = obj.optLong("startedAtMs"),
                        endedAtMs = obj.optLong("endedAtMs"),
                        endedBy = endedBy,
                        distanceKm = obj.optDouble("distanceKm", 0.0),
                        pingsSent = obj.optInt("pingsSent", 0),
                        stopsReached = stops,
                        boardedCount = obj.optInt("boardedCount", 0),
                        droppedCount = obj.optInt("droppedCount", 0),
                        absentCount = obj.optInt("absentCount", 0),
                        expireAtMs = obj.optLong("expireAtMs", 0L),
                        isPendingUpload = obj.optBoolean("isPendingUpload", false),
                        hasStopCoordinates = obj.optBoolean("hasStopCoordinates", stops.isNotEmpty()),
                        includeExpireAtTimestamp = obj.optBoolean("includeExpireAtTimestamp", false)
                    )
                )
            }
        }
    } catch (_: Exception) {
        emptyList()
    }

    companion object {
        private val KEY_PENDING_TRIPS = stringPreferencesKey("pending_trips_json")
        private val KEY_CACHED_BUS_KEY = stringPreferencesKey("cached_bus_key")
        private val KEY_CACHED_TRIPS = stringPreferencesKey("cached_trips_json")
        private val KEY_TOTAL_WRITTEN = intPreferencesKey("total_trips_written")
        private val KEY_LAST_SYNC_MS = longPreferencesKey("trips_last_sync_ms")
        private val KEY_LAST_ERROR = stringPreferencesKey("trips_last_error")
        private val KEY_TRIMMED_COUNT = intPreferencesKey("trips_trimmed_count")

        internal fun encodeTripJsonObject(trip: BusTripSummary): JSONObject =
            JSONObject().apply {
                put("orgId", trip.orgId)
                put("busKey", trip.busKey)
                put("tripId", trip.tripId)
                put("driverUid", trip.driverUid)
                put("shift", trip.shift.name)
                put("date", trip.date)
                put("startedAtMs", trip.startedAtMs)
                put("endedAtMs", trip.endedAtMs)
                put("endedBy", trip.endedBy.name)
                put("distanceKm", trip.distanceKm)
                put("pingsSent", trip.pingsSent)
                put("boardedCount", trip.boardedCount)
                put("droppedCount", trip.droppedCount)
                put("absentCount", trip.absentCount)
                put("expireAtMs", trip.expireAtMs)
                put("isPendingUpload", trip.isPendingUpload)
                put("hasStopCoordinates", trip.hasStopCoordinates)
                put("includeExpireAtTimestamp", trip.includeExpireAtTimestamp)
                val stopsArr = JSONArray()
                for (stop in trip.stopsReached) {
                    stopsArr.put(
                        JSONObject().apply {
                            put("order", stop.order)
                            put("arrivedAtMs", stop.arrivedAtMs)
                            stop.departedAtMs?.let { put("departedAtMs", it) }
                        }
                    )
                }
                put("stopsReached", stopsArr)
            }

        internal fun encodeTripListJson(trips: List<BusTripSummary>): String {
            val arr = JSONArray()
            for (trip in trips) {
                arr.put(encodeTripJsonObject(trip))
            }
            return arr.toString()
        }
    }
}

/**
 * Whitelisted Firestore writer #4 for organisations/{orgId}/busTrips/{busKey}_{tripId}.
 * CREATE-only once per trip (idempotent by deterministic docId {busKey}_{tripId}),
 * offline-queued via DataStore with entry + 1 MB UTF-8 size bounds, and single-get 7-day history query.
 */
class BusTripRepository(
    private val store: BusTripStore,
    private val localStore: TripHistoryLocalStore,
    private val timeProvider: TimeProvider,
    private val isOnlineProvider: () -> Boolean,
    private val serverTimestampToken: () -> Any = { FieldValue.serverTimestamp() },
    private val writeExpireAtTimestampProvider: () -> Boolean = { false },
    private val timestampFactory: (Long) -> Any = { ms -> Timestamp(Date(ms)) },
    private val isUploadPausedProvider: () -> Boolean = { false },
    private val onWritePermissionDenied: (orgId: String, collectionPath: String) -> Unit = { _, _ -> },
    private val contractV11EnabledProvider: () -> Boolean = { false },
    private val activeTripIdProvider: () -> String? = { null },
    private val maxPendingTrips: Int = DEFAULT_MAX_PENDING_TRIPS,
    private val maxPendingBytes: Int = DEFAULT_MAX_PENDING_BYTES
) {
    private val mutex = Mutex()

    private val _diagnostics = MutableStateFlow(TripHistoryDiagnostics())
    val diagnostics: StateFlow<TripHistoryDiagnostics> = _diagnostics.asStateFlow()

    suspend fun initializeDiagnostics() {
        mutex.withLock {
            val loaded = localStore.loadPendingTrips()
            val bounded = applyQueueBoundsLocked(loaded)
            if (bounded.size != loaded.size) {
                localStore.savePendingTrips(bounded)
            }
            val (total, lastSync, lastErr) = localStore.loadMeta()
            val trimmed = localStore.loadTrimmedCount()
            _diagnostics.value = TripHistoryDiagnostics(
                pendingTripsCount = bounded.size,
                totalTripsWritten = total,
                lastSyncTimeMs = lastSync,
                lastErrorCode = lastErr,
                isPausedForAccess = isUploadPausedProvider(),
                trimmedCount = trimmed
            )
        }
    }

    /**
     * Records a completed trip summary locally and attempts an immediate CREATE upload to Firestore.
     * If offline or network fails, queues it in DataStore so subsequent online launches flush idempotently.
     */
    suspend fun submitCompletedTrip(summary: BusTripSummary): BusTripSummary = mutex.withLock {
        val pendingList = localStore.loadPendingTrips().associateBy { it.docId }.toMutableMap()
        val prev = pendingList[summary.docId]
        val withPendingFlag = summary.copy(
            isPendingUpload = true,
            includeExpireAtTimestamp = prev?.includeExpireAtTimestamp ?: writeExpireAtTimestampProvider()
        )
        pendingList[withPendingFlag.docId] = withPendingFlag
        val bounded = applyQueueBoundsLocked(pendingList.values.toList())
        localStore.savePendingTrips(bounded)
        prependToLocalCacheLocked(withPendingFlag)
        _diagnostics.value = _diagnostics.value.copy(
            pendingTripsCount = bounded.size,
            isPausedForAccess = isUploadPausedProvider(),
            trimmedCount = localStore.loadTrimmedCount()
        )

        if (isOnlineProvider() && !isUploadPausedProvider()) {
            flushPendingLocked()
            val stillPending = localStore.loadPendingTrips().any { it.docId == withPendingFlag.docId }
            return@withLock withPendingFlag.copy(isPendingUpload = stillPending)
        }
        return@withLock withPendingFlag
    }

    suspend fun flushPendingTrips(): Boolean = mutex.withLock {
        if (!isOnlineProvider()) return@withLock false
        if (isUploadPausedProvider()) {
            _diagnostics.value = _diagnostics.value.copy(isPausedForAccess = true)
            return@withLock false
        }
        flushPendingLocked()
    }

    suspend fun loadCachedHistory(busKey: String): List<BusTripSummary> = mutex.withLock {
        val pending = localStore.loadPendingTrips().filter { it.busKey == busKey }
        val cached = localStore.loadCachedHistory(busKey)
        mergeTripsDescending(pending, cached)
    }

    suspend fun fetch7DayHistory(orgId: String, busKey: String): Result<List<BusTripSummary>> {
        if (orgId.isBlank() || busKey.isBlank()) return Result.success(emptyList())
        val today = IstDateClassifier.todayIst(timeProvider.nowMs())
        val cutoffIso = IstDateClassifier.addDays(today, -6).toIsoString()
        return try {
            val raw = withTimeout(OPERATION_TIMEOUT_MS) {
                store.fetchRecentTrips(orgId, busKey, cutoffIso)
            }
            val parsed = raw.mapNotNull { (docId, map) ->
                BusTripMapper.map(docId, map, fallbackOrgId = orgId, fallbackBusKey = busKey)
            }
            mutex.withLock {
                val pending = localStore.loadPendingTrips().filter { it.busKey == busKey }
                val merged = mergeTripsDescending(pending, parsed)
                localStore.saveCachedHistory(busKey, merged)
                val meta = localStore.loadMeta()
                val nowMs = timeProvider.nowMs()
                localStore.saveMeta(meta.first, nowMs, null)
                _diagnostics.value = _diagnostics.value.copy(
                    lastSyncTimeMs = nowMs,
                    lastErrorCode = null
                )
                Result.success(merged)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "organisations/$orgId/busTrips")
            val failure = FirestoreThrowableMapper.fromThrowable(e)
            _diagnostics.value = _diagnostics.value.copy(lastErrorCode = failure.diagnosticCode)
            Result.failure(e)
        }
    }

    suspend fun clearAllLocal() = mutex.withLock {
        localStore.clearAll()
        _diagnostics.value = TripHistoryDiagnostics()
    }

    private suspend fun flushPendingLocked(): Boolean {
        val pending = localStore.loadPendingTrips()
        if (pending.isEmpty()) {
            _diagnostics.value = _diagnostics.value.copy(
                pendingTripsCount = 0,
                isPausedForAccess = isUploadPausedProvider()
            )
            return true
        }
        if (isUploadPausedProvider()) {
            _diagnostics.value = _diagnostics.value.copy(
                pendingTripsCount = pending.size,
                isPausedForAccess = true
            )
            return false
        }

        val remaining = mutableListOf<BusTripSummary>()
        var uploadedAny = false
        var lastErr: String? = null
        var pausedByPermission = false
        var (totalWritten, lastSyncMs, _) = localStore.loadMeta()

        for (index in pending.indices) {
            val trip = pending[index]
            if (!isOnlineProvider()) {
                remaining += trip
                continue
            }
            try {
                withTimeout(OPERATION_TIMEOUT_MS) {
                    store.createTripSummary(trip.orgId, trip.docId, buildTripCreateFields(trip))
                }
                uploadedAny = true
                totalWritten++
                lastSyncMs = timeProvider.nowMs()
                markUploadedInCacheLocked(trip.copy(isPendingUpload = false))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val firestoreEx = e as? FirebaseFirestoreException
                if (firestoreEx?.code == FirebaseFirestoreException.Code.ALREADY_EXISTS) {
                    uploadedAny = true
                    markUploadedInCacheLocked(trip.copy(isPendingUpload = false))
                } else {
                    val failure = FirestoreThrowableMapper.fromWriteThrowable(e)
                    lastErr = failure.diagnosticCode
                    handleFirestoreError(
                        e,
                        OperationType.CREATE,
                        "organisations/${trip.orgId}/busTrips/${trip.docId}"
                    )
                    if (failure.code == LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP ||
                        failure.code == LinkErrorCode.PERMISSION_DENIED
                    ) {
                        pausedByPermission = true
                        onWritePermissionDenied(trip.orgId, "organisations/{orgId}/busTrips")
                        remaining += trip
                        for (restIndex in (index + 1) until pending.size) {
                            remaining += pending[restIndex]
                        }
                        break
                    } else {
                        remaining += trip
                    }
                }
            }
        }

        localStore.savePendingTrips(remaining)
        localStore.saveMeta(totalWritten, lastSyncMs, if (remaining.isEmpty()) null else lastErr)
        _diagnostics.value = TripHistoryDiagnostics(
            pendingTripsCount = remaining.size,
            totalTripsWritten = totalWritten,
            lastSyncTimeMs = lastSyncMs,
            lastErrorCode = if (remaining.isEmpty()) null else lastErr,
            isPausedForAccess = pausedByPermission || isUploadPausedProvider(),
            trimmedCount = localStore.loadTrimmedCount()
        )
        return uploadedAny || remaining.isEmpty()
    }

    private suspend fun applyQueueBoundsLocked(input: List<BusTripSummary>): List<BusTripSummary> {
        val result = boundPendingTrips(
            trips = input,
            activeTripId = activeTripIdProvider(),
            maxEntries = maxPendingTrips,
            maxBytes = maxPendingBytes
        )
        if (result.evictedCount > 0) {
            val prevTrimmed = localStore.loadTrimmedCount()
            val updatedTrimmed = prevTrimmed + result.evictedCount
            localStore.saveTrimmedCount(updatedTrimmed)
            CrashReporter.recordNonFatal(
                tag = "BusTripQueue",
                errorCode = "OFFLINE_QUEUE_TRIMMED_${result.reason}_${result.evictedCount}",
                operation = "queue_trim",
                rawPathOrHint = "bus_trips_pending_queue"
            )
        }
        return result.kept
    }

    private suspend fun prependToLocalCacheLocked(trip: BusTripSummary) {
        if (trip.busKey.isBlank()) return
        val existing = localStore.loadCachedHistory(trip.busKey)
        val merged = mergeTripsDescending(listOf(trip), existing)
        localStore.saveCachedHistory(trip.busKey, merged)
    }

    private suspend fun markUploadedInCacheLocked(trip: BusTripSummary) {
        if (trip.busKey.isBlank()) return
        val existing = localStore.loadCachedHistory(trip.busKey)
        val merged = mergeTripsDescending(listOf(trip), existing)
        localStore.saveCachedHistory(trip.busKey, merged)
    }

    private fun mergeTripsDescending(
        priority: List<BusTripSummary>,
        secondary: List<BusTripSummary>
    ): List<BusTripSummary> {
        val map = LinkedHashMap<String, BusTripSummary>()
        for (item in priority) map[item.docId] = item
        for (item in secondary) {
            if (item.docId !in map) {
                map[item.docId] = item
            }
        }
        return map.values
            .sortedWith(compareByDescending<BusTripSummary> { it.startedAtMs }.thenByDescending { it.endedAtMs })
            .take(30)
    }

    /**
     * Exact CREATE payload for organisations/{orgId}/busTrips/{busKey}_{tripId}.
     */
    fun buildTripCreateFields(trip: BusTripSummary): Map<String, Any> {
        val map = LinkedHashMap<String, Any>()
        map["schemaVersion"] = 1
        map["orgId"] = trip.orgId
        map["busKey"] = trip.busKey
        map["tripId"] = trip.tripId
        map["driverUid"] = trip.driverUid
        map["shift"] = if (trip.shift == RouteShift.EVENING) "EVENING" else "MORNING"
        map["date"] = trip.date
        map["startedAtMs"] = trip.startedAtMs
        map["endedAtMs"] = trip.endedAtMs
        map["endedBy"] = trip.endedBy.name
        val roundedKm = ((trip.distanceKm.coerceIn(0.0, 500.0)) * 10.0).roundToLong() / 10.0
        map["distanceKm"] = roundedKm
        map["pingsSent"] = trip.pingsSent.coerceAtLeast(0)
        map["stopsReached"] = trip.stopsReached.take(40).map { stop ->
            LinkedHashMap<String, Any>().apply {
                put("order", stop.order)
                put("arrivedAtMs", stop.arrivedAtMs)
                stop.departedAtMs?.let { put("departedAtMs", it) }
            }
        }
        val maxCount = BusContractCaps.maxStudentsPerBus(contractV11EnabledProvider())
        map["boardedCount"] = trip.boardedCount.coerceIn(0, maxCount)
        map["droppedCount"] = trip.droppedCount.coerceIn(0, maxCount)
        map["absentCount"] = trip.absentCount.coerceIn(0, maxCount)
        map["expireAtMs"] = trip.expireAtMs
        if (trip.includeExpireAtTimestamp && trip.expireAtMs > 0L) {
            map["expireAt"] = timestampFactory(trip.expireAtMs)
        }
        map["serverTime"] = serverTimestampToken()
        return map
    }

    companion object {
        private const val OPERATION_TIMEOUT_MS = 10_000L
        const val DEFAULT_MAX_PENDING_TRIPS = 200
        const val DEFAULT_MAX_PENDING_BYTES = 1_048_576

        internal data class TripQueueTrimResult(
            val kept: List<BusTripSummary>,
            val evictedCount: Int,
            val reason: String
        )

        internal fun boundPendingTrips(
            trips: List<BusTripSummary>,
            activeTripId: String? = null,
            maxEntries: Int = DEFAULT_MAX_PENDING_TRIPS,
            maxBytes: Int = DEFAULT_MAX_PENDING_BYTES
        ): TripQueueTrimResult {
            if (trips.isEmpty()) return TripQueueTrimResult(emptyList(), 0, "NONE")
            val effectiveMaxEntries = maxEntries.coerceAtLeast(1)
            val effectiveMaxBytes = maxBytes.coerceAtLeast(256)
            val initialBytes = DataStoreTripHistoryLocalStore.encodeTripListJson(trips).toByteArray(Charsets.UTF_8).size
            val overCount = trips.size > effectiveMaxEntries
            val overBytes = initialBytes > effectiveMaxBytes
            if (!overCount && !overBytes) {
                return TripQueueTrimResult(trips, 0, "NONE")
            }

            val reason = when {
                overCount && overBytes -> "COUNT_AND_BYTES"
                overCount -> "COUNT_CAP"
                else -> "BYTE_CAP"
            }

            val activeId = activeTripId?.takeIf { it.isNotBlank() }
            val newestDocId = trips.maxWithOrNull(
                compareBy<BusTripSummary> { maxOf(it.endedAtMs, it.startedAtMs) }
                    .thenBy { it.startedAtMs }
                    .thenBy { it.docId }
            )?.docId

            fun isProtected(t: BusTripSummary): Boolean =
                (activeId != null && t.tripId == activeId) || (t.docId == newestDocId)

            val nonProtectedSorted = trips.filterNot { isProtected(it) }.sortedWith(
                compareBy<BusTripSummary> { it.endedAtMs }
                    .thenBy { it.startedAtMs }
                    .thenBy { it.docId }
            )
            val protectedNonNewestSorted = trips.filter { isProtected(it) && it.docId != newestDocId }.sortedWith(
                compareBy<BusTripSummary> { it.endedAtMs }
                    .thenBy { it.startedAtMs }
                    .thenBy { it.docId }
            )

            // Evict oldest non-protected entries first; only evict protected (never newest) if still over bounds
            val evictionOrder = nonProtectedSorted + protectedNonNewestSorted
            val remaining = trips.toMutableList()
            var evicted = 0

            // Fast batch eviction for count cap
            if (remaining.size > effectiveMaxEntries) {
                val needToDrop = (remaining.size - effectiveMaxEntries).coerceAtMost(evictionOrder.size)
                val toDropIds = evictionOrder.take(needToDrop).mapTo(HashSet()) { it.docId }
                val before = remaining.size
                remaining.removeAll { it.docId in toDropIds }
                evicted += (before - remaining.size)
            }

            // Byte-cap eviction loop (runs on at most effectiveMaxEntries items, dropping fastest by item size)
            var currentBytes = DataStoreTripHistoryLocalStore.encodeTripListJson(remaining).toByteArray(Charsets.UTF_8).size
            if (currentBytes > effectiveMaxBytes && remaining.size > 1) {
                val stillRemainingIds = remaining.mapTo(HashSet()) { it.docId }
                val byteCandidates = evictionOrder.filter { it.docId in stillRemainingIds }
                val itemBytes = remaining.associate { t ->
                    t.docId to (DataStoreTripHistoryLocalStore.encodeTripJsonObject(t).toString().toByteArray(Charsets.UTF_8).size + 1)
                }
                var idx = 0
                while (currentBytes > effectiveMaxBytes && remaining.size > 1 && idx < byteCandidates.size) {
                    val dropBatchIds = HashSet<String>()
                    var estimatedReduction = 0
                    while (idx < byteCandidates.size && remaining.size - dropBatchIds.size > 1 && (currentBytes - estimatedReduction) > effectiveMaxBytes) {
                        val candidate = byteCandidates[idx++]
                        dropBatchIds.add(candidate.docId)
                        estimatedReduction += (itemBytes[candidate.docId] ?: 256)
                    }
                    if (dropBatchIds.isEmpty()) break
                    val before = remaining.size
                    remaining.removeAll { it.docId in dropBatchIds }
                    evicted += (before - remaining.size)
                    currentBytes = DataStoreTripHistoryLocalStore.encodeTripListJson(remaining).toByteArray(Charsets.UTF_8).size
                }
            }

            return TripQueueTrimResult(remaining, evicted, reason)
        }
    }
}
