package com.example.domain

import com.example.model.BoardingStatus
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.BusSummary
import com.example.model.ChildBusStatusRecord
import com.example.model.MarkSyncState
import com.example.model.PendingMarkOp
import com.example.model.PendingMarkOpType
import com.example.model.RouteShift

data class UndoSnapshot(
    val childKey: String,
    val previousStatus: BoardingStatus,
    val previousBoardedAtMs: Long?,
    val previousBoardedStopOrder: Int?,
    val previousDroppedAtMs: Long?,
    val previousDroppedStopOrder: Int?,
    val previousServerExists: Boolean,
    val hadUnsentCreateOnly: Boolean,
    val docId: String = ""
)

data class BoardingUndoToken(
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val labelEn: String,
    val labelHi: String,
    val entries: List<UndoSnapshot>
) {
    fun isExpired(nowMs: Long): Boolean = nowMs > expiresAtMs
}

data class BoardingConflictNotice(
    val childName: String,
    val otherDriverUidTail: String = "",
    val newStatus: BoardingStatus
)

data class BoardingCounters(
    val total: Int = 0,
    val waiting: Int = 0,
    val boarded: Int = 0,
    val dropped: Int = 0,
    val absent: Int = 0,
    val notBoarded: Int = 0
)

data class BoardingStopSection(
    val stop: BusStop,
    val students: List<BusStudent>
)

sealed interface MarkTransitionResult {
    data class Applied(
        val ops: List<PendingMarkOp>,
        val cancelPendingDocIds: List<String> = emptyList(),
        val undoToken: BoardingUndoToken?
    ) : MarkTransitionResult

    data class Rejected(val reasonCode: String) : MarkTransitionResult
}

/**
 * Pure Kotlin boarding/drop state machine enforcing:
 * - busSummaries.childKeys allow-list
 * - shift-aware 1-tap default transitions (MORNING: Waiting->Boarded; EVENING: Waiting->Boarded->Dropped)
 * - valid state transitions (no direct DROPPED -> ABSENT jump)
 * - exact CREATE vs UPDATE field constraints
 * - 2-minute (120,000 ms) undo window
 * - last-write-wins merge with conflict detection when another linked driver edits the same child
 */
object BoardingStateMachine {

    const val UNDO_WINDOW_MS = 120_000L

    fun normalizeShift(shift: RouteShift): RouteShift =
        if (shift == RouteShift.EVENING) RouteShift.EVENING else RouteShift.MORNING

    /**
     * Single canonical builder for `childBusStatus` Firestore document IDs.
     * Kept as `{childKey}_{yyyyMMdd}` (IST) to match the active contract; changing
     * this single expression updates every write and local cancellation path at once
     * when a future contract introduces shift-aware IDs.
     */
    fun docId(childKey: String, dateIst: IstDate): String =
        "${childKey}_${dateIst.toCompactString()}"

    /**
     * Builds a legacy `childBusStatus` document ID (`{childKey}_{yyyyMMdd}`) from an ISO
     * date string (`yyyy-MM-dd`) by delegating to [docId].
     */
    fun docIdFromIsoDate(childKey: String, dateIso: String): String {
        val parsed = IstDateClassifier.parseIsoDateOrNull(dateIso)
        return if (parsed != null) {
            docId(childKey, parsed)
        } else {
            "${childKey}_${dateIso.replace("-", "")}"
        }
    }

    fun shiftSuffix(shift: RouteShift): String =
        if (normalizeShift(shift) == RouteShift.EVENING) "E" else "M"

    /**
     * Bus Contract v1.1 shift-aware document ID: `{childKey}_{yyyyMMdd}_M` or `_E`.
     * Normalizes [shift] so `_M` always pairs with MORNING and `_E` with EVENING.
     */
    fun docIdForShift(childKey: String, dateIst: IstDate, shift: RouteShift): String =
        "${docId(childKey, dateIst)}_${shiftSuffix(shift)}"

    fun docIdForShift(childKey: String, dateIso: String, shift: RouteShift): String =
        "${docIdFromIsoDate(childKey, dateIso)}_${shiftSuffix(shift)}"

    /**
     * Single selector choosing between v1.1 shift-aware IDs (`useShiftAwareId = true`)
     * and legacy `{childKey}_{yyyyMMdd}` IDs (`false`).
     */
    fun resolveDocId(
        childKey: String,
        dateIst: IstDate,
        shift: RouteShift,
        useShiftAwareId: Boolean
    ): String = if (useShiftAwareId) docIdForShift(childKey, dateIst, shift) else docId(childKey, dateIst)

    fun resolveDocIdFromIsoDate(
        childKey: String,
        dateIso: String,
        shift: RouteShift,
        useShiftAwareId: Boolean
    ): String = if (useShiftAwareId) docIdForShift(childKey, dateIso, shift) else docIdFromIsoDate(childKey, dateIso)

    fun parseShiftSuffixOrNull(docId: String): RouteShift? = when {
        docId.endsWith("_M") -> RouteShift.MORNING
        docId.endsWith("_E") -> RouteShift.EVENING
        else -> null
    }

    fun isSuffixedDocId(docId: String): Boolean = parseShiftSuffixOrNull(docId) != null

    fun matchesDocId(
        childKey: String,
        shift: RouteShift,
        storedDocId: String,
        dateIso: String,
        targetDocId: String
    ): Boolean {
        if (storedDocId.isNotBlank()) return storedDocId == targetDocId
        return docIdFromIsoDate(childKey, dateIso) == targetDocId ||
            docIdForShift(childKey, dateIso, shift) == targetDocId
    }

    fun extractChildKeyFallback(docId: String): String {
        val withoutShift = when {
            docId.endsWith("_M") || docId.endsWith("_E") -> docId.dropLast(2)
            else -> docId
        }
        return withoutShift.substringBeforeLast('_')
    }

    /**
     * Deduplication rule when both an unsuffixed legacy doc and a suffixed `_M`/`_E`
     * doc exist for the same child/date/shift: the suffixed doc always wins.
     */
    fun selectPreferredRecord(
        existing: ChildBusStatusRecord?,
        candidate: ChildBusStatusRecord
    ): ChildBusStatusRecord {
        if (existing == null) return candidate
        val existingSuffixed = isSuffixedDocId(existing.docId)
        val candidateSuffixed = isSuffixedDocId(candidate.docId)
        return when {
            candidateSuffixed && !existingSuffixed -> candidate
            existingSuffixed && !candidateSuffixed -> existing
            candidate.updatedAtMs >= existing.updatedAtMs -> candidate
            else -> existing
        }
    }

    fun selectPreferredPendingOp(
        existing: PendingMarkOp?,
        candidate: PendingMarkOp
    ): PendingMarkOp {
        if (existing == null) return candidate
        val existingSuffixed = isSuffixedDocId(existing.docId)
        val candidateSuffixed = isSuffixedDocId(candidate.docId)
        return when {
            candidateSuffixed && !existingSuffixed -> candidate
            existingSuffixed && !candidateSuffixed -> existing
            candidate.updatedAtMs >= existing.updatedAtMs -> candidate
            else -> existing
        }
    }

    fun resolveStopsForShift(bus: BusSummary, shift: RouteShift): List<BoardingStopSection> {
        val allowedKeys = bus.allowedChildKeys()
        val route = bus.routes.firstOrNull { it.shift == shift && it.stops.isNotEmpty() }
            ?: bus.routes.firstOrNull { it.stops.isNotEmpty() }
            ?: return emptyList()

        return route.stops.sortedBy { it.order }.map { stop ->
            val allowedStudents = stop.students.filter { student ->
                student.childKey.isNotBlank() && student.childKey in allowedKeys
            }
            BoardingStopSection(stop = stop, students = allowedStudents)
        }
    }

    fun computeCounters(
        sections: List<BoardingStopSection>,
        records: Map<String, ChildBusStatusRecord>
    ): BoardingCounters {
        val uniqueStudents = sections.flatMap { it.students }.distinctBy { it.childKey }
        var waiting = 0
        var boarded = 0
        var dropped = 0
        var absent = 0
        var notBoarded = 0

        for (student in uniqueStudents) {
            when (records[student.childKey]?.status ?: BoardingStatus.WAITING) {
                BoardingStatus.WAITING -> waiting++
                BoardingStatus.BOARDED -> boarded++
                BoardingStatus.DROPPED -> dropped++
                BoardingStatus.ABSENT -> absent++
                BoardingStatus.NOT_BOARDED -> notBoarded++
            }
        }
        return BoardingCounters(
            total = uniqueStudents.size,
            waiting = waiting,
            boarded = boarded,
            dropped = dropped,
            absent = absent,
            notBoarded = notBoarded
        )
    }

    /**
     * One-tap sensible next state for row button:
     * - WAITING -> BOARDED (both shifts; pick up student)
     * - BOARDED -> DROPPED when EVENING; null when MORNING (MORNING uses bottom sheet or bulk school drop)
     * - Other states -> null (open bottom sheet for explicit correction or undo)
     */
    fun primaryNextStatus(current: BoardingStatus, shift: RouteShift): BoardingStatus? = when (current) {
        BoardingStatus.WAITING -> BoardingStatus.BOARDED
        BoardingStatus.BOARDED -> if (shift == RouteShift.EVENING) BoardingStatus.DROPPED else null
        BoardingStatus.DROPPED,
        BoardingStatus.ABSENT,
        BoardingStatus.NOT_BOARDED -> null
    }

    fun isValidTransition(from: BoardingStatus, to: BoardingStatus): Boolean {
        if (from == to) return false
        return when (from) {
            BoardingStatus.WAITING -> to == BoardingStatus.BOARDED ||
                to == BoardingStatus.ABSENT ||
                to == BoardingStatus.NOT_BOARDED
            BoardingStatus.BOARDED -> to == BoardingStatus.DROPPED ||
                to == BoardingStatus.ABSENT ||
                to == BoardingStatus.NOT_BOARDED
            BoardingStatus.DROPPED -> to == BoardingStatus.BOARDED ||
                to == BoardingStatus.NOT_BOARDED
            BoardingStatus.ABSENT -> to == BoardingStatus.BOARDED ||
                to == BoardingStatus.NOT_BOARDED
            BoardingStatus.NOT_BOARDED -> to == BoardingStatus.BOARDED ||
                to == BoardingStatus.ABSENT
        }
    }

    fun applySingleMark(
        bus: BusSummary,
        driverUid: String,
        tripId: String,
        shift: RouteShift,
        childKey: String,
        childName: String,
        stopOrder: Int?,
        targetStatus: BoardingStatus,
        existingRecord: ChildBusStatusRecord?,
        hasUnsentCreatePending: Boolean,
        isBlockedByOtherDriver: Boolean,
        nowMs: Long,
        useShiftAwareDocIds: Boolean = false
    ): MarkTransitionResult {
        if (isBlockedByOtherDriver) return MarkTransitionResult.Rejected("OTHER_DRIVER_RUNNING")
        if (driverUid.isBlank() || driverUid !in bus.driverUids) {
            return MarkTransitionResult.Rejected("DRIVER_NOT_LINKED")
        }
        if (childKey.isBlank() || childKey !in bus.allowedChildKeys()) {
            return MarkTransitionResult.Rejected("CHILD_NOT_ON_BUS")
        }

        val normalizedShift = normalizeShift(shift)
        val scopedExisting = existingRecord?.takeIf {
            !useShiftAwareDocIds || normalizeShift(it.shift) == normalizedShift
        }
        val currentStatus = scopedExisting?.status ?: BoardingStatus.WAITING
        if (!isValidTransition(currentStatus, targetStatus)) {
            return MarkTransitionResult.Rejected("INVALID_TRANSITION")
        }

        val todayIst = IstDateClassifier.todayIst(nowMs)
        val docId = resolveDocId(childKey, todayIst, normalizedShift, useShiftAwareDocIds)
        val serverExists = scopedExisting?.serverExists == true &&
            (scopedExisting.docId.isBlank() || scopedExisting.docId == docId)
        val opType = if (
            serverExists ||
            (scopedExisting?.status == BoardingStatus.BOARDED && targetStatus == BoardingStatus.DROPPED)
        ) {
            PendingMarkOpType.UPDATE
        } else {
            PendingMarkOpType.CREATE
        }

        // Contract rule: CREATE only allows BOARDED | ABSENT | NOT_BOARDED
        if (opType == PendingMarkOpType.CREATE &&
            targetStatus != BoardingStatus.BOARDED &&
            targetStatus != BoardingStatus.ABSENT &&
            targetStatus != BoardingStatus.NOT_BOARDED
        ) {
            return MarkTransitionResult.Rejected("INVALID_INITIAL_STATUS")
        }

        val op = buildOp(
            docId = docId,
            orgId = bus.orgId,
            busKey = bus.busKey,
            childKey = childKey,
            todayIst = todayIst,
            shift = normalizedShift,
            tripId = tripId,
            driverUid = driverUid,
            opType = opType,
            targetStatus = targetStatus,
            stopOrder = stopOrder,
            existingRecord = scopedExisting,
            nowMs = nowMs
        )

        val undoSnapshot = UndoSnapshot(
            childKey = childKey,
            previousStatus = currentStatus,
            previousBoardedAtMs = scopedExisting?.boardedAtMs,
            previousBoardedStopOrder = scopedExisting?.boardedStopOrder,
            previousDroppedAtMs = scopedExisting?.droppedAtMs,
            previousDroppedStopOrder = scopedExisting?.droppedStopOrder,
            previousServerExists = serverExists,
            hadUnsentCreateOnly = hasUnsentCreatePending && !serverExists,
            docId = docId
        )

        val token = BoardingUndoToken(
            createdAtMs = nowMs,
            expiresAtMs = nowMs + UNDO_WINDOW_MS,
            labelEn = "$childName marked ${statusWordEn(targetStatus)}",
            labelHi = "$childName: ${statusWordHi(targetStatus)}",
            entries = listOf(undoSnapshot)
        )

        return MarkTransitionResult.Applied(ops = listOf(op), undoToken = token)
    }

    fun applyStopAllBoarded(
        bus: BusSummary,
        driverUid: String,
        tripId: String,
        shift: RouteShift,
        stopOrder: Int,
        studentsAtStop: List<BusStudent>,
        records: Map<String, ChildBusStatusRecord>,
        unsentCreateDocIds: Set<String>,
        isBlockedByOtherDriver: Boolean,
        nowMs: Long,
        useShiftAwareDocIds: Boolean = false
    ): MarkTransitionResult {
        if (isBlockedByOtherDriver) return MarkTransitionResult.Rejected("OTHER_DRIVER_RUNNING")
        if (driverUid.isBlank() || driverUid !in bus.driverUids) {
            return MarkTransitionResult.Rejected("DRIVER_NOT_LINKED")
        }
        val normalizedShift = normalizeShift(shift)
        val allowedKeys = bus.allowedChildKeys()
        val todayIst = IstDateClassifier.todayIst(nowMs)

        val ops = mutableListOf<PendingMarkOp>()
        val undoEntries = mutableListOf<UndoSnapshot>()

        for (student in studentsAtStop) {
            if (student.childKey !in allowedKeys) continue
            val existing = records[student.childKey]?.takeIf {
                !useShiftAwareDocIds || normalizeShift(it.shift) == normalizedShift
            }
            val current = existing?.status ?: BoardingStatus.WAITING
            if (current != BoardingStatus.WAITING) continue

            val docId = resolveDocId(student.childKey, todayIst, normalizedShift, useShiftAwareDocIds)
            val serverExists = existing?.serverExists == true &&
                (existing.docId.isBlank() || existing.docId == docId)
            val opType = if (serverExists) PendingMarkOpType.UPDATE else PendingMarkOpType.CREATE
            ops += buildOp(
                docId = docId,
                orgId = bus.orgId,
                busKey = bus.busKey,
                childKey = student.childKey,
                todayIst = todayIst,
                shift = normalizedShift,
                tripId = tripId,
                driverUid = driverUid,
                opType = opType,
                targetStatus = BoardingStatus.BOARDED,
                stopOrder = stopOrder,
                existingRecord = existing,
                nowMs = nowMs
            )
            undoEntries += UndoSnapshot(
                childKey = student.childKey,
                previousStatus = current,
                previousBoardedAtMs = existing?.boardedAtMs,
                previousBoardedStopOrder = existing?.boardedStopOrder,
                previousDroppedAtMs = existing?.droppedAtMs,
                previousDroppedStopOrder = existing?.droppedStopOrder,
                previousServerExists = serverExists,
                hadUnsentCreateOnly = !serverExists && docId in unsentCreateDocIds,
                docId = docId
            )
        }

        if (ops.isEmpty()) return MarkTransitionResult.Rejected("NO_ELIGIBLE_STUDENTS")

        return MarkTransitionResult.Applied(
            ops = ops,
            undoToken = BoardingUndoToken(
                createdAtMs = nowMs,
                expiresAtMs = nowMs + UNDO_WINDOW_MS,
                labelEn = "Marked ${ops.size} boarded at stop",
                labelHi = "स्टॉप पर ${ops.size} छात्र चढ़े",
                entries = undoEntries
            )
        )
    }

    fun applySchoolDropAllBoarded(
        bus: BusSummary,
        driverUid: String,
        tripId: String,
        shift: RouteShift,
        schoolStopOrder: Int?,
        records: Map<String, ChildBusStatusRecord>,
        isBlockedByOtherDriver: Boolean,
        nowMs: Long,
        useShiftAwareDocIds: Boolean = false
    ): MarkTransitionResult {
        if (isBlockedByOtherDriver) return MarkTransitionResult.Rejected("OTHER_DRIVER_RUNNING")
        if (driverUid.isBlank() || driverUid !in bus.driverUids) {
            return MarkTransitionResult.Rejected("DRIVER_NOT_LINKED")
        }
        val normalizedShift = normalizeShift(shift)
        val allowedKeys = bus.allowedChildKeys()
        val todayIst = IstDateClassifier.todayIst(nowMs)

        val ops = mutableListOf<PendingMarkOp>()
        val undoEntries = mutableListOf<UndoSnapshot>()

        for ((childKey, record) in records) {
            if (childKey !in allowedKeys) continue
            if (useShiftAwareDocIds && normalizeShift(record.shift) != normalizedShift) continue
            if (record.status != BoardingStatus.BOARDED) continue
            val docId = resolveDocId(childKey, todayIst, normalizedShift, useShiftAwareDocIds)
            val opType = PendingMarkOpType.UPDATE
            ops += buildOp(
                docId = docId,
                orgId = bus.orgId,
                busKey = bus.busKey,
                childKey = childKey,
                todayIst = todayIst,
                shift = normalizedShift,
                tripId = tripId,
                driverUid = driverUid,
                opType = opType,
                targetStatus = BoardingStatus.DROPPED,
                stopOrder = schoolStopOrder,
                existingRecord = record,
                nowMs = nowMs
            )
            undoEntries += UndoSnapshot(
                childKey = childKey,
                previousStatus = record.status,
                previousBoardedAtMs = record.boardedAtMs,
                previousBoardedStopOrder = record.boardedStopOrder,
                previousDroppedAtMs = record.droppedAtMs,
                previousDroppedStopOrder = record.droppedStopOrder,
                previousServerExists = record.serverExists && (record.docId.isBlank() || record.docId == docId),
                hadUnsentCreateOnly = false,
                docId = docId
            )
        }

        if (ops.isEmpty()) return MarkTransitionResult.Rejected("NO_BOARDED_STUDENTS")

        return MarkTransitionResult.Applied(
            ops = ops,
            undoToken = BoardingUndoToken(
                createdAtMs = nowMs,
                expiresAtMs = nowMs + UNDO_WINDOW_MS,
                labelEn = "Dropped ${ops.size} students at school",
                labelHi = "स्कूल में ${ops.size} छात्र उतारे गए",
                entries = undoEntries
            )
        )
    }

    fun applyUndo(
        bus: BusSummary,
        driverUid: String,
        tripId: String,
        shift: RouteShift,
        token: BoardingUndoToken,
        currentRecords: Map<String, ChildBusStatusRecord>,
        unsentDocIds: Set<String>,
        nowMs: Long,
        useShiftAwareDocIds: Boolean = false
    ): MarkTransitionResult {
        if (token.isExpired(nowMs)) {
            return MarkTransitionResult.Rejected("UNDO_EXPIRED")
        }
        val normalizedShift = normalizeShift(shift)
        val todayIst = IstDateClassifier.todayIst(nowMs)
        val ops = mutableListOf<PendingMarkOp>()
        val cancelIds = mutableListOf<String>()

        for (entry in token.entries) {
            val docId = entry.docId.ifBlank {
                resolveDocId(entry.childKey, todayIst, normalizedShift, useShiftAwareDocIds)
            }
            val opShift = parseShiftSuffixOrNull(docId) ?: normalizedShift
            val current = currentRecords[entry.childKey]?.takeIf { it.docId.isBlank() || it.docId == docId }
            val existsOnServer = entry.previousServerExists || current?.serverExists == true
            val isStillUnsentInQueue = docId in unsentDocIds

            if (entry.previousStatus == BoardingStatus.WAITING && isStillUnsentInQueue && !existsOnServer) {
                // Local queued CREATE has not yet touched Firestore; cancel it cleanly!
                cancelIds += docId
            } else {
                // Otherwise persist reverted status via UPDATE (contract allows NOT_BOARDED / BOARDED)
                val targetStatus = if (entry.previousStatus == BoardingStatus.WAITING) {
                    BoardingStatus.NOT_BOARDED
                } else {
                    entry.previousStatus
                }
                val opType = if (existsOnServer || !isStillUnsentInQueue) {
                    PendingMarkOpType.UPDATE
                } else {
                    PendingMarkOpType.CREATE
                }
                ops += PendingMarkOp(
                    docId = docId,
                    orgId = bus.orgId,
                    busKey = bus.busKey,
                    childKey = entry.childKey,
                    date = todayIst.toIsoString(),
                    shift = opShift,
                    tripId = tripId,
                    driverUid = driverUid,
                    opType = opType,
                    status = targetStatus,
                    boardedAtMs = if (targetStatus == BoardingStatus.BOARDED || targetStatus == BoardingStatus.DROPPED) {
                        entry.previousBoardedAtMs
                    } else {
                        null
                    },
                    boardedStopOrder = if (targetStatus == BoardingStatus.BOARDED || targetStatus == BoardingStatus.DROPPED) {
                        entry.previousBoardedStopOrder
                    } else {
                        null
                    },
                    droppedAtMs = if (targetStatus == BoardingStatus.DROPPED) entry.previousDroppedAtMs else null,
                    droppedStopOrder = if (targetStatus == BoardingStatus.DROPPED) entry.previousDroppedStopOrder else null,
                    updatedAtMs = nowMs,
                    expireAtMs = IstDateClassifier.expireAtMsForDatePlusDays(todayIst, 8)
                )
            }
        }

        return MarkTransitionResult.Applied(
            ops = ops,
            cancelPendingDocIds = cancelIds,
            undoToken = null
        )
    }

    /**
     * Merges fetched Firestore records with current local/pending state using last-write-wins by updatedAtMs.
     * Emits a ConflictNotice whenever a newer record from a different driverUid overrides local state.
     */
    fun mergeServerRecords(
        localRecords: Map<String, ChildBusStatusRecord>,
        serverRecords: Map<String, ChildBusStatusRecord>,
        pendingOpsByChildKey: Map<String, PendingMarkOp>,
        currentUid: String,
        studentNamesByKey: Map<String, String>
    ): Pair<Map<String, ChildBusStatusRecord>, BoardingConflictNotice?> {
        val merged = LinkedHashMap(localRecords)
        var latestConflict: BoardingConflictNotice? = null

        for ((childKey, serverRec) in serverRecords) {
            val localRec = merged[childKey]
            val pendingOp = pendingOpsByChildKey[childKey]

            if (pendingOp != null) {
                if (serverRec.updatedAtMs > pendingOp.updatedAtMs &&
                    serverRec.driverUid.isNotBlank() &&
                    serverRec.driverUid != currentUid
                ) {
                    merged[childKey] = serverRec.copy(syncState = MarkSyncState.SYNCED, serverExists = true)
                    latestConflict = BoardingConflictNotice(
                        childName = studentNamesByKey[childKey] ?: childKey,
                        otherDriverUidTail = serverRec.driverUid.takeLast(6),
                        newStatus = serverRec.status
                    )
                }
            } else {
                val shouldNotify = localRec != null &&
                    serverRec.updatedAtMs > localRec.updatedAtMs &&
                    serverRec.driverUid.isNotBlank() &&
                    serverRec.driverUid != currentUid &&
                    serverRec.status != localRec.status
                merged[childKey] = serverRec.copy(syncState = MarkSyncState.SYNCED, serverExists = true)
                if (shouldNotify) {
                    latestConflict = BoardingConflictNotice(
                        childName = studentNamesByKey[childKey] ?: childKey,
                        otherDriverUidTail = serverRec.driverUid.takeLast(6),
                        newStatus = serverRec.status
                    )
                }
            }
        }
        return merged to latestConflict
    }

    private fun buildOp(
        docId: String,
        orgId: String,
        busKey: String,
        childKey: String,
        todayIst: IstDate,
        shift: RouteShift,
        tripId: String,
        driverUid: String,
        opType: PendingMarkOpType,
        targetStatus: BoardingStatus,
        stopOrder: Int?,
        existingRecord: ChildBusStatusRecord?,
        nowMs: Long
    ): PendingMarkOp {
        val boardedAtMs: Long?
        val boardedStop: Int?
        val droppedAtMs: Long?
        val droppedStop: Int?

        when (targetStatus) {
            BoardingStatus.BOARDED -> {
                boardedAtMs = existingRecord?.boardedAtMs ?: nowMs
                boardedStop = existingRecord?.boardedStopOrder ?: stopOrder
                droppedAtMs = null
                droppedStop = null
            }
            BoardingStatus.DROPPED -> {
                boardedAtMs = existingRecord?.boardedAtMs ?: nowMs
                boardedStop = existingRecord?.boardedStopOrder
                droppedAtMs = nowMs
                droppedStop = stopOrder ?: existingRecord?.droppedStopOrder
            }
            BoardingStatus.ABSENT,
            BoardingStatus.NOT_BOARDED,
            BoardingStatus.WAITING -> {
                boardedAtMs = null
                boardedStop = null
                droppedAtMs = null
                droppedStop = null
            }
        }

        return PendingMarkOp(
            docId = docId,
            orgId = orgId,
            busKey = busKey,
            childKey = childKey,
            date = todayIst.toIsoString(),
            shift = parseShiftSuffixOrNull(docId) ?: normalizeShift(shift),
            tripId = tripId,
            driverUid = driverUid,
            opType = opType,
            status = targetStatus,
            boardedAtMs = boardedAtMs,
            boardedStopOrder = boardedStop,
            droppedAtMs = droppedAtMs,
            droppedStopOrder = droppedStop,
            updatedAtMs = nowMs,
            expireAtMs = IstDateClassifier.expireAtMsForDatePlusDays(todayIst, 8)
        )
    }

    private fun statusWordEn(status: BoardingStatus): String = when (status) {
        BoardingStatus.WAITING -> "Waiting"
        BoardingStatus.BOARDED -> "Boarded"
        BoardingStatus.DROPPED -> "Dropped"
        BoardingStatus.ABSENT -> "Absent"
        BoardingStatus.NOT_BOARDED -> "Not boarded"
    }

    private fun statusWordHi(status: BoardingStatus): String = when (status) {
        BoardingStatus.WAITING -> "प्रतीक्षारत"
        BoardingStatus.BOARDED -> "बस में चढ़ा"
        BoardingStatus.DROPPED -> "उतारा गया"
        BoardingStatus.ABSENT -> "अनुपस्थित"
        BoardingStatus.NOT_BOARDED -> "नहीं चढ़ा"
    }
}
