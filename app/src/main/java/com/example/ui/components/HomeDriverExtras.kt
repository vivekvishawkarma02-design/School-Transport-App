package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BoardingSyncDiagnostics
import com.example.domain.DriverCheckDisplay
import com.example.domain.DriverCheckType
import com.example.domain.ExpirySeverity
import com.example.ui.LocalAppStrings
import com.example.ui.theme.LocalTransportColors

@Composable
fun DriverChecksCard(
    checks: List<DriverCheckDisplay>,
    modifier: Modifier = Modifier
) {
    if (checks.isEmpty()) return
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current

    TransportCard(modifier = modifier.appTestTag("driver_checks_card")) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Badge,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = strings.str(R.string.driver_checks_title),
                style = MaterialTheme.typography.titleMedium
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
            val (statusText, icon, bgColor, fgColor) = when (check.severity) {
                ExpirySeverity.VALID -> DriverBadgeTuple(
                    strings.str(R.string.expiry_valid),
                    Icons.Rounded.CheckCircle,
                    transportColors.successContainer,
                    transportColors.onSuccessContainer
                )
                ExpirySeverity.EXPIRING_SOON -> DriverBadgeTuple(
                    if (check.daysDelta == 0) strings.str(R.string.expiry_today)
                    else strings.str(R.string.expiry_soon_days, check.daysDelta),
                    Icons.Rounded.WarningAmber,
                    transportColors.warningContainer,
                    transportColors.onWarningContainer
                )
                ExpirySeverity.EXPIRED -> DriverBadgeTuple(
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

private data class DriverBadgeTuple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

@Composable
fun BoardingSyncStatusPill(
    diagnostics: BoardingSyncDiagnostics,
    isNetworkOnline: Boolean,
    pendingTripsCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current
    val totalPending = diagnostics.pendingCount + pendingTripsCount

    when {
        diagnostics.isSyncing -> StatusPill(
            text = strings.str(R.string.sync_syncing_count, totalPending.coerceAtLeast(1)),
            icon = Icons.Rounded.Sync,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = modifier.appTestTag("sync_status_pill")
        )
        totalPending > 0 && !isNetworkOnline -> StatusPill(
            text = strings.str(R.string.sync_offline_pending, totalPending),
            icon = Icons.Rounded.CloudOff,
            containerColor = transportColors.warningContainer,
            contentColor = transportColors.onWarningContainer,
            modifier = modifier.appTestTag("sync_status_pill")
        )
        diagnostics.failedCount > 0 -> StatusPill(
            text = strings.str(R.string.sync_failed_retry, totalPending.coerceAtLeast(1)),
            icon = Icons.Rounded.WarningAmber,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            modifier = modifier.appTestTag("sync_status_pill")
        )
        totalPending > 0 -> StatusPill(
            text = strings.str(R.string.sync_syncing_count, totalPending),
            icon = Icons.Rounded.Sync,
            containerColor = transportColors.warningContainer,
            contentColor = transportColors.onWarningContainer,
            modifier = modifier.appTestTag("sync_status_pill")
        )
        else -> StatusPill(
            text = strings.str(R.string.sync_all_synced),
            icon = Icons.Rounded.CloudDone,
            containerColor = transportColors.successContainer,
            contentColor = transportColors.onSuccessContainer,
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
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    if (!isLinkedDriver) return

    TransportCard(modifier = modifier.appTestTag("home_t3_actions_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BoardingSyncStatusPill(
                diagnostics = diagnostics,
                isNetworkOnline = isNetworkOnline,
                pendingTripsCount = pendingTripsCount
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onOpenBoarding,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .appTestTag("home_open_boarding_button")
            ) {
                Icon(Icons.Rounded.FactCheck, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = strings.str(R.string.boarding_action_button),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onOpenHistory,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .appTestTag("home_open_history_button")
            ) {
                Icon(Icons.Rounded.History, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = strings.str(R.string.trip_history_button),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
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
            Button(
                onClick = onCheckAgain,
                enabled = !isChecking,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .appTestTag("access_check_again_button")
            ) {
                if (isChecking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onError,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.str(R.string.access_check_again_button))
                }
            }
        }
    }
}
