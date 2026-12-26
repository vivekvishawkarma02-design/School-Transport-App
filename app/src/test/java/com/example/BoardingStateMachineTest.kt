package com.example

import com.example.domain.BoardingStateMachine
import com.example.domain.IstDate
import com.example.domain.IstDateClassifier
import com.example.domain.MarkTransitionResult
import com.example.model.BoardingStatus
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.BusSummary
import com.example.model.ChildBusStatusRecord
import com.example.model.MarkSyncState
import com.example.model.PendingMarkOpType
import com.example.model.RouteShift
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardingStateMachineTest {

    private val baseNowMs =
        IstDateClassifier.daysBetween(IstDate(1970, 1, 1), IstDate(2026, 12, 12)) * 86_400_000L +
            8L * 3600_000L

    private fun testBus(childKeys: List<String> = listOf("c1", "c2")): BusSummary = BusSummary(
        orgId = "org1",
        busKey = "bus_07",
        busName = "Bus 07",
        driverUids = listOf("driver_1"),
        status = BusStatus.ACTIVE,
        childKeys = childKeys,
        hasExplicitChildKeys = true,
        routes = listOf(
            BusRoute(
                routeName = "Morning Route",
                shift = RouteShift.MORNING,
                stops = listOf(
                    BusStop(
                        order = 1,
                        stopName = "Stop A",
                        students = listOf(
                            BusStudent("c1", "Aarav", "5", "A"),
                            BusStudent("c2", "Diya", "6", "B"),
                            BusStudent("c_extra", "Unauthorized", "7", "C")
                        )
                    )
                )
            ),
            BusRoute(
                routeName = "Evening Route",
                shift = RouteShift.EVENING,
                stops = listOf(
                    BusStop(
                        order = 1,
                        stopName = "School Gate",
                        students = listOf(
                            BusStudent("c1", "Aarav", "5", "A"),
                            BusStudent("c2", "Diya", "6", "B")
                        )
                    )
                )
            )
        )
    )

    @Test
    fun `primaryNextStatus follows morning and evening progression`() {
        assertEquals(BoardingStatus.BOARDED, BoardingStateMachine.primaryNextStatus(BoardingStatus.WAITING, RouteShift.MORNING))
        assertNull(BoardingStateMachine.primaryNextStatus(BoardingStatus.BOARDED, RouteShift.MORNING))

        assertEquals(BoardingStatus.BOARDED, BoardingStateMachine.primaryNextStatus(BoardingStatus.WAITING, RouteShift.EVENING))
        assertEquals(BoardingStatus.DROPPED, BoardingStateMachine.primaryNextStatus(BoardingStatus.BOARDED, RouteShift.EVENING))
        assertNull(BoardingStateMachine.primaryNextStatus(BoardingStatus.DROPPED, RouteShift.EVENING))
        assertNull(BoardingStateMachine.primaryNextStatus(BoardingStatus.ABSENT, RouteShift.MORNING))
    }

    @Test
    fun `isValidTransition allows valid changes and blocks direct DROPPED to ABSENT`() {
        assertTrue(BoardingStateMachine.isValidTransition(BoardingStatus.WAITING, BoardingStatus.BOARDED))
        assertTrue(BoardingStateMachine.isValidTransition(BoardingStatus.WAITING, BoardingStatus.ABSENT))
        assertTrue(BoardingStateMachine.isValidTransition(BoardingStatus.BOARDED, BoardingStatus.DROPPED))
        assertTrue(BoardingStateMachine.isValidTransition(BoardingStatus.ABSENT, BoardingStatus.BOARDED))
        assertTrue(BoardingStateMachine.isValidTransition(BoardingStatus.DROPPED, BoardingStatus.BOARDED))

        assertFalse(BoardingStateMachine.isValidTransition(BoardingStatus.DROPPED, BoardingStatus.ABSENT))
        assertFalse(BoardingStateMachine.isValidTransition(BoardingStatus.DROPPED, BoardingStatus.NOT_BOARDED))
        assertFalse(BoardingStateMachine.isValidTransition(BoardingStatus.BOARDED, BoardingStatus.BOARDED))
    }

    @Test
    fun `resolveStopsForShift filters students by explicit busSummaries childKeys allow-list`() {
        val sections = BoardingStateMachine.resolveStopsForShift(testBus(), RouteShift.MORNING)
        assertEquals(1, sections.size)
        assertEquals(listOf("c1", "c2"), sections.first().students.map { it.childKey })
    }

    @Test
    fun `applySingleMark enforces CREATE vs UPDATE, allow-list, and other-driver block`() {
        val bus = testBus()

        val unauth = BoardingStateMachine.applySingleMark(
            bus = bus,
            driverUid = "driver_1",
            tripId = "TRIP1",
            shift = RouteShift.MORNING,
            childKey = "c_extra",
            childName = "Unauthorized",
            stopOrder = 1,
            targetStatus = BoardingStatus.BOARDED,
            existingRecord = null,
            hasUnsentCreatePending = false,
            isBlockedByOtherDriver = false,
            nowMs = baseNowMs
        )
        assertEquals(MarkTransitionResult.Rejected("CHILD_NOT_ON_BUS"), unauth)

        val blocked = BoardingStateMachine.applySingleMark(
            bus = bus,
            driverUid = "driver_1",
            tripId = "TRIP1",
            shift = RouteShift.MORNING,
            childKey = "c1",
            childName = "Aarav",
            stopOrder = 1,
            targetStatus = BoardingStatus.BOARDED,
            existingRecord = null,
            hasUnsentCreatePending = false,
            isBlockedByOtherDriver = true,
            nowMs = baseNowMs
        )
        assertEquals(MarkTransitionResult.Rejected("OTHER_DRIVER_RUNNING"), blocked)

        val firstCreate = BoardingStateMachine.applySingleMark(
            bus = bus,
            driverUid = "driver_1",
            tripId = "TRIP1",
            shift = RouteShift.MORNING,
            childKey = "c1",
            childName = "Aarav",
            stopOrder = 1,
            targetStatus = BoardingStatus.BOARDED,
            existingRecord = null,
            hasUnsentCreatePending = false,
            isBlockedByOtherDriver = false,
            nowMs = baseNowMs
        ) as MarkTransitionResult.Applied

        assertEquals(PendingMarkOpType.CREATE, firstCreate.ops.single().opType)
        assertEquals(BoardingStatus.BOARDED, firstCreate.ops.single().status)
        assertEquals(1, firstCreate.ops.single().boardedStopOrder)

        val syncedRecord = ChildBusStatusRecord(
            orgId = "org1",
            busKey = "bus_07",
            childKey = "c1",
            date = "2026-12-12",
            shift = RouteShift.MORNING,
            tripId = "TRIP1",
            driverUid = "driver_1",
            status = BoardingStatus.BOARDED,
            boardedAtMs = baseNowMs,
            boardedStopOrder = 1,
            updatedAtMs = baseNowMs,
            serverExists = true
        )

        val updateDrop = BoardingStateMachine.applySingleMark(
            bus = bus,
            driverUid = "driver_1",
            tripId = "TRIP1",
            shift = RouteShift.MORNING,
            childKey = "c1",
            childName = "Aarav",
            stopOrder = 5,
            targetStatus = BoardingStatus.DROPPED,
            existingRecord = syncedRecord,
            hasUnsentCreatePending = false,
            isBlockedByOtherDriver = false,
            nowMs = baseNowMs + 60_000L
        ) as MarkTransitionResult.Applied

        assertEquals(PendingMarkOpType.UPDATE, updateDrop.ops.single().opType)
        assertEquals(BoardingStatus.DROPPED, updateDrop.ops.single().status)
        assertEquals(baseNowMs, updateDrop.ops.single().boardedAtMs)
        assertEquals(1, updateDrop.ops.single().boardedStopOrder)
        assertEquals(5, updateDrop.ops.single().droppedStopOrder)
    }

    @Test
    fun `applyUndo reverts within 2 minutes and rejects after 2 minutes`() {
        val bus = testBus()
        val applied = BoardingStateMachine.applySingleMark(
            bus = bus,
            driverUid = "driver_1",
            tripId = "TRIP1",
            shift = RouteShift.MORNING,
            childKey = "c1",
            childName = "Aarav",
            stopOrder = 1,
            targetStatus = BoardingStatus.BOARDED,
            existingRecord = null,
            hasUnsentCreatePending = false,
            isBlockedByOtherDriver = false,
            nowMs = baseNowMs
        ) as MarkTransitionResult.Applied
        val token = applied.undoToken!!
        val docId = applied.ops.single().docId

        // Unsent local CREATE still in queue cancels cleanly
        val undoUnsent = BoardingStateMachine.applyUndo(
            bus = bus,
            driverUid = "driver_1",
            tripId = "TRIP1",
            shift = RouteShift.MORNING,
            token = token,
            currentRecords = emptyMap(),
            unsentDocIds = setOf(docId),
            nowMs = baseNowMs + 30_000L
        ) as MarkTransitionResult.Applied
        assertEquals(listOf(docId), undoUnsent.cancelPendingDocIds)
        assertTrue(undoUnsent.ops.isEmpty())

        // Already synced CREATE reverts WAITING -> NOT_BOARDED via UPDATE
        val undoSynced = BoardingStateMachine.applyUndo(
            bus = bus,
            driverUid = "driver_1",
            tripId = "TRIP1",
            shift = RouteShift.MORNING,
            token = token,
            currentRecords = emptyMap(),
            unsentDocIds = emptySet(),
            nowMs = baseNowMs + 119_000L
        ) as MarkTransitionResult.Applied
        assertTrue(undoSynced.cancelPendingDocIds.isEmpty())
        assertEquals(PendingMarkOpType.UPDATE, undoSynced.ops.single().opType)
        assertEquals(BoardingStatus.NOT_BOARDED, undoSynced.ops.single().status)

        // Expired (> 120s) rejects
        val expired = BoardingStateMachine.applyUndo(
            bus = bus,
            driverUid = "driver_1",
            tripId = "TRIP1",
            shift = RouteShift.MORNING,
            token = token,
            currentRecords = emptyMap(),
            unsentDocIds = emptySet(),
            nowMs = baseNowMs + 120_001L
        )
        assertEquals(MarkTransitionResult.Rejected("UNDO_EXPIRED"), expired)
    }

    @Test
    fun `bulk stop boarded and school drop mark expected subsets and computeCounters tallies accurately`() {
        val bus = testBus()
        val sections = BoardingStateMachine.resolveStopsForShift(bus, RouteShift.MORNING)

        val stopAll = BoardingStateMachine.applyStopAllBoarded(
            bus = bus,
            driverUid = "driver_1",
            tripId = "TRIP1",
            shift = RouteShift.MORNING,
            stopOrder = 1,
            studentsAtStop = sections.first().students,
            records = emptyMap(),
            unsentCreateDocIds = emptySet(),
            isBlockedByOtherDriver = false,
            nowMs = baseNowMs
        ) as MarkTransitionResult.Applied
        assertEquals(2, stopAll.ops.size)

        val recordsAfterBoard = mapOf(
            "c1" to ChildBusStatusRecord(
                orgId = "org1", busKey = "bus_07", childKey = "c1", date = "2026-12-12",
                shift = RouteShift.MORNING, tripId = "TRIP1", driverUid = "driver_1",
                status = BoardingStatus.BOARDED, updatedAtMs = baseNowMs, serverExists = true
            ),
            "c2" to ChildBusStatusRecord(
                orgId = "org1", busKey = "bus_07", childKey = "c2", date = "2026-12-12",
                shift = RouteShift.MORNING, tripId = "TRIP1", driverUid = "driver_1",
                status = BoardingStatus.ABSENT, updatedAtMs = baseNowMs, serverExists = true
            )
        )
        val counters = BoardingStateMachine.computeCounters(sections, recordsAfterBoard)
        assertEquals(1, counters.boarded)
        assertEquals(1, counters.absent)
        assertEquals(0, counters.waiting)

        val schoolDrop = BoardingStateMachine.applySchoolDropAllBoarded(
            bus = bus,
            driverUid = "driver_1",
            tripId = "TRIP1",
            shift = RouteShift.MORNING,
            schoolStopOrder = 4,
            records = recordsAfterBoard,
            isBlockedByOtherDriver = false,
            nowMs = baseNowMs + 60_000L
        ) as MarkTransitionResult.Applied
        assertEquals(1, schoolDrop.ops.size)
        assertEquals("c1", schoolDrop.ops.single().childKey)
        assertEquals(BoardingStatus.DROPPED, schoolDrop.ops.single().status)
    }

    @Test
    fun `mergeServerRecords applies last-write-wins and emits conflict notice for co-driver`() {
        val local = mapOf(
            "c1" to ChildBusStatusRecord(
                orgId = "org1", busKey = "bus_07", childKey = "c1", date = "2026-12-12",
                shift = RouteShift.MORNING, tripId = "T1", driverUid = "driver_1",
                status = BoardingStatus.BOARDED, updatedAtMs = baseNowMs, syncState = MarkSyncState.SYNCED
            )
        )
        val server = mapOf(
            "c1" to ChildBusStatusRecord(
                orgId = "org1", busKey = "bus_07", childKey = "c1", date = "2026-12-12",
                shift = RouteShift.MORNING, tripId = "T1", driverUid = "co_driver_998877",
                status = BoardingStatus.DROPPED, updatedAtMs = baseNowMs + 5_000L, syncState = MarkSyncState.SYNCED
            )
        )

        val (merged, conflict) = BoardingStateMachine.mergeServerRecords(
            localRecords = local,
            serverRecords = server,
            pendingOpsByChildKey = emptyMap(),
            currentUid = "driver_1",
            studentNamesByKey = mapOf("c1" to "Aarav")
        )
        assertEquals(BoardingStatus.DROPPED, merged["c1"]?.status)
        assertNotNull(conflict)
        assertEquals("Aarav", conflict?.childName)
        assertEquals("998877", conflict?.otherDriverUidTail)
        assertEquals(BoardingStatus.DROPPED, conflict?.newStatus)
    }
}
