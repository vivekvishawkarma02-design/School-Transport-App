package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.ui.components.appTestTag
import com.example.ui.design.AppTopBar
import com.example.ui.design.DesignRadius
import com.example.ui.design.DesignSpacing
import com.example.ui.design.ErrorState
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.ScreenScaffold
import com.example.ui.design.SecondaryButton
import com.example.ui.theme.LocalTransportColors
import com.example.ui.i18n.transportUiStr

@OptIn(ExperimentalLayoutApi::class)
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

    ScreenScaffold(
        modifier = modifier,
        topBar = {
            AppTopBar(
                title = strings.str(R.string.add_bus_screen_title),
                onBack = onBack,
                backTestTag = "add_bus_back_button",
                showDemoChip = isDemoMode
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = DesignSpacing.screenMargin,
                    end = DesignSpacing.screenMargin,
                    top = DesignSpacing.md,
                    bottom = DesignSpacing.xxl
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
        ) {
            InfoCard {
                if (activeMemberships.size > 1) {
                    Text(
                        text = strings.str(R.string.add_bus_select_school_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                    ) {
                        activeMemberships.forEachIndexed { idx, mem ->
                            val isSelected = selectedOrgId == mem.orgId
                            val chipState = strings.str(
                                if (isSelected) R.string.a11y_state_selected else R.string.a11y_state_not_selected
                            )
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    onSelectOrg(mem.orgId)
                                    onResetOrgMismatchError()
                                },
                                label = { Text(mem.orgName.ifBlank { mem.orgId }, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .semantics { stateDescription = chipState }
                                    .appTestTag("add_bus_org_chip_$idx")
                            )
                        }
                    }
                } else if (activeMemberships.size == 1) {
                    val only = activeMemberships.first()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Apartment,
                            contentDescription = null, // decorative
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

                FormField(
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
                    label = strings.str(R.string.add_bus_input_label),
                    placeholder = strings.str(R.string.add_bus_input_placeholder),
                    supportingText = strings.str(R.string.add_bus_format_helper),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    keyboardOptions = KeyboardOptions(
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Ascii
                    ),
                    singleLine = false,
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.appTestTag("add_bus_token_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                ) {
                    SecondaryButton(
                        text = strings.str(R.string.action_paste),
                        onClick = {
                            val clip = clipboard.getText()?.text.orEmpty()
                            if (clip.isNotBlank()) {
                                rawText = clip
                                onResetError()
                                onResetOrgMismatchError()
                            }
                        },
                        enabled = !isSubmitting,
                        leadingIcon = Icons.Rounded.ContentPaste,
                        modifier = Modifier.appTestTag("paste_token_button")
                    )

                    if (rawText.isNotEmpty()) {
                        SecondaryButton(
                            text = strings.str(R.string.action_clear),
                            onClick = {
                                rawText = ""
                                onResetError()
                                onResetOrgMismatchError()
                            },
                            enabled = !isSubmitting,
                            leadingIcon = Icons.Rounded.Clear
                        )
                    }
                }

                if (liveParse is TokenParseResult.Valid) {
                    Surface(
                        shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
                        color = transportColors.successContainer,
                        modifier = Modifier.appTestTag("parsed_token_preview")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DesignSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = strings.str(R.string.cd_success_icon),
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
                        shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
                        color = transportColors.warningContainer,
                        modifier = Modifier.appTestTag("bare_code_warning")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DesignSpacing.md),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = strings.str(R.string.cd_warning_icon),
                                tint = transportColors.onWarningContainer
                            )
                            Text(
                                text = transportUiStr(strings.isHindi, bareFailure.messageHi, bareFailure.messageEn),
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
                    ErrorState(
                        title = transportUiStr(strings.isHindi, failure.titleHi, failure.titleEn),
                        message = transportUiStr(strings.isHindi, failure.messageHi, failure.messageEn),
                        technicalCode = failure.diagnosticCode,
                        modifier = Modifier.appTestTag("add_bus_error_card")
                    )
                    if (failure.code == LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP ||
                        failure.code == LinkErrorCode.PERMISSION_DENIED
                    ) {
                        SecondaryButton(
                            text = strings.str(R.string.add_bus_check_approval_button),
                            onClick = onGoToJoinOrWaiting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("add_bus_go_waiting_button")
                        )
                    }
                }

                PrimaryButton(
                    text = strings.str(R.string.action_link_bus),
                    onClick = { onSubmitToken(rawText) },
                    enabled = !isSubmitting && rawText.isNotBlank(),
                    isLoading = isSubmitting,
                    leadingIcon = Icons.Rounded.Link,
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("submit_link_bus_button")
                )
            }
        }
    }
}
