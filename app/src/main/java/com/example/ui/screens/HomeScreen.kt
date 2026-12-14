package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BoardingSyncDiagnostics
import com.example.data.DataSourceKind
import com.example.data.DriverAccessState
import com.example.data.DriverUiDataState
import com.example.data.TripHistoryDiagnostics
import com.example.data.TripSessionState
import com.example.domain.DriverChecksClassifier
import com.example.domain.ExpirySeverity
import com.example.domain.IstDateClassifier
import com.example.domain.ResolvedVehiclePlan
import com.example.domain.SystemTimeProvider
import com.example.domain.TimeProvider
import com.example.domain.VehicleCheckDisplay
import com.example.domain.VehicleCheckType
import com.example.domain.VehicleExpiryClassifier
import com.example.model.BusLiveSnapshot
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusSummary
import com.example.model.RouteShift
import com.example.model.TripMode
import com.example.ui.LocalAppStrings
import com.example.ui.RewardedGateDialogState
import com.example.ui.components.AccessInactiveTopBanner
import com.example.ui.components.DemoDataChip
import com.example.ui.components.DriverChecksCard
import com.example.ui.components.HomeBoardingAndHistoryCard
import com.example.ui.components.LogoLoadingCard
import com.example.ui.components.PillGroup
import com.example.ui.components.RewardedTripGateDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.TransportCard
import com.example.ui.components.VehiclePlanNoticesCard
import com.example.ui.components.VehiclePlanStatusChips
import com.example.ui.components.appTestTag
import com.example.ui.theme.LocalTransportColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    dataState: DriverUiDataState,
    selectedBus: BusSummary?,
    isDemoSource: Boolean,
    onSelectBus: (String) -> Unit,
    onNavigateAddBus: () -> Unit,
    onOpenStop: (routeIndex: Int, stopOrder: Int) -> Unit,
    onRetry: () -> Unit,
    onOpenLinkCheck: () -> Unit,
    onDismissRemovedNotice: () -> Unit,
    currentUid: String = "",
    tripState: TripSessionState = TripSessionState(),
    otherDriverRunningTrip: BusLiveSnapshot? = null,
    isCheckingLiveConflict: Boolean = false,
    isNetworkOnline: Boolean = true,
    onStartTripClick: (BusSummary, RouteShift) -> Unit = { _, _ -> },
    onViewRunningTrip: () -> Unit = {},
    onRecoverInterruptedTrip: () -> Unit = {},
    boardingDiagnostics: BoardingSyncDiagnostics = BoardingSyncDiagnostics(),
    tripHistoryDiagnostics: TripHistoryDiagnostics = TripHistoryDiagnostics(),
    onOpenBoarding: () -> Unit = {},
    onOpenTripHistory: () -> Unit = {},
    hasActiveOrgMembership: Boolean = true,
    pendingOrgName: String? = null,
    onNavigateJoinOrg: () -> Unit = {},
    onOpenWaitingStatus: () -> Unit = {},
    accessState: DriverAccessState = DriverAccessState(),
    onCheckAgainAccess: () -> Unit = {},
    resolvedPlan: ResolvedVehiclePlan = ResolvedVehiclePlan(),
    planGatingEnabled: Boolean = false,
    hasAdBannerBelow: Boolean = false,
    pendingRewardedGate: RewardedGateDialogState? = null,
    onWatchRewardedAd: () -> Unit = {},
    onContinueFailOpenGate: () -> Unit = {},
    onDismissRewardedGate: () -> Unit = {},
    timeProvider: TimeProvider = SystemTimeProvider,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current
    val nowMs = timeProvider.nowMs()

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        AccessInactiveTopBanner(
            isVisible = accessState.isPausedForAccess,
            isChecking = accessState.isCheckingAgain,
            onCheckAgain = onCheckAgainAccess
        )

        if (dataState.isLoading && dataState.buses.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                LogoLoadingCard(message = strings.str(R.string.loading_routes))
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .appTestTag("home_screen"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = if (hasAdBannerBelow) 184.dp else 112.dp
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                    text = strings.str(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isDemoSource || dataState.diagnostics.dataSourceKind == DataSourceKind.DEMO) {
                    Spacer(modifier = Modifier.width(8.dp))
                    DemoDataChip()
                }
            }
        }

        if (tripState.unclosedTripRecovery != null) {
            item {
                TransportCard(modifier = Modifier.appTestTag("trip_recovery_card")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = transportColors.warningContainer
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = strings.str(R.string.trip_recovery_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = strings.str(R.string.trip_recovery_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Button(
                        onClick = onRecoverInterruptedTrip,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .appTestTag("recover_end_trip_button")
                    ) {
                        Text(strings.str(R.string.trip_recovery_end_now))
                    }
                }
            }
        }

        if (!dataState.removedBusNoticeName.isNullOrBlank()) {
            item {
                TransportCard(modifier = Modifier.appTestTag("bus_removed_notice_card")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = strings.str(R.string.bus_removed_banner, dataState.removedBusNoticeName),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = onDismissRemovedNotice,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(strings.str(R.string.action_close))
                        }
                    }
                }
            }
        }

        if (dataState.failure != null && dataState.buses.isEmpty()) {
            item {
                val failure = dataState.failure
                TransportCard(modifier = Modifier.appTestTag("home_error_card")) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (strings.isHindi) failure.titleHi else failure.titleEn,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = if (strings.isHindi) failure.messageHi else failure.messageEn,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onRetry,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .appTestTag("retry_sync_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.str(R.string.action_retry))
                        }
                        OutlinedButton(
                            onClick = onOpenLinkCheck,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(strings.str(R.string.link_check_title))
                        }
                    }
                }
            }
        }

        if (dataState.buses.isEmpty() && dataState.failure == null) {
            if (!hasActiveOrgMembership) {
                item {
                    TransportCard(modifier = Modifier.appTestTag("home_join_school_card")) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsBus,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        if (!pendingOrgName.isNullOrBlank()) {
                            Text(
                                text = strings.str(R.string.home_pending_school_title, pendingOrgName),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = strings.str(R.string.home_pending_school_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onOpenWaitingStatus,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .appTestTag("home_view_approval_button")
                            ) {
                                Text(strings.str(R.string.home_view_approval_button))
                            }
                            OutlinedButton(
                                onClick = onNavigateJoinOrg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .appTestTag("home_join_school_button")
                            ) {
                                Text(strings.str(R.string.home_join_school_button))
                            }
                        } else {
                            Text(
                                text = strings.str(R.string.home_join_school_title),
                                style = MaterialTheme.typography.titleLarge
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
                                    .appTestTag("home_join_school_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.str(R.string.home_join_school_button))
                            }
                        }
                    }
                }
            } else {
                item {
                    TransportCard(modifier = Modifier.appTestTag("empty_bus_card")) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsBus,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = strings.str(R.string.no_bus_title),
                            style = MaterialTheme.typography.titleLarge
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
                                .appTestTag("empty_add_bus_button")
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

        if (dataState.buses.size > 1) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    dataState.buses.forEach { bus ->
                        val label = bus.busName.ifBlank { bus.busNumber.ifBlank { bus.busKey } }
                        FilterChip(
                            selected = selectedBus?.busKey == bus.busKey,
                            onClick = { onSelectBus(bus.busKey) },
                            label = {
                                Text(
                                    text = label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        if (selectedBus != null) {
            item {
                BusSummaryHeaderCard(
                    bus = selectedBus,
                    currentUid = currentUid,
                    isFromCache = dataState.isFromCache,
                    isDemoSource = isDemoSource,
                    tripState = tripState,
                    resolvedPlan = resolvedPlan,
                    planGatingEnabled = planGatingEnabled,
                    otherDriverRunningTrip = otherDriverRunningTrip,
                    isCheckingLiveConflict = isCheckingLiveConflict,
                    isNetworkOnline = isNetworkOnline,
                    nowMs = nowMs,
                    onAddBus = onNavigateAddBus,
                    showAddBusButton = hasActiveOrgMembership,
                    onStartTripClick = onStartTripClick,
                    onViewRunningTrip = onViewRunningTrip
                )
            }

            if (planGatingEnabled) {
                item {
                    VehiclePlanNoticesCard(
                        resolvedPlan = resolvedPlan,
                        planGatingEnabled = true
                    )
                }
            }

            val isLinkedDriver = currentUid.isNotBlank() && currentUid in selectedBus.driverUids
            if (isLinkedDriver) {
                item {
                    HomeBoardingAndHistoryCard(
                        diagnostics = boardingDiagnostics,
                        pendingTripsCount = tripHistoryDiagnostics.pendingTripsCount,
                        isNetworkOnline = isNetworkOnline || isDemoSource,
                        isLinkedDriver = true,
                        onOpenBoarding = onOpenBoarding,
                        onOpenHistory = onOpenTripHistory
                    )
                }
            }

            val checks = VehicleExpiryClassifier.classifyAll(selectedBus.vehicleChecks, nowMs)
            if (checks.isNotEmpty()) {
                item {
                    VehicleChecksCard(checks = checks)
                }
            }

            val driverChecks = DriverChecksClassifier.classifyAll(selectedBus.driverChecks, nowMs)
            if (driverChecks.isNotEmpty()) {
                item {
                    DriverChecksCard(checks = driverChecks)
                }
            }

            item {
                RoutesSection(
                    routes = selectedBus.routes,
                    onOpenStop = onOpenStop
                )
            }
        }
        }
    }

    if (pendingRewardedGate != null) {
        RewardedTripGateDialog(
            state = pendingRewardedGate,
            onWatchAd = onWatchRewardedAd,
            onContinueFailOpen = onContinueFailOpenGate,
            onDismiss = onDismissRewardedGate
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BusSummaryHeaderCard(
    bus: BusSummary,
    currentUid: String,
    isFromCache: Boolean,
    isDemoSource: Boolean,
    tripState: TripSessionState,
    resolvedPlan: ResolvedVehiclePlan,
    planGatingEnabled: Boolean,
    otherDriverRunningTrip: BusLiveSnapshot?,
    isCheckingLiveConflict: Boolean,
    isNetworkOnline: Boolean,
    nowMs: Long,
    onAddBus: () -> Unit,
    showAddBusButton: Boolean = true,
    onStartTripClick: (BusSummary, RouteShift) -> Unit,
    onViewRunningTrip: () -> Unit
) {
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current
    val lastUpdated = remember(bus.updatedAtMs, nowMs) {
        IstDateClassifier.formatLastUpdated(bus.updatedAtMs, nowMs)
    }
    val isLinkedDriver = currentUid.isNotBlank() && currentUid in bus.driverUids
    val needsShiftPicker = remember(bus.routes) {
        val nonEmpty = bus.routes.filter { it.stops.isNotEmpty() }
        nonEmpty.any { it.shift == RouteShift.BOTH } ||
            nonEmpty.map { it.shift }.distinct().size > 1
    }
    val defaultShift = remember(bus.routes) {
        val firstShift = bus.routes.firstOrNull { it.stops.isNotEmpty() }?.shift
        if (firstShift == RouteShift.MORNING || firstShift == RouteShift.EVENING) {
            firstShift
        } else {
            RouteShift.MORNING
        }
    }
    var selectedTripShift by remember(bus.busKey, defaultShift) { mutableStateOf(defaultShift) }

    TransportCard(modifier = Modifier.appTestTag("bus_summary_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = bus.busName.ifBlank { bus.busKey },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (bus.busNumber.isNotBlank()) {
                    Text(
                        text = bus.busNumber,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (bus.schoolDisplayName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = bus.schoolDisplayName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (showAddBusButton) {
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onAddBus,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .appTestTag("home_add_bus_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.str(R.string.add_another_bus),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        PillGroup {
            when (bus.status) {
                BusStatus.ACTIVE -> StatusPill(
                    text = strings.str(R.string.status_active),
                    icon = Icons.Rounded.CheckCircle,
                    containerColor = transportColors.successContainer,
                    contentColor = transportColors.onSuccessContainer
                )
                BusStatus.INACTIVE -> StatusPill(
                    text = strings.str(R.string.status_inactive),
                    icon = Icons.Rounded.PauseCircle,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
                BusStatus.UNKNOWN -> StatusPill(
                    text = strings.str(R.string.status_unknown),
                    icon = Icons.Rounded.Info,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isFromCache) {
                StatusPill(
                    text = strings.str(R.string.offline_cached_badge),
                    icon = Icons.Rounded.CloudOff,
                    containerColor = transportColors.warningContainer,
                    contentColor = transportColors.onWarningContainer
                )
            }

            if (lastUpdated.isStale48h) {
                StatusPill(
                    text = strings.str(R.string.stale_48h_badge),
                    icon = Icons.Rounded.WarningAmber,
                    containerColor = transportColors.warningContainer,
                    contentColor = transportColors.onWarningContainer
                )
            }
        }

        VehiclePlanStatusChips(
            resolvedPlan = resolvedPlan,
            planGatingEnabled = planGatingEnabled
        )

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
                text = "${strings.str(R.string.last_updated_prefix)} ${
                    if (strings.isHindi) lastUpdated.formattedTextHi else lastUpdated.formattedTextEn
                }",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (isLinkedDriver) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            if (tripState.isTripActiveOrStarting && tripState.busKey == bus.busKey) {
                Button(
                    onClick = onViewRunningTrip,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .appTestTag("view_running_trip_button")
                ) {
                    Icon(Icons.Rounded.DirectionsBus, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.str(R.string.view_running_trip_button))
                }
            } else {
                if (needsShiftPicker) {
                    Text(
                        text = strings.str(R.string.choose_trip_shift_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedTripShift == RouteShift.MORNING,
                            onClick = { selectedTripShift = RouteShift.MORNING },
                            label = { Text(strings.str(R.string.shift_morning)) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .appTestTag("trip_shift_morning_chip")
                        )
                        FilterChip(
                            selected = selectedTripShift == RouteShift.EVENING,
                            onClick = { selectedTripShift = RouteShift.EVENING },
                            label = { Text(strings.str(R.string.shift_evening)) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .appTestTag("trip_shift_evening_chip")
                        )
                    }
                }

                val isOtherTripActive = tripState.isTripActiveOrStarting && tripState.busKey != bus.busKey
                val isManualMode = planGatingEnabled && resolvedPlan.tripMode == TripMode.MANUAL
                val disabledReason = when {
                    bus.status != BusStatus.ACTIVE -> strings.str(R.string.trip_disabled_inactive)
                    !bus.hasAnyStops -> strings.str(R.string.trip_disabled_no_stops)
                    !isManualMode && !isDemoSource && !isNetworkOnline -> strings.str(R.string.trip_disabled_offline)
                    !isManualMode && otherDriverRunningTrip != null -> strings.str(R.string.trip_disabled_other_driver)
                    !isManualMode && isCheckingLiveConflict -> strings.str(R.string.trip_checking_status)
                    else -> null
                }

                Button(
                    onClick = { onStartTripClick(bus, selectedTripShift) },
                    enabled = disabledReason == null && !isOtherTripActive,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .appTestTag("start_trip_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.str(R.string.start_trip_button),
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                if (disabledReason != null) {
                    Text(
                        text = disabledReason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.appTestTag("start_trip_disabled_reason")
                    )
                }
            }
        }
    }
}

@Composable
private fun VehicleChecksCard(checks: List<VehicleCheckDisplay>) {
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current

    TransportCard(modifier = Modifier.appTestTag("vehicle_checks_card")) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = strings.str(R.string.vehicle_checks_title),
                style = MaterialTheme.typography.titleMedium
            )
        }

        checks.forEachIndexed { index, check ->
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            }
            val typeLabel = when (check.type) {
                VehicleCheckType.INSURANCE -> strings.str(R.string.doc_insurance)
                VehicleCheckType.FITNESS -> strings.str(R.string.doc_fitness)
                VehicleCheckType.PUC -> strings.str(R.string.doc_puc)
                VehicleCheckType.PERMIT -> strings.str(R.string.doc_permit)
            }
            val (statusText, icon, bgColor, fgColor) = when (check.severity) {
                ExpirySeverity.VALID -> Quad(
                    strings.str(R.string.expiry_valid),
                    Icons.Rounded.CheckCircle,
                    transportColors.successContainer,
                    transportColors.onSuccessContainer
                )
                ExpirySeverity.EXPIRING_SOON -> Quad(
                    if (check.daysDelta == 0) strings.str(R.string.expiry_today)
                    else strings.str(R.string.expiry_soon_days, check.daysDelta),
                    Icons.Rounded.WarningAmber,
                    transportColors.warningContainer,
                    transportColors.onWarningContainer
                )
                ExpirySeverity.EXPIRED -> Quad(
                    strings.str(R.string.expiry_expired),
                    Icons.Rounded.ErrorOutline,
                    MaterialTheme.colorScheme.errorContainer,
                    MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = typeLabel,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = check.formattedDate,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = statusText,
                    icon = icon,
                    containerColor = bgColor,
                    contentColor = fgColor
                )
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutesSection(
    routes: List<BusRoute>,
    onOpenStop: (routeIndex: Int, stopOrder: Int) -> Unit
) {
    val strings = LocalAppStrings.current
    var selectedRouteIdx by remember(routes) { mutableIntStateOf(0) }
    val safeIndex = selectedRouteIdx.coerceIn(0, (routes.size - 1).coerceAtLeast(0))

    TransportCard(modifier = Modifier.appTestTag("routes_card")) {
        Text(
            text = strings.str(R.string.todays_routes_title),
            style = MaterialTheme.typography.titleMedium
        )

        if (routes.isEmpty()) {
            Text(
                text = strings.str(R.string.no_stops_in_route),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@TransportCard
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            routes.forEachIndexed { idx, route ->
                val shiftLabel = when (route.shift) {
                    RouteShift.MORNING -> strings.str(R.string.shift_morning)
                    RouteShift.EVENING -> strings.str(R.string.shift_evening)
                    RouteShift.BOTH -> strings.str(R.string.shift_both)
                }
                FilterChip(
                    selected = safeIndex == idx,
                    onClick = { selectedRouteIdx = idx },
                    label = {
                        Text(
                            text = shiftLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .appTestTag("shift_tab_$idx")
                )
            }
        }

        val currentRoute = routes[safeIndex]
        Text(
            text = currentRoute.routeName,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = strings.str(R.string.stops_count_label, currentRoute.stops.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (currentRoute.stops.isEmpty()) {
            Text(
                text = strings.str(R.string.no_stops_in_route),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                currentRoute.stops.forEach { stop ->
                    StopRowItem(
                        stop = stop,
                        onClick = { onOpenStop(safeIndex, stop.order) }
                    )
                }
            }
        }
    }
}

@Composable
private fun StopRowItem(
    stop: BusStop,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .appTestTag("stop_row_${stop.order}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier.size(34.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = stop.order.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stop.stopName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!stop.plannedTime.isNullOrBlank()) {
                        Text(
                            text = stop.plannedTime,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = strings.str(R.string.students_count_label, stop.students.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = stop.stopName,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
