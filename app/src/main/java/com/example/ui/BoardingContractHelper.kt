package com.example.ui

import com.example.data.AppConfigState
import com.example.data.BoardingSyncDiagnostics
import com.example.data.TripSessionState
import com.example.domain.BoardingConflictNotice
import com.example.domain.BoardingStateMachine
import com.example.domain.BoardingUndoToken
import com.example.model.BusLiveSnapshot
import com.example.model.BusSummary
import com.example.model.ChildBusStatusRecord
import com.example.model.RouteShift
import com.example.ui.screens.BoardingScreenState

/**
 * Pure builder for [BoardingScreenState] kept outside TransportViewModel to keep
 * the ViewModel within file-size limits and to isolate Bus Contract v1.1 behaviour.
 */
fun buildBoardingScreenState(
    bus: BusSummary?,
    trip: TripSessionState,
    chosenShift: RouteShift,
    records: Map<String, ChildBusStatusRecord>,
    diag: BoardingSyncDiagnostics,
    otherTrip: BusLiveSnapshot?,
    loading: Boolean,
    online: Boolean,
    undo: BoardingUndoToken?,
    conflict: BoardingConflictNotice?,
    config: AppConfigState,
    nowMs: Long,
    isDemoGuest: Boolean = false
): BoardingScreenState {
    val v11 = config.busContractV11Enabled
    val isTripOnBus = trip.isTripActiveOrStarting && bus != null && trip.busKey == bus.busKey
    val activeShift = if (isTripOnBus) {
        BoardingStateMachine.normalizeShift(trip.shift)
    } else {
        BoardingStateMachine.normalizeShift(chosenShift)
    }
    val scopedRecords = if (v11) {
        records.filterValues { BoardingStateMachine.normalizeShift(it.shift) == activeShift }
    } else {
        records
    }
    val sections = if (bus != null) {
        BoardingStateMachine.resolveStopsForShift(bus, activeShift)
    } else {
        emptyList()
    }
    val counters = BoardingStateMachine.computeCounters(sections, scopedRecords)
    val distinctShifts = bus?.routes?.filter { it.stops.isNotEmpty() }?.map { it.shift }?.distinct().orEmpty()
    val showToggle = !isTripOnBus && (distinctShifts.size > 1 || distinctShifts.contains(RouteShift.BOTH))
    val validUndo = undo?.takeIf { !it.isExpired(nowMs) }

    return BoardingScreenState(
        busName = bus?.busName?.ifBlank { bus.busKey }.orEmpty(),
        shift = activeShift,
        showShiftToggle = showToggle,
        sections = sections,
        records = scopedRecords,
        counters = counters,
        nearestStopOrder = if (isTripOnBus) trip.nearestStopOrder else null,
        isBlockedByOtherDriver = if (v11) false else otherTrip != null,
        isLoading = loading,
        isNetworkOnline = online || isDemoGuest || !config.useFirestoreDataSource,
        isDemoMode = isDemoGuest || !config.useFirestoreDataSource,
        syncDiagnostics = diag,
        activeUndo = validUndo,
        conflictNotice = conflict,
        isChildKeysTruncated = v11 && bus?.childKeysTruncated == true
    )
}
