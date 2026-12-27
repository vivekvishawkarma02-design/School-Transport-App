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
import org.json.JSONArray
import org.json.JSONObject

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

    data class DriverVehicleLogEntry(
        val id: String,
        val timestampIso: String,
        val category: String,
        val odometerKm: String = "",
        val fuelOrAmount: String = "",
        val note: String = ""
    )

    fun loadVehicleLogEntries(context: Context): List<DriverVehicleLogEntry> {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        val raw = prefs.getString(KEY_VEHICLE_DAILY_LOG, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    if (id.isEmpty()) continue
                    add(
                        DriverVehicleLogEntry(
                            id = id,
                            timestampIso = obj.optString("timestampIso", ""),
                            category = obj.optString("category", "ODO"),
                            odometerKm = obj.optString("odometerKm", ""),
                            fuelOrAmount = obj.optString("fuelOrAmount", ""),
                            note = obj.optString("note", "")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addVehicleLogEntry(context: Context, entry: DriverVehicleLogEntry) {
        val existing = loadVehicleLogEntries(context).filterNot { it.id == entry.id }
        val bounded = (listOf(entry) + existing).take(40)
        val arr = JSONArray()
        bounded.forEach { rec ->
            arr.put(
                JSONObject().apply {
                    put("id", rec.id)
                    put("timestampIso", rec.timestampIso)
                    put("category", rec.category)
                    put("odometerKm", rec.odometerKm.trim())
                    put("fuelOrAmount", rec.fuelOrAmount.trim())
                    put("note", rec.note.trim())
                }
            )
        }
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        prefs.edit().putString(KEY_VEHICLE_DAILY_LOG, arr.toString()).apply()
    }

    private const val KEY_VEHICLE_DAILY_LOG = "driver_vehicle_daily_logs_v1"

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

    fun getTransportServiceMode(context: Context): com.example.domain.TransportServiceMode {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        return com.example.domain.TransportServiceMode.fromWire(
            prefs.getString(DriverPreferences.KEY_TRANSPORT_SERVICE_MODE, null)
        )
    }

    fun getRegionalLangCode(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        return prefs.getString("transport_regional_lang_code", "en")?.ifBlank { "en" } ?: "en"
    }

    fun setRegionalLangCode(context: Context, code: String) {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        prefs.edit().putString("transport_regional_lang_code", code.trim().lowercase().ifBlank { "en" }).apply()
    }

    fun getRouteGameBestScore(context: Context): Int {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        return prefs.getInt("driver_route_game_best", 0)
    }

    fun saveRouteGameBestScore(context: Context, score: Int) {
        if (score > getRouteGameBestScore(context)) {
            val prefs = context.applicationContext.getSharedPreferences(
                DriverPreferences.PREFS_NAME,
                Context.MODE_PRIVATE
            )
            prefs.edit().putInt("driver_route_game_best", score).apply()
        }
    }

    fun setTransportServiceMode(
        context: Context,
        mode: com.example.domain.TransportServiceMode
    ) {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        prefs.edit().putString(DriverPreferences.KEY_TRANSPORT_SERVICE_MODE, mode.wireValue).apply()
    }

    @Composable
    fun rememberTransportServiceMode(
        context: Context = LocalContext.current.applicationContext
    ): MutableState<com.example.domain.TransportServiceMode> {
        val appContext = context.applicationContext
        val state = remember(appContext) {
            mutableStateOf(getTransportServiceMode(appContext))
        }
        DisposableEffect(appContext) {
            val prefs = appContext.getSharedPreferences(
                DriverPreferences.PREFS_NAME,
                Context.MODE_PRIVATE
            )
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
                if (changedKey == null || changedKey == DriverPreferences.KEY_TRANSPORT_SERVICE_MODE) {
                    state.value = getTransportServiceMode(appContext)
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
