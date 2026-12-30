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
        val stored = prefs.getString("transport_regional_lang_code", null)
        if (!stored.isNullOrBlank()) return stored
        val sys = java.util.Locale.getDefault().language.trim().lowercase()
        return if (com.example.domain.DriverRouteGameAndCommunityEngine.regionalLanguages.any { it.code == sys }) sys else "en"
    }

    fun setRegionalLangCode(context: Context, code: String) {
        val clean = code.trim().lowercase().ifBlank { "en" }
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        prefs.edit().putString("transport_regional_lang_code", clean).apply()
        com.example.ui.i18n.TransportLangCatalogRegistry.setActiveCode(clean)
    }

    @Composable
    fun rememberRegionalLangCode(
        context: Context = LocalContext.current.applicationContext
    ): MutableState<String> {
        val appContext = context.applicationContext
        val state = remember(appContext) {
            mutableStateOf(getRegionalLangCode(appContext))
        }
        DisposableEffect(appContext) {
            val prefs = appContext.getSharedPreferences(
                DriverPreferences.PREFS_NAME,
                Context.MODE_PRIVATE
            )
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
                if (changedKey == null || changedKey == "transport_regional_lang_code") {
                    state.value = getRegionalLangCode(appContext)
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }
        return state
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
        dateIso: String,
        shiftKey: String = "",
        orgId: String = ""
    ): com.example.domain.PostTripSweepState {
        val cleanBus = busKey.trim().ifBlank { "default" }
        val cleanDate = dateIso.trim().ifBlank { "today" }
        val cleanOrg = orgId.trim().takeIf { it.isNotBlank() }?.let { "${it}_" }.orEmpty()
        val cleanShift = shiftKey.trim().takeIf { it.isNotBlank() }?.let { "_$it" }.orEmpty()
        val prefs = context.applicationContext.getSharedPreferences(
            DriverPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        val raw = prefs.getString("${KEY_POST_TRIP_SWEEP_PREFIX}${cleanOrg}${cleanDate}_${cleanBus}${cleanShift}", null)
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
        state: com.example.domain.PostTripSweepState,
        shiftKey: String = "",
        orgId: String = ""
    ) {
        val cleanBus = busKey.trim().ifBlank { "default" }
        val cleanDate = dateIso.trim().ifBlank { "today" }
        val cleanOrg = orgId.trim().takeIf { it.isNotBlank() }?.let { "${it}_" }.orEmpty()
        val cleanShift = shiftKey.trim().takeIf { it.isNotBlank() }?.let { "_$it" }.orEmpty()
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
        prefs.edit().putString("${KEY_POST_TRIP_SWEEP_PREFIX}${cleanOrg}${cleanDate}_${cleanBus}${cleanShift}", encoded).apply()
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
        "AURORA_GLASS", "Apple Liquid Glass", "एप्पल लिक्विड ग्लास",
        "Cupertino floating capsule dock, frosted depth & inset grouped cards", "क्यूपर्टिनो फ्लोटिंग पिल डॉक, फ्रॉस्टेड ग्लास और ग्रुप कार्ड",
        20, 1.0f, true, false,
        0xFF1E3A8A, 0xFF93C5FD, 0xFFFFFFFF, 0xFF131D31, 0xFFD8E1EE, 0xFF2B3B5E
    ),
    CLEAN_PAPER(
        "CLEAN_PAPER", "Classic Vintage Register", "क्लासिक विंटेज रजिस्टर",
        "Matte ledger paper, serif masthead, double ink rules & docked bar", "पुराने जमाने की बही-खाता शैली, सेरिफ़ शीर्षक और डबल बॉर्डर",
        4, 1.5f, false, false,
        0xFF1B365D, 0xFFE6D3A3, 0xFFFAF6EE, 0xFF1D1A16, 0xFF5C5343, 0xFF7A705E
    ),
    ROYAL_CAMPUS(
        "ROYAL_CAMPUS", "Android Material Expressive", "एंड्रॉइड एक्सप्रेसिव",
        "Material 3 tonal containers, squircle badges & expressive docked nav", "मटेरियल 3 टोनल कंटेनर, स्क्वर्कल बैज और डॉक्ड नेविगेशन बार",
        24, 1.0f, false, false,
        0xFF1D4ED8, 0xFF93C5FD, 0xFFFFFFFF, 0xFF151E32, 0xFF93C5FD, 0xFF3B82F6
    ),
    CARTOON_POP(
        "CARTOON_POP", "Cartoon Comic Pop", "कार्टून कॉमिक पॉप",
        "Bold comic ink outlines, hard 2D offset shadows & yellow pop dock", "बोल्ड कॉमिक आउटलाइन, 2D ऑफ़सेट शैडो और पॉप डॉक स्टाइल",
        22, 2.25f, false, true,
        0xFF6D28D9, 0xFFF472B6, 0xFFFFFFFF, 0xFF201B3B, 0xFF18181B, 0xFFFDE047
    ),
    EMERALD_SCHOLAR(
        "EMERALD_SCHOLAR", "Bento Grid Studio", "बेंटो ग्रिड स्टूडियो",
        "Asymmetric Bento mosaic tiles, botanical emerald & studio dot header", "बेंटो मोज़ेक टाइल लेआउट और ताज़ा बॉटैनिकल स्टूडियो डिज़ाइन",
        22, 1.25f, false, false,
        0xFF047857, 0xFF34D399, 0xFFFFFFFF, 0xFF0F261E, 0xFF6EE7B7, 0xFF10B981
    ),
    SUNSET_TERRACOTTA(
        "SUNSET_TERRACOTTA", "Horizon Split Deck", "होराइज़न स्प्लिट डेक",
        "Left terracotta spine accent cards, notch bottom bar & warm clay canvas", "बायाँ टेराकोटा स्पाइन स्ट्राइप कार्ड और क्लीन नॉच बार",
        16, 1.25f, false, false,
        0xFFC2410C, 0xFFFB923C, 0xFFFFFFFF, 0xFF261610, 0xFFEA580C, 0xFFF97316
    ),
    MIDNIGHT_CYBER(
        "MIDNIGHT_CYBER", "Command Telemetry HUD", "कमांड टेलीमेट्री HUD",
        "Chamfered cut corners, cyan HUD corner brackets & monospace telemetry", "कट-कॉर्नर फ्रेम, स्यान HUD ब्रैकेट और मोनोस्पेस रीडआउट",
        14, 1.5f, true, false,
        0xFF0369A1, 0xFF22D3EE, 0xFFF5FBFE, 0xFF0A1424, 0xFF0284C7, 0xFF06B6D4
    ),
    PASTEL_CLOUD(
        "PASTEL_CLOUD", "Soft Montessori Clay", "सॉफ्ट मोंटेसरी क्ले",
        "Extra-plush 28dp pillow cards, spacious breathing layout & cloud capsule", "मुलायम 28dp पिलो कार्ड, खुली जगह और क्लाउड पिल नेविगेशन",
        28, 1.25f, true, true,
        0xFF6D28D9, 0xFFC4B5FD, 0xFFFFFFFF, 0xFF1D1733, 0xFFC4B5FD, 0xFF8B5CF6
    ),
    CLASSIC_SLATE(
        "CLASSIC_SLATE", "Swiss Editorial Minimal", "स्विस एडिटोरियल मिनिमल",
        "Monochrome newspaper grid, sharp hairline rules & red editorial accent", "मोनोक्रोम न्यूज़पेपर कॉलम, शार्प हेयरलाइन और रेड एक्सेंट",
        4, 1.0f, false, false,
        0xFFB91C1C, 0xFFF87171, 0xFFFFFFFF, 0xFF14171C, 0xFF1F2937, 0xFF64748B
    ),
    WARM_PARCHMENT(
        "WARM_PARCHMENT", "Academic Campus Folio", "एकेडमिक कैंपस फोलियो",
        "Top leather ribbon band, classic serif headings & sepia index bar", "ऊपरी रिबन पट्टी, सेरिफ़ शीर्षक और सेपिया कैंपस इंडेक्स",
        12, 1.5f, false, false,
        0xFF7C2D12, 0xFFFBBF24, 0xFFFFFDF5, 0xFF261D13, 0xFFB45309, 0xFFD97706
    );

    companion object {
        val flagshipPatterns: List<TransportUiPattern> = listOf(
            AURORA_GLASS,
            CLEAN_PAPER,
            CLASSIC_SLATE,
            MIDNIGHT_CYBER,
            WARM_PARCHMENT
        )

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
val LocalDriverDisplayName = staticCompositionLocalOf { "" }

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
