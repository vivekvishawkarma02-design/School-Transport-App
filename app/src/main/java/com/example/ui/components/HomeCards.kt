package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PinDrop
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DriverUiDataState
import com.example.data.PersistedActiveTrip
import com.example.data.TripSessionState
import com.example.domain.IstDateClassifier
import com.example.domain.ResolvedVehiclePlan
import com.example.model.BusLiveSnapshot
import com.example.model.BusStatus
import com.example.model.BusSummary
import com.example.model.BusTripSummary
import com.example.model.RouteShift
import com.example.model.TripMode
import com.example.ui.LocalAppStrings
import com.example.ui.design.DesignSpacing
import com.example.ui.design.DesignTouch
import com.example.ui.design.DestructiveButton
import com.example.ui.design.EmptyReason
import com.example.ui.design.EmptyState
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.ScreenState
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatCard
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemovedBusNoticeCard(
    busName: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    InfoCard(modifier = modifier.appTestTag("bus_removed_notice_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = strings.str(R.string.cd_info_icon),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = strings.str(R.string.bus_removed_banner, busName),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            SecondaryButton(
                text = strings.str(R.string.action_close),
                onClick = onDismiss
            )
        }
    }
}

@Composable
fun HomeUnjoinedOrEmptyCard(
    state: ScreenState,
    onNavigateJoinOrg: () -> Unit,
    onOpenWaitingStatus: () -> Unit,
    onNavigateAddBus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    when (state) {
        is ScreenState.WaitingApproval -> {
            val orgLabel = state.orgName.orEmpty()
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .widthIn(max = DesignTouch.maxContentWidth)
                    .appTestTag("home_join_school_card"),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
            ) {
                EmptyState(
                    icon = Icons.Rounded.Schedule,
                    title = if (orgLabel.isNotBlank()) {
                        strings.str(R.string.home_pending_school_title, orgLabel)
                    } else {
                        strings.str(R.string.boarding_waiting_approval_title)
                    },
                    message = strings.str(R.string.home_pending_school_subtitle),
                    actionLabel = strings.str(R.string.home_view_approval_button),
                    onAction = onOpenWaitingStatus,
                    actionTestTag = "home_view_approval_button"
                )
                SecondaryButton(
                    text = strings.str(R.string.home_join_school_button),
                    onClick = onNavigateJoinOrg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("home_join_school_button")
                )
            }
        }
        ScreenState.Empty(EmptyReason.NO_SCHOOL_JOINED) -> {
            EmptyState(
                icon = Icons.Rounded.DirectionsBus,
                title = strings.str(R.string.home_join_school_title),
                message = strings.str(R.string.home_join_school_subtitle),
                actionLabel = strings.str(R.string.home_join_school_button),
                onAction = onNavigateJoinOrg,
                actionTestTag = "home_join_school_button",
                modifier = modifier.appTestTag("home_join_school_card")
            )
        }
        else -> {
            EmptyState(
                icon = Icons.Rounded.DirectionsBus,
                title = strings.str(R.string.no_bus_title),
                message = strings.str(R.string.no_bus_subtitle),
                actionLabel = strings.str(R.string.add_bus_button),
                onAction = onNavigateAddBus,
                actionTestTag = "empty_add_bus_button",
                modifier = modifier.appTestTag("empty_bus_card")
            )
        }
    }
}

@Composable
fun HomeQuickStatsRow(
    selectedBus: BusSummary,
    lastTripSummary: BusTripSummary?,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val fontScale = LocalDensity.current.fontScale
    val totalChildren = remember(selectedBus) {
        selectedBus.routes.flatMap { it.stops }.flatMap { it.students }.distinctBy { it.childKey }.size
    }
    val totalStops = remember(selectedBus) {
        selectedBus.routes.sumOf { it.stops.size }
    }
    val lastTripValue = remember(lastTripSummary, strings.isHindi) {
        if (lastTripSummary == null) {
            strings.str(R.string.home_stat_no_trip_yet)
        } else {
            strings.str(R.string.trip_history_distance_km, lastTripSummary.distanceKm)
        }
    }

    if (fontScale >= 1.4f) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .widthIn(max = DesignTouch.maxContentWidth),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            StatCard(
                label = strings.str(R.string.home_stat_children),
                value = totalChildren.toString(),
                icon = Icons.Rounded.Groups,
                modifier = Modifier
                    .fillMaxWidth()
                    .appTestTag("home_stat_children")
            )
            StatCard(
                label = strings.str(R.string.home_stat_stops),
                value = totalStops.toString(),
                icon = Icons.Rounded.PinDrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .appTestTag("home_stat_stops")
            )
            StatCard(
                label = strings.str(R.string.home_stat_last_trip),
                value = lastTripValue,
                icon = Icons.Rounded.History,
                modifier = Modifier
                    .fillMaxWidth()
                    .appTestTag("home_stat_last_trip")
            )
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .widthIn(max = DesignTouch.maxContentWidth),
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            StatCard(
                label = strings.str(R.string.home_stat_children),
                value = totalChildren.toString(),
                icon = Icons.Rounded.Groups,
                modifier = Modifier
                    .weight(1f)
                    .appTestTag("home_stat_children")
            )
            StatCard(
                label = strings.str(R.string.home_stat_stops),
                value = totalStops.toString(),
                icon = Icons.Rounded.PinDrop,
                modifier = Modifier
                    .weight(1f)
                    .appTestTag("home_stat_stops")
            )
            StatCard(
                label = strings.str(R.string.home_stat_last_trip),
                value = lastTripValue,
                icon = Icons.Rounded.History,
                modifier = Modifier
                    .weight(1f)
                    .appTestTag("home_stat_last_trip")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BusSummaryHeaderCard(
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

    val stackHeaderButton = LocalDensity.current.fontScale >= 1.3f

    InfoCard(modifier = Modifier.appTestTag("bus_summary_card")) {
        val busIdentity: @Composable (Modifier) -> Unit = { colModifier ->
            Column(modifier = colModifier) {
                Text(
                    text = bus.busName.ifBlank { bus.busKey },
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
                if (bus.busNumber.isNotBlank()) {
                    Text(
                        text = bus.busNumber,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (bus.schoolDisplayName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = bus.schoolDisplayName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (stackHeaderButton) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
            ) {
                busIdentity(Modifier.fillMaxWidth())
                if (showAddBusButton) {
                    SecondaryButton(
                        text = strings.str(R.string.add_another_bus),
                        onClick = onAddBus,
                        leadingIcon = Icons.Rounded.Add,
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("home_add_bus_button")
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                busIdentity(Modifier.weight(1f))
                if (showAddBusButton) {
                    Spacer(modifier = Modifier.width(DesignSpacing.sm))
                    SecondaryButton(
                        text = strings.str(R.string.add_another_bus),
                        onClick = onAddBus,
                        leadingIcon = Icons.Rounded.Add,
                        modifier = Modifier.appTestTag("home_add_bus_button")
                    )
                }
            }
        }

        PillGroup {
            when (bus.status) {
                BusStatus.ACTIVE -> StatusChip(
                    text = strings.str(R.string.status_active),
                    icon = Icons.Rounded.CheckCircle,
                    tone = StatusTone.SUCCESS
                )
                BusStatus.INACTIVE -> StatusChip(
                    text = strings.str(R.string.status_inactive),
                    icon = Icons.Rounded.PauseCircle,
                    tone = StatusTone.ERROR
                )
                BusStatus.UNKNOWN -> StatusChip(
                    text = strings.str(R.string.status_unknown),
                    icon = Icons.Rounded.Info,
                    tone = StatusTone.NEUTRAL
                )
            }

            if (isFromCache) {
                StatusChip(
                    text = strings.str(R.string.offline_cached_badge),
                    icon = Icons.Rounded.CloudOff,
                    tone = StatusTone.WARNING
                )
            }

            if (lastUpdated.isStale48h) {
                StatusChip(
                    text = strings.str(R.string.stale_48h_badge),
                    icon = Icons.Rounded.WarningAmber,
                    tone = StatusTone.WARNING
                )
            }

            val compCounts = remember(bus.vehicleChecks, bus.driverChecks, nowMs) {
                ComplianceVaultHelper.summarize(bus.vehicleChecks, bus.driverChecks, nowMs)
            }
            if (compCounts.expiredCount > 0) {
                StatusChip(
                    text = if (strings.isHindi) {
                        "${compCounts.expiredCount} दस्तावेज़ समाप्त"
                    } else {
                        "${compCounts.expiredCount} Docs Expired"
                    },
                    icon = Icons.Rounded.WarningAmber,
                    tone = StatusTone.ERROR
                )
            } else if (compCounts.expiringSoonCount > 0) {
                StatusChip(
                    text = if (strings.isHindi) {
                        "${compCounts.expiringSoonCount} दस्तावेज़ जल्द समाप्त"
                    } else {
                        "${compCounts.expiringSoonCount} Docs Due Soon"
                    },
                    icon = Icons.Rounded.WarningAmber,
                    tone = StatusTone.WARNING
                )
            }
        }

        VehiclePlanStatusChips(
            resolvedPlan = resolvedPlan,
            planGatingEnabled = planGatingEnabled
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null, // decorative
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
                PrimaryButton(
                    text = strings.str(R.string.view_running_trip_button),
                    onClick = onViewRunningTrip,
                    leadingIcon = Icons.Rounded.DirectionsBus,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { traversalIndex = -1f }
                        .appTestTag("view_running_trip_button")
                )
            } else {
                if (needsShiftPicker) {
                    Text(
                        text = strings.str(R.string.choose_trip_shift_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                    ) {
                        val morningSelected = selectedTripShift == RouteShift.MORNING
                        val morningState = strings.str(
                            if (morningSelected) R.string.a11y_state_selected else R.string.a11y_state_not_selected
                        )
                        FilterChip(
                            selected = morningSelected,
                            onClick = { selectedTripShift = RouteShift.MORNING },
                            label = { Text(strings.str(R.string.shift_morning), maxLines = 2) },
                            modifier = Modifier
                                .heightIn(min = DesignTouch.minTarget)
                                .semantics { stateDescription = morningState }
                                .appTestTag("trip_shift_morning_chip")
                        )
                        val eveningSelected = selectedTripShift == RouteShift.EVENING
                        val eveningState = strings.str(
                            if (eveningSelected) R.string.a11y_state_selected else R.string.a11y_state_not_selected
                        )
                        FilterChip(
                            selected = eveningSelected,
                            onClick = { selectedTripShift = RouteShift.EVENING },
                            label = { Text(strings.str(R.string.shift_evening), maxLines = 2) },
                            modifier = Modifier
                                .heightIn(min = DesignTouch.minTarget)
                                .semantics { stateDescription = eveningState }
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

                PrimaryButton(
                    text = strings.str(R.string.start_trip_button),
                    onClick = { onStartTripClick(bus, selectedTripShift) },
                    enabled = disabledReason == null && !isOtherTripActive,
                    leadingIcon = Icons.Rounded.PlayArrow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { traversalIndex = -1f }
                        .appTestTag("start_trip_button")
                )

                if (disabledReason != null) {
                    Text(
                        text = disabledReason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .semantics { liveRegion = LiveRegionMode.Polite }
                            .appTestTag("start_trip_disabled_reason")
                    )
                }
            }
        }
    }
}
