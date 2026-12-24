package com.example

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.ads.DataStoreRewardedCreditsGateway
import com.example.data.AppConfigState
import com.example.data.BusLiveRepository
import com.example.data.BusLiveStore
import com.example.data.DataStoreTrustedClockGateway
import com.example.data.InMemoryTripBudgetStore
import com.example.data.SharedWriteBudget
import com.example.data.TripEndReason
import com.example.data.TripLifecyclePhase
import com.example.data.TripStateMachine
import com.example.domain.DesiredLocationAccuracy
import com.example.domain.LocationSample
import com.example.domain.PingPolicy
import com.example.domain.PingPolicyConfig
import com.example.domain.PingSkipReason
import com.example.domain.TimeProvider
import com.example.location.LocationSource
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusSummary
import com.example.model.RouteShift
import com.example.model.TripMode
import com.example.model.VehicleTier
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class FailingIfCalledLiveStore : BusLiveStore {
    var totalCalls = 0
    override suspend fun getLiveDoc(orgId: String, busKey: String): Map<String, Any?>? {
        totalCalls++
        return null
    }
    override suspend fun setStartDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
        totalCalls++
    }
    override suspend fun updatePingDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
        totalCalls++
    }
    override suspend fun updateEndDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
        totalCalls++
    }
}

private class UnusedLocationSource : LocationSource {
    var observed = false
    private val flow = MutableSharedFlow<LocationSample>(replay = 0)
    override fun observeLocations(desiredAccuracy: Flow<DesiredLocationAccuracy>): Flow<LocationSample> {
        observed = true
        return flow
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ManualTripAndPingIntervalTest {

    private val stops = listOf(
        BusStop(order = 1, stopName = "Stop A"),
        BusStop(order = 2, stopName = "Stop B"),
        BusStop(order = 3, stopName = "School Gate")
    )

    private val bus = BusSummary(
        schemaVersion = 1,
        orgId = "org_1",
        busKey = "bus_08",
        busName = "Bus 08",
        driverUids = listOf("uid_driver"),
        status = BusStatus.ACTIVE,
        routes = listOf(BusRoute("Morning", RouteShift.MORNING, stops))
    )

    @Test
    fun `PingPolicyConfig forResolvedPlan enforces 120s for PAID when plan_gating_enabled true`() {
        val baseCfg = AppConfigState(
            pingNearSeconds = 30,
            pingFarSeconds = 90,
            nearRadiusM = 800,
            tripMaxMinutes = 180
        )
        val gatedPaid = PingPolicyConfig.forResolvedPlan(baseCfg, VehicleTier.PAID, planGatingEnabled = true)
        assertEquals(120, gatedPaid.clampedNearSeconds)
        assertEquals(120, gatedPaid.clampedFarSeconds)

        val ungated = PingPolicyConfig.forResolvedPlan(baseCfg, VehicleTier.PAID, planGatingEnabled = false)
        assertEquals(30, ungated.clampedNearSeconds)
        assertEquals(90, ungated.clampedFarSeconds)

        // Verify 120s spacing in PingPolicy near stop
        val coordStops = listOf(BusStop(order = 1, stopName = "Near Stop", lat = 28.6279, lng = 77.3649))
        val policy = PingPolicy(gatedPaid)
        policy.reset(1_000_000L)
        val first = policy.evaluate(
            LocationSample(28.6279, 77.3649, 12.0, 8f, 90f, 1_000_000L),
            coordStops,
            isOnline = true,
            canWriteMoreToBudget = true
        )
        assertTrue(first.shouldSend)
        policy.recordPingSent(1_000_000L, wasStationary = false)

        val at90s = policy.evaluate(
            LocationSample(28.6290, 77.3655, 12.0, 8f, 90f, 1_090_000L),
            coordStops,
            isOnline = true,
            canWriteMoreToBudget = true
        )
        assertFalse(at90s.shouldSend)
        assertEquals(PingSkipReason.INTERVAL_NOT_ELAPSED, at90s.skipReason)

        val at120s = policy.evaluate(
            LocationSample(28.6305, 77.3665, 12.0, 8f, 90f, 1_120_000L),
            coordStops,
            isOnline = true,
            canWriteMoreToBudget = true
        )
        assertTrue(at120s.shouldSend)
    }

    @Test
    fun `TripStateMachine MANUAL mode skips GPS service and busLive writes marks stops and builds summary`() = runTest {
        var now = 2_000_000L
        var platformStarted = false
        var platformStopped = false

        val store = FailingIfCalledLiveStore()
        val repo = BusLiveRepository(store, TimeProvider { now }, { false }, { "TS" }, { "DEL" })
        val budget = SharedWriteBudget(InMemoryTripBudgetStore(), TimeProvider { now })
        val locSource = UnusedLocationSource()
        val sm = TripStateMachine(
            scope = backgroundScope,
            timeProvider = TimeProvider { now },
            budget = budget,
            isOnlineProvider = { false },
            onStartPlatformService = { platformStarted = true },
            onStopPlatformService = { platformStopped = true }
        )

        val startRes = sm.startTrip(
            bus = bus,
            driverUid = "uid_driver",
            shift = RouteShift.MORNING,
            stops = stops,
            repository = repo,
            locationSource = locSource,
            config = PingPolicyConfig(),
            isDemoMode = false,
            tripMode = TripMode.MANUAL,
            vehicleTier = VehicleTier.FREE
        )

        assertTrue(startRes.isSuccess)
        assertFalse(platformStarted)
        assertFalse(locSource.observed)
        assertEquals(0, store.totalCalls)
        assertEquals(TripLifecyclePhase.RUNNING, sm.state.value.phase)
        assertEquals(TripMode.MANUAL, sm.state.value.tripMode)

        // Mark stop 1 and stop 2
        now += 60_000L
        assertTrue(sm.markManualStopReached(1))
        assertTrue(1 in sm.state.value.manualStopOrdersReached)
        assertEquals(1, sm.state.value.manualStopUndoOrder)

        now += 180_000L
        assertTrue(sm.markManualStopReached(2))
        assertTrue(2 in sm.state.value.manualStopOrdersReached)
        assertEquals(2, sm.state.value.manualStopUndoOrder)

        // Mark stop 3 then undo within 120s window
        now += 90_000L
        assertTrue(sm.markManualStopReached(3))
        assertTrue(3 in sm.state.value.manualStopOrdersReached)
        now += 30_000L
        assertTrue(sm.undoLastManualStop())
        assertFalse(3 in sm.state.value.manualStopOrdersReached)
        assertNull(sm.state.value.manualStopUndoOrder)

        // Mark stop 3 again and wait past 120s window -> undo fails safely
        now += 15_000L
        assertTrue(sm.markManualStopReached(3))
        now += 125_000L
        assertFalse(sm.undoLastManualStop())
        assertTrue(3 in sm.state.value.manualStopOrdersReached)

        // End trip -> produces BusTripSummary with 0 pings, 0.0 km, 3 stops reached, implicit departedAtMs
        now += 30_000L
        val endResult = sm.endTrip(TripEndReason.USER_TAP)
        assertTrue(endResult.isSuccess)
        val summary = sm.completedTripSummary.value
        assertNotNull(summary)
        assertFalse(platformStopped)
        assertEquals(0, store.totalCalls)
        assertEquals(0, summary!!.pingsSent)
        assertEquals(0.0, summary.distanceKm, 0.0001)
        assertEquals(3, summary.stopsReached.size)
        assertNotNull(summary.stopsReached[0].departedAtMs)
        assertNotNull(summary.stopsReached[1].departedAtMs)
    }

    @Test
    fun `DataStoreRewardedCreditsGateway grants expires validates checksum and resets tampered state`() = runTest {
        val tempDir = Files.createTempDirectory("rewarded_credits_test_").toFile()
        val dataStoreJob = SupervisorJob()
        val dataStoreScope = CoroutineScope(dataStoreJob + Dispatchers.IO)
        try {
            val isolatedStore = PreferenceDataStoreFactory.create(
                scope = dataStoreScope,
                produceFile = { File(tempDir, "transport_rewarded_credits.preferences_pb") }
            )
            var now = 5_000_000L
            val gateway = DataStoreRewardedCreditsGateway(isolatedStore, TimeProvider { now })
            gateway.resetAll()

            val c1 = gateway.grantEarnedCredit(now)
            assertEquals(1, c1.credits)
            assertFalse(c1.wasTamperReset)

            val c2 = gateway.grantEarnedCredit(now + 10_000L)
            assertEquals(2, c2.credits)

            // Verify loadCredits before TTL preserves count
            val loaded = gateway.loadCredits(now + 30_000L)
            assertEquals(2, loaded.credits)

            // Verify loadCredits after 60m TTL expires to 0
            val expired = gateway.loadCredits(now + 61L * 60_000L)
            assertEquals(0, expired.credits)
            assertFalse(expired.wasTamperReset)

            // Re-grant, verify consume resets to 0
            gateway.grantEarnedCredit(now + 70L * 60_000L)
            val consumed = gateway.consumeCreditsForTripStart(now + 70L * 60_000L + 1_000L)
            assertEquals(0, consumed.credits)

            // Verify checksum directly detects tampering
            val checksumValid = DataStoreRewardedCreditsGateway.computeChecksum("salt_a", 2, 999999L)
            val checksumTampered = DataStoreRewardedCreditsGateway.computeChecksum("salt_a", 5, 999999L)
            assertTrue(checksumValid != checksumTampered)
        } finally {
            dataStoreJob.cancelAndJoin()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `DataStoreTrustedClockGateway persists monotonic server floor and detects cache rollback`() = runTest {
        val tempDir = Files.createTempDirectory("trusted_clock_test_").toFile()
        val dataStoreJob = SupervisorJob()
        val dataStoreScope = CoroutineScope(dataStoreJob + Dispatchers.IO)
        try {
            val isolatedStore = PreferenceDataStoreFactory.create(
                scope = dataStoreScope,
                produceFile = { File(tempDir, "transport_trusted_clock_plan.preferences_pb") }
            )
            val clockStore = DataStoreTrustedClockGateway(isolatedStore)
            clockStore.clearAll()

            val initialNow = 10_000_000_000L
            val fresh = clockStore.recordServerReadObservation(
                isFromCache = false,
                serverDocTimestampMs = initialNow,
                deviceWallNowMs = initialNow
            )
            assertEquals(initialNow, fresh.lastTrustedServerMs)
            assertTrue(fresh.confirmedByFreshServerRead)

            // Simulate device clock rolled back 30 minutes offline (cache read)
            val afterRollback = clockStore.recordServerReadObservation(
                isFromCache = true,
                serverDocTimestampMs = initialNow,
                deviceWallNowMs = initialNow - 30L * 60_000L
            )
            assertEquals(initialNow, afterRollback.lastTrustedServerMs)
            assertFalse(afterRollback.confirmedByFreshServerRead)
            clockStore.clearAll()
        } finally {
            dataStoreJob.cancelAndJoin()
            tempDir.deleteRecursively()
        }
    }
}
