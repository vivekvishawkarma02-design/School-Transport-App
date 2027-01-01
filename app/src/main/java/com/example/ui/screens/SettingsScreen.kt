package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Feedback
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.R
import com.example.data.AccountDeletionState
import com.example.data.AppConfigState
import com.example.data.AppLanguage
import com.example.data.AppThemeMode
import com.example.data.CrashReporter
import com.example.data.DriverPrefsState
import com.example.data.GoogleAuthHelper
import com.example.data.GoogleSignInOutcome
import com.example.data.MaskedErrorDiagnosticsStore
import com.example.data.SupportReportBuilder
import com.example.data.SupportReportInput
import com.example.location.DeviceLocationHelpers
import com.example.model.BusSummary
import com.example.model.OrgMembership
import com.example.model.PendingJoinRequest
import com.example.ui.DriverSessionInfo
import com.example.ui.LocalAppStrings
import com.example.ui.components.ReportProblemDialog
import com.example.ui.components.appTestTag
import com.example.ui.components.openBatteryOptimizationSettings
import com.example.ui.design.AppBottomSheet
import com.example.ui.design.AppDialog
import com.example.ui.design.AppTopBar
import com.example.ui.design.Avatar
import com.example.ui.design.ConfirmDialog
import com.example.ui.design.DesignRadius
import com.example.ui.design.DesignSpacing
import com.example.ui.design.DestructiveButton
import com.example.ui.design.InfoCard
import com.example.ui.design.ListItemRow
import com.example.ui.design.LocalFeedbackController
import com.example.ui.design.PrimaryButton
import com.example.ui.design.ScreenScaffold
import com.example.ui.design.SecondaryButton
import com.example.ui.design.SectionHeader
import com.example.ui.design.TextActionButton
import com.example.ui.design.TransportUiPattern
import com.example.ui.design.UiPreferencesStore
import com.example.ui.design.performLightHapticIfEnabled
import kotlinx.coroutines.launch
import com.example.ui.i18n.transportUiStr
import com.example.ui.theme.LocalTransportArchSpec
import com.example.ui.theme.transportShapeFor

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
    vibrationFeedbackEnabled: Boolean = true,
    onSetVibrationFeedback: (Boolean) -> Unit = {},
    onBuildSupportReport: (() -> String)? = null,
    onOpenUserProfile: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isDemoMode = session.isDemoGuest || !config.useFirestoreDataSource
    val onLabel = strings.str(R.string.a11y_state_on)
    val offLabel = strings.str(R.string.a11y_state_off)
    val selLabel = strings.str(R.string.a11y_state_selected)
    val notSelLabel = strings.str(R.string.a11y_state_not_selected)
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val feedbackController = LocalFeedbackController.current
    val scope = rememberCoroutineScope()

    var showUnlinkDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showServiceModeSheet by remember { mutableStateOf(false) }
    var showChatbotSheet by remember { mutableStateOf(false) }
    var reportSnapshot by remember { mutableStateOf("") }

    var flagSecureEnabled by UiPreferencesStore.rememberFlagSecureEnabled(context)
    var crashlyticsEnabled by UiPreferencesStore.rememberCrashlyticsEnabled(context)
    val lifecycleOwner = LocalLifecycleOwner.current
    var isBatteryUnrestricted by remember(context) {
        mutableStateOf(DeviceLocationHelpers.isIgnoringBatteryOptimizations(context))
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isBatteryUnrestricted = DeviceLocationHelpers.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val canUseDeviceAuth = remember(context) {
        val status = BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        status == BiometricManager.BIOMETRIC_SUCCESS
    }

    ScreenScaffold(
        modifier = modifier,
        useBackdrop = false,
        topBar = {
            AppTopBar(
                title = strings.str(R.string.settings_title),
                showDemoChip = isDemoMode
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .appTestTag("settings_screen"),
            contentPadding = PaddingValues(
                start = DesignSpacing.screenMargin,
                end = DesignSpacing.screenMargin,
                top = DesignSpacing.sm,
                bottom = if (hasAdBannerBelow) 184.dp else 112.dp
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
        ) {
            // 1. Preferences
            item {
                SectionHeader(title = strings.str(R.string.settings_section_preferences))
            }
            item {
                InfoCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DesignSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                    ) {
                        var regionalCodePref by UiPreferencesStore.rememberRegionalLangCode(context)
                        val selectedRegionalCode = when (prefs.language) {
                            AppLanguage.HINDI -> "hi"
                            AppLanguage.ENGLISH -> if (regionalCodePref == "hi") "en" else regionalCodePref
                            AppLanguage.SYSTEM -> regionalCodePref
                        }
                        Text(
                            text = transportUiStr(strings.isHindi, "भाषा (13 प्रमुख भारतीय भाषाएँ)", "Language (13 Indian Languages)"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() }
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                        ) {
                            FilterChip(
                                selected = prefs.language == AppLanguage.SYSTEM,
                                onClick = {
                                    onSetLanguage(AppLanguage.SYSTEM)
                                },
                                label = { Text(strings.str(R.string.lang_system), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .chipA11y(prefs.language == AppLanguage.SYSTEM, selLabel, notSelLabel)
                                    .appTestTag("lang_system")
                            )
                            com.example.domain.DriverRouteGameAndCommunityEngine.featuredRegionalLanguages.forEach { lang ->
                                val isSel = prefs.language != AppLanguage.SYSTEM && selectedRegionalCode == lang.code
                                val chipTag = when (lang.code) {
                                    "en" -> "lang_english"
                                    "hi" -> "lang_hindi"
                                    else -> "lang_${lang.code}"
                                }
                                FilterChip(
                                    selected = isSel,
                                    onClick = {
                                        regionalCodePref = lang.code
                                        UiPreferencesStore.setRegionalLangCode(context, lang.code)
                                        onSetLanguage(if (lang.code == "hi") AppLanguage.HINDI else AppLanguage.ENGLISH)
                                    },
                                    label = { Text(lang.nativeLabel, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .chipA11y(isSel, selLabel, notSelLabel)
                                        .appTestTag(chipTag)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DesignSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                    ) {
                        Text(
                            text = strings.str(R.string.theme_label),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() }
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                        ) {
                            FilterChip(
                                selected = prefs.themeMode == AppThemeMode.SYSTEM,
                                onClick = { onSetThemeMode(AppThemeMode.SYSTEM) },
                                label = { Text(strings.str(R.string.theme_system), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.heightIn(min = 48.dp).chipA11y(prefs.themeMode == AppThemeMode.SYSTEM, selLabel, notSelLabel)
                            )
                            FilterChip(
                                selected = prefs.themeMode == AppThemeMode.LIGHT,
                                onClick = { onSetThemeMode(AppThemeMode.LIGHT) },
                                label = { Text(strings.str(R.string.theme_light), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.heightIn(min = 48.dp).chipA11y(prefs.themeMode == AppThemeMode.LIGHT, selLabel, notSelLabel)
                            )
                            FilterChip(
                                selected = prefs.themeMode == AppThemeMode.DARK,
                                onClick = { onSetThemeMode(AppThemeMode.DARK) },
                                label = { Text(strings.str(R.string.theme_dark), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.heightIn(min = 48.dp).chipA11y(prefs.themeMode == AppThemeMode.DARK, selLabel, notSelLabel)
                            )
                        }
                    }
                }
            }

            item {
                InfoCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DesignSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                    ) {
                        val currentUiPattern by UiPreferencesStore.rememberUiPattern(context)
                        var isUiPatternOverridden by remember {
                            mutableStateOf(UiPreferencesStore.isUiPatternOverridden(context))
                        }
                        Text(
                            text = transportUiStr(strings.isHindi, "सूट UI स्टाइल पैटर्न", "Suite UI Pattern"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() }
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                        ) {
                            FilterChip(
                                selected = !isUiPatternOverridden,
                                onClick = {
                                    UiPreferencesStore.clearUiPatternOverride(context)
                                    isUiPatternOverridden = false
                                },
                                label = {
                                    Text(
                                        text = strings.str(R.string.ui_pattern_follow_school),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .chipA11y(!isUiPatternOverridden, selLabel, notSelLabel)
                                    .appTestTag("transport_ui_pattern_follow_school")
                            )
                            TransportUiPattern.flagshipPatterns.forEach { pattern ->
                                val isSel = isUiPatternOverridden && currentUiPattern == pattern
                                FilterChip(
                                    selected = isSel,
                                    onClick = {
                                        UiPreferencesStore.setUiPatternOverride(context, pattern)
                                        isUiPatternOverridden = true
                                    },
                                    label = {
                                        Text(
                                            text = transportUiStr(strings.isHindi, pattern.labelHi, pattern.labelEn),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .chipA11y(isSel, selLabel, notSelLabel)
                                        .appTestTag("transport_ui_pattern_${pattern.wireValue}")
                                )
                            }
                        }
                        Text(
                            text = transportUiStr(strings.isHindi, currentUiPattern.subtitleHi, currentUiPattern.subtitleEn),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        com.example.ui.theme.TransportPatternMiniMockup(
                            pattern = currentUiPattern,
                            darkMode = com.example.ui.theme.LocalTransportColors.current.isDark,
                            isHindi = strings.isHindi
                        )
                    }
                }
            }

            item {
                val activeServiceMode by UiPreferencesStore.rememberTransportServiceMode(context)
                InfoCard {
                    ListItemRow(
                        title = transportUiStr(strings.isHindi, "वाहन सेवा मोड", "Fleet Service Mode"),
                        subtitle = transportUiStr(strings.isHindi, activeServiceMode.labelHi, activeServiceMode.labelEn),
                        leadingIcon = Icons.Rounded.DirectionsBus,
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null /* decorative */
                            )
                        },
                        onClick = { showServiceModeSheet = true },
                        modifier = Modifier.appTestTag("settings_service_mode_row")
                    )
                }
            }

            item {
                InfoCard {
                    ListItemRow(
                        title = strings.str(R.string.vibration_feedback_label),
                        subtitle = strings.str(R.string.vibration_feedback_subtitle),
                        leadingIcon = Icons.Rounded.Vibration,
                        trailing = {
                            Switch(
                                checked = vibrationFeedbackEnabled,
                                onCheckedChange = { enabled ->
                                    onSetVibrationFeedback(enabled)
                                    if (enabled) {
                                        haptics.performLightHapticIfEnabled(true)
                                    }
                                },
                                modifier = Modifier
                                    .switchA11y(vibrationFeedbackEnabled, onLabel, offLabel)
                                    .appTestTag("vibration_feedback_switch")
                            )
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                    ListItemRow(
                        title = strings.str(R.string.crashlytics_toggle_label),
                        subtitle = strings.str(R.string.crashlytics_toggle_subtitle),
                        leadingIcon = Icons.Rounded.Security,
                        trailing = {
                            Switch(
                                checked = crashlyticsEnabled,
                                onCheckedChange = { enabled ->
                                    crashlyticsEnabled = enabled
                                    CrashReporter.applyCollectionPreference(context, enabled)
                                },
                                modifier = Modifier
                                    .switchA11y(crashlyticsEnabled, onLabel, offLabel)
                                    .appTestTag("crashlytics_switch")
                            )
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                    ListItemRow(
                        title = strings.str(R.string.flag_secure_label),
                        subtitle = strings.str(R.string.flag_secure_subtitle),
                        leadingIcon = Icons.Rounded.ScreenshotMonitor,
                        trailing = {
                            Switch(
                                checked = flagSecureEnabled,
                                onCheckedChange = { enabled ->
                                    flagSecureEnabled = enabled
                                    UiPreferencesStore.setFlagSecureEnabled(context, enabled)
                                },
                                modifier = Modifier
                                    .switchA11y(flagSecureEnabled, onLabel, offLabel)
                                    .appTestTag("flag_secure_switch")
                            )
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                    ListItemRow(
                        title = strings.str(R.string.app_lock_label),
                        subtitle = if (canUseDeviceAuth) {
                            strings.str(R.string.app_lock_subtitle)
                        } else {
                            strings.str(R.string.app_lock_unavailable)
                        },
                        leadingIcon = Icons.Rounded.Lock,
                        enabled = canUseDeviceAuth,
                        trailing = {
                            val appLockChecked = prefs.appLockEnabled && canUseDeviceAuth
                            Switch(
                                checked = appLockChecked,
                                onCheckedChange = { enabled -> onSetAppLock(enabled) },
                                enabled = canUseDeviceAuth,
                                modifier = Modifier
                                    .switchA11y(appLockChecked, onLabel, offLabel)
                                    .appTestTag("app_lock_switch")
                            )
                        }
                    )
                }
            }

            // 2. Help & Diagnostics
            item {
                SectionHeader(title = strings.str(R.string.settings_section_help))
            }
            item {
                InfoCard {
                    ListItemRow(
                        title = transportUiStr(strings.isHindi, "सहायता चैटबॉट (ऑफ़लाइन)", "Instant Help Assistant (Offline)"),
                        subtitle = transportUiStr(strings.isHindi, "GPS, बोर्डिंग, बैटरी व थीम से जुड़े त्वरित उत्तर", "Quick answers on GPS, boarding, battery & themes"),
                        leadingIcon = Icons.Rounded.SupportAgent,
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null /* decorative */
                            )
                        },
                        onClick = { showChatbotSheet = true },
                        modifier = Modifier.appTestTag("settings_chatbot_row")
                    )
                }
            }
            item {
                InfoCard {
                    ListItemRow(
                        title = strings.str(R.string.battery_opt_settings_title),
                        subtitle = if (isBatteryUnrestricted) {
                            strings.str(R.string.battery_opt_status_unrestricted)
                        } else {
                            strings.str(R.string.battery_opt_status_optimized)
                        },
                        leadingIcon = Icons.Rounded.BatteryStd,
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null // decorative
                            )
                        },
                        onClick = { openBatteryOptimizationSettings(context) },
                        modifier = Modifier.appTestTag("battery_optimization_settings_row")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                    ListItemRow(
                        title = strings.str(R.string.report_problem_title),
                        subtitle = strings.str(R.string.report_problem_subtitle),
                        leadingIcon = Icons.Rounded.Feedback,
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null // decorative
                            )
                        },
                        onClick = {
                            reportSnapshot = onBuildSupportReport?.invoke() ?: buildFallbackSupportReport(
                                context = context,
                                session = session,
                                config = config,
                                selectedBus = selectedBus,
                                isHindi = strings.isHindi,
                                isBatteryUnrestricted = isBatteryUnrestricted
                            )
                            showReportDialog = true
                        },
                        modifier = Modifier.appTestTag("report_problem_button")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                    ListItemRow(
                        title = strings.str(R.string.link_check_action),
                        leadingIcon = Icons.Rounded.BugReport,
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null // decorative
                            )
                        },
                        onClick = onOpenLinkCheck,
                        modifier = Modifier.appTestTag("open_link_check_button")
                    )

                    if (isDemoMode) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        ListItemRow(
                            title = strings.str(R.string.demo_sim_access_removed_title),
                            subtitle = strings.str(R.string.demo_sim_access_removed_subtitle),
                            trailing = {
                                Switch(
                                    checked = demoMembershipRemoved,
                                    onCheckedChange = onSetDemoMembershipRemoved,
                                    modifier = Modifier
                                        .switchA11y(demoMembershipRemoved, onLabel, offLabel)
                                        .appTestTag("demo_membership_removed_switch")
                                )
                            }
                        )
                    }
                }
            }

            // 3. Account
            item {
                SectionHeader(title = strings.str(R.string.settings_section_account))
            }
            item {
                InfoCard {
                    val profileName = session.displayName.ifBlank { strings.str(R.string.driver_account_label) }
                    if (LocalDensity.current.fontScale >= 1.3f) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = DesignSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                        ) {
                            Avatar(
                                name = profileName,
                                photoUrl = null,
                                size = 48.dp
                            )
                            Text(
                                text = profileName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (session.email.isNotBlank()) {
                                Text(
                                    text = session.email,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = strings.str(R.string.uid_tail_label, session.uidTail),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = DesignSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.md)
                        ) {
                            Avatar(
                                name = profileName,
                                photoUrl = null,
                                size = 48.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profileName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (session.email.isNotBlank()) {
                                    Text(
                                        text = session.email,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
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

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                    if (onOpenUserProfile != null) {
                        SecondaryButton(
                            text = com.example.ui.i18n.transportUiStr(strings.isHindi, "मेरी प्रोफ़ाइल संपादित करें", "Edit My Profile"),
                            onClick = onOpenUserProfile,
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("edit_driver_profile_button")
                        )
                    }

                    SecondaryButton(
                        text = strings.str(R.string.sign_out_action),
                        onClick = { showSignOutDialog = true },
                        leadingIcon = Icons.AutoMirrored.Rounded.Logout,
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("sign_out_button")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                    ) {
                        DestructiveButton(
                            text = strings.str(R.string.delete_account_action),
                            onClick = { showDeleteDialog = true },
                            leadingIcon = Icons.Rounded.DeleteForever,
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("delete_account_button")
                        )
                        Text(
                            text = strings.str(R.string.settings_delete_account_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = DesignSpacing.sm)
                        )
                    }
                }
            }

            // 3. Schools & Buses
            item {
                SectionHeader(title = strings.str(R.string.settings_section_schools_buses))
            }
            item {
                InfoCard(modifier = Modifier.appTestTag("settings_my_schools_card")) {
                    Row(
                        modifier = Modifier.padding(horizontal = DesignSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Apartment,
                            contentDescription = null, // decorative
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = strings.str(R.string.settings_my_schools_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() }
                        )
                    }

                    val activeOrAllMemberships = memberships
                    if (activeOrAllMemberships.isEmpty() && pendingRequests.isEmpty()) {
                        Text(
                            text = strings.str(R.string.settings_no_schools_yet),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = DesignSpacing.sm)
                        )
                    } else {
                        activeOrAllMemberships.forEach { mem ->
                            Surface(
                                shape = transportShapeFor(LocalTransportArchSpec.current, 12),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(DesignSpacing.md),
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
                            val pendingRowShape = transportShapeFor(LocalTransportArchSpec.current, 12)
                            Surface(
                                shape = pendingRowShape,
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(pendingRowShape)
                                    .clickable(role = Role.Button, onClick = onOpenWaitingStatus)
                                    .semantics(mergeDescendants = true) {}
                                    .appTestTag("settings_pending_request_row")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = DesignSpacing.md, vertical = DesignSpacing.sm),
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
                                        contentDescription = null // decorative
                                    )
                                }
                            }
                        }

                        if (activeOrAllMemberships.isNotEmpty()) {
                            Text(
                                text = strings.str(R.string.settings_to_leave_ask_school),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = DesignSpacing.sm)
                            )
                        }
                    }

                    SecondaryButton(
                        text = if (activeOrAllMemberships.isEmpty()) {
                            strings.str(R.string.home_join_school_button)
                        } else {
                            strings.str(R.string.settings_join_another_school)
                        },
                        onClick = onNavigateJoinOrg,
                        leadingIcon = Icons.Rounded.Add,
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("settings_join_school_button")
                    )

                    if (hasActiveOrgMembership || selectedBus != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        Row(
                            modifier = Modifier.padding(horizontal = DesignSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DirectionsBus,
                                contentDescription = null, // decorative
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = strings.str(R.string.bus_management_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.semantics { heading() }
                            )
                        }
                    }
                    if (hasActiveOrgMembership) {
                        SecondaryButton(
                            text = strings.str(R.string.add_bus_button),
                            onClick = onNavigateAddBus,
                            leadingIcon = Icons.Rounded.Add,
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("settings_add_bus_button")
                        )
                    }
                    if (selectedBus != null) {
                        SecondaryButton(
                            text = strings.str(R.string.unlink_bus_action),
                            onClick = { showUnlinkDialog = true },
                            enabled = !isUnlinking,
                            leadingIcon = Icons.Rounded.LinkOff,
                            modifier = Modifier
                                .fillMaxWidth()
                                .appTestTag("unlink_bus_button")
                        )
                    }
                }
            }

            // 4. Privacy & Ads (when ad privacy options or demo controls are relevant)
            if (isPrivacyOptionsRequired || isDemoMode) {
                item {
                    SectionHeader(title = strings.str(R.string.settings_section_privacy_ads))
                }
                item {
                    InfoCard {
                        if (isPrivacyOptionsRequired) {
                            ListItemRow(
                                title = strings.str(R.string.ad_privacy_options_title),
                                subtitle = strings.str(R.string.ad_privacy_options_subtitle),
                                leadingIcon = Icons.Rounded.PrivacyTip,
                                trailing = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null // decorative
                                    )
                                },
                                onClick = onOpenAdPrivacyOptions,
                                modifier = Modifier.appTestTag("ad_privacy_options_button")
                            )
                        }
                        if (isDemoMode) {
                            if (isPrivacyOptionsRequired) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                            }
                            ListItemRow(
                                title = strings.str(R.string.demo_sim_plan_gating_title),
                                subtitle = strings.str(R.string.demo_sim_plan_gating_subtitle),
                                trailing = {
                                    Switch(
                                        checked = demoPlanGatingEnabled,
                                        onCheckedChange = onSetDemoPlanGatingEnabled,
                                        modifier = Modifier
                                            .switchA11y(demoPlanGatingEnabled, onLabel, offLabel)
                                            .appTestTag("demo_plan_gating_switch")
                                    )
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                            ListItemRow(
                                title = strings.str(R.string.demo_sim_rewarded_fail_title),
                                subtitle = strings.str(R.string.demo_sim_rewarded_fail_subtitle),
                                trailing = {
                                    Switch(
                                        checked = demoSimulateRewardedFailure,
                                        onCheckedChange = onSetDemoSimulateRewardedFailure,
                                        modifier = Modifier
                                            .switchA11y(demoSimulateRewardedFailure, onLabel, offLabel)
                                            .appTestTag("demo_rewarded_fail_switch")
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // 5. Legal & About
            item {
                SectionHeader(title = strings.str(R.string.settings_section_legal))
            }
            item {
                InfoCard {
                    LegalInfoRow(
                        label = strings.str(R.string.version_label),
                        value = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                    )
                    val privacyPolicyUrl = config.privacyPolicyUrl.trim()
                    if (privacyPolicyUrl.startsWith("https://", ignoreCase = true)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        LegalLinkRow(
                            label = strings.str(R.string.privacy_policy_label),
                            url = privacyPolicyUrl,
                            notSetLabel = strings.str(R.string.link_not_set_yet),
                            modifier = Modifier.appTestTag("settings_privacy_policy_row"),
                            onOpenUrl = { url -> openExternalUrl(context, url) }
                        )
                    }
                    val termsUrl = config.termsUrl.trim()
                    if (termsUrl.startsWith("https://", ignoreCase = true)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        LegalLinkRow(
                            label = strings.str(R.string.terms_label),
                            url = termsUrl,
                            notSetLabel = strings.str(R.string.link_not_set_yet),
                            modifier = Modifier.appTestTag("settings_terms_row"),
                            onOpenUrl = { url -> openExternalUrl(context, url) }
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    LegalInfoRow(
                        label = strings.str(R.string.support_email_label),
                        value = config.supportEmail.ifBlank { strings.str(R.string.link_not_set_yet) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    SecondaryButton(
                        text = strings.str(R.string.open_source_licenses),
                        onClick = { showLicensesDialog = true },
                        leadingIcon = Icons.Rounded.Gavel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("open_source_licenses_button")
                    )
                }
            }
        }
    }

    if (showUnlinkDialog && selectedBus != null) {
        val busLabel = selectedBus.busName.ifBlank { selectedBus.busNumber }
        ConfirmDialog(
            title = strings.str(R.string.unlink_confirm_title),
            message = strings.str(R.string.unlink_confirm_message, busLabel),
            confirmText = strings.str(R.string.action_confirm),
            cancelText = strings.str(R.string.action_cancel),
            isDestructive = true,
            destructiveWarningSentence = strings.str(R.string.destructive_unlink_warning),
            onConfirm = {
                showUnlinkDialog = false
                onSelfUnlinkCurrentBus()
            },
            onDismiss = { showUnlinkDialog = false }
        )
    }

    if (showSignOutDialog) {
        ConfirmDialog(
            title = strings.str(R.string.sign_out_confirm_title),
            message = strings.str(R.string.sign_out_confirm_message),
            confirmText = strings.str(R.string.sign_out_action),
            cancelText = strings.str(R.string.action_cancel),
            isDestructive = true,
            destructiveWarningSentence = strings.str(R.string.destructive_sign_out_warning),
            onConfirm = {
                showSignOutDialog = false
                onSignOut()
            },
            onDismiss = { showSignOutDialog = false }
        )
    }

    if (showDeleteDialog) {
        ConfirmDialog(
            title = strings.str(R.string.delete_account_confirm_title),
            message = strings.str(R.string.delete_account_confirm_message),
            confirmText = strings.str(R.string.delete_account_action),
            cancelText = strings.str(R.string.action_cancel),
            isDestructive = true,
            destructiveWarningSentence = strings.str(R.string.destructive_delete_warning),
            onConfirm = {
                showDeleteDialog = false
                onStartDeletion()
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    if (showServiceModeSheet) {
        AppBottomSheet(
            onDismissRequest = { showServiceModeSheet = false },
            title = transportUiStr(strings.isHindi, "वाहन सेवा मोड", "Fleet Service Mode")
        ) {
            com.example.ui.components.TransportServiceModeCard(
                showSlotGrouping = false
            )
        }
    }

    if (showChatbotSheet) {
        AppBottomSheet(
            onDismissRequest = { showChatbotSheet = false },
            title = transportUiStr(strings.isHindi, "सहायता चैटबॉट (ऑफ़लाइन)", "Instant Help Assistant (Offline)")
        ) {
            com.example.ui.components.TransportSupportChatbotCard(
                isHindi = strings.isHindi
            )
        }
    }

    if (showLicensesDialog) {
        AppDialog(onDismissRequest = { showLicensesDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
            ) {
                Text(
                    text = strings.str(R.string.open_source_licenses),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = "• AndroidX & Jetpack Compose (Apache 2.0)\n" +
                        "• Material Design 3 Components (Apache 2.0)\n" +
                        "• Firebase Android SDKs — Auth, Firestore, Remote Config, Crashlytics, App Check (Apache 2.0)\n" +
                        "• Jetpack Credential Manager & Biometric (Apache 2.0)\n" +
                        "• Coil Image Loading (Apache 2.0)\n" +
                        "• Kotlin Coroutines (Apache 2.0)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextActionButton(
                        text = strings.str(R.string.action_close),
                        onClick = { showLicensesDialog = false }
                    )
                }
            }
        }
    }

    if (showReportDialog) {
        ReportProblemDialog(
            reportText = reportSnapshot,
            supportEmail = config.supportEmail,
            onDismiss = { showReportDialog = false },
            onCopied = {
                feedbackController?.showSuccess(
                    strings.str(R.string.report_problem_copied),
                    isCritical = false
                )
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
                is AccountDeletionState.CheckingConnectivity ->
                    strings.str(R.string.delete_checking_connectivity)
                is AccountDeletionState.EndingActiveTrip ->
                    strings.str(R.string.delete_ending_active_trip)
                is AccountDeletionState.UnlinkingBuses ->
                    strings.str(
                        R.string.delete_unlinking_buses_fmt,
                        deletionState.completed,
                        deletionState.total
                    )
                is AccountDeletionState.CleaningJoinRequests ->
                    strings.str(R.string.delete_cleaning_join_requests)
                is AccountDeletionState.DeletingAuthUser ->
                    strings.str(R.string.delete_deleting_account)
                is AccountDeletionState.WipingLocalData ->
                    strings.str(R.string.delete_cleaning_local_data)
            }
            AppDialog(
                onDismissRequest = {},
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            ) {
                Text(
                    text = strings.str(R.string.delete_account_action),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() }
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.md)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Text(statusText, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        is AccountDeletionState.NeedsReauthentication -> {
            AppDialog(onDismissRequest = onResetDeletionState) {
                Text(
                    text = strings.str(R.string.delete_reauth_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = strings.str(R.string.delete_reauth_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                var reauthError by remember { mutableStateOf<String?>(null) }
                if (!reauthError.isNullOrBlank()) {
                    Surface(
                        shape = transportShapeFor(LocalTransportArchSpec.current, 12),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = reauthError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(DesignSpacing.sm)
                        )
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.md, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                ) {
                    TextActionButton(
                        text = strings.str(R.string.action_cancel),
                        onClick = onResetDeletionState
                    )
                    PrimaryButton(
                        text = strings.str(R.string.delete_reauth_button),
                        onClick = {
                            reauthError = null
                            scope.launch {
                                val outcome = GoogleAuthHelper.requestInteractiveGoogleIdToken(context)
                                when (outcome) {
                                    is GoogleSignInOutcome.Success -> onCompleteDeletionReauth(outcome.idToken)
                                    is GoogleSignInOutcome.Error -> reauthError = outcome.message.ifBlank {
                                        transportUiStr(strings.isHindi, "पुनः सत्यापन विफल हुआ। कृपया फिर प्रयास करें।", "Re-authentication failed. Please try again.")
                                    }
                                    is GoogleSignInOutcome.Cancelled -> Unit
                                }
                            }
                        }
                    )
                }
            }
        }
        is AccountDeletionState.Failed -> {
            val failure = deletionState.failure
            AppDialog(onDismissRequest = onResetDeletionState) {
                Text(
                    text = transportUiStr(strings.isHindi, failure.titleHi, failure.titleEn),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = transportUiStr(strings.isHindi, failure.messageHi, failure.messageEn),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextActionButton(
                        text = strings.str(R.string.action_close),
                        onClick = onResetDeletionState
                    )
                }
            }
        }
        AccountDeletionState.Idle,
        AccountDeletionState.Completed -> Unit
    }
}

private fun Modifier.switchA11y(checked: Boolean, onLabel: String, offLabel: String): Modifier =
    semantics {
        role = Role.Switch
        stateDescription = if (checked) onLabel else offLabel
    }

private fun Modifier.chipA11y(selected: Boolean, selLabel: String, notSelLabel: String): Modifier =
    semantics { stateDescription = if (selected) selLabel else notSelLabel }

@Composable
private fun LegalInfoRow(label: String, value: String) {
    val rowMod = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .padding(horizontal = DesignSpacing.sm, vertical = DesignSpacing.xs)
    if (LocalDensity.current.fontScale >= 1.3f) {
        Column(modifier = rowMod, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text = value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
    } else {
        Row(
            modifier = rowMod,
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun LegalLinkRow(
    label: String,
    url: String,
    notSetLabel: String,
    modifier: Modifier = Modifier,
    onOpenUrl: (String) -> Unit
) {
    val trimmedUrl = url.trim()
    val hasValidUrl = trimmedUrl.startsWith("https://", ignoreCase = true)
    val rowMod = modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(transportShapeFor(LocalTransportArchSpec.current, 12))
        .let { m -> if (hasValidUrl) m.clickable(role = Role.Button) { onOpenUrl(trimmedUrl) } else m }
        .padding(horizontal = DesignSpacing.sm, vertical = DesignSpacing.xs)
    val valueText = if (hasValidUrl) trimmedUrl else notSetLabel
    val valueColor = if (hasValidUrl) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    if (LocalDensity.current.fontScale >= 1.3f) {
        Row(modifier = rowMod, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(text = valueText, style = MaterialTheme.typography.bodySmall, color = valueColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (hasValidUrl) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null, // decorative
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        Row(modifier = rowMod, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodySmall,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (hasValidUrl) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null, // decorative
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun openExternalUrl(context: android.content.Context, url: String) {
    val trimmedUrl = url.trim()
    if (!trimmedUrl.startsWith("https://", ignoreCase = true)) return
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmedUrl))
        context.startActivity(intent)
    } catch (_: Exception) {
        // Ignore if no browser installed
    }
}

private fun buildFallbackSupportReport(
    context: android.content.Context,
    session: DriverSessionInfo,
    config: AppConfigState,
    selectedBus: BusSummary?,
    isHindi: Boolean,
    isBatteryUnrestricted: Boolean
): String {
    val hasFine = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val hasNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    return SupportReportBuilder.build(
        SupportReportInput(
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            sdkInt = Build.VERSION.SDK_INT,
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            languageCode = if (isHindi) "hi" else "en",
            isDemoMode = session.isDemoGuest || !config.useFirestoreDataSource,
            uidTail = session.uidTail,
            busCount = if (selectedBus != null) 1 else 0,
            hasSelectedBus = selectedBus != null,
            selectedBusStatus = selectedBus?.status?.name ?: "NONE",
            tripPhase = "UNKNOWN",
            tripMode = "UNKNOWN",
            tripPingsSent = 0,
            dailyPingsSent = 0,
            pendingBoardingCount = 0,
            failedBoardingCount = 0,
            pendingTripCount = 0,
            appCheckState = config.appCheckState.name,
            remoteConfigStatus = config.remoteConfigStatus.name,
            hasFineLocation = hasFine,
            hasNotificationPermission = hasNotif,
            isIgnoringBatteryOptimizations = isBatteryUnrestricted,
            isAccessPaused = false,
            lastAccessErrorCode = null,
            isNetworkOnline = true,
            maskedErrors = MaskedErrorDiagnosticsStore.snapshot(context),
            nowMs = System.currentTimeMillis()
        )
    )
}
