package com.example.domain

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import com.example.ui.i18n.transportUiStr
import com.example.ui.i18n.transportUiFmt

enum class DelayReasonPreset(
    val minutes: Int,
    val labelEn: String,
    val labelHi: String,
    val reasonEn: String,
) {
    TRAFFIC_5(5, "Traffic +5m", "ट्रैफ़िक +5 मि.", "Heavy traffic"),
    TRAFFIC_10(10, "Traffic +10m", "ट्रैफ़िक +10 मि.", "Severe traffic congestion"),
    WEATHER_10(10, "Weather +10m", "मौसम +10 मि.", "Rain/low visibility slow-down"),
    BREAKDOWN_15(15, "Breakdown +15m", "खराबी +15 मि.", "Minor mechanical check / tyre"),
    DETOUR_10(10, "Detour +10m", "मार्ग बदलाव +10 मि.", "Road blockage / detour");

    fun buildDispatchMessage(busLabel: String, nearestStopName: String? = null): String {
        val cleanBus = busLabel.trim().ifBlank { "School Bus" }
        val near = nearestStopName?.trim()?.takeIf { it.isNotBlank() }?.let { " near $it" }.orEmpty()
        return "DELAY UPDATE (+${minutes} min) — $cleanBus$near: $reasonEn. Parents notified to allow extra wait time."
    }
}

data class PostTripSweepState(
    val backSeatsClear: Boolean = false,
    val underSeatsClear: Boolean = false,
    val sleepingChildChecked: Boolean = false,
    val doorsWindowsSecured: Boolean = false,
    val verifiedAtMs: Long = 0L,
) {
    val completedCount: Int
        get() = listOf(backSeatsClear, underSeatsClear, sleepingChildChecked, doorsWindowsSecured).count { it }

    val isComplete: Boolean
        get() = completedCount == 4

    fun buildStamp(isHindi: Boolean): String = if (isComplete) {
        transportUiStr(isHindi, "पोस्ट-ट्रिप स्वीप सत्यापित (4/4)", "Post-Trip Child Sweep Verified (4/4)")
    } else {
        transportUiFmt(isHindi, "पोस्ट-ट्रिप स्वीप लंबित ({0}/4)", "Post-Trip Child Sweep Pending ({0}/4)", completedCount)
    }
}

data class EmergencyHelpline(
    val number: String,
    val labelEn: String,
    val labelHi: String,
) {
    val dialUri: String get() = "tel:$number"
}

data class SafetyReadinessSnapshot(
    val scorePct: Int,
    val checksReady: Int,
    val checksTotal: Int,
    val hasAssignedRoute: Boolean,
    val stopsCount: Int,
    val sweepComplete: Boolean,
) {
    val isAllReady: Boolean get() = scorePct >= 100
}

/**
 * Pure-Kotlin safety & ETA engine for Transport App Round 4:
 * - Quick Delay Reason broadcast presets
 * - Conservative school-bus ETA estimator (GPS Haversine or stop-index fallback)
 * - Standard 4-step Post-Trip "No Child Left Behind" sweep checklist
 * - Indian emergency helpline directory (ACTION_DIAL only — zero extra permissions)
 */
object StopEtaAndSafetyEngine {

    const val AVERAGE_SCHOOL_BUS_KMH = 20.0
    const val DWELL_MINUTES_PER_STOP = 2

    val emergencyHelplines: List<EmergencyHelpline> = listOf(
        EmergencyHelpline("112", "National Emergency", "आपातकालीन 112"),
        EmergencyHelpline("108", "Ambulance", "एम्बुलेंस 108"),
        EmergencyHelpline("100", "Police", "पुलिस 100"),
        EmergencyHelpline("1098", "Childline", "चाइल्डलाइन 1098"),
    )

    fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2.0) * sin(dLng / 2.0)
        val c = 2.0 * atan2(sqrt(a), sqrt(max(0.0, 1.0 - a)))
        return r * c
    }

    fun estimateRemainingMinutes(
        stopsRemaining: Int,
        distanceKm: Double? = null,
        avgSpeedKmh: Double = AVERAGE_SCHOOL_BUS_KMH,
    ): Int {
        val safeStops = stopsRemaining.coerceAtLeast(0)
        if (safeStops == 0 && (distanceKm == null || distanceKm <= 0.05)) return 0
        val driveMinutes = if (distanceKm != null && distanceKm.isFinite() && distanceKm > 0.0) {
            (distanceKm / avgSpeedKmh.coerceAtLeast(8.0)) * 60.0
        } else {
            safeStops * 3.5
        }
        val dwell = (safeStops - 1).coerceAtLeast(0) * DWELL_MINUTES_PER_STOP
        return (driveMinutes + dwell).roundToInt().coerceAtLeast(1)
    }

    fun formatEtaChip(minutes: Int, isHindi: Boolean): String = when {
        minutes <= 0 -> transportUiStr(isHindi, "पहुँचने वाला", "Arriving")
        minutes == 1 -> transportUiStr(isHindi, "~1 मि.", "~1 min")
        else -> transportUiFmt(isHindi, "~{0} मि.", "~{0} min", minutes)
    }

    fun computeSafetyReadiness(
        validChecks: Int,
        totalChecks: Int,
        routeCount: Int,
        stopsCount: Int,
        sweepComplete: Boolean,
    ): SafetyReadinessSnapshot {
        val safeTotalChecks = totalChecks.coerceAtLeast(0)
        val safeValidChecks = validChecks.coerceIn(0, safeTotalChecks)
        val safeStops = stopsCount.coerceAtLeast(0)
        val hasRoute = routeCount > 0 && safeStops > 0

        val checksScore = if (safeTotalChecks == 0) 0 else ((safeValidChecks * 60.0) / safeTotalChecks).roundToInt()
        val routeScore = if (hasRoute) 20 else 0
        val sweepScore = if (sweepComplete) 20 else 0
        return SafetyReadinessSnapshot(
            scorePct = (checksScore + routeScore + sweepScore).coerceIn(0, 100),
            checksReady = safeValidChecks,
            checksTotal = safeTotalChecks,
            hasAssignedRoute = hasRoute,
            stopsCount = safeStops,
            sweepComplete = sweepComplete,
        )
    }
}
