package com.example

import com.example.data.BusLiveRepository
import com.example.data.BusLiveStore
import com.example.data.BusLiveWriteResult
import com.example.data.BusTripRepository
import com.example.data.BusTripStore
import com.example.data.ChildBusStatusRepository
import com.example.data.ChildBusStatusStore
import com.example.data.DataStorePendingMarkQueueStore
import com.example.data.DataStoreTripHistoryLocalStore
import com.example.data.InMemoryPendingMarkQueueStore
import com.example.data.InMemoryTripBudgetStore
import com.example.data.InMemoryTripHistoryLocalStore
import com.example.data.SharedWriteBudget
import com.example.data.TripEndReason
import com.example.data.TripLifecyclePhase
import com.example.data.TripStateMachine
import com.example.domain.DesiredLocationAccuracy
import com.example.domain.LinkErrorCode
import com.example.domain.LinkErrorMapper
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
import com.example.model.StopArrivalRecord
import com.example.model.TripEndedBy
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

private class T17ControllableLiveStore : BusLiveStore {
    var endThrowables = ArrayDeque<Exception>()
    var endCalls = 0
    var startCalls = 0

    override suspend fun getLiveDoc(orgId: String, busKey: String): Map<String, Any?>? = null

    override suspend fun setStartDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
        startCalls++
    }

    override suspend fun updatePingDoc(orgId: String, busKey: String, fields: Map<String, Any>) = Unit

    override suspend fun updateEndDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
        endCalls++
        val err = endThrowables.removeFirstOrNull()
        if (err != null) throw err
    }
}

private class T17FakeLocationSource : LocationSource {
    val flow = MutableSharedFlow<LocationSample>(replay = 0, extraBufferCapacity = 16)
    override fun observeLocations(desiredAccuracy: Flow<DesiredLocationAccuracy>): Flow<LocationSample> = flow
}

private class T17NoOpTripStore : BusTripStore {
    override suspend fun createTripSummary(orgId: String, docId: String, fields: Map<String, Any>) = Unit
    override suspend fun fetchRecentTrips(
        orgId: String,
        busKey: String,
        cutoffDateIso: String
    ): List<Pair<String, Map<String, Any?>>> = emptyList()
}

private class T17NoOpChildStatusStore : ChildBusStatusStore {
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
class QueueBoundsAndEndTripT17Test {

    private val stops = listOf(
        BusStop(order = 1, stopName = "Stop A", lat = 28.6279, lng = 77.3649),
        BusStop(order = 2, stopName = "Stop B", lat = 28.6422, lng = 77.3595)
    )

    private val bus = BusSummary(
        schemaVersion = 1,
        orgId = "org_t17",
        busKey = "bus_t17",
        busName = "Test Bus 17",
        driverUids = listOf("uid_t17"),
        status = BusStatus.ACTIVE,
        routes = listOf(BusRoute("Morning", RouteShift.MORNING, stops))
    )

    private fun fakeClock(initialMs: Long): Pair<TimeProvider, (Long) -> Unit> {
        var now = initialMs
        return object : TimeProvider {
            override fun nowMs(): Long = now
        } to { next: Long -> now = next }
    }

    private fun sampleTrip(
        idx: Int,
        tripId: String = "TRIP_${idx.toString().padStart(4, '0')}",
        endedAtMs: Long = 1_700_000_000_000L + idx * 1_000L,
        stopsCount: Int = 0
    ): BusTripSummary {
        val stopRecords = (1..stopsCount).map {
            StopArrivalRecord(order = it, arrivedAtMs = endedAtMs - it * 100L, departedAtMs = endedAtMs)
        }
        return BusTripSummary(
            orgId = "org_t17",
            busKey = "bus_t17",
            tripId = tripId,
            driverUid = "uid_t17",
            shift = RouteShift.MORNING,
            date = "2026-04-01",
            startedAtMs = endedAtMs - 600_000L,
            endedAtMs = endedAtMs,
            endedBy = TripEndedBy.DRIVER,
            distanceKm = 5.0,
            pingsSent = 3,
            stopsReached = stopRecords,
            boardedCount = 2,
            droppedCount = 2,
            absentCount = 0,
            expireAtMs = endedAtMs + 8L * 86_400_000L,
            isPendingUpload = true
        )
    }

    private fun sampleOp(
        idx: Int,
        tripId: String = "TRIP_${idx.toString().padStart(4, '0')}",
        updatedAtMs: Long = 1_700_000_000_000L + idx * 1_000L
    ): PendingMarkOp = PendingMarkOp(
        docId = "child_${idx}_20260401",
        orgId = "org_t17",
        busKey = "bus_t17",
        childKey = "child_$idx",
        date = "2026-04-01",
        shift = RouteShift.MORNING,
        tripId = tripId,
        driverUid = "uid_t17",
        opType = PendingMarkOpType.CREATE,
        status = BoardingStatus.BOARDED,
        boardedAtMs = updatedAtMs,
        boardedStopOrder = 1,
        updatedAtMs = updatedAtMs,
        expireAtMs = updatedAtMs + 8L * 86_400_000L
    )

    @Test
    fun tripRepositoryEnforces200CapPreservesActiveAndPersistsTrimmedCount() = runTest {
        val localStore = InMemoryTripHistoryLocalStore()
        // Pre-seed 200 trips including an older protected active trip
        val seeded = (1..200).map { i ->
            sampleTrip(
                idx = i,
                tripId = if (i == 1) "ACTIVE_TRIP_OLD" else "TRIP_$i",
                endedAtMs = 1_700_000_000_000L + i * 1_000L
            )
        }
        localStore.savePendingTrips(seeded)

        val (clock, _) = fakeClock(1_700_000_500_000L)
        val repo = BusTripRepository(
            store = T17NoOpTripStore(),
            localStore = localStore,
            timeProvider = clock,
            isOnlineProvider = { false },
            activeTripIdProvider = { "ACTIVE_TRIP_OLD" }
        )

        repo.submitCompletedTrip(
            sampleTrip(idx = 205, tripId = "NEWEST_TRIP", endedAtMs = 1_700_000_999_000L)
        )

        val pending = localStore.loadPendingTrips()
        assertEquals(BusTripRepository.DEFAULT_MAX_PENDING_TRIPS, pending.size)
        assertTrue(pending.any { it.tripId == "ACTIVE_TRIP_OLD" })
        assertTrue(pending.any { it.tripId == "NEWEST_TRIP" })
        // Trip #2 (oldest non-protected) must be evicted
        assertFalse(pending.any { it.tripId == "TRIP_2" })
        assertEquals(1, localStore.loadTrimmedCount())
        assertEquals(1, repo.diagnostics.value.trimmedCount)
    }

    @Test
    fun tripRepositoryEnforces1MbByteCapSafely() {
        val heavyTrips = (1..20).map { i ->
            sampleTrip(idx = i, stopsCount = 10)
        }
        val (bounded, trimmed) = BusTripRepository.boundPendingTrips(
            trips = heavyTrips,
            activeTripId = "TRIP_0001",
            maxEntries = 200,
            maxBytes = 8_192
        )
        assertTrue(trimmed > 0)
        assertTrue(bounded.size < heavyTrips.size)
        assertTrue(DataStoreTripHistoryLocalStore.encodeTripListJson(bounded).toByteArray(Charsets.UTF_8).size <= 8_192)
        assertTrue(bounded.any { it.tripId == "TRIP_0001" })
        assertTrue(bounded.any { it.tripId == "TRIP_0020" })
    }

    @Test
    fun boardingRepositoryEnforces500CapPreservesActiveAndPersistsTrimmedCount() = runTest {
        val queueStore = InMemoryPendingMarkQueueStore()
        val seeded = (1..500).map { i ->
            sampleOp(
                idx = i,
                tripId = if (i == 1) "ACTIVE_TRIP" else "TRIP_$i",
                updatedAtMs = 1_700_000_000_000L + i * 1_000L
            )
        }
        queueStore.savePendingOps(seeded)

        val (clock, _) = fakeClock(1_700_000_600_000L)
        val repo = ChildBusStatusRepository(
            store = T17NoOpChildStatusStore(),
            queueStore = queueStore,
            timeProvider = clock,
            isOnlineProvider = { false },
            activeTripIdProvider = { "ACTIVE_TRIP" }
        )

        val newest = sampleOp(idx = 505, tripId = "NEWEST_TRIP", updatedAtMs = 1_700_000_999_000L)
        repo.enqueueAndSync(
            bus = bus,
            dateIso = "2026-04-01",
            ops = listOf(newest),
            cancelDocIds = emptyList(),
            currentRecords = emptyMap()
        )

        val pending = queueStore.loadPendingOps()
        assertEquals(ChildBusStatusRepository.DEFAULT_MAX_PENDING_OPS, pending.size)
        assertTrue(pending.any { it.tripId == "ACTIVE_TRIP" })
        assertTrue(pending.any { it.tripId == "NEWEST_TRIP" })
        assertFalse(pending.any { it.docId == "child_2_20260401" })
        assertEquals(1, queueStore.loadTrimmedCount())
        assertEquals(1, repo.diagnostics.value.trimmedCount)
    }

    @Test
    fun boardingRepositoryEnforcesByteCapSafely() {
        val ops = (1..40).map { i -> sampleOp(idx = i) }
        val (bounded, trimmed) = ChildBusStatusRepository.boundPendingOps(
            ops = ops,
            activeTripId = "TRIP_0001",
            maxEntries = 500,
            maxBytes = 3_072
        )
        assertTrue(trimmed > 0)
        assertTrue(bounded.size < ops.size)
        assertTrue(DataStorePendingMarkQueueStore.encodePendingOpsJson(bounded).toByteArray(Charsets.UTF_8).size <= 3_072)
        assertTrue(bounded.any { it.tripId == "TRIP_0001" })
        assertTrue(bounded.any { it.tripId == "TRIP_0040" })
    }

    @Test
    fun permanentVsTransientErrorClassificationMatchesPolicy() {
        assertTrue(
            BusLiveRepository.isPermanentEndTripFailure(
                LinkErrorMapper.fromLinkStatus(LinkErrorCode.PERMISSION_DENIED)
            )
        )
        assertTrue(
            BusLiveRepository.isPermanentEndTripFailure(
                LinkErrorMapper.fromLinkStatus(LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP)
            )
        )
        assertTrue(
            BusLiveRepository.isPermanentEndTripFailure(
                LinkErrorMapper.fromLinkStatus(LinkErrorCode.UNAUTHENTICATED)
            )
        )
        assertTrue(
            BusLiveRepository.isPermanentEndTripFailure(
                LinkErrorMapper.fromLinkStatus(LinkErrorCode.UNKNOWN, "FIRESTORE_INVALID_ARGUMENT")
            )
        )
        assertFalse(
            BusLiveRepository.isPermanentEndTripFailure(
                LinkErrorMapper.fromLinkStatus(LinkErrorCode.OFFLINE, "FIRESTORE_UNAVAILABLE")
            )
        )
        assertFalse(
            BusLiveRepository.isPermanentEndTripFailure(
                LinkErrorMapper.fromLinkStatus(LinkErrorCode.TIMEOUT, "FIRESTORE_DEADLINE_EXCEEDED")
            )
        )
    }

    @Test
    fun permanentEndTripErrorFinishesLocallyEmitsSummaryAndCapsManualRetriesAtThree() = runTest {
        val (clock, setClock) = fakeClock(1_700_000_000_000L)
        val liveStore = T17ControllableLiveStore()
        // Fail initial endTrip + 3 manual retries with permanent PERMISSION_DENIED;
        // 5th call would succeed if allowed, proving 4th retry is blocked!
        repeat(4) {
            liveStore.endThrowables.addLast(
                FirebaseFirestoreException("Denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
            )
        }
        val liveRepo = BusLiveRepository(
            store = liveStore,
            timeProvider = clock,
            isOnlineProvider = { true },
            serverTimestampToken = { "SERVER_TS" },
            deleteFieldToken = { "DELETE_FIELD" }
        )
        val budgetStore = InMemoryTripBudgetStore()
        val budget = SharedWriteBudget(budgetStore, clock)
        var serviceStops = 0
        val sm = TripStateMachine(
            scope = this,
            budget = budget,
            timeProvider = clock,
            isOnlineProvider = { true },
            onStartPlatformService = {},
            onStopPlatformService = { serviceStops++ }
        )
        val locSource = T17FakeLocationSource()
        sm.startTrip(bus, "uid_t17", RouteShift.MORNING, stops, liveRepo, locSource, PingPolicyConfig(), isDemoMode = false)
        runCurrent()
        locSource.flow.emit(LocationSample(28.6279, 77.3649, 10.0, 15f, 90f, clock.nowMs()))
        runCurrent()
        assertEquals(TripLifecyclePhase.RUNNING, sm.state.value.phase)

        setClock(clock.nowMs() + 120_000L)
        val endRes = sm.endTrip(TripEndReason.USER_TAP)
        runCurrent()

        assertTrue(endRes.isFailure)
        assertEquals(TripLifecyclePhase.IDLE, sm.state.value.phase)
        assertEquals(1, serviceStops)
        assertNotNull(sm.completedTripSummary.value)
        assertNull(budgetStore.getActiveTrip())
        val pendingPerm = sm.state.value.permanentEndSyncFailure
        assertNotNull(pendingPerm)
        assertEquals(true, pendingPerm?.isPermanentFailure)
        assertEquals(0, pendingPerm?.retryAttempts)

        // Startup recovery preserves permanent failure separately from offline auto-flush queue
        sm.inspectStartupRecovery("uid_t17")
        assertNotNull(sm.state.value.permanentEndSyncFailure)
        assertNull(sm.state.value.pendingOfflineEnd)

        // Attempt 1..3 fail permanently
        repeat(3) { attemptIdx ->
            setClock(clock.nowMs() + 10_000L)
            val retryRes = sm.retryPermanentEndSync(listOf(bus), liveRepo, isDemoGuest = false)
            assertTrue("Attempt ${attemptIdx + 1} should fail", retryRes.isFailure)
            assertEquals(attemptIdx + 1, sm.state.value.permanentEndSyncFailure?.retryAttempts)
        }
        val callsAfterThree = liveStore.endCalls

        // Attempt 4 must be blocked without touching Firestore
        val blockedRes = sm.retryPermanentEndSync(listOf(bus), liveRepo, isDemoGuest = false)
        assertTrue(blockedRes.isFailure)
        assertEquals("MAX_PERMANENT_END_RETRIES_EXCEEDED", blockedRes.exceptionOrNull()?.message)
        assertEquals(callsAfterThree, liveStore.endCalls)
    }

    @Test
    fun permanentEndTripRetryClearsStateOnSuccessAndDemoGuestNeverWritesFirestore() = runTest {
        val (clock, setClock) = fakeClock(1_700_000_000_000L)
        val liveStore = T17ControllableLiveStore()
        // Fail initial endTrip, succeed on first retry
        liveStore.endThrowables.addLast(
            FirebaseFirestoreException("Denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
        )
        val liveRepo = BusLiveRepository(
            store = liveStore,
            timeProvider = clock,
            isOnlineProvider = { true },
            serverTimestampToken = { "SERVER_TS" },
            deleteFieldToken = { "DELETE_FIELD" }
        )
        val budgetStore = InMemoryTripBudgetStore()
        val budget = SharedWriteBudget(budgetStore, clock)
        val sm = TripStateMachine(
            scope = this,
            budget = budget,
            timeProvider = clock,
            isOnlineProvider = { true }
        )
        val locSource = T17FakeLocationSource()
        sm.startTrip(bus, "uid_t17", RouteShift.MORNING, stops, liveRepo, locSource, PingPolicyConfig(), isDemoMode = false)
        runCurrent()
        locSource.flow.emit(LocationSample(28.6279, 77.3649, 10.0, 15f, 90f, clock.nowMs()))
        runCurrent()

        setClock(clock.nowMs() + 60_000L)
        val endRes = sm.endTrip(TripEndReason.USER_TAP)
        runCurrent()
        assertTrue(endRes.isFailure)
        assertNotNull(sm.state.value.permanentEndSyncFailure)

        // Demo guest guard: never touches Firestore if isDemoGuest = true
        val beforeCalls = liveStore.endCalls
        val demoRetry = sm.retryPermanentEndSync(listOf(bus), liveRepo, isDemoGuest = true)
        assertTrue(demoRetry.isSuccess)
        assertEquals(beforeCalls, liveStore.endCalls)
        assertNull(sm.state.value.permanentEndSyncFailure)

        // Now test real retry success clearing state
        sm.startTrip(bus, "uid_t17", RouteShift.MORNING, stops, liveRepo, locSource, PingPolicyConfig(), isDemoMode = false)
        runCurrent()
        locSource.flow.emit(LocationSample(28.6279, 77.3649, 10.0, 15f, 90f, clock.nowMs() + 10_000L))
        runCurrent()
        liveStore.endThrowables.addLast(
            FirebaseFirestoreException("Denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
        )
        sm.endTrip(TripEndReason.USER_TAP)
        runCurrent()
        assertNotNull(sm.state.value.permanentEndSyncFailure)

        val okRetry = sm.retryPermanentEndSync(listOf(bus), liveRepo, isDemoGuest = false)
        assertTrue(okRetry.isSuccess)
        assertTrue(okRetry.getOrNull() is BusLiveWriteResult.Success)
        assertNull(sm.state.value.permanentEndSyncFailure)
        assertNull(budgetStore.getPendingEndWrite())
    }

    @Test
    fun emptyAndZeroBoundsAreHandledSafely() {
        val emptyTripsResult = BusTripRepository.boundPendingTrips(emptyList())
        assertEquals(0, emptyTripsResult.kept.size)
        assertEquals(0, emptyTripsResult.evictedCount)
        assertEquals("NONE", emptyTripsResult.reason)

        val emptyOpsResult = ChildBusStatusRepository.boundPendingOps(emptyList())
        assertEquals(0, emptyOpsResult.kept.size)
        assertEquals(0, emptyOpsResult.evictedCount)
        assertEquals("NONE", emptyOpsResult.reason)
    }
}

