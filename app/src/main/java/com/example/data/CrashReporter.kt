package com.example.data

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.ui.design.UiPreferencesStore

/**
 * Centralized, PII-safe crash & non-fatal diagnostic reporter.
 * Never logs raw user UIDs, emails, phone numbers, GPS coordinates, or unmasked paths.
 */
object CrashReporter {

    @Volatile
    private var appContextRef: Context? = null

    fun initialize(context: Context) {
        appContextRef = context.applicationContext
    }

    fun applyCollectionPreference(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        appContextRef = appContext
        UiPreferencesStore.setCrashlyticsEnabled(appContext, enabled)
        FirebaseRuntime.crashlyticsOrNull(appContext)?.let { crashlytics ->
            crashlytics.setCrashlyticsCollectionEnabled(enabled && !BuildConfig.DEBUG)
        }
    }

    fun recordNonFatal(
        context: Context? = null,
        tag: String,
        errorCode: String,
        operation: String = "runtime",
        rawPathOrHint: String? = null,
        throwable: Throwable? = null
    ) {
        val appContext = context?.applicationContext ?: appContextRef
        val cleanCode = LogScrubber.scrub(errorCode).ifBlank {
            LogScrubber.safeErrorCode(throwable, "RUNTIME_ERROR")
        }
        val cleanPath = DriverAccessMonitor.sanitizeCollectionPath(
            LogScrubber.scrub(rawPathOrHint ?: "app")
        )

        MaskedErrorDiagnosticsStore.record(
            context = appContext,
            errorCode = cleanCode,
            operation = operation,
            pathPattern = cleanPath
        )

        if (BuildConfig.DEBUG) {
            val summary = LogScrubber.scrub(throwable?.message ?: cleanCode)
            try {
                Log.w(tag, "$operation [$cleanPath] -> $cleanCode ($summary)")
            } catch (_: RuntimeException) {
                // android.util.Log is stubbed in pure JVM unit tests
            }
        }

        if (appContext == null) return
        val userOptedIn = UiPreferencesStore.isCrashlyticsEnabled(appContext)
        if (!userOptedIn || BuildConfig.DEBUG) return

        FirebaseRuntime.crashlyticsOrNull(appContext)?.let { crashlytics ->
            crashlytics.setCustomKey("last_error_code", cleanCode.take(64))
            crashlytics.setCustomKey("last_error_path", cleanPath.take(64))
            crashlytics.log("$tag:$operation:$cleanPath:$cleanCode")
        }
    }
}
