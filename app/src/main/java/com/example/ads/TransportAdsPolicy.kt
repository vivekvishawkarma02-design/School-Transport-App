package com.example.ads

import com.example.data.AppConfigState
import com.example.domain.ResolvedVehiclePlan
import com.example.model.VehicleTier

enum class AdScreenSurface {
    AUTH,
    ORG_JOIN,
    ORG_WAITING,
    ADD_BUS,
    HOME,
    ROUTE_OVERVIEW,
    STOP_DETAIL,
    STUDENTS,
    TRIP_CONSENT,
    TRIP_RUNNING,
    BOARDING,
    END_SUMMARY,
    TRIP_HISTORY,
    SETTINGS,
    SETTINGS_DELETE_ACCOUNT,
    LINK_CHECK
}

enum class RewardedGateOutcome {
    NOT_NEEDED,
    READY_CREDITS_MET,
    WATCH_AD_REQUIRED,
    FAIL_OPEN_ALLOWED,
    BLOCKED_AD_UNAVAILABLE
}

data class RewardedGateEvaluation(
    val outcome: RewardedGateOutcome,
    val creditsEarned: Int,
    val creditsRequired: Int,
    val consecutiveFailures: Int,
    val failOpenReason: String? = null
)

/**
 * Pure Kotlin ad gating and frequency policy.
 * Enforces:
 * - Zero ads when plan_gating_enabled = false
 * - Zero ads on PAID vehicles
 * - Zero ads when ads_enabled_transport = false
 * - Zero ads on Auth, Org Join, Waiting, Add Bus, Trip Consent, Running Trip, Account Delete, or Boarding during trip
 * - Respects UMP consent, startup cadence (10..240 min), interstitial cadence (1..60 min), and fail-open rules
 */
object TransportAdsPolicy {

    const val REWARDED_FAIL_OPEN_MAX_FAILURES = 3
    const val REWARDED_FAIL_OPEN_WAIT_MS = 60_000L

    fun isScreenSafeForBanner(surface: AdScreenSurface, isTripRunning: Boolean): Boolean {
        if (isTripRunning) return false
        return when (surface) {
            AdScreenSurface.HOME,
            AdScreenSurface.ROUTE_OVERVIEW,
            AdScreenSurface.STOP_DETAIL,
            AdScreenSurface.STUDENTS,
            AdScreenSurface.TRIP_HISTORY,
            AdScreenSurface.END_SUMMARY,
            AdScreenSurface.BOARDING,
            AdScreenSurface.SETTINGS,
            AdScreenSurface.LINK_CHECK -> true
            AdScreenSurface.AUTH,
            AdScreenSurface.ORG_JOIN,
            AdScreenSurface.ORG_WAITING,
            AdScreenSurface.ADD_BUS,
            AdScreenSurface.TRIP_CONSENT,
            AdScreenSurface.TRIP_RUNNING,
            AdScreenSurface.SETTINGS_DELETE_ACCOUNT -> false
        }
    }

    fun isBaseAdEligible(
        plan: ResolvedVehiclePlan,
        config: AppConfigState,
        consentCanRequestAds: Boolean
    ): Boolean {
        if (!config.planGatingEnabled) return false
        if (!config.adsEnabledTransport) return false
        if (plan.effectiveTier == VehicleTier.PAID) return false
        if (!plan.showAds) return false
        if (!consentCanRequestAds) return false
        return true
    }

    fun shouldShowBanner(
        plan: ResolvedVehiclePlan,
        config: AppConfigState,
        consentCanRequestAds: Boolean,
        units: AdFormatUnits,
        surface: AdScreenSurface,
        isTripRunning: Boolean
    ): Boolean {
        if (!isBaseAdEligible(plan, config, consentCanRequestAds)) return false
        if (!units.isBannerEnabled) return false
        return isScreenSafeForBanner(surface, isTripRunning)
    }

    fun shouldShowStartupAppOpen(
        plan: ResolvedVehiclePlan,
        config: AppConfigState,
        consentCanRequestAds: Boolean,
        units: AdFormatUnits,
        surface: AdScreenSurface,
        isTripRunning: Boolean,
        lastShownAtMs: Long?,
        nowMs: Long
    ): Boolean {
        if (!isBaseAdEligible(plan, config, consentCanRequestAds)) return false
        if (!units.isAppOpenEnabled) return false
        if (!isScreenSafeForBanner(surface, isTripRunning)) return false
        if (surface == AdScreenSurface.END_SUMMARY) return false
        if (lastShownAtMs == null || lastShownAtMs <= 0L) return true
        val minIntervalMs = config.transportStartupIntervalMin * 60_000L
        return (nowMs - lastShownAtMs) >= minIntervalMs
    }

    fun shouldShowPostSummaryInterstitial(
        plan: ResolvedVehiclePlan,
        config: AppConfigState,
        consentCanRequestAds: Boolean,
        units: AdFormatUnits,
        isTripRunning: Boolean,
        lastShownAtMs: Long?,
        nowMs: Long
    ): Boolean {
        if (!isBaseAdEligible(plan, config, consentCanRequestAds)) return false
        if (!units.isInterstitialEnabled) return false
        if (isTripRunning) return false
        if (lastShownAtMs == null || lastShownAtMs <= 0L) return true
        val minGapMs = config.transportInterstitialMinGapMin * 60_000L
        return (nowMs - lastShownAtMs) >= minGapMs
    }

    fun evaluateRewardedGate(
        plan: ResolvedVehiclePlan,
        config: AppConfigState,
        consentCanRequestAds: Boolean,
        units: AdFormatUnits,
        currentCredits: Int,
        consecutiveFailures: Int,
        firstFailureAtMs: Long?,
        nowMs: Long
    ): RewardedGateEvaluation {
        val required = config.freeTripAdCreditsRequired.coerceIn(0, 6)
        if (!config.planGatingEnabled ||
            !config.adsEnabledTransport ||
            plan.effectiveTier == VehicleTier.PAID ||
            !plan.showAds ||
            required == 0
        ) {
            return RewardedGateEvaluation(
                outcome = RewardedGateOutcome.NOT_NEEDED,
                creditsEarned = currentCredits.coerceAtLeast(0),
                creditsRequired = required,
                consecutiveFailures = consecutiveFailures
            )
        }

        val safeCredits = currentCredits.coerceAtLeast(0)
        if (safeCredits >= required) {
            return RewardedGateEvaluation(
                outcome = RewardedGateOutcome.READY_CREDITS_MET,
                creditsEarned = safeCredits,
                creditsRequired = required,
                consecutiveFailures = consecutiveFailures
            )
        }

        if (!consentCanRequestAds) {
            return RewardedGateEvaluation(
                outcome = RewardedGateOutcome.FAIL_OPEN_ALLOWED,
                creditsEarned = safeCredits,
                creditsRequired = required,
                consecutiveFailures = consecutiveFailures,
                failOpenReason = "CONSENT_NOT_GRANTED"
            )
        }

        if (!units.isRewardedEnabled) {
            return RewardedGateEvaluation(
                outcome = RewardedGateOutcome.FAIL_OPEN_ALLOWED,
                creditsEarned = safeCredits,
                creditsRequired = required,
                consecutiveFailures = consecutiveFailures,
                failOpenReason = "AD_UNIT_NOT_CONFIGURED"
            )
        }

        val waitedTooLong = firstFailureAtMs != null && (nowMs - firstFailureAtMs) >= REWARDED_FAIL_OPEN_WAIT_MS
        val tooManyFailures = consecutiveFailures >= REWARDED_FAIL_OPEN_MAX_FAILURES
        if (tooManyFailures || waitedTooLong) {
            return if (config.rewardedGateFailOpen) {
                RewardedGateEvaluation(
                    outcome = RewardedGateOutcome.FAIL_OPEN_ALLOWED,
                    creditsEarned = safeCredits,
                    creditsRequired = required,
                    consecutiveFailures = consecutiveFailures,
                    failOpenReason = if (tooManyFailures) "FAIL_OPEN_3_FAILURES" else "FAIL_OPEN_60S_TIMEOUT"
                )
            } else {
                RewardedGateEvaluation(
                    outcome = RewardedGateOutcome.BLOCKED_AD_UNAVAILABLE,
                    creditsEarned = safeCredits,
                    creditsRequired = required,
                    consecutiveFailures = consecutiveFailures
                )
            }
        }

        return RewardedGateEvaluation(
            outcome = RewardedGateOutcome.WATCH_AD_REQUIRED,
            creditsEarned = safeCredits,
            creditsRequired = required,
            consecutiveFailures = consecutiveFailures
        )
    }
}
