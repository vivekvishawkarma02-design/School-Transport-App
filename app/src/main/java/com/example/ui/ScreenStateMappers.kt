package com.example.ui

import com.example.data.BoardingSyncDiagnostics
import com.example.data.DriverAccessState
import com.example.data.DriverUiDataState
import com.example.data.TripHistoryDiagnostics
import com.example.data.TripSessionState
import com.example.domain.LinkErrorCode
import com.example.domain.OrgJoinErrorCode
import com.example.model.BusSummary
import com.example.model.JoinApprovalState
import com.example.ui.design.EmptyReason
import com.example.ui.design.ScreenState
import com.example.ui.screens.BoardingScreenState
import com.example.ui.screens.TripHistoryUiState

private val PERMISSION_DENIED_CODES: Set<String> = setOf(
    LinkErrorCode.PERMISSION_DENIED.diagnosticCode,
    LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP.diagnosticCode,
    OrgJoinErrorCode.PERMISSION_DENIED.diagnosticCode,
    "PERMISSION_DENIED"
)

private val SHORT_CODE_PATTERN = Regex("""^[A-Za-z0-9_.\-]{2,48}$""")

internal fun isPermissionDeniedCode(
    code: String?,
    isPausedForAccess: Boolean = false,
    failureCode: LinkErrorCode? = null
): Boolean {
    if (isPausedForAccess) return true
    if (failureCode == LinkErrorCode.PERMISSION_DENIED ||
        failureCode == LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP
    ) {
        return true
    }
    val normalized = code?.trim().orEmpty()
    if (normalized.isEmpty()) return false
    return PERMISSION_DENIED_CODES.any { it.equals(normalized, ignoreCase = true) }
}

internal fun shortDiagnosticCode(vararg candidates: String?): String? =
    candidates
        .asSequence()
        .mapNotNull { it?.trim() }
        .firstOrNull { it.isNotEmpty() && SHORT_CODE_PATTERN.matches(it) }

/**
 * Shared helper for the unjoined / pending-approval / no-bus-linked slot reused
 * by Home, the Home bus selector, and All Students.
 */
internal fun mapEmptyBusSlotState(
    hasActiveOrgMembership: Boolean,
    pendingOrgName: String?
): ScreenState = when {
    !hasActiveOrgMembership && !pendingOrgName.isNullOrBlank() ->
        ScreenState.WaitingApproval(orgName = pendingOrgName.trim())
    !hasActiveOrgMembership -> ScreenState.Empty(EmptyReason.NO_SCHOOL_JOINED)
    else -> ScreenState.Empty(EmptyReason.NO_BUS_LINKED)
}

fun mapHomeAndBusesState(
    dataState: DriverUiDataState,
    hasActiveOrgMembership: Boolean,
    pendingOrgName: String?,
    isNetworkOnline: Boolean,
    isDemoSource: Boolean,
    accessState: DriverAccessState = DriverAccessState()
): ScreenState {
    if (dataState.isLoading && dataState.buses.isEmpty()) {
        return ScreenState.Loading
    }

    val failure = dataState.failure
    if (failure != null && dataState.buses.isEmpty()) {
        val code = shortDiagnosticCode(dataState.diagnostics.errorCode, failure.diagnosticCode)
        return when {
            isPermissionDeniedCode(
                code = dataState.diagnostics.errorCode ?: failure.diagnosticCode,
                failureCode = failure.code
            ) -> ScreenState.PermissionDenied(code)
            failure.code == LinkErrorCode.OFFLINE || (!isNetworkOnline && !isDemoSource) ->
                ScreenState.Offline(cached = false)
            else -> ScreenState.Error(code)
        }
    }

    if (dataState.buses.isEmpty()) {
        if (isPermissionDeniedCode(
                code = accessState.lastErrorCode ?: dataState.diagnostics.errorCode,
                isPausedForAccess = accessState.isPausedForAccess
            )
        ) {
            return ScreenState.PermissionDenied(
                shortDiagnosticCode(
                    accessState.lastErrorCode,
                    dataState.diagnostics.errorCode,
                    LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP.diagnosticCode
                )
            )
        }
        return mapEmptyBusSlotState(
            hasActiveOrgMembership = hasActiveOrgMembership,
            pendingOrgName = pendingOrgName
        )
    }

    if (dataState.isFromCache || (!isNetworkOnline && !isDemoSource)) {
        return ScreenState.Offline(cached = true)
    }

    return ScreenState.Content
}

fun mapAllStudentsState(
    selectedBus: BusSummary?,
    totalStudentCount: Int,
    filteredStudentCount: Int,
    query: String,
    isLoading: Boolean,
    hasActiveOrgMembership: Boolean,
    pendingOrgName: String? = null,
    isNetworkOnline: Boolean = true,
    isDemoSource: Boolean = false,
    errorCode: String? = null,
    isPausedForAccess: Boolean = false,
    failureCode: LinkErrorCode? = null,
    hasActiveFilter: Boolean = query.isNotBlank()
): ScreenState {
    if (isLoading && selectedBus == null) {
        return ScreenState.Loading
    }

    if (isPermissionDeniedCode(errorCode, isPausedForAccess = isPausedForAccess, failureCode = failureCode)) {
        return ScreenState.PermissionDenied(
            shortDiagnosticCode(
                errorCode,
                if (isPausedForAccess) LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP.diagnosticCode else null
            )
        )
    }

    if (!errorCode.isNullOrBlank() && selectedBus == null) {
        return if (failureCode == LinkErrorCode.OFFLINE || (!isNetworkOnline && !isDemoSource)) {
            ScreenState.Offline(cached = false)
        } else {
            ScreenState.Error(shortDiagnosticCode(errorCode))
        }
    }

    if (selectedBus == null) {
        return mapEmptyBusSlotState(
            hasActiveOrgMembership = hasActiveOrgMembership,
            pendingOrgName = pendingOrgName
        )
    }

    if (filteredStudentCount == 0) {
        val reason = if ((query.isNotBlank() || hasActiveFilter) && totalStudentCount > 0) {
            EmptyReason.NO_SEARCH_MATCH
        } else {
            EmptyReason.NO_STUDENTS_ON_BUS
        }
        return ScreenState.Empty(reason)
    }

    if (!isNetworkOnline && !isDemoSource) {
        return ScreenState.Offline(cached = true)
    }

    return ScreenState.Content
}

fun mapTripHistoryState(
    historyState: TripHistoryUiState,
    diagnostics: TripHistoryDiagnostics = TripHistoryDiagnostics(),
    accessState: DriverAccessState = DriverAccessState()
): ScreenState {
    if (historyState.isRefreshing && historyState.trips.isEmpty()) {
        return ScreenState.Loading
    }

    val permDenied = isPermissionDeniedCode(
        code = diagnostics.lastErrorCode ?: accessState.lastErrorCode ?: historyState.errorMessage,
        isPausedForAccess = diagnostics.isPausedForAccess || accessState.isPausedForAccess
    )
    if (permDenied) {
        return ScreenState.PermissionDenied(
            shortDiagnosticCode(
                diagnostics.lastErrorCode,
                accessState.lastErrorCode,
                historyState.errorMessage,
                LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP.diagnosticCode
            )
        )
    }

    if (historyState.trips.isEmpty() && !historyState.errorMessage.isNullOrBlank()) {
        return ScreenState.Error(shortDiagnosticCode(diagnostics.lastErrorCode, historyState.errorMessage))
    }

    if (historyState.trips.isEmpty() &&
        !diagnostics.lastErrorCode.isNullOrBlank() &&
        !historyState.isOfflineCachedFallback
    ) {
        return ScreenState.Error(shortDiagnosticCode(diagnostics.lastErrorCode))
    }

    if (historyState.isOfflineCachedFallback) {
        return ScreenState.Offline(cached = historyState.trips.isNotEmpty())
    }

    if (historyState.trips.isEmpty()) {
        return ScreenState.Empty(EmptyReason.NO_TRIPS)
    }

    return ScreenState.Content
}

fun mapBoardingState(
    state: BoardingScreenState,
    hasFilteredStudents: Boolean,
    query: String,
    hasActiveOrgMembership: Boolean = true,
    approvalState: JoinApprovalState = JoinApprovalState.ACTIVE,
    pendingOrgName: String? = null,
    isAssignedToBus: Boolean = true,
    accessState: DriverAccessState = DriverAccessState()
): ScreenState {
    val permDenied = isPermissionDeniedCode(
        code = state.syncDiagnostics.lastErrorCode ?: accessState.lastErrorCode,
        isPausedForAccess = state.syncDiagnostics.isPausedForAccess || accessState.isPausedForAccess
    )
    if (permDenied) {
        return ScreenState.PermissionDenied(
            shortDiagnosticCode(
                state.syncDiagnostics.lastErrorCode,
                accessState.lastErrorCode,
                LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP.diagnosticCode
            )
        )
    }

    if (!hasActiveOrgMembership &&
        (approvalState == JoinApprovalState.PENDING ||
            approvalState == JoinApprovalState.APPROVED_SYNCING ||
            !pendingOrgName.isNullOrBlank())
    ) {
        return ScreenState.WaitingApproval(
            orgName = pendingOrgName?.trim()?.takeIf { it.isNotEmpty() },
            isBusUnassigned = false
        )
    }

    if (hasActiveOrgMembership && !isAssignedToBus) {
        return ScreenState.WaitingApproval(
            orgName = pendingOrgName?.trim()?.takeIf { it.isNotEmpty() },
            isBusUnassigned = true
        )
    }

    if (state.isLoading && state.sections.isEmpty()) {
        return ScreenState.Loading
    }

    if (!hasFilteredStudents) {
        val hasAnyStudent = state.sections.any { it.students.isNotEmpty() }
        val reason = if (query.isNotBlank() && hasAnyStudent) {
            EmptyReason.NO_SEARCH_MATCH
        } else {
            EmptyReason.NO_STUDENTS_ON_BUS
        }
        return ScreenState.Empty(reason)
    }

    if (!state.isNetworkOnline && !state.isDemoMode) {
        return ScreenState.Offline(cached = true)
    }

    return ScreenState.Content
}

fun mapLinkCheckState(
    dataState: DriverUiDataState,
    tripState: TripSessionState = TripSessionState(),
    boardingDiagnostics: BoardingSyncDiagnostics = BoardingSyncDiagnostics(),
    tripHistoryDiagnostics: TripHistoryDiagnostics = TripHistoryDiagnostics(),
    orgJoinState: OrgJoinUiState = OrgJoinUiState(),
    accessState: DriverAccessState = DriverAccessState(),
    maskedErrorCount: Int = 0
): ScreenState {
    val diag = dataState.diagnostics
    if (dataState.isLoading && dataState.buses.isEmpty() && diag.lastUpdatedMs == null) {
        return ScreenState.Loading
    }

    val hasDiagError = !diag.errorCode.isNullOrBlank() || !diag.errorMessage.isNullOrBlank()
    if (hasDiagError) {
        val code = shortDiagnosticCode(diag.errorCode, dataState.failure?.diagnosticCode)
        return if (isPermissionDeniedCode(diag.errorCode, failureCode = dataState.failure?.code)) {
            ScreenState.PermissionDenied(code)
        } else {
            ScreenState.Error(code)
        }
    }

    if (isPermissionDeniedCode(accessState.lastErrorCode, isPausedForAccess = accessState.isPausedForAccess)) {
        return ScreenState.PermissionDenied(
            shortDiagnosticCode(
                accessState.lastErrorCode,
                LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP.diagnosticCode
            )
        )
    }

    val hasDiagnosticRows = dataState.buses.isNotEmpty() ||
        diag.lastUpdatedMs != null ||
        diag.documentCount > 0 ||
        diag.parseWarnings.isNotEmpty() ||
        maskedErrorCount > 0 ||
        tripState.tripId.isNotBlank() ||
        tripState.counters.pingsSent > 0 ||
        boardingDiagnostics.pendingCount > 0 ||
        boardingDiagnostics.failedCount > 0 ||
        boardingDiagnostics.marksWrittenToday > 0 ||
        tripHistoryDiagnostics.pendingTripsCount > 0 ||
        tripHistoryDiagnostics.totalTripsWritten > 0 ||
        orgJoinState.hasActiveMembership ||
        orgJoinState.activePendingOrRejectedRequest != null ||
        orgJoinState.approvalState != JoinApprovalState.NONE

    if (!hasDiagnosticRows) {
        return ScreenState.Empty(EmptyReason.NO_DIAGNOSTICS)
    }

    if (diag.isFromCache) {
        return ScreenState.Offline(cached = true)
    }

    return ScreenState.Content
}
