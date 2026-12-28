package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BoardingSyncDiagnostics
import com.example.data.DataSourceKind
import com.example.data.DriverAccessState
import com.example.data.DriverUiDataState
import com.example.data.TransportChecklistResource
import com.example.data.TransportDispatchMessage
import com.example.data.TransportSuiteCloudSync
import com.example.data.TransportSyncedPolicy
import com.example.ui.design.InfoCard
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.TransportUiPattern
import com.example.ui.design.UiPreferencesStore
import com.example.data.TripHistoryDiagnostics
import com.example.data.TripSessionState
import com.example.domain.DriverChecksClassifier
import com.example.domain.ExpirySeverity
import com.example.domain.IstDateClassifier
import com.example.domain.ResolvedVehiclePlan
import com.example.domain.StopEtaAndSafetyEngine
import com.example.domain.SystemTimeProvider
import com.example.domain.TimeProvider
import com.example.domain.VehicleExpiryClassifier
import com.example.model.BusLiveSnapshot
import com.example.model.BusSummary
import com.example.model.BusTripSummary
import com.example.model.RouteShift
import com.example.ui.LocalAppStrings
import com.example.ui.RewardedGateDialogState
import com.example.ui.components.AccessInactiveTopBanner
import com.example.ui.components.BatteryOptimizationGuideCard
import com.example.ui.components.BusSummaryHeaderCard
import com.example.ui.components.ComplianceVaultCard
import com.example.ui.components.DriverChecksCard
import com.example.ui.components.DriverOfflineGameAndCommunitySheet
import com.example.ui.components.DriverSafetyReadinessCard
import com.example.ui.components.HomeBoardingAndHistoryCard
import com.example.ui.components.HomeQuickStatsRow
import com.example.ui.components.HomeUnjoinedOrEmptyCard
import com.example.ui.components.LocalReportProblemOpener
import com.example.ui.components.RemovedBusNoticeCard
import com.example.ui.components.RewardedTripGateDialog
import com.example.ui.components.RoutesSection
import com.example.ui.components.TransportServiceModeCard
import com.example.ui.components.TripRecoveryCard
import com.example.ui.components.VehicleChecksCard
import com.example.ui.components.VehiclePlanNoticesCard
import com.example.ui.components.appTestTag
import com.example.ui.design.AppTopBar
import com.example.ui.design.DesignSpacing
import com.example.ui.design.DesignTouch
import com.example.ui.design.ErrorState
import com.example.ui.design.LoadingSkeletonGroup
import com.example.ui.design.OfflineBanner
import com.example.ui.design.ScreenScaffold
import com.example.ui.design.ScreenState
import com.example.ui.design.SecondaryButton
import com.example.ui.mapHomeAndBusesState

import com.example.ui.components.PermanentEndSyncErrorCard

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
    onRetryBoardingSync: () -> Unit = onRetry,
    onDismissRemovedNotice: () -> Unit,
    currentUid: String = "",
    tripState: TripSessionState = TripSessionState(),
    otherDriverRunningTrip: BusLiveSnapshot? = null,
    isCheckingLiveConflict: Boolean = false,
    isNetworkOnline: Boolean = true,
    onStartTripClick: (BusSummary, RouteShift) -> Unit = { _, _ -> },
    onViewRunningTrip: () -> Unit = {},
    onRecoverInterruptedTrip: () -> Unit = {},
    onResumeInterruptedTrip: (() -> Unit)? = null,
    isRetryingEndSync: Boolean = false,
    onRetryPermanentEndSync: () -> Unit = {},
    showBatteryOptGuide: Boolean = false,
    onOpenBatterySettings: () -> Unit = {},
    onDismissBatteryOptGuide: () -> Unit = {},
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
    lastTripSummary: BusTripSummary? = null,
    timeProvider: TimeProvider = SystemTimeProvider,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val reportOpener = LocalReportProblemOpener.current
    val activeOrgId = selectedBus?.orgId.orEmpty()
    var syncedPolicy by remember(activeOrgId) { mutableStateOf(TransportSyncedPolicy()) }
    var syncedChecklists by remember(activeOrgId) { mutableStateOf<List<TransportChecklistResource>>(emptyList()) }
    var syncedDispatch by remember(activeOrgId) { mutableStateOf<List<TransportDispatchMessage>>(emptyList()) }
    var quickHubTab by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(activeOrgId, isNetworkOnline) {
        if (activeOrgId.isNotBlank() && isNetworkOnline) {
            TransportSuiteCloudSync.fetchSuitePolicy(activeOrgId).onSuccess { remote ->
                syncedPolicy = remote
                UiPreferencesStore.setSchoolDefaultUiPattern(context, TransportUiPattern.fromWire(remote.uiPattern))
            }
            TransportSuiteCloudSync.fetchDriverChecklists(activeOrgId).onSuccess { list ->
                syncedChecklists = list
            }
            TransportSuiteCloudSync.fetchDispatchMessages(activeOrgId).onSuccess { msgs ->
                syncedDispatch = msgs
            }
        }
    }
    val nowMs = timeProvider.nowMs()
    val showDemo = isDemoSource || dataState.diagnostics.dataSourceKind == DataSourceKind.DEMO
    val screenState = mapHomeAndBusesState(
        dataState = dataState,
        hasActiveOrgMembership = hasActiveOrgMembership,
        pendingOrgName = pendingOrgName,
        isNetworkOnline = isNetworkOnline,
        isDemoSource = showDemo,
        accessState = accessState
    )

    ScreenScaffold(
        modifier = modifier,
        topBar = {
            AppTopBar(
                title = strings.str(R.string.app_name),
                showDemoChip = showDemo
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            AccessInactiveTopBanner(
                isVisible = accessState.isPausedForAccess,
                isChecking = accessState.isCheckingAgain,
                onCheckAgain = onCheckAgainAccess
            )

            if (screenState is ScreenState.Loading) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LoadingSkeletonGroup(
                        modifier = Modifier
                            .padding(DesignSpacing.screenMargin)
                            .appTestTag("home_loading_skeleton")
                    )
                }
                return@Column
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .appTestTag("home_screen"),
                contentPadding = PaddingValues(
                    start = DesignSpacing.screenMargin,
                    end = DesignSpacing.screenMargin,
                    top = DesignSpacing.md,
                    bottom = if (hasAdBannerBelow) 184.dp else 112.dp
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
            ) {
                if (screenState is ScreenState.Offline || dataState.isFromCache || (!isNetworkOnline && !showDemo)) {
                    item {
                        OfflineBanner(
                            isVisible = true,
                            pendingCount = boardingDiagnostics.pendingCount + tripHistoryDiagnostics.pendingTripsCount,
                            onRetry = onRetry,
                            modifier = Modifier.appTestTag("home_offline_banner")
                        )
                    }
                }

                tripState.unclosedTripRecovery?.let { recovery ->
                    item {
                        val recoveryBusName = dataState.buses
                            .firstOrNull { it.busKey == recovery.busKey }
                            ?.let { it.busName.ifBlank { it.busNumber.ifBlank { it.busKey } } }
                        TripRecoveryCard(
                            recovery = recovery,
                            onRecoverInterruptedTrip = onRecoverInterruptedTrip,
                            onResumeInterruptedTrip = onResumeInterruptedTrip,
                            busName = recoveryBusName
                        )
                    }
                }

                tripState.permanentEndSyncFailure?.let { pendingFailure ->
                    item {
                        PermanentEndSyncErrorCard(
                            pending = pendingFailure,
                            isRetrying = isRetryingEndSync,
                            onRetry = onRetryPermanentEndSync
                        )
                    }
                }

                if (showBatteryOptGuide) {
                    item {
                        BatteryOptimizationGuideCard(
                            onOpenSettings = onOpenBatterySettings,
                            onDismiss = onDismissBatteryOptGuide
                        )
                    }
                }

                dataState.removedBusNoticeName?.takeIf { it.isNotBlank() }?.let { removedName ->
                    item {
                        RemovedBusNoticeCard(
                            busName = removedName,
                            onDismiss = onDismissRemovedNotice
                        )
                    }
                }

                when (screenState) {
                    is ScreenState.PermissionDenied -> {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = DesignTouch.maxContentWidth),
                                verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                            ) {
                                ErrorState(
                                    title = strings.str(R.string.error_permission_title),
                                    message = strings.str(R.string.error_permission_generic_message),
                                    technicalCode = screenState.shortCode,
                                    onRetry = onRetry,
                                    retryTestTag = "retry_sync_button",
                                    onReportProblem = reportOpener,
                                    reportProblemTestTag = "home_error_report_button",
                                    modifier = Modifier.appTestTag("home_error_card")
                                )
                                SecondaryButton(
                                    text = strings.str(R.string.link_check_title),
                                    onClick = onOpenLinkCheck,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        if (dataState.buses.isEmpty()) return@LazyColumn
                    }
                    is ScreenState.Error,
                    ScreenState.Offline(cached = false) -> {
                        val failure = dataState.failure
                        if (failure != null && dataState.buses.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = DesignTouch.maxContentWidth),
                                    verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                                ) {
                                    ErrorState(
                                        title = if (strings.isHindi) failure.titleHi else failure.titleEn,
                                        message = if (strings.isHindi) failure.messageHi else failure.messageEn,
                                        technicalCode = (screenState as? ScreenState.Error)?.shortCode
                                            ?: dataState.diagnostics.errorCode,
                                        onRetry = onRetry,
                                        retryTestTag = "retry_sync_button",
                                        onReportProblem = reportOpener,
                                        reportProblemTestTag = "home_error_report_button",
                                        modifier = Modifier.appTestTag("home_error_card")
                                    )
                                    SecondaryButton(
                                        text = strings.str(R.string.link_check_title),
                                        onClick = onOpenLinkCheck,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            return@LazyColumn
                        }
                    }
                    is ScreenState.WaitingApproval,
                    is ScreenState.Empty -> {
                        item {
                            HomeUnjoinedOrEmptyCard(
                                state = screenState,
                                onNavigateJoinOrg = onNavigateJoinOrg,
                                onOpenWaitingStatus = onOpenWaitingStatus,
                                onNavigateAddBus = onNavigateAddBus
                            )
                        }
                        return@LazyColumn
                    }
                    else -> Unit
                }

                if (dataState.buses.size > 1) {
                    item {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = DesignTouch.maxContentWidth),
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                        ) {
                            dataState.buses.forEach { bus ->
                                val label = bus.busName.ifBlank { bus.busNumber.ifBlank { bus.busKey } }
                                val isSelected = selectedBus?.busKey == bus.busKey
                                val chipState = strings.str(
                                    if (isSelected) R.string.a11y_state_selected else R.string.a11y_state_not_selected
                                )
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { onSelectBus(bus.busKey) },
                                    label = {
                                        Text(
                                            text = label,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier
                                        .widthIn(max = 260.dp)
                                        .heightIn(min = DesignTouch.minTarget)
                                        .semantics { stateDescription = chipState }
                                )
                            }
                        }
                    }
                }

                if (selectedBus != null) {
                    if (syncedPolicy.announcementBanner.isNotBlank()) {
                        item {
                            StatusChip(
                                text = syncedPolicy.announcementBanner,
                                tone = StatusTone.INFO
                            )
                        }
                    }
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

                    item {
                        HomeQuickStatsRow(
                            selectedBus = selectedBus,
                            lastTripSummary = lastTripSummary
                        )
                    }

                    item {
                        val todayIso = remember(nowMs) { IstDateClassifier.todayIst(nowMs).toIsoString() }
                        val vehicleChecks = remember(selectedBus.vehicleChecks, nowMs) {
                            VehicleExpiryClassifier.classifyAll(selectedBus.vehicleChecks, nowMs)
                        }
                        val validChecksCount = vehicleChecks.count { it.severity != ExpirySeverity.EXPIRED }
                        val sweepDone = remember(context, selectedBus.busKey, todayIso) {
                            UiPreferencesStore.getPostTripSweep(context, selectedBus.busKey, todayIso).isComplete
                        }
                        val readinessSnapshot = remember(
                            validChecksCount,
                            vehicleChecks.size,
                            selectedBus.routes,
                            sweepDone
                        ) {
                            StopEtaAndSafetyEngine.computeSafetyReadiness(
                                validChecks = validChecksCount,
                                totalChecks = vehicleChecks.size,
                                routeCount = selectedBus.routes.size,
                                stopsCount = selectedBus.routes.sumOf { it.stops.size },
                                sweepComplete = sweepDone,
                            )
                        }
                        DriverSafetyReadinessCard(snapshot = readinessSnapshot)
                    }

                    if (syncedChecklists.isNotEmpty() || syncedDispatch.isNotEmpty()) {
                        item {
                            val checkedIds = UiPreferencesStore.getCheckedChecklistIds(context)
                            val totalSteps = syncedChecklists.sumOf { it.steps.size }
                            val doneSteps = syncedChecklists.sumOf { cl ->
                                cl.steps.indices.count { "${cl.id}_$it" in checkedIds }
                            }
                            InfoCard(modifier = Modifier.appTestTag("home_live_brief_card")) {
                                Text(
                                    text = if (strings.isHindi) "स्कूल डिस्पैच व प्री-ट्रिप ब्रीफ" else "Campus Dispatch & Checklist Brief",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (totalSteps > 0) {
                                    Text(
                                        text = if (strings.isHindi) {
                                            "प्री-ट्रिप जाँच पूर्ण: $doneSteps / $totalSteps चरण (${syncedChecklists.first().title})"
                                        } else {
                                            "Pre-Trip Progress: $doneSteps / $totalSteps steps (${syncedChecklists.first().title})"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                syncedDispatch.firstOrNull()?.let { latest ->
                                    Text(
                                        text = "${latest.authorName} (${latest.groupTag}): ${latest.message}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                                ) {
                                    SecondaryButton(
                                        text = if (strings.isHindi) "चेकलिस्ट खोलें" else "Open Checklists",
                                        onClick = { quickHubTab = 1 }
                                    )
                                    SecondaryButton(
                                        text = if (strings.isHindi) "डिस्पैच चैट" else "Open Dispatch",
                                        onClick = { quickHubTab = 2 }
                                    )
                                }
                            }
                        }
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
                                onOpenHistory = onOpenTripHistory,
                                trimmedOfflineCount = boardingDiagnostics.trimmedCount + tripHistoryDiagnostics.trimmedCount,
                                onRetrySync = onRetryBoardingSync,
                                busLabel = selectedBus.busName.ifBlank { selectedBus.busNumber.ifBlank { selectedBus.busKey } },
                                orgId = selectedBus.orgId
                            )
                        }
                    }

                    item {
                        ComplianceVaultCard(
                            bus = selectedBus,
                            nowMs = nowMs
                        )
                    }

                    item {
                        RoutesSection(
                            routes = selectedBus.routes,
                            onOpenStop = onOpenStop
                        )
                    }

                    item {
                        TransportServiceModeCard(
                            totalBuses = dataState.buses.size,
                            totalStudents = selectedBus.childKeys.size,
                            showSlotGrouping = true,
                            orgId = selectedBus.orgId,
                            routeLabel = selectedBus.busName.ifBlank { selectedBus.busNumber }
                        )
                    }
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

    quickHubTab?.let { tabIdx ->
        DriverOfflineGameAndCommunitySheet(
            mode = UiPreferencesStore.getTransportServiceMode(context),
            totalBuses = dataState.buses.size,
            totalStudents = selectedBus?.childKeys?.size ?: 0,
            orgId = activeOrgId,
            routeLabel = selectedBus?.busName?.ifBlank { selectedBus.busNumber } ?: "All Bus Routes",
            initialTab = tabIdx,
            onDismiss = { quickHubTab = null }
        )
    }
}

