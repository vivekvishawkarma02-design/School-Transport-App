package com.example.ui.screens

import android.app.Activity
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsNotFixed
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BusLiveRepository
import com.example.data.DriverAccessState
import com.example.data.SharedWriteBudget
import com.example.data.TripLifecyclePhase
import com.example.data.TripSessionState
import com.example.data.TripSyncChip
import com.example.domain.BoardingCounters
import com.example.domain.IstDateClassifier
import com.example.domain.ResolvedVehiclePlan
import com.example.domain.SystemTimeProvider
import com.example.domain.TimeProvider
import com.example.model.BusLiveStatusCode
import com.example.model.BusLiveStatusNoteCode
import com.example.model.BusStop
import com.example.model.TripMode
import com.example.model.VehicleTier
import com.example.ui.LocalAppStrings
import com.example.ui.components.AccessInactiveTopBanner
import com.example.ui.components.EmergencyHelplinesPocketCard
import com.example.ui.components.PillGroup
import com.example.ui.components.QuickDelayBroadcastCard
import com.example.ui.components.RouteMapCanvasCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TripLiveStatusSelector
import com.example.ui.components.VehiclePlanStatusChips
import com.example.ui.components.appTestTag
import com.example.ui.design.AppDialog
import com.example.ui.design.AppTopBar
import com.example.ui.design.ConfirmDialog
import com.example.ui.design.DesignRadius
import com.example.ui.design.DesignSpacing
import com.example.ui.design.DesignTouch
import com.example.ui.design.DestructiveButton
import com.example.ui.design.FloatingActionBar
import com.example.ui.design.InfoCard
import com.example.ui.design.LocalFeedbackController
import com.example.ui.design.LocalVibrationEnabled
import com.example.ui.design.OfflineBanner
import com.example.ui.design.PrimaryButton
import com.example.ui.design.ScreenScaffold
import com.example.ui.design.SecondaryButton
import com.example.ui.design.SectionHeader
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.TextActionButton
import com.example.ui.design.performConfirmHapticIfEnabled
import com.example.ui.design.performLightHapticIfEnabled
import com.example.ui.theme.LocalTransportColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.ui.i18n.transportUiStr
import com.example.ui.i18n.transportUiFmt

@OptIn(ExperimentalLayoutApi::class)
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
    boardingCounters: BoardingCounters = BoardingCounters(),
    timeProvider: TimeProvider = SystemTimeProvider,
    keepScreenOnEnabled: Boolean = true,
    isNetworkOnline: Boolean = true,
    busContractV11Enabled: Boolean = false,
    onSelectLiveStatus: (BusLiveStatusCode, BusLiveStatusNoteCode?) -> Unit = { _, _ -> },
    driverDisplayName: String = "",
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current
    val haptics = LocalHapticFeedback.current
    val vibrationEnabled = LocalVibrationEnabled.current
    val density = LocalDensity.current

    // Keep screen on ONLY while this screen is visible (no WakeLock used)
    if (keepScreenOnEnabled) {
        DisposableEffect(context) {
            val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
                .firstOrNull { it is Activity } as? Activity
            val window = activity?.window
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

    val coroutineScope = rememberCoroutineScope()
    val feedbackController = LocalFeedbackController.current
    var showEndConfirmDialog by remember { mutableStateOf(false) }
    var showEmergencyConfirmDialog by remember { mutableStateOf(false) }
    var isSendingEmergency by remember { mutableStateOf(false) }
    var isSendingDelay by remember { mutableStateOf(false) }

    val startedAt = tripState.startedAtMs ?: nowMs
    val elapsedSec = ((nowMs - startedAt) / 1000L).coerceAtLeast(0L)
    val elapsedFormatted = formatElapsedDuration(elapsedSec)
    val lastSentDisplay = remember(tripState.lastPingAtMs, nowMs) {
        IstDateClassifier.formatLastUpdated(tripState.lastPingAtMs, nowMs)
    }

    val isManualMode = tripState.tripMode == TripMode.MANUAL
    val nextUnreachedManualStop = remember(tripState.stops, tripState.manualStopOrdersReached, isManualMode) {
        if (isManualMode) {
            tripState.stops.firstOrNull { it.order !in tripState.manualStopOrdersReached }
        } else {
            null
        }
    }
    val nextStop = remember(tripState.stops, tripState.nextStopOrder, tripState.manualStopOrdersReached, isManualMode) {
        if (isManualMode) {
            tripState.stops.firstOrNull { it.order !in tripState.manualStopOrdersReached }
                ?: tripState.stops.lastOrNull()
        } else {
            tripState.stops.firstOrNull { it.order == tripState.nextStopOrder }
                ?: tripState.stops.firstOrNull()
        }
    }

    ScreenScaffold(
        modifier = modifier,
        topBar = {
            AppTopBar(
                title = strings.str(R.string.trip_running_title),
                subtitle = tripState.busName.ifBlank { tripState.busKey },
                onBack = onBack,
                backTestTag = "running_trip_back_button",
                showDemoChip = tripState.isDemoMode
            )
        },
        bottomBar = {
            FloatingActionBar(
                modifier = Modifier.semantics {
                    isTraversalGroup = true
                    traversalIndex = -1f
                }
            ) {
                if (accessState.isPausedForAccess && tripState.phase == TripLifecyclePhase.IDLE) {
                    SecondaryButton(
                        text = strings.str(R.string.action_back),
                        onClick = onBack,
                        isGiant = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("running_trip_close_button")
                    )
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val stackVertically = maxWidth < 300.dp || density.fontScale >= 1.65f
                        if (stackVertically) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(DesignTouch.runningTripButtonSpacing)
                            ) {
                                SecondaryButton(
                                    text = strings.str(R.string.running_focus_boarded_button),
                                    onClick = {
                                        haptics.performLightHapticIfEnabled(vibrationEnabled)
                                        onOpenBoarding()
                                    },
                                    isGiant = true,
                                    leadingIcon = Icons.AutoMirrored.Rounded.FactCheck,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .appTestTag("running_focus_boarded_button")
                                )
                                DestructiveButton(
                                    text = strings.str(R.string.end_trip_button),
                                    onClick = { showEndConfirmDialog = true },
                                    enabled = tripState.phase != TripLifecyclePhase.ENDING,
                                    isGiant = true,
                                    leadingIcon = Icons.Rounded.StopCircle,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .appTestTag("end_trip_button")
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(DesignTouch.runningTripButtonSpacing)
                            ) {
                                SecondaryButton(
                                    text = strings.str(R.string.running_focus_boarded_button),
                                    onClick = {
                                        haptics.performLightHapticIfEnabled(vibrationEnabled)
                                        onOpenBoarding()
                                    },
                                    isGiant = true,
                                    leadingIcon = Icons.AutoMirrored.Rounded.FactCheck,
                                    modifier = Modifier
                                        .weight(1f)
                                        .appTestTag("running_focus_boarded_button")
                                )
                                DestructiveButton(
                                    text = strings.str(R.string.end_trip_button),
                                    onClick = { showEndConfirmDialog = true },
                                    enabled = tripState.phase != TripLifecyclePhase.ENDING,
                                    isGiant = true,
                                    leadingIcon = Icons.Rounded.StopCircle,
                                    modifier = Modifier
                                        .weight(1f)
                                        .appTestTag("end_trip_button")
                                )
                            }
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
                contentPadding = PaddingValues(
                    start = DesignSpacing.screenMargin,
                    end = DesignSpacing.screenMargin,
                    top = DesignSpacing.md,
                    bottom = DesignSpacing.xl
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
            ) {
                if (!isNetworkOnline && !tripState.isDemoMode) {
                    item(key = "running_trip_offline_banner") {
                        OfflineBanner(
                            isVisible = true,
                            modifier = Modifier.appTestTag("running_trip_offline_banner")
                        )
                    }
                }
                // Status + Elapsed + Sync Chip Card (kept high-contrast, static, no shimmer, always above fold)
                item {
                    InfoCard(modifier = Modifier.appTestTag("running_status_card")) {
                        val elapsedBadge: @Composable () -> Unit = {
                            Surface(
                                shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 14),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Column(
                                    modifier = Modifier.padding(
                                        horizontal = DesignSpacing.md,
                                        vertical = DesignSpacing.sm
                                    ),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = strings.str(R.string.trip_elapsed_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = elapsedFormatted,
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                        if (density.fontScale >= 1.5f) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                            ) {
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
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                elapsedBadge()
                            }
                        } else {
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
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                elapsedBadge()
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
                                style = MaterialTheme.typography.bodyMedium,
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
                                    TripSyncChip.SENDING_OK -> StatusChip(
                                        text = strings.str(R.string.trip_chip_sending),
                                        icon = Icons.Rounded.CheckCircle,
                                        tone = StatusTone.SUCCESS
                                    )
                                    TripSyncChip.WAITING_NETWORK -> StatusChip(
                                        text = strings.str(R.string.trip_chip_waiting_network),
                                        icon = Icons.Rounded.CloudOff,
                                        tone = StatusTone.WARNING
                                    )
                                    TripSyncChip.GPS_WEAK -> StatusChip(
                                        text = strings.str(R.string.trip_chip_gps_weak),
                                        icon = Icons.Rounded.GpsNotFixed,
                                        tone = StatusTone.WARNING
                                    )
                                    TripSyncChip.BUDGET_REACHED -> StatusChip(
                                        text = strings.str(R.string.trip_chip_budget_reached),
                                        icon = Icons.Rounded.WarningAmber,
                                        tone = StatusTone.ERROR
                                    )
                                }
                            }

                            val freshnessTone = when {
                                tripState.lastPingAtMs == null -> StatusTone.NEUTRAL
                                else -> {
                                    val ageSec = ((nowMs - (tripState.lastPingAtMs ?: nowMs)) / 1000L).coerceAtLeast(0L)
                                    when {
                                        ageSec < 60L -> StatusTone.SUCCESS
                                        ageSec <= 180L -> StatusTone.WARNING
                                        else -> StatusTone.ERROR
                                    }
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                            ) {
                                StatusChip(
                                    text = if (tripState.lastPingAtMs == null) {
                                        strings.str(R.string.trip_last_sent_pending)
                                    } else {
                                        "${strings.str(R.string.trip_last_sent_label)} ${
                                            transportUiStr(strings.isHindi, lastSentDisplay.formattedTextHi, lastSentDisplay.formattedTextEn)
                                        }"
                                    },
                                    icon = Icons.Rounded.Schedule,
                                    tone = freshnessTone,
                                    modifier = Modifier.appTestTag("trip_gps_freshness_chip")
                                )
                                if (keepScreenOnEnabled) {
                                    StatusChip(
                                        text = transportUiStr(strings.isHindi, "स्क्रीन चालू", "Screen Awake"),
                                        icon = Icons.Rounded.CheckCircle,
                                        tone = StatusTone.INFO,
                                        modifier = Modifier.appTestTag("trip_keep_screen_on_chip")
                                    )
                                }
                            }

                            if (!tripState.hasStopCoordinates) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = strings.str(R.string.cd_info_icon),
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
                                    shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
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
                                        modifier = Modifier.padding(DesignSpacing.md)
                                    )
                                }
                            }
                        }
                    }
                }

                // High-contrast NEXT STOP Focus Hero Card
                if (nextStop != null) {
                    item {
                        InfoCard(
                            modifier = Modifier.appTestTag("running_next_stop_card"),
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        ) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.CenterVertically)
                                        .padding(end = DesignSpacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DirectionsBus,
                                        contentDescription = null, // decorative
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = strings.str(R.string.running_focus_next_stop_header),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.semantics { heading() }
                                    )
                                }
                                StatusChip(
                                    text = if (isManualMode) {
                                        strings.str(R.string.running_focus_manual_mode_label)
                                    } else {
                                        strings.str(R.string.running_focus_gps_live_label)
                                    },
                                    tone = if (isManualMode) StatusTone.INFO else StatusTone.SUCCESS
                                )
                            }

                            Text(
                                text = if (isManualMode && nextUnreachedManualStop == null) {
                                    strings.str(R.string.running_focus_all_stops_done)
                                } else {
                                    nextStop.stopName
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            if (!nextStop.plannedTime.isNullOrBlank() || boardingCounters.total > 0 || !isManualMode || tripState.stops.isNotEmpty()) {
                                val totalStops = tripState.stops.size.coerceAtLeast(1)
                                val completedCount = if (isManualMode) {
                                    tripState.manualStopOrdersReached.size.coerceIn(0, totalStops)
                                } else {
                                    val idx = tripState.stops.indexOfFirst { it.order == nextStop.order }
                                    (if (idx >= 0) idx else 0).coerceIn(0, totalStops)
                                }
                                val displayedStep = (completedCount + 1).coerceAtMost(totalStops)
                                val progressFraction = (completedCount.toFloat() / totalStops.toFloat()).coerceIn(0f, 1f)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .appTestTag("running_route_progress"),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                                    ) {
                                        Text(
                                            text = strings.str(R.string.running_stops_progress_fmt, displayedStep, totalStops),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        val distM = tripState.nearestStopDistanceM
                                        if (!isManualMode && distM != null && distM >= 0) {
                                            val etaMin = com.example.domain.StopEtaAndSafetyEngine.estimateRemainingMinutes(
                                                stopsRemaining = 0,
                                                distanceKm = distM / 1000.0
                                            )
                                            Text(
                                                text = strings.str(R.string.running_next_stop_distance_fmt, distM),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.appTestTag("running_next_stop_distance")
                                            )
                                            StatusChip(
                                                text = com.example.domain.StopEtaAndSafetyEngine.formatEtaChip(etaMin, strings.isHindi),
                                                icon = Icons.Rounded.Schedule,
                                                tone = StatusTone.INFO,
                                                modifier = Modifier.appTestTag("running_next_stop_eta")
                                            )
                                        }
                                    }
                                    androidx.compose.material3.LinearProgressIndicator(
                                        progress = { progressFraction },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                            ) {
                                if (!nextStop.plannedTime.isNullOrBlank()) {
                                    Text(
                                        text = nextStop.plannedTime.orEmpty(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = strings.str(R.string.students_count_label, nextStop.students.size),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            if (boardingCounters.total > 0) {
                                Text(
                                    text = strings.str(
                                        R.string.running_focus_children_waiting_fmt,
                                        boardingCounters.waiting,
                                        boardingCounters.boarded
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (nextUnreachedManualStop != null) {
                                Spacer(modifier = Modifier.heightIn(min = DesignSpacing.xs))
                                PrimaryButton(
                                    text = strings.str(R.string.running_focus_arrived_button),
                                    onClick = {
                                        haptics.performConfirmHapticIfEnabled(vibrationEnabled)
                                        onMarkManualStopReached(nextUnreachedManualStop.order)
                                    },
                                    isGiant = true,
                                    leadingIcon = Icons.Rounded.CheckCircle,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics { traversalIndex = -1.5f }
                                        .appTestTag("running_focus_arrived_button")
                                )
                            }
                        }
                    }
                }

                if (busContractV11Enabled &&
                    !isManualMode &&
                    tripState.phase == TripLifecyclePhase.RUNNING &&
                    !accessState.isPausedForAccess
                ) {
                    item(key = "trip_live_status_selector") {
                        TripLiveStatusSelector(
                            selectedStatus = tripState.liveStatusCode,
                            selectedNote = tripState.liveStatusNoteCode,
                            onSelectStatus = onSelectLiveStatus
                        )
                    }
                }

                // Quick Boarding shortcut preserved for compatibility
                item {
                    FilledTonalButton(
                        onClick = onOpenBoarding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = DesignTouch.maxContentWidth)
                            .heightIn(min = DesignTouch.minTarget)
                            .appTestTag("running_open_boarding_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.FactCheck, contentDescription = null /* decorative */)
                        Spacer(modifier = Modifier.width(DesignSpacing.sm))
                        Text(
                            text = strings.str(R.string.running_trip_boarding_button),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }

                val undoOrder = tripState.manualStopUndoOrder
                val undoValid = isManualMode && undoOrder != null &&
                    (tripState.manualStopUndoExpiresAtMs == null || nowMs <= tripState.manualStopUndoExpiresAtMs)
                if (undoValid) {
                    val undoStopName = tripState.stops.firstOrNull { it.order == undoOrder }?.stopName ?: "#$undoOrder"
                    item {
                        InfoCard(modifier = Modifier.appTestTag("manual_stop_undo_card")) {
                            if (density.fontScale >= 1.5f) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                                ) {
                                    Text(
                                        text = "${strings.str(R.string.trip_manual_stop_done)}: $undoStopName",
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    SecondaryButton(
                                        text = strings.str(R.string.trip_manual_undo),
                                        onClick = onUndoManualStop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .appTestTag("manual_stop_undo_button")
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${strings.str(R.string.trip_manual_stop_done)}: $undoStopName",
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(DesignSpacing.sm))
                                    SecondaryButton(
                                        text = strings.str(R.string.trip_manual_undo),
                                        onClick = onUndoManualStop,
                                        modifier = Modifier.appTestTag("manual_stop_undo_button")
                                    )
                                }
                            }
                        }
                    }
                }

                // Stop List with Visual Route Plot & Nearest Stop Highlighted
                if (tripState.stops.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = strings.str(R.string.todays_routes_title),
                            modifier = Modifier.appTestTag("running_stops_list_card")
                        )
                    }
                    item {
                        val effectiveReached = remember(
                            tripState.manualStopOrdersReached,
                            tripState.nearestStopOrder,
                            tripState.stops
                        ) {
                            if (tripState.manualStopOrdersReached.isNotEmpty()) {
                                tripState.manualStopOrdersReached
                            } else {
                                val targetOrder = tripState.nearestStopOrder
                                if (targetOrder != null) {
                                    tripState.stops.filter { it.order < targetOrder }.map { it.order }.toSet()
                                } else emptySet()
                            }
                        }
                        RouteMapCanvasCard(
                            stops = tripState.stops,
                            isHindi = strings.isHindi,
                            nextOrActiveOrder = if (isManualMode) nextUnreachedManualStop?.order else tripState.nearestStopOrder,
                            reachedOrders = effectiveReached
                        )
                    }
                    items(
                        count = tripState.stops.size,
                        key = { idx -> tripState.stops[idx].order }
                    ) { idx ->
                        val stop = tripState.stops[idx]
                        InfoCard {
                            if (isManualMode) {
                                val isReached = stop.order in tripState.manualStopOrdersReached
                                ManualStopRow(
                                    stop = stop,
                                    isReached = isReached,
                                    doneLabel = strings.str(R.string.trip_manual_stop_done),
                                    reachedButtonLabel = strings.str(R.string.trip_manual_reached_button, stop.stopName),
                                    onMarkReached = {
                                        haptics.performConfirmHapticIfEnabled(vibrationEnabled)
                                        onMarkManualStopReached(stop.order)
                                    }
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

                item {
                    val stopsRemainingCount = if (isManualMode) {
                        tripState.stops.count { it.order !in tripState.manualStopOrdersReached }
                    } else {
                        val activeOrder = tripState.nearestStopOrder
                        if (activeOrder != null) {
                            tripState.stops.count { it.order >= activeOrder }.coerceAtLeast(1)
                        } else {
                            tripState.stops.size.coerceAtLeast(1)
                        }
                    }
                    val distanceKmEst = tripState.nearestStopDistanceM?.let { it / 1000.0 }
                    QuickDelayBroadcastCard(
                        stopsRemaining = stopsRemainingCount,
                        distanceKm = distanceKmEst,
                        isBusy = isSendingDelay,
                        onSendPreset = { preset ->
                            val routeLabel = tripState.busName.ifBlank { tripState.busKey.ifBlank { "Bus" } }
                            val msg = preset.buildDispatchMessage(routeLabel, nextStop?.stopName ?: tripState.nearestStopName)
                            if (tripState.isDemoMode || tripState.orgId.isBlank()) {
                                feedbackController?.showSuccess(
                                    transportUiFmt(strings.isHindi, "देरी सूचना तैयार (डेमो): +{0} मि.", "Delay update logged (demo): +{0} min", preset.minutes)
                                )
                            } else {
                                isSendingDelay = true
                                coroutineScope.launch {
                                    val result = BusLiveRepository.publishDispatchMessage(
                                        orgId = tripState.orgId,
                                        routeTag = routeLabel,
                                        driverName = driverDisplayName.ifBlank { "Driver ${tripState.driverUid.takeLast(5)}".trim() },
                                        message = msg,
                                        context = context
                                    )
                                    isSendingDelay = false
                                    if (result.isSuccess) {
                                        feedbackController?.showSuccess(
                                            transportUiFmt(strings.isHindi, "देरी सूचना स्कूल डेस्क को भेजी गई।", "Delay alert (+{0} min) sent to School Office.", preset.minutes)
                                        )
                                    } else {
                                        feedbackController?.showError(
                                            transportUiStr(strings.isHindi, "देरी सूचना भेजने में त्रुटि।", "Failed to send delay update.")
                                        )
                                    }
                                }
                            }
                        }
                    )
                }

                item {
                    InfoCard(modifier = Modifier.appTestTag("running_emergency_dispatch_card")) {
                        Text(
                            text = transportUiStr(strings.isHindi, "आपातकालीन व ब्रेकडाउन डिस्पैच", "Emergency & Breakdown Dispatch"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = transportUiStr(strings.isHindi, "टायर पंचर, ट्रैफिक या वाहन खराबी पर तुरंत स्कूल कार्यालय को सचेत करें।", "Immediately alert School Office in case of vehicle breakdown, flat tyre, or major route blockage."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        DestructiveButton(
                            text = if (strings.isHindi) {
                                if (isSendingEmergency) "सूचना भेजी जा रही है…" else "आपातकालीन अलर्ट भेजें"
                            } else {
                                if (isSendingEmergency) "Sending Alert…" else "Broadcast Emergency / Breakdown"
                            },
                            leadingIcon = Icons.Rounded.WarningAmber,
                            enabled = !isSendingEmergency,
                            onClick = { showEmergencyConfirmDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("running_emergency_broadcast_button")
                        )
                    }
                }

                item {
                    EmergencyHelplinesPocketCard()
                }
            }
        }
    }

    if (showEndConfirmDialog) {
        if (unmarkedOrNotDroppedCount > 0) {
            AppDialog(
                onDismissRequest = { showEndConfirmDialog = false },
                modifier = Modifier.appTestTag("end_trip_unmarked_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = strings.str(R.string.cd_warning_icon),
                            tint = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = strings.str(R.string.end_trip_confirm_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .semantics { heading() }
                        )
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = strings.str(R.string.end_trip_unmarked_warning, unmarkedOrNotDroppedCount),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(DesignSpacing.md)
                        )
                    }
                    Text(
                        text = strings.str(R.string.end_trip_confirm_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)) {
                        PrimaryButton(
                            text = strings.str(R.string.end_trip_go_mark_button),
                            onClick = {
                                showEndConfirmDialog = false
                                onOpenBoarding()
                            },
                            leadingIcon = Icons.AutoMirrored.Rounded.FactCheck,
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("end_trip_go_mark_button")
                        )
                        DestructiveButton(
                            text = strings.str(R.string.end_trip_confirm_anyway),
                            onClick = {
                                showEndConfirmDialog = false
                                onEndTripConfirmed()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("dialog_confirm_button")
                        )
                        TextActionButton(
                            text = strings.str(R.string.action_cancel),
                            onClick = { showEndConfirmDialog = false },
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("dialog_cancel_button")
                        )
                    }
                }
            }
        } else {
            ConfirmDialog(
                title = strings.str(R.string.end_trip_confirm_title),
                message = strings.str(R.string.end_trip_confirm_message),
                confirmText = strings.str(R.string.end_trip_button),
                cancelText = strings.str(R.string.action_cancel),
                isDestructive = true,
                destructiveWarningSentence = strings.str(R.string.running_focus_end_destructive_warning),
                onConfirm = {
                    showEndConfirmDialog = false
                    onEndTripConfirmed()
                },
                onDismiss = { showEndConfirmDialog = false }
            )
        }
    }

    if (showEmergencyConfirmDialog) {
        ConfirmDialog(
            title = transportUiStr(strings.isHindi, "आपातकालीन / ब्रेकडाउन अलर्ट भेजें?", "Send Emergency / Breakdown Alert?"),
            message = transportUiStr(strings.isHindi, "यह स्कूल एडमिन डेस्क को तुरंत सूचित करेगा कि इस वाहन को मार्ग सहायता या बैकअप की आवश्यकता है।", "This alerts School Office immediately that this vehicle needs backup or delay assistance on route."),
            confirmText = transportUiStr(strings.isHindi, "अलर्ट भेजें", "Send Alert Now"),
            cancelText = strings.str(R.string.action_cancel),
            isDestructive = true,
            onConfirm = {
                showEmergencyConfirmDialog = false
                val routeLabel = tripState.busName.ifBlank { tripState.busKey.ifBlank { "Bus" } }
                val stopHint = tripState.nearestStopName?.takeIf { it.isNotBlank() }?.let { " Near $it." }.orEmpty()
                if (tripState.isDemoMode || tripState.orgId.isBlank()) {
                    feedbackController?.showSuccess(
                        transportUiStr(strings.isHindi, "आपातकालीन डिस्पैच अलर्ट तैयार (डेमो)।", "Emergency dispatch alert logged (demo preview)."),
                        isCritical = true
                    )
                } else {
                    isSendingEmergency = true
                    coroutineScope.launch {
                        val result = BusLiveRepository.publishDispatchMessage(
                            orgId = tripState.orgId,
                            routeTag = routeLabel,
                            driverName = driverDisplayName.ifBlank { "Driver ${tripState.driverUid.takeLast(5)}".trim() },
                            message = "URGENT BREAKDOWN / EMERGENCY ALERT on $routeLabel (${tripState.shift.name}).$stopHint Please contact driver or dispatch backup.",
                            context = context
                        )
                        isSendingEmergency = false
                        if (result.isSuccess) {
                            feedbackController?.showSuccess(
                                transportUiStr(strings.isHindi, "आपातकालीन सूचना स्कूल कार्यालय को भेजी गई।", "Emergency dispatch alert sent to School Office."),
                                isCritical = true
                            )
                        } else {
                            feedbackController?.showError(
                                transportUiStr(strings.isHindi, "अलर्ट भेजने में नेटवर्क त्रुटि।", "Failed to send emergency dispatch alert.")
                            )
                        }
                    }
                }
            },
            onDismiss = { showEmergencyConfirmDialog = false }
        )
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
        modifier = Modifier.semantics(mergeDescendants = true) {},
        shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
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
                    fontWeight = if (isNearest) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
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
        shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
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
                        fontWeight = if (isReached) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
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
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null /* decorative */)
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
