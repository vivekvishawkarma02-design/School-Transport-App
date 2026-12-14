package com.example.ui.screens

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsNotFixed
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DriverAccessState
import com.example.data.SharedWriteBudget
import com.example.data.TripLifecyclePhase
import com.example.data.TripSessionState
import com.example.data.TripSyncChip
import com.example.domain.IstDateClassifier
import com.example.domain.ResolvedVehiclePlan
import com.example.domain.SystemTimeProvider
import com.example.domain.TimeProvider
import com.example.model.BusStop
import com.example.model.TripMode
import com.example.model.VehicleTier
import com.example.ui.LocalAppStrings
import com.example.ui.components.AccessInactiveTopBanner
import com.example.ui.components.CenterConfirmDialog
import com.example.ui.components.DemoDataChip
import com.example.ui.components.PillGroup
import com.example.ui.components.StatusPill
import com.example.ui.components.TransportBackdrop
import com.example.ui.components.TransportCard
import com.example.ui.components.VehiclePlanStatusChips
import com.example.ui.components.appTestTag
import com.example.ui.theme.LocalTransportColors
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RunningTripScreen(
    tripState: TripSessionState,
    onEndTripConfirmed: () -> Unit,
    onBack: () -> Unit,
    unmarkedOrNotDroppedCount: Int = 0,
    onOpenBoarding: () -> Unit = {},
    accessState: DriverAccessState = DriverAccessState(),
    onCheckAgainAccess: () -> Unit = {},
    planGatingEnabled: Boolean = false,
    resolvedPlan: ResolvedVehiclePlan = ResolvedVehiclePlan(),
    onMarkManualStopReached: (Int) -> Unit = {},
    onUndoManualStop: () -> Unit = {},
    timeProvider: TimeProvider = SystemTimeProvider,
    keepScreenOnEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current

    // Keep screen on ONLY while this screen is visible (no WakeLock used)
    if (keepScreenOnEnabled) {
        DisposableEffect(context) {
            val window = (context as? Activity)?.window
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            onDispose {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    var nowMs by remember { mutableLongStateOf(timeProvider.nowMs()) }
    LaunchedEffect(tripState.startedAtMs) {
        while (true) {
            nowMs = timeProvider.nowMs()
            delay(1_000L)
        }
    }

    var showEndConfirmDialog by remember { mutableStateOf(false) }

    val startedAt = tripState.startedAtMs ?: nowMs
    val elapsedSec = ((nowMs - startedAt) / 1000L).coerceAtLeast(0L)
    val elapsedFormatted = formatElapsedDuration(elapsedSec)
    val lastSentDisplay = remember(tripState.lastPingAtMs, nowMs) {
        IstDateClassifier.formatLastUpdated(tripState.lastPingAtMs, nowMs)
    }

    val isManualMode = tripState.tripMode == TripMode.MANUAL
    val nextStop = remember(tripState.stops, tripState.nextStopOrder, tripState.manualStopOrdersReached, isManualMode) {
        if (isManualMode) {
            tripState.stops.firstOrNull { it.order !in tripState.manualStopOrdersReached }
                ?: tripState.stops.lastOrNull()
        } else {
            tripState.stops.firstOrNull { it.order == tripState.nextStopOrder }
                ?: tripState.stops.firstOrNull()
        }
    }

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
                                text = strings.str(R.string.trip_running_title),
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (tripState.isDemoMode) {
                                DemoDataChip()
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .appTestTag("running_trip_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.str(R.string.action_back)
                            )
                        }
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
                        if (accessState.isPausedForAccess && tripState.phase == TripLifecyclePhase.IDLE) {
                            OutlinedButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 600.dp)
                                    .heightIn(min = 52.dp)
                                    .appTestTag("running_trip_close_button")
                            ) {
                                Text(strings.str(R.string.action_back))
                            }
                        } else {
                            Button(
                                onClick = { showEndConfirmDialog = true },
                                enabled = tripState.phase != TripLifecyclePhase.ENDING,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 600.dp)
                                    .heightIn(min = 56.dp)
                                    .appTestTag("end_trip_button")
                            ) {
                                Icon(Icons.Rounded.StopCircle, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.str(R.string.end_trip_button),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                AccessInactiveTopBanner(
                    isVisible = accessState.isPausedForAccess,
                    isChecking = accessState.isCheckingAgain,
                    onCheckAgain = onCheckAgainAccess
                )
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .appTestTag("running_trip_screen"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Status + Elapsed + Sync Chip Card
                    item {
                        TransportCard(modifier = Modifier.appTestTag("running_status_card")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tripState.busName.ifBlank { tripState.busKey },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = when {
                                            accessState.isPausedForAccess && tripState.phase == TripLifecyclePhase.IDLE ->
                                                strings.str(R.string.trip_stopped_access_lost)
                                            tripState.phase == TripLifecyclePhase.ACQUIRING_FIRST_FIX ->
                                                strings.str(R.string.trip_acquiring_gps)
                                            else -> strings.str(R.string.trip_running_title)
                                        },
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = strings.str(R.string.trip_elapsed_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = elapsedFormatted,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }

                        VehiclePlanStatusChips(
                            resolvedPlan = resolvedPlan.copy(
                                effectiveTier = tripState.vehicleTier,
                                tripMode = tripState.tripMode
                            ),
                            planGatingEnabled = planGatingEnabled || isManualMode
                        )

                        if (isManualMode) {
                            Text(
                                text = strings.str(R.string.trip_manual_instruction),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.appTestTag("manual_trip_instruction")
                            )
                            Text(
                                text = strings.str(
                                    R.string.trip_manual_stops_progress,
                                    tripState.manualStopOrdersReached.size,
                                    tripState.stops.size
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (tripState.vehicleTier == VehicleTier.OVER_LIMIT) {
                                Text(
                                    text = strings.str(R.string.plan_over_limit_message),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Text(
                                text = strings.str(R.string.plan_static_upgrade_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            PillGroup {
                                when (tripState.syncChip) {
                                    TripSyncChip.SENDING_OK -> StatusPill(
                                        text = strings.str(R.string.trip_chip_sending),
                                        icon = Icons.Rounded.CheckCircle,
                                        containerColor = transportColors.successContainer,
                                        contentColor = transportColors.onSuccessContainer
                                    )
                                    TripSyncChip.WAITING_NETWORK -> StatusPill(
                                        text = strings.str(R.string.trip_chip_waiting_network),
                                        icon = Icons.Rounded.CloudOff,
                                        containerColor = transportColors.warningContainer,
                                        contentColor = transportColors.onWarningContainer
                                    )
                                    TripSyncChip.GPS_WEAK -> StatusPill(
                                        text = strings.str(R.string.trip_chip_gps_weak),
                                        icon = Icons.Rounded.GpsNotFixed,
                                        containerColor = transportColors.warningContainer,
                                        contentColor = transportColors.onWarningContainer
                                    )
                                    TripSyncChip.BUDGET_REACHED -> StatusPill(
                                        text = strings.str(R.string.trip_chip_budget_reached),
                                        icon = Icons.Rounded.WarningAmber,
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (tripState.lastPingAtMs == null) {
                                        strings.str(R.string.trip_last_sent_pending)
                                    } else {
                                        "${strings.str(R.string.trip_last_sent_label)} ${
                                            if (strings.isHindi) lastSentDisplay.formattedTextHi else lastSentDisplay.formattedTextEn
                                        }"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (!tripState.hasStopCoordinates) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = strings.str(R.string.trip_time_only_fallback_note),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (tripState.budgetLimitNotice) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = transportColors.warningContainer
                                ) {
                                    Text(
                                        text = strings.str(
                                            R.string.trip_budget_notice,
                                            tripState.budgetSnapshot.tripPingsSent,
                                            SharedWriteBudget.MAX_PINGS_PER_TRIP
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = transportColors.onWarningContainer,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Quick one-tap shortcut to Boarding & Drop
                item {
                    FilledTonalButton(
                        onClick = onOpenBoarding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .heightIn(min = 52.dp)
                            .appTestTag("running_open_boarding_button")
                    ) {
                        Icon(Icons.Rounded.FactCheck, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.str(R.string.running_trip_boarding_button),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }

                // Next Stop Card
                if (nextStop != null) {
                    item {
                        TransportCard(modifier = Modifier.appTestTag("running_next_stop_card")) {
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
                                    text = strings.str(R.string.trip_next_stop_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = nextStop.stopName,
                                style = MaterialTheme.typography.titleLarge
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (!nextStop.plannedTime.isNullOrBlank()) {
                                    Text(
                                        text = nextStop.plannedTime,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = strings.str(R.string.students_count_label, nextStop.students.size),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                val undoOrder = tripState.manualStopUndoOrder
                val undoValid = isManualMode && undoOrder != null &&
                    (tripState.manualStopUndoExpiresAtMs == null || nowMs <= tripState.manualStopUndoExpiresAtMs)
                if (undoValid && undoOrder != null) {
                    val undoStopName = tripState.stops.firstOrNull { it.order == undoOrder }?.stopName ?: "#$undoOrder"
                    item {
                        TransportCard(modifier = Modifier.appTestTag("manual_stop_undo_card")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${strings.str(R.string.trip_manual_stop_done)}: $undoStopName",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = onUndoManualStop,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .appTestTag("manual_stop_undo_button")
                                ) {
                                    Text(strings.str(R.string.trip_manual_undo))
                                }
                            }
                        }
                    }
                }

                // Stop List with Manual Tick or Nearest Stop Highlighted
                item {
                    TransportCard(modifier = Modifier.appTestTag("running_stops_list_card")) {
                        Text(
                            text = strings.str(R.string.todays_routes_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        tripState.stops.forEachIndexed { idx, stop ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                            }
                            if (isManualMode) {
                                val isReached = stop.order in tripState.manualStopOrdersReached
                                ManualStopRow(
                                    stop = stop,
                                    isReached = isReached,
                                    doneLabel = strings.str(R.string.trip_manual_stop_done),
                                    reachedButtonLabel = strings.str(R.string.trip_manual_reached_button, stop.stopName),
                                    onMarkReached = { onMarkManualStopReached(stop.order) }
                                )
                            } else {
                                val isNearest = tripState.nearestStopOrder == stop.order ||
                                    (tripState.nearestStopOrder == null && idx == 0)
                                RunningStopRow(
                                    stop = stop,
                                    isNearest = isNearest,
                                    nearestBadge = strings.str(R.string.trip_nearest_stop_badge)
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (showEndConfirmDialog) {
        if (unmarkedOrNotDroppedCount > 0) {
            Dialog(onDismissRequest = { showEndConfirmDialog = false }) {
                TransportCard(modifier = Modifier.appTestTag("end_trip_unmarked_dialog")) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = transportColors.warningContainer
                        )
                        Text(
                            text = strings.str(R.string.end_trip_confirm_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = strings.str(R.string.end_trip_confirm_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = strings.str(R.string.end_trip_unmarked_warning, unmarkedOrNotDroppedCount),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                showEndConfirmDialog = false
                                onOpenBoarding()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .appTestTag("end_trip_go_mark_button")
                        ) {
                            Icon(Icons.Rounded.FactCheck, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.str(R.string.end_trip_go_mark_button))
                        }
                        Button(
                            onClick = {
                                showEndConfirmDialog = false
                                onEndTripConfirmed()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .appTestTag("dialog_confirm_button")
                        ) {
                            Text(strings.str(R.string.end_trip_confirm_anyway))
                        }
                        OutlinedButton(
                            onClick = { showEndConfirmDialog = false },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .appTestTag("dialog_cancel_button")
                        ) {
                            Text(strings.str(R.string.action_cancel))
                        }
                    }
                }
            }
        } else {
            CenterConfirmDialog(
                title = strings.str(R.string.end_trip_confirm_title),
                message = strings.str(R.string.end_trip_confirm_message),
                confirmText = strings.str(R.string.end_trip_button),
                cancelText = strings.str(R.string.action_cancel),
                isDestructive = true,
                onConfirm = {
                    showEndConfirmDialog = false
                    onEndTripConfirmed()
                },
                onDismiss = { showEndConfirmDialog = false }
            )
        }
    }
}

@Composable
private fun RunningStopRow(
    stop: BusStop,
    isNearest: Boolean,
    nearestBadge: String
) {
    val bgColor = if (isNearest) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
        Color.Transparent
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = if (isNearest) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                modifier = Modifier.size(30.dp),
                shape = CircleShape,
                color = if (isNearest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = stop.order.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isNearest) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stop.stopName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isNearest) FontWeight.Bold else FontWeight.Medium
                )
                if (!stop.plannedTime.isNullOrBlank()) {
                    Text(
                        text = stop.plannedTime,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (isNearest) {
                StatusPill(
                    text = nearestBadge,
                    icon = Icons.Rounded.GpsFixed,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.appTestTag("nearest_stop_badge")
                )
            }
        }
    }
}

@Composable
private fun ManualStopRow(
    stop: BusStop,
    isReached: Boolean,
    doneLabel: String,
    reachedButtonLabel: String,
    onMarkReached: () -> Unit
) {
    val transportColors = LocalTransportColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isReached) transportColors.successContainer.copy(alpha = 0.35f) else Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    modifier = Modifier.size(30.dp),
                    shape = CircleShape,
                    color = if (isReached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = stop.order.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isReached) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stop.stopName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isReached) FontWeight.Bold else FontWeight.Medium
                    )
                    if (!stop.plannedTime.isNullOrBlank()) {
                        Text(
                            text = stop.plannedTime,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (isReached) {
                    StatusPill(
                        text = doneLabel,
                        icon = Icons.Rounded.CheckCircle,
                        containerColor = transportColors.successContainer,
                        contentColor = transportColors.onSuccessContainer,
                        modifier = Modifier.appTestTag("manual_stop_done_${stop.order}")
                    )
                }
            }
            if (!isReached) {
                FilledTonalButton(
                    onClick = onMarkReached,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .appTestTag("manual_reached_stop_${stop.order}")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = reachedButtonLabel,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun formatElapsedDuration(totalSeconds: Long): String {
    val hours = totalSeconds / 3600L
    val mins = (totalSeconds % 3600L) / 60L
    val secs = totalSeconds % 60L
    return if (hours > 0L) {
        "%02d:%02d:%02d".format(hours, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}
