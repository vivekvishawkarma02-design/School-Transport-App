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
    onBack: (() -> Unit)? = null,
    hasBottomChromePadding: Boolean = false,
    diagnostics: TripHistoryDiagnostics = TripHistoryDiagnostics(),
    accessState: DriverAccessState = DriverAccessState(),
    busOrgId: String = "",
    modifier: Modifier = Modifier
) {
    if (onBack != null) {
        BackHandler(onBack = onBack)
    }
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val reportOpener = LocalReportProblemOpener.current
    var selectedShiftFilter by remember { mutableStateOf("ALL") }
    var showVehicleLogs by remember { mutableStateOf(false) }
    val screenState = mapTripHistoryState(
        historyState = historyState,
        diagnostics = diagnostics,
        accessState = accessState
    )
    val filteredTrips = remember(historyState.trips, selectedShiftFilter) {
        when (selectedShiftFilter) {
            "MORNING" -> historyState.trips.filter { it.shift == RouteShift.MORNING }
            "EVENING" -> historyState.trips.filter { it.shift == RouteShift.EVENING }
            else -> historyState.trips
        }
    }
    val groupedTrips = remember(filteredTrips) {
        filteredTrips.groupBy { trip ->
            IstDateClassifier.parseIsoDateOrNull(trip.date)
                ?.let { IstDateClassifier.formatIstDate(it) }
                ?: trip.date
        }
    }

    val bottomPadding = when {
        onBack != null -> 32.dp
        hasBottomChromePadding -> 184.dp
        else -> 112.dp
    }

    ScreenScaffold(
        modifier = modifier,
        useBackdrop = onBack != null,
        topBar = {
            AppTopBar(
                title = strings.str(R.string.trip_history_title),
                onBack = onBack,
                backTestTag = if (onBack != null) "trip_history_back_button" else null,
                showDemoChip = isDemoMode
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
                contentPadding = PaddingValues(
                    start = DesignSpacing.screenMargin,
                    end = DesignSpacing.screenMargin,
                    top = DesignSpacing.sm,
                    bottom = bottomPadding
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
            ) {
                if (historyState.isOfflineCachedFallback || screenState is ScreenState.Offline) {
                    item {
                        OfflineBanner(
                            isVisible = true,
                            message = strings.str(R.string.trip_history_offline_note),
                            onRetry = onRefresh,
                            modifier = Modifier.appTestTag("trip_history_offline_card")
                        )
                    }
                }

                if (screenState is ScreenState.PermissionDenied) {
                    item {
                        ErrorState(
                            title = strings.str(R.string.error_permission_title),
                            message = strings.str(R.string.trip_history_permission_denied_message),
                            technicalCode = screenState.shortCode,
                            onRetry = onRefresh,
                            retryTestTag = "trip_history_permission_retry_button",
                            onReportProblem = reportOpener,
                            reportProblemTestTag = "trip_history_error_report_button",
                            modifier = Modifier.appTestTag("trip_history_permission_error_card")
                        )
                    }
                }

                when {
                    screenState is ScreenState.Loading -> {
                        item {
                            LoadingSkeletonGroup(
                                modifier = Modifier.appTestTag("trip_history_loading_skeleton")
                            )
                        }
                    }
                    screenState is ScreenState.Error -> {
                        item {
                            ErrorState(
                                title = strings.str(R.string.error_load_generic_title),
                                message = strings.str(R.string.error_load_generic_message),
                                technicalCode = screenState.shortCode ?: historyState.errorMessage,
                                onRetry = onRefresh,
                                retryTestTag = "trip_history_error_retry_button",
                                onReportProblem = reportOpener,
                                reportProblemTestTag = "trip_history_error_report_button",
                                modifier = Modifier.appTestTag("trip_history_error_card")
                            )
                        }
                    }
                    screenState is ScreenState.PermissionDenied && historyState.trips.isEmpty() -> Unit
                    screenState is ScreenState.Empty || screenState == ScreenState.Offline(cached = false) -> {
                        item {
                            EmptyState(
                                icon = Icons.Rounded.History,
                                title = strings.str(R.string.trip_history_empty_title),
                                message = strings.str(R.string.trip_history_empty_subtitle),
                                actionLabel = strings.str(R.string.action_retry),
                                onAction = onRefresh,
                                actionTestTag = "trip_history_empty_retry_button",
                                modifier = Modifier.appTestTag("trip_history_empty_card")
                            )
                        }
                        item(key = "empty_vehicle_logs_shortcut") {
                            SecondaryButton(
                                text = strings.str(R.string.vehicle_log_button),
                                leadingIcon = Icons.Rounded.Speed,
                                onClick = { showVehicleLogs = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .appTestTag("trip_history_open_logs_button")
                            )
                        }
                    }
                    else -> {
                    item(key = "fleet_summary_bar") {
                        val totalDistanceKm = remember(filteredTrips) { filteredTrips.sumOf { it.distanceKm } }
                        val totalBoarded = remember(filteredTrips) { filteredTrips.sumOf { it.boardedCount } }
                        InfoCard(modifier = Modifier.appTestTag("trip_history_fleet_summary_card")) {
                            Text(
                                text = if (strings.isHindi) {
                                    "फ्लीट लॉग रजिस्टर: ${filteredTrips.size} ट्रिप · ${String.format(Locale.US, "%.1f", totalDistanceKm)} किमी · $totalBoarded बोर्डिंग"
                                } else {
                                    "Fleet Register: ${filteredTrips.size} trip(s) · ${String.format(Locale.US, "%.1f", totalDistanceKm)} km · $totalBoarded boarded"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                            ) {
                                val selState = strings.str(R.string.a11y_state_selected)
                                val notSelState = strings.str(R.string.a11y_state_not_selected)
                                listOf(
                                    Triple("ALL", strings.str(R.string.filter_all), "trip_history_filter_all"),
                                    Triple("MORNING", strings.str(R.string.shift_morning), "trip_history_filter_morning"),
                                    Triple("EVENING", strings.str(R.string.shift_evening), "trip_history_filter_evening")
                                ).forEach { (key, label, tag) ->
                                    val isSel = selectedShiftFilter == key
                                    FilterChip(
                                        selected = isSel,
                                        onClick = { selectedShiftFilter = key },
                                        label = {
                                            Text(
                                                text = label,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .semantics { stateDescription = if (isSel) selState else notSelState }
                                            .appTestTag(tag)
                                    )
                                }
                            }
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                            ) {
                                if (filteredTrips.isNotEmpty()) {
                                    SecondaryButton(
                                        text = transportUiStr(strings.isHindi, "ट्रिप रजिस्टर शेयर करें", "Share Trip Register"),
                                        leadingIcon = Icons.Rounded.Share,
                                        onClick = {
                                            val exportText = buildString {
                                                appendLine("${busName.ifBlank { "School Bus" }} — Trip Register ($selectedShiftFilter)")
                                                appendLine("Trips: ${filteredTrips.size} | Distance: ${String.format(Locale.US, "%.1f", totalDistanceKm)} km | Total Boarded: $totalBoarded")
                                                appendLine("---")
                                                filteredTrips.take(30).forEach { t ->
                                                    appendLine("${t.date} [${t.shift.name}] ${IstDateClassifier.formatIstTime(t.startedAtMs)}–${IstDateClassifier.formatIstTime(t.endedAtMs)} | ${String.format(Locale.US, "%.1f", t.distanceKm)} km | Boarded ${t.boardedCount}, Dropped ${t.droppedCount}")
                                                }
                                            }
                                            runCatching {
                                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_SUBJECT, "Trip Register - $busName")
                                                    putExtra(Intent.EXTRA_TEXT, exportText)
                                                }
                                                context.startActivity(Intent.createChooser(sendIntent, null))
                                            }
                                        },
                                        modifier = Modifier.appTestTag("trip_history_share_register_button")
                                    )
                                }
                                SecondaryButton(
                                    text = strings.str(R.string.vehicle_log_button),
                                    leadingIcon = Icons.Rounded.Speed,
                                    onClick = { showVehicleLogs = true },
                                    modifier = Modifier.appTestTag("trip_history_open_logs_button")
                                )
                            }
                        }
                    }
                    if (filteredTrips.isNotEmpty()) {
                        item(key = "fleet_kpi_stats_card") {
                            DriverFleetStatsBarCard(
                                trips = filteredTrips,
                                isHindi = strings.isHindi
                            )
                        }
                    }
                    if (groupedTrips.isEmpty() && historyState.trips.isNotEmpty()) {
                        item(key = "filtered_empty") {
                            EmptyState(
                                icon = Icons.Rounded.History,
                                title = strings.str(R.string.trip_history_empty_title),
                                message = transportUiStr(strings.isHindi, "चयनित शिफ्ट में कोई ट्रिप रिकॉर्ड नहीं है।", "No trips logged in selected shift filter."),
                                actionLabel = strings.str(R.string.filter_all),
                                onAction = { selectedShiftFilter = "ALL" }
                            )
                        }
                    }
                    groupedTrips.forEach { (dateLabel, tripsForDate) ->
                        item(key = "header_$dateLabel") {
                            val countText = if (tripsForDate.size == 1) {
                                strings.str(R.string.trip_history_day_single)
                            } else {
                                strings.str(R.string.trip_history_day_count_fmt, tripsForDate.size)
                            }
                            SectionHeader(
                                title = dateLabel,
                                trailing = {
                                    Text(
                                        text = countText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                modifier = Modifier.padding(top = DesignSpacing.xs)
                            )
                        }
                        items(
                            items = tripsForDate,
                            key = { it.docId }
                        ) { trip ->
                            val shiftLabel = if (trip.shift == RouteShift.EVENING) {
                                strings.str(R.string.shift_evening)
                            } else {
                                strings.str(R.string.shift_morning)
                            }
                            InfoCard(
                                onClick = { onSelectTrip(trip) },
                                modifier = Modifier
                                    .semantics(mergeDescendants = true) {}
                                    .appTestTag("trip_history_item_${trip.tripId}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "$dateLabel · $shiftLabel",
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
                                    StatusChip(
                                        text = strings.str(R.string.trip_summary_pending_upload),
                                        icon = Icons.Rounded.CloudOff,
                                        tone = StatusTone.WARNING
                                    )
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.md),
                                    verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Schedule,
                                            contentDescription = null, // decorative
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = strings.str(R.string.trip_history_duration_mins, trip.durationMinutes),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Speed,
                                            contentDescription = null, // decorative
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = strings.str(R.string.trip_history_distance_km, trip.distanceKm),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DirectionsBus,
                                            contentDescription = null, // decorative
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = strings.str(R.string.trip_history_stops_count, trip.stopsReached.size),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = "${strings.str(R.string.boarding_status_boarded)} ${trip.boardedCount} · " +
                                        "${strings.str(R.string.boarding_status_dropped)} ${trip.droppedCount} · " +
                                        "${strings.str(R.string.boarding_status_absent)} ${trip.absentCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                                ) {
                                    val endedLabel = when (trip.endedBy) {
                                        TripEndedBy.DRIVER -> transportUiStr(strings.isHindi, "ड्राइवर द्वारा समाप्त", "Ended by Driver")
                                        TripEndedBy.RECOVERY -> transportUiStr(strings.isHindi, "रिकवरी समाप्ति", "Recovered End")
                                        TripEndedBy.AUTO_MAX_TIME -> transportUiStr(strings.isHindi, "ऑटो समाप्त", "Auto Ended")
                                    }
                                    StatusChip(
                                        text = endedLabel,
                                        tone = if (trip.endedBy == TripEndedBy.DRIVER) StatusTone.SUCCESS else StatusTone.WARNING
                                    )
                                    if (trip.boardedCount > 0) {
                                        val pct = ((trip.droppedCount * 100.0) / trip.boardedCount).toInt().coerceIn(0, 100)
                                        StatusChip(
                                            text = transportUiFmt(strings.isHindi, "ड्रॉप {0}%", "Drop {0}%", pct),
                                            tone = if (pct == 100) StatusTone.INFO else StatusTone.NEUTRAL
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
    }

    if (showVehicleLogs) {
        DriverVehicleLogSheet(
            onDismiss = { showVehicleLogs = false },
            busLabel = busName,
            orgId = historyState.trips.firstOrNull()?.orgId.orEmpty().ifBlank { busOrgId },
            isDemoMode = isDemoMode
        )
    }
}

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
