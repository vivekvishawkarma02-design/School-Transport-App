package com.example.model

import androidx.annotation.Keep

/**
 * Bus Contract v1.1 optional status codes written to `busLive/{busKey}` when
 * Remote Config `bus_contract_v11_enabled` is `true` (GPS vehicles only).
 */
@Keep
enum class BusLiveStatusCode {
    RUNNING,
    DELAYED,
    BREAKDOWN,
    ARRIVED,
    ENDED;

    companion object {
        fun sanitizeActive(code: BusLiveStatusCode): BusLiveStatusCode =
            if (code == ENDED) RUNNING else code

        /**
         * Parses a persisted/wire status code for an active (non-ended) trip.
         * Unknown, blank, or `ENDED` values fall back safely to [RUNNING].
         */
        fun fromWireOrDefault(raw: String?): BusLiveStatusCode {
            val normalized = raw?.trim()?.uppercase() ?: return RUNNING
            return when (normalized) {
                "DELAYED" -> DELAYED
                "BREAKDOWN" -> BREAKDOWN
                "ARRIVED" -> ARRIVED
                else -> RUNNING
            }
        }
    }
}

/**
 * Bus Contract v1.1 optional structured reason codes (no free text) written to
 * `busLive/{busKey}.statusNoteCode` while `status == "RUNNING"` and
 * `statusCode` is [BusLiveStatusCode.DELAYED] or [BusLiveStatusCode.BREAKDOWN].
 */
@Keep
enum class BusLiveStatusNoteCode {
    TRAFFIC,
    TYRE,
    ENGINE,
    OTHER;

    fun isAllowedFor(statusCode: BusLiveStatusCode): Boolean = when (statusCode) {
        BusLiveStatusCode.DELAYED -> this == TRAFFIC || this == OTHER
        BusLiveStatusCode.BREAKDOWN -> this == TYRE || this == ENGINE || this == OTHER
        else -> false
    }

    companion object {
        fun allowedFor(statusCode: BusLiveStatusCode): List<BusLiveStatusNoteCode> = when (statusCode) {
            BusLiveStatusCode.DELAYED -> listOf(TRAFFIC, OTHER)
            BusLiveStatusCode.BREAKDOWN -> listOf(TYRE, ENGINE, OTHER)
            else -> emptyList()
        }

        fun sanitize(
            statusCode: BusLiveStatusCode,
            note: BusLiveStatusNoteCode?
        ): BusLiveStatusNoteCode? = note?.takeIf { it.isAllowedFor(statusCode) }

        fun fromWireOrNull(raw: String?): BusLiveStatusNoteCode? {
            val normalized = raw?.trim()?.uppercase() ?: return null
            return enumValues<BusLiveStatusNoteCode>().firstOrNull { it.name == normalized }
        }
    }
}
