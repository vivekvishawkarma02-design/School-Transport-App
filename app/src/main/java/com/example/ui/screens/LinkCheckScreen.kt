package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.R
import com.example.data.AppConfigState
import com.example.data.BoardingSyncDiagnostics
import com.example.data.DriverAccessMonitor
import com.example.data.DriverAccessState
import com.example.data.DriverUiDataState
import com.example.data.LogScrubber
import com.example.data.MaskedErrorDiagnosticsStore
import com.example.data.SharedWriteBudget
import com.example.data.SupportReportBuilder
import com.example.data.SupportReportInput
import com.example.data.TripHistoryDiagnostics
import com.example.data.TripSessionState
import com.example.domain.IstDateClassifier
import com.example.domain.SystemTimeProvider
import com.example.domain.TimeProvider
import com.example.model.BusSummary
import com.example.ui.DriverSessionInfo
import com.example.ui.LocalAppStrings
import com.example.ui.OrgJoinUiState
import com.example.ui.PlanAndAdsUiState
import com.example.ui.components.ReportProblemDialog
import com.example.ui.components.appTestTag
import com.example.ui.components.copyTextToClipboard
import com.example.ui.components.shareSupportReport
import com.example.ui.design.AppTopBar
import com.example.ui.design.DesignMotion
import com.example.ui.design.DesignSpacing
import com.example.ui.design.DesignTouch
import com.example.ui.design.EmptyState
import com.example.ui.design.ErrorState
import com.example.ui.design.InfoCard
import com.example.ui.design.LoadingSkeletonGroup
import com.example.ui.design.LocalFeedbackController
import com.example.ui.design.OfflineBanner
import com.example.ui.design.PrimaryButton
import com.example.ui.design.ScreenScaffold
import com.example.ui.design.ScreenState
import com.example.ui.design.SecondaryButton
import com.example.ui.mapLinkCheckState
import com.example.ui.theme.LocalMotionPolicy
import com.example.ui.i18n.transportUiStr

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LinkCheckScreen(
    session: DriverSessionInfo,
    dataState: DriverUiDataState,
    selectedBus: BusSummary?,
    config: AppConfigState,
    onBack: () -> Unit,
    tripState: TripSessionState = TripSessionState(),
    boardingDiagnostics: BoardingSyncDiagnostics = BoardingSyncDiagnostics(),
    tripHistoryDiagnostics: TripHistoryDiagnostics = TripHistoryDiagnostics(),
    orgJoinState: OrgJoinUiState = OrgJoinUiState(),
    accessState: DriverAccessState = DriverAccessState(),
    isIgnoringBatteryOptimizations: Boolean = false,
    planAndAdsState: PlanAndAdsUiState = PlanAndAdsUiState(),
    timeProvider: TimeProvider = SystemTimeProvider,
    isDemoMode: Boolean = session.isDemoGuest || !config.useFirestoreDataSource,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val diag = dataState.diagnostics
    val nowMs = timeProvider.nowMs()
    val lastSync = IstDateClassifier.formatLastUpdated(diag.lastUpdatedMs, nowMs)
    val dbId = context.getString(R.string.firestore_database_id)
    val hasFineLoc = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val hasNotifPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    val notifStatus = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> "Granted (API < 33)"
        hasNotifPerm -> "Granted"
        else -> "Not granted"
    }
    val maskedErrors = remember(context, nowMs, diag.errorCode, tripState.lastErrorCode) {
        MaskedErrorDiagnosticsStore.snapshot(context)
    }
    val feedbackController = LocalFeedbackController.current
    val motionPolicy = LocalMotionPolicy.current
    var areErrorsExpanded by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    val screenState = mapLinkCheckState(
        dataState = dataState,
        tripState = tripState,
        boardingDiagnostics = boardingDiagnostics,
        tripHistoryDiagnostics = tripHistoryDiagnostics,
        orgJoinState = orgJoinState,
        accessState = accessState,
        maskedErrorCount = maskedErrors.size
    )

    ScreenScaffold(
        modifier = modifier,
        topBar = {
            AppTopBar(
                title = strings.str(R.string.link_check_title),
                onBack = onBack,
                backTestTag = "link_check_back_button",
                showDemoChip = isDemoMode
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .appTestTag("link_check_screen"),
            contentPadding = PaddingValues(
                start = DesignSpacing.screenMargin,
                end = DesignSpacing.screenMargin,
                top = DesignSpacing.sm,
                bottom = DesignSpacing.xxl
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
        ) {
            if (diag.isFromCache || screenState is ScreenState.Offline) {
                item {
                    OfflineBanner(
                        isVisible = true,
                        modifier = Modifier.appTestTag("link_check_offline_banner")
                    )
                }
            }
            if (screenState is ScreenState.Loading) {
                item {
                    LoadingSkeletonGroup(
                        cardCount = 2,
                        modifier = Modifier.appTestTag("link_check_loading_skeleton")
                    )
                }
            }
            if (screenState is ScreenState.Empty) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Info,
                        title = strings.str(R.string.link_check_empty_title),
                        message = strings.str(R.string.link_check_empty_message),
                        actionLabel = strings.str(R.string.report_problem_title),
                        onAction = { showReportDialog = true },
                        actionTestTag = "link_check_empty_report_button",
                        modifier = Modifier.appTestTag("link_check_empty_card")
                    )
                }
            }
            item {
                Text(
                    text = strings.str(R.string.link_check_section_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = DesignTouch.maxContentWidth)
                        .padding(horizontal = DesignSpacing.xs)
                )
            }

            item {
                InfoCard {
                    Text(
                        text = "Session & Sync",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    DiagRow("Signed-in UID tail", session.uidTail)
                    DiagRow("Data source", diag.dataSourceKind.name)
                    DiagRow("Named Firestore DB", dbId.takeLast(12))
                    DiagRow("Listener state", diag.state.name)
                    DiagRow("Buses found", dataState.buses.size.toString())
                    DiagRow("Selected bus", selectedBus?.busKey ?: "None")
                    DiagRow("Payload approx bytes", "${diag.approxPayloadBytes} B")
                    if (selectedBus != null) {
                        DiagRow(
                            "Selected counts",
                            "${selectedBus.routes.size} routes / ${selectedBus.totalStops} stops / ${selectedBus.totalStudents} students"
                        )
                    }
                    DiagRow("Last updated (IST)", lastSync.formattedTextEn)
                    DiagRow("From offline cache", diag.isFromCache.toString())
                }
            }

            item {
                InfoCard {
                    Text(
                        text = "Flags & Protection",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    DiagRow("use_firestore_data_source", config.useFirestoreDataSource.toString())
                    DiagRow("app_check_enabled", config.appCheckEnabled.toString())
                    DiagRow("App Check state", config.appCheckState.name)
                    DiagRow("Remote Config status", config.remoteConfigStatus.name)
                    DiagRow("join_requested_role", config.effectiveJoinRequestedRole)
                    DiagRow("join_role_mode", config.effectiveJoinRoleMode)
                    DiagRow("write_expire_at_timestamp", config.writeExpireAtTimestamp.toString())
                    DiagRow("bus_contract_v11_enabled", config.busContractV11Enabled.toString())
                }
            }

            item {
                InfoCard(modifier = Modifier.appTestTag("link_check_access_card")) {
                    Text(
                        text = "Access",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    val safeDeniedPath = accessState.lastDeniedPath
                        ?.takeIf { it.isNotBlank() }
                        ?.let { DriverAccessMonitor.sanitizeCollectionPath(it) }
                        ?: "None"
                    val lastCheckedText = accessState.lastCheckedAtMs?.let {
                        IstDateClassifier.formatLastUpdated(it, nowMs).formattedTextEn
                    } ?: "—"
                    DiagRow("Last denied path", safeDeniedPath)
                    DiagRow("Last error code", accessState.lastErrorCode ?: "None")
                    DiagRow("Member status (last read)", accessState.lastMemberStatus)
                    DiagRow("Pending uploads count", accessState.pendingUploadsCount.toString())
                    DiagRow("Last checked (IST)", lastCheckedText)
                }
            }

            item {
                InfoCard(modifier = Modifier.appTestTag("link_check_org_join_card")) {
                    Text(
                        text = "School Join",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    val joinUidTail = if (orgJoinState.uid.length > 6) {
                        orgJoinState.uid.takeLast(6)
                    } else {
                        orgJoinState.uid.ifBlank { session.uidTail }
                    }
                    val membershipLabel = orgJoinState.selectedMembership?.let { m ->
                        "${m.status.uppercase()} (${m.role})"
                    } ?: "NONE (${orgJoinState.activeMemberships.size})"
                    val pendingLabel = orgJoinState.waitingRequest?.status
                        ?: orgJoinState.activePendingOrRejectedRequest?.status
                        ?: "NONE"
                    selectedBus?.let { bus ->
                        val compCounts = com.example.ui.components.ComplianceVaultHelper.summarize(
                            vehicleChecks = bus.vehicleChecks,
                            driverChecks = bus.driverChecks,
                            nowMs = nowMs
                        )
                        DiagRow(
                            "Compliance (8 docs)",
                            "${compCounts.validCount} valid, ${compCounts.expiringSoonCount} soon, ${compCounts.expiredCount} expired, ${compCounts.unsetCount} unset"
                        )
                    }
                    DiagRow("Join UID tail", joinUidTail)
                    DiagRow("Selected orgId tail", orgJoinState.selectedOrgIdTail)
                    DiagRow("Membership status", membershipLabel)
                    DiagRow("Pending request status", pendingLabel)
                    DiagRow("Approval state", orgJoinState.approvalState.name)
                    DiagRow("Active join listeners", orgJoinState.listenerDiagnostics.summaryText())
                    DiagRow("Last join error", orgJoinState.listenerDiagnostics.lastErrorCode ?: "None")
                }
            }

            item {
                InfoCard(modifier = Modifier.appTestTag("link_check_trip_card")) {
                    Text(
                        text = "Trip Diagnostics",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    val lastPingText = tripState.lastPingAtMs?.let {
                        IstDateClassifier.formatLastUpdated(it, nowMs).formattedTextEn
                    } ?: "—"
                    val coordsStatus = when {
                        selectedBus == null -> "N/A"
                        selectedBus.routes.any { r -> r.stops.any { it.hasCoordinates } } ->
                            "Stop coordinates present"
                        else -> "Time-only fallback"
                    }
                    DiagRow("Trip state", tripState.phase.name)
                    DiagRow("Trip ID", tripState.tripId.ifBlank { "—" })
                    DiagRow("Last ping (IST)", lastPingText)
                    DiagRow("Pings sent", tripState.counters.pingsSent.toString())
                    DiagRow(
                        "Pings skipped",
                        "offline=${tripState.counters.skippedOffline}, " +
                            "interval=${tripState.counters.skippedInterval}, " +
                            "stationary=${tripState.counters.suppressedStationary}, " +
                            "rate=${tripState.counters.skippedRateLimit}"
                    )
                    DiagRow(
                        "Samples dropped",
                        "accuracy=${tripState.counters.droppedPoorAccuracy}, " +
                            "jump=${tripState.counters.droppedSpeedJump}"
                    )
                    DiagRow(
                        "Trip ping budget",
                        "${tripState.budgetSnapshot.tripPingsSent} / ${SharedWriteBudget.MAX_PINGS_PER_TRIP}"
                    )
                    DiagRow(
                        "Daily bus budget",
                        "${tripState.budgetSnapshot.busDailyPingsSent} / ${SharedWriteBudget.MAX_PINGS_PER_BUS_PER_DAY}"
                    )
                    DiagRow("Stop coordinate mode", coordsStatus)
                    DiagRow("Precise location perm", if (hasFineLoc) "Granted" else "Not granted")
                    DiagRow("Notification perm", notifStatus)
                    DiagRow(
                        "Battery optimization",
                        if (isIgnoringBatteryOptimizations) "Unrestricted (Exempt)" else "Optimized (Standard)"
                    )
                    DiagRow(
                        "Ping Remote Config",
                        "near=${config.pingNearSeconds}s, far=${config.pingFarSeconds}s, " +
                            "radius=${config.nearRadiusM}m, max=${config.tripMaxMinutes}m"
                    )
                    DiagRow("Last trip error", tripState.lastErrorCode ?: "None")
                    if (!tripState.lastErrorMessage.isNullOrBlank()) {
                        Text(
                            text = LogScrubber.scrub(tripState.lastErrorMessage),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            item {
                InfoCard(modifier = Modifier.appTestTag("link_check_boarding_history_card")) {
                    Text(
                        text = "Boarding & History",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    val lastBoardingSyncText = boardingDiagnostics.lastSyncTimeMs?.let {
                        IstDateClassifier.formatLastUpdated(it, nowMs).formattedTextEn
                    } ?: "—"
                    val lastHistorySyncText = tripHistoryDiagnostics.lastSyncTimeMs?.let {
                        IstDateClassifier.formatLastUpdated(it, nowMs).formattedTextEn
                    } ?: "—"
                    DiagRow("Pending boarding marks", boardingDiagnostics.pendingCount.toString())
                    DiagRow("Failed boarding marks", boardingDiagnostics.failedCount.toString())
                    DiagRow("Trimmed offline boarding ops", boardingDiagnostics.trimmedCount.toString())
                    DiagRow("Boarding marks written today", boardingDiagnostics.marksWrittenToday.toString())
                    DiagRow("Last boarding sync (IST)", lastBoardingSyncText)
                    DiagRow("Last boarding error", boardingDiagnostics.lastErrorCode ?: "None")
                    DiagRow("Trip summaries written", tripHistoryDiagnostics.totalTripsWritten.toString())
                    DiagRow("Pending trip summaries", tripHistoryDiagnostics.pendingTripsCount.toString())
                    DiagRow("Trimmed offline trip summaries", tripHistoryDiagnostics.trimmedCount.toString())
                    DiagRow("Last trip history sync (IST)", lastHistorySyncText)
                    DiagRow("Last trip history error", tripHistoryDiagnostics.lastErrorCode ?: "None")
                    val totalTrimmed = boardingDiagnostics.trimmedCount + tripHistoryDiagnostics.trimmedCount
                    if (totalTrimmed > 0) {
                        Text(
                            text = strings.str(R.string.queue_trimmed_notice_fmt, totalTrimmed),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.appTestTag("link_check_trimmed_notice")
                        )
                    }
                    DiagRow(
                        "TTL expireAtMs field",
                        if (boardingDiagnostics.hasExpireAtMsField) "Yes (8-day TTL)" else "No"
                    )
                    DiagRow(
                        "TTL expireAt timestamp",
                        if (boardingDiagnostics.hasExpireAtTimestampField) "Enabled" else "Off (pre-M13)"
                    )
                }
            }

            item {
                InfoCard(modifier = Modifier.appTestTag("link_check_plan_ads_card")) {
                    val p = planAndAdsState.resolvedPlan
                    val effCfg = planAndAdsState.effectiveConfig
                    val validText = p.validUntilMs?.let { IstDateClassifier.formatLastUpdated(it, nowMs).formattedTextEn } ?: "—"
                    val graceText = p.effectiveGraceUntilMs?.let { IstDateClassifier.formatLastUpdated(it, nowMs).formattedTextEn } ?: "—"
                    val trustedText = planAndAdsState.trustedClock.lastTrustedServerMs
                        ?.let { IstDateClassifier.formatLastUpdated(it, nowMs).formattedTextEn } ?: "—"
                    val failOpenText = planAndAdsState.adDiagnostics.lastFailOpenReason
                        ?: "None (failures=${planAndAdsState.adDiagnostics.consecutiveRewardedFailures})"

                    Text(
                        text = "Plan & Ads",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    DiagRow("plan_gating_enabled", effCfg.planGatingEnabled.toString())
                    DiagRow("ads_enabled_transport", effCfg.adsEnabledTransport.toString())
                    DiagRow("Tier (raw / effective)", "${p.rawTier.name} / ${p.effectiveTier.name}")
                    DiagRow("Trip mode", p.tripMode.name)
                    DiagRow("Resolution reason", p.reason.name)
                    DiagRow("Plan valid until (IST)", validText)
                    DiagRow("Plan grace until (IST)", graceText)
                    DiagRow("Clock tamper suspected", p.isClockTamperSuspected.toString())
                    DiagRow("Last trusted server time", trustedText)
                    DiagRow(
                        "UMP consent",
                        "${planAndAdsState.consentState.statusLabel} (canRequest=${planAndAdsState.consentState.canRequestAds})"
                    )
                    DiagRow(
                        "Rewarded credits",
                        "${planAndAdsState.rewardedCredits.credits} / ${effCfg.freeTripAdCreditsRequired}"
                    )
                    DiagRow("Rewarded fail-open", failOpenText)
                }
            }

            if (!diag.errorCode.isNullOrBlank() || !diag.errorMessage.isNullOrBlank()) {
                item {
                    val technicalDetail = listOfNotNull(
                        diag.errorCode?.takeIf { it.isNotBlank() },
                        LogScrubber.scrub(diag.errorMessage.orEmpty()).takeIf { it.isNotBlank() }
                    ).joinToString(" · ")
                    val isPermDenied = screenState is ScreenState.PermissionDenied
                    ErrorState(
                        title = strings.str(
                            if (isPermDenied) R.string.error_permission_title else R.string.error_load_generic_title
                        ),
                        message = strings.str(
                            if (isPermDenied) R.string.error_permission_generic_message else R.string.error_load_generic_message
                        ),
                        technicalCode = technicalDetail.ifBlank { null },
                        onReportProblem = { showReportDialog = true },
                        reportProblemTestTag = "link_check_error_report_button",
                        modifier = Modifier.appTestTag("link_check_error_card")
                    )
                }
            }

            item {
                InfoCard(modifier = Modifier.appTestTag("link_check_warnings_card")) {
                    Text(
                        text = "Parse Warnings (${diag.parseWarnings.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (diag.parseWarnings.isEmpty()) {
                        Text(
                            text = "No parse warnings",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        diag.parseWarnings.forEachIndexed { idx, warning ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                )
                            }
                            Text(
                                text = LogScrubber.scrub(warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                InfoCard(modifier = Modifier.appTestTag("link_check_masked_errors_card")) {
                    val maskedErrorsTitle = strings.str(
                        R.string.link_check_masked_errors_title,
                        maskedErrors.size
                    )
                    val expandState = strings.str(
                        if (areErrorsExpanded) R.string.a11y_state_expanded else R.string.a11y_state_collapsed
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DesignTouch.minTarget)
                            .appTestTag("link_check_masked_errors_toggle")
                            .clickable(role = Role.Button) { areErrorsExpanded = !areErrorsExpanded }
                            .semantics(mergeDescendants = true) { stateDescription = expandState }
                            .padding(vertical = DesignSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = maskedErrorsTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .weight(1f)
                                .semantics { heading() }
                        )
                        Icon(
                            imageVector = if (areErrorsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null, // decorative
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(
                        visible = areErrorsExpanded,
                        enter = if (motionPolicy.reduceMotion) {
                            EnterTransition.None
                        } else {
                            fadeIn(tween(DesignMotion.STANDARD_MS)) +
                                expandVertically(tween(DesignMotion.STANDARD_MS))
                        },
                        exit = if (motionPolicy.reduceMotion) {
                            ExitTransition.None
                        } else {
                            fadeOut(tween(DesignMotion.MICRO_MS)) +
                                shrinkVertically(tween(DesignMotion.MICRO_MS))
                        }
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)) {
                            if (maskedErrors.isEmpty()) {
                                Text(
                                    text = strings.str(R.string.link_check_masked_errors_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                maskedErrors.reversed().forEachIndexed { idx, entry ->
                                    if (idx > 0) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                        )
                                    }
                                    val ts = if (entry.timestampMs > 0L) {
                                        IstDateClassifier.formatIstTime(entry.timestampMs)
                                    } else {
                                        "—"
                                    }
                                    Text(
                                        text = "[$ts] ${entry.operation} · ${entry.pathPattern} · ${entry.errorCode}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                    ) {
                        SecondaryButton(
                            text = strings.str(R.string.report_problem_copy),
                            leadingIcon = Icons.Rounded.ContentCopy,
                            enabled = maskedErrors.isNotEmpty(),
                            onClick = {
                                val errorsText = maskedErrors.reversed().joinToString("\n") { entry ->
                                    val ts = if (entry.timestampMs > 0L) IstDateClassifier.formatIstTime(entry.timestampMs) else "—"
                                    "[$ts] ${entry.operation} | ${entry.pathPattern} | ${entry.errorCode}"
                                }
                                copyTextToClipboard(context, maskedErrorsTitle, errorsText)
                                feedbackController?.showSuccess(
                                    strings.str(R.string.report_problem_copied),
                                    isCritical = false
                                )
                            },
                            modifier = Modifier.appTestTag("link_check_copy_errors_button")
                        )
                        SecondaryButton(
                            text = strings.str(R.string.report_problem_share),
                            leadingIcon = Icons.Rounded.Share,
                            enabled = maskedErrors.isNotEmpty(),
                            onClick = {
                                val errorsText = maskedErrors.reversed().joinToString("\n") { entry ->
                                    val ts = if (entry.timestampMs > 0L) IstDateClassifier.formatIstTime(entry.timestampMs) else "—"
                                    "[$ts] ${entry.operation} | ${entry.pathPattern} | ${entry.errorCode}"
                                }
                                shareSupportReport(
                                    context = context,
                                    reportText = errorsText,
                                    supportEmail = config.supportEmail,
                                    chooserTitle = maskedErrorsTitle,
                                    subject = strings.str(R.string.report_problem_subject)
                                )
                            },
                            modifier = Modifier.appTestTag("link_check_share_errors_button")
                        )
                        PrimaryButton(
                            text = strings.str(R.string.report_problem_title),
                            onClick = { showReportDialog = true },
                            modifier = Modifier.appTestTag("link_check_report_problem_button")
                        )
                    }
                }
            }

            item {
                com.example.ui.components.EmergencyHelplinesPocketCard()
            }
        }
    }

    if (showReportDialog) {
        val reportText = remember(
            nowMs, session.uidTail, dataState.buses.size, selectedBus?.status,
            tripState.phase, boardingDiagnostics.pendingCount, maskedErrors
        ) {
            SupportReportBuilder.build(
                SupportReportInput(
                    versionName = BuildConfig.VERSION_NAME,
                    versionCode = BuildConfig.VERSION_CODE,
                    sdkInt = Build.VERSION.SDK_INT,
                    manufacturer = Build.MANUFACTURER,
                    model = Build.MODEL,
                    languageCode = transportUiStr(strings.isHindi, "hi", "en"),
                    isDemoMode = isDemoMode,
                    uidTail = session.uidTail,
                    busCount = dataState.buses.size,
                    hasSelectedBus = selectedBus != null,
                    selectedBusStatus = selectedBus?.status?.name ?: "NONE",
                    tripPhase = tripState.phase.name,
                    tripMode = tripState.tripMode.name,
                    tripPingsSent = tripState.counters.pingsSent,
                    dailyPingsSent = tripState.budgetSnapshot.busDailyPingsSent,
                    pendingBoardingCount = boardingDiagnostics.pendingCount,
                    failedBoardingCount = boardingDiagnostics.failedCount,
                    pendingTripCount = tripHistoryDiagnostics.pendingTripsCount,
                    trimmedOfflineCount = boardingDiagnostics.trimmedCount + tripHistoryDiagnostics.trimmedCount,
                    appCheckState = config.appCheckState.name,
                    remoteConfigStatus = config.remoteConfigStatus.name,
                    hasFineLocation = hasFineLoc,
                    hasNotificationPermission = hasNotifPerm,
                    isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                    isAccessPaused = accessState.isPausedForAccess,
                    lastAccessErrorCode = accessState.lastErrorCode,
                    isNetworkOnline = !diag.isFromCache,
                    maskedErrors = maskedErrors,
                    nowMs = nowMs
                )
            )
        }
        ReportProblemDialog(
            reportText = reportText,
            supportEmail = config.supportEmail,
            onDismiss = { showReportDialog = false },
            onCopied = {
                feedbackController?.showSuccess(
                    strings.str(R.string.report_problem_copied),
                    isCritical = false
                )
            }
        )
    }
}

@Composable
private fun DiagRow(label: String, value: String) {
    if (LocalDensity.current.fontScale >= 1.4f) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(DesignSpacing.sm))
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}
