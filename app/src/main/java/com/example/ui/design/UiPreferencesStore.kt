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

    @Composable
    fun rememberVibrationEnabled(context: Context = LocalContext.current.applicationContext): MutableState<Boolean> {
        val appContext = context.applicationContext
        val state = remember(appContext) { mutableStateOf(isVibrationEnabled(appContext)) }
        DisposableEffect(appContext) {
            val prefs = appContext.getSharedPreferences(
                DriverPreferences.PREFS_NAME,
                Context.MODE_PRIVATE
            )
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
                if (key == null || key == DriverPreferences.KEY_VIBRATION_FEEDBACK) {
                    state.value = sp.getBoolean(DriverPreferences.KEY_VIBRATION_FEEDBACK, true)
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }
        return state
    }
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
