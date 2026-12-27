package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading as headingSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.location.DeviceLocationHelpers
import com.example.model.BusSummary
import com.example.model.RouteShift
import com.example.model.TripMode
import com.example.ui.LocalAppStrings
import com.example.ui.components.appTestTag
import com.example.ui.design.AppTopBar
import com.example.ui.design.DesignSpacing
import com.example.ui.design.DesignTouch
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.ScreenScaffold
import com.example.ui.design.SecondaryButton

enum class TripGateStep {
    CONSENT,
    LOCATION_RATIONALE,
    NOTIFICATION_RATIONALE,
    PERMISSION_DENIED,
    LOCATION_SERVICES_OFF
}

enum class PermissionDeniedReason {
    LOCATION_ALL_DENIED,
    LOCATION_COARSE_ONLY,
    NOTIFICATION_DENIED
}

fun classifyLocationDeniedReason(
    coarseGranted: Boolean,
    fineGranted: Boolean
): PermissionDeniedReason? = when {
    fineGranted -> null
    coarseGranted -> PermissionDeniedReason.LOCATION_COARSE_ONLY
    else -> PermissionDeniedReason.LOCATION_ALL_DENIED
}

@Composable
fun TripConsentFlowScreen(
    bus: BusSummary,
    shift: RouteShift,
    locationNoticeUrl: String,
    isDemoMode: Boolean,
    onAllReadyStartTrip: () -> Unit,
    onBack: () -> Unit,
    tripMode: TripMode = TripMode.GPS,
    initialStep: TripGateStep = TripGateStep.CONSENT,
    initialDeniedReason: PermissionDeniedReason? = null,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val strings = LocalAppStrings.current
    var step by remember { mutableStateOf(initialStep) }
    var deniedReason by remember { mutableStateOf(initialDeniedReason) }
    var isCoarseOnlyRationale by remember {
        mutableStateOf(
            !hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) &&
                hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }

    fun evaluatePostConsentStep(): TripGateStep {
        val hasFine = hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        if (!hasFine) {
            isCoarseOnlyRationale = hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
            return TripGateStep.LOCATION_RATIONALE
        }
        val needsNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        if (needsNotif) return TripGateStep.NOTIFICATION_RATIONALE
        if (!isDemoMode && !DeviceLocationHelpers.isLocationEnabled(context)) {
            return TripGateStep.LOCATION_SERVICES_OFF
        }
        return TripGateStep.CONSENT // sentinel handled by caller
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (!isDemoMode && !DeviceLocationHelpers.isLocationEnabled(context)) {
                step = TripGateStep.LOCATION_SERVICES_OFF
            } else {
                onAllReadyStartTrip()
            }
        } else {
            deniedReason = PermissionDeniedReason.NOTIFICATION_DENIED
            step = TripGateStep.PERMISSION_DENIED
        }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val fineGranted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarseGranted = results[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        val failureReason = classifyLocationDeniedReason(
            coarseGranted = coarseGranted,
            fineGranted = fineGranted
        )
        if (failureReason != null) {
            deniedReason = failureReason
            step = TripGateStep.PERMISSION_DENIED
            return@rememberLauncherForActivityResult
        }
        val needsNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        if (needsNotif) {
            step = TripGateStep.NOTIFICATION_RATIONALE
        } else if (!isDemoMode && !DeviceLocationHelpers.isLocationEnabled(context)) {
            step = TripGateStep.LOCATION_SERVICES_OFF
        } else {
            onAllReadyStartTrip()
        }
    }

    ScreenScaffold(
        modifier = modifier,
        topBar = {
            AppTopBar(
                title = strings.str(R.string.trip_consent_title),
                onBack = onBack,
                backTestTag = "trip_consent_back_button",
                showDemoChip = isDemoMode
            )
        }
    ) { innerPadding ->
        when (step) {
            TripGateStep.CONSENT -> {
                TripConsentContent(
                    busLabel = bus.busName.ifBlank { bus.busNumber.ifBlank { bus.busKey } },
                    busKey = bus.busKey,
                    shift = shift,
                    locationNoticeUrl = locationNoticeUrl,
                    onOpenNoticeUrl = { url -> openExternalHttpsUrl(context, url) },
                    onAgreeClick = {
                        if (tripMode == TripMode.MANUAL) {
                            onAllReadyStartTrip()
                        } else {
                            val next = evaluatePostConsentStep()
                            val fineReady = hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                            val notifReady = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                                hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                            val gpsReady = isDemoMode || DeviceLocationHelpers.isLocationEnabled(context)
                            if (fineReady && notifReady && gpsReady) {
                                onAllReadyStartTrip()
                            } else {
                                step = next
                            }
                        }
                    },
                    onCancel = onBack,
                    tripMode = tripMode,
                    modifier = Modifier.padding(innerPadding)
                )
            }

            TripGateStep.LOCATION_RATIONALE -> {
                TripPermissionRationaleContent(
                    isNotificationStep = false,
                    isCoarseOnly = isCoarseOnlyRationale,
                    onGrantClick = {
                        locationLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    },
                    onBack = onBack,
                    modifier = Modifier.padding(innerPadding)
                )
            }

            TripGateStep.NOTIFICATION_RATIONALE -> {
                TripPermissionRationaleContent(
                    isNotificationStep = true,
                    isCoarseOnly = false,
                    onGrantClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onAllReadyStartTrip()
                        }
                    },
                    onBack = onBack,
                    modifier = Modifier.padding(innerPadding)
                )
            }

            TripGateStep.PERMISSION_DENIED -> {
                val resolvedReason = deniedReason ?: when {
                    !hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) &&
                        hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ->
                        PermissionDeniedReason.LOCATION_COARSE_ONLY
                    !hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ->
                        PermissionDeniedReason.LOCATION_ALL_DENIED
                    else -> PermissionDeniedReason.NOTIFICATION_DENIED
                }
                TripPermissionDeniedContent(
                    deniedReason = resolvedReason,
                    onOpenAppSettings = { openAppDetailsSettings(context) },
                    onRetryCheck = {
                        val fineReady = hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                        val notifReady = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                            hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                        when {
                            !fineReady -> {
                                isCoarseOnlyRationale = hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                                step = TripGateStep.LOCATION_RATIONALE
                            }
                            !notifReady -> step = TripGateStep.NOTIFICATION_RATIONALE
                            !isDemoMode && !DeviceLocationHelpers.isLocationEnabled(context) ->
                                step = TripGateStep.LOCATION_SERVICES_OFF
                            else -> onAllReadyStartTrip()
                        }
                    },
                    onBack = onBack,
                    modifier = Modifier.padding(innerPadding)
                )
            }

            TripGateStep.LOCATION_SERVICES_OFF -> {
                TripGpsDisabledContent(
                    onEnableLocationSettings = { openLocationSettings(context) },
                    onRetryCheck = {
                        if (DeviceLocationHelpers.isLocationEnabled(context)) {
                            onAllReadyStartTrip()
                        }
                    },
                    onBack = onBack,
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }
}

@Composable
fun TripConsentContent(
    busLabel: String,
    shift: RouteShift,
    locationNoticeUrl: String,
    onOpenNoticeUrl: (String) -> Unit,
    onAgreeClick: () -> Unit,
    onCancel: () -> Unit,
    tripMode: TripMode = TripMode.GPS,
    busKey: String = "",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val savedPreTrip = remember(busKey, busLabel) {
        com.example.ui.design.UiPreferencesStore.getPreTripChecklist(
            context = context,
            busKey = busKey.ifBlank { busLabel }
        )
    }
    val shiftText = when (shift) {
        RouteShift.MORNING -> strings.str(R.string.shift_morning)
        RouteShift.EVENING -> strings.str(R.string.shift_evening)
        RouteShift.BOTH -> strings.str(R.string.shift_both)
    }
    val hasValidUrl = locationNoticeUrl.startsWith("https://", ignoreCase = true)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .appTestTag("trip_consent_screen"),
        contentPadding = PaddingValues(DesignSpacing.screenMargin),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
    ) {
        item {
            InfoCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PrivacyTip,
                        contentDescription = null, // decorative
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (tripMode == TripMode.MANUAL) {
                                strings.str(R.string.trip_consent_manual_subtitle, busLabel)
                            } else {
                                strings.str(R.string.trip_consent_subtitle, busLabel)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = shiftText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                DisclosureBlock(
                    heading = strings.str(R.string.trip_consent_shared_heading),
                    body = if (tripMode == TripMode.MANUAL) {
                        strings.str(R.string.trip_consent_manual_shared_body)
                    } else {
                        strings.str(R.string.trip_consent_shared_body)
                    }
                )

                DisclosureBlock(
                    heading = strings.str(R.string.trip_consent_not_shared_heading),
                    body = if (tripMode == TripMode.MANUAL) {
                        strings.str(R.string.trip_consent_manual_not_shared_body)
                    } else {
                        strings.str(R.string.trip_consent_not_shared_body)
                    }
                )

                DisclosureBlock(
                    heading = strings.str(R.string.trip_consent_stop_heading),
                    body = strings.str(R.string.trip_consent_stop_body)
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                val stackNoticeRow = LocalDensity.current.fontScale >= 1.3f
                val noticeLabel = strings.str(R.string.trip_consent_school_notice_label)
                val noticeValue = if (hasValidUrl) locationNoticeUrl else strings.str(R.string.link_not_set_yet)
                val noticeValueColor = if (hasValidUrl) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                val noticeModifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DesignTouch.minTarget)
                    .let { m -> if (hasValidUrl) m.clickable(role = Role.Button) { onOpenNoticeUrl(locationNoticeUrl) } else m }
                if (stackNoticeRow) {
                    Column(
                        modifier = noticeModifier.padding(vertical = DesignSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                    ) {
                        Text(
                            text = noticeLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = noticeValue,
                            style = MaterialTheme.typography.bodySmall,
                            color = noticeValueColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Row(
                        modifier = noticeModifier,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = noticeLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(DesignSpacing.sm))
                        Text(
                            text = noticeValue,
                            style = MaterialTheme.typography.bodySmall,
                            color = noticeValueColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        item {
            var brakesOk by remember { mutableStateOf(savedPreTrip.brakesOk) }
            var kitOk by remember { mutableStateOf(savedPreTrip.kitOk) }
            var doorsOk by remember { mutableStateOf(savedPreTrip.doorsOk) }
            var helplineOk by remember { mutableStateOf(savedPreTrip.helplineOk) }
            var startOdo by remember { mutableStateOf(savedPreTrip.startOdometerKm) }
            val readyCount = listOf(brakesOk, kitOk, doorsOk, helplineOk).count { it }
            val effectiveKey = busKey.ifBlank { busLabel }

            fun persistChecklist(
                b: Boolean = brakesOk,
                k: Boolean = kitOk,
                d: Boolean = doorsOk,
                h: Boolean = helplineOk,
                odo: String = startOdo
            ) {
                com.example.ui.design.UiPreferencesStore.savePreTripChecklist(
                    context = context,
                    busKey = effectiveKey,
                    state = com.example.ui.design.PreTripChecklistState(
                        brakesOk = b,
                        kitOk = k,
                        doorsOk = d,
                        helplineOk = h,
                        startOdometerKm = odo
                    )
                )
            }

            InfoCard(modifier = Modifier.appTestTag("trip_safety_checklist_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.str(R.string.trip_safety_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { headingSemantics() }
                    )
                    com.example.ui.design.StatusChip(
                        text = strings.str(R.string.trip_safety_ready_fmt, readyCount),
                        tone = if (readyCount == 4) {
                            com.example.ui.design.StatusTone.SUCCESS
                        } else {
                            com.example.ui.design.StatusTone.INFO
                        },
                        modifier = Modifier.appTestTag("trip_safety_ready_chip")
                    )
                }

                listOf(
                    Triple(brakesOk, R.string.trip_safety_brakes) { v: Boolean ->
                        brakesOk = v
                        persistChecklist(b = v)
                    },
                    Triple(kitOk, R.string.trip_safety_first_aid) { v: Boolean ->
                        kitOk = v
                        persistChecklist(k = v)
                    },
                    Triple(doorsOk, R.string.trip_safety_doors) { v: Boolean ->
                        doorsOk = v
                        persistChecklist(d = v)
                    },
                    Triple(helplineOk, R.string.trip_safety_helpline) { v: Boolean ->
                        helplineOk = v
                        persistChecklist(h = v)
                    }
                ).forEachIndexed { idx, (checked, labelRes, onChange) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DesignTouch.minTarget)
                            .clickable(role = Role.Checkbox) { onChange(!checked) }
                            .appTestTag("trip_safety_row_$idx"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                    ) {
                        androidx.compose.material3.Checkbox(
                            checked = checked,
                            onCheckedChange = null
                        )
                        Text(
                            text = strings.str(labelRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                com.example.ui.design.FormField(
                    value = startOdo,
                    onValueChange = { next ->
                        val cleaned = next.filter { it.isDigit() || it == '.' }.take(10)
                        startOdo = cleaned
                        persistChecklist(odo = cleaned)
                    },
                    label = strings.str(R.string.trip_safety_odometer_label),
                    singleLine = true,
                    modifier = Modifier.appTestTag("trip_safety_odometer_input")
                )

                if (readyCount < 4) {
                    SecondaryButton(
                        text = strings.str(R.string.trip_safety_mark_all),
                        onClick = {
                            brakesOk = true
                            kitOk = true
                            doorsOk = true
                            helplineOk = true
                            persistChecklist(b = true, k = true, d = true, h = true)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("trip_safety_mark_all_btn")
                    )
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = DesignTouch.maxContentWidth),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
            ) {
                PrimaryButton(
                    text = if (tripMode == TripMode.MANUAL) {
                        strings.str(R.string.trip_consent_manual_agree_button)
                    } else {
                        strings.str(R.string.trip_consent_agree_button)
                    },
                    onClick = onAgreeClick,
                    leadingIcon = Icons.Rounded.LocationOn,
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("trip_consent_agree_button")
                )

                SecondaryButton(
                    text = strings.str(R.string.action_cancel),
                    onClick = onCancel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("trip_consent_cancel_button")
                )
            }
        }
    }
}

@Composable
private fun DisclosureBlock(heading: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)) {
        Text(
            text = heading,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { headingSemantics() }
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun TripPermissionRationaleContent(
    isNotificationStep: Boolean,
    isCoarseOnly: Boolean = false,
    onGrantClick: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val titleRes = when {
        isNotificationStep -> R.string.perm_notification_title
        isCoarseOnly -> R.string.perm_location_coarse_rationale_title
        else -> R.string.perm_location_title
    }
    val bodyRes = when {
        isNotificationStep -> R.string.perm_notification_rationale
        isCoarseOnly -> R.string.perm_location_coarse_rationale_body
        else -> R.string.perm_location_rationale
    }
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .appTestTag("trip_permission_rationale_screen"),
        contentPadding = PaddingValues(DesignSpacing.screenMargin),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
    ) {
        item {
            InfoCard(
                modifier = if (!isNotificationStep && isCoarseOnly) {
                    Modifier.appTestTag("trip_permission_rationale_coarse")
                } else {
                    Modifier
                }
            ) {
                Icon(
                    imageVector = if (isNotificationStep) {
                        Icons.Rounded.NotificationsActive
                    } else {
                        Icons.Rounded.LocationOn
                    },
                    contentDescription = strings.str(
                        if (isNotificationStep) R.string.cd_notification_icon else R.string.cd_location_icon
                    ),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    text = strings.str(titleRes),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { headingSemantics() }
                )
                Text(
                    text = strings.str(bodyRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(DesignSpacing.xs))
                PrimaryButton(
                    text = if (isNotificationStep) {
                        strings.str(R.string.perm_grant_notification_button)
                    } else {
                        strings.str(R.string.perm_grant_location_button)
                    },
                    onClick = onGrantClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("grant_permission_button")
                )
                SecondaryButton(
                    text = strings.str(R.string.action_cancel),
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun TripPermissionDeniedContent(
    deniedReason: PermissionDeniedReason = PermissionDeniedReason.LOCATION_ALL_DENIED,
    onOpenAppSettings: () -> Unit,
    onRetryCheck: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val (titleRes, bodyRes, reasonTag) = when (deniedReason) {
        PermissionDeniedReason.LOCATION_ALL_DENIED -> Triple(
            R.string.perm_denied_location_all_title,
            R.string.perm_denied_location_all_body,
            "perm_denied_reason_location_all"
        )
        PermissionDeniedReason.LOCATION_COARSE_ONLY -> Triple(
            R.string.perm_denied_location_coarse_title,
            R.string.perm_denied_location_coarse_body,
            "perm_denied_reason_location_coarse"
        )
        PermissionDeniedReason.NOTIFICATION_DENIED -> Triple(
            R.string.perm_denied_notification_title,
            R.string.perm_denied_notification_body,
            "perm_denied_reason_notification"
        )
    }
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .appTestTag("trip_permission_denied_screen"),
        contentPadding = PaddingValues(DesignSpacing.screenMargin),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
    ) {
        item {
            InfoCard(modifier = Modifier.appTestTag(reasonTag)) {
                Icon(
                    imageVector = if (deniedReason == PermissionDeniedReason.NOTIFICATION_DENIED) {
                        Icons.Rounded.NotificationsActive
                    } else {
                        Icons.Rounded.Shield
                    },
                    contentDescription = strings.str(R.string.cd_warning_icon),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    text = strings.str(titleRes),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { headingSemantics() }
                )
                Text(
                    text = strings.str(bodyRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PrimaryButton(
                    text = strings.str(R.string.perm_open_settings_button),
                    onClick = onOpenAppSettings,
                    leadingIcon = Icons.Rounded.Settings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("open_app_settings_button")
                )
                SecondaryButton(
                    text = strings.str(R.string.action_retry),
                    onClick = onRetryCheck,
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("perm_denied_retry_button")
                )
                SecondaryButton(
                    text = strings.str(R.string.action_back),
                    onClick = onBack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("perm_denied_back_button")
                )
            }
        }
    }
}

@Composable
fun TripGpsDisabledContent(
    onEnableLocationSettings: () -> Unit,
    onRetryCheck: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .appTestTag("trip_gps_disabled_screen"),
        contentPadding = PaddingValues(DesignSpacing.screenMargin),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
    ) {
        item {
            InfoCard {
                Icon(
                    imageVector = Icons.Rounded.GpsOff,
                    contentDescription = strings.str(R.string.cd_gps_off_icon),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    text = strings.str(R.string.gps_off_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { headingSemantics() }
                )
                Text(
                    text = strings.str(R.string.gps_off_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PrimaryButton(
                    text = strings.str(R.string.gps_open_settings_button),
                    onClick = onEnableLocationSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("open_location_settings_button")
                )
                SecondaryButton(
                    text = strings.str(R.string.action_retry),
                    onClick = onRetryCheck,
                    modifier = Modifier.fillMaxWidth()
                )
                SecondaryButton(
                    text = strings.str(R.string.action_back),
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private fun hasPermission(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private fun openAppDetailsSettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        // Ignore
    }
}

private fun openLocationSettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        // Ignore
    }
}

private fun openExternalHttpsUrl(context: Context, url: String) {
    if (!url.startsWith("https://", ignoreCase = true)) return
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
        // Ignore
    }
}
