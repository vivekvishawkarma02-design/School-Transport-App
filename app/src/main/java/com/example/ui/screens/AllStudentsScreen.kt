package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.LinkErrorCode
import com.example.model.BusStudent
import com.example.model.BusSummary
import com.example.model.RouteShift
import com.example.ui.LocalAppStrings
import com.example.ui.components.LocalReportProblemOpener
import com.example.ui.components.RosterTruncatedInfoRow
import com.example.ui.components.appTestTag
import com.example.ui.design.AppTopBar
import com.example.ui.design.DesignSpacing
import com.example.ui.design.EmptyReason
import com.example.ui.design.EmptyState
import com.example.ui.design.ErrorState
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.LoadingSkeletonGroup
import com.example.ui.design.OfflineBanner
import com.example.ui.design.ScreenScaffold
import com.example.ui.design.ScreenState
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.mapAllStudentsState
import com.example.ui.i18n.transportUiStr
import com.example.ui.i18n.transportUiFmt

private data class StudentWithStopInfo(
    val student: BusStudent,
    val stopInfo: String,
    val shifts: Set<RouteShift>
)

@OptIn(ExperimentalLayoutApi::class)

@Composable
fun AllStudentsScreen(
    selectedBus: BusSummary?,
    isDemoSource: Boolean,
    onNavigateAddBus: () -> Unit,
    hasActiveOrgMembership: Boolean = true,
    onNavigateJoinOrg: () -> Unit = {},
    hasAdBannerBelow: Boolean = false,
    isNetworkOnline: Boolean = true,
    onRetrySync: (() -> Unit)? = null,
    showTruncatedNotice: Boolean = false,
    isLoading: Boolean = false,
    errorCode: String? = null,
    isPausedForAccess: Boolean = false,
    failureCode: LinkErrorCode? = null,
    pendingOrgName: String? = null,
    onOpenWaitingStatus: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val reportOpener = LocalReportProblemOpener.current
    var query by rememberSaveable { mutableStateOf("") }
    var selectedShiftFilter by rememberSaveable(selectedBus?.busKey) { mutableStateOf("ALL") }
    var onlyLinkPending by rememberSaveable(selectedBus?.busKey) { mutableStateOf(false) }

    val allEntries = remember(selectedBus, strings.isHindi) {
        if (selectedBus == null) {
            emptyList()
        } else {
            val grouped = LinkedHashMap<String, Triple<BusStudent, MutableList<String>, MutableSet<RouteShift>>>()
            selectedBus.routes.forEach { route ->
                val shiftLabel = when (route.shift) {
                    RouteShift.MORNING -> strings.str(R.string.shift_morning)
                    RouteShift.EVENING -> strings.str(R.string.shift_evening)
                    RouteShift.BOTH -> strings.str(R.string.shift_both)
                }
                route.stops.forEach { stop ->
                    val label = "$shiftLabel · ${stop.stopName}"
                    stop.students.forEach { student ->
                        val existing = grouped[student.childKey]
                        if (existing == null) {
                            grouped[student.childKey] = Triple(
                                student,
                                mutableListOf(label),
                                mutableSetOf(route.shift)
                            )
                        } else {
                            if (label !in existing.second) {
                                existing.second += label
                            }
                            existing.third += route.shift
                        }
                    }
                }
            }
            grouped.values.map { (student, stops, shifts) ->
                StudentWithStopInfo(
                    student = student,
                    stopInfo = stops.joinToString(" | "),
                    shifts = shifts
                )
            }.sortedBy { it.student.childName.lowercase() }
        }
    }

    val hasMultipleShifts = remember(allEntries) {
        val hasMorning = allEntries.any { RouteShift.MORNING in it.shifts || RouteShift.BOTH in it.shifts }
        val hasEvening = allEntries.any { RouteShift.EVENING in it.shifts || RouteShift.BOTH in it.shifts }
        hasMorning && hasEvening
    }

    val filtered = remember(allEntries, query, selectedShiftFilter, onlyLinkPending, hasMultipleShifts) {
        val shiftFiltered = if (!hasMultipleShifts || selectedShiftFilter == "ALL") {
            allEntries
        } else {
            val targetShift = if (selectedShiftFilter == "EVENING") RouteShift.EVENING else RouteShift.MORNING
            allEntries.filter { targetShift in it.shifts || RouteShift.BOTH in it.shifts }
        }
        val linkFiltered = if (onlyLinkPending) {
            shiftFiltered.filter { (it.student.guardianCount ?: 0) == 0 }
        } else {
            shiftFiltered
        }
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) linkFiltered
        else linkFiltered.filter { entry ->
            entry.student.childName.lowercase().contains(trimmed) ||
                entry.student.className.lowercase().contains(trimmed) ||
                entry.student.section.lowercase().contains(trimmed) ||
                (entry.student.rollNo?.lowercase()?.contains(trimmed) == true) ||
                entry.stopInfo.lowercase().contains(trimmed)
        }
    }

    val screenState = mapAllStudentsState(
        selectedBus = selectedBus,
        totalStudentCount = allEntries.size,
        filteredStudentCount = filtered.size,
        query = query,
        isLoading = isLoading,
        hasActiveOrgMembership = hasActiveOrgMembership,
        pendingOrgName = pendingOrgName,
        isNetworkOnline = isNetworkOnline,
        isDemoSource = isDemoSource,
        errorCode = errorCode,
        isPausedForAccess = isPausedForAccess,
        failureCode = failureCode,
        hasActiveFilter = query.isNotBlank() || onlyLinkPending || (hasMultipleShifts && selectedShiftFilter != "ALL")
    )

    val shareRosterContext = LocalContext.current
    val linkedGuardiansCount = remember(allEntries) {
        allEntries.count { (it.student.guardianCount ?: 0) > 0 }
    }
    val pendingGuardiansCount = (allEntries.size - linkedGuardiansCount).coerceAtLeast(0)

    ScreenScaffold(
        modifier = modifier,
        useBackdrop = false,
        topBar = {
            AppTopBar(
                title = strings.str(R.string.all_students_title),
                showDemoChip = isDemoSource,
                actions = {
                    if (selectedBus != null && allEntries.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                val sourceList = if (filtered.isNotEmpty()) filtered else allEntries
                                val rosterText = buildString {
                                    val titleLabel = transportUiStr(strings.isHindi, "बस छात्र सूची", "Bus Student Roster")
                                    appendLine("${selectedBus.busName.ifBlank { selectedBus.busNumber }} — $titleLabel (${sourceList.size}/${allEntries.size})")
                                    appendLine(
                                        transportUiFmt(strings.isHindi, "अभिभावक ऐप लिंक: {0} | लंबित: {1}", "Parent App Linked: {0} | Pending Link: {1}", linkedGuardiansCount, pendingGuardiansCount)
                                    )
                                    appendLine("---")
                                    sourceList.take(120).forEachIndexed { idx, entry ->
                                        val st = entry.student
                                        val linkTag = if ((st.guardianCount ?: 0) > 0) {
                                            transportUiStr(strings.isHindi, "लिंक", "Linked")
                                        } else {
                                            transportUiStr(strings.isHindi, "लंबित", "Pending")
                                        }
                                        appendLine("${idx + 1}. ${st.childName} (${st.className}-${st.section}) · ${entry.stopInfo} [$linkTag]")
                                    }
                                }
                                runCatching {
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Bus Roster - ${selectedBus.busName}")
                                        putExtra(Intent.EXTRA_TEXT, rosterText)
                                    }
                                    shareRosterContext.startActivity(Intent.createChooser(sendIntent, null))
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .appTestTag("all_students_share_roster_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = transportUiStr(strings.isHindi, "सूची शेयर करें", "Share Roster")
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .appTestTag("all_students_screen"),
            contentPadding = PaddingValues(
                start = DesignSpacing.screenMargin,
                end = DesignSpacing.screenMargin,
                top = DesignSpacing.sm,
                bottom = if (hasAdBannerBelow) 184.dp else 112.dp
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
        ) {
            if (!isNetworkOnline && !isDemoSource) {
                item {
                    OfflineBanner(
                        isVisible = true,
                        onRetry = onRetrySync,
                        modifier = Modifier.appTestTag("all_students_offline_banner")
                    )
                }
            }

            when (screenState) {
                ScreenState.Loading -> {
                    item {
                        LoadingSkeletonGroup(
                            modifier = Modifier.appTestTag("all_students_loading_skeleton")
                        )
                    }
                    return@LazyColumn
                }
                is ScreenState.PermissionDenied -> {
                    item {
                        ErrorState(
                            title = strings.str(R.string.error_permission_title),
                            message = strings.str(R.string.all_students_permission_denied_message),
                            technicalCode = screenState.shortCode,
                            onRetry = onRetrySync,
                            retryTestTag = if (onRetrySync != null) "all_students_permission_retry_button" else null,
                            onReportProblem = reportOpener,
                            reportProblemTestTag = "all_students_permission_report_button",
                            modifier = Modifier.appTestTag("all_students_permission_error_card")
                        )
                    }
                    return@LazyColumn
                }
                is ScreenState.Error,
                ScreenState.Offline(cached = false) -> {
                    item {
                        ErrorState(
                            title = strings.str(R.string.error_load_generic_title),
                            message = strings.str(R.string.error_load_generic_message),
                            technicalCode = (screenState as? ScreenState.Error)?.shortCode,
                            onRetry = onRetrySync,
                            retryTestTag = if (onRetrySync != null) "all_students_error_retry_button" else null,
                            onReportProblem = reportOpener,
                            reportProblemTestTag = "all_students_error_report_button",
                            modifier = Modifier.appTestTag("all_students_error_card")
                        )
                    }
                    return@LazyColumn
                }
                is ScreenState.WaitingApproval -> {
                    item {
                        val orgLabel = screenState.orgName.orEmpty()
                        EmptyState(
                            icon = Icons.Rounded.Schedule,
                            title = if (orgLabel.isNotBlank()) {
                                strings.str(R.string.home_pending_school_title, orgLabel)
                            } else {
                                strings.str(R.string.boarding_waiting_approval_title)
                            },
                            message = strings.str(R.string.home_pending_school_subtitle),
                            actionLabel = strings.str(R.string.home_view_approval_button),
                            onAction = onOpenWaitingStatus ?: onNavigateJoinOrg,
                            actionTestTag = "students_waiting_approval_button",
                            modifier = Modifier.appTestTag("all_students_waiting_card")
                        )
                    }
                    return@LazyColumn
                }
                ScreenState.Empty(EmptyReason.NO_SCHOOL_JOINED) -> {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.Apartment,
                            title = strings.str(R.string.home_join_school_title),
                            message = strings.str(R.string.home_join_school_subtitle),
                            actionLabel = strings.str(R.string.home_join_school_button),
                            onAction = onNavigateJoinOrg,
                            actionTestTag = "students_join_school_button"
                        )
                    }
                    return@LazyColumn
                }
                ScreenState.Empty(EmptyReason.NO_BUS_LINKED) -> {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.DirectionsBus,
                            title = strings.str(R.string.no_bus_title),
                            message = strings.str(R.string.no_bus_subtitle),
                            actionLabel = strings.str(R.string.add_bus_button),
                            onAction = onNavigateAddBus,
                            actionTestTag = "students_add_bus_button",
                            modifier = Modifier.appTestTag("all_students_no_bus_card")
                        )
                    }
                    return@LazyColumn
                }
                else -> Unit
            }

            if (selectedBus == null) return@LazyColumn

            item {
                InfoCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null, // decorative
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedBus.busName.ifBlank { selectedBus.busNumber },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { heading() }
                            )
                            Text(
                                text = strings.str(R.string.students_count_label, allEntries.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (allEntries.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                        ) {
                            StatusChip(
                                text = transportUiFmt(strings.isHindi, "अभिभावक जुड़े: {0}", "Parent Linked: {0}", linkedGuardiansCount),
                                tone = StatusTone.SUCCESS,
                                modifier = Modifier.appTestTag("all_students_linked_count_chip")
                            )
                            StatusChip(
                                text = transportUiFmt(strings.isHindi, "लिंक लंबित: {0}", "Link Pending: {0}", pendingGuardiansCount),
                                tone = if (pendingGuardiansCount == 0) StatusTone.NEUTRAL else StatusTone.WARNING,
                                modifier = Modifier.appTestTag("all_students_pending_count_chip")
                            )
                        }
                    }
                    val isFiltered = query.isNotBlank() || onlyLinkPending || (hasMultipleShifts && selectedShiftFilter != "ALL")
                    FormField(
                        value = query,
                        onValueChange = { query = it },
                        label = strings.str(R.string.search_students_hint),
                        supportingText = if (isFiltered && allEntries.isNotEmpty()) {
                            strings.str(R.string.students_showing_count_fmt, filtered.size, allEntries.size)
                        } else null,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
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
                        modifier = Modifier.appTestTag("all_students_search_input")
                    )

                    if (hasMultipleShifts || allEntries.any { (it.student.guardianCount ?: 0) == 0 }) {
                        val selState = strings.str(R.string.a11y_state_selected)
                        val notSelState = strings.str(R.string.a11y_state_not_selected)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                        ) {
                            if (hasMultipleShifts) {
                                listOf(
                                    Triple("ALL", strings.str(R.string.filter_all), "all_students_filter_all"),
                                    Triple("MORNING", strings.str(R.string.shift_morning), "all_students_filter_morning"),
                                    Triple("EVENING", strings.str(R.string.shift_evening), "all_students_filter_evening")
                                ).forEach { (key, label, tag) ->
                                    val isSelected = selectedShiftFilter == key
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { selectedShiftFilter = key },
                                        label = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .semantics { stateDescription = if (isSelected) selState else notSelState }
                                            .appTestTag(tag)
                                    )
                                }
                            }
                            FilterChip(
                                selected = onlyLinkPending,
                                onClick = { onlyLinkPending = !onlyLinkPending },
                                label = {
                                    Text(
                                        text = transportUiStr(strings.isHindi, "लिंक लंबित", "Link Pending"),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .semantics { stateDescription = if (onlyLinkPending) selState else notSelState }
                                    .appTestTag("all_students_filter_link_pending")
                            )
                        }
                    }
                }
            }

            if (showTruncatedNotice) {
                item {
                    RosterTruncatedInfoRow(
                        modifier = Modifier.appTestTag("all_students_truncated_info")
                    )
                }
            }

            if (screenState is ScreenState.Empty) {
                item {
                    if (screenState.reason == EmptyReason.NO_SEARCH_MATCH) {
                        EmptyState(
                            icon = Icons.Rounded.Search,
                            title = strings.str(R.string.all_students_empty_search_title),
                            message = strings.str(R.string.no_matching_students),
                            actionLabel = strings.str(R.string.action_clear),
                            onAction = {
                                query = ""
                                selectedShiftFilter = "ALL"
                                onlyLinkPending = false
                            },
                            actionTestTag = "all_students_clear_search_button",
                            modifier = Modifier.appTestTag("all_students_empty_search_card")
                        )
                    } else {
                        EmptyState(
                            icon = Icons.Rounded.Groups,
                            title = strings.str(R.string.all_students_empty_title),
                            message = strings.str(R.string.all_students_empty_bus),
                            actionLabel = if (onRetrySync != null) strings.str(R.string.action_retry) else null,
                            onAction = onRetrySync,
                            actionTestTag = "all_students_empty_retry_button",
                            modifier = Modifier.appTestTag("all_students_empty_card")
                        )
                    }
                }
            } else {
                items(
                    items = filtered,
                    key = { it.student.childKey }
                ) { item ->
                    StudentReadOnlyCard(
                        student = item.student,
                        subtitleExtra = item.stopInfo
                    )
                }
            }

            item {
                Text(
                    text = strings.str(R.string.privacy_notice_students),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = DesignSpacing.sm, vertical = DesignSpacing.xs)
                )
            }
        }
    }
}
