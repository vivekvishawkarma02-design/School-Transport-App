package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.view.WindowManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.data.NetworkConnectivityMonitor
import com.example.location.DeviceLocationHelpers
import com.example.model.TripMode
import com.example.ui.LocalAppStrings
import com.example.ui.design.FeedbackKind
import com.example.ui.design.PrimaryButton
import com.example.ui.design.UiPreferencesStore
import kotlinx.coroutines.flow.drop

/**
 * Applies or clears [WindowManager.LayoutParams.FLAG_SECURE] based on the user's
 * Settings toggle, independent of RunningTripScreen's FLAG_KEEP_SCREEN_ON.
 */
@Composable
fun WindowSecurityEffect(activity: Activity) {
    val context = LocalContext.current
    val flagSecureEnabled by UiPreferencesStore.rememberFlagSecureEnabled(context)
    DisposableEffect(activity, flagSecureEnabled) {
        val window = activity.window
        if (flagSecureEnabled) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (flagSecureEnabled) {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }
}

/**
 * Collects live default-network transitions (skipping initial snapshot) so offline banners
 * update promptly and queued writes flush automatically once connectivity returns.
 */
@Composable
fun NetworkConnectivityEffect(
    enabled: Boolean,
    onConnectivityChanged: (isOnline: Boolean) -> Unit
) {
    val context = LocalContext.current
    val latestCallback by rememberUpdatedState(onConnectivityChanged)
    LaunchedEffect(context, enabled) {
        if (!enabled) return@LaunchedEffect
        NetworkConnectivityMonitor.observeIsOnline(context)
            .drop(1)
            .collect { online ->
                latestCallback(online)
            }
    }
}

fun classifyBannerFeedback(
    message: String,
    offlineEndMessage: String,
    autoEndedMessage: String,
    offlineQueuedMessage: String
): FeedbackKind {
    if (message == offlineEndMessage || message == autoEndedMessage || message == offlineQueuedMessage) {
        return FeedbackKind.INFO
    }
    val lower = message.lowercase()
    return when {
        lower.contains("offline") || lower.contains("queued") || lower.contains("automatically") ->
            FeedbackKind.INFO
        lower.contains("error") || lower.contains("failed") || lower.contains("unable") ||
            lower.contains("denied") || lower.contains("invalid") || lower.contains("not found") ||
            lower.contains("server sync needed") || lower.contains("3/3") ||
            lower.contains("सर्वर सिंक") ->
            FeedbackKind.ERROR
        else -> FeedbackKind.SUCCESS
    }
}

fun canResumeTripImmediately(
    context: Context,
    isDemoMode: Boolean,
    tripMode: TripMode
): Boolean {
    if (isDemoMode || tripMode == TripMode.MANUAL) return true
    val hasFine = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    return hasFine && DeviceLocationHelpers.isLocationEnabled(context)
}

@Composable
fun AppLockGateScreen(
    activity: FragmentActivity,
    onUnlocked: () -> Unit
) {
    val strings = LocalAppStrings.current

    fun launchBiometricPrompt() {
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val manager = BiometricManager.from(activity)
        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            onUnlocked()
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onUnlocked()
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(strings.str(R.string.app_lock_prompt_title))
            .setSubtitle(strings.str(R.string.app_lock_prompt_subtitle))
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(promptInfo)
    }

    LaunchedEffect(Unit) {
        launchBiometricPrompt()
    }

    TransportBackdrop(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            TransportCard {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = strings.str(R.string.cd_lock_icon),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = strings.str(R.string.app_lock_locked_title),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() }
                    )
                    PrimaryButton(
                        text = strings.str(R.string.app_lock_unlock_button),
                        onClick = { launchBiometricPrompt() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
