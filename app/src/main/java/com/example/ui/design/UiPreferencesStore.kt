package com.example.ui.design

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import com.example.data.DriverPreferences

/**
 * Reactive UI helper for UI-only settings (such as Vibration feedback) backed by
 * DriverPreferences SharedPreferences without growing TransportViewModel.
 */
object UiPreferencesStore {

    fun isVibrationEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        return prefs.getBoolean(DriverPreferences.KEY_VIBRATION_FEEDBACK, true)
    }

    fun setVibrationEnabled(context: Context, enabled: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        prefs.edit().putBoolean(DriverPreferences.KEY_VIBRATION_FEEDBACK, enabled).apply()
    }

    fun saveVibrationEnabled(context: Context, enabled: Boolean) = setVibrationEnabled(context, enabled)

    fun isCrashlyticsEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        return prefs.getBoolean(DriverPreferences.KEY_CRASHLYTICS_ENABLED, true)
    }

    fun setCrashlyticsEnabled(context: Context, enabled: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        prefs.edit().putBoolean(DriverPreferences.KEY_CRASHLYTICS_ENABLED, enabled).apply()
    }

    fun isFlagSecureEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        return prefs.getBoolean(DriverPreferences.KEY_FLAG_SECURE_ENABLED, false)
    }

    fun setFlagSecureEnabled(context: Context, enabled: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        prefs.edit().putBoolean(DriverPreferences.KEY_FLAG_SECURE_ENABLED, enabled).apply()
    }

    fun hasSeenBatteryOptGuide(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        return prefs.getBoolean(DriverPreferences.KEY_BATTERY_OPT_GUIDE_SEEN, false)
    }

    fun setBatteryOptGuideSeen(context: Context, seen: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        prefs.edit().putBoolean(DriverPreferences.KEY_BATTERY_OPT_GUIDE_SEEN, seen).apply()
    }

    @Composable
    fun rememberBooleanPref(
        key: String,
        defaultValue: Boolean,
        context: Context = LocalContext.current.applicationContext
    ): MutableState<Boolean> {
        val appContext = context.applicationContext
        val state = remember(appContext, key) {
            val prefs = appContext.getSharedPreferences(
                DriverPreferences.PREFS_NAME,
                Context.MODE_PRIVATE
            )
            mutableStateOf(prefs.getBoolean(key, defaultValue))
        }
        DisposableEffect(appContext, key) {
            val prefs = appContext.getSharedPreferences(
                DriverPreferences.PREFS_NAME,
                Context.MODE_PRIVATE
            )
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, changedKey ->
                if (changedKey == null || changedKey == key) {
                    state.value = sp.getBoolean(key, defaultValue)
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }
        return state
    }

    @Composable
    fun rememberVibrationEnabled(context: Context = LocalContext.current.applicationContext): MutableState<Boolean> =
        rememberBooleanPref(DriverPreferences.KEY_VIBRATION_FEEDBACK, true, context)

    @Composable
    fun rememberFlagSecureEnabled(context: Context = LocalContext.current.applicationContext): MutableState<Boolean> =
        rememberBooleanPref(DriverPreferences.KEY_FLAG_SECURE_ENABLED, false, context)

    @Composable
    fun rememberCrashlyticsEnabled(context: Context = LocalContext.current.applicationContext): MutableState<Boolean> =
        rememberBooleanPref(DriverPreferences.KEY_CRASHLYTICS_ENABLED, true, context)
}

@Composable
fun rememberVibrationEnabled(context: Context = LocalContext.current.applicationContext): MutableState<Boolean> =
    UiPreferencesStore.rememberVibrationEnabled(context)

val LocalVibrationEnabled = staticCompositionLocalOf { true }

fun HapticFeedback.performLightHapticIfEnabled(vibrationEnabled: Boolean) {
    if (vibrationEnabled) {
        performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
}

fun HapticFeedback.performConfirmHapticIfEnabled(vibrationEnabled: Boolean) {
    if (vibrationEnabled) {
        performHapticFeedback(HapticFeedbackType.LongPress)
    }
}
