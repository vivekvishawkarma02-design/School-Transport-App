package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.TrustedClockSnapshot
import com.example.domain.VehiclePlan
import com.example.domain.VehiclePlanResolver
import com.example.model.BusSummary
import com.example.model.VehicleTier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

private val Context.trustedClockDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "transport_trusted_clock_plan"
)

interface TrustedClockGateway {
    val snapshotFlow: StateFlow<TrustedClockSnapshot>
    suspend fun loadInitialSnapshot(): TrustedClockSnapshot
    suspend fun recordServerReadObservation(
        isFromCache: Boolean,
        serverDocTimestampMs: Long?,
        deviceWallNowMs: Long
    ): TrustedClockSnapshot
    suspend fun cacheVehiclePlans(buses: List<BusSummary>)
    suspend fun loadCachedVehiclePlan(busKey: String): VehiclePlan?
    suspend fun clearAll()
}

class InMemoryTrustedClockGateway : TrustedClockGateway {
    private val mutex = Mutex()
    private val cachedPlans = LinkedHashMap<String, VehiclePlan>()
    private val _snapshotFlow = MutableStateFlow(TrustedClockSnapshot())
    override val snapshotFlow: StateFlow<TrustedClockSnapshot> = _snapshotFlow.asStateFlow()

    override suspend fun loadInitialSnapshot(): TrustedClockSnapshot = _snapshotFlow.value

    override suspend fun recordServerReadObservation(
        isFromCache: Boolean,
        serverDocTimestampMs: Long?,
        deviceWallNowMs: Long
    ): TrustedClockSnapshot = mutex.withLock {
        val current = _snapshotFlow.value
        val updated = computeNextClockSnapshot(
            current = current,
            isFromCache = isFromCache,
            serverDocTimestampMs = serverDocTimestampMs,
            deviceWallNowMs = deviceWallNowMs
        )
        _snapshotFlow.value = updated
        updated
    }

    override suspend fun cacheVehiclePlans(buses: List<BusSummary>) = mutex.withLock {
        for (bus in buses) {
            if (bus.busKey.isNotBlank()) {
                cachedPlans[bus.busKey] = bus.vehiclePlan
            }
        }
    }

    override suspend fun loadCachedVehiclePlan(busKey: String): VehiclePlan? = mutex.withLock {
        cachedPlans[busKey]
    }

    override suspend fun clearAll() = mutex.withLock {
        cachedPlans.clear()
        _snapshotFlow.value = TrustedClockSnapshot()
    }
}

class DataStoreTrustedClockGateway internal constructor(
    private val store: DataStore<Preferences>
) : TrustedClockGateway {
    constructor(context: Context) : this(context.applicationContext.trustedClockDataStore)
    private val mutex = Mutex()
    private val _snapshotFlow = MutableStateFlow(TrustedClockSnapshot())
    override val snapshotFlow: StateFlow<TrustedClockSnapshot> = _snapshotFlow.asStateFlow()

    override suspend fun loadInitialSnapshot(): TrustedClockSnapshot = mutex.withLock {
        val prefs = store.data.first()
        val snap = TrustedClockSnapshot(
            lastTrustedServerMs = prefs[KEY_LAST_TRUSTED_SERVER_MS]?.takeIf { it > 0L },
            confirmedByFreshServerRead = prefs[KEY_CONFIRMED_FRESH_SERVER] ?: false
        )
        _snapshotFlow.value = snap
        snap
    }

    override suspend fun recordServerReadObservation(
        isFromCache: Boolean,
        serverDocTimestampMs: Long?,
        deviceWallNowMs: Long
    ): TrustedClockSnapshot = mutex.withLock {
        val prefs = store.data.first()
        val current = TrustedClockSnapshot(
            lastTrustedServerMs = prefs[KEY_LAST_TRUSTED_SERVER_MS]?.takeIf { it > 0L },
            confirmedByFreshServerRead = prefs[KEY_CONFIRMED_FRESH_SERVER] ?: false
        )
        val updated = computeNextClockSnapshot(
            current = current,
            isFromCache = isFromCache,
            serverDocTimestampMs = serverDocTimestampMs,
            deviceWallNowMs = deviceWallNowMs
        )
        store.edit { editPrefs ->
            val trusted = updated.lastTrustedServerMs
            if (trusted != null && trusted > 0L) {
                editPrefs[KEY_LAST_TRUSTED_SERVER_MS] = trusted
            } else {
                editPrefs.remove(KEY_LAST_TRUSTED_SERVER_MS)
            }
            editPrefs[KEY_CONFIRMED_FRESH_SERVER] = updated.confirmedByFreshServerRead
        }
        _snapshotFlow.value = updated
        updated
    }

    override suspend fun cacheVehiclePlans(buses: List<BusSummary>): Unit = mutex.withLock {
        store.edit { prefs ->
            for (bus in buses) {
                if (bus.busKey.isBlank()) continue
                prefs[planKeyForBus(bus.busKey)] = encodePlan(bus.vehiclePlan)
            }
        }
    }

    override suspend fun loadCachedVehiclePlan(busKey: String): VehiclePlan? = mutex.withLock {
        if (busKey.isBlank()) return@withLock null
        val raw = store.data.first()[planKeyForBus(busKey)] ?: return@withLock null
        decodePlan(raw)
    }

    override suspend fun clearAll() = mutex.withLock {
        store.edit { prefs -> prefs.clear() }
        _snapshotFlow.value = TrustedClockSnapshot()
    }

    private fun encodePlan(plan: VehiclePlan): String = JSONObject().apply {
        put("tier", plan.tier.name)
        put("hasExplicitTier", plan.hasExplicitTier)
        put("planSource", plan.planSource)
        plan.validUntilMs?.let { put("validUntilMs", it) }
        plan.graceUntilMs?.let { put("graceUntilMs", it) }
        plan.maxVehicles?.let { put("maxVehicles", it) }
        plan.activePaidVehicles?.let { put("activePaidVehicles", it) }
        plan.vehicleRank?.let { put("vehicleRank", it) }
        plan.planUpdatedAtMs?.let { put("planUpdatedAtMs", it) }
    }.toString()

    private fun decodePlan(raw: String): VehiclePlan? = try {
        val obj = JSONObject(raw)
        val tier = enumValues<VehicleTier>()
            .firstOrNull { it.name == obj.optString("tier") } ?: VehicleTier.FREE
        VehiclePlan(
            tier = tier,
            hasExplicitTier = obj.optBoolean("hasExplicitTier", false),
            planSource = obj.optString("planSource", ""),
            validUntilMs = if (obj.has("validUntilMs") && !obj.isNull("validUntilMs")) obj.optLong("validUntilMs") else null,
            graceUntilMs = if (obj.has("graceUntilMs") && !obj.isNull("graceUntilMs")) obj.optLong("graceUntilMs") else null,
            maxVehicles = if (obj.has("maxVehicles") && !obj.isNull("maxVehicles")) obj.optInt("maxVehicles") else null,
            activePaidVehicles = if (obj.has("activePaidVehicles") && !obj.isNull("activePaidVehicles")) obj.optInt("activePaidVehicles") else null,
            vehicleRank = if (obj.has("vehicleRank") && !obj.isNull("vehicleRank")) obj.optInt("vehicleRank") else null,
            planUpdatedAtMs = if (obj.has("planUpdatedAtMs") && !obj.isNull("planUpdatedAtMs")) obj.optLong("planUpdatedAtMs") else null
        )
    } catch (_: Exception) {
        null
    }

    companion object {
        private val KEY_LAST_TRUSTED_SERVER_MS = longPreferencesKey("last_trusted_server_ms")
        private val KEY_CONFIRMED_FRESH_SERVER = booleanPreferencesKey("confirmed_fresh_server")
        private fun planKeyForBus(busKey: String) = stringPreferencesKey("cached_plan_$busKey")
    }
}

internal fun computeNextClockSnapshot(
    current: TrustedClockSnapshot,
    isFromCache: Boolean,
    serverDocTimestampMs: Long?,
    deviceWallNowMs: Long
): TrustedClockSnapshot {
    val existingServer = current.lastTrustedServerMs?.takeIf { it > 0L } ?: 0L
    val docServer = serverDocTimestampMs?.takeIf { it > 0L } ?: 0L

    if (isFromCache) {
        val maxTrusted = maxOf(existingServer, docServer).takeIf { it > 0L }
        val rolledBack = maxTrusted != null &&
            (maxTrusted - deviceWallNowMs) > VehiclePlanResolver.CLOCK_ROLLBACK_THRESHOLD_MS
        return TrustedClockSnapshot(
            lastTrustedServerMs = maxTrusted,
            confirmedByFreshServerRead = if (rolledBack) false else current.confirmedByFreshServerRead
        )
    }

    // Confirmed non-cache read: advance monotonic trusted server reference safely
    val wallNotRolledBack = existingServer == 0L ||
        (existingServer - deviceWallNowMs) <= VehiclePlanResolver.CLOCK_ROLLBACK_THRESHOLD_MS
    val candidateWall = if (wallNotRolledBack && deviceWallNowMs > 0L) deviceWallNowMs else 0L
    val nextTrusted = maxOf(existingServer, docServer, candidateWall).takeIf { it > 0L }
    return TrustedClockSnapshot(
        lastTrustedServerMs = nextTrusted,
        confirmedByFreshServerRead = true
    )
}
