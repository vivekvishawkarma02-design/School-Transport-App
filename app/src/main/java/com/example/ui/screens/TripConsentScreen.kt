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

