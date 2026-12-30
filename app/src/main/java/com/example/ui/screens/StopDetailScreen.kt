package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PeopleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BusLiveRepository
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.ui.LocalAppStrings
import com.example.ui.components.appTestTag
import com.example.ui.design.AppTopBar
import com.example.ui.design.Avatar
import com.example.ui.design.DesignSpacing
import com.example.ui.design.EmptyState
import com.example.ui.design.FloatingActionBar
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.LocalFeedbackController
import com.example.ui.design.PrimaryButton
import com.example.ui.design.ScreenScaffold
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import kotlinx.coroutines.launch
import com.example.ui.i18n.transportUiStr
import com.example.ui.i18n.transportUiFmt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StopDetailScreen(
    stop: BusStop?,
    routeName: String,
    onBack: () -> Unit,
    onOpenBoardingAtStop: (() -> Unit)? = null,
    isDemoMode: Boolean = false,
    orgId: String = "",
    busName: String = "",
    driverName: String = "Driver",
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val feedback = LocalFeedbackController.current
    val coroutineScope = rememberCoroutineScope()
    val strings = LocalAppStrings.current
    var query by rememberSaveable { mutableStateOf("") }
    var isSendingDelay by remember { mutableStateOf(false) }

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

    ScreenScaffold(
        modifier = modifier,
        topBar = {
            AppTopBar(
                title = stop?.stopName ?: strings.str(R.string.stop_detail_title),
                subtitle = routeName.takeIf { it.isNotBlank() },
                onBack = onBack,
                backTestTag = "stop_detail_back_button",
                showDemoChip = isDemoMode
            )
        },
        bottomBar = {
            if (onOpenBoardingAtStop != null) {
                FloatingActionBar {
                    PrimaryButton(
                        text = strings.str(R.string.stop_detail_open_boarding),
                        onClick = onOpenBoardingAtStop,
                        leadingIcon = Icons.AutoMirrored.Rounded.FactCheck,
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("stop_detail_open_boarding_button")
                    )
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .appTestTag("stop_detail_screen"),
            contentPadding = PaddingValues(
                start = DesignSpacing.screenMargin,
                end = DesignSpacing.screenMargin,
                top = DesignSpacing.sm,
                bottom = if (onOpenBoardingAtStop != null) 120.dp else 32.dp
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
        ) {
            item {
                InfoCard {
                    if (stop != null) {
                        val timePart = stop.plannedTime?.let { " · $it" }.orEmpty()
                        val linkedCount = remember(stop.students) {
                            stop.students.count { (it.guardianCount ?: 0) > 0 }
                        }
                        Text(
                            text = "#${stop.order}$timePart · ${
                                strings.str(R.string.students_count_label, stop.students.size)
                            }",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (stop.students.isNotEmpty()) {
                            StatusChip(
                                text = transportUiFmt(strings.isHindi, "अभिभावक जुड़े: {0}/{1}", "Parent Linked: {0}/{1}", linkedCount, stop.students.size),
                                icon = Icons.Rounded.PeopleOutline,
                                tone = if (linkedCount == stop.students.size) StatusTone.SUCCESS else StatusTone.WARNING,
                                modifier = Modifier.appTestTag("stop_linked_ratio_chip")
                            )
                        }
                    }
                    val totalAtStop = stop?.students?.size ?: 0
                    if (stop != null && stop.students.isNotEmpty()) {
                        FormField(
                            value = query,
                            onValueChange = { query = it },
                            label = strings.str(R.string.search_students_hint),
                            supportingText = if (query.isNotBlank() && totalAtStop > 0) {
                                strings.str(R.string.students_showing_count_fmt, filteredStudents.size, totalAtStop)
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
                            modifier = Modifier.appTestTag("stop_student_search_input")
                        )
                    }
                }
            }

            if (stop == null || stop.students.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Groups,
                        title = strings.str(R.string.stop_detail_title),
                        message = strings.str(R.string.no_students_at_stop)
                    )
                }
            } else if (filteredStudents.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Search,
                        title = strings.str(R.string.all_students_empty_search_title),
                        message = strings.str(R.string.no_matching_students),
                        actionLabel = strings.str(R.string.action_clear),
                        onAction = { query = "" }
                    )
                }
            } else {
                items(
                    items = filteredStudents,
                    key = { "${it.childKey}_${it.childName}" }
                ) { student ->
                    StudentReadOnlyCard(student = student)
                }
            }

            if (stop != null) {
                item(key = "stop_gps_and_dispatch") {
                    InfoCard {
                        StatusChip(
                            text = if (stop.hasCoordinates) {
                                transportUiStr(strings.isHindi, "GPS निर्देशांक उपलब्ध", "GPS Mapped")
                            } else {
                                transportUiStr(strings.isHindi, "GPS पिन लंबित", "GPS Pin Pending")
                            },
                            tone = if (stop.hasCoordinates) StatusTone.SUCCESS else StatusTone.WARNING,
                            icon = Icons.Rounded.LocationOn,
                            modifier = Modifier.appTestTag("stop_gps_status_chip")
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                        ) {
                            SecondaryButton(
                                text = transportUiStr(strings.isHindi, "मैप में खोलें", "Open in Maps"),
                                leadingIcon = Icons.Rounded.LocationOn,
                                onClick = {
                                    val geoUri = if (stop.hasCoordinates) {
                                        val label = Uri.encode(stop.stopName.ifBlank { "Stop #${stop.order}" })
                                        Uri.parse("geo:${stop.lat},${stop.lng}?q=${stop.lat},${stop.lng}($label)")
                                    } else {
                                        Uri.parse("geo:0,0?q=${Uri.encode(stop.stopName.ifBlank { routeName })}")
                                    }
                                    val opened = runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, geoUri))
                                        true
                                    }.getOrElse { false }
                                    if (!opened) {
                                        feedback?.showError(
                                            transportUiStr(strings.isHindi, "डिवाइस पर मैप्स ऐप उपलब्ध नहीं है।", "No maps application available on device.")
                                        )
                                    }
                                },
                                modifier = Modifier.appTestTag("stop_open_maps_button")
                            )
                            SecondaryButton(
                                text = if (strings.isHindi) {
                                    if (isSendingDelay) "भेजा जा रहा है…" else "स्टॉप देरी सूचित करें"
                                } else {
                                    if (isSendingDelay) "Sending…" else "Notify Stop Delay"
                                },
                                leadingIcon = Icons.Rounded.WarningAmber,
                                enabled = !isSendingDelay,
                                onClick = {
                                    if (isDemoMode || orgId.isBlank()) {
                                        feedback?.showSuccess(
                                            transportUiStr(strings.isHindi, "स्टॉप देरी सूचना तैयार (डेमो पूर्वावलोकन)।", "Stop delay alert prepared (demo preview)."),
                                            isCritical = true
                                        )
                                    } else {
                                        isSendingDelay = true
                                        coroutineScope.launch {
                                            val routeTag = busName.ifBlank { routeName.ifBlank { "Route" } }
                                            val stopLabel = stop.stopName.ifBlank { routeName }
                                            val msg = transportUiFmt(strings.isHindi, "स्टॉप #{0} ({1}): ट्रैफिक के कारण बस लगभग 10 मिनट विलंब से चल रही है।", "Stop #{0} ({1}): Bus holding ~10 mins due to traffic.", stop.order, stopLabel)
                                            val res = BusLiveRepository.publishDispatchMessage(
                                                orgId = orgId,
                                                routeTag = routeTag,
                                                driverName = driverName.ifBlank { "Driver" },
                                                message = msg,
                                                context = context
                                            )
                                            isSendingDelay = false
                                            if (res.isSuccess) {
                                                feedback?.showSuccess(
                                                    transportUiStr(strings.isHindi, "देरी सूचना स्कूल डेस्क को भेज दी गई।", "Stop delay notice sent to school office."),
                                                    isCritical = true
                                                )
                                            } else {
                                                feedback?.showError(
                                                    transportUiStr(strings.isHindi, "सूचना भेजने में त्रुटि।", "Could not send stop delay notice.")
                                                )
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.appTestTag("stop_notify_delay_button")
                            )
                        }
                    }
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

@Composable
fun StudentReadOnlyCard(
    student: BusStudent,
    subtitleExtra: String? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    InfoCard(
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .appTestTag("student_card_${student.childKey}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.md)
        ) {
            Avatar(
                name = student.childName,
                photoUrl = student.photoUrl
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = student.childName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!subtitleExtra.isNullOrBlank()) {
                    Text(
                        text = subtitleExtra,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val guardians = student.guardianCount ?: 0
                if (guardians > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PeopleOutline,
                            contentDescription = null, // decorative
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = strings.str(R.string.boarding_guardian_linked_count, guardians),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Text(
                        text = transportUiStr(strings.isHindi, "माता-पिता ऐप लिंक उपलब्ध नहीं", "Parent app link pending"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
