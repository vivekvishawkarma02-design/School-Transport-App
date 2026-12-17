package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class MaskedErrorEntry(
    val timestampMs: Long,
    val errorCode: String,
    val operation: String,
    val pathPattern: String
)

/**
 * Bounded in-memory + SharedPreferences ring buffer holding at most [MAX_ENTRIES] (20)
 * scrubbed non-PII diagnostic codes for Settings -> Help ("Report a problem").
 * Cleared automatically on sign-out and account deletion.
 */
object MaskedErrorDiagnosticsStore {

    const val MAX_ENTRIES = 20
    const val KEY_MASKED_ERRORS = "masked_error_history"

    private val lock = Any()
    private val entries = mutableListOf<MaskedErrorEntry>()
    private var loadedFromPrefs = false
    @Volatile
    private var appContextRef: Context? = null

    fun initialize(context: Context) {
        val appCtx = context.applicationContext
        synchronized(lock) {
            appContextRef = appCtx
            if (loadedFromPrefs) return
            loadedFromPrefs = true
            val prefs = appCtx.getSharedPreferences(
                DriverPreferences.PREFS_NAME,
                Context.MODE_PRIVATE
            )
            val raw = prefs.getString(KEY_MASKED_ERRORS, null).orEmpty()
            if (raw.isNotBlank()) {
                entries.clear()
                entries.addAll(decode(raw).takeLast(MAX_ENTRIES))
            }
        }
    }

    fun record(
        context: Context?,
        errorCode: String,
        operation: String,
        pathPattern: String,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val cleanCode = LogScrubber.scrub(errorCode).ifBlank { "UNKNOWN_ERROR" }.take(64)
        val cleanOp = LogScrubber.scrub(operation).ifBlank { "unknown" }.take(24)
        val cleanPath = DriverAccessMonitor.sanitizeCollectionPath(LogScrubber.scrub(pathPattern))
        val entry = MaskedErrorEntry(
            timestampMs = timestampMs,
            errorCode = cleanCode,
            operation = cleanOp,
            pathPattern = cleanPath
        )

        synchronized(lock) {
            val resolvedCtx = context?.applicationContext ?: appContextRef
            if (resolvedCtx != null && !loadedFromPrefs) {
                appContextRef = resolvedCtx
                loadedFromPrefs = true
                val prefs = resolvedCtx.getSharedPreferences(
                    DriverPreferences.PREFS_NAME,
                    Context.MODE_PRIVATE
                )
                val existing = prefs.getString(KEY_MASKED_ERRORS, null).orEmpty()
                if (existing.isNotBlank()) {
                    entries.addAll(decode(existing))
                }
            }
            entries += entry
            while (entries.size > MAX_ENTRIES) {
                entries.removeAt(0)
            }
            if (resolvedCtx != null) {
                persistLocked(resolvedCtx)
            }
        }
    }

    fun snapshot(context: Context? = null): List<MaskedErrorEntry> {
        synchronized(lock) {
            val resolvedCtx = context?.applicationContext ?: appContextRef
            if (resolvedCtx != null && !loadedFromPrefs) {
                initialize(resolvedCtx)
            }
            return entries.toList()
        }
    }

    fun clear(context: Context? = null) {
        synchronized(lock) {
            val resolvedCtx = context?.applicationContext ?: appContextRef
            entries.clear()
            loadedFromPrefs = false
            if (resolvedCtx != null) {
                val prefs = resolvedCtx.getSharedPreferences(
                    DriverPreferences.PREFS_NAME,
                    Context.MODE_PRIVATE
                )
                prefs.edit().remove(KEY_MASKED_ERRORS).apply()
            }
        }
    }

    internal fun resetMemoryForTest() {
        synchronized(lock) {
            entries.clear()
            loadedFromPrefs = false
            appContextRef = null
        }
    }

    private fun persistLocked(appContext: Context) {
        val prefs = appContext.getSharedPreferences(DriverPreferences.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_MASKED_ERRORS, encode(entries)).apply()
    }

    private fun encode(list: List<MaskedErrorEntry>): String {
        val array = JSONArray()
        for (item in list.takeLast(MAX_ENTRIES)) {
            val obj = JSONObject()
            obj.put("ts", item.timestampMs)
            obj.put("code", item.errorCode)
            obj.put("op", item.operation)
            obj.put("path", item.pathPattern)
            array.put(obj)
        }
        return array.toString()
    }

    private fun decode(raw: String): List<MaskedErrorEntry> = try {
        val array = JSONArray(raw)
        val out = mutableListOf<MaskedErrorEntry>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val code = LogScrubber.scrub(obj.optString("code"))
            if (code.isBlank()) continue
            out += MaskedErrorEntry(
                timestampMs = obj.optLong("ts", 0L),
                errorCode = code,
                operation = LogScrubber.scrub(obj.optString("op")).ifBlank { "unknown" },
                pathPattern = DriverAccessMonitor.sanitizeCollectionPath(obj.optString("path"))
            )
        }
        out
    } catch (_: Exception) {
        emptyList()
    }
}
