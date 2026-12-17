package com.example.data

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
    context: Context? = null
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val errorCode = if (rootError is FirebaseFirestoreException) {
        "FIRESTORE_${rootError.code.name}"
    } else {
        LogScrubber.safeErrorCode(rootError, "FIRESTORE_ERROR")
    }
    val sanitizedPath = DriverAccessMonitor.sanitizeCollectionPath(path.orEmpty())
    val scrubbedSummary = LogScrubber.scrub(rootError.message ?: rootError::class.simpleName)

    CrashReporter.recordNonFatal(
        context = context,
        tag = "FirestoreError",
        errorCode = errorCode,
        operation = operationType.value,
        rawPathOrHint = sanitizedPath,
        throwable = rootError
    )

    val errorInfoJson = JSONObject().apply {
        put("errorCode", errorCode)
        put("operationType", operationType.value)
        put("path", sanitizedPath)
        if (scrubbedSummary.isNotBlank()) {
            put("summary", scrubbedSummary)
        }
    }

    val jsonString = errorInfoJson.toString()
    if (BuildConfig.DEBUG) {
        try {
            Log.e("FirestoreError", "Firestore Error: $jsonString")
        } catch (_: RuntimeException) {
            // android.util.Log is stubbed in pure JVM unit tests
        }
    }
    return jsonString
}
