package com.example.domain

import com.example.model.DriverChecks

enum class DriverCheckType {
    LICENSE,
    MEDICAL,
    POLICE_VERIFICATION,
    TRAINING
}

data class DriverCheckDisplay(
    val type: DriverCheckType,
    val isoDate: String,
    val formattedDate: String,
    val severity: ExpirySeverity,
    val daysDelta: Int
)

/**
 * Classifies read-only driver document expiry dates (license, medical, police verification, training)
 * using the same IST rules as VehicleExpiryClassifier. Never prompts for document numbers or photos.
 */
object DriverChecksClassifier {

    fun classifyAll(checks: DriverChecks?, nowMs: Long): List<DriverCheckDisplay> {
        if (checks == null) return emptyList()
        val items = mutableListOf<DriverCheckDisplay>()
        classifyItem(DriverCheckType.LICENSE, checks.licenseExpiry, nowMs)?.let { items += it }
        classifyItem(DriverCheckType.MEDICAL, checks.medicalExpiry, nowMs)?.let { items += it }
        classifyItem(DriverCheckType.POLICE_VERIFICATION, checks.policeVerificationExpiry, nowMs)?.let { items += it }
        classifyItem(DriverCheckType.TRAINING, checks.trainingExpiry, nowMs)?.let { items += it }
        return items
    }

    private fun classifyItem(
        type: DriverCheckType,
        isoDate: String?,
        nowMs: Long
    ): DriverCheckDisplay? {
        val parsed = IstDateClassifier.parseIsoDateOrNull(isoDate) ?: return null
        val today = IstDateClassifier.todayIst(nowMs)
        val delta = IstDateClassifier.daysBetween(today, parsed)
        val severity = when {
            delta < 0 -> ExpirySeverity.EXPIRED
            delta <= VehicleExpiryClassifier.EXPIRING_SOON_DAYS -> ExpirySeverity.EXPIRING_SOON
            else -> ExpirySeverity.VALID
        }
        return DriverCheckDisplay(
            type = type,
            isoDate = parsed.toIsoString(),
            formattedDate = IstDateClassifier.formatIstDate(parsed),
            severity = severity,
            daysDelta = delta
        )
    }
}
