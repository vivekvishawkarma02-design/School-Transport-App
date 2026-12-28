package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PeopleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BoardingSyncDiagnostics
import com.example.data.DriverAccessState
import com.example.domain.BoardingConflictNotice
import com.example.domain.BoardingCounters
import com.example.domain.BoardingStateMachine
import com.example.domain.BoardingStopSection
import com.example.domain.BoardingUndoToken
import com.example.model.BoardingStatus
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.ChildBusStatusRecord
import com.example.model.JoinApprovalState
import com.example.model.MarkSyncState
import com.example.model.RouteShift
import com.example.ui.LocalAppStrings
import com.example.ui.components.BoardingSyncStatusPill
import com.example.ui.components.LocalReportProblemOpener
import com.example.ui.components.RosterTruncatedInfoRow
import com.example.ui.components.StatusPill
import com.example.ui.components.TransportCard
import com.example.ui.components.appTestTag
import com.example.ui.design.AppBottomSheet
import com.example.ui.design.AppTopBar
import com.example.ui.design.Avatar
import com.example.ui.design.ConfirmDialog
import com.example.ui.design.DesignRadius
import com.example.ui.design.DesignSpacing
import com.example.ui.design.EmptyReason
import com.example.ui.design.EmptyState
import com.example.ui.design.ErrorState
import com.example.ui.design.FloatingActionBar
import com.example.ui.design.FormField
import com.example.ui.design.LoadingSkeletonGroup
import com.example.ui.design.LocalVibrationEnabled
import com.example.ui.design.OfflineBanner
import com.example.ui.design.PrimaryButton
import com.example.ui.design.ScreenScaffold
import com.example.ui.design.ScreenState
import com.example.ui.design.SecondaryButton
import com.example.ui.design.performLightHapticIfEnabled
import com.example.ui.mapBoardingState
import com.example.ui.theme.LocalTransportColors

data class BoardingScreenState(
    val busName: String = "",
    val shift: RouteShift = RouteShift.MORNING,
    val showShiftToggle: Boolean = false,
    val sections: List<BoardingStopSection> = emptyList(),
    val records: Map<String, ChildBusStatusRecord> = emptyMap(),
    val counters: BoardingCounters = BoardingCounters(),
    val nearestStopOrder: Int? = null,
    val isBlockedByOtherDriver: Boolean = false,
    val isLoading: Boolean = false,
    val isNetworkOnline: Boolean = true,
    val isDemoMode: Boolean = false,
    val syncDiagnostics: BoardingSyncDiagnostics = BoardingSyncDiagnostics(),
    val activeUndo: BoardingUndoToken? = null,
    val conflictNotice: BoardingConflictNotice? = null,
    val isChildKeysTruncated: Boolean = false
)

private enum class BoardingStatusFilter {
    ALL,
    WAITING,
    BOARDED,
    ABSENT
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoardingScreen(
    state: BoardingScreenState,
    initialFocusStopOrder: Int? = null,
    onSelectShift: (RouteShift) -> Unit,
    onRefresh: () -> Unit,
    onRetrySync: () -> Unit,
    onMarkStudent: (student: BusStudent, stopOrder: Int?, targetStatus: BoardingStatus) -> Unit,
    onMarkStopAllBoarded: (stop: BusStop) -> Unit,
    onMarkSchoolDropAll: (schoolStopOrder: Int?) -> Unit,
    onUndoLast: () -> Unit,
    onDismissConflict: () -> Unit,
    onBack: () -> Unit,
    hasActiveOrgMembership: Boolean = true,
    approvalState: JoinApprovalState = JoinApprovalState.ACTIVE,
    pendingOrgName: String? = null,
    isAssignedToBus: Boolean = true,
    accessState: DriverAccessState = DriverAccessState(),
    onOpenWaitingStatus: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val transportColors = LocalTransportColors.current
    val haptics = LocalHapticFeedback.current
    val vibrationEnabled = LocalVibrationEnabled.current
    val reportOpener = LocalReportProblemOpener.current
    val isLargeFont = LocalDensity.current.fontScale >= 1.3f
    val hasSchoolDropPrimary = state.shift == RouteShift.MORNING &&
        state.counters.boarded > 0 &&
        !state.isBlockedByOtherDriver

    var query by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf(BoardingStatusFilter.ALL) }
    var sheetTarget by remember { mutableStateOf<Pair<BusStudent, Int?>?>(null) }
    var confirmStopBulk by remember { mutableStateOf<BusStop?>(null) }
    var confirmSchoolDrop by remember { mutableStateOf(false) }

    val orderedSections = remember(
        state.sections,
        state.records,
        state.nearestStopOrder,
        initialFocusStopOrder,
        query,
        statusFilter
    ) {
        val trimmed = query.trim().lowercase()
        val filtered = state.sections.mapNotNull { section ->
            val matchingStudents = section.students.filter { st ->
                val matchesQuery = trimmed.isEmpty() ||
                    st.childName.lowercase().contains(trimmed) ||
                    st.className.lowercase().contains(trimmed) ||
                    st.section.lowercase().contains(trimmed) ||
                    (st.rollNo?.lowercase()?.contains(trimmed) == true)
                val status = state.records[st.childKey]?.status ?: BoardingStatus.WAITING
                val matchesStatus = when (statusFilter) {
                    BoardingStatusFilter.ALL -> true
                    BoardingStatusFilter.WAITING -> status == BoardingStatus.WAITING || status == BoardingStatus.NOT_BOARDED
                    BoardingStatusFilter.BOARDED -> status == BoardingStatus.BOARDED || status == BoardingStatus.DROPPED
                    BoardingStatusFilter.ABSENT -> status == BoardingStatus.ABSENT
                }
                matchesQuery && matchesStatus
            }
            if ((trimmed.isNotEmpty() || statusFilter != BoardingStatusFilter.ALL) && matchingStudents.isEmpty()) {
                null
            } else {
                section.copy(students = matchingStudents)
            }
        }
        val focusOrder = initialFocusStopOrder ?: state.nearestStopOrder
        if (focusOrder != null && filtered.any { it.stop.order == focusOrder }) {
            val focused = filtered.filter { it.stop.order == focusOrder }
            val rest = filtered.filterNot { it.stop.order == focusOrder }
            focused + rest
        } else {
            filtered
        }
    }

    val lastStopOrder = state.sections.lastOrNull()?.stop?.order
    val screenState = mapBoardingState(
        state = state,
        hasFilteredStudents = orderedSections.any { it.students.isNotEmpty() },
        query = query,
        hasActiveOrgMembership = hasActiveOrgMembership,
        approvalState = approvalState,
        pendingOrgName = pendingOrgName,
        isAssignedToBus = isAssignedToBus,
        accessState = accessState
    )
    val isWaitingApproval = screenState is ScreenState.WaitingApproval

    ScreenScaffold(
        modifier = modifier,
        topBar = {
            AppTopBar(
                title = strings.str(R.string.boarding_screen_title),
                onBack = onBack,
                backTestTag = "boarding_back_button",
                showDemoChip = state.isDemoMode,
                actions = {
                    if (state.sections.any { it.students.isNotEmpty() }) {
                        IconButton(
                            onClick = {
                                val manifestText = buildString {
                                    appendLine("${state.busName.ifBlank { "School Bus" }} - ${state.shift.name} Manifest")
                                    appendLine(
                                        "Boarded: ${state.counters.boarded} | Dropped: ${state.counters.dropped} | Waiting: ${state.counters.waiting} | Absent: ${state.counters.absent}"
                                    )
                                    state.sections.forEach { sec ->
                                        if (sec.students.isNotEmpty()) {
                                            appendLine("\n# Stop ${sec.stop.order}: ${sec.stop.stopName} (${sec.stop.plannedTime.orEmpty()})")
                                            sec.students.forEach { st ->
                                                val stStatus = state.records[st.childKey]?.status ?: BoardingStatus.WAITING
                                                appendLine("- ${st.childName} (${st.className} ${st.section}): ${stStatus.name}")
                                            }
                                        }
                                    }
                                }.trim()
                                val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(android.content.Intent.EXTRA_SUBJECT, "${state.busName} Boarding Manifest")
                                    putExtra(android.content.Intent.EXTRA_TEXT, manifestText)
                                }
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent.createChooser(intent, strings.str(R.string.boarding_share_manifest))
                                    )
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .appTestTag("boarding_share_manifest_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = strings.str(R.string.boarding_share_manifest)
                            )
                        }
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .appTestTag("boarding_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = strings.str(R.string.action_retry)
                        )
                    }
                }
            )
        },
        bottomBar = {
            if (state.activeUndo != null || (hasSchoolDropPrimary && !isWaitingApproval)) {
                FloatingActionBar {
                    if (state.activeUndo != null) {
                        Surface(
                            shape = RoundedCornerShape(DesignRadius.button),
                            color = MaterialTheme.colorScheme.inverseSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { liveRegion = LiveRegionMode.Polite }
                                .appTestTag("boarding_undo_banner")
                        ) {
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = DesignSpacing.md, vertical = DesignSpacing.xs),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = if (strings.isHindi) state.activeUndo.labelHi else state.activeUndo.labelEn,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.inverseOnSurface,
                                    modifier = Modifier
                                        .align(Alignment.CenterVertically)
                                        .padding(end = DesignSpacing.sm),
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                TextButton(
                                    onClick = onUndoLast,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .appTestTag("boarding_undo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                                        contentDescription = null, // decorative
                                        tint = MaterialTheme.colorScheme.inversePrimary
                                    )
                                    Spacer(modifier = Modifier.width(DesignSpacing.xs))
                                    Text(
                                        text = strings.str(R.string.boarding_undo_button),
                                        color = MaterialTheme.colorScheme.inversePrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    if (hasSchoolDropPrimary && !isWaitingApproval) {
                        PrimaryButton(
                            text = strings.str(
                                R.string.boarding_bulk_school_drop_button,
                                state.counters.boarded
                            ),
                            onClick = { confirmSchoolDrop = true },
                            leadingIcon = Icons.Rounded.Home,
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { traversalIndex = -1f }
                                .appTestTag("boarding_school_drop_all_button")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .appTestTag("boarding_screen"),
            contentPadding = PaddingValues(
                start = DesignSpacing.screenMargin,
                end = DesignSpacing.screenMargin,
                top = DesignSpacing.sm,
                bottom = 28.dp
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
        ) {
            if (!state.isNetworkOnline && !state.isDemoMode) {
                item(key = "boarding_offline_banner") {
                    OfflineBanner(
                        isVisible = true,
                        pendingCount = state.syncDiagnostics.pendingCount,
                        onRetry = onRetrySync
                    )
                }
            }
                // Header Summary + Sync + Search
                item {
                    TransportCard(modifier = Modifier.appTestTag("boarding_summary_card")) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                        ) {
                            Text(
                                text = state.busName.ifBlank { strings.str(R.string.boarding_screen_title) },
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier
                                    .align(Alignment.CenterVertically)
                                    .padding(end = DesignSpacing.sm)
                                    .semantics { heading() },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            BoardingSyncStatusPill(
                                diagnostics = state.syncDiagnostics,
                                isNetworkOnline = state.isNetworkOnline
                            )
                        }

                        if (state.showShiftToggle) {
                            val selState = strings.str(R.string.a11y_state_selected)
                            val notSelState = strings.str(R.string.a11y_state_not_selected)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val morningSel = state.shift == RouteShift.MORNING
                                FilterChip(
                                    selected = morningSel,
                                    onClick = { onSelectShift(RouteShift.MORNING) },
                                    label = {
                                        Text(
                                            text = strings.str(R.string.shift_morning),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .semantics { stateDescription = if (morningSel) selState else notSelState }
                                        .appTestTag("boarding_shift_morning")
                                )
                                val eveningSel = state.shift == RouteShift.EVENING
                                FilterChip(
                                    selected = eveningSel,
                                    onClick = { onSelectShift(RouteShift.EVENING) },
                                    label = {
                                        Text(
                                            text = strings.str(R.string.shift_evening),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .semantics { stateDescription = if (eveningSel) selState else notSelState }
                                        .appTestTag("boarding_shift_evening")
                                )
                            }
                        }

                        Text(
                            text = strings.str(
                                R.string.boarding_counters_line,
                                state.counters.boarded,
                                state.counters.dropped,
                                state.counters.waiting,
                                state.counters.absent
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.appTestTag("boarding_counters_text")
                        )

                        val completedCount = (state.counters.boarded + state.counters.dropped + state.counters.absent)
                            .coerceIn(0, state.counters.total)
                        val boardingProgress = if (state.counters.total > 0) {
                            (completedCount.toFloat() / state.counters.total.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        if (state.counters.total > 0) {
                            LinearProgressIndicator(
                                progress = { boardingProgress },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (state.sections.sumOf { it.students.size } > 1 || statusFilter != BoardingStatusFilter.ALL) {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(
                                    items = listOf(
                                        BoardingStatusFilter.ALL to R.string.boarding_filter_all,
                                        BoardingStatusFilter.WAITING to R.string.boarding_filter_waiting,
                                        BoardingStatusFilter.BOARDED to R.string.boarding_filter_boarded,
                                        BoardingStatusFilter.ABSENT to R.string.boarding_filter_absent
                                    ),
                                    key = { it.first.name }
                                ) { (filterOption, resId) ->
                                    FilterChip(
                                        selected = statusFilter == filterOption,
                                        onClick = { statusFilter = filterOption },
                                        label = {
                                            Text(
                                                text = strings.str(resId),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .appTestTag("boarding_status_filter_${filterOption.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        if ((state.syncDiagnostics.failedCount > 0 || state.syncDiagnostics.pendingCount > 0) &&
                            state.isNetworkOnline &&
                            !state.syncDiagnostics.isSyncing
                        ) {
                            OutlinedButton(
                                onClick = onRetrySync,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .appTestTag("boarding_retry_sync_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null /* decorative */)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.str(R.string.boarding_retry_sync))
                            }
                        }

                        FormField(
                            value = query,
                            onValueChange = { query = it },
                            label = strings.str(R.string.search_students_hint),
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null /* decorative */) },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(
                                        onClick = { query = "" },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            Icons.Rounded.Clear,
                                            contentDescription = strings.str(R.string.action_clear)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.appTestTag("boarding_search_input")
                        )
                    }
                }

                if (state.isChildKeysTruncated) {
                    item {
                        RosterTruncatedInfoRow(
                            modifier = Modifier.appTestTag("boarding_truncated_info")
                        )
                    }
                }

                if (screenState is ScreenState.PermissionDenied) {
                    item {
                        ErrorState(
                            title = strings.str(R.string.error_permission_title),
                            message = strings.str(R.string.boarding_permission_denied_message),
                            technicalCode = screenState.shortCode ?: state.syncDiagnostics.lastErrorCode,
                            onRetry = onRetrySync,
                            retryTestTag = "boarding_permission_retry_button",
                            onReportProblem = reportOpener,
                            reportProblemTestTag = "boarding_permission_report_button",
                            modifier = Modifier.appTestTag("boarding_permission_error_card")
                        )
                    }
                }

                if (state.isBlockedByOtherDriver) {
                    item {
                        TransportCard(modifier = Modifier.appTestTag("boarding_blocked_card")) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Block,
                                    contentDescription = strings.str(R.string.cd_blocked_icon),
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = strings.str(R.string.boarding_blocked_other_driver),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                if (state.conflictNotice != null) {
                    item {
                        val c = state.conflictNotice
                        TransportCard(modifier = Modifier.appTestTag("boarding_conflict_card")) {
                            val conflictRowContent: @Composable () -> Unit = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = strings.str(R.string.cd_warning_icon),
                                        tint = transportColors.warning
                                    )
                                    Text(
                                        text = strings.str(
                                            R.string.boarding_conflict_notice,
                                            c.childName,
                                            boardingStatusLabel(strings, c.newStatus)
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!isLargeFont) {
                                        TextButton(
                                            onClick = onDismissConflict,
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text(strings.str(R.string.action_close))
                                        }
                                    }
                                }
                                if (isLargeFont) {
                                    TextButton(
                                        onClick = onDismissConflict,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(strings.str(R.string.action_close))
                                    }
                                }
                            }
                            conflictRowContent()
                        }
                    }
                }

                if (screenState is ScreenState.WaitingApproval) {
                    item {
                        val waitingTitle = if (screenState.isBusUnassigned) {
                            strings.str(R.string.boarding_waiting_bus_assignment_title)
                        } else {
                            strings.str(R.string.boarding_waiting_approval_title)
                        }
                        val waitingMessage = if (screenState.isBusUnassigned) {
                            strings.str(R.string.boarding_waiting_bus_assignment_message)
                        } else {
                            strings.str(R.string.boarding_waiting_approval_message)
                        }
                        val canOpenWaiting = !screenState.isBusUnassigned && onOpenWaitingStatus != null
                        EmptyState(
                            icon = Icons.Rounded.Schedule,
                            title = waitingTitle,
                            message = waitingMessage,
                            actionLabel = strings.str(
                                if (canOpenWaiting) R.string.home_view_approval_button else R.string.action_retry
                            ),
                            onAction = if (canOpenWaiting) onOpenWaitingStatus else onRefresh,
                            actionTestTag = "boarding_waiting_action_button",
                            modifier = Modifier.appTestTag("boarding_waiting_approval_card")
                        )
                    }
                } else if (screenState is ScreenState.Loading) {
                    item {
                        LoadingSkeletonGroup(
                            modifier = Modifier.appTestTag("boarding_loading_skeleton")
                        )
                    }
                } else if (screenState is ScreenState.Empty || orderedSections.all { it.students.isEmpty() }) {
                    val isSearchEmpty = (screenState as? ScreenState.Empty)?.reason == EmptyReason.NO_SEARCH_MATCH ||
                        ((query.isNotBlank() || statusFilter != BoardingStatusFilter.ALL) && state.sections.any { it.students.isNotEmpty() })
                    item {
                        EmptyState(
                            icon = if (isSearchEmpty) Icons.Rounded.Search else Icons.Rounded.DirectionsBus,
                            title = strings.str(
                                if (isSearchEmpty) R.string.all_students_empty_search_title
                                else R.string.boarding_empty_title
                            ),
                            message = strings.str(
                                if (isSearchEmpty) R.string.no_matching_students
                                else R.string.boarding_no_students
                            ),
                            actionLabel = strings.str(
                                if (isSearchEmpty) R.string.action_clear else R.string.action_retry
                            ),
                            onAction = if (isSearchEmpty) {
                                {
                                    query = ""
                                    statusFilter = BoardingStatusFilter.ALL
                                }
                            } else {
                                onRefresh
                            },
                            actionTestTag = if (isSearchEmpty) "boarding_clear_search_button" else "boarding_empty_retry_button",
                            modifier = Modifier.appTestTag("boarding_empty_card")
                        )
                    }
                } else {
                    val visibleSections = orderedSections.filter { it.students.isNotEmpty() }
                    val primaryActionChildKey = if (!hasSchoolDropPrimary) {
                        visibleSections.firstOrNull()?.students?.firstOrNull()?.childKey
                    } else {
                        null
                    }
                    items(
                        items = visibleSections,
                        key = { "stop_${it.stop.order}" }
                    ) { section ->
                        val isNearest = state.nearestStopOrder == section.stop.order
                        val waitingCount = section.students.count { st ->
                            (state.records[st.childKey]?.status ?: BoardingStatus.WAITING) == BoardingStatus.WAITING
                        }
                        StopBoardingCard(
                            section = section,
                            shift = state.shift,
                            isNearest = isNearest,
                            waitingCount = waitingCount,
                            records = state.records,
                            isBlocked = state.isBlockedByOtherDriver,
                            primaryActionChildKey = primaryActionChildKey,
                            onOneTapStudent = { student, nextStatus ->
                                haptics.performLightHapticIfEnabled(vibrationEnabled)
                                onMarkStudent(student, section.stop.order, nextStatus)
                            },
                            onOpenSheet = { student ->
                                sheetTarget = student to section.stop.order
                            },
                            onBulkMarkStopBoarded = { confirmStopBulk = section.stop }
                        )
                    }
                }
            }
        }

    sheetTarget?.let { (student, stopOrder) ->
        val record = state.records[student.childKey]
        val currentStatus = record?.status ?: BoardingStatus.WAITING
        AppBottomSheet(
            onDismissRequest = { sheetTarget = null },
            title = student.childName,
            subtitle = "${strings.str(R.string.boarding_sheet_title)} · ${boardingStatusLabel(strings, currentStatus)}",
            modifier = Modifier.appTestTag("boarding_status_sheet")
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            if (BoardingStateMachine.isValidTransition(currentStatus, BoardingStatus.BOARDED)) {
                SheetActionButton(
                    label = strings.str(R.string.boarding_mark_boarded),
                    tag = "sheet_action_boarded",
                    enabled = !state.isBlockedByOtherDriver,
                    onClick = {
                        haptics.performLightHapticIfEnabled(vibrationEnabled)
                        onMarkStudent(student, stopOrder, BoardingStatus.BOARDED)
                        sheetTarget = null
                    }
                )
            }
            if (BoardingStateMachine.isValidTransition(currentStatus, BoardingStatus.DROPPED)) {
                SheetActionButton(
                    label = strings.str(R.string.boarding_mark_dropped),
                    tag = "sheet_action_dropped",
                    enabled = !state.isBlockedByOtherDriver,
                    onClick = {
                        haptics.performLightHapticIfEnabled(vibrationEnabled)
                        onMarkStudent(student, stopOrder, BoardingStatus.DROPPED)
                        sheetTarget = null
                    }
                )
            }
            if (BoardingStateMachine.isValidTransition(currentStatus, BoardingStatus.ABSENT)) {
                SheetActionButton(
                    label = strings.str(R.string.boarding_mark_absent),
                    tag = "sheet_action_absent",
                    enabled = !state.isBlockedByOtherDriver,
                    onClick = {
                        haptics.performLightHapticIfEnabled(vibrationEnabled)
                        onMarkStudent(student, stopOrder, BoardingStatus.ABSENT)
                        sheetTarget = null
                    }
                )
            }
            if (BoardingStateMachine.isValidTransition(currentStatus, BoardingStatus.NOT_BOARDED)) {
                SheetActionButton(
                    label = strings.str(R.string.boarding_mark_not_boarded),
                    tag = "sheet_action_not_boarded",
                    enabled = !state.isBlockedByOtherDriver,
                    onClick = {
                        haptics.performLightHapticIfEnabled(vibrationEnabled)
                        onMarkStudent(student, stopOrder, BoardingStatus.NOT_BOARDED)
                        sheetTarget = null
                    }
                )
            }
        }
    }

    confirmStopBulk?.let { stop ->
        val waitingCount = state.sections
            .firstOrNull { it.stop.order == stop.order }
            ?.students
            ?.count { (state.records[it.childKey]?.status ?: BoardingStatus.WAITING) == BoardingStatus.WAITING }
            ?: 0
        ConfirmDialog(
            title = strings.str(R.string.boarding_bulk_stop_confirm_title),
            message = strings.str(R.string.boarding_bulk_stop_confirm_msg, waitingCount, stop.stopName),
            confirmText = strings.str(R.string.action_confirm),
            cancelText = strings.str(R.string.action_cancel),
            onConfirm = {
                confirmStopBulk = null
                haptics.performLightHapticIfEnabled(vibrationEnabled)
                onMarkStopAllBoarded(stop)
            },
            onDismiss = { confirmStopBulk = null }
        )
    }

    if (confirmSchoolDrop) {
        ConfirmDialog(
            title = strings.str(R.string.boarding_bulk_school_drop_confirm_title),
            message = strings.str(R.string.boarding_bulk_school_drop_confirm_msg, state.counters.boarded),
            confirmText = strings.str(R.string.action_confirm),
            cancelText = strings.str(R.string.action_cancel),
            onConfirm = {
                confirmSchoolDrop = false
                haptics.performLightHapticIfEnabled(vibrationEnabled)
                onMarkSchoolDropAll(lastStopOrder)
            },
            onDismiss = { confirmSchoolDrop = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StopBoardingCard(
    section: BoardingStopSection,
    shift: RouteShift,
    isNearest: Boolean,
    waitingCount: Int,
    records: Map<String, ChildBusStatusRecord>,
    isBlocked: Boolean,
    primaryActionChildKey: String?,
    onOneTapStudent: (BusStudent, BoardingStatus) -> Unit,
    onOpenSheet: (BusStudent) -> Unit,
    onBulkMarkStopBoarded: () -> Unit
) {
    val strings = LocalAppStrings.current
    val stopHandledCount = remember(section.students, records) {
        section.students.count { s ->
            val st = records[s.childKey]?.status ?: BoardingStatus.WAITING
            st != BoardingStatus.WAITING
        }
    }
    val stopLinkedCount = remember(section.students) {
        section.students.count { (it.guardianCount ?: 0) > 0 }
    }
    TransportCard(modifier = Modifier.appTestTag("boarding_stop_card_${section.stop.order}")) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    modifier = Modifier.size(32.dp),
                    shape = CircleShape,
                    color = if (isNearest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = section.stop.order.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (isNearest) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Column {
                    Text(
                        text = section.stop.stopName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (!section.stop.plannedTime.isNullOrBlank()) {
                        Text(
                            text = section.stop.plannedTime,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
            ) {
                if (isNearest) {
                    StatusPill(
                        text = strings.str(R.string.trip_nearest_stop_badge),
                        icon = Icons.Rounded.GpsFixed,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                }
                StatusPill(
                    text = "$stopHandledCount/${section.students.size} · $stopLinkedCount linked",
                    icon = Icons.Rounded.PeopleOutline,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (waitingCount > 0 && !isBlocked) {
            OutlinedButton(
                onClick = onBulkMarkStopBoarded,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .appTestTag("boarding_bulk_stop_${section.stop.order}")
            ) {
                Icon(Icons.Rounded.DoneAll, contentDescription = null /* decorative */)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = strings.str(R.string.boarding_bulk_stop_button, waitingCount),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        section.students.forEachIndexed { idx, student ->
            if (idx > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            }
            val rec = records[student.childKey]
            val currentStatus = rec?.status ?: BoardingStatus.WAITING
            val nextStatus = BoardingStateMachine.primaryNextStatus(currentStatus, shift)
            BoardingStudentRow(
                student = student,
                status = currentStatus,
                syncState = rec?.syncState ?: MarkSyncState.SYNCED,
                nextOneTapStatus = nextStatus,
                isBlocked = isBlocked,
                isFirstPrimaryAction = student.childKey == primaryActionChildKey,
                onOneTap = {
                    if (nextStatus != null) {
                        onOneTapStudent(student, nextStatus)
                    } else {
                        onOpenSheet(student)
                    }
                },
                onOpenSheet = { onOpenSheet(student) }
            )
        }
    }
}

@Composable
private fun BoardingStudentRow(
    student: BusStudent,
    status: BoardingStatus,
    syncState: MarkSyncState,
    nextOneTapStatus: BoardingStatus?,
    isBlocked: Boolean,
    isFirstPrimaryAction: Boolean = false,
    onOneTap: () -> Unit,
    onOpenSheet: () -> Unit
) {
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current
    val stackAction = LocalDensity.current.fontScale >= 1.3f
    val statusLabel = boardingStatusLabel(strings, status)
    val pendingDesc = strings.str(R.string.cd_sync_pending)
    val failedDesc = strings.str(R.string.cd_sync_failed)

    val (pillBg, pillFg) = when (status) {
        BoardingStatus.WAITING -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        BoardingStatus.BOARDED -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        BoardingStatus.DROPPED -> transportColors.successContainer to transportColors.onSuccessContainer
        BoardingStatus.ABSENT -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        BoardingStatus.NOT_BOARDED -> transportColors.warningContainer to transportColors.onWarningContainer
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesignRadius.button))
            .clickable(enabled = !isBlocked, role = Role.Button, onClick = onOpenSheet)
            .appTestTag("boarding_student_row_${student.childKey}"),
        color = Color.Transparent,
        shape = RoundedCornerShape(DesignRadius.button),
        border = if (syncState == MarkSyncState.FAILED) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
        } else {
            null
        }
    ) {
        val actionControl: @Composable (Modifier) -> Unit = { btnModifier ->
            val orderedMod = if (isFirstPrimaryAction) {
                btnModifier.semantics { traversalIndex = -1f }
            } else {
                btnModifier
            }
            if (nextOneTapStatus != null) {
                val actionLabel = when (nextOneTapStatus) {
                    BoardingStatus.BOARDED -> strings.str(R.string.boarding_action_board)
                    BoardingStatus.DROPPED -> strings.str(R.string.boarding_action_drop)
                    else -> strings.str(R.string.boarding_action_edit)
                }
                Button(
                    onClick = onOneTap,
                    enabled = !isBlocked,
                    colors = if (nextOneTapStatus == BoardingStatus.DROPPED) {
                        ButtonDefaults.buttonColors(
                            containerColor = transportColors.successContainer,
                            contentColor = transportColors.onSuccessContainer
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                    shape = RoundedCornerShape(DesignRadius.button),
                    modifier = orderedMod
                        .heightIn(min = 48.dp)
                        .appTestTag("boarding_primary_btn_${student.childKey}")
                ) {
                    Text(
                        text = actionLabel,
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                SecondaryButton(
                    text = strings.str(R.string.boarding_action_edit),
                    onClick = onOpenSheet,
                    enabled = !isBlocked,
                    leadingIcon = Icons.Rounded.Edit,
                    modifier = orderedMod.appTestTag("boarding_edit_btn_${student.childKey}")
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Avatar(
                    name = student.childName,
                    photoUrl = student.photoUrl
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = student.childName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val classSection = listOf(student.className, student.section)
                        .filter { it.isNotBlank() }
                        .joinToString("-")
                    val rollPart = student.rollNo?.takeIf { it.isNotBlank() }?.let {
                        strings.str(R.string.roll_no_prefix, it)
                    }
                    val metaLine = listOfNotNull(
                        classSection.takeIf { it.isNotBlank() },
                        rollPart
                    ).joinToString(" · ")
                    if (metaLine.isNotBlank()) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val guardians = student.guardianCount ?: 0
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PeopleOutline,
                            contentDescription = null, // decorative
                            tint = if (guardians > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (guardians > 0) {
                                strings.str(R.string.boarding_guardian_linked_count, guardians)
                            } else if (strings.isHindi) {
                                "माता-पिता ऐप लिंक लंबित"
                            } else {
                                "Parent link pending"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (guardians > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill(
                            text = statusLabel,
                            icon = if (status == BoardingStatus.DROPPED) Icons.Rounded.CheckCircle else Icons.Rounded.DirectionsBus,
                            containerColor = pillBg,
                            contentColor = pillFg,
                            stateDescription = statusLabel,
                            modifier = Modifier.appTestTag("boarding_status_pill_${student.childKey}")
                        )
                        if (syncState == MarkSyncState.PENDING) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = pendingDesc,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        } else if (syncState == MarkSyncState.FAILED) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = failedDesc,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                if (!stackAction) {
                    actionControl(Modifier)
                }
            }
            if (stackAction) {
                actionControl(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SheetActionButton(
    label: String,
    tag: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    SecondaryButton(
        text = label,
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .appTestTag(tag)
    )
}

fun boardingStatusLabel(strings: com.example.ui.LocalizedResources, status: BoardingStatus): String = when (status) {
    BoardingStatus.WAITING -> strings.str(R.string.boarding_status_waiting)
    BoardingStatus.BOARDED -> strings.str(R.string.boarding_status_boarded)
    BoardingStatus.DROPPED -> strings.str(R.string.boarding_status_dropped)
    BoardingStatus.ABSENT -> strings.str(R.string.boarding_status_absent)
    BoardingStatus.NOT_BOARDED -> strings.str(R.string.boarding_status_not_boarded)
}
