package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.BoardingStateMachine
import com.example.domain.IstDateClassifier
import com.example.domain.LinkErrorCode
import com.example.domain.TimeProvider
import com.example.model.BoardingStatus
import com.example.model.BusSummary
import com.example.model.ChildBusStatusRecord
import com.example.model.MarkSyncState
import com.example.model.PendingMarkOp
import com.example.model.PendingMarkOpType
import com.example.model.RouteShift
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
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

private val Context.boardingMarksDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "boarding_marks_cache"
)

data class BoardingSyncDiagnostics(
    val pendingCount: Int = 0,
    val failedCount: Int = 0,
    val isSyncing: Boolean = false,
    val lastSyncTimeMs: Long? = null,
    val lastErrorCode: String? = null,
    val marksWrittenToday: Int = 0,
    val writtenDateIst: String = "",
    val hasExpireAtMsField: Boolean = true,
    val hasExpireAtTimestampField: Boolean = false,
    val isPausedForAccess: Boolean = false,
    val trimmedCount: Int = 0
)

interface ChildBusStatusStore {
    suspend fun fetchBusDateRecords(
        orgId: String,
        busKey: String,
        dateIso: String
    ): List<Pair<String, Map<String, Any?>>>

    suspend fun getSingleDoc(orgId: String, docId: String): Map<String, Any?>?

    suspend fun createDoc(orgId: String, docId: String, fields: Map<String, Any>)

    suspend fun updateDoc(orgId: String, docId: String, fields: Map<String, Any>)
}

/**
 * Real Firestore adapter for organisations/{orgId}/childBusStatus/{childKey}_{yyyyMMdd}.
 */
class FirestoreChildBusStatusStore(
    private val dbProvider: () -> FirebaseFirestore?
) : ChildBusStatusStore {

    private fun collectionRef(orgId: String) =
        (dbProvider() ?: throw IllegalStateException("FIREBASE_NOT_CONFIGURED"))
            .collection("organisations")
            .document(orgId)
            .collection("childBusStatus")

    override suspend fun fetchBusDateRecords(
        orgId: String,
        busKey: String,
        dateIso: String
    ): List<Pair<String, Map<String, Any?>>> {
        val db = dbProvider() ?: return emptyList()
        val query = db.collection("organisations")
            .document(orgId)
            .collection("childBusStatus")
            .whereEqualTo("busKey", busKey)
            .whereEqualTo("date", dateIso)
        val snap = try {
            query.get(Source.SERVER).await()
        } catch (_: Exception) {
            query.get().await()
        }
        return snap.documents.map { it.id to it.data.orEmpty() }
    }

    override suspend fun getSingleDoc(orgId: String, docId: String): Map<String, Any?>? {
        val snap = collectionRef(orgId).document(docId).get().await()
        return if (snap.exists()) snap.data else null
    }

    override suspend fun createDoc(orgId: String, docId: String, fields: Map<String, Any>) {
        collectionRef(orgId).document(docId).set(fields).await()
    }

    override suspend fun updateDoc(orgId: String, docId: String, fields: Map<String, Any>) {
        collectionRef(orgId).document(docId).update(fields).await()
    }
}

interface PendingMarkQueueStore {
    suspend fun loadPendingOps(): List<PendingMarkOp>
    suspend fun savePendingOps(ops: List<PendingMarkOp>)
    suspend fun loadCachedRecords(busKey: String, dateIso: String): List<ChildBusStatusRecord>
    suspend fun saveCachedRecords(busKey: String, dateIso: String, records: List<ChildBusStatusRecord>)
    suspend fun loadDiagnosticsMeta(): Triple<Long?, String?, Int>
    suspend fun saveDiagnosticsMeta(
        lastSyncTimeMs: Long?,
        lastErrorCode: String?,
        writtenDateIso: String,
        marksWrittenToday: Int
    )
    suspend fun loadTrimmedCount(): Int = 0
    suspend fun saveTrimmedCount(count: Int) {}
    suspend fun clearAll()
}

class InMemoryPendingMarkQueueStore : PendingMarkQueueStore {
    private var ops: List<PendingMarkOp> = emptyList()
    private val cached = LinkedHashMap<String, List<ChildBusStatusRecord>>()
    private var lastSyncTimeMs: Long? = null
    private var lastErrorCode: String? = null
    private var writtenDateIso: String = ""
    private var marksWrittenToday: Int = 0
    private var trimmedCount: Int = 0

    override suspend fun loadPendingOps(): List<PendingMarkOp> = ops

    override suspend fun savePendingOps(ops: List<PendingMarkOp>) {
        this.ops = ops
    }

    override suspend fun loadCachedRecords(busKey: String, dateIso: String): List<ChildBusStatusRecord> =
        cached["$busKey|$dateIso"].orEmpty()

    override suspend fun saveCachedRecords(
        busKey: String,
        dateIso: String,
        records: List<ChildBusStatusRecord>
    ) {
        cached["$busKey|$dateIso"] = records
    }

    override suspend fun loadDiagnosticsMeta(): Triple<Long?, String?, Int> =
        Triple(lastSyncTimeMs, lastErrorCode, marksWrittenToday)

    override suspend fun saveDiagnosticsMeta(
        lastSyncTimeMs: Long?,
        lastErrorCode: String?,
        writtenDateIso: String,
        marksWrittenToday: Int
    ) {
        this.lastSyncTimeMs = lastSyncTimeMs
        this.lastErrorCode = lastErrorCode
        this.writtenDateIso = writtenDateIso
        this.marksWrittenToday = marksWrittenToday
    }

    override suspend fun loadTrimmedCount(): Int = trimmedCount

    override suspend fun saveTrimmedCount(count: Int) {
        this.trimmedCount = count.coerceAtLeast(0)
    }

    override suspend fun clearAll() {
        ops = emptyList()
        cached.clear()
        lastSyncTimeMs = null
        lastErrorCode = null
        writtenDateIso = ""
        marksWrittenToday = 0
        trimmedCount = 0
    }
}

class DataStorePendingMarkQueueStore internal constructor(
    private val store: DataStore<Preferences>
) : PendingMarkQueueStore {
    constructor(context: Context) : this(context.applicationContext.boardingMarksDataStore)

    override suspend fun loadPendingOps(): List<PendingMarkOp> {
        val raw = store.data.first()[KEY_PENDING_OPS] ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val opType = enumValues<PendingMarkOpType>()
                        .firstOrNull { it.name == obj.optString("opType") } ?: PendingMarkOpType.CREATE
                    val status = enumValues<BoardingStatus>()
                        .firstOrNull { it.name == obj.optString("status") } ?: continue
                    val shift = enumValues<RouteShift>()
                        .firstOrNull { it.name == obj.optString("shift") } ?: RouteShift.MORNING
                    add(
                        PendingMarkOp(
                            docId = obj.optString("docId"),
                            orgId = obj.optString("orgId"),
                            busKey = obj.optString("busKey"),
                            childKey = obj.optString("childKey"),
                            date = obj.optString("date"),
                            shift = shift,
                            tripId = obj.optString("tripId"),
                            driverUid = obj.optString("driverUid"),
                            opType = opType,
                            status = status,
                            boardedAtMs = if (obj.has("boardedAtMs") && !obj.isNull("boardedAtMs")) obj.optLong("boardedAtMs") else null,
                            boardedStopOrder = if (obj.has("boardedStopOrder") && !obj.isNull("boardedStopOrder")) obj.optInt("boardedStopOrder") else null,
                            droppedAtMs = if (obj.has("droppedAtMs") && !obj.isNull("droppedAtMs")) obj.optLong("droppedAtMs") else null,
                            droppedStopOrder = if (obj.has("droppedStopOrder") && !obj.isNull("droppedStopOrder")) obj.optInt("droppedStopOrder") else null,
                            updatedAtMs = obj.optLong("updatedAtMs"),
                            expireAtMs = obj.optLong("expireAtMs"),
                            attempts = obj.optInt("attempts", 0),
                            nextRetryAtMs = obj.optLong("nextRetryAtMs", 0L),
                            lastError = obj.optString("lastError").takeIf { it.isNotBlank() },
                            includeExpireAtTimestamp = obj.optBoolean("includeExpireAtTimestamp", false)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun savePendingOps(ops: List<PendingMarkOp>) {
        val encoded = encodePendingOpsJson(ops)
        store.edit { prefs -> prefs[KEY_PENDING_OPS] = encoded }
    }

    override suspend fun loadCachedRecords(busKey: String, dateIso: String): List<ChildBusStatusRecord> {
        val prefs = store.data.first()
        if (prefs[KEY_CACHE_BUS_DATE] != "$busKey|$dateIso") return emptyList()
        val raw = prefs[KEY_CACHE_RECORDS] ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val status = enumValues<BoardingStatus>()
                        .firstOrNull { it.name == obj.optString("status") } ?: continue
                    val shift = enumValues<RouteShift>()
                        .firstOrNull { it.name == obj.optString("shift") } ?: RouteShift.MORNING
                    val syncState = enumValues<MarkSyncState>()
                        .firstOrNull { it.name == obj.optString("syncState") } ?: MarkSyncState.SYNCED
                    add(
                        ChildBusStatusRecord(
                            orgId = obj.optString("orgId"),
                            busKey = obj.optString("busKey"),
                            childKey = obj.optString("childKey"),
                            date = obj.optString("date"),
                            shift = shift,
                            tripId = obj.optString("tripId"),
                            driverUid = obj.optString("driverUid"),
                            status = status,
                            boardedAtMs = if (obj.has("boardedAtMs") && !obj.isNull("boardedAtMs")) obj.optLong("boardedAtMs") else null,
                            boardedStopOrder = if (obj.has("boardedStopOrder") && !obj.isNull("boardedStopOrder")) obj.optInt("boardedStopOrder") else null,
                            droppedAtMs = if (obj.has("droppedAtMs") && !obj.isNull("droppedAtMs")) obj.optLong("droppedAtMs") else null,
                            droppedStopOrder = if (obj.has("droppedStopOrder") && !obj.isNull("droppedStopOrder")) obj.optInt("droppedStopOrder") else null,
                            updatedAtMs = obj.optLong("updatedAtMs"),
                            expireAtMs = obj.optLong("expireAtMs"),
                            syncState = syncState,
                            lastError = obj.optString("lastError").takeIf { it.isNotBlank() },
                            serverExists = obj.optBoolean("serverExists", false),
                            docId = obj.optString("docId")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun saveCachedRecords(
        busKey: String,
        dateIso: String,
        records: List<ChildBusStatusRecord>
    ) {
        val arr = JSONArray()
        for (rec in records) {
            arr.put(
                JSONObject().apply {
                    put("orgId", rec.orgId)
                    put("busKey", rec.busKey)
                    put("childKey", rec.childKey)
                    put("date", rec.date)
                    put("shift", rec.shift.name)
                    put("tripId", rec.tripId)
                    put("driverUid", rec.driverUid)
                    put("status", rec.status.name)
                    rec.boardedAtMs?.let { put("boardedAtMs", it) }
                    rec.boardedStopOrder?.let { put("boardedStopOrder", it) }
                    rec.droppedAtMs?.let { put("droppedAtMs", it) }
                    rec.droppedStopOrder?.let { put("droppedStopOrder", it) }
                    put("updatedAtMs", rec.updatedAtMs)
                    put("expireAtMs", rec.expireAtMs)
                    put("syncState", rec.syncState.name)
                    rec.lastError?.let { put("lastError", it) }
                    put("serverExists", rec.serverExists)
                    if (rec.docId.isNotBlank()) put("docId", rec.docId)
                }
            )
        }
        store.edit { prefs ->
            prefs[KEY_CACHE_BUS_DATE] = "$busKey|$dateIso"
            prefs[KEY_CACHE_RECORDS] = arr.toString()
        }
    }

    override suspend fun loadDiagnosticsMeta(): Triple<Long?, String?, Int> {
        val prefs = store.data.first()
        val syncTime = prefs[KEY_LAST_SYNC_MS]?.takeIf { it > 0L }
        val err = prefs[KEY_LAST_ERROR]?.takeIf { it.isNotBlank() }
        val count = prefs[KEY_MARKS_WRITTEN_TODAY] ?: 0
        return Triple(syncTime, err, count)
    }

    override suspend fun saveDiagnosticsMeta(
        lastSyncTimeMs: Long?,
        lastErrorCode: String?,
        writtenDateIso: String,
        marksWrittenToday: Int
    ) {
        store.edit { prefs ->
            if (lastSyncTimeMs != null) prefs[KEY_LAST_SYNC_MS] = lastSyncTimeMs else prefs.remove(KEY_LAST_SYNC_MS)
            if (!lastErrorCode.isNullOrBlank()) prefs[KEY_LAST_ERROR] = lastErrorCode else prefs.remove(KEY_LAST_ERROR)
            prefs[KEY_WRITTEN_DATE] = writtenDateIso
            prefs[KEY_MARKS_WRITTEN_TODAY] = marksWrittenToday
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

    companion object {
        private val KEY_PENDING_OPS = stringPreferencesKey("pending_ops_json")
        private val KEY_CACHE_BUS_DATE = stringPreferencesKey("cache_bus_date")
        private val KEY_CACHE_RECORDS = stringPreferencesKey("cache_records_json")
        private val KEY_LAST_SYNC_MS = longPreferencesKey("last_sync_ms")
        private val KEY_LAST_ERROR = stringPreferencesKey("last_error")
        private val KEY_WRITTEN_DATE = stringPreferencesKey("written_date")
        private val KEY_MARKS_WRITTEN_TODAY = intPreferencesKey("marks_written_today")
        private val KEY_TRIMMED_COUNT = intPreferencesKey("boarding_trimmed_count")

        internal fun encodePendingOpJsonObject(op: PendingMarkOp): JSONObject =
            JSONObject().apply {
                put("docId", op.docId)
                put("orgId", op.orgId)
                put("busKey", op.busKey)
                put("childKey", op.childKey)
                put("date", op.date)
                put("shift", op.shift.name)
                put("tripId", op.tripId)
                put("driverUid", op.driverUid)
                put("opType", op.opType.name)
                put("status", op.status.name)
                op.boardedAtMs?.let { put("boardedAtMs", it) }
                op.boardedStopOrder?.let { put("boardedStopOrder", it) }
                op.droppedAtMs?.let { put("droppedAtMs", it) }
                op.droppedStopOrder?.let { put("droppedStopOrder", it) }
                put("updatedAtMs", op.updatedAtMs)
                put("expireAtMs", op.expireAtMs)
                put("attempts", op.attempts)
                put("nextRetryAtMs", op.nextRetryAtMs)
                op.lastError?.let { put("lastError", it) }
                put("includeExpireAtTimestamp", op.includeExpireAtTimestamp)
            }

        internal fun encodePendingOpsJson(ops: List<PendingMarkOp>): String {
            val arr = JSONArray()
            for (op in ops) {
                arr.put(encodePendingOpJsonObject(op))
            }
            return arr.toString()
        }
    }
}

/**
 * Whitelisted Firestore writer #3 for childBusStatus/{childKey}_{yyyyMMdd}.
 * Handles single-get daily reads, local DataStore offline queue (with entry + 1 MB UTF-8 bounds),
 * coalescing by docId, backoff retries, and strict CREATE vs UPDATE field sets per contract.
 */
class ChildBusStatusRepository(
    private val store: ChildBusStatusStore,
    private val queueStore: PendingMarkQueueStore,
    private val timeProvider: TimeProvider,
    private val isOnlineProvider: () -> Boolean,
    private val serverTimestampToken: () -> Any = { FieldValue.serverTimestamp() },
    private val deleteFieldToken: () -> Any = { FieldValue.delete() },
    private val writeExpireAtTimestampProvider: () -> Boolean = { false },
    private val timestampFactory: (Long) -> Any = { ms -> Timestamp(Date(ms)) },
    private val isUploadPausedProvider: () -> Boolean = { false },
    private val onWritePermissionDenied: (orgId: String, collectionPath: String) -> Unit = { _, _ -> },
    private val activeTripIdProvider: () -> String? = { null },
    private val maxPendingOps: Int = DEFAULT_MAX_PENDING_OPS,
    private val maxPendingBytes: Int = DEFAULT_MAX_PENDING_BYTES
) {
    private val mutex = Mutex()

    private val _diagnostics = MutableStateFlow(BoardingSyncDiagnostics())
    val diagnostics: StateFlow<BoardingSyncDiagnostics> = _diagnostics.asStateFlow()

    suspend fun initializeDiagnostics() {
        mutex.withLock {
            val loaded = queueStore.loadPendingOps()
            val ops = applyQueueBoundsLocked(loaded)
            if (ops.size != loaded.size) {
                queueStore.savePendingOps(ops)
            }
            val (lastSync, lastErr, written) = queueStore.loadDiagnosticsMeta()
            val trimmed = queueStore.loadTrimmedCount()
            val todayIso = IstDateClassifier.todayIst(timeProvider.nowMs()).toIsoString()
            _diagnostics.value = BoardingSyncDiagnostics(
                pendingCount = ops.size,
                failedCount = ops.count { !it.lastError.isNullOrBlank() && it.attempts > 0 },
                lastSyncTimeMs = lastSync,
                lastErrorCode = lastErr,
                marksWrittenToday = written,
                writtenDateIst = todayIso,
                hasExpireAtMsField = true,
                hasExpireAtTimestampField = writeExpireAtTimestampProvider(),
                isPausedForAccess = isUploadPausedProvider(),
                trimmedCount = trimmed
            )
        }
    }

    suspend fun loadCachedToday(
        busKey: String,
        dateIso: String,
        shiftFilter: RouteShift? = null
    ): Map<String, ChildBusStatusRecord> {
        val targetShift = shiftFilter?.let { BoardingStateMachine.normalizeShift(it) }
        return mutex.withLock {
            val map = LinkedHashMap<String, ChildBusStatusRecord>()
            for (rec in queueStore.loadCachedRecords(busKey, dateIso)) {
                if (targetShift != null && BoardingStateMachine.normalizeShift(rec.shift) != targetShift) continue
                map[rec.childKey] = BoardingStateMachine.selectPreferredRecord(map[rec.childKey], rec)
            }
            map
        }
    }

    suspend fun loadPendingOpsMap(shiftFilter: RouteShift? = null): Map<String, PendingMarkOp> {
        val targetShift = shiftFilter?.let { BoardingStateMachine.normalizeShift(it) }
        return mutex.withLock {
            val map = LinkedHashMap<String, PendingMarkOp>()
            for (op in queueStore.loadPendingOps()) {
                if (targetShift != null && BoardingStateMachine.normalizeShift(op.shift) != targetShift) continue
                map[op.childKey] = BoardingStateMachine.selectPreferredPendingOp(map[op.childKey], op)
            }
            map
        }
    }

    suspend fun loadAllPendingDocIds(): Set<String> = mutex.withLock {
        queueStore.loadPendingOps().mapTo(LinkedHashSet()) { it.docId }
    }

    suspend fun fetchServerToday(
        bus: BusSummary,
        dateIso: String,
        shiftFilter: RouteShift? = null
    ): Result<Map<String, ChildBusStatusRecord>> {
        if (bus.orgId.isBlank() || bus.busKey.isBlank()) {
            return Result.success(emptyMap())
        }
        val targetShift = shiftFilter?.let { BoardingStateMachine.normalizeShift(it) }
        return try {
            val allowedKeys = bus.allowedChildKeys()
            val rawDocs = withTimeout(OPERATION_TIMEOUT_MS) {
                store.fetchBusDateRecords(bus.orgId, bus.busKey, dateIso)
            }
            val map = LinkedHashMap<String, ChildBusStatusRecord>()
            for ((docId, data) in rawDocs) {
                val mapped = mapServerDoc(docId, data, bus.orgId, bus.busKey, dateIso) ?: continue
                if (mapped.childKey !in allowedKeys) continue
                if (targetShift != null && BoardingStateMachine.normalizeShift(mapped.shift) != targetShift) continue
                map[mapped.childKey] = BoardingStateMachine.selectPreferredRecord(map[mapped.childKey], mapped)
            }
            Result.success(map)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                OperationType.LIST,
                "organisations/${bus.orgId}/childBusStatus"
            )
            val failure = FirestoreThrowableMapper.fromThrowable(e)
            _diagnostics.value = _diagnostics.value.copy(lastErrorCode = failure.diagnosticCode)
            Result.failure(e)
        }
    }

    suspend fun enqueueAndSync(
        bus: BusSummary,
        dateIso: String,
        ops: List<PendingMarkOp>,
        cancelDocIds: List<String>,
        currentRecords: Map<String, ChildBusStatusRecord>,
        activeShift: RouteShift? = null
    ): Map<String, ChildBusStatusRecord> = mutex.withLock {
        val existingOps = queueStore.loadPendingOps().associateBy { it.docId }.toMutableMap()

        for (cancelId in cancelDocIds) {
            existingOps.remove(cancelId)
        }

        val currentExpireTsFlag = writeExpireAtTimestampProvider()
        for (newOp in ops) {
            val prev = existingOps[newOp.docId]
            val mergedOpType = if (
                prev != null &&
                prev.opType == PendingMarkOpType.CREATE &&
                newOp.status != BoardingStatus.DROPPED
            ) {
                // Previous mark on this child was CREATE and never reached server yet; keep as CREATE
                PendingMarkOpType.CREATE
            } else {
                newOp.opType
            }
            val resolvedIncludeExpireAt = prev?.includeExpireAtTimestamp ?: currentExpireTsFlag
            existingOps[newOp.docId] = newOp.copy(
                opType = mergedOpType,
                includeExpireAtTimestamp = resolvedIncludeExpireAt,
                attempts = 0,
                nextRetryAtMs = 0L,
                lastError = null
            )
        }

        val updatedOpsList = applyQueueBoundsLocked(existingOps.values.toList())
        queueStore.savePendingOps(updatedOpsList)
        val trimmedTotal = queueStore.loadTrimmedCount()

        val updatedRecords = applyOpsToRecords(
            base = currentRecords,
            ops = ops,
            cancelDocIds = cancelDocIds,
            dateIso = dateIso
        )
        saveCachedRecordsLocked(bus.busKey, dateIso, updatedRecords, activeShift)
        refreshDiagnosticsLocked(
            ops = updatedOpsList,
            lastErrorOverride = _diagnostics.value.lastErrorCode,
            trimmedCountOverride = trimmedTotal
        )

        if (isOnlineProvider() && !isUploadPausedProvider() && updatedOpsList.isNotEmpty()) {
            return@withLock flushQueueInternalLocked(bus.busKey, dateIso, updatedRecords, forceRetry = true, activeShift = activeShift)
        }
        return@withLock updatedRecords
    }

    suspend fun flushPendingQueue(
        busKey: String,
        dateIso: String,
        currentRecords: Map<String, ChildBusStatusRecord>,
        forceRetry: Boolean = false,
        activeShift: RouteShift? = null
    ): Map<String, ChildBusStatusRecord> = mutex.withLock {
        if (!isOnlineProvider()) return@withLock currentRecords
        flushQueueInternalLocked(busKey, dateIso, currentRecords, forceRetry, activeShift)
    }

    suspend fun saveLocalRecordsSnapshot(
        busKey: String,
        dateIso: String,
        records: Map<String, ChildBusStatusRecord>,
        activeShift: RouteShift? = null
    ) = mutex.withLock {
        saveCachedRecordsLocked(busKey, dateIso, records, activeShift)
    }

    private suspend fun saveCachedRecordsLocked(
        busKey: String,
        dateIso: String,
        records: Map<String, ChildBusStatusRecord>,
        activeShift: RouteShift?
    ) {
        if (activeShift == null) {
            queueStore.saveCachedRecords(busKey, dateIso, records.values.toList())
            return
        }
        val targetShift = BoardingStateMachine.normalizeShift(activeShift)
        val combined = LinkedHashMap<Pair<String, RouteShift>, ChildBusStatusRecord>()
        for (existing in queueStore.loadCachedRecords(busKey, dateIso)) {
            val s = BoardingStateMachine.normalizeShift(existing.shift)
            if (s != targetShift) {
                combined[existing.childKey to s] = BoardingStateMachine.selectPreferredRecord(combined[existing.childKey to s], existing)
            }
        }
        for (rec in records.values) {
            val s = BoardingStateMachine.normalizeShift(rec.shift)
            combined[rec.childKey to s] = BoardingStateMachine.selectPreferredRecord(combined[rec.childKey to s], rec)
        }
        queueStore.saveCachedRecords(busKey, dateIso, combined.values.toList())
    }

    suspend fun clearAllLocal() = mutex.withLock {
        queueStore.clearAll()
        _diagnostics.value = BoardingSyncDiagnostics()
    }

    private suspend fun flushQueueInternalLocked(
        busKey: String,
        dateIso: String,
        currentRecords: Map<String, ChildBusStatusRecord>,
        forceRetry: Boolean,
        activeShift: RouteShift? = null
    ): Map<String, ChildBusStatusRecord> {
        val ops = queueStore.loadPendingOps()
        if (ops.isEmpty()) {
            refreshDiagnosticsLocked(emptyList(), lastErrorOverride = null)
            return currentRecords
        }
        if (isUploadPausedProvider()) {
            refreshDiagnosticsLocked(ops, lastErrorOverride = _diagnostics.value.lastErrorCode ?: LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP.diagnosticCode)
            return currentRecords
        }

        _diagnostics.value = _diagnostics.value.copy(isSyncing = true)
        val nowMs = timeProvider.nowMs()
        val remainingOps = mutableListOf<PendingMarkOp>()
        val updatedRecords = LinkedHashMap(currentRecords)
        var writtenCountDelta = 0
        var latestError: String? = null
        var anySucceeded = false
        var pausedByPermission = false

        for (index in ops.indices) {
            val op = ops[index]
            if (!forceRetry && op.nextRetryAtMs > nowMs) {
                remainingOps += op
                continue
            }
            if (!isOnlineProvider()) {
                remainingOps += op
                continue
            }

            try {
                val effectiveOpType = resolveOpTypeOnServer(op)
                withTimeout(OPERATION_TIMEOUT_MS) {
                    when (effectiveOpType) {
                        PendingMarkOpType.CREATE -> {
                            store.createDoc(op.orgId, op.docId, buildCreateFields(op))
                        }
                        PendingMarkOpType.UPDATE -> {
                            if (op.status == BoardingStatus.DROPPED && store.getSingleDoc(op.orgId, op.docId) == null) {
                                // Offline BOARDED -> DROPPED: create initial BOARDED doc first, then apply UPDATE -> DROPPED
                                val initialCreateOp = op.copy(
                                    opType = PendingMarkOpType.CREATE,
                                    status = BoardingStatus.BOARDED,
                                    droppedAtMs = null,
                                    droppedStopOrder = null,
                                    updatedAtMs = op.boardedAtMs ?: op.updatedAtMs
                                )
                                store.createDoc(op.orgId, op.docId, buildCreateFields(initialCreateOp))
                            }
                            store.updateDoc(op.orgId, op.docId, buildUpdateFields(op))
                        }
                    }
                }
                anySucceeded = true
                writtenCountDelta++
                val existingRec = updatedRecords[op.childKey]
                if (existingRec != null && matchesOpRecord(existingRec, op)) {
                    updatedRecords[op.childKey] = existingRec.copy(
                        syncState = MarkSyncState.SYNCED,
                        lastError = null,
                        serverExists = true,
                        docId = existingRec.docId.ifBlank { op.docId }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val mapped = FirestoreThrowableMapper.fromWriteThrowable(e)
                latestError = mapped.diagnosticCode
                handleFirestoreError(
                    e,
                    OperationType.WRITE,
                    "organisations/${op.orgId}/childBusStatus/${op.docId}"
                )
                if (mapped.code == LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP ||
                    mapped.code == LinkErrorCode.PERMISSION_DENIED
                ) {
                    pausedByPermission = true
                    onWritePermissionDenied(op.orgId, "organisations/{orgId}/childBusStatus")
                    remainingOps += op.copy(nextRetryAtMs = Long.MAX_VALUE, lastError = mapped.diagnosticCode)
                    for (restIndex in (index + 1) until ops.size) {
                        val rest = ops[restIndex]
                        remainingOps += if (rest.orgId == op.orgId && rest.busKey == op.busKey) {
                            rest.copy(nextRetryAtMs = Long.MAX_VALUE, lastError = mapped.diagnosticCode)
                        } else {
                            rest
                        }
                    }
                    val existingRec = updatedRecords[op.childKey]
                    if (existingRec != null && matchesOpRecord(existingRec, op)) {
                        updatedRecords[op.childKey] = existingRec.copy(
                            syncState = MarkSyncState.PENDING,
                            lastError = mapped.diagnosticCode
                        )
                    }
                    break
                } else {
                    val nextAttempts = op.attempts + 1
                    val backoffMs = (2_000L * (1 shl nextAttempts.coerceAtMost(4))).coerceAtMost(60_000L)
                    remainingOps += op.copy(
                        attempts = nextAttempts,
                        nextRetryAtMs = timeProvider.nowMs() + backoffMs,
                        lastError = mapped.diagnosticCode
                    )
                    val existingRec = updatedRecords[op.childKey]
                    if (existingRec != null && matchesOpRecord(existingRec, op)) {
                        updatedRecords[op.childKey] = existingRec.copy(
                            syncState = MarkSyncState.FAILED,
                            lastError = mapped.diagnosticCode
                        )
                    }
                }
            }
        }

        queueStore.savePendingOps(remainingOps)
        if (busKey.isNotBlank() && dateIso.isNotBlank()) {
            saveCachedRecordsLocked(busKey, dateIso, updatedRecords, activeShift)
        }

        val todayIso = IstDateClassifier.todayIst(nowMs).toIsoString()
        val prevWritten = if (_diagnostics.value.writtenDateIst == todayIso) {
            _diagnostics.value.marksWrittenToday
        } else {
            0
        }
        val newWrittenTotal = prevWritten + writtenCountDelta
        val syncStamp = if (anySucceeded) nowMs else _diagnostics.value.lastSyncTimeMs
        val errorToStore = if (remainingOps.isEmpty()) null else latestError ?: _diagnostics.value.lastErrorCode
        queueStore.saveDiagnosticsMeta(syncStamp, errorToStore, todayIso, newWrittenTotal)

        val trimmedCount = queueStore.loadTrimmedCount()
        _diagnostics.value = BoardingSyncDiagnostics(
            pendingCount = remainingOps.size,
            failedCount = remainingOps.count { !it.lastError.isNullOrBlank() && it.attempts > 0 },
            isSyncing = false,
            lastSyncTimeMs = syncStamp,
            lastErrorCode = errorToStore,
            marksWrittenToday = newWrittenTotal,
            writtenDateIst = todayIso,
            hasExpireAtMsField = true,
            hasExpireAtTimestampField = writeExpireAtTimestampProvider(),
            isPausedForAccess = pausedByPermission || isUploadPausedProvider(),
            trimmedCount = trimmedCount
        )
        return updatedRecords
    }

    /**
     * If a queued CREATE collides with a doc created concurrently (e.g., co-driver while offline),
     * downgrade to UPDATE only if it already exists on server with matching org/bus/date.
     */
    private suspend fun resolveOpTypeOnServer(op: PendingMarkOp): PendingMarkOpType {
        if (op.opType == PendingMarkOpType.UPDATE) return PendingMarkOpType.UPDATE
        return try {
            val existing = store.getSingleDoc(op.orgId, op.docId)
            if (existing != null) PendingMarkOpType.UPDATE else PendingMarkOpType.CREATE
        } catch (_: Exception) {
            op.opType
        }
    }

    private fun refreshDiagnosticsLocked(
        ops: List<PendingMarkOp>,
        lastErrorOverride: String?,
        trimmedCountOverride: Int = _diagnostics.value.trimmedCount
    ) {
        _diagnostics.value = _diagnostics.value.copy(
            pendingCount = ops.size,
            failedCount = ops.count { !it.lastError.isNullOrBlank() && it.attempts > 0 },
            lastErrorCode = if (ops.isEmpty()) null else lastErrorOverride,
            hasExpireAtTimestampField = writeExpireAtTimestampProvider(),
            isPausedForAccess = isUploadPausedProvider(),
            trimmedCount = trimmedCountOverride
        )
    }

    private suspend fun applyQueueBoundsLocked(input: List<PendingMarkOp>): List<PendingMarkOp> {
        val result = boundPendingOps(
            ops = input,
            activeTripId = activeTripIdProvider(),
            maxEntries = maxPendingOps,
            maxBytes = maxPendingBytes
        )
        if (result.evictedCount > 0) {
            val updatedTrimmed = queueStore.loadTrimmedCount() + result.evictedCount
            queueStore.saveTrimmedCount(updatedTrimmed)
            CrashReporter.recordNonFatal(
                tag = "BoardingQueue",
                errorCode = "OFFLINE_QUEUE_TRIMMED_${result.reason}_${result.evictedCount}",
                operation = "queue_trim",
                rawPathOrHint = "boarding_pending_queue"
            )
        }
        return result.kept
    }

    private fun matchesOpRecord(rec: ChildBusStatusRecord, op: PendingMarkOp): Boolean {
        if (rec.updatedAtMs > op.updatedAtMs) return false
        if (rec.docId.isNotBlank() && rec.docId != op.docId) return false
        return BoardingStateMachine.normalizeShift(rec.shift) == BoardingStateMachine.normalizeShift(op.shift)
    }

    private fun applyOpsToRecords(
        base: Map<String, ChildBusStatusRecord>,
        ops: List<PendingMarkOp>,
        cancelDocIds: List<String>,
        dateIso: String
    ): Map<String, ChildBusStatusRecord> {
        val result = LinkedHashMap(base)
        for (cancelId in cancelDocIds) {
            val childKey = result.entries.firstOrNull {
                BoardingStateMachine.matchesDocId(it.key, it.value.shift, it.value.docId, dateIso, cancelId)
            }?.key
            if (childKey != null) {
                result.remove(childKey)
            }
        }
        for (op in ops) {
            val prev = result[op.childKey]
            val sameServerDoc = prev != null && prev.serverExists && (prev.docId.isBlank() || prev.docId == op.docId)
            result[op.childKey] = ChildBusStatusRecord(
                orgId = op.orgId,
                busKey = op.busKey,
                childKey = op.childKey,
                date = op.date,
                shift = op.shift,
                tripId = op.tripId,
                driverUid = if (sameServerDoc && prev.driverUid.isNotBlank()) prev.driverUid else op.driverUid,
                status = op.status,
                boardedAtMs = op.boardedAtMs,
                boardedStopOrder = op.boardedStopOrder,
                droppedAtMs = op.droppedAtMs,
                droppedStopOrder = op.droppedStopOrder,
                updatedAtMs = op.updatedAtMs,
                expireAtMs = op.expireAtMs,
                syncState = MarkSyncState.PENDING,
                lastError = null,
                serverExists = sameServerDoc,
                docId = op.docId
            )
        }
        return result
    }

    /**
     * Contract CREATE shape:
     * schemaVersion:1, orgId, childKey, busKey, date, shift, tripId, driverUid,
     * status (BOARDED|ABSENT|NOT_BOARDED), boardedAtMs?, boardedStopOrder?,
     * droppedAtMs?, droppedStopOrder?, updatedAtMs, serverTime, expireAtMs.
     */
    fun buildCreateFields(op: PendingMarkOp): Map<String, Any> {
        val map = LinkedHashMap<String, Any>()
        map["schemaVersion"] = 1
        map["orgId"] = op.orgId
        map["childKey"] = op.childKey
        map["busKey"] = op.busKey
        map["date"] = op.date
        map["shift"] = if (op.shift == RouteShift.EVENING) "EVENING" else "MORNING"
        map["tripId"] = op.tripId
        map["driverUid"] = op.driverUid
        map["status"] = op.status.name
        op.boardedAtMs?.let { map["boardedAtMs"] = it }
        op.boardedStopOrder?.let { map["boardedStopOrder"] = it }
        op.droppedAtMs?.let { map["droppedAtMs"] = it }
        op.droppedStopOrder?.let { map["droppedStopOrder"] = it }
        map["updatedAtMs"] = op.updatedAtMs
        map["serverTime"] = serverTimestampToken()
        map["expireAtMs"] = op.expireAtMs
        if (op.includeExpireAtTimestamp && op.expireAtMs > 0L) {
            map["expireAt"] = timestampFactory(op.expireAtMs)
        }
        return map
    }

    /**
     * Contract UPDATE shape (touches ONLY these 7 keys):
     * status, boardedAtMs, boardedStopOrder, droppedAtMs, droppedStopOrder, updatedAtMs, serverTime.
     */
    fun buildUpdateFields(op: PendingMarkOp): Map<String, Any> {
        val map = LinkedHashMap<String, Any>()
        val del = deleteFieldToken()
        map["status"] = op.status.name
        map["boardedAtMs"] = op.boardedAtMs ?: del
        map["boardedStopOrder"] = op.boardedStopOrder ?: del
        map["droppedAtMs"] = op.droppedAtMs ?: del
        map["droppedStopOrder"] = op.droppedStopOrder ?: del
        map["updatedAtMs"] = op.updatedAtMs
        map["serverTime"] = serverTimestampToken()
        return map
    }

    private fun mapServerDoc(
        docId: String,
        raw: Map<String, Any?>,
        fallbackOrgId: String,
        fallbackBusKey: String,
        fallbackDateIso: String
    ): ChildBusStatusRecord? {
        val childKey = (raw["childKey"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?: BoardingStateMachine.extractChildKeyFallback(docId).takeIf { it.isNotEmpty() }
            ?: return null
        val statusName = (raw["status"] as? String)?.trim()?.uppercase()
        val status = when (statusName) {
            "BOARDED" -> BoardingStatus.BOARDED
            "DROPPED" -> BoardingStatus.DROPPED
            "ABSENT" -> BoardingStatus.ABSENT
            "NOT_BOARDED" -> BoardingStatus.NOT_BOARDED
            else -> return null
        }
        val shiftRaw = (raw["shift"] as? String)?.trim()?.uppercase()
        val shift = when (shiftRaw) {
            "EVENING" -> RouteShift.EVENING
            "MORNING" -> RouteShift.MORNING
            else -> BoardingStateMachine.parseShiftSuffixOrNull(docId) ?: RouteShift.MORNING
        }
        val updatedAtMs = coerceLong(raw["updatedAtMs"]) ?: 0L
        return ChildBusStatusRecord(
            orgId = (raw["orgId"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackOrgId,
            busKey = (raw["busKey"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackBusKey,
            childKey = childKey,
            date = (raw["date"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackDateIso,
            shift = shift,
            tripId = (raw["tripId"] as? String)?.trim().orEmpty(),
            driverUid = (raw["driverUid"] as? String)?.trim().orEmpty(),
            status = status,
            boardedAtMs = coerceLong(raw["boardedAtMs"]),
            boardedStopOrder = coerceInt(raw["boardedStopOrder"]),
            droppedAtMs = coerceLong(raw["droppedAtMs"]),
            droppedStopOrder = coerceInt(raw["droppedStopOrder"]),
            updatedAtMs = updatedAtMs,
            expireAtMs = coerceLong(raw["expireAtMs"]) ?: 0L,
            syncState = MarkSyncState.SYNCED,
            lastError = null,
            serverExists = true,
            docId = docId
        )
    }

    private fun coerceLong(value: Any?): Long? = when (value) {
        is Number -> value.toLong()
        is Timestamp -> value.toDate().time
        is String -> value.trim().toLongOrNull()
        else -> null
    }

    private fun coerceInt(value: Any?): Int? = when (value) {
        is Number -> value.toInt()
        is String -> value.trim().toIntOrNull()
        else -> null
    }

    companion object {
        private const val OPERATION_TIMEOUT_MS = 10_000L
        const val DEFAULT_MAX_PENDING_OPS = 500
        const val DEFAULT_MAX_PENDING_BYTES = 1_048_576

        internal data class BoardingQueueTrimResult(
            val kept: List<PendingMarkOp>,
            val evictedCount: Int,
            val reason: String
        )

        internal fun boundPendingOps(
            ops: List<PendingMarkOp>,
            activeTripId: String? = null,
            maxEntries: Int = DEFAULT_MAX_PENDING_OPS,
            maxBytes: Int = DEFAULT_MAX_PENDING_BYTES
        ): BoardingQueueTrimResult {
            if (ops.isEmpty()) return BoardingQueueTrimResult(emptyList(), 0, "NONE")
            val effectiveMaxEntries = maxEntries.coerceAtLeast(1)
            val effectiveMaxBytes = maxBytes.coerceAtLeast(256)
            val initialBytes = DataStorePendingMarkQueueStore.encodePendingOpsJson(ops).toByteArray(Charsets.UTF_8).size
            val overCount = ops.size > effectiveMaxEntries
            val overBytes = initialBytes > effectiveMaxBytes
            if (!overCount && !overBytes) {
                return BoardingQueueTrimResult(ops, 0, "NONE")
            }

            val reason = when {
                overCount && overBytes -> "COUNT_AND_BYTES"
                overCount -> "COUNT_CAP"
                else -> "BYTE_CAP"
            }

            val activeId = activeTripId?.takeIf { it.isNotBlank() }
            val newestTripId = ops.filter { it.tripId.isNotBlank() }
                .maxWithOrNull(compareBy<PendingMarkOp> { it.updatedAtMs }.thenBy { it.docId })
                ?.tripId
            val newestDocId = ops.maxWithOrNull(
                compareBy<PendingMarkOp> { it.updatedAtMs }.thenBy { it.docId }
            )?.docId

            fun isProtected(op: PendingMarkOp): Boolean =
                (activeId != null && op.tripId == activeId) ||
                    (newestTripId != null && op.tripId == newestTripId) ||
                    (op.docId == newestDocId)

            val nonProtectedSorted = ops.filterNot { isProtected(it) }.sortedWith(
                compareBy<PendingMarkOp> { it.updatedAtMs }.thenBy { it.docId }
            )
            val protectedNonNewestSorted = ops.filter { isProtected(it) && it.docId != newestDocId }.sortedWith(
                compareBy<PendingMarkOp> { it.updatedAtMs }.thenBy { it.docId }
            )

            // Evict oldest non-protected entries first; only evict protected (never newest) if still over bounds
            val evictionOrder = nonProtectedSorted + protectedNonNewestSorted
            val remaining = ops.toMutableList()
            var evicted = 0

            if (remaining.size > effectiveMaxEntries) {
                val needToDrop = (remaining.size - effectiveMaxEntries).coerceAtMost(evictionOrder.size)
                val toDropIds = evictionOrder.take(needToDrop).mapTo(HashSet()) { it.docId }
                val before = remaining.size
                remaining.removeAll { it.docId in toDropIds }
                evicted += (before - remaining.size)
            }

            var currentBytes = DataStorePendingMarkQueueStore.encodePendingOpsJson(remaining).toByteArray(Charsets.UTF_8).size
            if (currentBytes > effectiveMaxBytes && remaining.size > 1) {
                val stillRemainingIds = remaining.mapTo(HashSet()) { it.docId }
                val byteCandidates = evictionOrder.filter { it.docId in stillRemainingIds }
                val itemBytes = remaining.associate { op ->
                    op.docId to (DataStorePendingMarkQueueStore.encodePendingOpJsonObject(op).toString().toByteArray(Charsets.UTF_8).size + 1)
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
                    currentBytes = DataStorePendingMarkQueueStore.encodePendingOpsJson(remaining).toByteArray(Charsets.UTF_8).size
                }
            }

            return BoardingQueueTrimResult(remaining, evicted, reason)
        }
    }
}
