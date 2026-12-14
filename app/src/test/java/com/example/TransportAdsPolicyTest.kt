package com.example

import com.example.ads.AdFormatUnits
import com.example.ads.AdScreenSurface
import com.example.ads.RewardedGateOutcome
import com.example.ads.TransportAdsConfig
import com.example.ads.TransportAdsPolicy
import com.example.data.AppConfigState
import com.example.domain.PlanResolutionReason
import com.example.domain.ResolvedVehiclePlan
import com.example.model.TripMode
import com.example.model.VehicleTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransportAdsPolicyTest {

    private val nowMs = 1_765_000_000_000L

    private val fullUnits = AdFormatUnits(
        appId = "ca-app-pub-1111111111111111~2222222222",
        bannerUnitId = "ca-app-pub-1111111111111111/1000000001",
        interstitialUnitId = "ca-app-pub-1111111111111111/1000000002",
        appOpenUnitId = "ca-app-pub-1111111111111111/1000000003",
        rewardedUnitId = "ca-app-pub-1111111111111111/1000000004"
    )

    private val freePlan = ResolvedVehiclePlan(
        rawTier = VehicleTier.FREE,
        effectiveTier = VehicleTier.FREE,
        tripMode = TripMode.MANUAL,
        reason = PlanResolutionReason.FREE_TIER,
        showAds = true
    )

    private val overLimitPlan = ResolvedVehiclePlan(
        rawTier = VehicleTier.OVER_LIMIT,
        effectiveTier = VehicleTier.OVER_LIMIT,
        tripMode = TripMode.MANUAL,
        reason = PlanResolutionReason.OVER_LIMIT,
        showAds = true,
        isOverLimitNoticeVisible = true
    )

    private val paidPlan = ResolvedVehiclePlan(
        rawTier = VehicleTier.PAID,
        effectiveTier = VehicleTier.PAID,
        tripMode = TripMode.GPS,
        reason = PlanResolutionReason.PAID_ACTIVE,
        showAds = false
    )

    private val enabledConfig = AppConfigState(
        planGatingEnabled = true,
        adsEnabledTransport = true,
        transportBannerRefreshSec = 60,
        transportStartupIntervalMin = 30,
        transportInterstitialMinGapMin = 5,
        freeTripAdCreditsRequired = 4,
        rewardedGateFailOpen = true
    )

    @Test
    fun `banner disabled when plan_gating_enabled is false`() {
        val cfg = enabledConfig.copy(planGatingEnabled = false)
        assertFalse(
            TransportAdsPolicy.shouldShowBanner(freePlan, cfg, true, fullUnits, AdScreenSurface.HOME, false)
        )
    }

    @Test
    fun `banner disabled when ads_enabled_transport is false`() {
        val cfg = enabledConfig.copy(adsEnabledTransport = false)
        assertFalse(
            TransportAdsPolicy.shouldShowBanner(freePlan, cfg, true, fullUnits, AdScreenSurface.HOME, false)
        )
    }

    @Test
    fun `banner disabled for PAID plan on every screen`() {
        for (surface in AdScreenSurface.entries) {
            assertFalse(
                TransportAdsPolicy.shouldShowBanner(paidPlan, enabledConfig, true, fullUnits, surface, false)
            )
        }
    }

    @Test
    fun `banner disabled when UMP consentCanRequestAds is false`() {
        assertFalse(
            TransportAdsPolicy.shouldShowBanner(freePlan, enabledConfig, false, fullUnits, AdScreenSurface.HOME, false)
        )
    }

    @Test
    fun `banner enabled on safe screens for FREE and OVER_LIMIT`() {
        val safeSurfaces = listOf(
            AdScreenSurface.HOME,
            AdScreenSurface.ROUTE_OVERVIEW,
            AdScreenSurface.STOP_DETAIL,
            AdScreenSurface.STUDENTS,
            AdScreenSurface.TRIP_HISTORY,
            AdScreenSurface.END_SUMMARY,
            AdScreenSurface.BOARDING,
            AdScreenSurface.SETTINGS,
            AdScreenSurface.LINK_CHECK
        )
        for (surface in safeSurfaces) {
            assertTrue(
                "Expected banner on $surface for FREE",
                TransportAdsPolicy.shouldShowBanner(freePlan, enabledConfig, true, fullUnits, surface, false)
            )
            assertTrue(
                "Expected banner on $surface for OVER_LIMIT",
                TransportAdsPolicy.shouldShowBanner(overLimitPlan, enabledConfig, true, fullUnits, surface, false)
            )
        }
    }

    @Test
    fun `banner never shown on protected screens`() {
        val protectedSurfaces = listOf(
            AdScreenSurface.AUTH,
            AdScreenSurface.ORG_JOIN,
            AdScreenSurface.ORG_WAITING,
            AdScreenSurface.ADD_BUS,
            AdScreenSurface.TRIP_CONSENT,
            AdScreenSurface.TRIP_RUNNING,
            AdScreenSurface.SETTINGS_DELETE_ACCOUNT
        )
        for (surface in protectedSurfaces) {
            assertFalse(
                "Expected NO banner on $surface",
                TransportAdsPolicy.shouldShowBanner(freePlan, enabledConfig, true, fullUnits, surface, false)
            )
        }
    }

    @Test
    fun `banner never shown when trip is running on any surface including BOARDING`() {
        for (surface in AdScreenSurface.entries) {
            assertFalse(
                TransportAdsPolicy.shouldShowBanner(freePlan, enabledConfig, true, fullUnits, surface, isTripRunning = true)
            )
        }
    }

    @Test
    fun `banner disabled when bannerUnitId or appId is blank`() {
        assertFalse(
            TransportAdsPolicy.shouldShowBanner(
                freePlan,
                enabledConfig,
                true,
                fullUnits.copy(bannerUnitId = ""),
                AdScreenSurface.HOME,
                false
            )
        )
        assertFalse(
            TransportAdsPolicy.shouldShowBanner(
                freePlan,
                enabledConfig,
                true,
                fullUnits.copy(appId = ""),
                AdScreenSurface.HOME,
                false
            )
        )
    }

    @Test
    fun `startup AppOpen suppressed when PAID gating OFF or ads OFF`() {
        assertFalse(
            TransportAdsPolicy.shouldShowStartupAppOpen(paidPlan, enabledConfig, true, fullUnits, AdScreenSurface.HOME, false, null, nowMs)
        )
        assertFalse(
            TransportAdsPolicy.shouldShowStartupAppOpen(
                freePlan,
                enabledConfig.copy(planGatingEnabled = false),
                true,
                fullUnits,
                AdScreenSurface.HOME,
                false,
                null,
                nowMs
            )
        )
    }

    @Test
    fun `startup AppOpen never shown on END_SUMMARY or protected screens or during trip`() {
        assertFalse(
            TransportAdsPolicy.shouldShowStartupAppOpen(freePlan, enabledConfig, true, fullUnits, AdScreenSurface.END_SUMMARY, false, null, nowMs)
        )
        assertFalse(
            TransportAdsPolicy.shouldShowStartupAppOpen(freePlan, enabledConfig, true, fullUnits, AdScreenSurface.TRIP_RUNNING, true, null, nowMs)
        )
        assertFalse(
            TransportAdsPolicy.shouldShowStartupAppOpen(freePlan, enabledConfig, true, fullUnits, AdScreenSurface.ADD_BUS, false, null, nowMs)
        )
    }

    @Test
    fun `startup AppOpen obeys transport_startup_interval_min`() {
        val lastShown = nowMs - 29L * 60_000L
        assertFalse(
            TransportAdsPolicy.shouldShowStartupAppOpen(freePlan, enabledConfig, true, fullUnits, AdScreenSurface.HOME, false, lastShown, nowMs)
        )
        val lastShownElapsed = nowMs - 30L * 60_000L
        assertTrue(
            TransportAdsPolicy.shouldShowStartupAppOpen(freePlan, enabledConfig, true, fullUnits, AdScreenSurface.HOME, false, lastShownElapsed, nowMs)
        )
    }

    @Test
    fun `post summary interstitial respects gap and never shows on PAID or while trip running`() {
        assertFalse(
            TransportAdsPolicy.shouldShowPostSummaryInterstitial(paidPlan, enabledConfig, true, fullUnits, false, null, nowMs)
        )
        assertFalse(
            TransportAdsPolicy.shouldShowPostSummaryInterstitial(freePlan, enabledConfig, true, fullUnits, true, null, nowMs)
        )
        assertFalse(
            TransportAdsPolicy.shouldShowPostSummaryInterstitial(freePlan, enabledConfig, true, fullUnits, false, nowMs - 4L * 60_000L, nowMs)
        )
        assertTrue(
            TransportAdsPolicy.shouldShowPostSummaryInterstitial(overLimitPlan, enabledConfig, true, fullUnits, false, nowMs - 5L * 60_000L, nowMs)
        )
    }

    @Test
    fun `rewarded gate returns NOT_NEEDED when PAID or gating OFF or creditsRequired is zero`() {
        assertEquals(
            RewardedGateOutcome.NOT_NEEDED,
            TransportAdsPolicy.evaluateRewardedGate(paidPlan, enabledConfig, true, fullUnits, 0, 0, null, nowMs).outcome
        )
        assertEquals(
            RewardedGateOutcome.NOT_NEEDED,
            TransportAdsPolicy.evaluateRewardedGate(
                freePlan,
                enabledConfig.copy(planGatingEnabled = false),
                true,
                fullUnits,
                0,
                0,
                null,
                nowMs
            ).outcome
        )
        assertEquals(
            RewardedGateOutcome.NOT_NEEDED,
            TransportAdsPolicy.evaluateRewardedGate(
                freePlan,
                enabledConfig.copy(freeTripAdCreditsRequired = 0),
                true,
                fullUnits,
                0,
                0,
                null,
                nowMs
            ).outcome
        )
    }

    @Test
    fun `rewarded gate returns READY_CREDITS_MET when earned meets required`() {
        val eval = TransportAdsPolicy.evaluateRewardedGate(freePlan, enabledConfig, true, fullUnits, 4, 0, null, nowMs)
        assertEquals(RewardedGateOutcome.READY_CREDITS_MET, eval.outcome)
        assertEquals(4, eval.creditsEarned)
        assertEquals(4, eval.creditsRequired)
    }

    @Test
    fun `rewarded gate returns WATCH_AD_REQUIRED below required credits with fewer than 3 failures`() {
        val eval = TransportAdsPolicy.evaluateRewardedGate(freePlan, enabledConfig, true, fullUnits, 2, 2, nowMs - 10_000L, nowMs)
        assertEquals(RewardedGateOutcome.WATCH_AD_REQUIRED, eval.outcome)
    }

    @Test
    fun `rewarded gate fails open after 3 consecutive failures`() {
        val eval = TransportAdsPolicy.evaluateRewardedGate(freePlan, enabledConfig, true, fullUnits, 1, 3, nowMs - 5_000L, nowMs)
        assertEquals(RewardedGateOutcome.FAIL_OPEN_ALLOWED, eval.outcome)
        assertEquals("FAIL_OPEN_3_FAILURES", eval.failOpenReason)
    }

    @Test
    fun `rewarded gate fails open after 60 second wait timeout`() {
        val eval = TransportAdsPolicy.evaluateRewardedGate(freePlan, enabledConfig, true, fullUnits, 1, 1, nowMs - 60_000L, nowMs)
        assertEquals(RewardedGateOutcome.FAIL_OPEN_ALLOWED, eval.outcome)
        assertEquals("FAIL_OPEN_60S_TIMEOUT", eval.failOpenReason)
    }

    @Test
    fun `rewarded gate fails open when consent missing or ad unit blank`() {
        val noConsent = TransportAdsPolicy.evaluateRewardedGate(freePlan, enabledConfig, false, fullUnits, 0, 0, null, nowMs)
        assertEquals(RewardedGateOutcome.FAIL_OPEN_ALLOWED, noConsent.outcome)
        assertEquals("CONSENT_NOT_GRANTED", noConsent.failOpenReason)

        val noUnit = TransportAdsPolicy.evaluateRewardedGate(
            freePlan,
            enabledConfig,
            true,
            fullUnits.copy(rewardedUnitId = ""),
            0,
            0,
            null,
            nowMs
        )
        assertEquals(RewardedGateOutcome.FAIL_OPEN_ALLOWED, noUnit.outcome)
        assertEquals("AD_UNIT_NOT_CONFIGURED", noUnit.failOpenReason)
    }

    @Test
    fun `rewarded gate returns BLOCKED_AD_UNAVAILABLE when rewardedGateFailOpen is false after 3 failures`() {
        val strictCfg = enabledConfig.copy(rewardedGateFailOpen = false)
        val eval = TransportAdsPolicy.evaluateRewardedGate(freePlan, strictCfg, true, fullUnits, 0, 3, nowMs - 1_000L, nowMs)
        assertEquals(RewardedGateOutcome.BLOCKED_AD_UNAVAILABLE, eval.outcome)
    }

    @Test
    fun `Remote Config T7 parsers clamp bounds and handle unknown values safely`() {
        assertFalse(AppConfigState.parsePlanGatingEnabled(null))
        assertFalse(AppConfigState.parsePlanGatingEnabled("invalid"))
        assertFalse(AppConfigState.parsePlanGatingEnabled(123))
        assertTrue(AppConfigState.parsePlanGatingEnabled("TRUE"))

        assertTrue(AppConfigState.parseAdsEnabledTransport(null))
        assertFalse(AppConfigState.parseAdsEnabledTransport("invalid"))
        assertFalse(AppConfigState.parseAdsEnabledTransport("false"))
        assertTrue(AppConfigState.parseAdsEnabledTransport("true"))

        assertEquals(30, AppConfigState.clampBannerRefreshSec(5L))
        assertEquals(300, AppConfigState.clampBannerRefreshSec(9999L))
        assertEquals(60, AppConfigState.clampBannerRefreshSec("bad"))

        assertEquals(10, AppConfigState.clampStartupIntervalMin(1L))
        assertEquals(240, AppConfigState.clampStartupIntervalMin(500L))
        assertEquals(30, AppConfigState.clampStartupIntervalMin(null))

        assertEquals(1, AppConfigState.clampInterstitialMinGapMin(0L))
        assertEquals(60, AppConfigState.clampInterstitialMinGapMin(180L))
        assertEquals(5, AppConfigState.clampInterstitialMinGapMin("nan"))

        assertEquals(0, AppConfigState.clampFreeTripCreditsRequired(-4L))
        assertEquals(6, AppConfigState.clampFreeTripCreditsRequired(99L))
        assertEquals(4, AppConfigState.clampFreeTripCreditsRequired("xyz"))

        assertTrue(AppConfigState.parseRewardedGateFailOpen(null))
        assertFalse(AppConfigState.parseRewardedGateFailOpen("false"))
        assertTrue(AppConfigState.parseRewardedGateFailOpen("bad_value"))
    }

    @Test
    fun `TransportAdsConfig debug uses test IDs and blank release disables all formats`() {
        val debugUnits = TransportAdsConfig.fromValues(
            isDebug = true,
            releaseAppId = "",
            releaseBannerId = "",
            releaseInterstitialId = "",
            releaseAppOpenId = "",
            releaseRewardedId = ""
        )
        assertEquals(TransportAdsConfig.GOOGLE_TEST_APP_ID, debugUnits.appId)
        assertTrue(debugUnits.isBannerEnabled)
        assertTrue(debugUnits.isRewardedEnabled)

        val releaseEmpty = TransportAdsConfig.fromValues(
            isDebug = false,
            releaseAppId = "",
            releaseBannerId = "",
            releaseInterstitialId = "",
            releaseAppOpenId = "",
            releaseRewardedId = ""
        )
        assertFalse(releaseEmpty.isAppIdConfigured)
        assertFalse(releaseEmpty.isBannerEnabled)
        assertFalse(releaseEmpty.isInterstitialEnabled)
        assertFalse(releaseEmpty.isAppOpenEnabled)
        assertFalse(releaseEmpty.isRewardedEnabled)
    }

    @Test
    fun `release banner disabled even when unit set if appId is blank`() {
        val releaseNoAppId = TransportAdsConfig.fromValues(
            isDebug = false,
            releaseAppId = "",
            releaseBannerId = "ca-app-pub-1/2",
            releaseInterstitialId = "ca-app-pub-1/3",
            releaseAppOpenId = "ca-app-pub-1/4",
            releaseRewardedId = "ca-app-pub-1/5"
        )
        assertFalse(releaseNoAppId.isBannerEnabled)
        assertFalse(releaseNoAppId.isInterstitialEnabled)
        assertFalse(releaseNoAppId.isAppOpenEnabled)
        assertFalse(releaseNoAppId.isRewardedEnabled)
    }
}
