package com.example

import com.example.data.BusLiveRepository
import com.example.data.BusLiveStore
import com.example.data.BusLiveWriteResult
import com.example.data.InMemoryTripBudgetStore
import com.example.data.PersistedActiveTrip
import com.example.data.SharedWriteBudget
import com.example.data.TripEndReason
import com.example.data.TripLifecyclePhase
import com.example.data.TripStateMachine
import com.example.domain.DesiredLocationAccuracy
import com.example.domain.LocationSample
import com.example.domain.PingPolicyConfig
import com.example.domain.TimeProvider
import com.example.location.LocationSource
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusSummary
import com.example.model.RouteShift
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class RecordingLiveStore : BusLiveStore {
    val starts = mutableListOf<Map<String, Any>>()
    val pings = mutableListOf<Map<String, Any>>()
    val ends = mutableListOf<Map<String, Any>>()

    override suspend fun getLiveDoc(orgId: String, busKey: String): Map<String, Any?>? = null
    override suspend fun setStartDoc(orgId: String, busKey: String, fields: Map<String, Any>) { starts += fields }
    override suspend fun updatePingDoc(orgId: String, busKey: String, fields: Map<String, Any>) { pings += fields }
    override suspend fun updateEndDoc(orgId: String, busKey: String, fields: Map<String, Any>) { ends += fields }
}

private class ScriptedLocationSource : LocationSource {
    val flow = MutableSharedFlow<LocationSample>(replay = 0, extraBufferCapacity = 16)
    override fun observeLocations(desiredAccuracy: Flow<DesiredLocationAccuracy>): Flow<LocationSample> = flow
}

@OptIn(ExperimentalCoroutinesApi::class)
class TripStateMachineTest {

    private val stops = listOf(
        BusStop(order = 1, stopName = "Stop A", lat = 28.6279, lng = 77.3649),
        BusStop(order = 2, stopName = "Stop B", lat = 28.6422, lng = 77.3595)
    )

    private val bus = BusSummary(
        schemaVersion = 1,
        orgId = "org_1",
        busKey = "bus_07",
        busName = "Bus 07",
        driverUids = listOf("uid_driver"),
        status = BusStatus.ACTIVE,
        routes = listOf(BusRoute("Morning", RouteShift.MORNING, stops))
    )

    @Test
    fun `startTrip acquires first fix sends pings increments budget and ends cleanly`() = runTest {
        var now = 1_000_000L
        var online = true
        var platformStarted = false
        var platformStopped = false

        val store = RecordingLiveStore()
        val repo = BusLiveRepository(store, TimeProvider { now }, { online }, { "TS" }, { "DEL" })
        val budget = SharedWriteBudget(InMemoryTripBudgetStore(), TimeProvider { now })
        val sm = TripStateMachine(
            scope = backgroundScope,
            timeProvider = TimeProvider { now },
            budget = budget,
            isOnlineProvider = { online },
            onStartPlatformService = { platformStarted = true },
            onStopPlatformService = { platformStopped = true }
        )
        val locSource = ScriptedLocationSource()

        val startRes = sm.startTrip(
            bus = bus,
            driverUid = "uid_driver",
            shift = RouteShift.MORNING,
            stops = stops,
            repository = repo,
            locationSource = locSource,
            config = PingPolicyConfig(pingNearSeconds = 30, pingFarSeconds = 60),
            isDemoMode = false
        )
        assertTrue(startRes.isSuccess)
        assertTrue(platformStarted)
        assertEquals(TripLifecyclePhase.ACQUIRING_FIRST_FIX, sm.state.value.phase)
        runCurrent()

        // Emit first fix -> transitions to RUNNING & writes start doc
        locSource.flow.emit(LocationSample(28.6279, 77.3649, accuracyM = 12.0, speedMps = 6f, timestampMs = now))
        runCurrent()
        assertEquals(TripLifecyclePhase.RUNNING, sm.state.value.phase)
        assertEquals(1, store.starts.size)
        assertEquals(1, sm.state.value.budgetSnapshot.busDailyPingsSent)

        // Emit 35s later within 1000m of Stop B (~880m away) -> sends near-stop ping & increments budget
        now += 35_000L
        locSource.flow.emit(LocationSample(28.6345, 77.3620, accuracyM = 12.0, speedMps = 7f, timestampMs = now))
        runCurrent()
        assertEquals(1, store.pings.size)
        assertEquals(2, sm.state.value.budgetSnapshot.busDailyPingsSent)

        // End trip -> writes ENDED and stops service
        now += 10_000L
        val endRes = sm.endTrip(TripEndReason.USER_TAP)
        assertTrue(endRes.isSuccess)
        assertTrue(platformStopped)
        assertEquals(TripLifecyclePhase.IDLE, sm.state.value.phase)
        assertEquals(1, store.ends.size)
        assertNull(budget.getPersistedActiveTrip())
    }

    @Test
    fun `crash recovery detects unclosed persisted trip and ends it cleanly`() = runTest {
        val now = 2_000_000L
        val budgetStore = InMemoryTripBudgetStore()
        budgetStore.saveActiveTrip(
            PersistedActiveTrip(
                orgId = "org_1",
                busKey = "bus_07",
                driverUid = "uid_driver",
                tripId = "TRIP_CRASH_01",
                shift = RouteShift.MORNING,
                startedAtMs = now - 300_000L,
                pingsSent = 4,
                lastPingAtMs = now - 120_000L
            )
        )
        val store = RecordingLiveStore()
        val repo = BusLiveRepository(store, TimeProvider { now }, { true }, { "TS" }, { "DEL" })
        val budget = SharedWriteBudget(budgetStore, TimeProvider { now })
        val sm = TripStateMachine(
            scope = backgroundScope,
            timeProvider = TimeProvider { now },
            budget = budget,
            isOnlineProvider = { true }
        )

        sm.inspectStartupRecovery("uid_driver")
        assertNotNull(sm.state.value.unclosedTripRecovery)
        assertEquals("TRIP_CRASH_01", sm.state.value.unclosedTripRecovery?.tripId)

        val recoverRes = sm.recoverAndEndInterruptedTrip(listOf(bus), repo)
        assertTrue(recoverRes.isSuccess)
        assertEquals(1, store.ends.size)
        assertNull(sm.state.value.unclosedTripRecovery)
        assertNull(budget.getPersistedActiveTrip())
    }

    @Test
    fun `auto-end watchdog closes trip automatically after tripMaxMinutes`() = runTest {
        var now = 3_000_000L
        var autoNotified = false
        val store = RecordingLiveStore()
        val repo = BusLiveRepository(store, TimeProvider { now }, { true }, { "TS" }, { "DEL" })
        val budget = SharedWriteBudget(InMemoryTripBudgetStore(), TimeProvider { now })
        val sm = TripStateMachine(
            scope = backgroundScope,
            timeProvider = TimeProvider { now },
            budget = budget,
            isOnlineProvider = { true },
            onTripAutoEndedNotice = { if (it) autoNotified = true }
        )
        val locSource = ScriptedLocationSource()

        sm.startTrip(
            bus = bus,
            driverUid = "uid_driver",
            shift = RouteShift.MORNING,
            stops = stops,
            repository = repo,
            locationSource = locSource,
            config = PingPolicyConfig(tripMaxMinutes = 30),
            isDemoMode = false
        )
        runCurrent()
        locSource.flow.emit(LocationSample(28.6279, 77.3649, accuracyM = 10.0, timestampMs = now))
        runCurrent()
        assertEquals(TripLifecyclePhase.RUNNING, sm.state.value.phase)

        // Advance both simulated clock & virtual coroutine time past 30 minutes
        now += 31 * 60_000L
        advanceTimeBy(30 * 60_000L + 1_000L)
        runCurrent()

        assertEquals(TripLifecyclePhase.IDLE, sm.state.value.phase)
        assertEquals(1, store.ends.size)
        assertTrue(autoNotified)
    }

    @Test
    fun `offline endTrip queues single end write and flushes when network returns`() = runTest {
        var now = 4_000_000L
        var online = true
        val store = RecordingLiveStore()
        val repo = BusLiveRepository(store, TimeProvider { now }, { online }, { "TS" }, { "DEL" })
        val budget = SharedWriteBudget(InMemoryTripBudgetStore(), TimeProvider { now })
        val sm = TripStateMachine(
            scope = backgroundScope,
            timeProvider = TimeProvider { now },
            budget = budget,
            isOnlineProvider = { online }
        )
        val locSource = ScriptedLocationSource()

        sm.startTrip(
            bus = bus,
            driverUid = "uid_driver",
            shift = RouteShift.MORNING,
            stops = stops,
            repository = repo,
            locationSource = locSource,
            config = PingPolicyConfig(),
            isDemoMode = false
        )
        runCurrent()
        locSource.flow.emit(LocationSample(28.6279, 77.3649, accuracyM = 10.0, timestampMs = now))
        runCurrent()

        // Drop offline then end trip
        online = false
        val endRes = sm.endTrip(TripEndReason.USER_TAP)
        assertTrue(endRes.isSuccess)
        assertTrue(endRes.getOrNull() is BusLiveWriteResult.QueuedOfflineEnd)
        assertEquals(0, store.ends.size)
        assertNotNull(sm.state.value.pendingOfflineEnd)

        // Come back online -> flush sends end update and clears pending state
        online = true
        val flushed = sm.flushPendingEndIfOnline(listOf(bus), repo)
        assertTrue(flushed)
        assertEquals(1, store.ends.size)
        assertNull(sm.state.value.pendingOfflineEnd)
    }
}
