package com.example.ui.design

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import com.example.ui.i18n.transportUiStr
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.TripSessionState
import com.example.domain.ExpirySeverity
import com.example.domain.IstDateClassifier
import com.example.domain.ResolvedVehiclePlan
import com.example.domain.StopEtaAndSafetyEngine
import com.example.domain.VehicleExpiryClassifier
import com.example.model.BusLiveSnapshot
import com.example.model.BusStatus
import com.example.model.BusSummary
import com.example.model.RouteShift
import com.example.model.TripMode
import com.example.ui.LocalAppStrings
import com.example.ui.RewardedGateDialogState
import com.example.ui.components.DriverSafetyReadinessCard
import com.example.ui.components.DriverVehicleLogSheet
import com.example.ui.components.EmergencyHelplinesPocketCard
import com.example.ui.components.RewardedTripGateDialog
import com.example.ui.components.VehiclePlanNoticesCard
import com.example.ui.components.VehiclePlanStatusChips
import com.example.ui.components.appTestTag
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.UiPreferencesStore
import com.example.ui.theme.LocalTransportArchPalette
import com.example.ui.theme.LocalTransportArchSpec
import com.example.ui.theme.LocalTransportColors
import com.example.ui.theme.TransportNavChrome
import com.example.ui.theme.transportCardChrome
import com.example.ui.theme.transportNavBarShape
import com.example.ui.theme.transportNavIndicatorShape
import com.example.ui.i18n.transportUiFmt

enum class MainNavTab {
    HOME,
    TRIP,
    CHILDREN,
    HISTORY,
    SETTINGS
}

fun transportEnterTransition(reduceMotion: Boolean, slidePx: Int): EnterTransition =
    if (reduceMotion) {
        fadeIn(tween(DesignMotion.MICRO_MS))
    } else {
        fadeIn(tween(DesignMotion.SCREEN_TRANSITION_MS)) +
            slideInHorizontally(tween(DesignMotion.SCREEN_TRANSITION_MS)) { slidePx }
    }

fun transportExitTransition(reduceMotion: Boolean, slidePx: Int): ExitTransition =
    if (reduceMotion) {
        fadeOut(tween(DesignMotion.MICRO_MS))
    } else {
        fadeOut(tween(DesignMotion.SCREEN_TRANSITION_MS)) +
            slideOutHorizontally(tween(DesignMotion.SCREEN_TRANSITION_MS)) { -slidePx / 2 }
    }

fun transportPopEnterTransition(reduceMotion: Boolean, slidePx: Int): EnterTransition =
    if (reduceMotion) {
        fadeIn(tween(DesignMotion.MICRO_MS))
    } else {
        fadeIn(tween(DesignMotion.SCREEN_TRANSITION_MS)) +
            slideInHorizontally(tween(DesignMotion.SCREEN_TRANSITION_MS)) { -slidePx / 2 }
    }

fun transportPopExitTransition(reduceMotion: Boolean, slidePx: Int): ExitTransition =
    if (reduceMotion) {
        fadeOut(tween(DesignMotion.MICRO_MS))
    } else {
        fadeOut(tween(DesignMotion.SCREEN_TRANSITION_MS)) +
            slideOutHorizontally(tween(DesignMotion.SCREEN_TRANSITION_MS)) { slidePx }
    }

@Composable
fun TransportFiveTabBottomBar(
    selectedTab: MainNavTab,
    isTripActive: Boolean,
    onSelectTab: (MainNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current
    val archSpec = LocalTransportArchSpec.current
    val archPalette = LocalTransportArchPalette.current
    val isFloating = archSpec.floatingBottomBarPreferred

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (!isFloating) Modifier.background(archPalette.navBg) else Modifier)
            .navigationBarsPadding()
            .padding(
                horizontal = if (isFloating) DesignSpacing.md else 0.dp,
                vertical = if (isFloating) DesignSpacing.sm else 0.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = DesignTouch.maxContentWidth)
                .then(if (isFloating) Modifier.transportCardChrome(archSpec, archPalette) else Modifier)
                .appTestTag("floating_bottom_bar"),
            shape = transportNavBarShape(archSpec),
            color = transportColors.floatingBarSurface,
            border = BorderStroke(archSpec.borderWidthDp.dp, transportColors.floatingBarBorder),
            tonalElevation = if (isFloating && archSpec.offsetShadowDp == 0f) DesignElevation.level3 else DesignElevation.level0,
            shadowElevation = if (isFloating && archSpec.offsetShadowDp == 0f) DesignElevation.level3 else DesignElevation.level0
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignSpacing.xs, vertical = DesignSpacing.xs),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FiveTabItem(
                    label = strings.str(R.string.nav_home),
                    icon = Icons.Rounded.Home,
                    selected = selectedTab == MainNavTab.HOME,
                    badgeDot = false,
                    testTag = "nav_tab_home",
                    onClick = { onSelectTab(MainNavTab.HOME) },
                    modifier = Modifier.weight(1f)
                )
                FiveTabItem(
                    label = strings.str(R.string.nav_trip),
                    icon = Icons.Rounded.DirectionsBus,
                    selected = selectedTab == MainNavTab.TRIP,
                    badgeDot = isTripActive,
                    testTag = "nav_tab_trip",
                    onClick = { onSelectTab(MainNavTab.TRIP) },
                    modifier = Modifier.weight(1f)
                )
                FiveTabItem(
                    label = strings.str(R.string.nav_children),
                    icon = Icons.Rounded.Groups,
                    selected = selectedTab == MainNavTab.CHILDREN,
                    badgeDot = false,
                    testTag = "nav_tab_students",
                    onClick = { onSelectTab(MainNavTab.CHILDREN) },
                    modifier = Modifier.weight(1f)
                )
                FiveTabItem(
                    label = strings.str(R.string.nav_history),
                    icon = Icons.Rounded.History,
                    selected = selectedTab == MainNavTab.HISTORY,
                    badgeDot = false,
                    testTag = "nav_tab_history",
                    onClick = { onSelectTab(MainNavTab.HISTORY) },
                    modifier = Modifier.weight(1f)
                )
                FiveTabItem(
                    label = strings.str(R.string.nav_settings),
                    icon = Icons.Rounded.Settings,
                    selected = selectedTab == MainNavTab.SETTINGS,
                    badgeDot = false,
                    testTag = "nav_tab_settings",
                    onClick = { onSelectTab(MainNavTab.SETTINGS) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun FiveTabItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badgeDot: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val transportColors = LocalTransportColors.current
    val archSpec = LocalTransportArchSpec.current
    val archPalette = LocalTransportArchPalette.current
    val isUnderlineMode = archSpec.navChrome == TransportNavChrome.LEDGER_DOCK ||
        archSpec.navChrome == TransportNavChrome.SWISS_RULE_BAR ||
        archSpec.navChrome == TransportNavChrome.HORIZON_NOTCH_BAR ||
        archSpec.navChrome == TransportNavChrome.FOLIO_TABS_BAR
    val itemShape = transportNavIndicatorShape(archSpec)
    val containerColor = when {
        selected && isUnderlineMode -> archPalette.primary.copy(alpha = 0.12f)
        selected -> archPalette.navIndicator
        else -> Color.Transparent
    }
    val contentColor = if (selected) {
        archPalette.onPrimaryContainer
    } else {
        archPalette.textSecondary
    }

    val strings = LocalAppStrings.current
    val baseState = strings.str(
        if (selected) R.string.a11y_state_selected else R.string.a11y_state_not_selected
    )
    val tabStateDesc = if (badgeDot) {
        "$baseState, ${strings.str(R.string.a11y_trip_active_badge)}"
    } else {
        baseState
    }

    Surface(
        modifier = modifier
            .heightIn(min = DesignTouch.minTarget)
            .pressScale(interactionSource)
            .clip(itemShape)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                role = Role.Tab,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {
                stateDescription = tabStateDesc
            }
            .appTestTag(testTag),
        shape = itemShape,
        color = containerColor,
        border = if (selected && (archSpec.navChrome == TransportNavChrome.COMIC_POP_DOCK || archSpec.navChrome == TransportNavChrome.CYBER_HUD_BAR)) {
            BorderStroke(1.5.dp, archPalette.border)
        } else null
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(22.dp)
                )
                if (badgeDot) {
                    Surface(
                        modifier = Modifier
                            .size(8.dp)
                            .align(Alignment.TopEnd),
                        shape = com.example.ui.theme.transportShapeFor(archSpec, 999),
                        color = transportColors.success
                    ) {}
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = 2,
                softWrap = true,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TripHubScreen(
    selectedBus: BusSummary?,
    isDemoSource: Boolean,
    currentUid: String,
    tripState: TripSessionState,
    otherDriverRunningTrip: BusLiveSnapshot?,
    isCheckingLiveConflict: Boolean,
    isNetworkOnline: Boolean,
    resolvedPlan: ResolvedVehiclePlan,
    planGatingEnabled: Boolean,
    hasAdBannerBelow: Boolean,
    pendingRewardedGate: RewardedGateDialogState?,
    onStartTripClick: (BusSummary, RouteShift) -> Unit,
    onViewRunningTrip: () -> Unit,
    onOpenBoarding: () -> Unit,
    onGoHome: () -> Unit,
    onWatchRewardedAd: () -> Unit,
    onContinueFailOpenGate: () -> Unit,
    onDismissRewardedGate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val bottomPadding = if (hasAdBannerBelow) 168.dp else 108.dp
    var showVehicleLogSheet by remember { mutableStateOf(false) }

    if (pendingRewardedGate != null) {
        RewardedTripGateDialog(
            state = pendingRewardedGate,
            onWatchAd = onWatchRewardedAd,
            onContinueFailOpen = onContinueFailOpenGate,
            onDismiss = onDismissRewardedGate
        )
    }

    ScreenScaffold(
        modifier = modifier.appTestTag("trip_hub_screen"),
        topBar = {
            AppTopBar(
                title = strings.str(R.string.trip_tab_title),
                showDemoChip = isDemoSource
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    PaddingValues(
                        start = DesignSpacing.screenMargin,
                        end = DesignSpacing.screenMargin,
                        top = innerPadding.calculateTopPadding() + DesignSpacing.md,
                        bottom = bottomPadding
                    )
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
        ) {
            if (!isNetworkOnline && !isDemoSource) {
                OfflineBanner(isVisible = true)
            }
            if (selectedBus == null) {
                EmptyState(
                    icon = Icons.Rounded.DirectionsBus,
                    title = strings.str(R.string.no_bus_title),
                    message = strings.str(R.string.trip_tab_no_bus_hint),
                    actionLabel = strings.str(R.string.trip_tab_go_home_button),
                    onAction = onGoHome,
                    actionTestTag = "trip_hub_go_home_button"
                )
            } else {
                InfoCard {
                    Text(
                        text = strings.str(R.string.trip_tab_active_bus),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = selectedBus.busName.ifBlank { selectedBus.busKey },
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (selectedBus.schoolDisplayName.isNotBlank()) {
                        Text(
                            text = selectedBus.schoolDisplayName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    VehiclePlanStatusChips(
                        resolvedPlan = resolvedPlan,
                        planGatingEnabled = planGatingEnabled
                    )
                }

                VehiclePlanNoticesCard(
                    resolvedPlan = resolvedPlan,
                    planGatingEnabled = planGatingEnabled
                )

                val thisBusRunning = tripState.isTripActiveOrStarting && tripState.busKey == selectedBus.busKey
                if (thisBusRunning) {
                    InfoCard {
                        PrimaryButton(
                            text = strings.str(R.string.trip_tab_view_running),
                            onClick = onViewRunningTrip,
                            isGiant = true,
                            leadingIcon = Icons.Rounded.DirectionsBus,
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("trip_hub_resume_button")
                        )
                        SecondaryButton(
                            text = strings.str(R.string.trip_tab_open_boarding),
                            onClick = onOpenBoarding,
                            leadingIcon = Icons.Rounded.Groups,
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("trip_hub_boarding_button")
                        )
                    }
                } else {
                    val availableShifts = remember(selectedBus) {
                        val s = selectedBus.routes.map { it.shift }.distinct()
                        if (s.isEmpty()) listOf(RouteShift.MORNING) else s
                    }
                    var chosenShift by rememberSaveable(selectedBus.busKey) {
                        mutableStateOf(availableShifts.first())
                    }
                    if (chosenShift !in availableShifts) {
                        chosenShift = availableShifts.first()
                    }
                    val isLinkedDriver = currentUid.isNotBlank() && currentUid in selectedBus.driverUids
                    val isOtherTripActive = tripState.isTripActiveOrStarting && tripState.busKey != selectedBus.busKey
                    val isManualMode = planGatingEnabled && resolvedPlan.tripMode == TripMode.MANUAL
                    val disabledReason = when {
                        !isLinkedDriver -> transportUiStr(strings.isHindi, "आप इस बस के लिए असाइन नहीं हैं।", "You are not assigned to this bus.")
                        selectedBus.status != BusStatus.ACTIVE -> strings.str(R.string.trip_disabled_inactive)
                        !selectedBus.hasAnyStops -> strings.str(R.string.trip_disabled_no_stops)
                        !isManualMode && !isDemoSource && !isNetworkOnline -> strings.str(R.string.trip_disabled_offline)
                        !isManualMode && otherDriverRunningTrip != null -> strings.str(R.string.trip_disabled_other_driver)
                        !isManualMode && isCheckingLiveConflict -> strings.str(R.string.trip_checking_status)
                        isOtherTripActive -> strings.str(R.string.trip_disabled_other_bus_active)
                        else -> null
                    }

                    InfoCard {
                        if (availableShifts.size > 1) {
                            Text(
                                text = strings.str(R.string.choose_trip_shift_label),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
                                verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                            ) {
                                availableShifts.forEach { shift ->
                                    val shiftLabel = when (shift) {
                                        RouteShift.MORNING -> strings.str(R.string.shift_morning)
                                        RouteShift.EVENING -> strings.str(R.string.shift_evening)
                                        RouteShift.BOTH -> strings.str(R.string.shift_both)
                                    }
                                    val isSelected = chosenShift == shift
                                    val chipState = strings.str(
                                        if (isSelected) R.string.a11y_state_selected else R.string.a11y_state_not_selected
                                    )
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { chosenShift = shift },
                                        label = {
                                            Text(
                                                text = shiftLabel,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier
                                            .heightIn(min = DesignTouch.minTarget)
                                            .semantics { stateDescription = chipState }
                                    )
                                }
                            }
                        }

                        if (disabledReason != null) {
                            Text(
                                text = disabledReason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        PrimaryButton(
                            text = strings.str(R.string.start_trip_button),
                            onClick = { onStartTripClick(selectedBus, chosenShift) },
                            enabled = disabledReason == null && !isCheckingLiveConflict,
                            isLoading = isCheckingLiveConflict,
                            isGiant = true,
                            leadingIcon = Icons.Rounded.PlayArrow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("trip_hub_start_button")
                        )

                        SecondaryButton(
                            text = strings.str(R.string.trip_tab_open_boarding),
                            onClick = onOpenBoarding,
                            leadingIcon = Icons.Rounded.Groups,
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("trip_hub_boarding_button")
                        )
                    }
                }

                val nowMs = System.currentTimeMillis()
                val todayIso = remember(nowMs / 60_000L) { IstDateClassifier.todayIst(nowMs).toIsoString() }
                val vehicleChecks = remember(selectedBus.vehicleChecks, todayIso) {
                    VehicleExpiryClassifier.classifyAll(selectedBus.vehicleChecks, nowMs)
                }
                val driverChecks = remember(selectedBus.driverChecks, todayIso) {
                    com.example.domain.DriverChecksClassifier.classifyAll(selectedBus.driverChecks, nowMs)
                }
                val validChecks = vehicleChecks.count { it.severity != ExpirySeverity.EXPIRED } +
                    driverChecks.count { it.severity != ExpirySeverity.EXPIRED }
                val totalChecks = vehicleChecks.size + driverChecks.size
                val hubLifecycleOwner = LocalLifecycleOwner.current
                var hubResumeTick by remember { mutableIntStateOf(0) }
                DisposableEffect(hubLifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            hubResumeTick++
                        }
                    }
                    hubLifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { hubLifecycleOwner.lifecycle.removeObserver(observer) }
                }
                val hubShiftKey = selectedBus.routes.firstOrNull()?.shift?.name.orEmpty()
                val sweepDone = remember(context, selectedBus.busKey, todayIso, hubShiftKey, selectedBus.orgId, hubResumeTick) {
                    UiPreferencesStore.getPostTripSweep(
                        context = context,
                        busKey = selectedBus.busKey,
                        dateIso = todayIso,
                        shiftKey = hubShiftKey,
                        orgId = selectedBus.orgId,
                    ).isComplete
                }
                val readinessSnapshot = remember(validChecks, totalChecks, selectedBus.routes, sweepDone) {
                    StopEtaAndSafetyEngine.computeSafetyReadiness(
                        validChecks = validChecks,
                        totalChecks = totalChecks,
                        routeCount = selectedBus.routes.size,
                        stopsCount = selectedBus.routes.sumOf { it.stops.size },
                        sweepComplete = sweepDone,
                    )
                }
                DriverSafetyReadinessCard(snapshot = readinessSnapshot)

                val allStops = selectedBus.routes.flatMap { it.stops }
                val gpsCount = allStops.count { it.hasCoordinates }
                InfoCard {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                    ) {
                        StatusChip(
                            text = strings.str(R.string.stops_count_label, allStops.size),
                            tone = StatusTone.INFO
                        )
                        StatusChip(
                            text = strings.str(R.string.students_count_label, selectedBus.childKeys.size),
                            tone = StatusTone.NEUTRAL
                        )
                        StatusChip(
                            text = transportUiFmt(strings.isHindi, "GPS: {0}/{1}", "GPS: {0}/{1}", gpsCount, allStops.size),
                            tone = if (gpsCount == allStops.size && allStops.isNotEmpty()) StatusTone.SUCCESS else StatusTone.WARNING
                        )
                    }
                    SecondaryButton(
                        text = strings.str(R.string.vehicle_log_button),
                        onClick = { showVehicleLogSheet = true },
                        leadingIcon = Icons.Rounded.Speed,
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("trip_hub_vehicle_log_button")
                    )
                }

                EmergencyHelplinesPocketCard()
            }
        }
    }

    if (showVehicleLogSheet && selectedBus != null) {
        DriverVehicleLogSheet(
            onDismiss = { showVehicleLogSheet = false },
            busLabel = selectedBus.busName.ifBlank { selectedBus.busNumber.ifBlank { selectedBus.busKey } },
            orgId = selectedBus.orgId,
            isDemoMode = isDemoSource
        )
    }
}
