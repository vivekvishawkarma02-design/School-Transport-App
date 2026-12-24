package com.example.data

import android.content.Context
import android.os.Build
import com.example.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Debug-only uncaught crash persistence in app-private internal storage.
 * Preserves the previous UncaughtExceptionHandler and never stores PII (no emails, uids, or org codes).
 */
object DebugCrashStore {
    private const val CRASH_FILE_NAME = "debug_last_crash.txt"
    private const val MAX_STACK_CHARS = 32_768
    private val installLock = Any()

    @Volatile
    private var installedHandler: DebugCrashHandler? = null

    fun install(context: Context) {
        val appContext = context.applicationContext
        synchronized(installLock) {
            val current = Thread.getDefaultUncaughtExceptionHandler()
            if (current is DebugCrashHandler) return
            val handler = DebugCrashHandler(
                appContext = appContext,
                previousHandler = current
            )
            installedHandler = handler
            Thread.setDefaultUncaughtExceptionHandler(handler)
        }
    }

    internal fun crashFile(context: Context): File =
        File(context.applicationContext.filesDir, CRASH_FILE_NAME)

    internal fun writeCrashReport(
        context: Context,
        threadName: String,
        throwable: Throwable,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val formatted = formatCrashReport(
            threadName = threadName,
            throwable = throwable,
            nowMs = nowMs
        )
        val file = crashFile(context)
        file.parentFile?.mkdirs()
        file.writeText(formatted, Charsets.UTF_8)
    }

    fun formatCrashReport(
        threadName: String,
        throwable: Throwable,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val timestampUtc = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(nowMs))
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val scrubbedMessage = LogScrubber.scrub(throwable.message).ifBlank { "(none)" }
        val scrubbedTrace = LogScrubber.scrub(sw.toString()).take(MAX_STACK_CHARS)
        val safeThread = LogScrubber.scrub(threadName).ifBlank { "unknown" }

        return buildString {
            appendLine("Timestamp (UTC): $timestampUtc")
            appendLine("App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Thread: $safeThread")
            appendLine("Exception: ${throwable::class.java.name}")
            appendLine("Message: $scrubbedMessage")
            appendLine()
            appendLine("--- Stack Trace ---")
            append(scrubbedTrace)
        }
    }

    fun readCrashReportOrNull(context: Context): String? = try {
        val file = crashFile(context)
        if (!file.isFile) null else file.readText(Charsets.UTF_8).takeIf { it.isNotBlank() }
    } catch (_: Throwable) {
        null
    }

    fun clearCrashReport(context: Context) {
        try {
            val file = crashFile(context)
            if (file.exists()) {
                file.delete()
            }
        } catch (_: Throwable) {
            // Best-effort cleanup only
        }
    }

    internal class DebugCrashHandler(
        private val appContext: Context,
        private val previousHandler: Thread.UncaughtExceptionHandler?
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            try {
                writeCrashReport(
                    context = appContext,
                    threadName = thread.name,
                    throwable = throwable
                )
            } catch (_: Throwable) {
                // Never mask original crash if file write fails
            } finally {
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }
}
