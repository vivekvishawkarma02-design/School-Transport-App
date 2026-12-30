package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.OrgJoinCooldownPolicy
import com.example.domain.OrgJoinErrorCode
import com.example.domain.OrgJoinErrorMapper
import com.example.domain.OrgJoinFailure
import com.example.model.TransportJoinRoleChoice
import com.example.ui.LocalAppStrings
import com.example.ui.OrgJoinUiState
import com.example.ui.components.LogoLoadingCard
import com.example.ui.components.appTestTag
import com.example.ui.design.AppTopBar
import com.example.ui.design.DesignRadius
import com.example.ui.design.DesignSpacing
import com.example.ui.design.DesignTouch
import com.example.ui.design.ErrorState
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.ScreenScaffold
import com.example.ui.design.SecondaryButton
import com.example.ui.theme.LocalTransportColors
import com.example.ui.i18n.transportUiStr

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OrgJoinScreen(
    state: OrgJoinUiState,
    initialTab: Int = 0,
    onLookupCodeChange: (String) -> Unit,
    onFindSchool: () -> Unit,
    onConfirmSchool: () -> Unit,
    onResetSchoolLookup: () -> Unit,
    onFormChange: (fullName: String, phone: String, role: TransportJoinRoleChoice, note: String) -> Unit,
    onSubmitJoinRequest: () -> Unit,
    onInviteInputsChange: (schoolCode: String, inviteCode: String) -> Unit,
    onRedeemInviteCode: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current
    var selectedTab by rememberSaveable(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }

    ScreenScaffold(
        modifier = modifier,
        topBar = {
            AppTopBar(
                title = strings.str(R.string.join_school_title),
                onBack = onBack,
                backTestTag = "org_join_back_button",
                showDemoChip = state.isDemoMode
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
                    top = DesignSpacing.sm,
                    bottom = DesignSpacing.xxl
                )
                .appTestTag("org_join_screen"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
        ) {
            if (state.isDemoMode) {
                Surface(
                    shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = DesignTouch.maxContentWidth)
                        .appTestTag("org_join_demo_hint")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DesignSpacing.md, vertical = DesignSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = strings.str(R.string.cd_info_icon),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = strings.str(R.string.join_demo_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (state.isSetupIncomplete && !state.isDemoMode) {
                OrgJoinErrorBanner(
                    failure = OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.SETUP_INCOMPLETE),
                    tag = "org_join_setup_incomplete_card"
                )
            }

            val cooldownDurationText = if (state.isCooldownActive) {
                OrgJoinCooldownPolicy.formatDurationForDisplay(
                    remainingSeconds = state.cooldownRemainingSeconds,
                    isHindi = strings.isHindi
                )
            } else {
                ""
            }
            if (state.isCooldownActive) {
                OrgJoinCooldownBanner(
                    durationText = cooldownDurationText,
                    tag = "org_join_cooldown_card"
                )
            }

            val selState = strings.str(R.string.a11y_state_selected)
            val notSelState = strings.str(R.string.a11y_state_not_selected)
            val codeInputStyle = MaterialTheme.typography.bodyLarge.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp
            )
            val codeKeyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii
            )

            Surface(
                shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = DesignTouch.maxContentWidth)
                    .clip(com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12))
            ) {
                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.0f)
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics {
                                role = Role.Tab
                                stateDescription = if (selectedTab == 0) selState else notSelState
                            }
                            .appTestTag("org_join_tab_request"),
                        text = {
                            Text(
                                text = strings.str(R.string.join_tab_request),
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics {
                                role = Role.Tab
                                stateDescription = if (selectedTab == 1) selState else notSelState
                            }
                            .appTestTag("org_join_tab_invite"),
                        text = {
                            Text(
                                text = strings.str(R.string.join_tab_invite),
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            if (selectedTab == 0) {
                if (state.isLookingUpSchool) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = DesignSpacing.md),
                        contentAlignment = Alignment.Center
                    ) {
                        LogoLoadingCard(message = strings.str(R.string.join_find_school_button))
                    }
                }

                // Step 1: Lookup School Code
                InfoCard(modifier = Modifier.appTestTag("org_join_lookup_card")) {
                    FormField(
                        value = state.lookupCodeInput,
                        onValueChange = onLookupCodeChange,
                        label = strings.str(R.string.join_school_code_label),
                        placeholder = strings.str(R.string.join_school_code_placeholder),
                        supportingText = if (state.lookedUpOrg == null) {
                            strings.str(R.string.join_school_code_helper)
                        } else null,
                        textStyle = codeInputStyle,
                        singleLine = true,
                        keyboardOptions = codeKeyboardOptions,
                        trailingIcon = if (state.lookupCodeInput.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = { onLookupCodeChange("") },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .appTestTag("org_join_school_code_clear")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = strings.str(R.string.action_clear)
                                    )
                                }
                            }
                        } else null,
                        modifier = Modifier.appTestTag("org_join_school_code_input")
                    )

                    PrimaryButton(
                        text = if (state.isCooldownActive) {
                            strings.str(R.string.join_cooldown_button, cooldownDurationText)
                        } else {
                            strings.str(R.string.join_find_school_button)
                        },
                        onClick = onFindSchool,
                        enabled = !state.isLookingUpSchool && !state.isSubmittingRequest &&
                            !state.isCooldownActive && !(state.isSetupIncomplete && !state.isDemoMode) &&
                            state.lookupCodeInput.isNotBlank(),
                        leadingIcon = Icons.Rounded.Search,
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("org_join_find_school_button")
                    )

                    if (state.lookupFailure != null) {
                        OrgJoinErrorBanner(
                            failure = state.lookupFailure,
                            tag = "org_join_lookup_error_card"
                        )
                    }
                }

                // Step 2: Confirm Looked-Up School
                val foundOrg = state.lookedUpOrg
                if (foundOrg != null && !state.isSchoolConfirmed) {
                    InfoCard(modifier = Modifier.appTestTag("org_join_confirm_school_card")) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Apartment,
                                contentDescription = null, // decorative
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.str(R.string.join_confirm_school_question),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = foundOrg.orgName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .semantics { heading() }
                                        .appTestTag("org_join_found_school_name")
                                )
                                Text(
                                    text = "${strings.str(R.string.join_school_code_label)}: ${foundOrg.orgCode}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                        ) {
                            PrimaryButton(
                                text = strings.str(R.string.join_confirm_school_yes),
                                onClick = onConfirmSchool,
                                leadingIcon = Icons.Rounded.CheckCircle,
                                modifier = Modifier.appTestTag("org_join_confirm_yes_button")
                            )
                            SecondaryButton(
                                text = strings.str(R.string.join_confirm_school_no),
                                onClick = onResetSchoolLookup,
                                modifier = Modifier.appTestTag("org_join_confirm_no_button")
                            )
                        }
                    }
                }

                // Step 3: Join Request Form
                if (foundOrg != null && state.isSchoolConfirmed) {
                    InfoCard(modifier = Modifier.appTestTag("org_join_form_card")) {
                        Surface(
                            shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
                            color = transportColors.successContainer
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
                                    text = "${foundOrg.orgName} (${foundOrg.orgCode})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = transportColors.onSuccessContainer,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        FormField(
                            value = state.fullNameInput,
                            onValueChange = { newName ->
                                onFormChange(
                                    newName,
                                    state.phoneInput,
                                    state.roleChoice,
                                    state.freeMessageInput
                                )
                            },
                            label = strings.str(R.string.join_form_full_name_label),
                            singleLine = true,
                            modifier = Modifier.appTestTag("org_join_full_name_input")
                        )

                        FormField(
                            value = state.phoneInput,
                            onValueChange = { newPhone ->
                                onFormChange(
                                    state.fullNameInput,
                                    newPhone,
                                    state.roleChoice,
                                    state.freeMessageInput
                                )
                            },
                            label = strings.str(R.string.join_form_phone_label),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.appTestTag("org_join_phone_input")
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                        Text(
                            text = strings.str(R.string.join_form_role_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                        ) {
                            RoleChoiceChip(
                                label = strings.str(R.string.join_role_driver),
                                selected = state.roleChoice == TransportJoinRoleChoice.DRIVER,
                                enabled = !state.isSubmittingRequest,
                                tag = "org_join_role_driver",
                                onClick = {
                                    onFormChange(
                                        state.fullNameInput,
                                        state.phoneInput,
                                        TransportJoinRoleChoice.DRIVER,
                                        state.freeMessageInput
                                    )
                                }
                            )
                            RoleChoiceChip(
                                label = strings.str(R.string.join_role_helper),
                                selected = state.roleChoice == TransportJoinRoleChoice.HELPER_CONDUCTOR,
                                enabled = !state.isSubmittingRequest,
                                tag = "org_join_role_helper",
                                onClick = {
                                    onFormChange(
                                        state.fullNameInput,
                                        state.phoneInput,
                                        TransportJoinRoleChoice.HELPER_CONDUCTOR,
                                        state.freeMessageInput
                                    )
                                }
                            )
                            RoleChoiceChip(
                                label = strings.str(R.string.join_role_incharge),
                                selected = state.roleChoice == TransportJoinRoleChoice.TRANSPORT_IN_CHARGE,
                                enabled = !state.isSubmittingRequest,
                                tag = "org_join_role_incharge",
                                onClick = {
                                    onFormChange(
                                        state.fullNameInput,
                                        state.phoneInput,
                                        TransportJoinRoleChoice.TRANSPORT_IN_CHARGE,
                                        state.freeMessageInput
                                    )
                                }
                            )
                        }

                        FormField(
                            value = state.freeMessageInput,
                            onValueChange = { newNote ->
                                onFormChange(
                                    state.fullNameInput,
                                    state.phoneInput,
                                    state.roleChoice,
                                    newNote
                                )
                            },
                            label = strings.str(R.string.join_form_note_label),
                            placeholder = strings.str(R.string.join_form_note_placeholder),
                            singleLine = false,
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.appTestTag("org_join_note_input")
                        )

                        if (state.submitFailure != null) {
                            OrgJoinErrorBanner(
                                failure = state.submitFailure,
                                tag = "org_join_submit_error_card"
                            )
                        }

                        PrimaryButton(
                            text = strings.str(R.string.join_send_request_button),
                            onClick = onSubmitJoinRequest,
                            enabled = !state.isSubmittingRequest && state.fullNameInput.isNotBlank(),
                            isLoading = state.isSubmittingRequest,
                            leadingIcon = Icons.AutoMirrored.Rounded.Send,
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("org_join_submit_button")
                        )
                    }
                }
            } else {
                // Tab 1: Invite Code Redemption
                InfoCard(modifier = Modifier.appTestTag("org_join_invite_card")) {
                    Text(
                        text = strings.str(R.string.join_invite_instruction),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    FormField(
                        value = state.inviteSchoolCodeInput,
                        onValueChange = { newSchoolCode ->
                            onInviteInputsChange(newSchoolCode, state.inviteCodeInput)
                        },
                        label = strings.str(R.string.join_school_code_label),
                        placeholder = strings.str(R.string.join_school_code_placeholder),
                        supportingText = strings.str(R.string.join_school_code_helper),
                        textStyle = codeInputStyle,
                        singleLine = true,
                        keyboardOptions = codeKeyboardOptions,
                        trailingIcon = if (state.inviteSchoolCodeInput.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = { onInviteInputsChange("", state.inviteCodeInput) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .appTestTag("org_join_invite_school_code_clear")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = strings.str(R.string.action_clear)
                                    )
                                }
                            }
                        } else null,
                        modifier = Modifier.appTestTag("org_join_invite_school_code_input")
                    )

                    FormField(
                        value = state.inviteCodeInput,
                        onValueChange = { newInviteCode ->
                            onInviteInputsChange(state.inviteSchoolCodeInput, newInviteCode)
                        },
                        label = strings.str(R.string.join_invite_code_label),
                        placeholder = strings.str(R.string.join_invite_code_placeholder),
                        supportingText = strings.str(R.string.join_invite_code_helper),
                        textStyle = codeInputStyle,
                        singleLine = true,
                        keyboardOptions = codeKeyboardOptions,
                        trailingIcon = if (state.inviteCodeInput.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = { onInviteInputsChange(state.inviteSchoolCodeInput, "") },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .appTestTag("org_join_invite_code_clear")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = strings.str(R.string.action_clear)
                                    )
                                }
                            }
                        } else null,
                        modifier = Modifier.appTestTag("org_join_invite_code_input")
                    )

                    if (state.inviteFailure != null) {
                        OrgJoinErrorBanner(
                            failure = state.inviteFailure,
                            tag = "org_join_invite_error_card"
                        )
                    }

                    PrimaryButton(
                        text = if (state.isCooldownActive) {
                            strings.str(R.string.join_cooldown_button, cooldownDurationText)
                        } else {
                            strings.str(R.string.join_redeem_invite_button)
                        },
                        onClick = onRedeemInviteCode,
                        enabled = !state.isRedeemingInvite &&
                            !state.isCooldownActive && !(state.isSetupIncomplete && !state.isDemoMode) &&
                            state.inviteSchoolCodeInput.isNotBlank() &&
                            state.inviteCodeInput.isNotBlank(),
                        isLoading = state.isRedeemingInvite,
                        leadingIcon = Icons.Rounded.Key,
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("org_join_redeem_invite_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun RoleChoiceChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val chipState = strings.str(
        if (selected) R.string.a11y_state_selected else R.string.a11y_state_not_selected
    )
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier
            .heightIn(min = 48.dp)
            .semantics { stateDescription = chipState }
            .appTestTag(tag)
    )
}

@Composable
internal fun OrgJoinErrorBanner(
    failure: OrgJoinFailure,
    tag: String
) {
    val strings = LocalAppStrings.current
    ErrorState(
        title = transportUiStr(strings.isHindi, failure.titleHi, failure.titleEn),
        message = transportUiStr(strings.isHindi, failure.messageHi, failure.messageEn),
        technicalCode = failure.diagnosticCode,
        modifier = Modifier.appTestTag(tag)
    )
}

@Composable
private fun OrgJoinCooldownBanner(
    durationText: String,
    tag: String
) {
    val strings = LocalAppStrings.current
    val a11yText = strings.str(R.string.join_cooldown_a11y, durationText)
    Surface(
        shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = DesignTouch.maxContentWidth)
            .semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
                contentDescription = a11yText
                stateDescription = a11yText
            }
            .appTestTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DesignSpacing.md),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.Timer,
                contentDescription = null, // decorative (merged into parent semantics)
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(top = 2.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = strings.str(R.string.join_cooldown_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = strings.str(R.string.join_cooldown_message, durationText),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}
