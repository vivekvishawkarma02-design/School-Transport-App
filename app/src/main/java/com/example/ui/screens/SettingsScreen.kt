package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.biometric.BiometricManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.AccountDeletionState
import com.example.data.AppConfigState
import com.example.data.AppLanguage
import com.example.data.AppThemeMode
import com.example.data.DriverPrefsState
import com.example.data.GoogleAuthHelper
import com.example.data.GoogleSignInOutcome
import com.example.model.BusSummary
import com.example.model.OrgMembership
import com.example.model.PendingJoinRequest
import com.example.ui.DriverSessionInfo
import com.example.ui.LocalAppStrings
import com.example.ui.components.CenterConfirmDialog
import com.example.ui.components.DemoDataChip
import com.example.ui.components.TransportCard
import com.example.ui.components.appTestTag
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    session: DriverSessionInfo,
    prefs: DriverPrefsState,
    config: AppConfigState,
    selectedBus: BusSummary?,
    isUnlinking: Boolean,
    deletionState: AccountDeletionState,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetAppLock: (Boolean) -> Unit,
    onNavigateAddBus: () -> Unit,
    onSelfUnlinkCurrentBus: () -> Unit,
    onOpenLinkCheck: () -> Unit,
    onSignOut: () -> Unit,
    onStartDeletion: () -> Unit,
    onCompleteDeletionReauth: (String) -> Unit,
    onResetDeletionState: () -> Unit,
    hasActiveOrgMembership: Boolean = true,
    memberships: List<OrgMembership> = emptyList(),
    pendingRequests: List<PendingJoinRequest> = emptyList(),
    onNavigateJoinOrg: () -> Unit = {},
    onOpenWaitingStatus: () -> Unit = {},
    demoMembershipRemoved: Boolean = false,
    onSetDemoMembershipRemoved: (Boolean) -> Unit = {},
    hasAdBannerBelow: Boolean = false,
    isPrivacyOptionsRequired: Boolean = false,
    onOpenAdPrivacyOptions: () -> Unit = {},
    demoPlanGatingEnabled: Boolean = false,
    onSetDemoPlanGatingEnabled: (Boolean) -> Unit = {},
    demoSimulateRewardedFailure: Boolean = false,
    onSetDemoSimulateRewardedFailure: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showUnlinkDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }

    val canUseDeviceAuth = remember(context) {
        val status = BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        status == BiometricManager.BIOMETRIC_SUCCESS
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .appTestTag("settings_screen"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = if (hasAdBannerBelow) 184.dp else 112.dp
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.str(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!config.useFirestoreDataSource) {
                    Spacer(modifier = Modifier.width(8.dp))
                    DemoDataChip()
                }
            }
        }

        // Driver Profile Card
        item {
            TransportCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = session.displayName.ifBlank { strings.str(R.string.driver_account_label) },
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (session.email.isNotBlank()) {
                            Text(
                                text = session.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = strings.str(R.string.uid_tail_label, session.uidTail),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Language & Appearance & App Lock
        item {
            TransportCard {
                Text(
                    text = strings.str(R.string.language_label),
                    style = MaterialTheme.typography.titleMedium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = prefs.language == AppLanguage.SYSTEM,
                        onClick = { onSetLanguage(AppLanguage.SYSTEM) },
                        label = { Text(strings.str(R.string.lang_system)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = prefs.language == AppLanguage.ENGLISH,
                        onClick = { onSetLanguage(AppLanguage.ENGLISH) },
                        label = { Text(strings.str(R.string.lang_english)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = prefs.language == AppLanguage.HINDI,
                        onClick = { onSetLanguage(AppLanguage.HINDI) },
                        label = { Text(strings.str(R.string.lang_hindi)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                Text(
                    text = strings.str(R.string.theme_label),
                    style = MaterialTheme.typography.titleMedium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = prefs.themeMode == AppThemeMode.SYSTEM,
                        onClick = { onSetThemeMode(AppThemeMode.SYSTEM) },
                        label = { Text(strings.str(R.string.theme_system)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = prefs.themeMode == AppThemeMode.LIGHT,
                        onClick = { onSetThemeMode(AppThemeMode.LIGHT) },
                        label = { Text(strings.str(R.string.theme_light)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = prefs.themeMode == AppThemeMode.DARK,
                        onClick = { onSetThemeMode(AppThemeMode.DARK) },
                        label = { Text(strings.str(R.string.theme_dark)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.str(R.string.app_lock_label),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (canUseDeviceAuth) {
                                strings.str(R.string.app_lock_subtitle)
                            } else {
                                strings.str(R.string.app_lock_unavailable)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = prefs.appLockEnabled && canUseDeviceAuth,
                        onCheckedChange = { enabled -> onSetAppLock(enabled) },
                        enabled = canUseDeviceAuth,
                        modifier = Modifier.appTestTag("app_lock_switch")
                    )
                }
            }
        }

        // My Schools Card
        item {
            TransportCard(modifier = Modifier.appTestTag("settings_my_schools_card")) {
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
                        text = strings.str(R.string.settings_my_schools_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                val activeOrAllMemberships = memberships
                if (activeOrAllMemberships.isEmpty() && pendingRequests.isEmpty()) {
                    Text(
                        text = strings.str(R.string.settings_no_schools_yet),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    activeOrAllMemberships.forEach { mem ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = mem.orgName.ifBlank { mem.orgId },
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "${mem.role} · ${mem.status}" +
                                        if (mem.orgCode.isNotBlank()) " · ${mem.orgCode}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    pendingRequests.forEach { req ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onOpenWaitingStatus)
                                .appTestTag("settings_pending_request_row")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = req.orgName.ifBlank { req.orgId },
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "${strings.str(R.string.settings_pending_requests_label)} · ${req.status}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null
                                )
                            }
                        }
                    }

                    if (activeOrAllMemberships.isNotEmpty()) {
                        Text(
                            text = strings.str(R.string.settings_to_leave_ask_school),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedButton(
                    onClick = onNavigateJoinOrg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .appTestTag("settings_join_school_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (activeOrAllMemberships.isEmpty()) {
                            strings.str(R.string.home_join_school_button)
                        } else {
                            strings.str(R.string.settings_join_another_school)
                        }
                    )
                }
            }
        }

        // Bus Management & Diagnostics
        item {
            TransportCard {
                Text(
                    text = strings.str(R.string.bus_management_title),
                    style = MaterialTheme.typography.titleMedium
                )
                if (hasActiveOrgMembership) {
                    OutlinedButton(
                        onClick = onNavigateAddBus,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .appTestTag("settings_add_bus_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.str(R.string.add_bus_button))
                    }
                }
                if (selectedBus != null) {
                    OutlinedButton(
                        onClick = { showUnlinkDialog = true },
                        enabled = !isUnlinking,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .appTestTag("unlink_bus_button")
                    ) {
                        Icon(Icons.Rounded.LinkOff, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.str(R.string.unlink_bus_action))
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                Text(
                    text = strings.str(R.string.diagnostics_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenLinkCheck)
                        .appTestTag("open_link_check_button"),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = strings.str(R.string.link_check_action),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null
                        )
                    }
                }
                if (!config.useFirestoreDataSource) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.str(R.string.demo_sim_access_removed_title),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = strings.str(R.string.demo_sim_access_removed_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = demoMembershipRemoved,
                            onCheckedChange = onSetDemoMembershipRemoved,
                            modifier = Modifier.appTestTag("demo_membership_removed_switch")
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.str(R.string.demo_sim_plan_gating_title),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = strings.str(R.string.demo_sim_plan_gating_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = demoPlanGatingEnabled,
                            onCheckedChange = onSetDemoPlanGatingEnabled,
                            modifier = Modifier.appTestTag("demo_plan_gating_switch")
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.str(R.string.demo_sim_rewarded_fail_title),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = strings.str(R.string.demo_sim_rewarded_fail_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = demoSimulateRewardedFailure,
                            onCheckedChange = onSetDemoSimulateRewardedFailure,
                            modifier = Modifier.appTestTag("demo_rewarded_fail_switch")
                        )
                    }
                }
            }
        }

        // About & Legal
        item {
            TransportCard {
                Text(
                    text = strings.str(R.string.about_legal_title),
                    style = MaterialTheme.typography.titleMedium
                )
                LegalInfoRow(
                    label = strings.str(R.string.version_label),
                    value = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                )
                LegalLinkRow(
                    label = strings.str(R.string.privacy_policy_label),
                    url = config.privacyPolicyUrl,
                    notSetLabel = strings.str(R.string.link_not_set_yet),
                    onOpenUrl = { url -> openExternalUrl(context, url) }
                )
                LegalLinkRow(
                    label = strings.str(R.string.terms_label),
                    url = config.termsUrl,
                    notSetLabel = strings.str(R.string.link_not_set_yet),
                    onOpenUrl = { url -> openExternalUrl(context, url) }
                )
                LegalInfoRow(
                    label = strings.str(R.string.support_email_label),
                    value = config.supportEmail.ifBlank { strings.str(R.string.link_not_set_yet) }
                )
                if (isPrivacyOptionsRequired) {
                    OutlinedButton(
                        onClick = onOpenAdPrivacyOptions,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .appTestTag("ad_privacy_options_button")
                    ) {
                        Text(strings.str(R.string.ad_privacy_options_title))
                    }
                }
                OutlinedButton(
                    onClick = { showLicensesDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .appTestTag("open_source_licenses_button")
                ) {
                    Text(strings.str(R.string.open_source_licenses))
                }
            }
        }

        // Account Actions (Sign out & Delete Account)
        item {
            TransportCard {
                OutlinedButton(
                    onClick = { showSignOutDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .appTestTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.str(R.string.sign_out_action))
                }

                Button(
                    onClick = { showDeleteDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .appTestTag("delete_account_button")
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.str(R.string.delete_account_action))
                }
            }
        }
    }

    if (showUnlinkDialog && selectedBus != null) {
        val busLabel = selectedBus.busName.ifBlank { selectedBus.busNumber }
        CenterConfirmDialog(
            title = strings.str(R.string.unlink_confirm_title),
            message = strings.str(R.string.unlink_confirm_message, busLabel),
            confirmText = strings.str(R.string.action_confirm),
            cancelText = strings.str(R.string.action_cancel),
            isDestructive = true,
            onConfirm = {
                showUnlinkDialog = false
                onSelfUnlinkCurrentBus()
            },
            onDismiss = { showUnlinkDialog = false }
        )
    }

    if (showSignOutDialog) {
        CenterConfirmDialog(
            title = strings.str(R.string.sign_out_confirm_title),
            message = strings.str(R.string.sign_out_confirm_message),
            confirmText = strings.str(R.string.sign_out_action),
            cancelText = strings.str(R.string.action_cancel),
            onConfirm = {
                showSignOutDialog = false
                onSignOut()
            },
            onDismiss = { showSignOutDialog = false }
        )
    }

    if (showDeleteDialog) {
        CenterConfirmDialog(
            title = strings.str(R.string.delete_account_confirm_title),
            message = strings.str(R.string.delete_account_confirm_message),
            confirmText = strings.str(R.string.delete_account_action),
            cancelText = strings.str(R.string.action_cancel),
            isDestructive = true,
            onConfirm = {
                showDeleteDialog = false
                onStartDeletion()
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text(strings.str(R.string.open_source_licenses)) },
            text = {
                Text(
                    text = "• AndroidX & Jetpack Compose (Apache 2.0)\n" +
                        "• Material Design 3 Components (Apache 2.0)\n" +
                        "• Firebase Android SDKs — Auth, Firestore, Remote Config, Crashlytics, App Check (Apache 2.0)\n" +
                        "• Jetpack Credential Manager & Biometric (Apache 2.0)\n" +
                        "• Coil Image Loading (Apache 2.0)\n" +
                        "• Kotlin Coroutines (Apache 2.0)",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { showLicensesDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(strings.str(R.string.action_close))
                }
            }
        )
    }

    // Account Deletion Progress / Re-auth / Error Dialog
    when (deletionState) {
        is AccountDeletionState.CheckingConnectivity,
        is AccountDeletionState.EndingActiveTrip,
        is AccountDeletionState.UnlinkingBuses,
        is AccountDeletionState.CleaningJoinRequests,
        is AccountDeletionState.DeletingAuthUser,
        is AccountDeletionState.WipingLocalData -> {
            val statusText = when (deletionState) {
                is AccountDeletionState.CheckingConnectivity -> "Checking connection…"
                is AccountDeletionState.EndingActiveTrip -> "Ending active trip…"
                is AccountDeletionState.UnlinkingBuses ->
                    "Unlinking buses (${deletionState.completed}/${deletionState.total})…"
                is AccountDeletionState.CleaningJoinRequests ->
                    strings.str(R.string.delete_cleaning_join_requests)
                is AccountDeletionState.DeletingAuthUser -> "Deleting account…"
                is AccountDeletionState.WipingLocalData -> "Cleaning local data…"
                else -> ""
            }
            AlertDialog(
                onDismissRequest = {},
                title = { Text(strings.str(R.string.delete_account_action)) },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Text(statusText, style = MaterialTheme.typography.bodyMedium)
                    }
                },
                confirmButton = {}
            )
        }
        is AccountDeletionState.NeedsReauthentication -> {
            AlertDialog(
                onDismissRequest = onResetDeletionState,
                title = { Text(strings.str(R.string.delete_reauth_title)) },
                text = { Text(strings.str(R.string.delete_reauth_message)) },
                confirmButton = {
                    Button(
                        onClick = {
                            scope.launch {
                                val outcome = GoogleAuthHelper.requestInteractiveGoogleIdToken(context)
                                if (outcome is GoogleSignInOutcome.Success) {
                                    onCompleteDeletionReauth(outcome.idToken)
                                }
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(strings.str(R.string.delete_reauth_button))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = onResetDeletionState,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(strings.str(R.string.action_cancel))
                    }
                }
            )
        }
        is AccountDeletionState.Failed -> {
            val failure = deletionState.failure
            AlertDialog(
                onDismissRequest = onResetDeletionState,
                title = {
                    Text(if (strings.isHindi) failure.titleHi else failure.titleEn)
                },
                text = {
                    Text(if (strings.isHindi) failure.messageHi else failure.messageEn)
                },
                confirmButton = {
                    TextButton(
                        onClick = onResetDeletionState,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(strings.str(R.string.action_close))
                    }
                }
            )
        }
        AccountDeletionState.Idle,
        AccountDeletionState.Completed -> Unit
    }
}

@Composable
private fun LegalInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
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

@Composable
private fun LegalLinkRow(
    label: String,
    url: String,
    notSetLabel: String,
    onOpenUrl: (String) -> Unit
) {
    val hasValidUrl = url.startsWith("https://", ignoreCase = true)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .let { m -> if (hasValidUrl) m.clickable { onOpenUrl(url) } else m },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (hasValidUrl) url else notSetLabel,
            style = MaterialTheme.typography.bodySmall,
            color = if (hasValidUrl) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun openExternalUrl(context: android.content.Context, url: String) {
    if (!url.startsWith("https://", ignoreCase = true)) return
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    } catch (_: Exception) {
        // Ignore if no browser installed
    }
}
