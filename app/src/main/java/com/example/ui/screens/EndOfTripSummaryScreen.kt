package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.IstDateClassifier
import com.example.model.BusStop
import com.example.model.BusTripSummary
import com.example.model.RouteShift
import com.example.model.TripEndedBy
import com.example.ui.LocalAppStrings
import com.example.ui.components.RouteMapCanvasCard
import com.example.ui.components.appTestTag
import com.example.ui.design.AppTopBar
import com.example.ui.design.DesignMotion
import com.example.ui.design.DesignSpacing
import com.example.ui.design.FloatingActionBar
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.ScreenScaffold
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatCard
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.theme.LocalMotionPolicy
import com.example.ui.theme.LocalTransportColors

import com.example.data.PendingEndWrite
import com.example.ui.components.PermanentEndSyncErrorCard

@Composable
fun EndOfTripSummaryScreen(
    summary: BusTripSummary,
    busName: String,
    routeStops: List<BusStop>,
    onDone: () -> Unit,
    isDemoMode: Boolean = false,
    permanentEndSyncFailure: PendingEndWrite? = null,
    isRetryingEndSync: Boolean = false,
    onRetryPermanentEndSync: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDone)

    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current
    val motion = LocalMotionPolicy.current
    val stackStats = LocalDensity.current.fontScale >= 1.4f
    val stopNamesByOrder = remember(routeStops) { routeStops.associate { it.order to it.stopName } }
    var showVehicleLogSheet by remember { mutableStateOf(false) }
    var sweepState by remember(summary.busKey, summary.date) {
        mutableStateOf(
            com.example.ui.design.UiPreferencesStore.getPostTripSweep(context, summary.busKey, summary.date)
        )
    }

    val checkScale = remember(summary.tripId) {
        Animatable(if (motion.reduceMotion) 1f else 0.7f)
    }
    LaunchedEffect(summary.tripId, motion.reduceMotion) {
        if (!motion.reduceMotion) {
            checkScale.animateTo(1f, animationSpec = tween(durationMillis = DesignMotion.SUCCESS_CHECK_MS))
        } else {
            checkScale.snapTo(1f)
        }
    }

    ScreenScaffold(
        modifier = modifier,
        topBar = {
            AppTopBar(
                title = strings.str(R.string.trip_summary_title),
                showDemoChip = isDemoMode
            )
        },
        bottomBar = {
            FloatingActionBar {
                PrimaryButton(
                    text = strings.str(R.string.trip_summary_done_button),
                    onClick = onDone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("trip_summary_done_button")
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .appTestTag("end_of_trip_summary_screen"),
            contentPadding = PaddingValues(
                start = DesignSpacing.screenMargin,
                end = DesignSpacing.screenMargin,
                top = DesignSpacing.sm,
                bottom = 120.dp
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
        ) {
            if (permanentEndSyncFailure != null) {
                item {
                    PermanentEndSyncErrorCard(
                        pending = permanentEndSyncFailure,
                        isRetrying = isRetryingEndSync,
                        onRetry = onRetryPermanentEndSync
                    )
                }
            }

            item {
                InfoCard(modifier = Modifier.appTestTag("trip_summary_overview_card")) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = strings.str(R.string.cd_success_icon),
                            tint = transportColors.success,
                            modifier = Modifier
                                .size(32.dp)
                                .scale(checkScale.value)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = busName.ifBlank { summary.busKey },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.semantics { heading() }
                            )
                            Text(
                                text = when {
                                    permanentEndSyncFailure != null -> strings.str(R.string.trip_end_permanent_error_title)
                                    summary.isPendingUpload -> strings.str(R.string.feedback_offline_queued)
                                    else -> strings.str(R.string.feedback_trip_saved)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = when {
                                    permanentEndSyncFailure != null || summary.isPendingUpload -> transportColors.warning
                                    else -> transportColors.success
                                }
                            )
                        }
                    }

                    val shiftLabel = if (summary.shift == RouteShift.EVENING) {
                        strings.str(R.string.shift_evening)
                    } else {
                        strings.str(R.string.shift_morning)
                    }
                    val endedByLabel = when (summary.endedBy) {
                        TripEndedBy.DRIVER -> strings.str(R.string.trip_summary_ended_by_driver)
                        TripEndedBy.AUTO_MAX_TIME -> strings.str(R.string.trip_summary_ended_by_auto)
                        TripEndedBy.RECOVERY -> strings.str(R.string.trip_summary_ended_by_recovery)
                    }
                    Text(
                        text = "${summary.date} · $shiftLabel · $endedByLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (summary.isPendingUpload) {
                        StatusChip(
                            text = strings.str(R.string.trip_summary_pending_upload),
                            icon = Icons.Rounded.CloudOff,
                            tone = StatusTone.WARNING
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                    if (stackStats) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                        ) {
                            StatCard(
                                label = strings.str(R.string.trip_summary_duration),
                                value = strings.str(R.string.trip_history_duration_mins, summary.durationMinutes),
                                icon = Icons.Rounded.Schedule,
                                modifier = Modifier.fillMaxWidth()
                            )
                            StatCard(
                                label = strings.str(R.string.trip_summary_distance),
                                value = strings.str(R.string.trip_history_distance_km, summary.distanceKm),
                                icon = Icons.Rounded.Speed,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.md)
                        ) {
                            StatCard(
                                label = strings.str(R.string.trip_summary_duration),
                                value = strings.str(R.string.trip_history_duration_mins, summary.durationMinutes),
                                icon = Icons.Rounded.Schedule,
                                modifier = Modifier.weight(1f)
                            )
                            StatCard(
                                label = strings.str(R.string.trip_summary_distance),
                                value = strings.str(R.string.trip_history_distance_km, summary.distanceKm),
                                icon = Icons.Rounded.Speed,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    val shareTripReport = remember(summary, busName, shiftLabel, endedByLabel, stopNamesByOrder, sweepState, strings.isHindi) {
                        buildString {
                            appendLine(
                                if (strings.isHindi) {
                                    "${busName.ifBlank { summary.busKey }} - ट्रिप सारांश"
                                } else {
                                    "${busName.ifBlank { summary.busKey }} - Trip Summary"
                                }
                            )
                            appendLine(
                                if (strings.isHindi) {
                                    "तिथि: ${summary.date} | शिफ्ट: $shiftLabel | समाप्ति: $endedByLabel"
                                } else {
                                    "Date: ${summary.date} | Shift: $shiftLabel | Ended by: $endedByLabel"
                                }
                            )
                            appendLine(
                                if (strings.isHindi) {
                                    "अवधि: ${summary.durationMinutes} मि | दूरी: ${"%.1f".format(summary.distanceKm)} किमी"
                                } else {
                                    "Duration: ${summary.durationMinutes} min | Distance: ${"%.1f".format(summary.distanceKm)} km"
                                }
                            )
                            appendLine(
                                if (strings.isHindi) {
                                    "चढ़े: ${summary.boardedCount} | उतरे: ${summary.droppedCount} | अनुपस्थित: ${summary.absentCount} | अचिह्नित: ${summary.unmarkedCount}"
                                } else {
                                    "Boarded: ${summary.boardedCount} | Dropped: ${summary.droppedCount} | Absent: ${summary.absentCount} | Unmarked: ${summary.unmarkedCount}"
                                }
                            )
                            if (summary.pendingDropCount > 0 || summary.boardedCount > summary.droppedCount) {
                                val remaining = maxOf(summary.pendingDropCount, summary.boardedCount - summary.droppedCount)
                                appendLine(
                                    if (strings.isHindi) {
                                        "सुरक्षा चेतावनी: $remaining छात्र ड्रॉप लंबित!"
                                    } else {
                                        "SAFETY ALERT: $remaining boarded child(ren) pending drop verification!"
                                    }
                                )
                            }
                            appendLine(sweepState.buildStamp(strings.isHindi))
                            if (summary.stopsReached.isNotEmpty()) {
                                appendLine(if (strings.isHindi) "स्टॉप (${summary.stopsReached.size}):" else "Stops Reached (${summary.stopsReached.size}):")
                                summary.stopsReached.forEach { r ->
                                    val stopTitle = stopNamesByOrder[r.order] ?: "Stop #${r.order}"
                                    appendLine("  • $stopTitle @ ${IstDateClassifier.formatIstTime(r.arrivedAtMs)}")
                                }
                            }
                        }.trim()
                    }
                    SecondaryButton(
                        text = if (strings.isHindi) "ट्रिप रिपोर्ट शेयर करें" else "Share Trip Report",
                        leadingIcon = Icons.Rounded.Share,
                        onClick = {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "${busName.ifBlank { summary.busKey }} Trip Summary")
                                putExtra(Intent.EXTRA_TEXT, shareTripReport)
                            }
                            runCatching { context.startActivity(Intent.createChooser(intent, null)) }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("trip_summary_share_button")
                    )
                    SecondaryButton(
                        text = strings.str(R.string.trip_summary_quick_log),
                        leadingIcon = Icons.Rounded.LocalGasStation,
                        onClick = { showVehicleLogSheet = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("trip_summary_quick_log_button")
                    )
                }
            }

            item {
                com.example.ui.components.PostTripChildSweepCard(
                    sweepState = sweepState,
                    onSweepChange = { updated ->
                        sweepState = updated
                        com.example.ui.design.UiPreferencesStore.savePostTripSweep(
                            context,
                            summary.busKey,
                            summary.date,
                            updated
                        )
                    }
                )
            }

            item {
                InfoCard(modifier = Modifier.appTestTag("trip_summary_attendance_card")) {
                    Text(
                        text = strings.str(R.string.trip_summary_attendance_heading),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (stackStats) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                        ) {
                            StatCard(
                                label = strings.str(R.string.boarding_status_boarded),
                                value = summary.boardedCount.toString(),
                                accentColor = transportColors.success,
                                modifier = Modifier.fillMaxWidth()
                            )
                            StatCard(
                                label = strings.str(R.string.boarding_status_dropped),
                                value = summary.droppedCount.toString(),
                                accentColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth()
                            )
                            StatCard(
                                label = strings.str(R.string.summary_not_boarded_label),
                                value = summary.unmarkedCount.toString(),
                                accentColor = transportColors.warning,
                                modifier = Modifier.fillMaxWidth()
                            )
                            StatCard(
                                label = strings.str(R.string.boarding_status_absent),
                                value = summary.absentCount.toString(),
                                accentColor = MaterialTheme.colorScheme.error,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.md)
                        ) {
                            StatCard(
                                label = strings.str(R.string.boarding_status_boarded),
                                value = summary.boardedCount.toString(),
                                accentColor = transportColors.success,
                                modifier = Modifier.weight(1f)
                            )
                            StatCard(
                                label = strings.str(R.string.boarding_status_dropped),
                                value = summary.droppedCount.toString(),
                                accentColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.md)
                        ) {
                            StatCard(
                                label = strings.str(R.string.summary_not_boarded_label),
                                value = summary.unmarkedCount.toString(),
                                accentColor = transportColors.warning,
                                modifier = Modifier.weight(1f)
                            )
                            StatCard(
                                label = strings.str(R.string.boarding_status_absent),
                                value = summary.absentCount.toString(),
                                accentColor = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            item {
                InfoCard(modifier = Modifier.appTestTag("trip_summary_stops_card")) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsBus,
                            contentDescription = null, // decorative
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = strings.str(
                                R.string.trip_summary_stops_reached,
                                summary.stopsReached.size
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() }
                        )
                    }

                    val pendingSafetyCount = maxOf(summary.pendingDropCount, (summary.boardedCount - summary.droppedCount).coerceAtLeast(0))
                    if (pendingSafetyCount > 0 || summary.unmarkedCount > 0) {
                        StatusChip(
                            text = if (strings.isHindi) {
                                "सुरक्षा जाँच: ${pendingSafetyCount} ड्रॉप लंबित · ${summary.unmarkedCount} अचिह्नित"
                            } else {
                                "Safety Check: $pendingSafetyCount pending drop · ${summary.unmarkedCount} unmarked"
                            },
                            icon = Icons.Rounded.WarningAmber,
                            tone = StatusTone.ERROR,
                            modifier = Modifier.appTestTag("trip_summary_safety_alert")
                        )
                    }
                    if (!summary.hasStopCoordinates && summary.stopsReached.isEmpty()) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = strings.str(R.string.cd_info_icon),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = strings.str(R.string.trip_summary_no_stop_coords),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (summary.stopsReached.isEmpty()) {
                        Text(
                            text = strings.str(R.string.trip_summary_no_stops_detected),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val stopByOrder = remember(routeStops) { routeStops.associateBy { it.order } }
                        summary.stopsReached.forEachIndexed { idx, rec ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                )
                            }
                            val stopLabel = stopNamesByOrder[rec.order] ?: strings.str(R.string.stop_order_fallback, rec.order)
                            val planned = stopByOrder[rec.order]?.plannedTime?.takeIf { it.isNotBlank() }
                            val arrived = IstDateClassifier.formatIstTime(rec.arrivedAtMs)
                            val departed = rec.departedAtMs?.let { IstDateClassifier.formatIstTime(it) }
                            val dwellMins = rec.departedAtMs?.takeIf { it > rec.arrivedAtMs }?.let { ((it - rec.arrivedAtMs) / 60_000L).toInt() }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "#${rec.order} · $stopLabel",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val timingLine = if (departed != null) {
                                    strings.str(R.string.trip_history_arrived_departed, arrived, departed)
                                } else {
                                    strings.str(R.string.trip_history_arrived_only, arrived)
                                }
                                val subParts = buildList {
                                    planned?.let { add(if (strings.isHindi) "निर्धारित $it" else "Plan $it") }
                                    add(timingLine)
                                    if (dwellMins != null && dwellMins > 0) add("${dwellMins}m")
                                }.joinToString(" · ")
                                Text(
                                    text = subParts,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (routeStops.isNotEmpty()) {
                            RouteMapCanvasCard(
                                stops = routeStops,
                                isHindi = strings.isHindi,
                                nextOrActiveOrder = null,
                                reachedOrders = summary.stopsReached.map { it.order }.toSet()
                            )
                        }
                    }
                }
            }
        }
    }

    if (showVehicleLogSheet) {
        val preTrip = com.example.ui.design.UiPreferencesStore.getPreTripChecklist(context, summary.busKey)
        com.example.ui.components.DriverVehicleLogSheet(
            onDismiss = { showVehicleLogSheet = false },
            busLabel = busName.ifBlank { summary.busKey },
            orgId = summary.orgId,
            startOdometerKm = preTrip.startOdometerKm,
            isDemoMode = isDemoMode
        )
    }
}
