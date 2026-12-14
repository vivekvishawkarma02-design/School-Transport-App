package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.IstDateClassifier
import com.example.model.BusStop
import com.example.model.BusTripSummary
import com.example.model.RouteShift
import com.example.model.TripEndedBy
import com.example.ui.LocalAppStrings
import com.example.ui.components.StatusPill
import com.example.ui.components.TransportBackdrop
import com.example.ui.components.TransportCard
import com.example.ui.components.appTestTag
import com.example.ui.theme.LocalTransportColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EndOfTripSummaryScreen(
    summary: BusTripSummary,
    busName: String,
    routeStops: List<BusStop>,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDone)

    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current
    val stopNamesByOrder = routeStops.associate { it.order to it.stopName }

    TransportBackdrop(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Text(
                            text = strings.str(R.string.trip_summary_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                )
            },
            bottomBar = {
                Surface(
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Button(
                            onClick = onDone,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                                .heightIn(min = 54.dp)
                                .appTestTag("trip_summary_done_button")
                        ) {
                            Text(
                                text = strings.str(R.string.trip_summary_done_button),
                                style = MaterialTheme.typography.titleMedium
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
                    .appTestTag("end_of_trip_summary_screen"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    TransportCard(modifier = Modifier.appTestTag("trip_summary_overview_card")) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = busName.ifBlank { summary.busKey },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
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
                            StatusPill(
                                text = strings.str(R.string.trip_summary_pending_upload),
                                icon = Icons.Rounded.CloudOff,
                                containerColor = transportColors.warningContainer,
                                contentColor = transportColors.onWarningContainer
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MetricBox(
                                icon = Icons.Rounded.Schedule,
                                label = strings.str(R.string.trip_summary_duration),
                                value = strings.str(R.string.trip_history_duration_mins, summary.durationMinutes),
                                modifier = Modifier.weight(1f)
                            )
                            MetricBox(
                                icon = Icons.Rounded.Speed,
                                label = strings.str(R.string.trip_summary_distance),
                                value = String.format(
                                    Locale.US,
                                    "%.1f km",
                                    summary.distanceKm
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                item {
                    TransportCard(modifier = Modifier.appTestTag("trip_summary_attendance_card")) {
                        Text(
                            text = strings.str(R.string.trip_summary_attendance_heading),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            CountPillColumn(
                                label = strings.str(R.string.boarding_status_boarded),
                                count = summary.boardedCount
                            )
                            CountPillColumn(
                                label = strings.str(R.string.boarding_status_dropped),
                                count = summary.droppedCount
                            )
                            CountPillColumn(
                                label = strings.str(R.string.boarding_status_absent),
                                count = summary.absentCount
                            )
                        }
                    }
                }

                item {
                    TransportCard(modifier = Modifier.appTestTag("trip_summary_stops_card")) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DirectionsBus,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = strings.str(
                                    R.string.trip_summary_stops_reached,
                                    summary.stopsReached.size
                                ),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        if (!summary.hasStopCoordinates && summary.stopsReached.isEmpty()) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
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
                            summary.stopsReached.forEachIndexed { idx, rec ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                    )
                                }
                                val stopLabel = stopNamesByOrder[rec.order] ?: "Stop #${rec.order}"
                                val arrived = IstDateClassifier.formatIstTime(rec.arrivedAtMs)
                                val departed = rec.departedAtMs?.let { IstDateClassifier.formatIstTime(it) }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "#${rec.order} · $stopLabel",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (departed != null) {
                                            strings.str(R.string.trip_history_arrived_departed, arrived, departed)
                                        } else {
                                            strings.str(R.string.trip_history_arrived_only, arrived)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricBox(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun CountPillColumn(label: String, count: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
