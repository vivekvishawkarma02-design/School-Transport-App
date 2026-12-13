package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.ui.LocalAppStrings
import com.example.ui.components.StudentAvatar
import com.example.ui.components.TransportBackdrop
import com.example.ui.components.TransportCard
import com.example.ui.components.appTestTag

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StopDetailScreen(
    stop: BusStop?,
    routeName: String,
    onBack: () -> Unit,
    onOpenBoardingAtStop: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val strings = LocalAppStrings.current
    var query by rememberSaveable { mutableStateOf("") }

    val filteredStudents = remember(stop, query) {
        val list = stop?.students.orEmpty()
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) list
        else list.filter { student ->
            student.childName.lowercase().contains(trimmed) ||
                student.className.lowercase().contains(trimmed) ||
                student.section.lowercase().contains(trimmed) ||
                (student.rollNo?.lowercase()?.contains(trimmed) == true)
        }
    }

    TransportBackdrop(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Text(
                            text = stop?.stopName ?: strings.str(R.string.stop_detail_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .appTestTag("stop_detail_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.str(R.string.action_back)
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .appTestTag("stop_detail_screen"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    TransportCard {
                        if (routeName.isNotBlank()) {
                            Text(
                                text = routeName,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (stop != null) {
                            val timePart = stop.plannedTime?.let { " · $it" }.orEmpty()
                            Text(
                                text = "#${stop.order}$timePart · ${
                                    strings.str(R.string.students_count_label, stop.students.size)
                                }",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                                .appTestTag("stop_student_search_input")
                        )
                        if (onOpenBoardingAtStop != null) {
                            Button(
                                onClick = onOpenBoardingAtStop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .appTestTag("stop_detail_open_boarding_button")
                            ) {
                                Icon(Icons.Rounded.FactCheck, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.str(R.string.stop_detail_open_boarding))
                            }
                        }
                    }
                }

                if (stop == null || stop.students.isEmpty()) {
                    item {
                        TransportCard {
                            Text(
                                text = strings.str(R.string.no_students_at_stop),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (filteredStudents.isEmpty()) {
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
                        items = filteredStudents,
                        key = { "${it.childKey}_${it.childName}" }
                    ) { student ->
                        StudentReadOnlyCard(student = student)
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
    }
}

@Composable
fun StudentReadOnlyCard(
    student: BusStudent,
    subtitleExtra: String? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    TransportCard(modifier = modifier.appTestTag("student_card_${student.childKey}")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StudentAvatar(
                name = student.childName,
                photoUrl = student.photoUrl
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = student.childName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val classSection = listOf(student.className, student.section)
                    .filter { it.isNotBlank() }
                    .joinToString(" - ")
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
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!subtitleExtra.isNullOrBlank()) {
                    Text(
                        text = subtitleExtra,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
