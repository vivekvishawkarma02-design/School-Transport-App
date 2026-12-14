package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BusStudent
import com.example.model.BusSummary
import com.example.model.RouteShift
import com.example.ui.LocalAppStrings
import com.example.ui.components.DemoDataChip
import com.example.ui.components.TransportCard
import com.example.ui.components.appTestTag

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

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .appTestTag("all_students_screen"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = if (hasAdBannerBelow) 184.dp else 112.dp
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.str(R.string.all_students_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isDemoSource) {
                    Spacer(modifier = Modifier.width(8.dp))
                    DemoDataChip()
                }
            }
        }

        if (selectedBus == null) {
            item {
                TransportCard {
                    if (!hasActiveOrgMembership) {
                        Text(
                            text = strings.str(R.string.home_join_school_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = strings.str(R.string.home_join_school_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onNavigateJoinOrg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .appTestTag("students_join_school_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.str(R.string.home_join_school_button))
                        }
                    } else {
                        Text(
                            text = strings.str(R.string.no_bus_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = strings.str(R.string.no_bus_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onNavigateAddBus,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.str(R.string.add_bus_button))
                        }
                    }
                }
            }
            return@LazyColumn
        }

        item {
            TransportCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedBus.busName.ifBlank { selectedBus.busNumber },
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = strings.str(R.string.students_count_label, allEntries.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                        .appTestTag("all_students_search_input")
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                TransportCard {
                    Text(
                        text = strings.str(R.string.no_matching_students),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
