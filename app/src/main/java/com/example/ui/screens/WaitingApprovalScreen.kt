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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.IstDateClassifier
import com.example.domain.SystemTimeProvider
import com.example.domain.TimeProvider
import com.example.model.JoinApprovalState
import com.example.ui.LocalAppStrings
import com.example.ui.OrgJoinUiState
import com.example.ui.components.CenterConfirmDialog
import com.example.ui.components.DemoDataChip
import com.example.ui.components.StatusPill
import com.example.ui.components.TransportBackdrop
import com.example.ui.components.TransportCard
import com.example.ui.components.appTestTag
import com.example.ui.theme.LocalTransportColors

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
    val transportColors = LocalTransportColors.current
    val nowMs = timeProvider.nowMs()
    var showCancelDialog by remember { mutableStateOf(false) }

    val req = state.waitingRequest ?: state.activePendingOrRejectedRequest
    val schoolName = req?.orgName?.ifBlank { state.waitingOrgName }
        ?: state.waitingOrgName.ifBlank { state.waitingOrgId.orEmpty().ifBlank { "School" } }
    val schoolCode = req?.orgCode?.ifBlank { state.waitingOrgCode } ?: state.waitingOrgCode

    TransportBackdrop(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Text(
                            text = strings.str(R.string.waiting_approval_title),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .appTestTag("waiting_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.str(R.string.action_back)
                            )
                        }
                    },
                    actions = {
                        if (state.isDemoMode) {
                            DemoDataChip(modifier = Modifier.padding(end = 12.dp))
                        }
                    }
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
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .appTestTag("waiting_approval_screen"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    TransportCard(modifier = Modifier.appTestTag("waiting_status_card")) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Apartment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = schoolName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.appTestTag("waiting_school_name")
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

                        val (pillText, pillIcon, pillBg, pillFg) = when (state.approvalState) {
                            JoinApprovalState.PENDING, JoinApprovalState.NONE -> WaitingPillStyle(
                                strings.str(R.string.waiting_status_pending),
                                Icons.Rounded.HourglassTop,
                                transportColors.warningContainer,
                                transportColors.onWarningContainer
                            )
                            JoinApprovalState.APPROVED_SYNCING -> WaitingPillStyle(
                                strings.str(R.string.waiting_status_approved_activating),
                                Icons.Rounded.Verified,
                                transportColors.successContainer,
                                transportColors.onSuccessContainer
                            )
                            JoinApprovalState.ACTIVE -> WaitingPillStyle(
                                strings.str(R.string.waiting_status_active),
                                Icons.Rounded.CheckCircle,
                                transportColors.successContainer,
                                transportColors.onSuccessContainer
                            )
                            JoinApprovalState.REJECTED -> WaitingPillStyle(
                                strings.str(R.string.waiting_status_rejected),
                                Icons.Rounded.ErrorOutline,
                                MaterialTheme.colorScheme.errorContainer,
                                MaterialTheme.colorScheme.onErrorContainer
                            )
                            JoinApprovalState.REMOVED -> WaitingPillStyle(
                                strings.str(R.string.waiting_status_removed),
                                Icons.Rounded.ErrorOutline,
                                MaterialTheme.colorScheme.errorContainer,
                                MaterialTheme.colorScheme.onErrorContainer
                            )
                        }

                        StatusPill(
                            text = pillText,
                            icon = pillIcon,
                            containerColor = pillBg,
                            contentColor = pillFg,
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
                                    value = if (strings.isHindi) submittedText.formattedTextHi else submittedText.formattedTextEn
                                )
                            }
                            val updatedMs = req.updatedAtMs
                            if (updatedMs != null && updatedMs > 0L) {
                                val updatedText = IstDateClassifier.formatLastUpdated(updatedMs, nowMs)
                                InfoLine(
                                    label = strings.str(R.string.waiting_updated_label),
                                    value = if (strings.isHindi) updatedText.formattedTextHi else updatedText.formattedTextEn
                                )
                            }
                        }

                        val rejectReason = req?.rejectionReason
                        if (state.approvalState == JoinApprovalState.REJECTED && !rejectReason.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .appTestTag("waiting_rejection_reason_box")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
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
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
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
                            Button(
                                onClick = onGoAddBus,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .appTestTag("waiting_add_bus_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.str(R.string.add_bus_button))
                            }
                        } else if (state.approvalState == JoinApprovalState.REMOVED) {
                            Button(
                                onClick = onOpenJoinScreen,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .appTestTag("waiting_rejoin_button")
                            ) {
                                Text(strings.str(R.string.home_join_school_button))
                            }
                        } else {
                            if (state.approvalState == JoinApprovalState.REJECTED) {
                                Button(
                                    onClick = onEditAndResend,
                                    enabled = !state.isCancellingRequest,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .appTestTag("waiting_edit_resend_button")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.str(R.string.waiting_edit_resend_button))
                                }
                            }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onCheckAgain,
                                    enabled = !state.isCheckingStatus && !state.isCancellingRequest,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .appTestTag("waiting_check_again_button")
                                ) {
                                    if (state.isCheckingStatus) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    } else {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Text(strings.str(R.string.waiting_check_again_button))
                                }

                                OutlinedButton(
                                    onClick = { showCancelDialog = true },
                                    enabled = !state.isCancellingRequest && !state.isCheckingStatus,
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .appTestTag("waiting_cancel_button")
                                ) {
                                    Icon(Icons.Rounded.Cancel, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.str(R.string.waiting_cancel_request_button))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCancelDialog) {
        CenterConfirmDialog(
            title = strings.str(R.string.waiting_cancel_confirm_title),
            message = strings.str(R.string.waiting_cancel_confirm_message, schoolName),
            confirmText = strings.str(R.string.waiting_cancel_request_button),
            cancelText = strings.str(R.string.action_close),
            isDestructive = true,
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
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val bg: Color,
    val fg: Color
)

@Composable
private fun InfoLine(label: String, value: String) {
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
