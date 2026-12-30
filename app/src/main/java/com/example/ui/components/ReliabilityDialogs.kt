package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.example.ui.theme.LocalTransportArchSpec
import com.example.ui.theme.transportShapeFor
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.R
import com.example.data.AppConfigState
import com.example.data.BoardingSyncDiagnostics
import com.example.data.DriverAccessState
import com.example.data.MaskedErrorDiagnosticsStore
import com.example.data.PersistedActiveTrip
import com.example.data.SupportReportBuilder
import com.example.data.SupportReportInput
import com.example.data.TripHistoryDiagnostics
import com.example.data.TripSessionState
import com.example.domain.IstDateClassifier
import com.example.location.DeviceLocationHelpers
import com.example.model.BusSummary
import com.example.model.RouteShift
import com.example.model.TripMode
import com.example.ui.DriverSessionInfo
import com.example.ui.LocalAppStrings
import com.example.ui.design.AppDialog
import com.example.ui.design.DesignRadius
import com.example.ui.design.DesignSpacing
import com.example.ui.design.DestructiveButton
import com.example.ui.design.InfoCard
import com.example.ui.design.LocalFeedbackController
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.design.TextActionButton
import com.example.ui.theme.LocalTransportColors
import com.example.ui.i18n.transportUiStr

val LocalReportProblemOpener = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
fun TripRecoveryCard(
    recovery: PersistedActiveTrip,
    onRecoverInterruptedTrip: () -> Unit,
    modifier: Modifier = Modifier,
    onResumeInterruptedTrip: (() -> Unit)? = null,
    busName: String? = null
) {
    val strings = LocalAppStrings.current
    val shiftLabel = when (recovery.shift) {
        RouteShift.MORNING -> strings.str(R.string.shift_morning)
        RouteShift.EVENING -> strings.str(R.string.shift_evening)
        RouteShift.BOTH -> strings.str(R.string.shift_morning)
    }
    val startedTime = remember(recovery.startedAtMs) {
        IstDateClassifier.formatIstTime(recovery.startedAtMs)
    }
    val modeLabel = if (recovery.tripMode == TripMode.MANUAL) {
        strings.str(R.string.trip_recovery_mode_manual)
    } else {
        strings.str(R.string.trip_recovery_mode_gps)
    }
    val detailLine = buildString {
        if (!busName.isNullOrBlank()) {
            append(busName)
            append(" · ")
        }
        append(strings.str(R.string.trip_recovery_details, shiftLabel, startedTime, modeLabel))
    }

    InfoCard(
        modifier = modifier.appTestTag("trip_recovery_card"),
        containerColor = MaterialTheme.colorScheme.errorContainer,
        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = strings.str(R.string.cd_warning_icon),
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
            ) {
                Text(
                    text = strings.str(R.string.trip_recovery_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = strings.str(R.string.trip_recovery_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = detailLine,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
        if (onResumeInterruptedTrip != null) {
            PrimaryButton(
                text = strings.str(R.string.trip_recovery_resume),
                onClick = onResumeInterruptedTrip,
                leadingIcon = Icons.Rounded.PlayArrow,
                modifier = Modifier
                    .fillMaxWidth()
                    .appTestTag("resume_trip_button")
            )
        }
        DestructiveButton(
            text = strings.str(R.string.trip_recovery_end_now),
            onClick = onRecoverInterruptedTrip,
            modifier = Modifier
                .fillMaxWidth()
                .appTestTag("recover_end_trip_button")
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatteryOptimizationGuideCard(
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current

    InfoCard(
        modifier = modifier.appTestTag("battery_opt_guide_card"),
        containerColor = transportColors.infoContainer,
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.BatteryAlert,
                contentDescription = strings.str(R.string.cd_battery_icon),
                tint = transportColors.onInfoContainer
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
            ) {
                Text(
                    text = strings.str(R.string.battery_opt_guide_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = transportColors.onInfoContainer,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = strings.str(R.string.battery_opt_guide_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = transportColors.onInfoContainer
                )
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            TextActionButton(
                text = strings.str(R.string.battery_opt_guide_not_now),
                onClick = onDismiss,
                modifier = Modifier.appTestTag("battery_opt_dismiss_button")
            )
            SecondaryButton(
                text = strings.str(R.string.battery_opt_guide_open_settings),
                onClick = onOpenSettings,
                modifier = Modifier.appTestTag("battery_opt_open_button")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportProblemDialog(
    reportText: String,
    supportEmail: String,
    onDismiss: () -> Unit,
    onCopied: () -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    AppDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.appTestTag("report_problem_dialog")
    ) {
        Text(
            text = strings.str(R.string.report_problem_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = strings.str(R.string.report_problem_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(min = 80.dp, max = 320.dp),
            shape = transportShapeFor(LocalTransportArchSpec.current, 12),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ) {
            Text(
                text = reportText,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(DesignSpacing.md)
                    .appTestTag("report_problem_preview_text")
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            TextActionButton(
                text = strings.str(R.string.action_close),
                onClick = onDismiss,
                modifier = Modifier.appTestTag("report_close_button")
            )
            SecondaryButton(
                text = strings.str(R.string.report_problem_copy),
                leadingIcon = Icons.Rounded.ContentCopy,
                onClick = {
                    copyTextToClipboard(context, strings.str(R.string.report_problem_title), reportText)
                    onCopied()
                },
                modifier = Modifier.appTestTag("report_copy_button")
            )
            PrimaryButton(
                text = strings.str(R.string.report_problem_share),
                leadingIcon = Icons.Rounded.Share,
                onClick = {
                    shareSupportReport(
                        context = context,
                        reportText = reportText,
                        supportEmail = supportEmail,
                        chooserTitle = strings.str(R.string.report_problem_title),
                        subject = strings.str(R.string.report_problem_subject)
                    )
                },
                modifier = Modifier.appTestTag("report_share_button")
            )
        }
    }
}

fun copyTextToClipboard(context: Context, label: String, text: String) {
    try {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    } catch (_: Exception) {
        // Ignore clipboard errors in restricted environments
    }
}

/**
 * Opens standard Android battery optimization list without requesting the
 * Play-restricted REQUEST_IGNORE_BATTERY_OPTIMIZATIONS permission.
 */
fun openBatteryOptimizationSettings(context: Context) {
    val primary = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    if (context !is Activity) {
        primary.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(primary)
    } catch (_: Exception) {
        val fallback = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        )
        if (context !is Activity) {
            fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(fallback)
        } catch (_: Exception) {
            // No settings handler available
        }
    }
}

fun shareSupportReport(
    context: Context,
    reportText: String,
    supportEmail: String,
    chooserTitle: String,
    subject: String
) {
    val trimmedEmail = supportEmail.trim()
    val intent = if (trimmedEmail.contains("@")) {
        Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:$trimmedEmail")
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, reportText)
        }
    } else {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, reportText)
        }
        Intent.createChooser(send, chooserTitle)
    }
    if (context !is Activity) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        val fallback = Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, reportText)
            },
            chooserTitle
        )
        if (context !is Activity) {
            fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(fallback)
        } catch (_: Exception) {
            // No share handler installed
        }
    }
}

fun buildSupportReportFromApp(
    context: Context,
    session: DriverSessionInfo,
    config: AppConfigState,
    busCount: Int,
    selectedBus: BusSummary?,
    tripState: TripSessionState,
    boardingDiagnostics: BoardingSyncDiagnostics,
    tripHistoryDiagnostics: TripHistoryDiagnostics,
    accessState: DriverAccessState,
    isNetworkOnline: Boolean,
    isHindi: Boolean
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
            busCount = busCount,
            hasSelectedBus = selectedBus != null,
            selectedBusStatus = selectedBus?.status?.name ?: "NONE",
            tripPhase = tripState.phase.name,
            tripMode = tripState.tripMode.name,
            tripPingsSent = tripState.counters.pingsSent,
            dailyPingsSent = tripState.budgetSnapshot.busDailyPingsSent,
            pendingBoardingCount = boardingDiagnostics.pendingCount,
            failedBoardingCount = boardingDiagnostics.failedCount,
            pendingTripCount = tripHistoryDiagnostics.pendingTripsCount,
            trimmedOfflineCount = boardingDiagnostics.trimmedCount + tripHistoryDiagnostics.trimmedCount,
            appCheckState = config.appCheckState.name,
            remoteConfigStatus = config.remoteConfigStatus.name,
            hasFineLocation = hasFine,
            hasNotificationPermission = hasNotif,
            isIgnoringBatteryOptimizations = DeviceLocationHelpers.isIgnoringBatteryOptimizations(context),
            isAccessPaused = accessState.isPausedForAccess,
            lastAccessErrorCode = accessState.lastErrorCode,
            isNetworkOnline = isNetworkOnline,
            maskedErrors = MaskedErrorDiagnosticsStore.snapshot(context),
            nowMs = System.currentTimeMillis()
        )
    )
}

@Composable
fun GlobalReportProblemDialogHost(
    visible: Boolean,
    session: DriverSessionInfo?,
    config: AppConfigState,
    busCount: Int,
    selectedBus: BusSummary?,
    tripState: TripSessionState,
    boardingDiagnostics: BoardingSyncDiagnostics,
    tripHistoryDiagnostics: TripHistoryDiagnostics,
    accessState: DriverAccessState,
    isNetworkOnline: Boolean,
    onDismiss: () -> Unit
) {
    if (!visible || session == null) return
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val feedback = LocalFeedbackController.current
    val reportText = remember(
        visible,
        session.uid,
        busCount,
        selectedBus?.busKey,
        tripState.phase,
        boardingDiagnostics.pendingCount,
        boardingDiagnostics.failedCount,
        tripHistoryDiagnostics.pendingTripsCount,
        accessState.lastErrorCode,
        isNetworkOnline,
        strings.isHindi
    ) {
        buildSupportReportFromApp(
            context = context,
            session = session,
            config = config,
            busCount = busCount,
            selectedBus = selectedBus,
            tripState = tripState,
            boardingDiagnostics = boardingDiagnostics,
            tripHistoryDiagnostics = tripHistoryDiagnostics,
            accessState = accessState,
            isNetworkOnline = isNetworkOnline,
            isHindi = strings.isHindi
        )
    }
    ReportProblemDialog(
        reportText = reportText,
        supportEmail = config.supportEmail,
        onDismiss = onDismiss,
        onCopied = {
            feedback?.showSuccess(strings.str(R.string.report_problem_copied), isCritical = false)
        }
    )
}
