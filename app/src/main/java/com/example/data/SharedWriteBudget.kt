package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.IstDateClassifier
import com.example.domain.TimeProvider
import com.example.model.BusLiveStatusCode
import com.example.model.RouteShift
import com.example.model.TripMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.tripBudgetDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "bus_trip_budget"
)

data class PersistedActiveTrip(
    val orgId: String,
    val busKey: String,
    val driverUid: String,
    val tripId: String,
    val shift: RouteShift,
    val startedAtMs: Long,
    val pingsSent: Int,
    val lastPingAtMs: Long?,
    val tripMode: TripMode = TripMode.GPS,
    val statusCode: String = BusLiveStatusCode.RUNNING.name,
    val statusNoteCode: String? = null
)

data class PendingEndWrite(
    val orgId: String,
    val busKey: String,
    val driverUid: String,
    val tripId: String,
    val updatedAtMs: Long,
    val isPermanentFailure: Boolean = false,
    val retryAttempts: Int = 0,
    val nextRetryAllowedAtMs: Long = 0L
)

data class BudgetSnapshot(
    val tripPingsSent: Int = 0,
    val busDailyPingsSent: Int = 0,
    val dailyIstDate: String = ""
) {
    val isTripLimitReached: Boolean
        get() = tripPingsSent >= SharedWriteBudget.MAX_PINGS_PER_TRIP

    val isDailyLimitReached: Boolean
        get() = busDailyPingsSent >= SharedWriteBudget.MAX_PINGS_PER_BUS_PER_DAY

    val canWritePing: Boolean
        get() = !isTripLimitReached && !isDailyLimitReached
}

interface TripBudgetStore {
    suspend fun getDailyCount(busKey: String, istDate: String): Int
    suspend fun setDailyCount(busKey: String, istDate: String, count: Int)
    suspend fun getActiveTrip(): PersistedActiveTrip?
    suspend fun saveActiveTrip(trip: PersistedActiveTrip?)
    suspend fun getPendingEndWrite(): PendingEndWrite?
    suspend fun savePendingEndWrite(pending: PendingEndWrite?)
    suspend fun clearAll()
}

class InMemoryTripBudgetStore : TripBudgetStore {
    private val dailyCounts = LinkedHashMap<String, Pair<String, Int>>()
    private var activeTrip: PersistedActiveTrip? = null
    private var pendingEndWrite: PendingEndWrite? = null

    override suspend fun getDailyCount(busKey: String, istDate: String): Int {
        val entry = dailyCounts[busKey] ?: return 0
        return if (entry.first == istDate) entry.second else 0
    }

    override suspend fun setDailyCount(busKey: String, istDate: String, count: Int) {
        dailyCounts[busKey] = istDate to count
    }

    override suspend fun getActiveTrip(): PersistedActiveTrip? = activeTrip

    override suspend fun saveActiveTrip(trip: PersistedActiveTrip?) {
        activeTrip = trip
    }

    override suspend fun getPendingEndWrite(): PendingEndWrite? = pendingEndWrite

    override suspend fun savePendingEndWrite(pending: PendingEndWrite?) {
        pendingEndWrite = pending
    }

    override suspend fun clearAll() {
        dailyCounts.clear()
        activeTrip = null
        pendingEndWrite = null
    }
}

class DataStoreTripBudgetStore(context: Context) : TripBudgetStore {
    private val store = context.applicationContext.tripBudgetDataStore

    override suspend fun getDailyCount(busKey: String, istDate: String): Int {
        val prefs = store.data.first()
        val storedDate = prefs[keyDailyDate(busKey)]
        return if (storedDate == istDate) prefs[keyDailyCount(busKey)] ?: 0 else 0
    }

    override suspend fun setDailyCount(busKey: String, istDate: String, count: Int) {
        store.edit { prefs ->
            prefs[keyDailyDate(busKey)] = istDate
            prefs[keyDailyCount(busKey)] = count
        }
    }

    override suspend fun getActiveTrip(): PersistedActiveTrip? {
        val prefs = store.data.first()
        val tripId = prefs[KEY_TRIP_ID]?.takeIf { it.isNotBlank() } ?: return null
        val orgId = prefs[KEY_ORG_ID].orEmpty()
        val busKey = prefs[KEY_BUS_KEY].orEmpty()
        val driverUid = prefs[KEY_DRIVER_UID].orEmpty()
        if (orgId.isBlank() || busKey.isBlank() || driverUid.isBlank()) return null
        val shiftName = prefs[KEY_SHIFT] ?: RouteShift.BOTH.name
        val shift = enumValues<RouteShift>().firstOrNull { it.name == shiftName } ?: RouteShift.BOTH
        val startedAtMs = prefs[KEY_STARTED_AT_MS] ?: 0L
        val pingsSent = prefs[KEY_PINGS_SENT] ?: 0
        val lastPing = prefs[KEY_LAST_PING_MS]?.takeIf { it > 0L }
        val modeName = prefs[KEY_TRIP_MODE] ?: TripMode.GPS.name
        val tripMode = enumValues<TripMode>().firstOrNull { it.name == modeName } ?: TripMode.GPS
        val statusCode = prefs[KEY_STATUS_CODE]?.takeIf { it.isNotBlank() } ?: BusLiveStatusCode.RUNNING.name
        val statusNoteCode = prefs[KEY_STATUS_NOTE_CODE]?.takeIf { it.isNotBlank() }
        return PersistedActiveTrip(
            orgId = orgId,
            busKey = busKey,
            driverUid = driverUid,
            tripId = tripId,
            shift = shift,
            startedAtMs = startedAtMs,
            pingsSent = pingsSent,
            lastPingAtMs = lastPing,
            tripMode = tripMode,
            statusCode = statusCode,
            statusNoteCode = statusNoteCode
        )
    }

    override suspend fun saveActiveTrip(trip: PersistedActiveTrip?) {
        store.edit { prefs ->
            if (trip == null) {
                prefs.remove(KEY_TRIP_ID)
                prefs.remove(KEY_ORG_ID)
                prefs.remove(KEY_BUS_KEY)
                prefs.remove(KEY_DRIVER_UID)
                prefs.remove(KEY_SHIFT)
                prefs.remove(KEY_STARTED_AT_MS)
                prefs.remove(KEY_PINGS_SENT)
                prefs.remove(KEY_LAST_PING_MS)
                prefs.remove(KEY_TRIP_MODE)
                prefs.remove(KEY_STATUS_CODE)
                prefs.remove(KEY_STATUS_NOTE_CODE)
            } else {
                prefs[KEY_TRIP_ID] = trip.tripId
                prefs[KEY_ORG_ID] = trip.orgId
                prefs[KEY_BUS_KEY] = trip.busKey
                prefs[KEY_DRIVER_UID] = trip.driverUid
                prefs[KEY_SHIFT] = trip.shift.name
                prefs[KEY_STARTED_AT_MS] = trip.startedAtMs
                prefs[KEY_PINGS_SENT] = trip.pingsSent
                prefs[KEY_TRIP_MODE] = trip.tripMode.name
                prefs[KEY_STATUS_CODE] = trip.statusCode.ifBlank { BusLiveStatusCode.RUNNING.name }
                if (!trip.statusNoteCode.isNullOrBlank()) {
                    prefs[KEY_STATUS_NOTE_CODE] = trip.statusNoteCode
                } else {
                    prefs.remove(KEY_STATUS_NOTE_CODE)
                }
                if (trip.lastPingAtMs != null) {
                    prefs[KEY_LAST_PING_MS] = trip.lastPingAtMs
                } else {
                    prefs.remove(KEY_LAST_PING_MS)
                }
            }
        }
    }

    override suspend fun getPendingEndWrite(): PendingEndWrite? {
        val prefs = store.data.first()
        val tripId = prefs[KEY_PENDING_END_TRIP_ID]?.takeIf { it.isNotBlank() } ?: return null
        val orgId = prefs[KEY_PENDING_END_ORG_ID].orEmpty()
        val busKey = prefs[KEY_PENDING_END_BUS_KEY].orEmpty()
        val driverUid = prefs[KEY_PENDING_END_UID].orEmpty()
        val updatedAtMs = prefs[KEY_PENDING_END_TIME_MS] ?: 0L
        if (orgId.isBlank() || busKey.isBlank() || driverUid.isBlank()) return null
        val isPermanent = (prefs[KEY_PENDING_END_IS_PERMANENT] ?: 0) != 0
        val retryAttempts = (prefs[KEY_PENDING_END_RETRY_ATTEMPTS] ?: 0).coerceAtLeast(0)
        val nextRetryAtMs = (prefs[KEY_PENDING_END_NEXT_RETRY_MS] ?: 0L).coerceAtLeast(0L)
        return PendingEndWrite(
            orgId = orgId,
            busKey = busKey,
            driverUid = driverUid,
            tripId = tripId,
            updatedAtMs = updatedAtMs,
            isPermanentFailure = isPermanent,
            retryAttempts = retryAttempts,
            nextRetryAllowedAtMs = nextRetryAtMs
        )
    }

    override suspend fun savePendingEndWrite(pending: PendingEndWrite?) {
        store.edit { prefs ->
            if (pending == null) {
                prefs.remove(KEY_PENDING_END_TRIP_ID)
                prefs.remove(KEY_PENDING_END_ORG_ID)
                prefs.remove(KEY_PENDING_END_BUS_KEY)
                prefs.remove(KEY_PENDING_END_UID)
                prefs.remove(KEY_PENDING_END_TIME_MS)
                prefs.remove(KEY_PENDING_END_IS_PERMANENT)
                prefs.remove(KEY_PENDING_END_RETRY_ATTEMPTS)
                prefs.remove(KEY_PENDING_END_NEXT_RETRY_MS)
            } else {
                prefs[KEY_PENDING_END_TRIP_ID] = pending.tripId
                prefs[KEY_PENDING_END_ORG_ID] = pending.orgId
                prefs[KEY_PENDING_END_BUS_KEY] = pending.busKey
                prefs[KEY_PENDING_END_UID] = pending.driverUid
                prefs[KEY_PENDING_END_TIME_MS] = pending.updatedAtMs
                prefs[KEY_PENDING_END_IS_PERMANENT] = if (pending.isPermanentFailure) 1 else 0
                prefs[KEY_PENDING_END_RETRY_ATTEMPTS] = pending.retryAttempts.coerceAtLeast(0)
                prefs[KEY_PENDING_END_NEXT_RETRY_MS] = pending.nextRetryAllowedAtMs.coerceAtLeast(0L)
            }
        }
    }

    override suspend fun clearAll() {
        store.edit { prefs -> prefs.clear() }
    }

    companion object {
        private fun keyDailyDate(busKey: String) = stringPreferencesKey("daily_date_$busKey")
        private fun keyDailyCount(busKey: String) = intPreferencesKey("daily_count_$busKey")
        private val KEY_TRIP_ID = stringPreferencesKey("active_trip_id")
        private val KEY_ORG_ID = stringPreferencesKey("active_trip_org_id")
        private val KEY_BUS_KEY = stringPreferencesKey("active_trip_bus_key")
        private val KEY_DRIVER_UID = stringPreferencesKey("active_trip_driver_uid")
        private val KEY_SHIFT = stringPreferencesKey("active_trip_shift")
        private val KEY_STARTED_AT_MS = longPreferencesKey("active_trip_started_at_ms")
        private val KEY_PINGS_SENT = intPreferencesKey("active_trip_pings_sent")
        private val KEY_LAST_PING_MS = longPreferencesKey("active_trip_last_ping_ms")
        private val KEY_TRIP_MODE = stringPreferencesKey("active_trip_mode")
        private val KEY_STATUS_CODE = stringPreferencesKey("active_trip_status_code")
        private val KEY_STATUS_NOTE_CODE = stringPreferencesKey("active_trip_status_note_code")

        private val KEY_PENDING_END_TRIP_ID = stringPreferencesKey("pending_end_trip_id")
        private val KEY_PENDING_END_ORG_ID = stringPreferencesKey("pending_end_org_id")
        private val KEY_PENDING_END_BUS_KEY = stringPreferencesKey("pending_end_bus_key")
        private val KEY_PENDING_END_UID = stringPreferencesKey("pending_end_uid")
        private val KEY_PENDING_END_TIME_MS = longPreferencesKey("pending_end_updated_ms")
        private val KEY_PENDING_END_IS_PERMANENT = intPreferencesKey("pending_end_is_permanent")
        private val KEY_PENDING_END_RETRY_ATTEMPTS = intPreferencesKey("pending_end_retry_attempts")
        private val KEY_PENDING_END_NEXT_RETRY_MS = longPreferencesKey("pending_end_next_retry_ms")
    }
}

/**
 * Enforces hard local write budgets across trips and days in DataStore:
 * - Max 600 pings per trip
 * - Max 1,500 pings per bus per IST calendar day
 * Also persists active-trip crash recovery and single pending offline end-write.
 */
class SharedWriteBudget(
    private val store: TripBudgetStore,
    private val timeProvider: TimeProvider
) {
    private val mutex = Mutex()

    suspend fun snapshotFor(busKey: String, tripPingsSent: Int): BudgetSnapshot = mutex.withLock {
        val today = IstDateClassifier.todayIst(timeProvider.nowMs()).toIsoString()
        val daily = store.getDailyCount(busKey, today)
        BudgetSnapshot(
            tripPingsSent = tripPingsSent,
            busDailyPingsSent = daily,
            dailyIstDate = today
        )
    }

    suspend fun canSendPing(busKey: String, tripPingsSent: Int): Boolean =
        snapshotFor(busKey, tripPingsSent).canWritePing

    suspend fun recordPingWrite(busKey: String, tripPingsSent: Int): BudgetSnapshot = mutex.withLock {
        val today = IstDateClassifier.todayIst(timeProvider.nowMs()).toIsoString()
        val currentDaily = store.getDailyCount(busKey, today)
        val updatedDaily = currentDaily + 1
        store.setDailyCount(busKey, today, updatedDaily)
        val active = store.getActiveTrip()
        if (active != null && active.busKey == busKey) {
            store.saveActiveTrip(
                active.copy(
                    pingsSent = tripPingsSent,
                    lastPingAtMs = timeProvider.nowMs()
                )
            )
        }
        BudgetSnapshot(
            tripPingsSent = tripPingsSent,
            busDailyPingsSent = updatedDaily,
            dailyIstDate = today
        )
    }

    suspend fun getPersistedActiveTrip(): PersistedActiveTrip? = mutex.withLock {
        store.getActiveTrip()
    }

    suspend fun savePersistedActiveTrip(trip: PersistedActiveTrip?) = mutex.withLock {
        store.saveActiveTrip(trip)
    }

    suspend fun updateActiveTripStatus(statusCode: String, statusNoteCode: String?) = mutex.withLock {
        val active = store.getActiveTrip() ?: return@withLock
        store.saveActiveTrip(active.copy(statusCode = statusCode, statusNoteCode = statusNoteCode))
    }

    suspend fun getPendingEndWrite(): PendingEndWrite? = mutex.withLock {
        store.getPendingEndWrite()
    }

    suspend fun savePendingEndWrite(pending: PendingEndWrite?) = mutex.withLock {
        store.savePendingEndWrite(pending)
    }

    suspend fun clearAll() = mutex.withLock {
        store.clearAll()
    }

    companion object {
        const val MAX_PINGS_PER_TRIP = 600
        const val MAX_PINGS_PER_BUS_PER_DAY = 1500
    }
}
