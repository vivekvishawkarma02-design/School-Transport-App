package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppLanguage {
    SYSTEM,
    ENGLISH,
    HINDI
}

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class DriverPrefsState(
    val selectedBusKey: String? = null,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val appLockEnabled: Boolean = false,
    val demoModeEntered: Boolean = false,
    val vibrationFeedbackEnabled: Boolean = true
)

class DriverPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<DriverPrefsState> = _state.asStateFlow()

    private fun readState(): DriverPrefsState {
        val busKey = prefs.getString(KEY_SELECTED_BUS, null)?.takeIf { it.isNotBlank() }
        val langName = prefs.getString(KEY_LANGUAGE, AppLanguage.SYSTEM.name)
        val themeName = prefs.getString(KEY_THEME, AppThemeMode.SYSTEM.name)
        val appLock = prefs.getBoolean(KEY_APP_LOCK, false)
        val demoEntered = prefs.getBoolean(KEY_DEMO_ENTERED, false)
        val vibration = prefs.getBoolean(KEY_VIBRATION_FEEDBACK, true)
        return DriverPrefsState(
            selectedBusKey = busKey,
            language = enumValues<AppLanguage>().firstOrNull { it.name == langName } ?: AppLanguage.SYSTEM,
            themeMode = enumValues<AppThemeMode>().firstOrNull { it.name == themeName } ?: AppThemeMode.SYSTEM,
            appLockEnabled = appLock,
            demoModeEntered = demoEntered,
            vibrationFeedbackEnabled = vibration
        )
    }

    fun putSelectedBusKey(busKey: String?) {
        prefs.edit().apply {
            if (busKey.isNullOrBlank()) remove(KEY_SELECTED_BUS)
            else putString(KEY_SELECTED_BUS, busKey)
        }.apply()
        _state.value = _state.value.copy(selectedBusKey = busKey?.takeIf { it.isNotBlank() })
    }

    fun putLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.name).apply()
        _state.value = _state.value.copy(language = language)
    }

    fun putThemeMode(themeMode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME, themeMode.name).apply()
        _state.value = _state.value.copy(themeMode = themeMode)
    }

    fun putAppLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_APP_LOCK, enabled).apply()
        _state.value = _state.value.copy(appLockEnabled = enabled)
    }

    fun putDemoModeEntered(entered: Boolean) {
        prefs.edit().putBoolean(KEY_DEMO_ENTERED, entered).apply()
        _state.value = _state.value.copy(demoModeEntered = entered)
    }

    fun putVibrationFeedbackEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VIBRATION_FEEDBACK, enabled).apply()
        _state.value = _state.value.copy(vibrationFeedbackEnabled = enabled)
    }

    fun clearSessionAndData() {
        prefs.edit().clear().commit()
        MaskedErrorDiagnosticsStore.clear()
        _state.value = DriverPrefsState()
    }

    companion object {
        const val PREFS_NAME = "school_transport_driver_prefs"
        private const val KEY_SELECTED_BUS = "selected_bus_key"
        private const val KEY_LANGUAGE = "language_mode"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_APP_LOCK = "app_lock_enabled"
        private const val KEY_DEMO_ENTERED = "demo_mode_entered"
        const val KEY_VIBRATION_FEEDBACK = "vibration_feedback_enabled"
        const val KEY_CRASHLYTICS_ENABLED = "crashlytics_collection_enabled"
        const val KEY_FLAG_SECURE_ENABLED = "flag_secure_screen_lock_enabled"
        const val KEY_BATTERY_OPT_GUIDE_SEEN = "battery_opt_guide_seen"
        const val KEY_TRANSPORT_SERVICE_MODE = "transport_service_mode"
    }
}
