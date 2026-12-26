package com.example

import com.example.data.AppConfigState
import com.example.data.BusLivePingPayload
import com.example.data.BusLiveRepository
import com.example.data.BusLiveStartPayload
import com.example.data.BusLiveStore
import com.example.data.BusLiveWriteResult
import com.example.data.BusTripRepository
import com.example.data.BusTripStore
import com.example.data.ChildBusStatusRepository
import com.example.data.ChildBusStatusStore
import com.example.data.DataStorePendingMarkQueueStore
import com.example.data.DataStoreTripHistoryLocalStore
import com.example.data.DemoAccessSimulation
import com.example.data.DemoBusDataSource
import com.example.data.DemoOrgJoinStore
import com.example.data.DriverAccessMonitor
import com.example.data.FirestoreThrowableMapper
import com.example.data.InMemoryPendingMarkQueueStore
import com.example.data.InMemoryTripBudgetStore
import com.example.data.InMemoryTripHistoryLocalStore
import com.example.data.OrgJoinActionOutcome
import com.example.data.OrgJoinRepository
import com.example.data.SharedWriteBudget
import com.example.data.TripLifecyclePhase
import com.example.data.TripStateMachine
import com.example.domain.BoardingStateMachine
import com.example.domain.DesiredLocationAccuracy
import com.example.domain.IstDate
import com.example.domain.IstDateClassifier
import com.example.domain.LinkErrorCode
import com.example.domain.LocationSample
import com.example.domain.MarkTransitionResult
import com.example.domain.OrgJoinPayloadBuilder
import com.example.domain.PingPolicyConfig
import com.example.domain.TimeProvider
import com.example.location.LocationSource
import com.example.model.BoardingStatus
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.BusSummary
import com.example.model.BusTripSummary
import com.example.model.OrgCodeLookupResult
import com.example.model.RouteShift
import com.example.model.TripEndedBy
import com.example.model.TransportJoinRoleChoice
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class T6AccessAndConfigTest {

    private val baseNowMs =
        IstDateClassifier.daysBetween(IstDate(1970, 1, 1), IstDate(2026, 12, 13)) * 86_400_000L +
            9L * 3600_000L

    private fun sampleBus(orgId: String = "org1"): BusSummary = BusSummary(
        orgId = orgId,
        busKey = "bus_07",
        busName = "Bus 07",
        driverUids = listOf("d1"),
        status = BusStatus.ACTIVE,
        childKeys = listOf("c1", "c2"),
        hasExplicitChildKeys = true,
        routes = listOf(
            BusRoute(
                routeName = "R1",
                shift = RouteShift.MORNING,
                stops = listOf(
                    BusStop(
                        order = 1,
                        stopName = "Stop 1",
                        plannedTime = "07:15",
                        lat = 28.6279,
                        lng = 77.3649,
                        students = listOf(
                            BusStudent("c1", "Aarav", "5", "A"),
                            BusStudent("c2", "Diya", "6", "B")
                        )
                    )
                )
            )
        )
    )

    private fun sampleTrip(tripId: String, orgId: String = "org1") = BusTripSummary(
        orgId = orgId,
        busKey = "bus_07",
        tripId = tripId,
        driverUid = "d1",
        shift = RouteShift.MORNING,
        date = "2026-12-13",
        startedAtMs = baseNowMs - 600_000L,
        endedAtMs = baseNowMs,
        endedBy = TripEndedBy.DRIVER,
        distanceKm = 5.2,
        pingsSent = 6,
        stopsReached = emptyList(),
        boardedCount = 2,
        droppedCount = 2,
        absentCount = 0,
        expireAtMs = IstDateClassifier.expireAtMsFromEpochPlusDays(baseNowMs, 8),
        isPendingUpload = true,
        hasStopCoordinates = true
    )

    @Test
    fun `RC defaults and parsers clamp safely pre-M13`() {
        val defaultState = AppConfigState()
        assertFalse(defaultState.writeExpireAtTimestamp)
        assertEquals("single", defaultState.effectiveJoinRoleMode)
        assertEquals("OTHER", defaultState.effectiveJoinRequestedRole)

        assertTrue(AppConfigState.parseWriteExpireAtFlag(true))
        assertTrue(AppConfigState.parseWriteExpireAtFlag(" TRUE "))
        assertFalse(AppConfigState.parseWriteExpireAtFlag("invalid"))
        assertFalse(AppConfigState.parseWriteExpireAtFlag(null))
        assertFalse(AppConfigState.parseWriteExpireAtFlag(123))

        assertEquals("single", AppConfigState.normalizeJoinRoleMode(null))
        assertEquals("single", AppConfigState.normalizeJoinRoleMode("unknown"))
        assertEquals("by_choice", AppConfigState.normalizeJoinRoleMode(" BY_CHOICE "))
    }

    @Test
    fun `join_role_mode single vs by_choice maps requestedRole and preserves human role text in message`() = runTest {
        assertEquals(
            "OTHER",
            OrgJoinPayloadBuilder.resolveRoleForSubmission("OTHER", "single", TransportJoinRoleChoice.DRIVER)
        )
        assertEquals(
            "DRIVER",
            OrgJoinPayloadBuilder.resolveRoleForSubmission("OTHER", "by_choice", TransportJoinRoleChoice.DRIVER)
        )
        assertEquals(
            "HELPER",
            OrgJoinPayloadBuilder.resolveRoleForSubmission("OTHER", "by_choice", TransportJoinRoleChoice.HELPER_CONDUCTOR)
        )
        assertEquals(
            "OTHER",
            OrgJoinPayloadBuilder.resolveRoleForSubmission("OTHER", "by_choice", TransportJoinRoleChoice.TRANSPORT_IN_CHARGE)
        )

        val store = DemoOrgJoinStore(TimeProvider { baseNowMs })
        val repo = OrgJoinRepository(
            store = store,
            timeProvider = TimeProvider { baseNowMs },
            isOnlineProvider = { true },
            serverTimestampToken = { DemoOrgJoinStore.DEMO_SERVER_TS }
        )
        val org = OrgCodeLookupResult(DemoOrgJoinStore.DEMO_ORG_ID, DemoOrgJoinStore.DEMO_ORG_NAME, DemoOrgJoinStore.DEMO_ORG_CODE)

        val singleRes = repo.submitJoinRequest(
            uid = "u_single",
            email = "driver@example.com",
            org = org,
            fullName = "Suresh",
            phone = "9876543210",
            roleChoice = TransportJoinRoleChoice.HELPER_CONDUCTOR,
            freeMessage = "Morning bus",
            remoteConfigRole = "OTHER",
            joinRoleMode = "single"
        )
        assertTrue(singleRes is OrgJoinActionOutcome.Success)
        val singleDoc = store.getJoinRequestDoc(org.orgId, "u_single")!!
        assertEquals("OTHER", singleDoc["requestedRole"])
        assertTrue((singleDoc["message"] as String).contains("Helper/Conductor"))

        val byChoiceRes = repo.submitJoinRequest(
            uid = "u_choice",
            email = "helper@example.com",
            org = org,
            fullName = "Mahesh",
            phone = "9876543211",
            roleChoice = TransportJoinRoleChoice.HELPER_CONDUCTOR,
            freeMessage = "Afternoon route",
            remoteConfigRole = "OTHER",
            joinRoleMode = "by_choice"
        )
        assertTrue(byChoiceRes is OrgJoinActionOutcome.Success)
        val choiceDoc = store.getJoinRequestDoc(org.orgId, "u_choice")!!
        assertEquals("HELPER", choiceDoc["requestedRole"])
        assertTrue((choiceDoc["message"] as String).contains("Helper/Conductor"))
    }

    @Test
    fun `seeded fuzz over RC role modes flags and throwable codes maintains invariants`() {
        val rng = Random(20261213)
        val rawModes = arrayOf<String?>(null, "", "single", "BY_CHOICE", " by_choice ", "garbage", "ADMIN")
        val rawRoles = arrayOf<String?>(null, "", "OTHER", "driver", "HELPER", "ADMIN", "123")
        val rawFlags = arrayOf<Any?>(true, false, "true", "FALSE", "yes", null, 1, 0)
        val choices = TransportJoinRoleChoice.entries
        val codes = FirebaseFirestoreException.Code.entries.filter { it != FirebaseFirestoreException.Code.OK }

        repeat(300) {
            val mode = rawModes[rng.nextInt(rawModes.size)]
            val rcRole = rawRoles[rng.nextInt(rawRoles.size)]
            val choice = choices[rng.nextInt(choices.size)]
            val resolved = OrgJoinPayloadBuilder.resolveRoleForSubmission(rcRole, mode, choice)
            assertTrue(resolved in setOf("DRIVER", "HELPER", "OTHER"))

            val flag = rawFlags[rng.nextInt(rawFlags.size)]
            val parsedFlag = AppConfigState.parseWriteExpireAtFlag(flag)
            if (flag == true || (flag is String && flag.trim().equals("true", ignoreCase = true))) {
                assertTrue(parsedFlag)
            } else {
                assertFalse(parsedFlag)
            }

            val code = codes[rng.nextInt(codes.size)]
            val ex = FirebaseFirestoreException("err_$code", code)
            val writeFailure = FirestoreThrowableMapper.fromWriteThrowable(ex)
            val readFailure = FirestoreThrowableMapper.fromThrowable(ex)
            if (code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                assertEquals(LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP, writeFailure.code)
                assertEquals("E-ACCESS-01", writeFailure.diagnosticCode)
                assertEquals(LinkErrorCode.PERMISSION_DENIED, readFailure.code)
            }
        }
    }

    @Test
    fun `all write repos map PERMISSION_DENIED to NO_ACTIVE_DRIVER_MEMBERSHIP and sanitize collection paths`() = runTest {
        val deniedPaths = mutableListOf<Pair<String, String>>()
        val deniedEx = FirebaseFirestoreException("Denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)

        // 1. BusLiveRepository: endTrip short-circuits immediately without retry delay
        var endAttempts = 0
        val liveRepo = BusLiveRepository(
            store = object : BusLiveStore {
                override suspend fun getLiveDoc(orgId: String, busKey: String): Map<String, Any?>? = null
                override suspend fun setStartDoc(orgId: String, busKey: String, fields: Map<String, Any>) { throw deniedEx }
                override suspend fun updatePingDoc(orgId: String, busKey: String, fields: Map<String, Any>) { throw deniedEx }
                override suspend fun updateEndDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
                    endAttempts++
                    throw deniedEx
                }
            },
            timeProvider = TimeProvider { baseNowMs },
            isOnlineProvider = { true },
            onWritePermissionDenied = { org, path -> deniedPaths += org to path }
        )
        val startFail = liveRepo.startTrip(
            sampleBus(),
            BusLiveStartPayload("org1", "bus_07", "d1", "T1", RouteShift.MORNING, 28.6, 77.3, 10, startedAtMs = baseNowMs, updatedAtMs = baseNowMs)
        ) as BusLiveWriteResult.Failure
        assertEquals(LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP, startFail.failure.code)

        val pingFail = liveRepo.sendPing(
            sampleBus(),
            BusLivePingPayload("org1", "bus_07", "d1", "T1", 28.6, 77.3, 10, updatedAtMs = baseNowMs)
        ) as BusLiveWriteResult.Failure
        assertEquals(LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP, pingFail.failure.code)

        val endFail = liveRepo.endTrip("org1", "bus_07", "d1", listOf("d1"), "T1") as BusLiveWriteResult.Failure
        assertEquals(LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP, endFail.failure.code)
        assertEquals(1, endAttempts) // NO 3-attempt retry loop on PERMISSION_DENIED!

        // 2. Path sanitization strips concrete document IDs
        assertEquals(
            "organisations/{orgId}/childBusStatus",
            DriverAccessMonitor.sanitizeCollectionPath("organisations/org_abc/childBusStatus/child123_20261213")
        )
        assertEquals(
            "organisations/{orgId}/busTrips",
            DriverAccessMonitor.sanitizeCollectionPath("organisations/org_abc/busTrips/bus_07_TRIP99")
        )
        assertEquals(
            "organisations/{orgId}/busLive",
            DriverAccessMonitor.sanitizeCollectionPath("organisations/org_abc/busLive/bus_07")
        )
        assertEquals(3, deniedPaths.size)
        assertTrue(deniedPaths.all { it.second == "organisations/{orgId}/busLive" })
    }

    @Test
    fun `DriverAccessMonitor performs at most ONE auto re-check, stops trip locally, preserves DataStore queues, and flushes in order on Check again`() = runTest {
        var now = baseNowMs
        var memberIsActive = false
        var memberGetCalls = 0
        var stopServiceCalls = 0

        val tempDir = Files.createTempDirectory("t6_access_test_").toFile()
        val dataStoreJob = SupervisorJob()
        val dataStoreScope = CoroutineScope(dataStoreJob + Dispatchers.IO)
        try {
            val markQueueStore = DataStorePendingMarkQueueStore(
                PreferenceDataStoreFactory.create(
                    scope = dataStoreScope,
                    produceFile = { File(tempDir, "boarding_marks_cache.preferences_pb") }
                )
            )
            val tripLocalStore = DataStoreTripHistoryLocalStore(
                PreferenceDataStoreFactory.create(
                    scope = dataStoreScope,
                    produceFile = { File(tempDir, "bus_trip_history_cache.preferences_pb") }
                )
            )
            markQueueStore.clearAll()
            tripLocalStore.clearAll()

        var denyWrites = true
        val createdMarkIds = mutableListOf<String>()
        val createdTripIds = mutableListOf<String>()

        val markStore = object : ChildBusStatusStore {
            override suspend fun fetchBusDateRecords(orgId: String, busKey: String, dateIso: String) = emptyList<Pair<String, Map<String, Any?>>>()
            override suspend fun getSingleDoc(orgId: String, docId: String): Map<String, Any?>? = null
            override suspend fun createDoc(orgId: String, docId: String, fields: Map<String, Any>) {
                if (denyWrites) throw FirebaseFirestoreException("Denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
                createdMarkIds += docId
            }
            override suspend fun updateDoc(orgId: String, docId: String, fields: Map<String, Any>) {
                if (denyWrites) throw FirebaseFirestoreException("Denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
            }
        }
        val tripStore = object : BusTripStore {
            override suspend fun createTripSummary(orgId: String, docId: String, fields: Map<String, Any>) {
                if (denyWrites) throw FirebaseFirestoreException("Denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
                createdTripIds += docId
            }
            override suspend fun fetchRecentTrips(orgId: String, busKey: String, cutoffDateIso: String) = emptyList<Pair<String, Map<String, Any?>>>()
        }
        val liveStore = object : BusLiveStore {
            var endCalls = 0
            override suspend fun getLiveDoc(orgId: String, busKey: String): Map<String, Any?>? = null
            override suspend fun setStartDoc(orgId: String, busKey: String, fields: Map<String, Any>) = Unit
            override suspend fun updatePingDoc(orgId: String, busKey: String, fields: Map<String, Any>) = Unit
            override suspend fun updateEndDoc(orgId: String, busKey: String, fields: Map<String, Any>) { endCalls++ }
        }

        val budget = SharedWriteBudget(InMemoryTripBudgetStore(), TimeProvider { now })
        lateinit var tripMachine: TripStateMachine
        lateinit var markRepo: ChildBusStatusRepository
        lateinit var tripRepo: BusTripRepository

        val monitor = DriverAccessMonitor(
            scope = this,
            timeProvider = TimeProvider { now },
            memberActiveChecker = { _, _ ->
                memberGetCalls++
                Result.success(memberIsActive)
            },
            onConfirmedAccessLost = {
                tripMachine.endTripLocallyOnAccessLoss()
            },
            onAccessRestored = {
                val bus = sampleBus()
                val dateIso = IstDateClassifier.todayIst(now).toIsoString()
                markRepo.flushPendingQueue(bus.busKey, dateIso, emptyMap(), forceRetry = true)
                tripRepo.flushPendingTrips()
            },
            currentUidProvider = { "d1" },
            currentOrgIdProvider = { "org1" }
        )

        tripMachine = TripStateMachine(
            scope = this,
            timeProvider = TimeProvider { now },
            budget = budget,
            isOnlineProvider = { true },
            onStartPlatformService = {},
            onStopPlatformService = { stopServiceCalls++ },
            onAccessDeniedCallback = { orgId, path -> monitor.onWritePermissionDenied(orgId, path) }
        )
        val liveRepo = BusLiveRepository(
            store = liveStore,
            timeProvider = TimeProvider { now },
            isOnlineProvider = { true },
            onWritePermissionDenied = { orgId, path -> monitor.onWritePermissionDenied(orgId, path) }
        )
        markRepo = ChildBusStatusRepository(
            store = markStore,
            queueStore = markQueueStore,
            timeProvider = TimeProvider { now },
            isOnlineProvider = { true },
            isUploadPausedProvider = { monitor.state.value.isPausedForAccess },
            onWritePermissionDenied = { orgId, path -> monitor.onWritePermissionDenied(orgId, path) }
        )
        tripRepo = BusTripRepository(
            store = tripStore,
            localStore = tripLocalStore,
            timeProvider = TimeProvider { now },
            isOnlineProvider = { true },
            isUploadPausedProvider = { monitor.state.value.isPausedForAccess },
            onWritePermissionDenied = { orgId, path -> monitor.onWritePermissionDenied(orgId, path) }
        )

        // Start trip with a single valid location fix
        val bus = sampleBus()
        val locSource = object : LocationSource {
            override fun observeLocations(desiredAccuracy: Flow<DesiredLocationAccuracy>): Flow<LocationSample> = flow {
                emit(LocationSample(28.6279, 77.3649, 10.0, 5.0f, 90f, now))
                delay(60_000L)
            }
        }
        tripMachine.startTrip(bus, "d1", RouteShift.MORNING, bus.routes.first().stops, liveRepo, locSource, PingPolicyConfig(), isDemoMode = false)
        delay(200L)
        assertEquals(TripLifecyclePhase.RUNNING, tripMachine.state.value.phase)

        // Trigger multiple rapid PERMISSION_DENIED writes across boarding and trip repos
        val dateIso = IstDateClassifier.todayIst(now).toIsoString()
        val mark1 = BoardingStateMachine.applySingleMark(bus, "d1", "T1", RouteShift.MORNING, "c1", "Aarav", 1, BoardingStatus.BOARDED, null, false, false, now) as MarkTransitionResult.Applied
        val mark2 = BoardingStateMachine.applySingleMark(bus, "d1", "T1", RouteShift.MORNING, "c2", "Diya", 1, BoardingStatus.BOARDED, null, false, false, now + 1_000L) as MarkTransitionResult.Applied
        markRepo.enqueueAndSync(bus, dateIso, mark1.ops, emptyList(), emptyMap())
        markRepo.enqueueAndSync(bus, dateIso, mark2.ops, emptyList(), emptyMap())
        tripRepo.submitCompletedTrip(sampleTrip("TRIP_A"))
        tripRepo.submitCompletedTrip(sampleTrip("TRIP_B"))
        advanceUntilIdle()

        // Single-get auto check happened AT MOST ONCE across all denials
        assertEquals(1, memberGetCalls)
        assertTrue(monitor.state.value.isPausedForAccess)
        assertEquals("E-ACCESS-01", monitor.state.value.lastErrorCode)
        assertEquals("INACTIVE / MISSING", monitor.state.value.lastMemberStatus)

        // Running trip ended locally WITHOUT calling busLive updateEndDoc
        assertEquals(TripLifecyclePhase.IDLE, tripMachine.state.value.phase)
        assertTrue(stopServiceCalls >= 1)
        assertEquals(0, liveStore.endCalls)

        // Pending marks & trips stayed persisted safely in DataStore across reload
        assertEquals(2, markQueueStore.loadPendingOps().size)
        assertEquals(2, tripLocalStore.loadPendingTrips().size)

        // While paused, no extra member check or Firestore write occurs on retry
        markRepo.flushPendingQueue(bus.busKey, dateIso, emptyMap(), forceRetry = true)
        tripRepo.flushPendingTrips()
        assertEquals(1, memberGetCalls)
        assertTrue(createdMarkIds.isEmpty())
        assertTrue(createdTripIds.isEmpty())

        // Admin restores membership; driver taps Check again
        memberIsActive = true
        denyWrites = false
        now += 10_000L
        val restored = monitor.checkAgain()
        advanceUntilIdle()

        assertTrue(restored)
        assertEquals(2, memberGetCalls) // exactly +1 single get
        assertFalse(monitor.state.value.isPausedForAccess)
        assertEquals("ACTIVE", monitor.state.value.lastMemberStatus)
        assertEquals(2, createdMarkIds.size)
        assertEquals(listOf("bus_07_TRIP_A", "bus_07_TRIP_B"), createdTripIds)
        assertTrue(markQueueStore.loadPendingOps().isEmpty())
        assertTrue(tripLocalStore.loadPendingTrips().isEmpty())

        // Re-running flush causes zero duplicates
        markRepo.flushPendingQueue(bus.busKey, dateIso, emptyMap(), forceRetry = true)
        tripRepo.flushPendingTrips()
        assertEquals(2, createdMarkIds.size)
        assertEquals(2, createdTripIds.size)

            markQueueStore.clearAll()
            tripLocalStore.clearAll()
        } finally {
            dataStoreJob.cancelAndJoin()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `DemoAccessSimulation simulates PERMISSION_DENIED on DemoBusDataSource without touching Firestore`() = runTest {
        try {
            DemoAccessSimulation.setMembershipRemoved(true)
            val demoSource = DemoBusDataSource(
                timeProvider = TimeProvider { baseNowMs },
                isMembershipRemovedProvider = { DemoAccessSimulation.isRemoved() }
            )

            var caughtCode: FirebaseFirestoreException.Code? = null
            try {
                demoSource.demoChildBusStatusStore.createDoc("demo_school_01", "c1_20261213", mapOf("status" to "BOARDED"))
            } catch (e: FirebaseFirestoreException) {
                caughtCode = e.code
            }
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, caughtCode)

            val linkFail = demoSource.demoLink("demo_school_01~ABCD2345", "demo_driver_01")
            assertTrue(linkFail.isFailure)
            val ex = linkFail.exceptionOrNull() as DemoBusDataSource.DemoLinkException
            assertEquals(LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP, ex.failure.code)

            DemoAccessSimulation.setMembershipRemoved(false)
            demoSource.demoChildBusStatusStore.createDoc("demo_school_01", "c1_20261213", mapOf("status" to "BOARDED"))
            assertNotNull(demoSource.demoChildBusStatusStore.getSingleDoc("demo_school_01", "c1_20261213"))
        } finally {
            DemoAccessSimulation.setMembershipRemoved(false)
        }
    }
}
