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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.ads.RewardedGateOutcome
import com.example.domain.ResolvedVehiclePlan
import com.example.model.TripMode
import com.example.model.VehicleTier
import com.example.ui.RewardedGateDialogState
import com.example.ui.theme.LocalTransportColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VehiclePlanStatusChips(
    resolvedPlan: ResolvedVehiclePlan,
    planGatingEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!planGatingEnabled) return
    val transportColors = LocalTransportColors.current

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when {
            resolvedPlan.effectiveTier == VehicleTier.PAID && resolvedPlan.tripMode == TripMode.GPS -> {
                StatusPill(
                    text = stringResource(R.string.plan_badge_gps),
                    icon = Icons.Rounded.GpsFixed,
                    containerColor = transportColors.successContainer,
                    contentColor = transportColors.onSuccessContainer,
                    modifier = Modifier.appTestTag("plan_chip_gps")
                )
            }
            resolvedPlan.effectiveTier == VehicleTier.OVER_LIMIT -> {
                StatusPill(
                    text = stringResource(R.string.plan_badge_over_limit),
                    icon = Icons.Rounded.WarningAmber,
                    containerColor = transportColors.warningContainer,
                    contentColor = transportColors.onWarningContainer,
                    modifier = Modifier.appTestTag("plan_chip_over_limit")
                )
                StatusPill(
                    text = stringResource(R.string.plan_badge_manual),
                    icon = Icons.Rounded.EditLocationAlt,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.appTestTag("plan_chip_manual")
                )
            }
            else -> {
                StatusPill(
                    text = stringResource(R.string.plan_badge_manual),
                    icon = Icons.Rounded.EditLocationAlt,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.appTestTag("plan_chip_manual")
                )
            }
        }

        if (resolvedPlan.isExpiredNoticeVisible) {
            StatusPill(
                text = stringResource(R.string.plan_badge_expired),
                icon = Icons.Rounded.Schedule,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.appTestTag("plan_chip_expired")
            )
        }
    }
}

@Composable
fun VehiclePlanNoticesCard(
    resolvedPlan: ResolvedVehiclePlan,
    planGatingEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!planGatingEnabled) return
    val showAnyNotice = resolvedPlan.isOverLimitNoticeVisible ||
        resolvedPlan.isExpiredNoticeVisible ||
        resolvedPlan.isUpgradeHintVisible ||
        resolvedPlan.isClockTamperSuspected
    if (!showAnyNotice) return

    val transportColors = LocalTransportColors.current

    TransportCard(modifier = modifier.appTestTag("vehicle_plan_notices_card")) {
        if (resolvedPlan.isOverLimitNoticeVisible) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = transportColors.warningContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = transportColors.onWarningContainer
                    )
                    Text(
                        text = stringResource(R.string.plan_over_limit_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = transportColors.onWarningContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (resolvedPlan.isExpiredNoticeVisible) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = stringResource(R.string.plan_expired_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (resolvedPlan.isClockTamperSuspected) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = transportColors.warningContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = transportColors.onWarningContainer
                    )
                    Text(
                        text = stringResource(R.string.plan_clock_tamper_message),
                        style = MaterialTheme.typography.bodySmall,
                        color = transportColors.onWarningContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (resolvedPlan.isUpgradeHintVisible) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.plan_static_upgrade_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun RewardedTripGateDialog(
    state: RewardedGateDialogState,
    onWatchAd: () -> Unit,
    onContinueFailOpen: () -> Unit,
    onDismiss: () -> Unit
) {
    val transportColors = LocalTransportColors.current
    val eval = state.evaluation
    val required = eval.creditsRequired.coerceAtLeast(1)
    val progress = (eval.creditsEarned.toFloat() / required.toFloat()).coerceIn(0f, 1f)
    val isFailOpenReady = eval.outcome == RewardedGateOutcome.FAIL_OPEN_ALLOWED ||
        eval.outcome == RewardedGateOutcome.READY_CREDITS_MET ||
        eval.outcome == RewardedGateOutcome.NOT_NEEDED

    Dialog(onDismissRequest = { if (!state.isWatchingAd) onDismiss() }) {
        TransportCard(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .appTestTag("rewarded_trip_gate_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OndemandVideo,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = stringResource(R.string.rewarded_gate_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = stringResource(R.string.rewarded_gate_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = stringResource(
                        R.string.rewarded_gate_progress,
                        eval.creditsEarned,
                        eval.creditsRequired
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.appTestTag("rewarded_gate_progress_text")
                )

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth()
                )

                if (isFailOpenReady) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = transportColors.successContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.rewarded_gate_fail_open_notice),
                            style = MaterialTheme.typography.bodyMedium,
                            color = transportColors.onSuccessContainer,
                            modifier = Modifier
                                .padding(12.dp)
                                .appTestTag("rewarded_gate_fail_open_message")
                        )
                    }
                } else if (!state.lastFailureMessage.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.rewarded_gate_retry_note, state.lastFailureMessage),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (isFailOpenReady) {
                    Button(
                        onClick = onContinueFailOpen,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .appTestTag("rewarded_gate_continue_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.rewarded_gate_continue_button),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Button(
                        onClick = onWatchAd,
                        enabled = !state.isWatchingAd,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .appTestTag("rewarded_gate_watch_button")
                    ) {
                        if (state.isWatchingAd) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.rewarded_gate_loading_button))
                        } else {
                            Icon(Icons.Rounded.OndemandVideo, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.rewarded_gate_watch_button),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !state.isWatchingAd,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .appTestTag("rewarded_gate_cancel_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    }
}
