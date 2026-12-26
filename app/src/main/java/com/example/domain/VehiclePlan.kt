package com.example.domain

import androidx.annotation.Keep
import com.example.model.TripMode
import com.example.model.VehicleTier
import com.google.firebase.Timestamp

@Keep
enum class PlanResolutionReason {
    GATING_DISABLED,
    PAID_ACTIVE,
    PAID_IN_GRACE,
    PLAN_EXPIRED,
    OVER_LIMIT,
    FREE_TIER,
    MISSING_PLAN_DEFAULT_FREE,
    CLOCK_TAMPER_SUSPECTED
}

@Keep
data class VehiclePlan(
    val tier: VehicleTier = VehicleTier.FREE,
    val hasExplicitTier: Boolean = false,
    val planSource: String = "",
    val validUntilMs: Long? = null,
    val graceUntilMs: Long? = null,
    val maxVehicles: Int? = null,
    val activePaidVehicles: Int? = null,
    val vehicleRank: Int? = null,
    val planUpdatedAtMs: Long? = null,
    val gpsAllowed: Boolean? = null,
    val adsRequired: Boolean? = null,
    val planMessageCode: String = ""
) {
    /**
     * Consistency guard: if validUntilMs > graceUntilMs on a school grant,
     * use the larger timestamp as the effective grace cutoff.
     */
    val effectiveGraceUntilMs: Long?
        get() = when {
            validUntilMs != null && graceUntilMs != null -> maxOf(validUntilMs, graceUntilMs)
            graceUntilMs != null -> graceUntilMs
            validUntilMs != null -> validUntilMs
            else -> null
        }
}

data class TrustedClockSnapshot(
    val lastTrustedServerMs: Long? = null,
    val confirmedByFreshServerRead: Boolean = false
)

data class ResolvedVehiclePlan(
    val rawTier: VehicleTier = VehicleTier.PAID,
    val effectiveTier: VehicleTier = VehicleTier.PAID,
    val tripMode: TripMode = TripMode.GPS,
    val reason: PlanResolutionReason = PlanResolutionReason.GATING_DISABLED,
    val validUntilMs: Long? = null,
    val effectiveGraceUntilMs: Long? = null,
    val showAds: Boolean = false,
    val isOverLimitNoticeVisible: Boolean = false,
    val isUpgradeHintVisible: Boolean = false,
    val isExpiredNoticeVisible: Boolean = false,
    val isClockTamperSuspected: Boolean = false,
    val maxVehicles: Int? = null,
    val activePaidVehicles: Int? = null,
    val vehicleRank: Int? = null
)

/**
 * Pure Kotlin parser & on-device evaluator for Task T7 per-vehicle plans.
 * Never makes network calls or assumes non-null contract fields.
 */
object VehiclePlanResolver {

    const val CLOCK_ROLLBACK_THRESHOLD_MS = 10L * 60L * 1000L
    const val MSG_PLAN_EXPIRED = "PLAN_EXPIRED"

    fun parse(
        raw: Map<String, Any?>?,
        warnings: MutableList<String> = mutableListOf()
    ): VehiclePlan {
        if (raw == null) return VehiclePlan()

        val nestedPlan = (raw["plan"] as? Map<*, *>)?.let { m ->
            val clean = LinkedHashMap<String, Any?>()
            for ((k, v) in m) {
                if (k is String) clean[k] = v
            }
            clean
        }

        val rawTierAny = raw["planTier"]
            ?: raw["tier"]
            ?: nestedPlan?.get("planTier")
            ?: nestedPlan?.get("tier")

        val tierStr = (rawTierAny as? String)?.trim()?.uppercase()
        val (tier, hasExplicitTier) = when (tierStr) {
            null, "" -> VehicleTier.FREE to false
            "PAID" -> VehicleTier.PAID to true
            "FREE" -> VehicleTier.FREE to true
            "OVER_LIMIT", "OVERLIMIT" -> VehicleTier.OVER_LIMIT to true
            else -> {
                warnings += "Unknown planTier '$tierStr'; defaulted to FREE"
                VehicleTier.FREE to false
            }
        }

        val planSource = ((raw["planSource"] ?: nestedPlan?.get("planSource") ?: nestedPlan?.get("source")) as? String)
            ?.trim()
            .orEmpty()

        val allowZeroSentinel = tier == VehicleTier.FREE || tier == VehicleTier.OVER_LIMIT
        val validUntilMs = parseEpochMs(
            raw["planValidUntilMs"]
                ?: nestedPlan?.get("planValidUntilMs")
                ?: nestedPlan?.get("validUntilMs"),
            "planValidUntilMs",
            warnings,
            allowZeroSentinel = allowZeroSentinel
        )
        val rawGraceUntilMs = parseEpochMs(
            raw["planGraceUntilMs"]
                ?: nestedPlan?.get("planGraceUntilMs")
                ?: nestedPlan?.get("graceUntilMs"),
            "planGraceUntilMs",
            warnings,
            allowZeroSentinel = allowZeroSentinel
        )
        val graceUntilMs = if (validUntilMs != null && rawGraceUntilMs != null && validUntilMs > rawGraceUntilMs) {
            warnings += "planValidUntilMs > planGraceUntilMs; clamped graceUntil to validUntil"
            validUntilMs
        } else {
            rawGraceUntilMs
        }

        val maxVehicles = parseNonNegativeInt(
            raw["maxVehicles"] ?: nestedPlan?.get("maxVehicles"),
            "maxVehicles",
            warnings
        )
        val activePaidVehicles = parseNonNegativeInt(
            raw["activePaidVehicles"] ?: nestedPlan?.get("activePaidVehicles"),
            "activePaidVehicles",
            warnings
        )
        val vehicleRank = parseNonNegativeInt(
            raw["vehicleRank"] ?: nestedPlan?.get("vehicleRank"),
            "vehicleRank",
            warnings
        )
        val planUpdatedAtMs = parseEpochMs(
            raw["planUpdatedAtMs"] ?: nestedPlan?.get("planUpdatedAtMs") ?: nestedPlan?.get("updatedAtMs"),
            "planUpdatedAtMs",
            warnings
        )
        val gpsAllowed = parseOptionalBoolean(
            raw["gpsAllowed"] ?: nestedPlan?.get("gpsAllowed"),
            "gpsAllowed",
            warnings
        )
        val adsRequired = parseOptionalBoolean(
            raw["adsRequired"] ?: nestedPlan?.get("adsRequired"),
            "adsRequired",
            warnings
        )
        val planMessageCode = ((raw["planMessageCode"] ?: nestedPlan?.get("planMessageCode")) as? String)
            ?.trim()
            ?.uppercase()
            .orEmpty()

        return VehiclePlan(
            tier = tier,
            hasExplicitTier = hasExplicitTier,
            planSource = planSource,
            validUntilMs = validUntilMs,
            graceUntilMs = graceUntilMs,
            maxVehicles = maxVehicles,
            activePaidVehicles = activePaidVehicles,
            vehicleRank = vehicleRank,
            planUpdatedAtMs = planUpdatedAtMs,
            gpsAllowed = gpsAllowed,
            adsRequired = adsRequired,
            planMessageCode = planMessageCode
        )
    }

    fun resolve(
        plan: VehiclePlan,
        planGatingEnabled: Boolean,
        nowMs: Long,
        trustedClock: TrustedClockSnapshot = TrustedClockSnapshot()
    ): ResolvedVehiclePlan {
        val rawTier = if (plan.hasExplicitTier) plan.tier else VehicleTier.FREE
        val effectiveGrace = plan.effectiveGraceUntilMs
        val isExpiredCode = plan.planMessageCode.equals("PLAN_EXPIRED", ignoreCase = true)

        if (!planGatingEnabled) {
            return ResolvedVehiclePlan(
                rawTier = rawTier,
                effectiveTier = VehicleTier.PAID,
                tripMode = TripMode.GPS,
                reason = PlanResolutionReason.GATING_DISABLED,
                validUntilMs = plan.validUntilMs,
                effectiveGraceUntilMs = effectiveGrace,
                showAds = false,
                isOverLimitNoticeVisible = false,
                isUpgradeHintVisible = false,
                isExpiredNoticeVisible = false,
                isClockTamperSuspected = false,
                maxVehicles = plan.maxVehicles,
                activePaidVehicles = plan.activePaidVehicles,
                vehicleRank = plan.vehicleRank
            )
        }

        if (rawTier == VehicleTier.OVER_LIMIT) {
            return ResolvedVehiclePlan(
                rawTier = rawTier,
                effectiveTier = VehicleTier.OVER_LIMIT,
                tripMode = TripMode.MANUAL,
                reason = if (isExpiredCode) PlanResolutionReason.PLAN_EXPIRED else PlanResolutionReason.OVER_LIMIT,
                validUntilMs = plan.validUntilMs,
                effectiveGraceUntilMs = effectiveGrace,
                showAds = true,
                isOverLimitNoticeVisible = true,
                isUpgradeHintVisible = true,
                isExpiredNoticeVisible = isExpiredCode,
                isClockTamperSuspected = false,
                maxVehicles = plan.maxVehicles,
                activePaidVehicles = plan.activePaidVehicles,
                vehicleRank = plan.vehicleRank
            )
        }

        if (rawTier == VehicleTier.FREE) {
            val isExpiredCode = plan.planMessageCode == MSG_PLAN_EXPIRED
            return ResolvedVehiclePlan(
                rawTier = rawTier,
                effectiveTier = VehicleTier.FREE,
                tripMode = TripMode.MANUAL,
                reason = when {
                    isExpiredCode -> PlanResolutionReason.PLAN_EXPIRED
                    plan.hasExplicitTier -> PlanResolutionReason.FREE_TIER
                    else -> PlanResolutionReason.MISSING_PLAN_DEFAULT_FREE
                },
                validUntilMs = plan.validUntilMs,
                effectiveGraceUntilMs = effectiveGrace,
                showAds = plan.adsRequired ?: true,
                isOverLimitNoticeVisible = false,
                isUpgradeHintVisible = true,
                isExpiredNoticeVisible = isExpiredCode,
                isClockTamperSuspected = false,
                maxVehicles = plan.maxVehicles,
                activePaidVehicles = plan.activePaidVehicles,
                vehicleRank = plan.vehicleRank
            )
        }

        // rawTier == PAID: honor explicit server M0 gpsAllowed=false override if present
        if (plan.gpsAllowed == false) {
            return ResolvedVehiclePlan(
                rawTier = rawTier,
                effectiveTier = VehicleTier.FREE,
                tripMode = TripMode.MANUAL,
                reason = if (isExpiredCode) PlanResolutionReason.PLAN_EXPIRED else PlanResolutionReason.FREE_TIER,
                validUntilMs = plan.validUntilMs,
                effectiveGraceUntilMs = effectiveGrace,
                showAds = plan.adsRequired ?: true,
                isOverLimitNoticeVisible = false,
                isUpgradeHintVisible = true,
                isExpiredNoticeVisible = isExpiredCode,
                isClockTamperSuspected = false,
                maxVehicles = plan.maxVehicles,
                activePaidVehicles = plan.activePaidVehicles,
                vehicleRank = plan.vehicleRank
            )
        }

        // rawTier == PAID: check clock rollback tamper first
        val trustedMs = trustedClock.lastTrustedServerMs?.takeIf { it > 0L }
        val rollbackMs = if (trustedMs != null) (trustedMs - nowMs).coerceAtLeast(0L) else 0L
        val clockMovedBackwardsTooFar = rollbackMs > CLOCK_ROLLBACK_THRESHOLD_MS

        if (clockMovedBackwardsTooFar && !trustedClock.confirmedByFreshServerRead) {
            return ResolvedVehiclePlan(
                rawTier = rawTier,
                effectiveTier = VehicleTier.FREE,
                tripMode = TripMode.MANUAL,
                reason = PlanResolutionReason.CLOCK_TAMPER_SUSPECTED,
                validUntilMs = plan.validUntilMs,
                effectiveGraceUntilMs = effectiveGrace,
                showAds = true,
                isOverLimitNoticeVisible = false,
                isUpgradeHintVisible = true,
                isExpiredNoticeVisible = false,
                isClockTamperSuspected = true,
                maxVehicles = plan.maxVehicles,
                activePaidVehicles = plan.activePaidVehicles,
                vehicleRank = plan.vehicleRank
            )
        }

        // Check expiry using the safer upper bound of wall clock and last confirmed server time
        val evalNowMs = if (trustedMs != null) maxOf(nowMs, trustedMs) else nowMs

        if (isExpiredCode || (effectiveGrace != null && evalNowMs > effectiveGrace)) {
            return ResolvedVehiclePlan(
                rawTier = rawTier,
                effectiveTier = VehicleTier.FREE,
                tripMode = TripMode.MANUAL,
                reason = PlanResolutionReason.PLAN_EXPIRED,
                validUntilMs = plan.validUntilMs,
                effectiveGraceUntilMs = effectiveGrace,
                showAds = true,
                isOverLimitNoticeVisible = false,
                isUpgradeHintVisible = true,
                isExpiredNoticeVisible = true,
                isClockTamperSuspected = clockMovedBackwardsTooFar,
                maxVehicles = plan.maxVehicles,
                activePaidVehicles = plan.activePaidVehicles,
                vehicleRank = plan.vehicleRank
            )
        }

        val inGrace = plan.validUntilMs != null &&
            effectiveGrace != null &&
            evalNowMs > plan.validUntilMs &&
            evalNowMs <= effectiveGrace

        return ResolvedVehiclePlan(
            rawTier = rawTier,
            effectiveTier = VehicleTier.PAID,
            tripMode = TripMode.GPS,
            reason = if (inGrace) PlanResolutionReason.PAID_IN_GRACE else PlanResolutionReason.PAID_ACTIVE,
            validUntilMs = plan.validUntilMs,
            effectiveGraceUntilMs = effectiveGrace,
            showAds = false,
            isOverLimitNoticeVisible = false,
            isUpgradeHintVisible = false,
            isExpiredNoticeVisible = false,
            isClockTamperSuspected = false,
            maxVehicles = plan.maxVehicles,
            activePaidVehicles = plan.activePaidVehicles,
            vehicleRank = plan.vehicleRank
        )
    }

    private fun parseEpochMs(
        value: Any?,
        fieldName: String,
        warnings: MutableList<String>,
        allowZeroSentinel: Boolean = false
    ): Long? {
        if (value == null) return null
        if (allowZeroSentinel) {
            val isZeroSentinel = when (value) {
                is Number -> value.toDouble().let { it.isFinite() && it == 0.0 }
                is String -> value.trim().toLongOrNull() == 0L
                else -> false
            }
            if (isZeroSentinel) return null
        }
        val parsed = when (value) {
            is Number -> {
                val d = value.toDouble()
                if (d.isFinite() && d >= 0.0 && d <= Long.MAX_VALUE.toDouble()) d.toLong() else null
            }
            is Timestamp -> value.toDate().time.takeIf { it > 0L }
            is String -> {
                val trimmed = value.trim()
                trimmed.toLongOrNull()?.takeIf { it > 0L }
            }
            else -> null
        }
        if (parsed == null || parsed <= 0L) {
            warnings += "Invalid or non-positive $fieldName ignored"
            return null
        }
        return parsed
    }

    private fun parseOptionalBoolean(
        value: Any?,
        fieldName: String,
        warnings: MutableList<String>
    ): Boolean? {
        if (value == null) return null
        return when (value) {
            is Boolean -> value
            is String -> when (value.trim().lowercase()) {
                "true" -> true
                "false" -> false
                else -> {
                    warnings += "Invalid $fieldName ignored"
                    null
                }
            }
            else -> {
                warnings += "Invalid $fieldName ignored"
                null
            }
        }
    }

    private fun parseNonNegativeInt(
        value: Any?,
        fieldName: String,
        warnings: MutableList<String>
    ): Int? {
        if (value == null) return null
        val parsed = when (value) {
            is Number -> {
                val d = value.toDouble()
                if (d.isFinite() && d >= 0.0 && d <= Int.MAX_VALUE.toDouble()) d.toInt() else null
            }
            is String -> value.trim().toIntOrNull()?.takeIf { it >= 0 }
            else -> null
        }
        if (parsed == null) {
            warnings += "Invalid $fieldName ignored"
            return null
        }
        return parsed
    }
}
