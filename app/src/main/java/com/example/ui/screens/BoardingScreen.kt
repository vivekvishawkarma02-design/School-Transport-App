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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BoardingSyncDiagnostics
import com.example.domain.BoardingConflictNotice
import com.example.domain.BoardingCounters
import com.example.domain.BoardingStateMachine
import com.example.domain.BoardingStopSection
import com.example.domain.BoardingUndoToken
import com.example.model.BoardingStatus
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.ChildBusStatusRecord
import com.example.model.MarkSyncState
import com.example.model.RouteShift
import com.example.ui.LocalAppStrings
import com.example.ui.components.BoardingSyncStatusPill
import com.example.ui.components.CenterConfirmDialog
import com.example.ui.components.DemoDataChip
import com.example.ui.components.StatusPill
import com.example.ui.components.StudentAvatar
import com.example.ui.components.TransportBackdrop
import com.example.ui.components.TransportCard
import com.example.ui.components.appTestTag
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
    val conflictNotice: BoardingConflictNotice? = null
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current

    var query by rememberSaveable { mutableStateOf("") }
    var sheetTarget by remember { mutableStateOf<Pair<BusStudent, Int?>?>(null) }
    var confirmStopBulk by remember { mutableStateOf<BusStop?>(null) }
    var confirmSchoolDrop by remember { mutableStateOf(false) }

    val orderedSections = remember(state.sections, state.nearestStopOrder, initialFocusStopOrder, query) {
        val trimmed = query.trim().lowercase()
        val filtered = state.sections.mapNotNull { section ->
            val matchingStudents = if (trimmed.isEmpty()) {
                section.students
            } else {
                section.students.filter { st ->
                    st.childName.lowercase().contains(trimmed) ||
                        st.className.lowercase().contains(trimmed) ||
                        st.section.lowercase().contains(trimmed) ||
                        (st.rollNo?.lowercase()?.contains(trimmed) == true)
                }
            }
            if (trimmed.isNotEmpty() && matchingStudents.isEmpty()) {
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

    TransportBackdrop(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = strings.str(R.string.boarding_screen_title),
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (state.isDemoMode) {
                                DemoDataChip()
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .appTestTag("boarding_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.str(R.string.action_back)
                            )
                        }
                    },
                    actions = {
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
                if (state.activeUndo != null || (state.shift == RouteShift.MORNING && state.counters.boarded > 0 && !state.isBlockedByOtherDriver)) {
                    Surface(
                        color = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (state.activeUndo != null) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.inverseSurface,
                                    tonalElevation = 4.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 600.dp)
                                        .appTestTag("boarding_undo_banner")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (strings.isHindi) state.activeUndo.labelHi else state.activeUndo.labelEn,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.inverseOnSurface,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 2,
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
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.inversePrimary
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = strings.str(R.string.boarding_undo_button),
                                                color = MaterialTheme.colorScheme.inversePrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }

                            if (state.shift == RouteShift.MORNING &&
                                state.counters.boarded > 0 &&
                                !state.isBlockedByOtherDriver
                            ) {
                                Button(
                                    onClick = { confirmSchoolDrop = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 600.dp)
                                        .heightIn(min = 52.dp)
                                        .appTestTag("boarding_school_drop_all_button")
                                ) {
                                    Icon(Icons.Rounded.Home, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = strings.str(
                                            R.string.boarding_bulk_school_drop_button,
                                            state.counters.boarded
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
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
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header Summary + Sync + Search
                item {
                    TransportCard(modifier = Modifier.appTestTag("boarding_summary_card")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = state.busName.ifBlank { strings.str(R.string.boarding_screen_title) },
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            BoardingSyncStatusPill(
                                diagnostics = state.syncDiagnostics,
                                isNetworkOnline = state.isNetworkOnline
                            )
                        }

                        if (state.showShiftToggle) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = state.shift == RouteShift.MORNING,
                                    onClick = { onSelectShift(RouteShift.MORNING) },
                                    label = { Text(strings.str(R.string.shift_morning)) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .appTestTag("boarding_shift_morning")
                                )
                                FilterChip(
                                    selected = state.shift == RouteShift.EVENING,
                                    onClick = { onSelectShift(RouteShift.EVENING) },
                                    label = { Text(strings.str(R.string.shift_evening)) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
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

                        if (state.syncDiagnostics.failedCount > 0 && state.isNetworkOnline) {
                            OutlinedButton(
                                onClick = onRetrySync,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .appTestTag("boarding_retry_sync_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.str(R.string.boarding_retry_sync))
                            }
                        }

                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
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
                            placeholder = { Text(strings.str(R.string.search_students_hint)) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("boarding_search_input")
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
                                    contentDescription = null,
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = transportColors.warningContainer
                                )
                                Text(
                                    text = strings.str(
                                        R.string.boarding_conflict_notice,
                                        c.childName,
                                        c.otherDriverUidTail,
                                        boardingStatusLabel(strings, c.newStatus)
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = onDismissConflict,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(strings.str(R.string.action_close))
                                }
                            }
                        }
                    }
                }

                if (orderedSections.all { it.students.isEmpty() }) {
                    item {
                        TransportCard {
                            Text(
                                text = strings.str(
                                    if (query.isNotBlank()) R.string.no_matching_students
                                    else R.string.boarding_no_students
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(
                        items = orderedSections.filter { it.students.isNotEmpty() },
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
                            onOneTapStudent = { student, nextStatus ->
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
    }

    sheetTarget?.let { (student, stopOrder) ->
        val record = state.records[student.childKey]
        val currentStatus = record?.status ?: BoardingStatus.WAITING
        ModalBottomSheet(
            onDismissRequest = { sheetTarget = null },
            modifier = Modifier.appTestTag("boarding_status_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = student.childName,
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "${strings.str(R.string.boarding_sheet_title)} · ${boardingStatusLabel(strings, currentStatus)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                if (BoardingStateMachine.isValidTransition(currentStatus, BoardingStatus.BOARDED)) {
                    SheetActionButton(
                        label = strings.str(R.string.boarding_mark_boarded),
                        tag = "sheet_action_boarded",
                        enabled = !state.isBlockedByOtherDriver,
                        onClick = {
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
                            onMarkStudent(student, stopOrder, BoardingStatus.NOT_BOARDED)
                            sheetTarget = null
                        }
                    )
                }
            }
        }
    }

    confirmStopBulk?.let { stop ->
        val waitingCount = state.sections
            .firstOrNull { it.stop.order == stop.order }
            ?.students
            ?.count { (state.records[it.childKey]?.status ?: BoardingStatus.WAITING) == BoardingStatus.WAITING }
            ?: 0
        CenterConfirmDialog(
            title = strings.str(R.string.boarding_bulk_stop_confirm_title),
            message = strings.str(R.string.boarding_bulk_stop_confirm_msg, waitingCount, stop.stopName),
            confirmText = strings.str(R.string.action_confirm),
            cancelText = strings.str(R.string.action_cancel),
            onConfirm = {
                confirmStopBulk = null
                onMarkStopAllBoarded(stop)
            },
            onDismiss = { confirmStopBulk = null }
        )
    }

    if (confirmSchoolDrop) {
        CenterConfirmDialog(
            title = strings.str(R.string.boarding_bulk_school_drop_confirm_title),
            message = strings.str(R.string.boarding_bulk_school_drop_confirm_msg, state.counters.boarded),
            confirmText = strings.str(R.string.action_confirm),
            cancelText = strings.str(R.string.action_cancel),
            onConfirm = {
                confirmSchoolDrop = false
                onMarkSchoolDropAll(lastStopOrder)
            },
            onDismiss = { confirmSchoolDrop = false }
        )
    }
}

@Composable
private fun StopBoardingCard(
    section: BoardingStopSection,
    shift: RouteShift,
    isNearest: Boolean,
    waitingCount: Int,
    records: Map<String, ChildBusStatusRecord>,
    isBlocked: Boolean,
    onOneTapStudent: (BusStudent, BoardingStatus) -> Unit,
    onOpenSheet: (BusStudent) -> Unit,
    onBulkMarkStopBoarded: () -> Unit
) {
    val strings = LocalAppStrings.current
    TransportCard(modifier = Modifier.appTestTag("boarding_stop_card_${section.stop.order}")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = section.stop.stopName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (!section.stop.plannedTime.isNullOrBlank()) {
                    Text(
                        text = section.stop.plannedTime,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (isNearest) {
                StatusPill(
                    text = strings.str(R.string.trip_nearest_stop_badge),
                    icon = Icons.Rounded.GpsFixed,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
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
                Icon(Icons.Rounded.DoneAll, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = strings.str(R.string.boarding_bulk_stop_button, waitingCount),
                    maxLines = 1,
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
    onOneTap: () -> Unit,
    onOpenSheet: () -> Unit
) {
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current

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
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = !isBlocked, onClick = onOpenSheet)
            .appTestTag("boarding_student_row_${student.childKey}"),
        color = Color.Transparent,
        shape = RoundedCornerShape(14.dp),
        border = if (syncState == MarkSyncState.FAILED) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
        } else {
            null
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StudentAvatar(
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val classLine = listOf(student.className, student.section)
                    .filter { it.isNotBlank() }
                    .joinToString("-")
                if (classLine.isNotBlank()) {
                    Text(
                        text = classLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusPill(
                        text = boardingStatusLabel(strings, status),
                        icon = if (status == BoardingStatus.DROPPED) Icons.Rounded.CheckCircle else Icons.Rounded.DirectionsBus,
                        containerColor = pillBg,
                        contentColor = pillFg,
                        modifier = Modifier.appTestTag("boarding_status_pill_${student.childKey}")
                    )
                    if (syncState == MarkSyncState.PENDING) {
                        Text(
                            text = "⏳",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (syncState == MarkSyncState.FAILED) {
                        Text(
                            text = "!",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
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
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .appTestTag("boarding_primary_btn_${student.childKey}")
                ) {
                    Text(
                        text = actionLabel,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            } else {
                OutlinedButton(
                    onClick = onOpenSheet,
                    enabled = !isBlocked,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .appTestTag("boarding_edit_btn_${student.childKey}")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.str(R.string.boarding_action_edit),
                        maxLines = 1,
                        softWrap = false
                    )
                }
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
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .appTestTag(tag)
    ) {
        Text(label)
    }
}

fun boardingStatusLabel(strings: com.example.ui.LocalizedResources, status: BoardingStatus): String = when (status) {
    BoardingStatus.WAITING -> strings.str(R.string.boarding_status_waiting)
    BoardingStatus.BOARDED -> strings.str(R.string.boarding_status_boarded)
    BoardingStatus.DROPPED -> strings.str(R.string.boarding_status_dropped)
    BoardingStatus.ABSENT -> strings.str(R.string.boarding_status_absent)
    BoardingStatus.NOT_BOARDED -> strings.str(R.string.boarding_status_not_boarded)
}
