package com.example

import com.example.data.BusLivePingPayload
import com.example.data.BusLiveRepository
import com.example.data.BusLiveStore
import com.example.data.BusLiveWriteResult
import com.example.data.BusTripRepository
import com.example.data.BusTripStore
import com.example.data.ChildBusStatusRepository
import com.example.data.ChildBusStatusStore
import com.example.data.InMemoryPendingMarkQueueStore
import com.example.data.InMemoryTripBudgetStore
import com.example.data.InMemoryTripHistoryLocalStore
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
import com.example.model.BoardingStatus
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusSummary
import com.example.model.BusTripSummary
import com.example.model.PendingMarkOp
import com.example.model.PendingMarkOpType
import com.example.model.RouteShift
import com.example.model.TripEndedBy
import com.example.model.TripMode
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.runCurrent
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

private class T15FakeLiveStore(
    private val endFailure: Exception? = null
) : BusLiveStore {
    val starts = mutableListOf<Map<String, Any>>()
    val pings = mutableListOf<Map<String, Any>>()
    val ends = mutableListOf<Map<String, Any>>()

    override suspend fun getLiveDoc(orgId: String, busKey: String): Map<String, Any?>? = null

    override suspend fun setStartDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
        starts += fields
    }

    override suspend fun updatePingDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
        pings += fields
    }

    override suspend fun updateEndDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
        endFailure?.let { throw it }
        ends += fields
    }
}

private class T15ManualLocationSource : LocationSource {
    val flow = MutableSharedFlow<LocationSample>(replay = 0, extraBufferCapacity = 16)
    override fun observeLocations(desiredAccuracy: Flow<DesiredLocationAccuracy>): Flow<LocationSample> = flow
}

private class T15NoOpTripStore : BusTripStore {
    override suspend fun createTripSummary(orgId: String, docId: String, fields: Map<String, Any>) = Unit
    override suspend fun fetchRecentTrips(
        orgId: String,
        busKey: String,
        cutoffDateIso: String
    ): List<Pair<String, Map<String, Any?>>> = emptyList()
}

private class T15NoOpChildStatusStore : ChildBusStatusStore {
    override suspend fun fetchBusDateRecords(
        orgId: String,
        busKey: String,
        dateIso: String
    ): List<Pair<String, Map<String, Any?>>> = emptyList()
    override suspend fun getSingleDoc(orgId: String, docId: String): Map<String, Any?>? = null
    override suspend fun createDoc(orgId: String, docId: String, fields: Map<String, Any>) = Unit
    override suspend fun updateDoc(orgId: String, docId: String, fields: Map<String, Any>) = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocationBatteryAndEdgeCasesT15Test {

    private val stops = listOf(
        BusStop(order = 1, stopName = "Stop A", lat = 28.6279, lng = 77.3649),
        BusStop(order = 2, stopName = "Stop B", lat = 28.6422, lng = 77.3595)
    )

    private val bus = BusSummary(
        schemaVersion = 1,
        orgId = "org_t15",
        busKey = "bus_t15",
        busName = "Test Bus 15",
        driverUids = listOf("uid_t15"),
        status = BusStatus.ACTIVE,
        routes = listOf(BusRoute("Morning", RouteShift.MORNING, stops))
    )

    private fun fakeClock(initialMs: Long): Pair<TimeProvider, (Long) -> Unit> {
        var now = initialMs
        return object : TimeProvider {
            override fun nowMs(): Long = now
        } to { next: Long -> now = next }
    }

    @Test
    fun noLocationWriteAfterTripEnd() = runTest {
        val (clock, setClock) = fakeClock(1_700_000_000_000L)
        val liveStore = T15FakeLiveStore()
        val liveRepo = BusLiveRepository(
            store = liveStore,
            timeProvider = clock,
            isOnlineProvider = { true },
            serverTimestampToken = { "SERVER_TS" },
            deleteFieldToken = { "DELETE_FIELD" }
        )
        val budget = SharedWriteBudget(InMemoryTripBudgetStore(), clock)
        var serviceStops = 0
        val sm = TripStateMachine(
            scope = this,
            timeProvider = clock,
            budget = budget,
            isOnlineProvider = { true },
            onStopPlatformService = { serviceStops++ }
        )
        val locSource = T15ManualLocationSource()

        val startRes = sm.startTrip(
            bus = bus,
            driverUid = "uid_t15",
            shift = RouteShift.MORNING,
            stops = stops,
            repository = liveRepo,
            locationSource = locSource,
            config = PingPolicyConfig(pingNearSeconds = 20, pingFarSeconds = 60, tripMaxMinutes = 240),
            isDemoMode = false
        )
        assertTrue(startRes.isSuccess)
        runCurrent()

        locSource.flow.emit(LocationSample(28.6279, 77.3649, 10.0, 5f, 90f, clock.nowMs()))
        runCurrent()
        assertEquals(1, liveStore.starts.size)
        val staleGen = liveRepo.currentGeneration()
        val activeTripId = sm.state.value.tripId

        // One valid ping before end
        setClock(clock.nowMs() + 65_000L)
        locSource.flow.emit(LocationSample(28.6350, 77.3620, 10.0, 8f, 45f, clock.nowMs()))
        runCurrent()
        val pingsBeforeEnd = liveStore.pings.size

        // End trip
        val endRes = sm.endTrip(TripEndReason.USER_TAP)
        assertTrue(endRes.isSuccess)
        assertEquals(1, liveStore.ends.size)
        assertTrue(serviceStops >= 1)

        // Emit more samples + direct stale sendPing after trip ended
        setClock(clock.nowMs() + 120_000L)
        locSource.flow.emit(LocationSample(28.6400, 77.3600, 8.0, 9f, 45f, clock.nowMs()))
        runCurrent()

        val directPingAfterEnd = liveRepo.sendPing(
            bus = bus,
            payload = BusLivePingPayload(
                orgId = bus.orgId,
                busKey = bus.busKey,
                driverUid = "uid_t15",
                tripId = activeTripId,
                lat = 28.6410,
                lng = 77.3598,
                accuracyM = 8,
                updatedAtMs = clock.nowMs()
            ),
            expectedGeneration = staleGen
        )
        assertEquals(BusLiveWriteResult.StaleDiscarded, directPingAfterEnd)
        assertEquals(pingsBeforeEnd, liveStore.pings.size)
    }

    @Test
    fun startupRecoveryResumesUnderMaxDurationWithoutSecondStartDoc() = runTest {
        val startMs = 1_700_000_000_000L
        val (clock, _) = fakeClock(startMs + 15 * 60_000L) // 15 min elapsed
        val budgetStore = InMemoryTripBudgetStore()
        val budget = SharedWriteBudget(budgetStore, clock)
        budget.savePersistedActiveTrip(
            PersistedActiveTrip(
                orgId = bus.orgId,
                busKey = bus.busKey,
                driverUid = "uid_t15",
                tripId = "TRIPREC12345",
                shift = RouteShift.MORNING,
                startedAtMs = startMs,
                pingsSent = 3,
                lastPingAtMs = startMs + 14 * 60_000L,
                tripMode = TripMode.GPS
            )
        )

        val liveStore = T15FakeLiveStore()
        val liveRepo = BusLiveRepository(
            store = liveStore,
            timeProvider = clock,
            isOnlineProvider = { true },
            serverTimestampToken = { "SERVER_TS" },
            deleteFieldToken = { "DELETE_FIELD" }
        )
        var autoEndedNotice = false
        val sm = TripStateMachine(
            scope = this,
            timeProvider = clock,
            budget = budget,
            isOnlineProvider = { true },
            onTripAutoEndedNotice = { autoEndedNotice = it }
        )

        sm.inspectStartupRecovery("uid_t15")
        assertNotNull(sm.state.value.unclosedTripRecovery)

        val resumeRes = sm.resumeInterruptedTrip(
            bus = bus,
            driverUid = "uid_t15",
            stops = stops,
            repository = liveRepo,
            locationSource = T15ManualLocationSource(),
            config = PingPolicyConfig(tripMaxMinutes = 240),
            isDemoMode = false
        )
        assertTrue(resumeRes.isSuccess)
        assertEquals(true, resumeRes.getOrNull())
        assertEquals(TripLifecyclePhase.RUNNING, sm.state.value.phase)
        assertEquals(0, liveStore.starts.size) // must not send duplicate setStartDoc
        assertFalse(autoEndedNotice)

        sm.endTrip(TripEndReason.USER_TAP)
    }

    @Test
    fun startupRecoveryAutoEndsWhenExceedingTripMaxMinutes() = runTest {
        val startMs = 1_700_000_000_000L
        val (clock, _) = fakeClock(startMs + 250 * 60_000L) // > 240 min max
        val budget = SharedWriteBudget(InMemoryTripBudgetStore(), clock)
        budget.savePersistedActiveTrip(
            PersistedActiveTrip(
                orgId = bus.orgId,
                busKey = bus.busKey,
                driverUid = "uid_t15",
                tripId = "TRIPEXP12345",
                shift = RouteShift.MORNING,
                startedAtMs = startMs,
                pingsSent = 10,
                lastPingAtMs = startMs + 20 * 60_000L,
                tripMode = TripMode.GPS
            )
        )

        val liveStore = T15FakeLiveStore()
        val liveRepo = BusLiveRepository(
            store = liveStore,
            timeProvider = clock,
            isOnlineProvider = { true },
            serverTimestampToken = { "SERVER_TS" },
            deleteFieldToken = { "DELETE_FIELD" }
        )
        var autoEndedNotice = false
        val sm = TripStateMachine(
            scope = this,
            timeProvider = clock,
            budget = budget,
            isOnlineProvider = { true },
            onTripAutoEndedNotice = { autoEndedNotice = it }
        )

        sm.inspectStartupRecovery("uid_t15")
        val resumeRes = sm.resumeInterruptedTrip(
            bus = bus,
            driverUid = "uid_t15",
            stops = stops,
            repository = liveRepo,
            locationSource = T15ManualLocationSource(),
            config = PingPolicyConfig(tripMaxMinutes = 240),
            isDemoMode = false
        )
        assertTrue(resumeRes.isSuccess)
        assertEquals(false, resumeRes.getOrNull())
        assertTrue(autoEndedNotice)
        assertEquals(1, liveStore.ends.size)
        assertNull(sm.state.value.unclosedTripRecovery)
        assertNull(budget.getPersistedActiveTrip())
    }

    @Test
    fun endTripPermissionDeniedDocumentsCurrentClearBehavior() = runTest {
        val (clock, _) = fakeClock(1_700_000_000_000L)
        val deniedEx = FirebaseFirestoreException("denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
        val liveStore = T15FakeLiveStore(endFailure = deniedEx)
        val liveRepo = BusLiveRepository(
            store = liveStore,
            timeProvider = clock,
            isOnlineProvider = { true },
            serverTimestampToken = { "SERVER_TS" },
            deleteFieldToken = { "DELETE_FIELD" }
        )
        val budget = SharedWriteBudget(InMemoryTripBudgetStore(), clock)
        val sm = TripStateMachine(
            scope = this,
            timeProvider = clock,
            budget = budget,
            isOnlineProvider = { true }
        )
        val locSource = T15ManualLocationSource()
        sm.startTrip(
            bus = bus,
            driverUid = "uid_t15",
            shift = RouteShift.MORNING,
            stops = stops,
            repository = liveRepo,
            locationSource = locSource,
            config = PingPolicyConfig(pingNearSeconds = 20, pingFarSeconds = 60, tripMaxMinutes = 240),
            isDemoMode = false
        )
        runCurrent()
        locSource.flow.emit(LocationSample(28.6279, 77.3649, 10.0, 5f, 90f, clock.nowMs()))
        runCurrent()
        assertEquals(TripLifecyclePhase.RUNNING, sm.state.value.phase)

        val endRes = sm.endTrip(TripEndReason.USER_TAP)
        assertTrue(endRes.isFailure)
        assertEquals(TripLifecyclePhase.IDLE, sm.state.value.phase)
        assertNotNull(sm.state.value.lastErrorCode)
        // Documents current T15 finding: persisted active trip is cleared on non-offline end failure
        assertNull(budget.getPersistedActiveTrip())
    }

    @Test
    fun offlineQueuesAuditLiveDropsWhileTripsAndBoardingAreUnboundedAcrossDays() = runTest {
        val (clock, _) = fakeClock(1_700_000_000_000L)

        // 1. busLive never queues offline pings
        val liveStore = T15FakeLiveStore()
        val liveRepo = BusLiveRepository(
            store = liveStore,
            timeProvider = clock,
            isOnlineProvider = { false },
            serverTimestampToken = { "SERVER_TS" },
            deleteFieldToken = { "DELETE_FIELD" }
        )
        val offlinePing = liveRepo.sendPing(
            bus = bus,
            payload = BusLivePingPayload(
                orgId = bus.orgId,
                busKey = bus.busKey,
                driverUid = "uid_t15",
                tripId = "OFFLINE12345",
                lat = 28.6279,
                lng = 77.3649,
                accuracyM = 12,
                updatedAtMs = clock.nowMs()
            )
        )
        assertEquals(BusLiveWriteResult.OfflineSkipped, offlinePing)
        assertEquals(0, liveStore.pings.size)

        // 2. busTrips pending queue currently has NO max cap (cache is capped at 30, pending queue is not)
        val tripLocal = InMemoryTripHistoryLocalStore()
        val tripRepo = BusTripRepository(
            store = T15NoOpTripStore(),
            localStore = tripLocal,
            timeProvider = clock,
            isOnlineProvider = { false },
            serverTimestampToken = { "SERVER_TS" }
        )
        repeat(35) { i ->
            tripRepo.submitCompletedTrip(
                BusTripSummary(
                    orgId = bus.orgId,
                    busKey = bus.busKey,
                    tripId = "TRIP_${i.toString().padStart(2, '0')}",
                    driverUid = "uid_t15",
                    shift = RouteShift.MORNING,
                    date = "2026-12-01",
                    startedAtMs = 1_700_000_000_000L + i * 60_000L,
                    endedAtMs = 1_700_000_000_000L + i * 60_000L + 30_000L,
                    endedBy = TripEndedBy.DRIVER,
                    distanceKm = 2.0,
                    pingsSent = 1,
                    stopsReached = emptyList(),
                    boardedCount = 1,
                    droppedCount = 1,
                    absentCount = 0,
                    expireAtMs = 1_700_700_000_000L
                )
            )
        }
        assertEquals(35, tripLocal.loadPendingTrips().size)
        assertEquals(30, tripLocal.loadCachedHistory(bus.busKey).size)

        // 3. childBusStatus pending queue coalesces per docId, but keeps distinct dates without eviction
        val markStore = InMemoryPendingMarkQueueStore()
        val childRepo = ChildBusStatusRepository(
            store = T15NoOpChildStatusStore(),
            queueStore = markStore,
            timeProvider = clock,
            isOnlineProvider = { false },
            serverTimestampToken = { "SERVER_TS" },
            deleteFieldToken = { "DELETE_FIELD" }
        )
        repeat(5) { day ->
            val dateIso = "2026-12-0${day + 1}"
            val docId = "child1_2026120${day + 1}"
            childRepo.enqueueAndSync(
                bus = bus,
                dateIso = dateIso,
                ops = listOf(
                    PendingMarkOp(
                        docId = docId,
                        orgId = bus.orgId,
                        busKey = bus.busKey,
                        childKey = "child1",
                        date = dateIso,
                        shift = RouteShift.MORNING,
                        tripId = "TRIP_DAY_$day",
                        driverUid = "uid_t15",
                        opType = PendingMarkOpType.CREATE,
                        status = BoardingStatus.BOARDED,
                        boardedAtMs = clock.nowMs(),
                        boardedStopOrder = 1,
                        updatedAtMs = clock.nowMs(),
                        expireAtMs = clock.nowMs() + 8 * 86_400_000L
                    )
                ),
                cancelDocIds = emptyList(),
                currentRecords = emptyMap()
            )
        }
        // Re-mark same child/day -> coalesced (still 5 ops, not 6)
        childRepo.enqueueAndSync(
            bus = bus,
            dateIso = "2026-12-01",
            ops = listOf(
                PendingMarkOp(
                    docId = "child1_20261201",
                    orgId = bus.orgId,
                    busKey = bus.busKey,
                    childKey = "child1",
                    date = "2026-12-01",
                    shift = RouteShift.MORNING,
                    tripId = "TRIP_DAY_0",
                    driverUid = "uid_t15",
                    opType = PendingMarkOpType.CREATE,
                    status = BoardingStatus.DROPPED,
                    boardedAtMs = clock.nowMs(),
                    boardedStopOrder = 1,
                    droppedAtMs = clock.nowMs() + 1000L,
                    droppedStopOrder = 2,
                    updatedAtMs = clock.nowMs() + 1000L,
                    expireAtMs = clock.nowMs() + 8 * 86_400_000L
                )
            ),
            cancelDocIds = emptyList(),
            currentRecords = emptyMap()
        )
        assertEquals(5, markStore.loadPendingOps().size)
    }
}
