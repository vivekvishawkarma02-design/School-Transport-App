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
        saveVehicleLogEntries(context, (listOf(entry) + existing).take(40))
    }

    fun removeVehicleLogEntry(context: Context, entryId: String) {
        val remaining = loadVehicleLogEntries(context).filterNot { it.id == entryId }
        saveVehicleLogEntries(context, remaining)
    }

    private fun saveVehicleLogEntries(context: Context, entries: List<DriverVehicleLogEntry>) {
        val arr = JSONArray()
        entries.take(40).forEach { rec ->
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

    private const val KEY_TRANSPORT_UI_PATTERN = "transport_ui_pattern"
    private const val KEY_UI_PATTERN_OVERRIDE = "transport_ui_pattern_override"
    private const val KEY_SCHOOL_DEFAULT_UI_PATTERN = "transport_school_default_ui_pattern"
    private const val KEY_CHECKLIST_COMPLETED_IDS = "transport_checked_checklist_ids"
    private const val KEY_PRETRIP_PREFIX = "transport_pretrip_"
    private const val KEY_POST_TRIP_SWEEP_PREFIX = "transport_posttrip_sweep_"

    fun isUiPatternOverridden(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        return prefs.getBoolean(KEY_UI_PATTERN_OVERRIDE, false)
    }

    fun setSchoolDefaultUiPattern(context: Context, pattern: TransportUiPattern) {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        prefs.edit().putString(KEY_SCHOOL_DEFAULT_UI_PATTERN, pattern.wireValue).apply()
    }

    fun getUiPattern(context: Context): TransportUiPattern {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        if (prefs.getBoolean(KEY_UI_PATTERN_OVERRIDE, false)) {
            return TransportUiPattern.fromWire(prefs.getString(KEY_TRANSPORT_UI_PATTERN, null))
        }
        val schoolDefault = prefs.getString(KEY_SCHOOL_DEFAULT_UI_PATTERN, null)
        if (!schoolDefault.isNullOrBlank()) {
            return TransportUiPattern.fromWire(schoolDefault)
        }
        return TransportUiPattern.fromWire(prefs.getString(KEY_TRANSPORT_UI_PATTERN, null))
    }

    fun setUiPatternOverride(context: Context, pattern: TransportUiPattern) {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        prefs.edit()
            .putString(KEY_TRANSPORT_UI_PATTERN, pattern.wireValue)
            .putBoolean(KEY_UI_PATTERN_OVERRIDE, true)
            .apply()
    }

    fun setUiPattern(context: Context, pattern: TransportUiPattern) {
        setUiPatternOverride(context, pattern)
    }

    fun clearUiPatternOverride(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        prefs.edit()
            .putBoolean(KEY_UI_PATTERN_OVERRIDE, false)
            .remove(KEY_TRANSPORT_UI_PATTERN)
            .apply()
    }

    fun getPreTripChecklist(
        context: Context,
        busKey: String,
        nowMs: Long = System.currentTimeMillis()
    ): PreTripChecklistState {
        val cleanBus = busKey.trim().ifBlank { "default" }
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        val dayKey = com.example.domain.IstDateClassifier.todayIst(nowMs).toIsoString()
        val raw = prefs.getString("${KEY_PRETRIP_PREFIX}${dayKey}_$cleanBus", null)
            ?: return PreTripChecklistState()
        val parts = raw.split("|")
        return PreTripChecklistState(
            brakesOk = parts.getOrNull(0) == "1",
            kitOk = parts.getOrNull(1) == "1",
            doorsOk = parts.getOrNull(2) == "1",
            helplineOk = parts.getOrNull(3) == "1",
            startOdometerKm = parts.getOrNull(4).orEmpty()
        )
    }

    fun savePreTripChecklist(
        context: Context,
        busKey: String,
        state: PreTripChecklistState,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val cleanBus = busKey.trim().ifBlank { "default" }
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        val dayKey = com.example.domain.IstDateClassifier.todayIst(nowMs).toIsoString()
        val encoded = listOf(
            if (state.brakesOk) "1" else "0",
            if (state.kitOk) "1" else "0",
            if (state.doorsOk) "1" else "0",
            if (state.helplineOk) "1" else "0",
            state.startOdometerKm.replace("|", "").trim().take(12)
        ).joinToString("|")
        prefs.edit().putString("${KEY_PRETRIP_PREFIX}${dayKey}_$cleanBus", encoded).apply()
    }

    fun getPostTripSweep(
        context: Context,
        busKey: String,
        dateIso: String
    ): com.example.domain.PostTripSweepState {
        val cleanBus = busKey.trim().ifBlank { "default" }
        val cleanDate = dateIso.trim().ifBlank { "today" }
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        val raw = prefs.getString("${KEY_POST_TRIP_SWEEP_PREFIX}${cleanDate}_$cleanBus", null)
            ?: return com.example.domain.PostTripSweepState()
        val parts = raw.split("|")
        return com.example.domain.PostTripSweepState(
            backSeatsClear = parts.getOrNull(0) == "1",
            underSeatsClear = parts.getOrNull(1) == "1",
            sleepingChildChecked = parts.getOrNull(2) == "1",
            doorsWindowsSecured = parts.getOrNull(3) == "1",
            verifiedAtMs = parts.getOrNull(4)?.toLongOrNull() ?: 0L
        )
    }

    fun savePostTripSweep(
        context: Context,
        busKey: String,
        dateIso: String,
        state: com.example.domain.PostTripSweepState
    ) {
        val cleanBus = busKey.trim().ifBlank { "default" }
        val cleanDate = dateIso.trim().ifBlank { "today" }
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        val encoded = listOf(
            if (state.backSeatsClear) "1" else "0",
            if (state.underSeatsClear) "1" else "0",
            if (state.sleepingChildChecked) "1" else "0",
            if (state.doorsWindowsSecured) "1" else "0",
            state.verifiedAtMs.toString()
        ).joinToString("|")
        prefs.edit().putString("${KEY_POST_TRIP_SWEEP_PREFIX}${cleanDate}_$cleanBus", encoded).apply()
    }

    @Composable
    fun rememberUiPattern(
        context: Context = LocalContext.current.applicationContext
    ): MutableState<TransportUiPattern> {
        val appContext = context.applicationContext
        val state = remember(appContext) {
            mutableStateOf(getUiPattern(appContext))
        }
        DisposableEffect(appContext) {
            val prefs = appContext.getSharedPreferences(
                DriverPreferences.PREFS_NAME,
                Context.MODE_PRIVATE
            )
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
                if (changedKey == null ||
                    changedKey == KEY_TRANSPORT_UI_PATTERN ||
                    changedKey == KEY_UI_PATTERN_OVERRIDE ||
                    changedKey == KEY_SCHOOL_DEFAULT_UI_PATTERN
                ) {
                    state.value = getUiPattern(appContext)
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }
        return state
    }

    fun getCheckedChecklistIds(context: Context): Set<String> {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        return prefs.getStringSet(KEY_CHECKLIST_COMPLETED_IDS, emptySet())?.toSet().orEmpty()
    }

    fun toggleChecklistItem(context: Context, id: String) {
        val clean = id.trim()
        if (clean.isEmpty()) return
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        val cur = getCheckedChecklistIds(context)
        val next = if (clean in cur) cur - clean else cur + clean
        prefs.edit().putStringSet(KEY_CHECKLIST_COMPLETED_IDS, next).apply()
    }

    /** Clears org-scoped transient UI caches on org switch or sign-out (leaves user theme/language intact). */
    fun clearOrgTransientData(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        val editor = prefs.edit()
        editor.remove(KEY_VEHICLE_DAILY_LOG)
        editor.remove(KEY_CHECKLIST_COMPLETED_IDS)
        editor.remove(KEY_SCHOOL_DEFAULT_UI_PATTERN)
        editor.remove("driver_route_game_best")
        prefs.all.keys
            .filter { it.startsWith(KEY_PRETRIP_PREFIX) || it.startsWith(KEY_POST_TRIP_SWEEP_PREFIX) }
            .forEach { editor.remove(it) }
        editor.apply()
    }
}

enum class TransportUiPattern(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val subtitleEn: String,
    val subtitleHi: String,
    val cardRadiusDp: Int,
    val borderWidthDp: Float,
    val isGlass: Boolean,
    val isPlayful: Boolean,
    val lightPrimaryHex: Long,
    val darkPrimaryHex: Long,
    val lightSurfaceHex: Long,
    val darkSurfaceHex: Long,
    val lightBorderHex: Long,
    val darkBorderHex: Long
) {
    AURORA_GLASS(
        "AURORA_GLASS", "Aurora Glass", "ऑरोरा ग्लास",
        "Frosted translucent glass depth & smooth rounded cards", "हल्का ग्लास और मुलायम गोलाकार किनारे",
        18, 1.0f, true, false,
        0xFF0066FF, 0xFF60A5FA, 0xF0FFFFFF, 0xE6141B2D, 0x8094A3B8, 0x6664748B
    ),
    CLEAN_PAPER(
        "CLEAN_PAPER", "Clean Paper", "क्लीन पेपर",
        "Crisp high-contrast paper card edges", "साफ़ और उच्च-कंट्रास्ट पेपर कार्ड लेआउट",
        10, 1.25f, false, false,
        0xFF0F172A, 0xFFE2E8F0, 0xFFFFFFFF, 0xFF0F172A, 0xFF94A3B8, 0xFF475569
    ),
    ROYAL_CAMPUS(
        "ROYAL_CAMPUS", "Royal Campus", "रॉयल कैंपस",
        "Framed gold campus accent borders", "गोल्ड एक्सेंट बॉर्डर और प्रीमियम फ़िनिश",
        14, 1.5f, false, false,
        0xFF15437D, 0xFFD9B25F, 0xFFFFFCF3, 0xFF141D33, 0xFFB48228, 0xFFD9B25F
    ),
    CARTOON_POP(
        "CARTOON_POP", "Cartoon Pop", "कार्टून पॉप",
        "Playful rounded comic cards with bold vibrant outlines", "चंचल गोल कार्ड और रंगीन कॉमिक आउटलाइन",
        24, 2.5f, false, true,
        0xFF7C3AED, 0xFFF472B6, 0xFFFFFBEB, 0xFF1E1B4B, 0xFF1E1B4B, 0xFFFDE047
    ),
    EMERALD_SCHOLAR(
        "EMERALD_SCHOLAR", "Emerald Scholar", "एमरल्ड स्कॉलर",
        "Calm botanical green & ivory palette", "शांत हरित और आइवरी शैक्षणिक थीम",
        16, 1.25f, false, false,
        0xFF047857, 0xFF34D399, 0xFFF2FBF7, 0xFF0B221B, 0xFF10B981, 0xFF059669
    ),
    SUNSET_TERRACOTTA(
        "SUNSET_TERRACOTTA", "Sunset Terracotta", "सनसेट टेराकोटा",
        "Warm saffron, sandstone & clay tones", "गर्म केसरिया और मिट्टी के सुंदर रंग",
        18, 1.25f, false, false,
        0xFFC2410C, 0xFFFB923C, 0xFFFFF7ED, 0xFF291A14, 0xFFEA580C, 0xFFF97316
    ),
    MIDNIGHT_CYBER(
        "MIDNIGHT_CYBER", "Midnight Cyber", "मिडनाइट साइबर",
        "Deep obsidian & electric cyan futuristic look", "गहरा ओब्सीडियन और इलेक्ट्रिक स्यान लुक",
        12, 1.5f, true, false,
        0xFF0891B2, 0xFF22D3EE, 0xFFECFEFF, 0xFF0B1220, 0xFF06B6D4, 0xFF22D3EE
    ),
    PASTEL_CLOUD(
        "PASTEL_CLOUD", "Pastel Cloud", "पेस्टल क्लाउड",
        "Airy lavender, soft sky & cloud-pill comfort", "हल्का लैवेंडर और मुलायम बादल जैसा एहसास",
        22, 1.0f, true, true,
        0xFF6D28D9, 0xFFC4B5FD, 0xFFF5F3FF, 0xFF1D1830, 0xFFA78BFA, 0xFF8B5CF6
    ),
    CLASSIC_SLATE(
        "CLASSIC_SLATE", "Classic Slate", "क्लासिक स्लेट",
        "Executive graphite & cool steel precision", "पेशेवर ग्रेफ़ाइट और स्टील ब्लू फिनिश",
        10, 1.0f, false, false,
        0xFF334155, 0xFF94A3B8, 0xFFF8FAFC, 0xFF1E293B, 0xFF64748B, 0xFF475569
    ),
    WARM_PARCHMENT(
        "WARM_PARCHMENT", "Warm Parchment", "वॉर्म पार्चमेंट",
        "Eye-friendly sepia vintage library comfort", "आँखों के लिए आरामदायक सेपिया लाइब्रेरी लुक",
        14, 1.5f, false, false,
        0xFF92400E, 0xFFF59E0B, 0xFFFDF6E3, 0xFF261F17, 0xFFB45309, 0xFFD97706
    );

    companion object {
        fun fromWire(raw: String?): TransportUiPattern =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: AURORA_GLASS
    }
}

data class PreTripChecklistState(
    val brakesOk: Boolean = false,
    val kitOk: Boolean = false,
    val doorsOk: Boolean = false,
    val helplineOk: Boolean = false,
    val startOdometerKm: String = ""
)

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
