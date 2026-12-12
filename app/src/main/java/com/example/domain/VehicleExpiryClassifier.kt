package com.example.domain

import com.example.model.VehicleChecks

enum class VehicleCheckType {
    INSURANCE,
    FITNESS,
    PUC,
    PERMIT
}

enum class ExpirySeverity {
    VALID,
    EXPIRING_SOON,
    EXPIRED
}

data class VehicleCheckDisplay(
    val type: VehicleCheckType,
    val severity: ExpirySeverity,
    val isoDate: String,
    val formattedDate: String,
    val daysDelta: Int
)

object VehicleExpiryClassifier {
    const val EXPIRING_SOON_DAYS = 30

    fun classifyDate(
        type: VehicleCheckType,
        rawDate: String?,
        nowMs: Long
    ): VehicleCheckDisplay? {
        val parsed = IstDateClassifier.parseIsoDateOrNull(rawDate) ?: return null
        val today = IstDateClassifier.todayIst(nowMs)
        val delta = IstDateClassifier.daysBetween(today, parsed)
        val severity = when {
            delta < 0 -> ExpirySeverity.EXPIRED
            delta <= EXPIRING_SOON_DAYS -> ExpirySeverity.EXPIRING_SOON
            else -> ExpirySeverity.VALID
        }
        return VehicleCheckDisplay(
            type = type,
            severity = severity,
            isoDate = parsed.toIsoString(),
            formattedDate = IstDateClassifier.formatIstDate(parsed),
            daysDelta = delta
        )
    }

    fun classifyAll(checks: VehicleChecks?, nowMs: Long): List<VehicleCheckDisplay> {
        if (checks == null) return emptyList()
        return listOfNotNull(
            classifyDate(VehicleCheckType.INSURANCE, checks.insuranceExpiry, nowMs),
            classifyDate(VehicleCheckType.FITNESS, checks.fitnessExpiry, nowMs),
            classifyDate(VehicleCheckType.PUC, checks.pucExpiry, nowMs),
            classifyDate(VehicleCheckType.PERMIT, checks.permitExpiry, nowMs)
        )
    }
}
