package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.IstDateClassifier
import com.example.model.BusStop
import com.example.model.BusTripSummary
import com.example.model.RouteShift
import com.example.ui.LocalAppStrings
import com.example.ui.components.DemoDataChip
import com.example.ui.components.StatusPill
import com.example.ui.components.TransportBackdrop
import com.example.ui.components.TransportCard
import com.example.ui.components.appTestTag
import com.example.ui.theme.LocalTransportColors

data class TripHistoryUiState(
    val trips: List<BusTripSummary> = emptyList(),
    val isRefreshing: Boolean = false,
    val isOfflineCachedFallback: Boolean = false,
    val errorMessage: String? = null
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TripHistoryScreen(
    historyState: TripHistoryUiState,
    busName: String,
    isDemoMode: Boolean,
    onRefresh: () -> Unit,
    onSelectTrip: (BusTripSummary) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current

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
                                text = strings.str(R.string.trip_history_title),
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isDemoMode) DemoDataChip()
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .appTestTag("trip_history_back_button")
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
            PullToRefreshBox(
                isRefreshing = historyState.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .appTestTag("trip_history_pull_refresh")
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .appTestTag("trip_history_screen"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (historyState.isOfflineCachedFallback) {
                        item {
                            TransportCard(modifier = Modifier.appTestTag("trip_history_offline_card")) {
                                StatusPill(
                                    text = strings.str(R.string.trip_history_offline_note),
                                    icon = Icons.Rounded.CloudOff,
                                    containerColor = transportColors.warningContainer,
                                    contentColor = transportColors.onWarningContainer
                                )
                            }
                        }
                    }

                    if (historyState.trips.isEmpty()) {
                        item {
                            TransportCard(modifier = Modifier.appTestTag("trip_history_empty_card")) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = strings.str(R.string.trip_history_empty_title),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = strings.str(R.string.trip_history_empty_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(
                            items = historyState.trips,
                            key = { it.docId }
                        ) { trip ->
                            val formattedDate = IstDateClassifier.parseIsoDateOrNull(trip.date)
                                ?.let { IstDateClassifier.formatIstDate(it) }
                                ?: trip.date
                            val shiftLabel = if (trip.shift == RouteShift.EVENING) {
                                strings.str(R.string.shift_evening)
                            } else {
                                strings.str(R.string.shift_morning)
                            }
                            TransportCard(
                                onClick = { onSelectTrip(trip) },
                                modifier = Modifier.appTestTag("trip_history_item_${trip.tripId}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "$formattedDate · $shiftLabel",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = busName.ifBlank { trip.busKey },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = strings.str(R.string.trip_history_detail_title),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (trip.isPendingUpload) {
                                    StatusPill(
                                        text = strings.str(R.string.trip_summary_pending_upload),
                                        icon = Icons.Rounded.CloudOff,
                                        containerColor = transportColors.warningContainer,
                                        contentColor = transportColors.onWarningContainer
                                    )
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = strings.str(R.string.trip_history_duration_mins, trip.durationMinutes),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = strings.str(R.string.trip_history_distance_km, trip.distanceKm),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = strings.str(R.string.trip_history_stops_count, trip.stopsReached.size),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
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
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripHistoryDetailScreen(
    trip: BusTripSummary,
    busName: String,
    routeStops: List<BusStop>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val strings = LocalAppStrings.current
    val stopNamesByOrder = routeStops.associate { it.order to it.stopName }

    TransportBackdrop(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Text(
                            text = strings.str(R.string.trip_history_detail_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .appTestTag("trip_history_detail_back_button")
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
                    .appTestTag("trip_history_detail_screen"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    TransportCard {
                        val shiftLabel = if (trip.shift == RouteShift.EVENING) {
                            strings.str(R.string.shift_evening)
                        } else {
                            strings.str(R.string.shift_morning)
                        }
                        Text(
                            text = busName.ifBlank { trip.busKey },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${trip.date} · $shiftLabel · ${
                                IstDateClassifier.formatIstTime(trip.startedAtMs)
                            } – ${IstDateClassifier.formatIstTime(trip.endedAtMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.str(R.string.trip_history_duration_mins, trip.durationMinutes),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = strings.str(R.string.trip_history_distance_km, trip.distanceKm),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    TransportCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.DirectionsBus, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = strings.str(R.string.trip_summary_stops_reached, trip.stopsReached.size),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        if (trip.stopsReached.isEmpty()) {
                            Text(
                                text = strings.str(R.string.trip_summary_no_stops_detected),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            trip.stopsReached.forEachIndexed { idx, rec ->
                                if (idx > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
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
