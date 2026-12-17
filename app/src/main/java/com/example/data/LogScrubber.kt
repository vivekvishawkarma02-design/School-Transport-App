package com.example.data

/**
 * Strips personally identifiable information (emails, phone numbers, Firebase UIDs,
 * GPS coordinates, auth tokens, and Firestore document IDs) before any log,
 * Crashlytics breadcrumb, or diagnostic buffer stores it.
 */
object LogScrubber {

    private val EMAIL_REGEX = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")
    private val BEARER_OR_JWT_REGEX = Regex("""(?i)\b(bearer\s+[A-Za-z0-9\-._~+/]+=*|eyJ[A-Za-z0-9_\-]{10,}\.[A-Za-z0-9_\-]{10,}\.?[A-Za-z0-9_\-]*)\b""")
    private val API_KEY_REGEX = Regex("""\b(AIza[0-9A-Za-z_\-]{20,}|ya29\.[0-9A-Za-z_\-]+)\b""")
    private val UID_KV_REGEX = Regex("""(?i)\b(uid|userId|driverUid|childKey|busKey|orgId|tripId|phone|email)\s*[:=]\s*[^\s,;}"']+""")
    private val COORDINATE_PAIR_REGEX = Regex("""-?\d{1,3}\.\d{3,}\s*,\s*-?\d{1,3}\.\d{3,}""")
    private val LAT_LNG_KV_REGEX = Regex("""(?i)\b(lat|latitude|lng|lon|longitude)\s*[:=]\s*-?\d+(?:\.\d+)?""")
    private val FIRESTORE_DOC_PATH_REGEX = Regex("""/?organisations/[A-Za-z0-9_\-]+/([A-Za-z0-9_\-]+)(?:/[A-Za-z0-9_\-]+)?""")
    private val LONG_UID_TOKEN_REGEX = Regex("""\b(?=[A-Za-z0-9]{24,36}\b)(?=.*\d)[A-Za-z0-9]+\b""")
    private val PHONE_REGEX = Regex("""(?<!\d)(?!\d{4}-\d{2}-\d{2}(?:\D|$))\+?\d[\d\s\-]{8,16}\d(?!\d)""")

    fun scrub(raw: String?): String {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return ""
        var out = text
        out = EMAIL_REGEX.replace(out, "[EMAIL_REDACTED]")
        out = BEARER_OR_JWT_REGEX.replace(out, "[TOKEN_REDACTED]")
        out = API_KEY_REGEX.replace(out, "[KEY_REDACTED]")
        out = UID_KV_REGEX.replace(out) { m -> "${m.groupValues[1]}=[REDACTED]" }
        out = LAT_LNG_KV_REGEX.replace(out) { m -> "${m.groupValues[1]}=[REDACTED]" }
        out = COORDINATE_PAIR_REGEX.replace(out, "[COORDS_REDACTED]")
        out = FIRESTORE_DOC_PATH_REGEX.replace(out) { m ->
            "organisations/{orgId}/${m.groupValues[1]}"
        }
        out = LONG_UID_TOKEN_REGEX.replace(out, "[ID_REDACTED]")
        out = PHONE_REGEX.replace(out) { m ->
            if (m.value.count { it.isDigit() } in 10..15) "[PHONE_REDACTED]" else m.value
        }
        return out.take(240)
    }

    fun safeErrorCode(throwable: Throwable?, fallback: String): String {
        val mapped = throwable?.let { FirestoreThrowableMapper.fromThrowable(it).diagnosticCode }
        if (!mapped.isNullOrBlank() && mapped != "UNKNOWN") {
            return mapped
        }
        val cls = throwable?.let { it::class.simpleName }?.takeIf { it.isNotBlank() } ?: fallback
        return scrub(cls).take(64).ifBlank { fallback }
    }
}
