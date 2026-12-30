package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ads.RewardedGateOutcome
import com.example.domain.ResolvedVehiclePlan
import com.example.model.TripMode
import com.example.model.VehicleTier
import com.example.ui.LocalAppStrings
import com.example.ui.RewardedGateDialogState
import com.example.ui.design.AppDialog
import com.example.ui.design.DesignRadius
import com.example.ui.design.DesignSpacing
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.theme.LocalTransportArchSpec
import com.example.ui.theme.LocalTransportColors
import com.example.ui.theme.transportShapeFor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VehiclePlanStatusChips(
    resolvedPlan: ResolvedVehiclePlan,
    planGatingEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!planGatingEnabled) return
    val strings = LocalAppStrings.current

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
    ) {
        when {
            resolvedPlan.effectiveTier == VehicleTier.PAID && resolvedPlan.tripMode == TripMode.GPS -> {
                StatusChip(
                    text = strings.str(R.string.plan_badge_gps),
                    icon = Icons.Rounded.GpsFixed,
                    tone = StatusTone.SUCCESS,
                    modifier = Modifier.appTestTag("plan_chip_gps")
                )
            }
            resolvedPlan.effectiveTier == VehicleTier.OVER_LIMIT -> {
                StatusChip(
                    text = strings.str(R.string.plan_badge_over_limit),
                    icon = Icons.Rounded.WarningAmber,
                    tone = StatusTone.WARNING,
                    shape = transportShapeFor(LocalTransportArchSpec.current, 12),
                    modifier = Modifier.appTestTag("plan_chip_over_limit")
                )
                StatusChip(
                    text = strings.str(R.string.plan_badge_manual),
                    icon = Icons.Rounded.EditLocationAlt,
                    tone = StatusTone.NEUTRAL,
                    modifier = Modifier.appTestTag("plan_chip_manual")
                )
            }
            else -> {
                StatusChip(
                    text = strings.str(R.string.plan_badge_manual),
                    icon = Icons.Rounded.EditLocationAlt,
                    tone = StatusTone.NEUTRAL,
                    modifier = Modifier.appTestTag("plan_chip_manual")
                )
            }
        }

        if (resolvedPlan.isExpiredNoticeVisible) {
            StatusChip(
                text = strings.str(R.string.plan_badge_expired),
                icon = Icons.Rounded.Schedule,
                tone = StatusTone.ERROR,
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

    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current

    InfoCard(modifier = modifier.appTestTag("vehicle_plan_notices_card")) {
        if (resolvedPlan.isOverLimitNoticeVisible) {
            Surface(
                shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
                color = transportColors.warningContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(DesignSpacing.md),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = strings.str(R.string.cd_warning_icon),
                        tint = transportColors.onWarningContainer
                    )
                    Text(
                        text = strings.str(R.string.plan_over_limit_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = transportColors.onWarningContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (resolvedPlan.isExpiredNoticeVisible) {
            Surface(
                shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(DesignSpacing.md),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = strings.str(R.string.cd_warning_icon),
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = strings.str(R.string.plan_expired_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (resolvedPlan.isClockTamperSuspected) {
            Surface(
                shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
                color = transportColors.warningContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(DesignSpacing.md),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = strings.str(R.string.cd_warning_icon),
                        tint = transportColors.onWarningContainer
                    )
                    Text(
                        text = strings.str(R.string.plan_clock_tamper_message),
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
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = strings.str(R.string.cd_info_icon),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = strings.str(R.string.plan_static_upgrade_notice),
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
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current
    val eval = state.evaluation
    val required = eval.creditsRequired.coerceAtLeast(1)
    val progress = (eval.creditsEarned.toFloat() / required.toFloat()).coerceIn(0f, 1f)
    val isFailOpenReady = eval.outcome == RewardedGateOutcome.FAIL_OPEN_ALLOWED ||
        eval.outcome == RewardedGateOutcome.READY_CREDITS_MET ||
        eval.outcome == RewardedGateOutcome.NOT_NEEDED

    AppDialog(
        onDismissRequest = { if (!state.isWatchingAd) onDismiss() },
        dismissOnBackPress = !state.isWatchingAd,
        dismissOnClickOutside = !state.isWatchingAd,
        modifier = Modifier.appTestTag("rewarded_trip_gate_dialog")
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
                    imageVector = Icons.Rounded.OndemandVideo,
                    contentDescription = null, // decorative
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = strings.str(R.string.rewarded_gate_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )
            }

            Text(
                text = strings.str(R.string.rewarded_gate_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = strings.str(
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
                    shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
                    color = transportColors.successContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.str(R.string.rewarded_gate_fail_open_notice),
                        style = MaterialTheme.typography.bodyMedium,
                        color = transportColors.onSuccessContainer,
                        modifier = Modifier
                            .padding(DesignSpacing.md)
                            .appTestTag("rewarded_gate_fail_open_message")
                    )
                }
            } else if (!state.lastFailureMessage.isNullOrBlank()) {
                Text(
                    text = strings.str(R.string.rewarded_gate_retry_note, state.lastFailureMessage),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (isFailOpenReady) {
                PrimaryButton(
                    text = strings.str(R.string.rewarded_gate_continue_button),
                    onClick = onContinueFailOpen,
                    leadingIcon = Icons.Rounded.PlayArrow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("rewarded_gate_continue_button")
                )
            } else {
                PrimaryButton(
                    text = if (state.isWatchingAd) {
                        strings.str(R.string.rewarded_gate_loading_button)
                    } else {
                        strings.str(R.string.rewarded_gate_watch_button)
                    },
                    onClick = onWatchAd,
                    enabled = !state.isWatchingAd,
                    isLoading = state.isWatchingAd,
                    leadingIcon = Icons.Rounded.OndemandVideo,
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("rewarded_gate_watch_button")
                )
            }

            SecondaryButton(
                text = strings.str(R.string.action_cancel),
                onClick = onDismiss,
                enabled = !state.isWatchingAd,
                modifier = Modifier
                    .fillMaxWidth()
                    .appTestTag("rewarded_gate_cancel_button")
            )
        }
    }
}
