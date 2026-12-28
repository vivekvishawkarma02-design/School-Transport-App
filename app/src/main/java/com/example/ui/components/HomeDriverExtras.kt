package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BoardingSyncDiagnostics
import com.example.data.TransportDispatchMessage
import com.example.data.TransportChecklistResource
import com.example.domain.DriverCheckDisplay
import com.example.domain.DriverCheckType
import com.example.domain.ExpirySeverity
import com.example.ui.LocalAppStrings
import com.example.ui.design.DesignSpacing
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.UiPreferencesStore

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriverChecksCard(
    checks: List<DriverCheckDisplay>,
    modifier: Modifier = Modifier
) {
    if (checks.isEmpty()) return
    val strings = LocalAppStrings.current

    InfoCard(modifier = modifier.appTestTag("driver_checks_card")) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.Badge,
                contentDescription = null, // decorative
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = strings.str(R.string.driver_checks_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
        }

        checks.forEachIndexed { index, check ->
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            }
            val typeLabel = when (check.type) {
                DriverCheckType.LICENSE -> strings.str(R.string.doc_driver_license)
                DriverCheckType.MEDICAL -> strings.str(R.string.doc_driver_medical)
                DriverCheckType.POLICE_VERIFICATION -> strings.str(R.string.doc_driver_police)
                DriverCheckType.TRAINING -> strings.str(R.string.doc_driver_training)
            }
            val (statusText, icon, tone) = when (check.severity) {
                ExpirySeverity.VALID -> DriverBadgeTuple(
                    strings.str(R.string.expiry_valid),
                    Icons.Rounded.CheckCircle,
                    StatusTone.SUCCESS
                )
                ExpirySeverity.EXPIRING_SOON -> DriverBadgeTuple(
                    if (check.daysDelta == 0) strings.str(R.string.expiry_today)
                    else strings.str(R.string.expiry_soon_days, check.daysDelta),
                    Icons.Rounded.WarningAmber,
                    StatusTone.WARNING
                )
                ExpirySeverity.EXPIRED -> DriverBadgeTuple(
                    strings.str(R.string.expiry_expired),
                    Icons.Rounded.ErrorOutline,
                    StatusTone.ERROR
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                ) {
                    Text(
                        text = typeLabel,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = check.formattedDate,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusChip(
                    text = statusText,
                    icon = icon,
                    tone = tone
                )
            }
        }
    }
}

private data class DriverBadgeTuple(
    val text: String,
    val icon: ImageVector,
    val tone: StatusTone
)

@Composable
fun BoardingSyncStatusPill(
    diagnostics: BoardingSyncDiagnostics,
    isNetworkOnline: Boolean,
    pendingTripsCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val totalPending = diagnostics.pendingCount + pendingTripsCount

    when {
        diagnostics.isSyncing -> StatusChip(
            text = strings.str(R.string.sync_syncing_count, totalPending.coerceAtLeast(1)),
            icon = Icons.Rounded.Sync,
            tone = StatusTone.INFO,
            modifier = modifier.appTestTag("sync_status_pill")
        )
        totalPending > 0 && !isNetworkOnline -> StatusChip(
            text = strings.str(R.string.sync_offline_pending, totalPending),
            icon = Icons.Rounded.CloudOff,
            tone = StatusTone.WARNING,
            modifier = modifier.appTestTag("sync_status_pill")
        )
        diagnostics.failedCount > 0 -> StatusChip(
            text = strings.str(R.string.sync_failed_retry, totalPending.coerceAtLeast(1)),
            icon = Icons.Rounded.WarningAmber,
            tone = StatusTone.ERROR,
            modifier = modifier.appTestTag("sync_status_pill")
        )
        totalPending > 0 -> StatusChip(
            text = strings.str(R.string.sync_syncing_count, totalPending),
            icon = Icons.Rounded.Sync,
            tone = StatusTone.WARNING,
            modifier = modifier.appTestTag("sync_status_pill")
        )
        else -> StatusChip(
            text = strings.str(R.string.sync_all_synced),
            icon = Icons.Rounded.CloudDone,
            tone = StatusTone.SUCCESS,
            modifier = modifier.appTestTag("sync_status_pill")
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeBoardingAndHistoryCard(
    diagnostics: BoardingSyncDiagnostics,
    pendingTripsCount: Int,
    isNetworkOnline: Boolean,
    isLinkedDriver: Boolean,
    onOpenBoarding: () -> Unit,
    onOpenHistory: () -> Unit,
    trimmedOfflineCount: Int = 0,
    onRetrySync: (() -> Unit)? = null,
    busLabel: String = "",
    orgId: String = "",
    isDemoMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    if (!isLinkedDriver) return
    var showVehicleLogSheet by remember { mutableStateOf(false) }
    val logEntries = remember(showVehicleLogSheet, context) {
        UiPreferencesStore.loadVehicleLogEntries(context)
    }
    val latestOdo = remember(logEntries) { logEntries.firstOrNull { it.odometerKm.isNotBlank() }?.odometerKm }

    InfoCard(modifier = modifier.appTestTag("home_t3_actions_card")) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
        ) {
            BoardingSyncStatusPill(
                diagnostics = diagnostics,
                isNetworkOnline = isNetworkOnline,
                pendingTripsCount = pendingTripsCount
            )
            if (logEntries.isNotEmpty()) {
                val logSummaryText = if (latestOdo != null) {
                    if (strings.isHindi) "${logEntries.size} लॉग · ${latestOdo} किमी" else "${logEntries.size} logs · Odo ${latestOdo} km"
                } else {
                    if (strings.isHindi) "${logEntries.size} वाहन लॉग" else "${logEntries.size} vehicle logs"
                }
                StatusChip(
                    text = logSummaryText,
                    tone = StatusTone.INFO
                )
            }
        }

        if (trimmedOfflineCount > 0) {
            Text(
                text = strings.str(R.string.queue_trimmed_notice_fmt, trimmedOfflineCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.appTestTag("home_trimmed_offline_notice")
            )
        }

        if (onRetrySync != null &&
            isNetworkOnline &&
            (diagnostics.failedCount > 0 || diagnostics.pendingCount > 0) &&
            !diagnostics.isSyncing
        ) {
            SecondaryButton(
                text = strings.str(R.string.boarding_retry_sync),
                onClick = onRetrySync,
                leadingIcon = Icons.Rounded.Refresh,
                modifier = Modifier
                    .fillMaxWidth()
                    .appTestTag("home_boarding_retry_sync_button")
            )
        }

        if (LocalDensity.current.fontScale >= 1.3f) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
            ) {
                PrimaryButton(
                    text = strings.str(R.string.boarding_action_button),
                    onClick = onOpenBoarding,
                    leadingIcon = Icons.AutoMirrored.Rounded.FactCheck,
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("home_open_boarding_button")
                )
                SecondaryButton(
                    text = strings.str(R.string.trip_history_button),
                    onClick = onOpenHistory,
                    leadingIcon = Icons.Rounded.History,
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("home_open_history_button")
                )
            }
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
            ) {
                PrimaryButton(
                    text = strings.str(R.string.boarding_action_button),
                    onClick = onOpenBoarding,
                    leadingIcon = Icons.AutoMirrored.Rounded.FactCheck,
                    modifier = Modifier
                        .weight(1f)
                        .appTestTag("home_open_boarding_button")
                )
                SecondaryButton(
                    text = strings.str(R.string.trip_history_button),
                    onClick = onOpenHistory,
                    leadingIcon = Icons.Rounded.History,
                    modifier = Modifier
                        .weight(1f)
                        .appTestTag("home_open_history_button")
                )
            }
        }

        SecondaryButton(
            text = strings.str(R.string.vehicle_log_button),
            onClick = { showVehicleLogSheet = true },
            leadingIcon = Icons.Rounded.Speed,
            modifier = Modifier
                .fillMaxWidth()
                .appTestTag("home_vehicle_log_button")
        )
    }

    if (showVehicleLogSheet) {
        DriverVehicleLogSheet(
            onDismiss = { showVehicleLogSheet = false },
            busLabel = busLabel,
            orgId = orgId,
            isDemoMode = isDemoMode
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeLiveDispatchBriefCard(
    checklists: List<TransportChecklistResource>,
    dispatchMessages: List<TransportDispatchMessage>,
    onOpenChecklistTab: () -> Unit,
    onOpenDispatchTab: () -> Unit,
    showDispatchButton: Boolean = false,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val checkedIds = UiPreferencesStore.getCheckedChecklistIds(context)
    val effectiveChecklists = if (checklists.isNotEmpty()) {
        checklists
    } else {
        listOf(
            TransportChecklistResource(
                id = "seed_route_safety",
                kind = "ROUTE_CHECKLIST",
                title = if (strings.isHindi) "प्री-ट्रिप सुरक्षा जाँच" else "Daily Pre-Trip Safety",
                routeTag = "All Routes",
                steps = listOf(
                    "First-aid box & fire extinguisher checked",
                    "Child attendance tablet & GPS verified",
                    "Door locks, mirrors & reverse horn OK"
                ),
                authorName = "Campus Dispatch"
            )
        )
    }
    val unifiedSnapshot = remember(effectiveChecklists, checkedIds, context) {
        com.example.domain.UnifiedChecklistAggregator.build(
            preTrip = UiPreferencesStore.getPreTripChecklist(context, "default"),
            remoteChecklists = effectiveChecklists,
            checkedRemoteIds = checkedIds,
            includePostTrip = false
        )
    }
    val progressRatio = unifiedSnapshot.progressRatio
    val totalStepsUnified = unifiedSnapshot.totalCount
    val doneStepsUnified = unifiedSnapshot.doneCount

    InfoCard(modifier = modifier.appTestTag("home_live_brief_card")) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
        ) {
            Text(
                text = if (strings.isHindi) "स्कूल डिस्पैच व प्री-ट्रिप ब्रीफ" else "Campus Dispatch & Checklist Brief",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            StatusChip(
                text = "$doneStepsUnified / $totalStepsUnified",
                tone = if (unifiedSnapshot.isComplete) StatusTone.SUCCESS else StatusTone.INFO
            )
        }
        LinearProgressIndicator(
            progress = { progressRatio },
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = if (strings.isHindi) {
                "एकीकृत प्री-ट्रिप जाँच: $doneStepsUnified / $totalStepsUnified चरण पूर्ण (${effectiveChecklists.first().title})"
            } else {
                "Unified Pre-Trip: $doneStepsUnified / $totalStepsUnified steps done (${effectiveChecklists.first().title})"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        val latest = dispatchMessages.firstOrNull()
        Text(
            text = if (latest != null) {
                "${latest.authorName} (${latest.groupTag}): ${latest.message}"
            } else if (strings.isHindi) {
                "स्कूल डिस्पैच व अभिभावक अपडेट के लिए तैयार।"
            } else {
                "Ready for live Campus Dispatch & Parent Trip messaging."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
        ) {
            SecondaryButton(
                text = if (strings.isHindi) "चेकलिस्ट खोलें" else "Open Checklists",
                onClick = onOpenChecklistTab
            )
            if (showDispatchButton) {
                SecondaryButton(
                    text = if (strings.isHindi) "डिस्पैच चैट" else "Open Dispatch",
                    onClick = onOpenDispatchTab
                )
            }
        }
    }
}

@Composable
fun PermanentEndSyncErrorCard(
    pending: com.example.data.PendingEndWrite?,
    isRetrying: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (pending == null || !pending.isPermanentFailure) return
    val strings = LocalAppStrings.current
    val transportColors = com.example.ui.theme.LocalTransportColors.current
    val exhausted = pending.retryAttempts >= com.example.data.TripStateMachine.MAX_PERMANENT_END_RETRIES

    InfoCard(modifier = modifier.appTestTag("permanent_end_sync_error_card")) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = strings.str(R.string.cd_warning_icon),
                tint = transportColors.warning
            )
            Text(
                text = strings.str(R.string.trip_end_permanent_error_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
        }
        Text(
            text = strings.str(R.string.trip_end_permanent_error_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (exhausted) {
            Text(
                text = strings.str(R.string.trip_end_retry_exhausted),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.appTestTag("retry_end_sync_exhausted_text")
            )
        } else {
            if (pending.retryAttempts > 0) {
                Text(
                    text = strings.str(R.string.trip_end_retry_attempts_fmt, pending.retryAttempts),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            PrimaryButton(
                text = if (isRetrying) {
                    strings.str(R.string.trip_end_retrying_button)
                } else {
                    strings.str(R.string.trip_end_retry_button)
                },
                onClick = onRetry,
                enabled = !isRetrying,
                isLoading = isRetrying,
                leadingIcon = Icons.Rounded.Refresh,
                modifier = Modifier
                    .fillMaxWidth()
                    .appTestTag("retry_end_sync_button")
            )
        }
    }
}

@Composable
fun AccessInactiveTopBanner(
    isVisible: Boolean,
    isChecking: Boolean,
    onCheckAgain: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isVisible) return
    val strings = LocalAppStrings.current
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .appTestTag("access_inactive_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DesignSpacing.screenMargin, vertical = DesignSpacing.md),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = strings.str(R.string.cd_warning_icon),
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = strings.str(R.string.access_inactive_banner_text),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f)
                )
            }
            PrimaryButton(
                text = strings.str(R.string.access_check_again_button),
                onClick = onCheckAgain,
                enabled = !isChecking,
                isLoading = isChecking,
                leadingIcon = Icons.Rounded.Refresh,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .appTestTag("access_check_again_button")
            )
        }
    }
}
