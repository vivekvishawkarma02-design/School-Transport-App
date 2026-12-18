package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BusStudent
import com.example.model.BusSummary
import com.example.model.RouteShift
import com.example.ui.LocalAppStrings
import com.example.ui.components.RosterTruncatedInfoRow
import com.example.ui.components.appTestTag
import com.example.ui.design.AppTopBar
import com.example.ui.design.DesignSpacing
import com.example.ui.design.EmptyState
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.OfflineBanner
import com.example.ui.design.ScreenScaffold

private data class StudentWithStopInfo(
    val student: BusStudent,
    val stopInfo: String
)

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
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var query by rememberSaveable { mutableStateOf("") }

    val allEntries = remember(selectedBus, strings.isHindi) {
        if (selectedBus == null) {
            emptyList()
        } else {
            val grouped = LinkedHashMap<String, Pair<BusStudent, MutableList<String>>>()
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
                            grouped[student.childKey] = student to mutableListOf(label)
                        } else {
                            if (label !in existing.second) {
                                existing.second += label
                            }
                        }
                    }
                }
            }
            grouped.values.map { (student, stops) ->
                StudentWithStopInfo(
                    student = student,
                    stopInfo = stops.joinToString(" | ")
                )
            }.sortedBy { it.student.childName.lowercase() }
        }
    }

    val filtered = remember(allEntries, query) {
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) allEntries
        else allEntries.filter { entry ->
            entry.student.childName.lowercase().contains(trimmed) ||
                entry.student.className.lowercase().contains(trimmed) ||
                entry.student.section.lowercase().contains(trimmed) ||
                (entry.student.rollNo?.lowercase()?.contains(trimmed) == true) ||
                entry.stopInfo.lowercase().contains(trimmed)
        }
    }

    ScreenScaffold(
        modifier = modifier,
        useBackdrop = false,
        topBar = {
            AppTopBar(
                title = strings.str(R.string.all_students_title),
                showDemoChip = isDemoSource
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

            if (selectedBus == null) {
                item {
                    if (!hasActiveOrgMembership) {
                        EmptyState(
                            icon = Icons.Rounded.Apartment,
                            title = strings.str(R.string.home_join_school_title),
                            message = strings.str(R.string.home_join_school_subtitle),
                            actionLabel = strings.str(R.string.home_join_school_button),
                            onAction = onNavigateJoinOrg,
                            actionTestTag = "students_join_school_button"
                        )
                    } else {
                        EmptyState(
                            icon = Icons.Rounded.DirectionsBus,
                            title = strings.str(R.string.no_bus_title),
                            message = strings.str(R.string.no_bus_subtitle),
                            actionLabel = strings.str(R.string.add_bus_button),
                            onAction = onNavigateAddBus
                        )
                    }
                }
                return@LazyColumn
            }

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
                                modifier = Modifier.semantics { heading() }
                            )
                            Text(
                                text = strings.str(R.string.students_count_label, allEntries.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                        modifier = Modifier.appTestTag("all_students_search_input")
                    )
                }
            }

            if (showTruncatedNotice) {
                item {
                    RosterTruncatedInfoRow(
                        modifier = Modifier.appTestTag("all_students_truncated_info")
                    )
                }
            }

            if (filtered.isEmpty()) {
                item {
                    if (query.isNotBlank()) {
                        EmptyState(
                            icon = Icons.Rounded.Search,
                            title = strings.str(R.string.all_students_empty_search_title),
                            message = strings.str(R.string.no_matching_students),
                            actionLabel = strings.str(R.string.action_clear),
                            onAction = { query = "" }
                        )
                    } else {
                        EmptyState(
                            icon = Icons.Rounded.Groups,
                            title = strings.str(R.string.all_students_title),
                            message = strings.str(R.string.all_students_empty_bus),
                            actionLabel = if (onRetrySync != null) strings.str(R.string.action_retry) else null,
                            onAction = onRetrySync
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
