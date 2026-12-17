package com.example

import com.example.data.AppConfigState
import com.example.data.BusLivePingPayload
import com.example.data.BusLiveRepository
import com.example.data.BusLiveStartPayload
import com.example.data.BusLiveStore
import com.example.data.BusLiveWriteResult
import com.example.data.BoardingSyncDiagnostics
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
import com.example.data.TripSessionState
import com.example.data.TripStateMachine
import com.example.domain.BoardingStateMachine
import com.example.domain.BoardingUndoToken
import com.example.domain.BusSummaryMapper
import com.example.domain.BusTripMapper
import com.example.domain.DesiredLocationAccuracy
import com.example.domain.IstDate
import com.example.domain.IstDateClassifier
import com.example.domain.LinkErrorCode
import com.example.domain.LocationSample
import com.example.domain.MarkTransitionResult
import com.example.domain.PingPolicyConfig
import com.example.domain.TimeProvider
import com.example.domain.TripSummaryBuilder
import com.example.domain.UndoSnapshot
import com.example.location.LocationSource
import com.example.model.BoardingStatus
import com.example.model.BusLiveSnapshot
import com.example.model.BusLiveStatusCode
import com.example.model.BusLiveStatusNoteCode
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.BusSummary
import com.example.model.BusTripSummary
import com.example.model.ChildBusStatusRecord
import com.example.model.LiveTripStatus
import com.example.model.MarkSyncState
import com.example.model.PendingMarkOpType
import com.example.model.RouteShift
import com.example.model.TripEndedBy
import com.example.model.TripMode
import com.example.model.VehicleTier
import com.example.ui.buildBoardingScreenState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

private const val V11_DELETE_TOKEN = "__DELETE__"
private const val V11_SERVER_TS_TOKEN = "__SERVER_TS__"

private class V11FakeBusLiveStore : BusLiveStore {
    val startWrites = mutableListOf<Map<String, Any>>()
    val pingWrites = mutableListOf<Map<String, Any>>()
    val endWrites = mutableListOf<Map<String, Any>>()
    var currentDoc: MutableMap<String, Any?>? = null

    override suspend fun getLiveDoc(orgId: String, busKey: String): Map<String, Any?>? =
        currentDoc?.toMap()

    override suspend fun setStartDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
        startWrites += fields
        currentDoc = fields.toMutableMap()
    }

    override suspend fun updatePingDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
        pingWrites += fields
        val doc = currentDoc ?: mutableMapOf()
        for ((k, v) in fields) {
            if (v == V11_DELETE_TOKEN) doc.remove(k) else doc[k] = v
        }
        currentDoc = doc
    }

    override suspend fun updateEndDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
        endWrites += fields
        val doc = currentDoc ?: mutableMapOf()
        for ((k, v) in fields) {
            if (v == V11_DELETE_TOKEN) doc.remove(k) else doc[k] = v
        }
        currentDoc = doc
    }
}

private class V11FakeChildBusStatusStore : ChildBusStatusStore {
    val docs = LinkedHashMap<String, MutableMap<String, Any?>>()
    val createCalls = mutableListOf<Pair<String, Map<String, Any>>>()
    val updateCalls = mutableListOf<Pair<String, Map<String, Any>>>()
    var createAttempts = 0
    var updateAttempts = 0
    var failNextWrite: Exception? = null

    override suspend fun fetchBusDateRecords(
        orgId: String,
        busKey: String,
        dateIso: String
    ): List<Pair<String, Map<String, Any?>>> =
        docs.entries
            .filter { it.value["busKey"] == busKey && it.value["date"] == dateIso }
            .map { it.key to it.value.toMap() }

    override suspend fun getSingleDoc(orgId: String, docId: String): Map<String, Any?>? =
        docs[docId]?.toMap()

    override suspend fun createDoc(orgId: String, docId: String, fields: Map<String, Any>) {
        createAttempts++
        failNextWrite?.let {
            failNextWrite = null
            throw it
        }
        createCalls += docId to fields
        docs[docId] = fields.toMutableMap()
    }

    override suspend fun updateDoc(orgId: String, docId: String, fields: Map<String, Any>) {
        updateAttempts++
        failNextWrite?.let {
            failNextWrite = null
            throw it
        }
        updateCalls += docId to fields
        val current = docs.getOrPut(docId) { mutableMapOf() }
        for ((k, v) in fields) {
            if (v == V11_DELETE_TOKEN) current.remove(k) else current[k] = v
        }
    }
}

private class V11FakeBusTripStore : BusTripStore {
    override suspend fun createTripSummary(orgId: String, docId: String, fields: Map<String, Any>) = Unit
    override suspend fun fetchRecentTrips(
        orgId: String,
        busKey: String,
        cutoffDateIso: String
    ): List<Pair<String, Map<String, Any?>>> = emptyList()
}

private class V11ScriptedLocationSource : LocationSource {
    val flow = MutableSharedFlow<LocationSample>(replay = 0, extraBufferCapacity = 16)
    override fun observeLocations(desiredAccuracy: Flow<DesiredLocationAccuracy>): Flow<LocationSample> = flow
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@OptIn(ExperimentalCoroutinesApi::class)
class BusContractV11Test {

    private val baseDate = IstDate(2026, 12, 17)
    private val baseNowMs =
        IstDateClassifier.daysBetween(IstDate(1970, 1, 1), baseDate) * 86_400_000L +
            8L * 3600_000L

    private val stops = listOf(
        BusStop(
            order = 1,
            stopName = "Stop A",
            lat = 28.6279,
            lng = 77.3649,
            students = listOf(
                BusStudent("c1", "Aarav", "5", "A"),
                BusStudent("c2", "Diya", "6", "B")
            )
        ),
        BusStop(
            order = 2,
            stopName = "Stop B",
            lat = 28.6422,
            lng = 77.3595
        )
    )

    private fun sampleBus(
        drivers: List<String> = listOf("uid_driver", "uid_helper"),
        truncated: Boolean = false
    ) = BusSummary(
        schemaVersion = 1,
        orgId = "org_1",
        busKey = "bus_07",
        busName = "Bus 07",
        driverUids = drivers,
        status = BusStatus.ACTIVE,
        childKeys = listOf("c1", "c2"),
        hasExplicitChildKeys = true,
        childKeysTruncated = truncated,
        routes = listOf(
            BusRoute("Morning", RouteShift.MORNING, stops),
            BusRoute("Evening", RouteShift.EVENING, stops)
        )
    )

    @Test
    fun `E1 shift-aware doc IDs are distinct per shift and match op shift invariant`() {
        val bus = sampleBus()
        val morningId = BoardingStateMachine.docIdForShift("c1", baseDate, RouteShift.MORNING)
        val eveningId = BoardingStateMachine.docIdForShift("c1", baseDate, RouteShift.EVENING)
        val bothId = BoardingStateMachine.docIdForShift("c1", baseDate, RouteShift.BOTH)

        assertEquals("c1_20261217_M", morningId)
        assertEquals("c1_20261217_E", eveningId)
        assertEquals("c1_20261217_M", bothId)
        assertNotEquals(morningId, eveningId)
        assertEquals(morningId, BoardingStateMachine.resolveDocId("c1", baseDate, RouteShift.MORNING, true))
        assertEquals(eveningId, BoardingStateMachine.resolveDocId("c1", baseDate, RouteShift.EVENING, true))
        assertEquals(RouteShift.MORNING, BoardingStateMachine.parseShiftSuffixOrNull(morningId))
        assertEquals(RouteShift.EVENING, BoardingStateMachine.parseShiftSuffixOrNull(eveningId))
        assertNull(BoardingStateMachine.parseShiftSuffixOrNull("c1_20261217"))
        assertNull(BoardingStateMachine.parseShiftSuffixOrNull("c1_20261217_X"))

        val morningMark = BoardingStateMachine.applySingleMark(
            bus = bus,
            driverUid = "uid_driver",
            tripId = "T_M",
            shift = RouteShift.BOTH,
            childKey = "c1",
            childName = "Aarav",
            stopOrder = 1,
            targetStatus = BoardingStatus.BOARDED,
            existingRecord = null,
            hasUnsentCreatePending = false,
            isBlockedByOtherDriver = false,
            nowMs = baseNowMs,
            useShiftAwareDocIds = true
        ) as MarkTransitionResult.Applied
        val mOp = morningMark.ops.single()
        assertEquals("c1_20261217_M", mOp.docId)
        assertEquals(RouteShift.MORNING, mOp.shift)

        // Undo with a mismatched caller shift must still emit shift matching the token's _M docId suffix
        val undoToken = BoardingUndoToken(
            createdAtMs = baseNowMs,
            expiresAtMs = baseNowMs + BoardingStateMachine.UNDO_WINDOW_MS,
            labelEn = "undo",
            labelHi = "undo",
            entries = listOf(
                UndoSnapshot(
                    childKey = "c1",
                    previousStatus = BoardingStatus.BOARDED,
                    previousBoardedAtMs = baseNowMs - 1_000L,
                    previousBoardedStopOrder = 1,
                    previousDroppedAtMs = null,
                    previousDroppedStopOrder = null,
                    previousServerExists = true,
                    hadUnsentCreateOnly = false,
                    docId = "c1_20261217_M"
                )
            )
        )
        val undoRes = BoardingStateMachine.applyUndo(
            bus = bus,
            driverUid = "uid_driver",
            tripId = "T_E",
            shift = RouteShift.EVENING,
            token = undoToken,
            currentRecords = emptyMap(),
            unsentDocIds = emptySet(),
            nowMs = baseNowMs + 5_000L,
            useShiftAwareDocIds = true
        ) as MarkTransitionResult.Applied
        val uOp = undoRes.ops.single()
        assertEquals("c1_20261217_M", uOp.docId)
        assertEquals(RouteShift.MORNING, uOp.shift)
    }

    @Test
    fun `E2 flag OFF defaults false rejects invalid RC values and keeps legacy IDs and busLive keys`() = runTest {
        assertFalse(AppConfigState.DEFAULT_BUS_CONTRACT_V11_ENABLED)
        assertFalse(AppConfigState().busContractV11Enabled)
        assertTrue(AppConfigState.parseBusContractV11Enabled(true))
        assertTrue(AppConfigState.parseBusContractV11Enabled("true"))
        assertTrue(AppConfigState.parseBusContractV11Enabled(" TRUE "))
        assertFalse(AppConfigState.parseBusContractV11Enabled(false))
        assertFalse(AppConfigState.parseBusContractV11Enabled("false"))
        assertFalse(AppConfigState.parseBusContractV11Enabled("1"))
        assertFalse(AppConfigState.parseBusContractV11Enabled("yes"))
        assertFalse(AppConfigState.parseBusContractV11Enabled(""))
        assertFalse(AppConfigState.parseBusContractV11Enabled("invalid"))
        assertFalse(AppConfigState.parseBusContractV11Enabled(1))
        assertFalse(AppConfigState.parseBusContractV11Enabled(null))

        assertEquals("c1_20261217", BoardingStateMachine.resolveDocId("c1", baseDate, RouteShift.EVENING, false))
        assertEquals(
            "c1_20261217",
            BoardingStateMachine.resolveDocIdFromIsoDate("c1", "2026-12-17", RouteShift.MORNING, false)
        )

        val store = V11FakeBusLiveStore()
        val repo = BusLiveRepository(
            store = store,
            timeProvider = TimeProvider { baseNowMs },
            isOnlineProvider = { true },
            serverTimestampToken = { V11_SERVER_TS_TOKEN },
            deleteFieldToken = { V11_DELETE_TOKEN },
            contractV11EnabledProvider = { false }
        )
        val bus = sampleBus()
        assertTrue(
            repo.startTrip(
                bus,
                BusLiveStartPayload(
                    orgId = "org_1",
                    busKey = "bus_07",
                    driverUid = "uid_driver",
                    tripId = "TRIP_LEGACY",
                    shift = RouteShift.MORNING,
                    lat = 28.6279,
                    lng = 77.3649,
                    accuracyM = 10,
                    speedKmh = 30,
                    headingDeg = 90,
                    nextStopOrder = 1,
                    atStop = false,
                    startedAtMs = baseNowMs,
                    updatedAtMs = baseNowMs,
                    statusCode = BusLiveStatusCode.DELAYED,
                    statusNoteCode = BusLiveStatusNoteCode.TRAFFIC
                )
            ) is BusLiveWriteResult.Success
        )
        val startKeys = store.startWrites.single().keys
        assertFalse("statusCode" in startKeys)
        assertFalse("statusNoteCode" in startKeys)

        val pingRes = repo.sendPing(
            bus,
            BusLivePingPayload(
                orgId = "org_1",
                busKey = "bus_07",
                driverUid = "uid_driver",
                tripId = "TRIP_LEGACY",
                lat = 28.63,
                lng = 77.36,
                accuracyM = 10,
                updatedAtMs = baseNowMs + 60_000L,
                statusCode = BusLiveStatusCode.BREAKDOWN,
                statusNoteCode = BusLiveStatusNoteCode.ENGINE
            ),
            expectedGeneration = repo.currentGeneration()
        )
        assertTrue(pingRes is BusLiveWriteResult.Success)
        val pingKeys = store.pingWrites.single().keys
        assertFalse("statusCode" in pingKeys)
        assertFalse("statusNoteCode" in pingKeys)

        assertTrue(
            repo.endTrip("org_1", "bus_07", "uid_driver", bus.driverUids, "TRIP_LEGACY") is BusLiveWriteResult.Success
        )
        assertEquals(
            setOf(
                "schemaVersion", "orgId", "busKey", "driverUid", "tripId",
                "shift", "status", "startedAtMs", "updatedAtMs", "serverTime"
            ),
            store.currentDoc?.keys
        )
        assertEquals(10, store.currentDoc?.size)
    }

    @Test
    fun `E3 helper co-marking unblocks under v11 sends strictly 7 mutable keys and preserves driverUid`() = runTest {
        val bus = sampleBus(truncated = true)
        val otherTrip = BusLiveSnapshot(
            busKey = "bus_07",
            driverUid = "uid_driver",
            status = LiveTripStatus.RUNNING,
            updatedAtMs = baseNowMs - 30_000L
        )
        val morningRec = ChildBusStatusRecord(
            orgId = "org_1",
            busKey = "bus_07",
            childKey = "c1",
            date = "2026-12-17",
            shift = RouteShift.MORNING,
            tripId = "T_M",
            driverUid = "uid_driver",
            status = BoardingStatus.BOARDED,
            boardedAtMs = baseNowMs - 20_000L,
            boardedStopOrder = 1,
            updatedAtMs = baseNowMs - 20_000L,
            expireAtMs = baseNowMs + 8 * 86_400_000L,
            syncState = MarkSyncState.SYNCED,
            serverExists = true,
            docId = "c1_20261217_M"
        )
        val eveningRec = morningRec.copy(
            childKey = "c2",
            shift = RouteShift.EVENING,
            docId = "c2_20261217_E"
        )

        val stateOff = buildBoardingScreenState(
            bus = bus,
            trip = TripSessionState(),
            chosenShift = RouteShift.MORNING,
            records = mapOf("c1" to morningRec, "c2" to eveningRec),
            diag = BoardingSyncDiagnostics(),
            otherTrip = otherTrip,
            loading = false,
            online = true,
            undo = null,
            conflict = null,
            config = AppConfigState(busContractV11Enabled = false),
            nowMs = baseNowMs
        )
        assertTrue(stateOff.isBlockedByOtherDriver)
        assertFalse(stateOff.isChildKeysTruncated)

        val stateOn = buildBoardingScreenState(
            bus = bus,
            trip = TripSessionState(),
            chosenShift = RouteShift.MORNING,
            records = mapOf("c1" to morningRec, "c2" to eveningRec),
            diag = BoardingSyncDiagnostics(),
            otherTrip = otherTrip,
            loading = false,
            online = true,
            undo = null,
            conflict = null,
            config = AppConfigState(busContractV11Enabled = true),
            nowMs = baseNowMs
        )
        assertFalse(stateOn.isBlockedByOtherDriver)
        assertTrue(stateOn.isChildKeysTruncated)
        assertEquals(setOf("c1"), stateOn.records.keys)

        // Helper updates driver-created record
        val store = V11FakeChildBusStatusStore()
        store.docs["c1_20261217_M"] = mutableMapOf(
            "schemaVersion" to 1,
            "orgId" to "org_1",
            "busKey" to "bus_07",
            "childKey" to "c1",
            "date" to "2026-12-17",
            "shift" to "MORNING",
            "tripId" to "T_M",
            "driverUid" to "uid_driver",
            "status" to "BOARDED",
            "boardedAtMs" to (baseNowMs - 20_000L),
            "boardedStopOrder" to 1,
            "updatedAtMs" to (baseNowMs - 20_000L),
            "expireAtMs" to (baseNowMs + 8 * 86_400_000L)
        )
        val repo = ChildBusStatusRepository(
            store = store,
            queueStore = InMemoryPendingMarkQueueStore(),
            timeProvider = TimeProvider { baseNowMs },
            isOnlineProvider = { true },
            serverTimestampToken = { V11_SERVER_TS_TOKEN },
            deleteFieldToken = { V11_DELETE_TOKEN }
        )
        val helperEdit = BoardingStateMachine.applySingleMark(
            bus = bus,
            driverUid = "uid_helper",
            tripId = "T_HELPER",
            shift = RouteShift.MORNING,
            childKey = "c1",
            childName = "Aarav",
            stopOrder = 2,
            targetStatus = BoardingStatus.DROPPED,
            existingRecord = morningRec,
            hasUnsentCreatePending = false,
            isBlockedByOtherDriver = false,
            nowMs = baseNowMs,
            useShiftAwareDocIds = true
        ) as MarkTransitionResult.Applied

        val op = helperEdit.ops.single()
        assertEquals(PendingMarkOpType.UPDATE, op.opType)
        assertEquals("c1_20261217_M", op.docId)

        val updated = repo.enqueueAndSync(
            bus = bus,
            dateIso = "2026-12-17",
            ops = helperEdit.ops,
            cancelDocIds = emptyList(),
            currentRecords = mapOf("c1" to morningRec),
            activeShift = RouteShift.MORNING
        )
        assertEquals(0, store.createCalls.size)
        val (writtenDocId, updateFields) = store.updateCalls.single()
        assertEquals("c1_20261217_M", writtenDocId)
        assertEquals(
            setOf(
                "status", "boardedAtMs", "boardedStopOrder",
                "droppedAtMs", "droppedStopOrder", "updatedAtMs", "serverTime"
            ),
            updateFields.keys
        )
        val immutableKeys = listOf(
            "driverUid", "shift", "tripId", "childKey", "busKey",
            "date", "expireAt", "expireAtMs", "orgId", "schemaVersion"
        )
        for (key in immutableKeys) {
            assertFalse("UPDATE must not contain immutable key $key", updateFields.containsKey(key))
        }
        assertEquals("uid_driver", store.docs["c1_20261217_M"]?.get("driverUid"))
        assertEquals("uid_driver", updated["c1"]?.driverUid)
        assertEquals(BoardingStatus.DROPPED, updated["c1"]?.status)
    }

    @Test
    fun `E4 student cap raises to 120 under v11 keeps 60 per stop and clamps trip counters`() {
        fun makeStudents(start: Int, count: Int): List<Map<String, Any>> =
            (start until start + count).map { i ->
                mapOf("childKey" to "c$i", "childName" to "Student $i")
            }

        fun makeRaw(totalKeys: Int, stop1Count: Int, stop2Count: Int, rawTruncated: Boolean = false): Map<String, Any> =
            mapOf(
                "schemaVersion" to 1,
                "orgId" to "org_1",
                "busKey" to "bus_07",
                "status" to "ACTIVE",
                "childKeys" to (1..totalKeys).map { "c$it" },
                "childKeysTruncated" to rawTruncated,
                "routes" to listOf(
                    mapOf(
                        "routeName" to "Morning",
                        "shift" to "MORNING",
                        "stops" to listOf(
                            mapOf("order" to 1, "stopName" to "S1", "students" to makeStudents(1, stop1Count)),
                            mapOf("order" to 2, "stopName" to "S2", "students" to makeStudents(stop1Count + 1, stop2Count))
                        )
                    )
                )
            )

        // 120 students across 2 stops of 60 -> accepted without truncation when ON
        val ok120 = BusSummaryMapper.map("bus_07", makeRaw(120, 60, 60), contractV11Enabled = true)
        assertEquals(120, ok120.bus.childKeys.size)
        assertEquals(120, ok120.bus.routes.single().stops.sumOf { it.students.size })
        assertFalse(ok120.bus.childKeysTruncated)

        // 121 students -> clamped to 120, childKeysTruncated = true, warning emitted
        val over121 = BusSummaryMapper.map("bus_07", makeRaw(121, 60, 60), contractV11Enabled = true)
        assertEquals(120, over121.bus.childKeys.size)
        assertTrue(over121.bus.childKeysTruncated)
        assertTrue(over121.warnings.isNotEmpty())

        // Raw childKeysTruncated flag honored only when v11 ON
        assertTrue(BusSummaryMapper.map("bus_07", makeRaw(10, 5, 5, rawTruncated = true), contractV11Enabled = true).bus.childKeysTruncated)
        assertFalse(BusSummaryMapper.map("bus_07", makeRaw(10, 5, 5, rawTruncated = true), contractV11Enabled = false).bus.childKeysTruncated)

        // Flag OFF clamps at 60
        val offCap = BusSummaryMapper.map("bus_07", makeRaw(120, 60, 60), contractV11Enabled = false)
        assertEquals(60, offCap.bus.childKeys.size)
        assertEquals(60, offCap.bus.routes.single().stops.sumOf { it.students.size })

        // Single stop with 61 students still clamps stop to 60 and warns
        val overStop = BusSummaryMapper.map("bus_07", makeRaw(70, 61, 0), contractV11Enabled = true)
        assertEquals(60, overStop.bus.routes.single().stops.first().students.size)
        assertTrue(overStop.warnings.any { it.contains("60") })

        // BusTripRepository create clamping (120 ON / 60 OFF)
        val rawSummary = BusTripSummary(
            orgId = "org_1",
            busKey = "bus_07",
            tripId = "T1",
            driverUid = "uid_driver",
            shift = RouteShift.MORNING,
            date = "2026-12-17",
            startedAtMs = baseNowMs - 600_000L,
            endedAtMs = baseNowMs,
            endedBy = TripEndedBy.DRIVER,
            distanceKm = 5.0,
            pingsSent = 10,
            stopsReached = emptyList(),
            boardedCount = 125,
            droppedCount = 125,
            absentCount = 125,
            expireAtMs = baseNowMs + 8 * 86_400_000L
        )
        var v11 = true
        val tripRepo = BusTripRepository(
            store = V11FakeBusTripStore(),
            localStore = InMemoryTripHistoryLocalStore(),
            timeProvider = TimeProvider { baseNowMs },
            isOnlineProvider = { true },
            serverTimestampToken = { V11_SERVER_TS_TOKEN },
            contractV11EnabledProvider = { v11 }
        )
        val fieldsOn = tripRepo.buildTripCreateFields(rawSummary)
        assertEquals(120, fieldsOn["boardedCount"])
        assertEquals(120, fieldsOn["droppedCount"])
        assertEquals(120, fieldsOn["absentCount"])

        v11 = false
        val fieldsOff = tripRepo.buildTripCreateFields(rawSummary)
        assertEquals(60, fieldsOff["boardedCount"])
        assertEquals(60, fieldsOff["droppedCount"])
        assertEquals(60, fieldsOff["absentCount"])

        // BusTripMapper & TripSummaryBuilder clamping
        val mappedTrip = BusTripMapper.map(
            "bus_07_T1",
            mapOf(
                "orgId" to "org_1",
                "busKey" to "bus_07",
                "tripId" to "T1",
                "driverUid" to "uid_driver",
                "shift" to "MORNING",
                "date" to "2026-12-17",
                "startedAtMs" to (baseNowMs - 600_000L),
                "endedAtMs" to baseNowMs,
                "boardedCount" to 150,
                "droppedCount" to 150,
                "absentCount" to 150
            )
        )!!
        assertEquals(120, mappedTrip.boardedCount)
        assertEquals(120, mappedTrip.droppedCount)
        assertEquals(120, mappedTrip.absentCount)

        val builder = TripSummaryBuilder()
        builder.reset("org_1", "bus_07", "T1", "uid_driver", RouteShift.MORNING, baseNowMs - 60_000L, stops)
        val builtDefault = builder.buildSummary(baseNowMs, TripEndedBy.DRIVER, 5, 150, 150, 150)
        assertEquals(120, builtDefault.boardedCount)
        val built60 = builder.buildSummary(baseNowMs, TripEndedBy.DRIVER, 5, 150, 150, 150, maxStudentCount = 60)
        assertEquals(60, built60.boardedCount)
    }

    @Test
    fun `E5 busLive v11 status transitions sanitize invalid inputs and END leaves exact 11 keys`() = runTest {
        val store = V11FakeBusLiveStore()
        val repo = BusLiveRepository(
            store = store,
            timeProvider = TimeProvider { baseNowMs },
            isOnlineProvider = { true },
            serverTimestampToken = { V11_SERVER_TS_TOKEN },
            deleteFieldToken = { V11_DELETE_TOKEN },
            contractV11EnabledProvider = { true }
        )
        val bus = sampleBus()

        // Start with ENDED + incompatible note -> sanitized to RUNNING, no statusNoteCode
        assertTrue(
            repo.startTrip(
                bus,
                BusLiveStartPayload(
                    orgId = "org_1",
                    busKey = "bus_07",
                    driverUid = "uid_driver",
                    tripId = "T_V11",
                    shift = RouteShift.MORNING,
                    lat = 28.6279,
                    lng = 77.3649,
                    accuracyM = 12,
                    speedKmh = 30,
                    headingDeg = 90,
                    nextStopOrder = 1,
                    atStop = false,
                    startedAtMs = baseNowMs,
                    updatedAtMs = baseNowMs,
                    statusCode = BusLiveStatusCode.ENDED,
                    statusNoteCode = BusLiveStatusNoteCode.ENGINE
                )
            ) is BusLiveWriteResult.Success
        )
        assertEquals("RUNNING", store.currentDoc?.get("statusCode"))
        assertFalse(store.currentDoc!!.containsKey("statusNoteCode"))

        val gen = repo.currentGeneration()
        fun ping(code: BusLiveStatusCode, note: BusLiveStatusNoteCode?, offsetMs: Long) = BusLivePingPayload(
            orgId = "org_1",
            busKey = "bus_07",
            driverUid = "uid_driver",
            tripId = "T_V11",
            lat = 28.63,
            lng = 77.36,
            accuracyM = 10,
            speedKmh = 25,
            headingDeg = 100,
            nextStopOrder = 2,
            atStop = false,
            updatedAtMs = baseNowMs + offsetMs,
            statusCode = code,
            statusNoteCode = note
        )

        assertTrue(repo.sendPing(bus, ping(BusLiveStatusCode.DELAYED, BusLiveStatusNoteCode.TRAFFIC, 30_000L), gen) is BusLiveWriteResult.Success)
        assertEquals("DELAYED", store.currentDoc?.get("statusCode"))
        assertEquals("TRAFFIC", store.currentDoc?.get("statusNoteCode"))

        // Incompatible note (DELAYED + ENGINE) is deleted
        assertTrue(repo.sendPing(bus, ping(BusLiveStatusCode.DELAYED, BusLiveStatusNoteCode.ENGINE, 60_000L), gen) is BusLiveWriteResult.Success)
        assertEquals("DELAYED", store.currentDoc?.get("statusCode"))
        assertFalse(store.currentDoc!!.containsKey("statusNoteCode"))

        assertTrue(repo.sendPing(bus, ping(BusLiveStatusCode.BREAKDOWN, BusLiveStatusNoteCode.ENGINE, 90_000L), gen) is BusLiveWriteResult.Success)
        assertEquals("BREAKDOWN", store.currentDoc?.get("statusCode"))
        assertEquals("ENGINE", store.currentDoc?.get("statusNoteCode"))

        assertTrue(repo.sendPing(bus, ping(BusLiveStatusCode.RUNNING, null, 120_000L), gen) is BusLiveWriteResult.Success)
        assertEquals("RUNNING", store.currentDoc?.get("statusCode"))
        assertFalse(store.currentDoc!!.containsKey("statusNoteCode"))

        // END sanitizes all 8 forbidden keys and writes statusCode = "ENDED"
        assertTrue(repo.sendPing(bus, ping(BusLiveStatusCode.DELAYED, BusLiveStatusNoteCode.OTHER, 150_000L), gen) is BusLiveWriteResult.Success)
        assertTrue(repo.sendPing(bus, ping(BusLiveStatusCode.ENDED, BusLiveStatusNoteCode.OTHER, 180_000L), gen) is BusLiveWriteResult.Success)
        assertEquals("RUNNING", store.currentDoc?.get("statusCode"))
        assertTrue(repo.sendPing(bus, ping(BusLiveStatusCode.DELAYED, BusLiveStatusNoteCode.OTHER, 210_000L), gen) is BusLiveWriteResult.Success)

        assertTrue(repo.endTrip("org_1", "bus_07", "uid_driver", bus.driverUids, "T_V11") is BusLiveWriteResult.Success)
        val endedDoc = store.currentDoc!!
        assertEquals("ENDED", endedDoc["status"])
        assertEquals("ENDED", endedDoc["statusCode"])
        val forbidden = setOf("lat", "lng", "accuracyM", "speedKmh", "headingDeg", "nextStopOrder", "atStop", "statusNoteCode")
        for (key in forbidden) {
            assertFalse("ENDED doc must not carry $key", endedDoc.containsKey(key))
        }
        assertEquals(
            setOf(
                "schemaVersion", "orgId", "busKey", "driverUid", "tripId",
                "shift", "status", "startedAtMs", "updatedAtMs", "serverTime", "statusCode"
            ),
            endedDoc.keys
        )
        assertEquals(11, endedDoc.size)
    }

    @Test
    fun `E6 offline legacy op keeps verbatim docId and undo cancels it after flag flips ON`() = runTest {
        val bus = sampleBus()
        val dateIso = "2026-12-17"

        // Case 1: queued offline while flag OFF -> flushes with exact legacy docId
        var online = false
        val store1 = V11FakeChildBusStatusStore()
        val queue1 = InMemoryPendingMarkQueueStore()
        val repo1 = ChildBusStatusRepository(
            store = store1,
            queueStore = queue1,
            timeProvider = TimeProvider { baseNowMs },
            isOnlineProvider = { online },
            serverTimestampToken = { V11_SERVER_TS_TOKEN },
            deleteFieldToken = { V11_DELETE_TOKEN }
        )
        val legacyMark = BoardingStateMachine.applySingleMark(
            bus = bus,
            driverUid = "uid_driver",
            tripId = "T1",
            shift = RouteShift.MORNING,
            childKey = "c1",
            childName = "Aarav",
            stopOrder = 1,
            targetStatus = BoardingStatus.BOARDED,
            existingRecord = null,
            hasUnsentCreatePending = false,
            isBlockedByOtherDriver = false,
            nowMs = baseNowMs,
            useShiftAwareDocIds = false
        ) as MarkTransitionResult.Applied
        assertEquals("c1_20261217", legacyMark.ops.single().docId)

        var recs1 = repo1.enqueueAndSync(bus, dateIso, legacyMark.ops, emptyList(), emptyMap())
        assertEquals(0, store1.createCalls.size)

        // Flag flips ON before reconnect; flush still uses verbatim "c1_20261217"
        online = true
        recs1 = repo1.flushPendingQueue(bus.busKey, dateIso, recs1, activeShift = RouteShift.MORNING)
        assertEquals("c1_20261217", store1.createCalls.single().first)
        assertEquals(MarkSyncState.SYNCED, recs1["c1"]?.syncState)

        // Case 2: undo while flag is ON cancels the queued legacy docId with 0 Firestore writes
        val store2 = V11FakeChildBusStatusStore()
        val queue2 = InMemoryPendingMarkQueueStore()
        var online2 = false
        val repo2 = ChildBusStatusRepository(
            store = store2,
            queueStore = queue2,
            timeProvider = TimeProvider { baseNowMs },
            isOnlineProvider = { online2 },
            serverTimestampToken = { V11_SERVER_TS_TOKEN },
            deleteFieldToken = { V11_DELETE_TOKEN }
        )
        var recs2 = repo2.enqueueAndSync(bus, dateIso, legacyMark.ops, emptyList(), emptyMap())
        val undoRes = BoardingStateMachine.applyUndo(
            bus = bus,
            driverUid = "uid_driver",
            tripId = "T1",
            shift = RouteShift.MORNING,
            token = legacyMark.undoToken!!,
            currentRecords = recs2,
            unsentDocIds = repo2.loadAllPendingDocIds(),
            nowMs = baseNowMs + 5_000L,
            useShiftAwareDocIds = true
        ) as MarkTransitionResult.Applied
        assertEquals(listOf("c1_20261217"), undoRes.cancelPendingDocIds)
        assertTrue(undoRes.ops.isEmpty())

        recs2 = repo2.enqueueAndSync(bus, dateIso, undoRes.ops, undoRes.cancelPendingDocIds, recs2, activeShift = RouteShift.MORNING)
        assertTrue(queue2.loadPendingOps().isEmpty())
        assertNull(recs2["c1"])

        online2 = true
        repo2.flushPendingQueue(bus.busKey, dateIso, recs2, activeShift = RouteShift.MORNING)
        assertTrue(store2.createCalls.isEmpty())
        assertTrue(store2.updateCalls.isEmpty())

        // matchesDocId strictness when storedDocId is populated
        assertFalse(
            BoardingStateMachine.matchesDocId("c1", RouteShift.MORNING, "c1_20261217_M", dateIso, "c1_20261217")
        )
        assertFalse(
            BoardingStateMachine.matchesDocId("c1", RouteShift.MORNING, "c1_20261217", dateIso, "c1_20261217_M")
        )
        assertTrue(
            BoardingStateMachine.matchesDocId("c1", RouteShift.MORNING, "c1_20261217_M", dateIso, "c1_20261217_M")
        )
    }

    @Test
    fun `E7 no inline childBusStatus docId builder exists outside BoardingStateMachine`() {
        val mainRoot = listOf(File("src/main/java"), File("app/src/main/java"))
            .firstOrNull { it.exists() && it.isDirectory }
            ?: error("Could not locate src/main/java from ${File(".").absolutePath}")

        val inlineBuilderRegex = Regex(
            """\$\{[^}]*childKey[^}]*\}_(?:\$\{[^}]*(?:date|ist|day|today|compact|shift|yyyy|replace|format)[^}]*\}|\$(?:date|ist|day|today|compact|shift)[A-Za-z0-9_]*|[ME\d])""",
            RegexOption.IGNORE_CASE
        )

        // Sanity check: catches real builder, ignores Compose list key `${it.childKey}_${it.childName}`
        assertTrue(inlineBuilderRegex.containsMatchIn("\"\${child.childKey}_\${dateIso.replace(\"-\", \"\")}\""))
        assertFalse(inlineBuilderRegex.containsMatchIn("\"\${it.childKey}_\${it.childName}\""))

        val violations = mutableListOf<String>()
        mainRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val path = file.invariantSeparatorsPath
                if (path.endsWith("/domain/BoardingStateMachine.kt")) return@forEach
                file.readLines().forEachIndexed { idx, line ->
                    val trimmed = line.trim()
                    if (trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEachIndexed
                    if (inlineBuilderRegex.containsMatchIn(line)) {
                        violations += "$path:${idx + 1}: $trimmed"
                    }
                }
            }
        assertTrue("Inline childBusStatus docId builder found:\n${violations.joinToString("\n")}", violations.isEmpty())
    }

    @Test
    fun `A3 shiftFilter isolates shifts prefers suffixed doc over newer legacy and preserves multi-shift cache`() = runTest {
        val bus = sampleBus()
        val dateIso = "2026-12-17"
        val store = V11FakeChildBusStatusStore()
        // Legacy doc has NEWER updatedAtMs, but suffixed _M must win
        store.docs["c1_20261217"] = mutableMapOf(
            "orgId" to "org_1",
            "busKey" to "bus_07",
            "childKey" to "c1",
            "date" to dateIso,
            "shift" to "MORNING",
            "driverUid" to "uid_driver",
            "status" to "ABSENT",
            "updatedAtMs" to (baseNowMs + 10_000L),
            "expireAtMs" to (baseNowMs + 8 * 86_400_000L)
        )
        store.docs["c1_20261217_M"] = mutableMapOf(
            "orgId" to "org_1",
            "busKey" to "bus_07",
            "childKey" to "c1",
            "date" to dateIso,
            "shift" to "MORNING",
            "driverUid" to "uid_driver",
            "status" to "BOARDED",
            "updatedAtMs" to baseNowMs,
            "expireAtMs" to (baseNowMs + 8 * 86_400_000L)
        )
        store.docs["c1_20261217_E"] = mutableMapOf(
            "orgId" to "org_1",
            "busKey" to "bus_07",
            "childKey" to "c1",
            "date" to dateIso,
            "shift" to "EVENING",
            "driverUid" to "uid_helper",
            "status" to "DROPPED",
            "updatedAtMs" to (baseNowMs + 20_000L),
            "expireAtMs" to (baseNowMs + 8 * 86_400_000L)
        )

        val repo = ChildBusStatusRepository(
            store = store,
            queueStore = InMemoryPendingMarkQueueStore(),
            timeProvider = TimeProvider { baseNowMs },
            isOnlineProvider = { true },
            serverTimestampToken = { V11_SERVER_TS_TOKEN },
            deleteFieldToken = { V11_DELETE_TOKEN }
        )

        val morning = repo.fetchServerToday(bus, dateIso, shiftFilter = RouteShift.MORNING).getOrThrow()
        assertEquals(BoardingStatus.BOARDED, morning["c1"]?.status)
        assertEquals("c1_20261217_M", morning["c1"]?.docId)

        val evening = repo.fetchServerToday(bus, dateIso, shiftFilter = RouteShift.EVENING).getOrThrow()
        assertEquals(BoardingStatus.DROPPED, evening["c1"]?.status)
        assertEquals("c1_20261217_E", evening["c1"]?.docId)

        // Saving EVENING snapshot preserves cached MORNING record
        repo.saveLocalRecordsSnapshot(bus.busKey, dateIso, morning, activeShift = RouteShift.MORNING)
        repo.saveLocalRecordsSnapshot(bus.busKey, dateIso, evening, activeShift = RouteShift.EVENING)

        assertEquals(BoardingStatus.BOARDED, repo.loadCachedToday(bus.busKey, dateIso, RouteShift.MORNING)["c1"]?.status)
        assertEquals(BoardingStatus.DROPPED, repo.loadCachedToday(bus.busKey, dateIso, RouteShift.EVENING)["c1"]?.status)
    }

    @Test
    fun `B3 PERMISSION_DENIED pauses all same-bus ops without looping on subsequent non-forced flush`() = runTest {
        val bus = sampleBus()
        val dateIso = "2026-12-17"
        var online = false
        val store = V11FakeChildBusStatusStore()
        val queue = InMemoryPendingMarkQueueStore()
        val repo = ChildBusStatusRepository(
            store = store,
            queueStore = queue,
            timeProvider = TimeProvider { baseNowMs },
            isOnlineProvider = { online },
            serverTimestampToken = { V11_SERVER_TS_TOKEN },
            deleteFieldToken = { V11_DELETE_TOKEN }
        )

        val m1 = BoardingStateMachine.applySingleMark(
            bus, "uid_helper", "T1", RouteShift.MORNING, "c1", "Aarav", 1,
            BoardingStatus.BOARDED, null, false, false, baseNowMs, useShiftAwareDocIds = true
        ) as MarkTransitionResult.Applied
        val m2 = BoardingStateMachine.applySingleMark(
            bus, "uid_helper", "T1", RouteShift.MORNING, "c2", "Diya", 1,
            BoardingStatus.BOARDED, null, false, false, baseNowMs + 1_000L, useShiftAwareDocIds = true
        ) as MarkTransitionResult.Applied

        var recs = repo.enqueueAndSync(bus, dateIso, m1.ops + m2.ops, emptyList(), emptyMap(), RouteShift.MORNING)
        assertEquals(2, queue.loadPendingOps().size)

        store.failNextWrite = FirebaseFirestoreException("denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
        online = true
        recs = repo.flushPendingQueue(bus.busKey, dateIso, recs, forceRetry = false, activeShift = RouteShift.MORNING)

        assertEquals(1, store.createAttempts)
        assertTrue(repo.diagnostics.value.isPausedForAccess)
        assertEquals(LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP.diagnosticCode, repo.diagnostics.value.lastErrorCode)
        val remaining = queue.loadPendingOps()
        assertEquals(2, remaining.size)
        assertTrue(remaining.all { it.nextRetryAtMs == Long.MAX_VALUE })

        // Second non-forced flush must not retry either op
        repo.flushPendingQueue(bus.busKey, dateIso, recs, forceRetry = false, activeShift = RouteShift.MORNING)
        assertEquals(1, store.createAttempts)
    }

    @Test
    fun `D1 D4 D5 live status rides next ping skips manual trips persists and sanitizes on resume`() = runTest {
        var now = baseNowMs
        val bus = sampleBus()

        // Manual trip: updateLiveStatus returns false and writes 0 busLive docs
        val manualStore = V11FakeBusLiveStore()
        val manualRepo = BusLiveRepository(manualStore, TimeProvider { now }, { true }, { V11_SERVER_TS_TOKEN }, { V11_DELETE_TOKEN }) { true }
        val manualBudget = SharedWriteBudget(InMemoryTripBudgetStore(), TimeProvider { now })
        val manualSm = TripStateMachine(backgroundScope, TimeProvider { now }, manualBudget, { true })
        assertTrue(
            manualSm.startTrip(
                bus = bus,
                driverUid = "uid_driver",
                shift = RouteShift.MORNING,
                stops = stops,
                repository = manualRepo,
                locationSource = V11ScriptedLocationSource(),
                config = PingPolicyConfig(),
                isDemoMode = false,
                tripMode = TripMode.MANUAL,
                vehicleTier = VehicleTier.FREE
            ).isSuccess
        )
        runCurrent()
        assertFalse(manualSm.updateLiveStatus(BusLiveStatusCode.DELAYED, BusLiveStatusNoteCode.TRAFFIC))
        assertTrue(manualStore.startWrites.isEmpty())
        assertTrue(manualStore.pingWrites.isEmpty())
        assertTrue(manualStore.endWrites.isEmpty())
        manualSm.endTrip(TripEndReason.USER_TAP)
        runCurrent()
        assertTrue(manualStore.endWrites.isEmpty())

        // GPS trip: updateLiveStatus does NOT trigger immediate ping; rides next eligible ping & persists
        val gpsStore = V11FakeBusLiveStore()
        val gpsRepo = BusLiveRepository(gpsStore, TimeProvider { now }, { true }, { V11_SERVER_TS_TOKEN }, { V11_DELETE_TOKEN }) { true }
        val gpsBudgetStore = InMemoryTripBudgetStore()
        val gpsBudget = SharedWriteBudget(gpsBudgetStore, TimeProvider { now })
        val gpsSm = TripStateMachine(backgroundScope, TimeProvider { now }, gpsBudget, { true })
        val locSource = V11ScriptedLocationSource()
        assertTrue(
            gpsSm.startTrip(
                bus = bus,
                driverUid = "uid_driver",
                shift = RouteShift.MORNING,
                stops = stops,
                repository = gpsRepo,
                locationSource = locSource,
                config = PingPolicyConfig(pingNearSeconds = 30, pingFarSeconds = 60),
                isDemoMode = false,
                tripMode = TripMode.GPS,
                vehicleTier = VehicleTier.PAID
            ).isSuccess
        )
        runCurrent()
        locSource.flow.emit(LocationSample(28.6279, 77.3649, accuracyM = 10.0, speedMps = 6f, timestampMs = now))
        runCurrent()
        assertEquals(TripLifecyclePhase.RUNNING, gpsSm.state.value.phase)
        assertEquals(0, gpsStore.pingWrites.size)

        assertTrue(gpsSm.updateLiveStatus(BusLiveStatusCode.DELAYED, BusLiveStatusNoteCode.TRAFFIC))
        runCurrent()
        assertEquals(0, gpsStore.pingWrites.size)
        assertEquals("DELAYED", gpsBudget.getPersistedActiveTrip()?.statusCode)
        assertEquals("TRAFFIC", gpsBudget.getPersistedActiveTrip()?.statusNoteCode)

        // Fix 5s later (below 20s floor) -> still 0 pings
        now += 5_000L
        locSource.flow.emit(LocationSample(28.6290, 77.3640, accuracyM = 10.0, speedMps = 6f, timestampMs = now))
        runCurrent()
        assertEquals(0, gpsStore.pingWrites.size)

        // Fix 35s later (past near interval) -> ping carries DELAYED / TRAFFIC
        now += 35_000L
        locSource.flow.emit(LocationSample(28.6345, 77.3620, accuracyM = 10.0, speedMps = 7f, timestampMs = now))
        runCurrent()
        assertEquals(1, gpsStore.pingWrites.size)
        assertEquals("DELAYED", gpsStore.pingWrites.single()["statusCode"])
        assertEquals("TRAFFIC", gpsStore.pingWrites.single()["statusNoteCode"])

        gpsSm.endTrip(TripEndReason.USER_TAP)
        runCurrent()

        // Resume restores valid DELAYED / TRAFFIC
        val resumeBudgetStore = InMemoryTripBudgetStore()
        resumeBudgetStore.saveActiveTrip(
            PersistedActiveTrip(
                orgId = "org_1",
                busKey = "bus_07",
                driverUid = "uid_driver",
                tripId = "RESUME_OK",
                shift = RouteShift.MORNING,
                startedAtMs = now - 120_000L,
                pingsSent = 2,
                lastPingAtMs = now - 60_000L,
                tripMode = TripMode.GPS,
                statusCode = "DELAYED",
                statusNoteCode = "TRAFFIC"
            )
        )
        val resumeSm = TripStateMachine(backgroundScope, TimeProvider { now }, SharedWriteBudget(resumeBudgetStore, TimeProvider { now }), { true })
        resumeSm.inspectStartupRecovery("uid_driver")
        assertTrue(resumeSm.resumeInterruptedTrip(bus, "uid_driver", stops, gpsRepo, locSource, PingPolicyConfig(), false).getOrThrow())
        assertEquals(BusLiveStatusCode.DELAYED, resumeSm.state.value.liveStatusCode)
        assertEquals(BusLiveStatusNoteCode.TRAFFIC, resumeSm.state.value.liveStatusNoteCode)
        resumeSm.endTrip(TripEndReason.USER_TAP)
        runCurrent()

        // Resume sanitizes bogus statusCode -> RUNNING / null
        val bogusBudgetStore = InMemoryTripBudgetStore()
        bogusBudgetStore.saveActiveTrip(
            PersistedActiveTrip(
                orgId = "org_1",
                busKey = "bus_07",
                driverUid = "uid_driver",
                tripId = "RESUME_BOGUS",
                shift = RouteShift.MORNING,
                startedAtMs = now - 120_000L,
                pingsSent = 1,
                lastPingAtMs = now - 60_000L,
                tripMode = TripMode.GPS,
                statusCode = "BOGUS",
                statusNoteCode = "TRAFFIC"
            )
        )
        val bogusSm = TripStateMachine(backgroundScope, TimeProvider { now }, SharedWriteBudget(bogusBudgetStore, TimeProvider { now }), { true })
        bogusSm.inspectStartupRecovery("uid_driver")
        assertTrue(bogusSm.resumeInterruptedTrip(bus, "uid_driver", stops, gpsRepo, locSource, PingPolicyConfig(), false).getOrThrow())
        assertEquals(BusLiveStatusCode.RUNNING, bogusSm.state.value.liveStatusCode)
        assertNull(bogusSm.state.value.liveStatusNoteCode)
        bogusSm.endTrip(TripEndReason.USER_TAP)
        runCurrent()

        // Resume sanitizes incompatible note (DELAYED + ENGINE -> DELAYED / null)
        val incompatBudgetStore = InMemoryTripBudgetStore()
        incompatBudgetStore.saveActiveTrip(
            PersistedActiveTrip(
                orgId = "org_1",
                busKey = "bus_07",
                driverUid = "uid_driver",
                tripId = "RESUME_INCOMPAT",
                shift = RouteShift.MORNING,
                startedAtMs = now - 120_000L,
                pingsSent = 1,
                lastPingAtMs = now - 60_000L,
                tripMode = TripMode.GPS,
                statusCode = "DELAYED",
                statusNoteCode = "ENGINE"
            )
        )
        val incompatSm = TripStateMachine(backgroundScope, TimeProvider { now }, SharedWriteBudget(incompatBudgetStore, TimeProvider { now }), { true })
        incompatSm.inspectStartupRecovery("uid_driver")
        assertTrue(incompatSm.resumeInterruptedTrip(bus, "uid_driver", stops, gpsRepo, locSource, PingPolicyConfig(), false).getOrThrow())
        assertEquals(BusLiveStatusCode.DELAYED, incompatSm.state.value.liveStatusCode)
        assertNull(incompatSm.state.value.liveStatusNoteCode)
        incompatSm.endTrip(TripEndReason.USER_TAP)
        runCurrent()
    }
}
