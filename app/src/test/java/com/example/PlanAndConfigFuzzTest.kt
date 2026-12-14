package com.example

import com.example.ads.AdFormatUnits
import com.example.ads.AdScreenSurface
import com.example.ads.TransportAdsPolicy
import com.example.data.AppConfigState
import com.example.domain.TrustedClockSnapshot
import com.example.domain.VehiclePlanResolver
import com.example.model.TripMode
import com.example.model.VehicleTier
import com.google.firebase.Timestamp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date
import kotlin.random.Random

class PlanAndConfigFuzzTest {

    private val fullUnits = AdFormatUnits(
        appId = "ca-app-pub-1111111111111111~2222222222",
        bannerUnitId = "ca-app-pub-1111111111111111/1000000001",
        interstitialUnitId = "ca-app-pub-1111111111111111/1000000002",
        appOpenUnitId = "ca-app-pub-1111111111111111/1000000003",
        rewardedUnitId = "ca-app-pub-1111111111111111/1000000004"
    )

    @Test
    fun `fuzz 350 adversarial plan maps clock shifts and config inputs preserve all invariants`() {
        val rng = Random(20261214L)
        val baseNowMs = 1_765_000_000_000L

        val adversarialValues: List<Any?> = listOf(
            null,
            "",
            "   ",
            "PAID",
            "free",
            "Over_Limit",
            "UNKNOWN_TIER",
            true,
            false,
            -999_999L,
            0L,
            Long.MAX_VALUE,
            Double.NaN,
            Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY,
            baseNowMs - 86_400_000L,
            baseNowMs + 86_400_000L,
            "${baseNowMs + 30_000L}",
            Timestamp(Date(baseNowMs + 120_000L)),
            listOf(1, 2, 3),
            mapOf("tier" to "FREE", "validUntilMs" to baseNowMs + 50_000L, 42 to "ignored")
        )

        repeat(350) { iteration ->
            val rawMap = if (iteration % 25 == 0) {
                null
            } else {
                mapOf(
                    "planTier" to adversarialValues[rng.nextInt(adversarialValues.size)],
                    "tier" to adversarialValues[rng.nextInt(adversarialValues.size)],
                    "planSource" to adversarialValues[rng.nextInt(adversarialValues.size)],
                    "planValidUntilMs" to adversarialValues[rng.nextInt(adversarialValues.size)],
                    "planGraceUntilMs" to adversarialValues[rng.nextInt(adversarialValues.size)],
                    "maxVehicles" to adversarialValues[rng.nextInt(adversarialValues.size)],
                    "activePaidVehicles" to adversarialValues[rng.nextInt(adversarialValues.size)],
                    "vehicleRank" to adversarialValues[rng.nextInt(adversarialValues.size)],
                    "plan" to adversarialValues[rng.nextInt(adversarialValues.size)]
                )
            }

            val parsed = VehiclePlanResolver.parse(rawMap)
            val wallNow = baseNowMs + rng.nextLong(-10L * 86_400_000L, 10L * 86_400_000L)
            val clock = TrustedClockSnapshot(
                lastTrustedServerMs = if (rng.nextBoolean()) baseNowMs + rng.nextLong(-60_000L, 86_400_000L) else null,
                confirmedByFreshServerRead = rng.nextBoolean()
            )
            val gating = rng.nextBoolean()
            val resolved = VehiclePlanResolver.resolve(parsed, gating, wallNow, clock)

            val cfg = AppConfigState(
                planGatingEnabled = gating,
                adsEnabledTransport = AppConfigState.parseAdsEnabledTransport(
                    listOf(null, true, false, "true", "false", "bad")[rng.nextInt(6)]
                ),
                transportBannerRefreshSec = AppConfigState.clampBannerRefreshSec(rng.nextLong(-100L, 1000L)),
                transportStartupIntervalMin = AppConfigState.clampStartupIntervalMin(rng.nextLong(-10L, 600L)),
                transportInterstitialMinGapMin = AppConfigState.clampInterstitialMinGapMin(rng.nextLong(-10L, 200L)),
                freeTripAdCreditsRequired = AppConfigState.clampFreeTripCreditsRequired(rng.nextLong(-5L, 20L)),
                rewardedGateFailOpen = AppConfigState.parseRewardedGateFailOpen(
                    listOf(null, "true", "false", "unknown")[rng.nextInt(4)]
                )
            )

            // Invariant 1: Clamped ranges always valid
            assertTrue(cfg.transportBannerRefreshSec in 30..300)
            assertTrue(cfg.transportStartupIntervalMin in 10..240)
            assertTrue(cfg.transportInterstitialMinGapMin in 1..60)
            assertTrue(cfg.freeTripAdCreditsRequired in 0..6)

            // Invariant 2: Gating OFF => GPS, PAID, zero ads
            if (!gating) {
                assertEqualsOrFail(VehicleTier.PAID, resolved.effectiveTier)
                assertEqualsOrFail(TripMode.GPS, resolved.tripMode)
                assertFalse(resolved.showAds)
                for (surface in AdScreenSurface.entries) {
                    assertFalse(
                        TransportAdsPolicy.shouldShowBanner(resolved, cfg, true, fullUnits, surface, false)
                    )
                }
            }

            // Invariant 3: PAID never shows ads
            if (resolved.effectiveTier == VehicleTier.PAID) {
                assertFalse(resolved.showAds)
                assertFalse(
                    TransportAdsPolicy.shouldShowBanner(resolved, cfg, true, fullUnits, AdScreenSurface.HOME, false)
                )
                assertFalse(
                    TransportAdsPolicy.shouldShowPostSummaryInterstitial(resolved, cfg, true, fullUnits, false, null, baseNowMs)
                )
            }

            // Invariant 4: FREE/OVER_LIMIT when gating ON always use MANUAL
            if (gating && resolved.effectiveTier != VehicleTier.PAID) {
                assertTrue(resolved.tripMode == TripMode.MANUAL)
                assertTrue(resolved.showAds)
            }
        }
    }

    private fun <T> assertEqualsOrFail(expected: T, actual: T) {
        org.junit.Assert.assertEquals(expected, actual)
    }
}
