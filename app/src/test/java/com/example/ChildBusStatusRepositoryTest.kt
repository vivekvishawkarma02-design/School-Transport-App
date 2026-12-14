package com.example

import com.example.data.ChildBusStatusRepository
import com.example.data.ChildBusStatusStore
import com.example.data.InMemoryPendingMarkQueueStore
import com.example.domain.BoardingStateMachine
import com.example.domain.IstDate
import com.example.domain.IstDateClassifier
import com.example.domain.MarkTransitionResult
import com.example.domain.TimeProvider
import com.example.model.BoardingStatus
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.BusSummary
import com.example.model.MarkSyncState
import com.example.model.PendingMarkOp
import com.example.model.PendingMarkOpType
import com.example.model.RouteShift
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChildBusStatusRepositoryTest {

    private val baseNowMs =
        IstDateClassifier.daysBetween(IstDate(1970, 1, 1), IstDate(2026, 12, 12)) * 86_400_000L +
            8L * 3600_000L

    private class FakeChildBusStatusStore : ChildBusStatusStore {
        val docs = LinkedHashMap<String, MutableMap<String, Any?>>()
        val createCalls = mutableListOf<Pair<String, Map<String, Any>>>()
        val updateCalls = mutableListOf<Pair<String, Map<String, Any>>>()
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
            failNextWrite?.let {
                failNextWrite = null
                throw it
            }
            createCalls += docId to fields
            docs[docId] = fields.toMutableMap()
        }

        override suspend fun updateDoc(orgId: String, docId: String, fields: Map<String, Any>) {
            failNextWrite?.let {
                failNextWrite = null
                throw it
            }
            updateCalls += docId to fields
            val current = docs.getOrPut(docId) { mutableMapOf() }
            fields.forEach { (k, v) ->
                if (v == "__DELETE__") current.remove(k) else current[k] = v
            }
        }
    }

    private fun sampleBus() = BusSummary(
        orgId = "org1",
        busKey = "bus_07",
        driverUids = listOf("d1"),
        status = BusStatus.ACTIVE,
        childKeys = listOf("c1"),
        hasExplicitChildKeys = true,
        routes = listOf(
            BusRoute(
                routeName = "R1",
                shift = RouteShift.MORNING,
                stops = listOf(BusStop(1, "Stop 1", students = listOf(BusStudent("c1", "Aarav", "5", "A"))))
            )
        )
    )

    @Test
    fun `CREATE payload has exact contract keys including 8-day expireAtMs and UPDATE touches only 7 allowed keys`() {
        var now = baseNowMs
        val repo = ChildBusStatusRepository(
            store = FakeChildBusStatusStore(),
            queueStore = InMemoryPendingMarkQueueStore(),
            timeProvider = TimeProvider { now },
            isOnlineProvider = { true },
            serverTimestampToken = { "__SERVER_TS__" },
            deleteFieldToken = { "__DELETE__" }
        )
        val today = IstDateClassifier.todayIst(now)
        val createOp = PendingMarkOp(
            docId = "c1_${today.toCompactString()}",
            orgId = "org1",
            busKey = "bus_07",
            childKey = "c1",
            date = today.toIsoString(),
            shift = RouteShift.MORNING,
            tripId = "TRIP1",
            driverUid = "d1",
            opType = PendingMarkOpType.CREATE,
            status = BoardingStatus.BOARDED,
            boardedAtMs = now,
            boardedStopOrder = 1,
            updatedAtMs = now,
            expireAtMs = IstDateClassifier.expireAtMsForDatePlusDays(today, 8)
        )
        val createFields = repo.buildCreateFields(createOp)
        assertEquals(
            setOf(
                "schemaVersion", "orgId", "childKey", "busKey", "date", "shift", "tripId",
                "driverUid", "status", "boardedAtMs", "boardedStopOrder", "updatedAtMs",
                "serverTime", "expireAtMs"
            ),
            createFields.keys
        )
        assertEquals(
            IstDateClassifier.expireAtMsForDatePlusDays(today, 8),
            createFields["expireAtMs"]
        )

        val updateOp = createOp.copy(
            opType = PendingMarkOpType.UPDATE,
            status = BoardingStatus.ABSENT,
            boardedAtMs = null,
            boardedStopOrder = null,
            droppedAtMs = null,
            droppedStopOrder = null
        )
        val updateFields = repo.buildUpdateFields(updateOp)
        assertEquals(
            setOf(
                "status", "boardedAtMs", "boardedStopOrder",
                "droppedAtMs", "droppedStopOrder", "updatedAtMs", "serverTime"
            ),
            updateFields.keys
        )
        assertEquals("__DELETE__", updateFields["boardedAtMs"])
        assertEquals("__DELETE__", updateFields["droppedAtMs"])
    }

    @Test
    fun `offline marks coalesce by docId cancel cleanly on undo and flush in order on reconnect`() = runTest {
        var online = false
        var now = baseNowMs
        val fakeStore = FakeChildBusStatusStore()
        val queueStore = InMemoryPendingMarkQueueStore()
        val repo = ChildBusStatusRepository(
            store = fakeStore,
            queueStore = queueStore,
            timeProvider = TimeProvider { now },
            isOnlineProvider = { online },
            serverTimestampToken = { "__SERVER_TS__" },
            deleteFieldToken = { "__DELETE__" }
        )
        val bus = sampleBus()
        val dateIso = IstDateClassifier.todayIst(now).toIsoString()

        val first = BoardingStateMachine.applySingleMark(
            bus = bus, driverUid = "d1", tripId = "T1", shift = RouteShift.MORNING,
            childKey = "c1", childName = "Aarav", stopOrder = 1,
            targetStatus = BoardingStatus.BOARDED, existingRecord = null,
            hasUnsentCreatePending = false, isBlockedByOtherDriver = false, nowMs = now
        ) as MarkTransitionResult.Applied

        var records = repo.enqueueAndSync(bus, dateIso, first.ops, emptyList(), emptyMap())
        assertEquals(0, fakeStore.createCalls.size)
        assertEquals(1, repo.diagnostics.value.pendingCount)
        assertEquals(MarkSyncState.PENDING, records["c1"]?.syncState)

        // Coalesce second offline edit on same child
        now += 5_000L
        val second = BoardingStateMachine.applySingleMark(
            bus = bus, driverUid = "d1", tripId = "T1", shift = RouteShift.MORNING,
            childKey = "c1", childName = "Aarav", stopOrder = 3,
            targetStatus = BoardingStatus.DROPPED, existingRecord = records["c1"],
            hasUnsentCreatePending = true, isBlockedByOtherDriver = false, nowMs = now
        ) as MarkTransitionResult.Applied

        // Offline BOARDED -> DROPPED upgrades coalesced op to UPDATE while preserving boardedAtMs;
        // on reconnect flush, repo writes CREATE(BOARDED) then UPDATE(DROPPED) strictly per contract.
        records = repo.enqueueAndSync(bus, dateIso, second.ops, emptyList(), records)
        assertEquals(1, queueStore.loadPendingOps().size)
        assertEquals(PendingMarkOpType.UPDATE, queueStore.loadPendingOps().single().opType)
        assertEquals(BoardingStatus.DROPPED, queueStore.loadPendingOps().single().status)

        // Reconnect and flush
        online = true
        records = repo.flushPendingQueue(bus.busKey, dateIso, records)
        assertEquals(0, repo.diagnostics.value.pendingCount)
        assertEquals(1, fakeStore.createCalls.size)
        assertEquals(1, fakeStore.updateCalls.size)
        assertEquals("BOARDED", fakeStore.createCalls.single().second["status"])
        assertEquals("DROPPED", fakeStore.updateCalls.single().second["status"])
        assertEquals("DROPPED", fakeStore.docs["c1_${IstDateClassifier.todayIst(now).toCompactString()}"]?.get("status"))
        assertEquals(MarkSyncState.SYNCED, records["c1"]?.syncState)
        assertEquals(true, repo.diagnostics.value.hasExpireAtMsField)
        assertEquals(1, repo.diagnostics.value.marksWrittenToday)
    }

    @Test
    fun `offline mark cancelled by undo writes nothing to Firestore on reconnect`() = runTest {
        var online = false
        var now = baseNowMs
        val fakeStore = FakeChildBusStatusStore()
        val queueStore = InMemoryPendingMarkQueueStore()
        val repo = ChildBusStatusRepository(
            store = fakeStore,
            queueStore = queueStore,
            timeProvider = TimeProvider { now },
            isOnlineProvider = { online },
            serverTimestampToken = { "__SERVER_TS__" },
            deleteFieldToken = { "__DELETE__" }
        )
        val bus = sampleBus()
        val dateIso = IstDateClassifier.todayIst(now).toIsoString()

        val first = BoardingStateMachine.applySingleMark(
            bus = bus, driverUid = "d1", tripId = "T1", shift = RouteShift.MORNING,
            childKey = "c1", childName = "Aarav", stopOrder = 1,
            targetStatus = BoardingStatus.BOARDED, existingRecord = null,
            hasUnsentCreatePending = false, isBlockedByOtherDriver = false, nowMs = now
        ) as MarkTransitionResult.Applied

        var records = repo.enqueueAndSync(bus, dateIso, first.ops, emptyList(), emptyMap())
        assertEquals(1, queueStore.loadPendingOps().size)

        now += 15_000L
        val undo = BoardingStateMachine.applyUndo(
            bus = bus,
            driverUid = "d1",
            tripId = "T1",
            shift = RouteShift.MORNING,
            token = first.undoToken!!,
            currentRecords = records,
            unsentDocIds = queueStore.loadPendingOps().map { it.docId }.toSet(),
            nowMs = now
        ) as MarkTransitionResult.Applied

        records = repo.enqueueAndSync(bus, dateIso, undo.ops, undo.cancelPendingDocIds, records)
        assertTrue(queueStore.loadPendingOps().isEmpty())
        assertNull(records["c1"])

        online = true
        records = repo.flushPendingQueue(bus.busKey, dateIso, records)
        assertTrue(fakeStore.createCalls.isEmpty())
        assertTrue(fakeStore.updateCalls.isEmpty())
        assertEquals(0, repo.diagnostics.value.pendingCount)
    }

    @Test
    fun `write failure marks record FAILED applies backoff and succeeds on forceRetry`() = runTest {
        var now = baseNowMs
        val fakeStore = FakeChildBusStatusStore().apply {
            failNextWrite = IllegalStateException("Transient error")
        }
        val repo = ChildBusStatusRepository(
            store = fakeStore,
            queueStore = InMemoryPendingMarkQueueStore(),
            timeProvider = TimeProvider { now },
            isOnlineProvider = { true },
            serverTimestampToken = { "__SERVER_TS__" },
            deleteFieldToken = { "__DELETE__" }
        )
        val bus = sampleBus()
        val dateIso = IstDateClassifier.todayIst(now).toIsoString()

        val first = BoardingStateMachine.applySingleMark(
            bus = bus, driverUid = "d1", tripId = "T1", shift = RouteShift.MORNING,
            childKey = "c1", childName = "Aarav", stopOrder = 1,
            targetStatus = BoardingStatus.BOARDED, existingRecord = null,
            hasUnsentCreatePending = false, isBlockedByOtherDriver = false, nowMs = now
        ) as MarkTransitionResult.Applied

        var records = repo.enqueueAndSync(bus, dateIso, first.ops, emptyList(), emptyMap())
        assertEquals(MarkSyncState.FAILED, records["c1"]?.syncState)
        assertEquals(1, repo.diagnostics.value.failedCount)

        // Non-forced flush before backoff elapses skips retry
        records = repo.flushPendingQueue(bus.busKey, dateIso, records, forceRetry = false)
        assertEquals(1, repo.diagnostics.value.failedCount)

        // Manual retry ignores backoff and succeeds
        records = repo.flushPendingQueue(bus.busKey, dateIso, records, forceRetry = true)
        assertEquals(MarkSyncState.SYNCED, records["c1"]?.syncState)
        assertEquals(0, repo.diagnostics.value.failedCount)
        assertEquals(0, repo.diagnostics.value.pendingCount)
    }

    @Test
    fun `CREATE writes expireAt Timestamp matching expireAtMs only when flag true and UPDATE never includes expireAt`() = runTest {
        var now = baseNowMs
        var writeTsFlag = false
        val fakeStore = FakeChildBusStatusStore()
        val repo = ChildBusStatusRepository(
            store = fakeStore,
            queueStore = InMemoryPendingMarkQueueStore(),
            timeProvider = TimeProvider { now },
            isOnlineProvider = { true },
            serverTimestampToken = { "__SERVER_TS__" },
            deleteFieldToken = { "__DELETE__" },
            writeExpireAtTimestampProvider = { writeTsFlag }
        )
        val bus = sampleBus()
        val dateIso = IstDateClassifier.todayIst(now).toIsoString()

        // Flag FALSE (default): CREATE omits expireAt while keeping expireAtMs
        val firstOff = BoardingStateMachine.applySingleMark(
            bus = bus, driverUid = "d1", tripId = "T1", shift = RouteShift.MORNING,
            childKey = "c1", childName = "Aarav", stopOrder = 1,
            targetStatus = BoardingStatus.BOARDED, existingRecord = null,
            hasUnsentCreatePending = false, isBlockedByOtherDriver = false, nowMs = now
        ) as MarkTransitionResult.Applied
        var records = repo.enqueueAndSync(bus, dateIso, firstOff.ops, emptyList(), emptyMap())
        val firstCreate = fakeStore.createCalls.single().second
        org.junit.Assert.assertFalse(firstCreate.containsKey("expireAt"))
        assertTrue(firstCreate.containsKey("expireAtMs"))

        // Flag TRUE: fresh CREATE writes expireAt Timestamp == expireAtMs, UPDATE keeps strictly 7 keys
        writeTsFlag = true
        now += 10_000L
        val dropUpdate = BoardingStateMachine.applySingleMark(
            bus = bus, driverUid = "d1", tripId = "T1", shift = RouteShift.MORNING,
            childKey = "c1", childName = "Aarav", stopOrder = 2,
            targetStatus = BoardingStatus.DROPPED, existingRecord = records["c1"],
            hasUnsentCreatePending = false, isBlockedByOtherDriver = false, nowMs = now
        ) as MarkTransitionResult.Applied
        repo.enqueueAndSync(bus, dateIso, dropUpdate.ops, emptyList(), records)
        val updateFields = fakeStore.updateCalls.single().second
        org.junit.Assert.assertFalse(updateFields.containsKey("expireAt"))
        assertEquals(7, updateFields.size)

        val today = IstDateClassifier.todayIst(now)
        val createOnOp = PendingMarkOp(
            docId = "c2_${today.toCompactString()}",
            orgId = "org1",
            busKey = "bus_07",
            childKey = "c2",
            date = dateIso,
            shift = RouteShift.MORNING,
            tripId = "T1",
            driverUid = "d1",
            opType = PendingMarkOpType.CREATE,
            status = BoardingStatus.BOARDED,
            boardedAtMs = now,
            boardedStopOrder = 1,
            updatedAtMs = now,
            expireAtMs = IstDateClassifier.expireAtMsForDatePlusDays(today, 8),
            includeExpireAtTimestamp = true
        )
        val fieldsOn = repo.buildCreateFields(createOnOp)
        val ts = fieldsOn["expireAt"] as com.google.firebase.Timestamp
        assertEquals(createOnOp.expireAtMs, ts.toDate().time)
        assertEquals(createOnOp.expireAtMs, fieldsOn["expireAtMs"])
    }

    @Test
    fun `offline mark preserves queued includeExpireAtTimestamp across RC flip and DataStore round-trip`() = runTest {
        var online = false
        var writeTsFlag = true
        val fakeStore = FakeChildBusStatusStore()
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val dsQueue = com.example.data.DataStorePendingMarkQueueStore(ctx)
        dsQueue.clearAll()

        val repo = ChildBusStatusRepository(
            store = fakeStore,
            queueStore = dsQueue,
            timeProvider = TimeProvider { baseNowMs },
            isOnlineProvider = { online },
            serverTimestampToken = { "__SERVER_TS__" },
            deleteFieldToken = { "__DELETE__" },
            writeExpireAtTimestampProvider = { writeTsFlag }
        )
        val bus = sampleBus()
        val dateIso = IstDateClassifier.todayIst(baseNowMs).toIsoString()

        val mark = BoardingStateMachine.applySingleMark(
            bus = bus, driverUid = "d1", tripId = "T1", shift = RouteShift.MORNING,
            childKey = "c1", childName = "Aarav", stopOrder = 1,
            targetStatus = BoardingStatus.BOARDED, existingRecord = null,
            hasUnsentCreatePending = false, isBlockedByOtherDriver = false, nowMs = baseNowMs
        ) as MarkTransitionResult.Applied

        var records = repo.enqueueAndSync(bus, dateIso, mark.ops, emptyList(), emptyMap())
        assertEquals(true, dsQueue.loadPendingOps().single().includeExpireAtTimestamp)

        // Flip RC flag OFF before flush; queued op must still write expireAt from its stored flag
        writeTsFlag = false
        online = true
        repo.flushPendingQueue(bus.busKey, dateIso, records)
        val created = fakeStore.createCalls.single().second
        val ts = created["expireAt"] as com.google.firebase.Timestamp
        assertEquals(created["expireAtMs"], ts.toDate().time)
        dsQueue.clearAll()
    }
}

