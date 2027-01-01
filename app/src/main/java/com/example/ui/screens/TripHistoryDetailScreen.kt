package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import com.example.R
import com.example.data.DriverAccessState
import com.example.data.TripHistoryDiagnostics
import com.example.domain.IstDateClassifier
import com.example.model.BusStop
import com.example.model.BusTripSummary
import com.example.model.RouteShift
import com.example.model.TripEndedBy
import com.example.ui.LocalAppStrings
import com.example.ui.components.DriverFleetStatsBarCard
import com.example.ui.components.DriverVehicleLogSheet
import com.example.ui.components.LocalReportProblemOpener
import com.example.ui.components.RouteMapCanvasCard
import com.example.ui.components.appTestTag
import com.example.ui.design.AppTopBar
import com.example.ui.design.DesignSpacing
import com.example.ui.design.EmptyState
import com.example.ui.design.ErrorState
import com.example.ui.design.InfoCard
import com.example.ui.design.LoadingSkeletonGroup
import com.example.ui.design.OfflineBanner
import com.example.ui.design.ScreenScaffold
import com.example.ui.design.ScreenState
import com.example.ui.design.SecondaryButton
import com.example.ui.design.SectionHeader
import com.example.ui.design.StatCard
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.mapTripHistoryState
import com.example.ui.theme.LocalTransportColors
import com.example.ui.i18n.transportUiStr
import com.example.ui.i18n.transportUiFmt

@Composable
fun TripHistoryDetailScreen(
    trip: BusTripSummary,
    busName: String,
    routeStops: List<BusStop>,
    onBack: () -> Unit,
    isDemoMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val detailContext = LocalContext.current
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current
    val stackStats = LocalDensity.current.fontScale >= 1.4f
    val stopNamesByOrder = remember(routeStops) { routeStops.associate { it.order to it.stopName } }

    ScreenScaffold(
        modifier = modifier,
        topBar = {
            AppTopBar(
                title = strings.str(R.string.trip_history_detail_title),
                onBack = onBack,
                backTestTag = "trip_history_detail_back_button",
                showDemoChip = isDemoMode
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .appTestTag("trip_history_detail_screen"),
            contentPadding = PaddingValues(
                start = DesignSpacing.screenMargin,
                end = DesignSpacing.screenMargin,
                top = DesignSpacing.sm,
                bottom = 32.dp
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
        ) {
            item {
                InfoCard {
                    val shiftLabel = if (trip.shift == RouteShift.EVENING) {
                        strings.str(R.string.shift_evening)
                    } else {
                        strings.str(R.string.shift_morning)
                    }
                    Text(
                        text = busName.ifBlank { trip.busKey },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = "${trip.date} · $shiftLabel · ${
                            IstDateClassifier.formatIstTime(trip.startedAtMs)
                        } – ${IstDateClassifier.formatIstTime(trip.endedAtMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    if (stackStats) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                        ) {
                            StatCard(
                                label = strings.str(R.string.trip_summary_duration),
                                value = strings.str(R.string.trip_history_duration_mins, trip.durationMinutes),
                                icon = Icons.Rounded.Schedule,
                                modifier = Modifier.fillMaxWidth()
                            )
                            StatCard(
                                label = strings.str(R.string.trip_summary_distance),
                                value = strings.str(R.string.trip_history_distance_km, trip.distanceKm),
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
                                value = strings.str(R.string.trip_history_duration_mins, trip.durationMinutes),
                                icon = Icons.Rounded.Schedule,
                                modifier = Modifier.weight(1f)
                            )
                            StatCard(
                                label = strings.str(R.string.trip_summary_distance),
                                value = strings.str(R.string.trip_history_distance_km, trip.distanceKm),
                                icon = Icons.Rounded.Speed,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                    ) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null /* decorative */, tint = transportColors.info)
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "${strings.str(R.string.boarding_status_boarded)} ${trip.boardedCount} · " +
                                "${strings.str(R.string.boarding_status_dropped)} ${trip.droppedCount} · " +
                                "${strings.str(R.string.boarding_status_absent)} ${trip.absentCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                InfoCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                    ) {
                        Icon(Icons.Rounded.DirectionsBus, contentDescription = null /* decorative */, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = strings.str(R.string.trip_summary_stops_reached, trip.stopsReached.size),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() }
                        )
                    }
                    val pendingSafetyCount = maxOf(trip.pendingDropCount, (trip.boardedCount - trip.droppedCount).coerceAtLeast(0))
                    if (pendingSafetyCount > 0 || trip.unmarkedCount > 0) {
                        StatusChip(
                            text = transportUiFmt(strings.isHindi, "सुरक्षा जाँच: {0} ड्रॉप लंबित · {1} अचिह्नित", "Safety Check: {0} pending drop · {1} unmarked", pendingSafetyCount, trip.unmarkedCount),
                            icon = Icons.Rounded.WarningAmber,
                            tone = StatusTone.ERROR,
                            modifier = Modifier.appTestTag("trip_history_detail_safety_alert")
                        )
                    }
                    if (trip.stopsReached.isEmpty()) {
                        Text(
                            text = strings.str(R.string.trip_summary_no_stops_detected),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val stopByOrder = remember(routeStops) { routeStops.associateBy { it.order } }
                        trip.stopsReached.forEachIndexed { idx, rec ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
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
                                    planned?.let { add(transportUiFmt(strings.isHindi, "निर्धारित {0}", "Plan {0}", it)) }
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
                                reachedOrders = trip.stopsReached.map { it.order }.toSet()
                            )
                        }
                    }
                }
            }

            item {
                val shiftLabelBottom = if (trip.shift == RouteShift.EVENING) {
                    strings.str(R.string.shift_evening)
                } else {
                    strings.str(R.string.shift_morning)
                }
                InfoCard {
                    SecondaryButton(
                        text = transportUiStr(strings.isHindi, "ट्रिप रिपोर्ट शेयर करें", "Share Trip Detail"),
                        leadingIcon = Icons.Rounded.Share,
                        onClick = {
                            val endedText = when (trip.endedBy) {
                                TripEndedBy.DRIVER -> transportUiStr(strings.isHindi, "ड्राइवर द्वारा समाप्त", "Ended by Driver")
                                TripEndedBy.RECOVERY -> transportUiStr(strings.isHindi, "रिकवरी समाप्ति", "Recovered End")
                                TripEndedBy.AUTO_MAX_TIME -> transportUiStr(strings.isHindi, "ऑटो समाप्त", "Auto Ended")
                            }
                            val detailText = buildString {
                                if (strings.isHindi) {
                                    appendLine("${busName.ifBlank { trip.busKey }} — ट्रिप रिपोर्ट")
                                    appendLine("तिथि: ${trip.date} ($shiftLabelBottom)")
                                    appendLine("समय: ${IstDateClassifier.formatIstTime(trip.startedAtMs)} – ${IstDateClassifier.formatIstTime(trip.endedAtMs)}")
                                    appendLine("अवधि: ${trip.durationMinutes} मि. | दूरी: ${String.format(Locale.US, "%.1f", trip.distanceKm)} किमी")
                                    appendLine("समाप्ति: $endedText")
                                    appendLine("छात्र: चढ़े ${trip.boardedCount}, उतरे ${trip.droppedCount}, अनुपस्थित ${trip.absentCount}, अचिह्नित ${trip.unmarkedCount}")
                                    if (trip.stopsReached.isNotEmpty()) {
                                        appendLine("पहुँचे स्टॉप: ${trip.stopsReached.joinToString { stopNamesByOrder[it.order] ?: "#${it.order}" }}")
                                    }
                                } else {
                                    appendLine("${busName.ifBlank { trip.busKey }} — Trip Report")
                                    appendLine("Date: ${trip.date} ($shiftLabelBottom)")
                                    appendLine("Time: ${IstDateClassifier.formatIstTime(trip.startedAtMs)} – ${IstDateClassifier.formatIstTime(trip.endedAtMs)}")
                                    appendLine("Duration: ${trip.durationMinutes} min | Distance: ${String.format(Locale.US, "%.1f", trip.distanceKm)} km")
                                    appendLine("Ended: $endedText")
                                    appendLine("Students: Boarded ${trip.boardedCount}, Dropped ${trip.droppedCount}, Absent ${trip.absentCount}, Unmarked ${trip.unmarkedCount}")
                                    if (trip.stopsReached.isNotEmpty()) {
                                        appendLine("Stops Reached: ${trip.stopsReached.joinToString { stopNamesByOrder[it.order] ?: "#${it.order}" }}")
                                    }
                                }
                            }
                            runCatching {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, transportUiFmt(strings.isHindi, "ट्रिप रिपोर्ट - {0}", "Trip Report - {0}", trip.date))
                                    putExtra(Intent.EXTRA_TEXT, detailText)
                                }
                                detailContext.startActivity(Intent.createChooser(sendIntent, null))
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("trip_history_detail_share_button")
                    )
                }
            }
        }
    }
}
