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
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.LinkErrorCode
import com.example.domain.LinkErrorMapper
import com.example.domain.LinkTokenParser
import com.example.domain.OrgJoinFailure
import com.example.domain.TokenParseResult
import com.example.model.OrgMembership
import com.example.ui.AddBusUiState
import com.example.ui.LocalAppStrings
import com.example.ui.components.DemoDataChip
import com.example.ui.components.TransportBackdrop
import com.example.ui.components.TransportCard
import com.example.ui.components.appTestTag
import com.example.ui.theme.LocalTransportColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddBusScreen(
    addBusState: AddBusUiState,
    isDemoMode: Boolean,
    onSubmitToken: (String) -> Unit,
    onResetError: () -> Unit,
    onBack: () -> Unit,
    activeMemberships: List<OrgMembership> = emptyList(),
    selectedOrgId: String? = null,
    onSelectOrg: (String) -> Unit = {},
    orgMismatchError: OrgJoinFailure? = null,
    onResetOrgMismatchError: () -> Unit = {},
    onGoToJoinOrWaiting: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current
    val clipboard = LocalClipboardManager.current
    var rawText by rememberSaveable { mutableStateOf("") }
    val liveParse = remember(rawText) { LinkTokenParser.parse(rawText) }
    val isSubmitting = addBusState is AddBusUiState.Submitting

    TransportBackdrop(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Text(
                            text = strings.str(R.string.add_bus_screen_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .appTestTag("add_bus_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.str(R.string.action_back)
                            )
                        }
                    },
                    actions = {
                        if (isDemoMode) {
                            DemoDataChip(modifier = Modifier.padding(end = 12.dp))
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                TransportCard {
                    if (activeMemberships.size > 1) {
                        Text(
                            text = strings.str(R.string.add_bus_select_school_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            activeMemberships.forEachIndexed { idx, mem ->
                                FilterChip(
                                    selected = selectedOrgId == mem.orgId,
                                    onClick = {
                                        onSelectOrg(mem.orgId)
                                        onResetOrgMismatchError()
                                    },
                                    label = { Text(mem.orgName.ifBlank { mem.orgId }) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .appTestTag("add_bus_org_chip_$idx")
                                )
                            }
                        }
                    } else if (activeMemberships.size == 1) {
                        val only = activeMemberships.first()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Apartment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = only.orgName.ifBlank { only.orgId },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Text(
                        text = strings.str(R.string.add_bus_instruction),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = rawText,
                        onValueChange = {
                            rawText = it
                            if (addBusState is AddBusUiState.Error) {
                                onResetError()
                            }
                            if (orgMismatchError != null) {
                                onResetOrgMismatchError()
                            }
                        },
                        label = { Text(strings.str(R.string.add_bus_input_label)) },
                        placeholder = { Text(strings.str(R.string.add_bus_input_placeholder)) },
                        minLines = 3,
                        maxLines = 6,
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("add_bus_token_input")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val clip = clipboard.getText()?.text.orEmpty()
                                if (clip.isNotBlank()) {
                                    rawText = clip
                                    onResetError()
                                    onResetOrgMismatchError()
                                }
                            },
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .appTestTag("paste_token_button")
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.str(R.string.action_paste))
                        }

                        if (rawText.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    rawText = ""
                                    onResetError()
                                    onResetOrgMismatchError()
                                },
                                enabled = !isSubmitting,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Clear, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.str(R.string.action_clear))
                            }
                        }
                    }

                    if (liveParse is TokenParseResult.Valid) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = transportColors.successContainer,
                            modifier = Modifier.appTestTag("parsed_token_preview")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = transportColors.onSuccessContainer
                                )
                                Text(
                                    text = "${strings.str(R.string.detected_token_label)} ${liveParse.canonicalToken}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = transportColors.onSuccessContainer
                                )
                            }
                        }
                    } else if (liveParse is TokenParseResult.BareCodeWithoutOrg) {
                        val bareFailure = LinkErrorMapper.fromTokenError(liveParse)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = transportColors.warningContainer,
                            modifier = Modifier.appTestTag("bare_code_warning")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = transportColors.onWarningContainer
                                )
                                Text(
                                    text = if (strings.isHindi) bareFailure.messageHi else bareFailure.messageEn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = transportColors.onWarningContainer
                                )
                            }
                        }
                    }

                    if (orgMismatchError != null) {
                        OrgJoinErrorBanner(
                            failure = orgMismatchError,
                            tag = "add_bus_org_mismatch_card"
                        )
                    }

                    if (addBusState is AddBusUiState.Error) {
                        val failure = addBusState.failure
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.appTestTag("add_bus_error_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = if (strings.isHindi) failure.titleHi else failure.titleEn,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Text(
                                        text = if (strings.isHindi) failure.messageHi else failure.messageEn,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Text(
                                        text = failure.diagnosticCode,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                                    )
                                    if (failure.code == LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP ||
                                        failure.code == LinkErrorCode.PERMISSION_DENIED
                                    ) {
                                        OutlinedButton(
                                            onClick = onGoToJoinOrWaiting,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 6.dp)
                                                .heightIn(min = 48.dp)
                                                .appTestTag("add_bus_go_waiting_button")
                                        ) {
                                            Text(strings.str(R.string.add_bus_check_approval_button))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { onSubmitToken(rawText) },
                        enabled = !isSubmitting && rawText.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .appTestTag("submit_link_bus_button")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Rounded.Link, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.str(R.string.action_link_bus))
                        }
                    }
                }
            }
        }
    }
}
