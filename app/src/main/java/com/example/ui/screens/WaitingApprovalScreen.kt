package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import com.example.ui.theme.LocalTransportArchSpec
import com.example.ui.theme.transportShapeFor
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.IstDateClassifier
import com.example.domain.SystemTimeProvider
import com.example.domain.TimeProvider
import com.example.model.JoinApprovalState
import com.example.ui.LocalAppStrings
import com.example.ui.OrgJoinUiState
import com.example.ui.components.appTestTag
import com.example.ui.design.AppTopBar
import com.example.ui.design.ConfirmDialog
import com.example.ui.design.DesignRadius
import com.example.ui.design.DesignSpacing
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.ScreenScaffold
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.TextActionButton
import com.example.ui.theme.LocalTransportColors
import com.example.ui.i18n.transportUiStr

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WaitingApprovalScreen(
    state: OrgJoinUiState,
    onVisibilityChanged: (Boolean) -> Unit,
    onCheckAgain: () -> Unit,
    onEditAndResend: () -> Unit,
    onCancelRequestConfirmed: () -> Unit,
    onGoAddBus: () -> Unit,
    onOpenJoinScreen: () -> Unit,
    onBack: () -> Unit,
    timeProvider: TimeProvider = SystemTimeProvider,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    DisposableEffect(Unit) {
        onVisibilityChanged(true)
        onDispose {
            onVisibilityChanged(false)
        }
    }

    val strings = LocalAppStrings.current
    val nowMs = timeProvider.nowMs()
    var showCancelDialog by remember { mutableStateOf(false) }

    val req = state.waitingRequest ?: state.activePendingOrRejectedRequest
    val schoolName = req?.orgName?.ifBlank { state.waitingOrgName }
        ?: state.waitingOrgName.ifBlank { state.waitingOrgId.orEmpty().ifBlank { "School" } }
    val schoolCode = req?.orgCode?.ifBlank { state.waitingOrgCode } ?: state.waitingOrgCode

    ScreenScaffold(
        modifier = modifier,
        topBar = {
            AppTopBar(
                title = strings.str(R.string.waiting_approval_title),
                onBack = onBack,
                backTestTag = "waiting_back_button",
                showDemoChip = state.isDemoMode
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = state.isCheckingStatus,
            onRefresh = onCheckAgain,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val transportColors = LocalTransportColors.current
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = DesignSpacing.screenMargin,
                        end = DesignSpacing.screenMargin,
                        top = DesignSpacing.md,
                        bottom = DesignSpacing.xxl
                    )
                    .appTestTag("waiting_approval_screen"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
            ) {
                InfoCard(modifier = Modifier.appTestTag("waiting_status_card")) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Apartment,
                            contentDescription = null, // decorative
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = schoolName,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .semantics { heading() }
                                    .appTestTag("waiting_school_name")
                            )
                            if (schoolCode.isNotBlank()) {
                                Text(
                                    text = "${strings.str(R.string.join_school_code_label)}: $schoolCode",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    val (pillText, pillIcon, pillTone) = when (state.approvalState) {
                        JoinApprovalState.PENDING, JoinApprovalState.NONE -> WaitingPillStyle(
                            strings.str(R.string.waiting_status_pending),
                            Icons.Rounded.HourglassTop,
                            StatusTone.WARNING
                        )
                        JoinApprovalState.APPROVED_SYNCING -> WaitingPillStyle(
                            strings.str(R.string.waiting_status_approved_activating),
                            Icons.Rounded.Verified,
                            StatusTone.SUCCESS
                        )
                        JoinApprovalState.ACTIVE -> WaitingPillStyle(
                            strings.str(R.string.waiting_status_active),
                            Icons.Rounded.CheckCircle,
                            StatusTone.SUCCESS
                        )
                        JoinApprovalState.REJECTED -> WaitingPillStyle(
                            strings.str(R.string.waiting_status_rejected),
                            Icons.Rounded.ErrorOutline,
                            StatusTone.ERROR
                        )
                        JoinApprovalState.REMOVED -> WaitingPillStyle(
                            strings.str(R.string.waiting_status_removed),
                            Icons.Rounded.ErrorOutline,
                            StatusTone.ERROR
                        )
                    }

                    StatusChip(
                        text = pillText,
                        icon = pillIcon,
                        tone = pillTone,
                        modifier = Modifier.appTestTag("waiting_status_pill")
                    )

                    if (req != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                        if (req.requestedRole.isNotBlank()) {
                            InfoLine(
                                label = strings.str(R.string.waiting_requested_role_label),
                                value = req.requestedRole
                            )
                        }
                        val createdMs = req.createdAtMs
                        if (createdMs != null && createdMs > 0L) {
                            val submittedText = IstDateClassifier.formatLastUpdated(createdMs, nowMs)
                            InfoLine(
                                label = strings.str(R.string.waiting_submitted_label),
                                value = transportUiStr(strings.isHindi, submittedText.formattedTextHi, submittedText.formattedTextEn)
                            )
                        }
                        val updatedMs = req.updatedAtMs
                        if (updatedMs != null && updatedMs > 0L) {
                            val updatedText = IstDateClassifier.formatLastUpdated(updatedMs, nowMs)
                            InfoLine(
                                label = strings.str(R.string.waiting_updated_label),
                                value = transportUiStr(strings.isHindi, updatedText.formattedTextHi, updatedText.formattedTextEn)
                            )
                        }
                    }

                    val rejectReason = req?.rejectionReason
                    if (state.approvalState == JoinApprovalState.REJECTED && !rejectReason.isNullOrBlank()) {
                        Surface(
                            shape = transportShapeFor(LocalTransportArchSpec.current, 12),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("waiting_rejection_reason_box")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(DesignSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                            ) {
                                Text(
                                    text = strings.str(R.string.waiting_rejection_reason_heading),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = rejectReason,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    } else if (state.approvalState == JoinApprovalState.PENDING ||
                        state.approvalState == JoinApprovalState.APPROVED_SYNCING
                    ) {
                        Text(
                            text = strings.str(R.string.waiting_pending_explanation),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (state.isDemoMode && state.approvalState == JoinApprovalState.PENDING) {
                        Surface(
                            shape = transportShapeFor(LocalTransportArchSpec.current, 12),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(DesignSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = strings.str(R.string.cd_info_icon),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = strings.str(R.string.waiting_demo_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    if (state.waitingFailure != null) {
                        OrgJoinErrorBanner(
                            failure = state.waitingFailure,
                            tag = "waiting_error_card"
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                    if (state.approvalState == JoinApprovalState.ACTIVE) {
                        PrimaryButton(
                            text = strings.str(R.string.add_bus_button),
                            onClick = onGoAddBus,
                            leadingIcon = Icons.Rounded.Add,
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("waiting_add_bus_button")
                        )
                    } else if (state.approvalState == JoinApprovalState.REMOVED) {
                        PrimaryButton(
                            text = strings.str(R.string.home_join_school_button),
                            onClick = onOpenJoinScreen,
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("waiting_rejoin_button")
                        )
                    } else {
                        if (state.approvalState == JoinApprovalState.REJECTED) {
                            PrimaryButton(
                                text = strings.str(R.string.waiting_edit_resend_button),
                                onClick = onEditAndResend,
                                enabled = !state.isCancellingRequest,
                                leadingIcon = Icons.Rounded.Edit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .appTestTag("waiting_edit_resend_button")
                            )
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                        ) {
                            SecondaryButton(
                                text = strings.str(R.string.waiting_check_again_button),
                                onClick = onCheckAgain,
                                enabled = !state.isCheckingStatus && !state.isCancellingRequest,
                                leadingIcon = Icons.Rounded.Refresh,
                                modifier = Modifier.appTestTag("waiting_check_again_button")
                            )

                            TextActionButton(
                                text = strings.str(R.string.waiting_cancel_request_button),
                                onClick = { showCancelDialog = true },
                                enabled = !state.isCancellingRequest && !state.isCheckingStatus,
                                isDestructive = true,
                                leadingIcon = Icons.Rounded.Cancel,
                                modifier = Modifier.appTestTag("waiting_cancel_button")
                            )
                        }
                    }
                }

                if (state.approvalState == JoinApprovalState.PENDING ||
                    state.approvalState == JoinApprovalState.NONE ||
                    state.approvalState == JoinApprovalState.APPROVED_SYNCING
                ) {
                    val isApprovedSyncing = state.approvalState == JoinApprovalState.APPROVED_SYNCING
                    InfoCard(modifier = Modifier.appTestTag("waiting_steps_card")) {
                        Text(
                            text = strings.str(R.string.waiting_steps_heading),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() }
                        )
                        WaitingStepRow(
                            icon = Icons.Rounded.CheckCircle,
                            tint = transportColors.success,
                            text = strings.str(R.string.waiting_step_sent),
                            isEmphasized = false
                        )
                        WaitingStepRow(
                            icon = if (isApprovedSyncing) Icons.Rounded.CheckCircle else Icons.Rounded.HourglassTop,
                            tint = if (isApprovedSyncing) transportColors.success else transportColors.warning,
                            text = strings.str(R.string.waiting_step_review),
                            isEmphasized = !isApprovedSyncing
                        )
                        WaitingStepRow(
                            icon = Icons.Rounded.DirectionsBus,
                            tint = if (isApprovedSyncing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            text = strings.str(R.string.waiting_step_ready),
                            isEmphasized = isApprovedSyncing
                        )
                    }
                }

                InfoCard(modifier = Modifier.appTestTag("waiting_help_card")) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null, // decorative
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                        ) {
                            Text(
                                text = strings.str(R.string.waiting_help_heading),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.semantics { heading() }
                            )
                            Text(
                                text = strings.str(R.string.waiting_help_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    SecondaryButton(
                        text = strings.str(R.string.waiting_back_home_button),
                        onClick = onBack,
                        leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("waiting_back_home_button")
                    )
                }
            }
        }
    }

    if (showCancelDialog) {
        ConfirmDialog(
            title = strings.str(R.string.waiting_cancel_confirm_title),
            message = strings.str(R.string.waiting_cancel_confirm_message, schoolName),
            confirmText = strings.str(R.string.waiting_cancel_request_button),
            cancelText = strings.str(R.string.action_close),
            isDestructive = true,
            destructiveWarningSentence = strings.str(R.string.destructive_cancel_join_warning),
            onConfirm = {
                showCancelDialog = false
                onCancelRequestConfirmed()
            },
            onDismiss = { showCancelDialog = false }
        )
    }
}

private data class WaitingPillStyle(
    val text: String,
    val icon: ImageVector,
    val tone: StatusTone
)

@Composable
private fun WaitingStepRow(
    icon: ImageVector,
    tint: Color,
    text: String,
    isEmphasized: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null, // decorative
            tint = tint,
            modifier = Modifier
                .size(20.dp)
                .padding(top = 2.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isEmphasized) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isEmphasized) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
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
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
