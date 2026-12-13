package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.OrgJoinFailure
import com.example.model.TransportJoinRoleChoice
import com.example.ui.LocalAppStrings
import com.example.ui.OrgJoinUiState
import com.example.ui.components.DemoDataChip
import com.example.ui.components.LogoLoadingCard
import com.example.ui.components.TransportBackdrop
import com.example.ui.components.TransportCard
import com.example.ui.components.appTestTag
import com.example.ui.theme.LocalTransportColors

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

    TransportBackdrop(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Text(
                            text = strings.str(R.string.join_school_title),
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
                                .appTestTag("org_join_back_button")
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .appTestTag("org_join_screen"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.isDemoMode) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("org_join_demo_hint")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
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

                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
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

                if (selectedTab == 0) {
                    if (state.isLookingUpSchool) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            LogoLoadingCard(message = strings.str(R.string.join_find_school_button))
                        }
                    }

                    // Step 1: Lookup School Code
                    TransportCard(modifier = Modifier.appTestTag("org_join_lookup_card")) {
                        OutlinedTextField(
                            value = state.lookupCodeInput,
                            onValueChange = onLookupCodeChange,
                            label = { Text(strings.str(R.string.join_school_code_label)) },
                            placeholder = { Text(strings.str(R.string.join_school_code_placeholder)) },
                            singleLine = true,
                            enabled = !state.isLookingUpSchool && !state.isSubmittingRequest,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("org_join_school_code_input")
                        )

                        Button(
                            onClick = onFindSchool,
                            enabled = !state.isLookingUpSchool && !state.isSubmittingRequest &&
                                state.lookupCodeInput.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .appTestTag("org_join_find_school_button")
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.str(R.string.join_find_school_button))
                        }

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
                        TransportCard(modifier = Modifier.appTestTag("org_join_confirm_school_card")) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Apartment,
                                    contentDescription = null,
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
                                        modifier = Modifier.appTestTag("org_join_found_school_name")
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onConfirmSchool,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .appTestTag("org_join_confirm_yes_button")
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.str(R.string.join_confirm_school_yes))
                                }
                                OutlinedButton(
                                    onClick = onResetSchoolLookup,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .appTestTag("org_join_confirm_no_button")
                                ) {
                                    Text(strings.str(R.string.join_confirm_school_no))
                                }
                            }
                        }
                    }

                    // Step 3: Join Request Form
                    if (foundOrg != null && state.isSchoolConfirmed) {
                        TransportCard(modifier = Modifier.appTestTag("org_join_form_card")) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = transportColors.successContainer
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
                                        text = "${foundOrg.orgName} (${foundOrg.orgCode})",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = transportColors.onSuccessContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = state.fullNameInput,
                                onValueChange = { newName ->
                                    onFormChange(
                                        newName,
                                        state.phoneInput,
                                        state.roleChoice,
                                        state.freeMessageInput
                                    )
                                },
                                label = { Text(strings.str(R.string.join_form_full_name_label)) },
                                singleLine = true,
                                enabled = !state.isSubmittingRequest,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .appTestTag("org_join_full_name_input")
                            )

                            OutlinedTextField(
                                value = state.phoneInput,
                                onValueChange = { newPhone ->
                                    onFormChange(
                                        state.fullNameInput,
                                        newPhone,
                                        state.roleChoice,
                                        state.freeMessageInput
                                    )
                                },
                                label = { Text(strings.str(R.string.join_form_phone_label)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                enabled = !state.isSubmittingRequest,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .appTestTag("org_join_phone_input")
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                            Text(
                                text = strings.str(R.string.join_form_role_label),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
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

                            OutlinedTextField(
                                value = state.freeMessageInput,
                                onValueChange = { newNote ->
                                    onFormChange(
                                        state.fullNameInput,
                                        state.phoneInput,
                                        state.roleChoice,
                                        newNote
                                    )
                                },
                                label = { Text(strings.str(R.string.join_form_note_label)) },
                                placeholder = { Text(strings.str(R.string.join_form_note_placeholder)) },
                                minLines = 2,
                                maxLines = 4,
                                enabled = !state.isSubmittingRequest,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .appTestTag("org_join_note_input")
                            )

                            if (state.submitFailure != null) {
                                OrgJoinErrorBanner(
                                    failure = state.submitFailure,
                                    tag = "org_join_submit_error_card"
                                )
                            }

                            Button(
                                onClick = onSubmitJoinRequest,
                                enabled = !state.isSubmittingRequest && state.fullNameInput.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .appTestTag("org_join_submit_button")
                            ) {
                                if (state.isSubmittingRequest) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.str(R.string.join_send_request_button))
                                }
                            }
                        }
                    }
                } else {
                    // Tab 1: Invite Code Redemption
                    TransportCard(modifier = Modifier.appTestTag("org_join_invite_card")) {
                        Text(
                            text = strings.str(R.string.join_invite_instruction),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = state.inviteSchoolCodeInput,
                            onValueChange = { newSchoolCode ->
                                onInviteInputsChange(newSchoolCode, state.inviteCodeInput)
                            },
                            label = { Text(strings.str(R.string.join_school_code_label)) },
                            placeholder = { Text(strings.str(R.string.join_school_code_placeholder)) },
                            singleLine = true,
                            enabled = !state.isRedeemingInvite,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("org_join_invite_school_code_input")
                        )

                        OutlinedTextField(
                            value = state.inviteCodeInput,
                            onValueChange = { newInviteCode ->
                                onInviteInputsChange(state.inviteSchoolCodeInput, newInviteCode)
                            },
                            label = { Text(strings.str(R.string.join_invite_code_label)) },
                            placeholder = { Text(strings.str(R.string.join_invite_code_placeholder)) },
                            singleLine = true,
                            enabled = !state.isRedeemingInvite,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("org_join_invite_code_input")
                        )

                        if (state.inviteFailure != null) {
                            OrgJoinErrorBanner(
                                failure = state.inviteFailure,
                                tag = "org_join_invite_error_card"
                            )
                        }

                        Button(
                            onClick = onRedeemInviteCode,
                            enabled = !state.isRedeemingInvite &&
                                state.inviteSchoolCodeInput.isNotBlank() &&
                                state.inviteCodeInput.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .appTestTag("org_join_redeem_invite_button")
                        ) {
                            if (state.isRedeemingInvite) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Rounded.Key, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.str(R.string.join_redeem_invite_button))
                            }
                        }
                    }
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
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(label) },
        modifier = Modifier
            .heightIn(min = 48.dp)
            .appTestTag(tag)
    )
}

@Composable
internal fun OrgJoinErrorBanner(
    failure: OrgJoinFailure,
    tag: String
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier
            .fillMaxWidth()
            .appTestTag(tag)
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
            }
        }
    }
}
