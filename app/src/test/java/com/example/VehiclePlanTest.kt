package com.example

import com.example.domain.PlanResolutionReason
import com.example.domain.TimeProvider
import com.example.domain.TrustedClockSnapshot
import com.example.domain.VehiclePlan
import com.example.domain.VehiclePlanResolver
import com.example.model.TripMode
import com.example.model.VehicleTier
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class VehiclePlanTest {

    private val nowMs = 1_765_000_000_000L

    @Test
    fun `gating disabled forces PAID GPS and no ads even when raw tier is FREE`() {
        val plan = VehiclePlanResolver.parse(mapOf("planTier" to "FREE"))
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = false, nowMs = nowMs)
        assertEquals(VehicleTier.PAID, resolved.effectiveTier)
        assertEquals(TripMode.GPS, resolved.tripMode)
        assertEquals(PlanResolutionReason.GATING_DISABLED, resolved.reason)
        assertFalse(resolved.showAds)
        assertFalse(resolved.isUpgradeHintVisible)
        assertFalse(resolved.isOverLimitNoticeVisible)
        assertFalse(resolved.isExpiredNoticeVisible)
    }

    @Test
    fun `gating disabled forces PAID GPS even on OVER_LIMIT expired or tampered clock`() {
        val plan = VehiclePlan(
            tier = VehicleTier.OVER_LIMIT,
            hasExplicitTier = true,
            validUntilMs = nowMs - 100_000L,
            graceUntilMs = nowMs - 50_000L
        )
        val clock = TrustedClockSnapshot(lastTrustedServerMs = nowMs + 86_400_000L, confirmedByFreshServerRead = false)
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = false, nowMs = nowMs, trustedClock = clock)
        assertEquals(VehicleTier.PAID, resolved.effectiveTier)
        assertEquals(TripMode.GPS, resolved.tripMode)
        assertFalse(resolved.showAds)
        assertFalse(resolved.isOverLimitNoticeVisible)
    }

    @Test
    fun `parse handles null map safely as missing plan`() {
        val plan = VehiclePlanResolver.parse(null)
        assertFalse(plan.hasExplicitTier)
        assertEquals(VehicleTier.FREE, plan.tier)
    }

    @Test
    fun `parse missing planTier defaults to FREE with hasExplicitTier false`() {
        val plan = VehiclePlanResolver.parse(mapOf("busName" to "Bus 07"))
        assertFalse(plan.hasExplicitTier)
        assertEquals(VehicleTier.FREE, plan.tier)
    }

    @Test
    fun `parse unknown planTier logs warning and defaults to FREE`() {
        val warnings = mutableListOf<String>()
        val plan = VehiclePlanResolver.parse(mapOf("planTier" to "ENTERPRISE_MAX"), warnings)
        assertFalse(plan.hasExplicitTier)
        assertEquals(VehicleTier.FREE, plan.tier)
        assertTrue(warnings.any { it.contains("Unknown planTier") })
    }

    @Test
    fun `parse lowercase and whitespace tier names works`() {
        assertEquals(VehicleTier.PAID, VehiclePlanResolver.parse(mapOf("planTier" to "  paid  ")).tier)
        assertEquals(VehicleTier.FREE, VehiclePlanResolver.parse(mapOf("planTier" to " free")).tier)
        assertEquals(VehicleTier.OVER_LIMIT, VehiclePlanResolver.parse(mapOf("planTier" to " over_limit ")).tier)
        assertEquals(VehicleTier.OVER_LIMIT, VehiclePlanResolver.parse(mapOf("planTier" to "OVERLIMIT")).tier)
    }

    @Test
    fun `parse reads fallback tier key and nested plan map`() {
        val fromTierKey = VehiclePlanResolver.parse(mapOf("tier" to "PAID"))
        assertEquals(VehicleTier.PAID, fromTierKey.tier)
        assertTrue(fromTierKey.hasExplicitTier)

        val fromNested = VehiclePlanResolver.parse(
            mapOf(
                "plan" to mapOf(
                    "tier" to "OVER_LIMIT",
                    "source" to "school_subscription",
                    "validUntilMs" to nowMs + 10_000L,
                    "graceUntilMs" to nowMs + 20_000L,
                    "maxVehicles" to 5,
                    "activePaidVehicles" to 5,
                    "vehicleRank" to 6
                )
            )
        )
        assertEquals(VehicleTier.OVER_LIMIT, fromNested.tier)
        assertEquals("school_subscription", fromNested.planSource)
        assertEquals(nowMs + 10_000L, fromNested.validUntilMs)
        assertEquals(nowMs + 20_000L, fromNested.graceUntilMs)
        assertEquals(5, fromNested.maxVehicles)
        assertEquals(5, fromNested.activePaidVehicles)
        assertEquals(6, fromNested.vehicleRank)
    }

    @Test
    fun `parse ignores non-string nested map keys and wrong field types`() {
        val warnings = mutableListOf<String>()
        val plan = VehiclePlanResolver.parse(
            mapOf(
                "planTier" to 123,
                "planSource" to listOf("bad"),
                "planValidUntilMs" to "not_a_num",
                "planGraceUntilMs" to -999L,
                "maxVehicles" to "abc",
                "plan" to mapOf(123 to "PAID", "tier" to true)
            ),
            warnings
        )
        assertFalse(plan.hasExplicitTier)
        assertEquals(VehicleTier.FREE, plan.tier)
        assertNull(plan.validUntilMs)
        assertNull(plan.graceUntilMs)
        assertNull(plan.maxVehicles)
        assertTrue(warnings.size >= 3)
    }

    @Test
    fun `parse converts Firestore Timestamp and numeric string epochs`() {
        val ts = Timestamp(Date(nowMs + 60_000L))
        val plan = VehiclePlanResolver.parse(
            mapOf(
                "planTier" to "PAID",
                "planValidUntilMs" to ts,
                "planGraceUntilMs" to "${nowMs + 120_000L}"
            )
        )
        assertNotNull(plan.validUntilMs)
        assertEquals((nowMs + 60_000L) / 1000L * 1000L, plan.validUntilMs!! / 1000L * 1000L)
        assertEquals(nowMs + 120_000L, plan.graceUntilMs)
    }

    @Test
    fun `parse ignores non-finite Double timestamps and NaN numbers`() {
        val warnings = mutableListOf<String>()
        val plan = VehiclePlanResolver.parse(
            mapOf(
                "planTier" to "PAID",
                "planValidUntilMs" to Double.NaN,
                "planGraceUntilMs" to Double.POSITIVE_INFINITY,
                "maxVehicles" to Double.NEGATIVE_INFINITY
            ),
            warnings
        )
        assertNull(plan.validUntilMs)
        assertNull(plan.graceUntilMs)
        assertNull(plan.maxVehicles)
        assertEquals(3, warnings.size)
    }

    @Test
    fun `consistency guard clamps graceUntil to validUntil when validUntil exceeds graceUntil`() {
        val warnings = mutableListOf<String>()
        val plan = VehiclePlanResolver.parse(
            mapOf(
                "planTier" to "PAID",
                "planValidUntilMs" to nowMs + 500_000L,
                "planGraceUntilMs" to nowMs + 100_000L
            ),
            warnings
        )
        assertEquals(nowMs + 500_000L, plan.graceUntilMs)
        assertEquals(nowMs + 500_000L, plan.effectiveGraceUntilMs)
        assertTrue(warnings.any { it.contains("clamped graceUntil") })

        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs + 300_000L)
        assertEquals(VehicleTier.PAID, resolved.effectiveTier)
        assertEquals(PlanResolutionReason.PAID_ACTIVE, resolved.reason)
    }

    @Test
    fun `missing plan defaults to FREE MANUAL with ads when gating enabled`() {
        val resolved = VehiclePlanResolver.resolve(VehiclePlan(), planGatingEnabled = true, nowMs = nowMs)
        assertEquals(VehicleTier.FREE, resolved.effectiveTier)
        assertEquals(TripMode.MANUAL, resolved.tripMode)
        assertEquals(PlanResolutionReason.MISSING_PLAN_DEFAULT_FREE, resolved.reason)
        assertTrue(resolved.showAds)
        assertTrue(resolved.isUpgradeHintVisible)
        assertFalse(resolved.isOverLimitNoticeVisible)
        assertFalse(resolved.isExpiredNoticeVisible)
    }

    @Test
    fun `explicit FREE resolves to MANUAL with ads and upgrade hint`() {
        val plan = VehiclePlan(tier = VehicleTier.FREE, hasExplicitTier = true)
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs)
        assertEquals(VehicleTier.FREE, resolved.effectiveTier)
        assertEquals(TripMode.MANUAL, resolved.tripMode)
        assertEquals(PlanResolutionReason.FREE_TIER, resolved.reason)
        assertTrue(resolved.showAds)
        assertTrue(resolved.isUpgradeHintVisible)
        assertFalse(resolved.isOverLimitNoticeVisible)
    }

    @Test
    fun `OVER_LIMIT resolves to MANUAL with ads over-limit notice and upgrade hint`() {
        val plan = VehiclePlan(tier = VehicleTier.OVER_LIMIT, hasExplicitTier = true, maxVehicles = 2, activePaidVehicles = 2, vehicleRank = 3)
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs)
        assertEquals(VehicleTier.OVER_LIMIT, resolved.effectiveTier)
        assertEquals(TripMode.MANUAL, resolved.tripMode)
        assertEquals(PlanResolutionReason.OVER_LIMIT, resolved.reason)
        assertTrue(resolved.showAds)
        assertTrue(resolved.isOverLimitNoticeVisible)
        assertTrue(resolved.isUpgradeHintVisible)
        assertFalse(resolved.isExpiredNoticeVisible)
    }

    @Test
    fun `PAID with no expiry timestamps stays PAID active with GPS and no ads`() {
        val plan = VehiclePlan(tier = VehicleTier.PAID, hasExplicitTier = true)
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs)
        assertEquals(VehicleTier.PAID, resolved.effectiveTier)
        assertEquals(TripMode.GPS, resolved.tripMode)
        assertEquals(PlanResolutionReason.PAID_ACTIVE, resolved.reason)
        assertFalse(resolved.showAds)
        assertFalse(resolved.isUpgradeHintVisible)
    }

    @Test
    fun `PAID active before validUntilMs`() {
        val plan = VehiclePlan(
            tier = VehicleTier.PAID,
            hasExplicitTier = true,
            validUntilMs = nowMs + 60_000L,
            graceUntilMs = nowMs + 120_000L
        )
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs)
        assertEquals(VehicleTier.PAID, resolved.effectiveTier)
        assertEquals(TripMode.GPS, resolved.tripMode)
        assertEquals(PlanResolutionReason.PAID_ACTIVE, resolved.reason)
        assertFalse(resolved.showAds)
    }

    @Test
    fun `PAID right at validUntilMs boundary is still PAID_ACTIVE`() {
        val plan = VehiclePlan(
            tier = VehicleTier.PAID,
            hasExplicitTier = true,
            validUntilMs = nowMs,
            graceUntilMs = nowMs + 60_000L
        )
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs)
        assertEquals(VehicleTier.PAID, resolved.effectiveTier)
        assertEquals(PlanResolutionReason.PAID_ACTIVE, resolved.reason)
    }

    @Test
    fun `PAID between validUntilMs and graceUntilMs resolves to PAID_IN_GRACE and keeps GPS`() {
        val plan = VehiclePlan(
            tier = VehicleTier.PAID,
            hasExplicitTier = true,
            validUntilMs = nowMs - 1_000L,
            graceUntilMs = nowMs + 60_000L
        )
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs)
        assertEquals(VehicleTier.PAID, resolved.effectiveTier)
        assertEquals(TripMode.GPS, resolved.tripMode)
        assertEquals(PlanResolutionReason.PAID_IN_GRACE, resolved.reason)
        assertFalse(resolved.showAds)
        assertFalse(resolved.isExpiredNoticeVisible)
    }

    @Test
    fun `PAID at exact graceUntilMs boundary remains PAID_IN_GRACE`() {
        val plan = VehiclePlan(
            tier = VehicleTier.PAID,
            hasExplicitTier = true,
            validUntilMs = nowMs - 60_000L,
            graceUntilMs = nowMs
        )
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs)
        assertEquals(VehicleTier.PAID, resolved.effectiveTier)
        assertEquals(PlanResolutionReason.PAID_IN_GRACE, resolved.reason)
    }

    @Test
    fun `PAID past graceUntilMs expires to FREE MANUAL with ads and expired notice`() {
        val plan = VehiclePlan(
            tier = VehicleTier.PAID,
            hasExplicitTier = true,
            validUntilMs = nowMs - 120_000L,
            graceUntilMs = nowMs - 1_000L
        )
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs)
        assertEquals(VehicleTier.FREE, resolved.effectiveTier)
        assertEquals(VehicleTier.PAID, resolved.rawTier)
        assertEquals(TripMode.MANUAL, resolved.tripMode)
        assertEquals(PlanResolutionReason.PLAN_EXPIRED, resolved.reason)
        assertTrue(resolved.showAds)
        assertTrue(resolved.isExpiredNoticeVisible)
        assertTrue(resolved.isUpgradeHintVisible)
    }

    @Test
    fun `PAID with only validUntilMs expires once now exceeds validUntilMs`() {
        val plan = VehiclePlan(
            tier = VehicleTier.PAID,
            hasExplicitTier = true,
            validUntilMs = nowMs - 1L,
            graceUntilMs = null
        )
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs)
        assertEquals(VehicleTier.FREE, resolved.effectiveTier)
        assertEquals(TripMode.MANUAL, resolved.tripMode)
        assertEquals(PlanResolutionReason.PLAN_EXPIRED, resolved.reason)
        assertTrue(resolved.isExpiredNoticeVisible)
    }

    @Test
    fun `PAID with only graceUntilMs stays active until graceUntilMs passes`() {
        val plan = VehiclePlan(
            tier = VehicleTier.PAID,
            hasExplicitTier = true,
            validUntilMs = null,
            graceUntilMs = nowMs + 10_000L
        )
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs)
        assertEquals(VehicleTier.PAID, resolved.effectiveTier)
        assertEquals(TripMode.GPS, resolved.tripMode)
        assertEquals(PlanResolutionReason.PAID_ACTIVE, resolved.reason)
    }

    @Test
    fun `clock rollback greater than 10 minutes downgrades PAID to FREE without fresh server confirmation`() {
        val plan = VehiclePlan(
            tier = VehicleTier.PAID,
            hasExplicitTier = true,
            validUntilMs = nowMs + 86_400_000L
        )
        val clock = TrustedClockSnapshot(
            lastTrustedServerMs = nowMs + 15L * 60L * 1000L,
            confirmedByFreshServerRead = false
        )
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs, trustedClock = clock)
        assertEquals(VehicleTier.FREE, resolved.effectiveTier)
        assertEquals(TripMode.MANUAL, resolved.tripMode)
        assertEquals(PlanResolutionReason.CLOCK_TAMPER_SUSPECTED, resolved.reason)
        assertTrue(resolved.isClockTamperSuspected)
        assertTrue(resolved.showAds)
    }

    @Test
    fun `clock rollback within 10 minutes is tolerated for PAID`() {
        val plan = VehiclePlan(
            tier = VehicleTier.PAID,
            hasExplicitTier = true,
            validUntilMs = nowMs + 86_400_000L
        )
        val clock = TrustedClockSnapshot(
            lastTrustedServerMs = nowMs + 5L * 60L * 1000L,
            confirmedByFreshServerRead = false
        )
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs, trustedClock = clock)
        assertEquals(VehicleTier.PAID, resolved.effectiveTier)
        assertEquals(TripMode.GPS, resolved.tripMode)
        assertFalse(resolved.isClockTamperSuspected)
    }

    @Test
    fun `clock rollback cleared when confirmedByFreshServerRead is true and plan not expired`() {
        val plan = VehiclePlan(
            tier = VehicleTier.PAID,
            hasExplicitTier = true,
            validUntilMs = nowMs + 100_000_000L
        )
        val clock = TrustedClockSnapshot(
            lastTrustedServerMs = nowMs + 30L * 60L * 1000L,
            confirmedByFreshServerRead = true
        )
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs, trustedClock = clock)
        assertEquals(VehicleTier.PAID, resolved.effectiveTier)
        assertEquals(TripMode.GPS, resolved.tripMode)
        assertFalse(resolved.isClockTamperSuspected)
    }

    @Test
    fun `clock rollback still catches expiry when lastTrustedServerMs exceeds graceUntilMs`() {
        val plan = VehiclePlan(
            tier = VehicleTier.PAID,
            hasExplicitTier = true,
            validUntilMs = nowMs - 1_000_000L,
            graceUntilMs = nowMs + 1_000_000L
        )
        val clock = TrustedClockSnapshot(
            lastTrustedServerMs = nowMs + 5_000_000L,
            confirmedByFreshServerRead = true
        )
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs, trustedClock = clock)
        assertEquals(VehicleTier.FREE, resolved.effectiveTier)
        assertEquals(PlanResolutionReason.PLAN_EXPIRED, resolved.reason)
        assertTrue(resolved.isExpiredNoticeVisible)
    }

    @Test
    fun `wall clock rolling back below expiry cannot bypass trusted server expiry`() {
        val plan = VehiclePlan(
            tier = VehicleTier.PAID,
            hasExplicitTier = true,
            validUntilMs = nowMs + 1_000L,
            graceUntilMs = nowMs + 2_000L
        )
        val clock = TrustedClockSnapshot(
            lastTrustedServerMs = nowMs + 900_000L,
            confirmedByFreshServerRead = true
        )
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs, trustedClock = clock)
        assertEquals(VehicleTier.FREE, resolved.effectiveTier)
        assertEquals(PlanResolutionReason.PLAN_EXPIRED, resolved.reason)
    }

    @Test
    fun `effectiveGraceUntilMs handles all null combinations`() {
        assertNull(VehiclePlan().effectiveGraceUntilMs)
        assertEquals(100L, VehiclePlan(validUntilMs = 100L, graceUntilMs = null).effectiveGraceUntilMs)
        assertEquals(200L, VehiclePlan(validUntilMs = null, graceUntilMs = 200L).effectiveGraceUntilMs)
        assertEquals(300L, VehiclePlan(validUntilMs = 300L, graceUntilMs = 100L).effectiveGraceUntilMs)
        assertEquals(400L, VehiclePlan(validUntilMs = 100L, graceUntilMs = 400L).effectiveGraceUntilMs)
    }

    @Test
    fun `negative integer metrics in map are ignored gracefully`() {
        val warnings = mutableListOf<String>()
        val plan = VehiclePlanResolver.parse(
            mapOf(
                "planTier" to "OVER_LIMIT",
                "maxVehicles" to -1,
                "activePaidVehicles" to -2,
                "vehicleRank" to 0
            ),
            warnings
        )
        assertNull(plan.maxVehicles)
        assertNull(plan.activePaidVehicles)
        assertEquals(0, plan.vehicleRank)
        assertEquals(2, warnings.size)
    }

    @Test
    fun `OVER_LIMIT preserves rank and capacity numbers for diagnostics`() {
        val plan = VehiclePlan(
            tier = VehicleTier.OVER_LIMIT,
            hasExplicitTier = true,
            maxVehicles = 3,
            activePaidVehicles = 3,
            vehicleRank = 4
        )
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs)
        assertEquals(3, resolved.maxVehicles)
        assertEquals(3, resolved.activePaidVehicles)
        assertEquals(4, resolved.vehicleRank)
    }

    @Test
    fun `exact rollback threshold boundary at 10m is not flagged`() {
        val plan = VehiclePlan(tier = VehicleTier.PAID, hasExplicitTier = true)
        val clock = TrustedClockSnapshot(
            lastTrustedServerMs = nowMs + VehiclePlanResolver.CLOCK_ROLLBACK_THRESHOLD_MS,
            confirmedByFreshServerRead = false
        )
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs, trustedClock = clock)
        assertEquals(VehicleTier.PAID, resolved.effectiveTier)
        assertFalse(resolved.isClockTamperSuspected)
    }

    @Test
    fun `rollback 1ms over 10m is flagged as tamper suspected`() {
        val plan = VehiclePlan(tier = VehicleTier.PAID, hasExplicitTier = true)
        val clock = TrustedClockSnapshot(
            lastTrustedServerMs = nowMs + VehiclePlanResolver.CLOCK_ROLLBACK_THRESHOLD_MS + 1L,
            confirmedByFreshServerRead = false
        )
        val resolved = VehiclePlanResolver.resolve(plan, planGatingEnabled = true, nowMs = nowMs, trustedClock = clock)
        assertEquals(VehicleTier.FREE, resolved.effectiveTier)
        assertEquals(PlanResolutionReason.CLOCK_TAMPER_SUSPECTED, resolved.reason)
        assertTrue(resolved.isClockTamperSuspected)
    }

    @Test
    fun `top-level validUntilMs takes precedence over nested map`() {
        val plan = VehiclePlanResolver.parse(
            mapOf(
                "planTier" to "PAID",
                "planValidUntilMs" to nowMs + 50_000L,
                "plan" to mapOf("validUntilMs" to nowMs + 10_000L)
            )
        )
        assertEquals(nowMs + 50_000L, plan.validUntilMs)
    }

    @Test
    fun `zero epoch timestamps are ignored as invalid`() {
        val warnings = mutableListOf<String>()
        val plan = VehiclePlanResolver.parse(
            mapOf(
                "planTier" to "PAID",
                "planValidUntilMs" to 0L,
                "planGraceUntilMs" to "0"
            ),
            warnings
        )
        assertNull(plan.validUntilMs)
        assertNull(plan.graceUntilMs)
        assertEquals(2, warnings.size)
    }

    @Test
    fun `empty planSource defaults safely to empty string`() {
        val plan = VehiclePlanResolver.parse(mapOf("planTier" to "PAID", "planSource" to "   "))
        assertEquals("", plan.planSource)
    }

    @Test
    fun `BusSummaryMapper preserves parsed vehiclePlan inside BusSummary`() {
        val mapperResult = com.example.domain.BusSummaryMapper.map(
            documentId = "bus_08",
            raw = mapOf(
                "schemaVersion" to 1,
                "orgId" to "org_1",
                "busName" to "Bus 08",
                "driverUids" to listOf("uid_1"),
                "status" to "ACTIVE",
                "planTier" to "OVER_LIMIT",
                "maxVehicles" to 2,
                "activePaidVehicles" to 2,
                "vehicleRank" to 3
            ),
            fallbackOrgId = "org_1"
        )
        assertEquals(VehicleTier.OVER_LIMIT, mapperResult.bus.vehiclePlan.tier)
        assertEquals(2, mapperResult.bus.vehiclePlan.maxVehicles)
        assertEquals(3, mapperResult.bus.vehiclePlan.vehicleRank)
    }

    @Test
    fun `BusSummaryMapper maps expired PAID document properly`() {
        val summary = com.example.domain.BusSummaryMapper.map(
            documentId = "bus_10",
            raw = mapOf(
                "schemaVersion" to 1,
                "orgId" to "org_1",
                "busName" to "Bus 10",
                "driverUids" to listOf("uid_1"),
                "status" to "ACTIVE",
                "planTier" to "PAID",
                "planValidUntilMs" to nowMs - 10_000L,
                "planGraceUntilMs" to nowMs - 5_000L
            ),
            fallbackOrgId = "org_1"
        ).bus
        val resolved = VehiclePlanResolver.resolve(summary.vehiclePlan, planGatingEnabled = true, nowMs = nowMs)
        assertEquals(VehicleTier.FREE, resolved.effectiveTier)
        assertEquals(PlanResolutionReason.PLAN_EXPIRED, resolved.reason)
        assertEquals(TripMode.MANUAL, resolved.tripMode)
    }

    @Test
    fun `DemoBusDataSource returns at least 4 demo buses with PAID FREE OVER_LIMIT and expired plans`() = runBlocking {
        val demo = com.example.data.DemoBusDataSource(timeProvider = TimeProvider { nowMs })
        val buses = demo.observeDriverBuses("demo_driver_01").first().buses
        assertTrue(buses.size >= 4)
        assertEquals(VehicleTier.PAID, buses.first().vehiclePlan.tier)
        assertTrue(buses.any { it.vehiclePlan.tier == VehicleTier.FREE })
        assertTrue(buses.any { it.vehiclePlan.tier == VehicleTier.OVER_LIMIT })
        assertTrue(buses.any {
            it.vehiclePlan.tier == VehicleTier.PAID && (it.vehiclePlan.effectiveGraceUntilMs ?: Long.MAX_VALUE) < nowMs
        })
    }

    @Test
    fun `DemoBusDataSource returns consistent resolved plan across all demo vehicles`() = runBlocking {
        val demo = com.example.data.DemoBusDataSource(timeProvider = TimeProvider { nowMs })
        val buses = demo.observeDriverBuses("demo_driver_01").first().buses
        val resolvedOff = buses.map { VehiclePlanResolver.resolve(it.vehiclePlan, false, nowMs) }
        assertTrue(resolvedOff.all { it.tripMode == TripMode.GPS && !it.showAds })

        val resolvedOn = buses.map { VehiclePlanResolver.resolve(it.vehiclePlan, true, nowMs) }
        assertEquals(TripMode.GPS, resolvedOn[0].tripMode)
        assertEquals(TripMode.MANUAL, resolvedOn[1].tripMode)
        assertEquals(TripMode.MANUAL, resolvedOn[2].tripMode)
        assertEquals(TripMode.MANUAL, resolvedOn[3].tripMode)
        assertTrue(resolvedOn[2].isOverLimitNoticeVisible)
        assertTrue(resolvedOn[3].isExpiredNoticeVisible)
    }

    @Test
    fun `Main M0 fields gpsAllowed adsRequired and planMessageCode are parsed from top-level and nested maps`() {
        val warnings = mutableListOf<String>()
        val topLevel = VehiclePlanResolver.parse(
            mapOf(
                "planTier" to "FREE",
                "gpsAllowed" to false,
                "adsRequired" to true,
                "planMessageCode" to " plan_expired "
            ),
            warnings
        )
        assertEquals(false, topLevel.gpsAllowed)
        assertEquals(true, topLevel.adsRequired)
        assertEquals("PLAN_EXPIRED", topLevel.planMessageCode)
        assertTrue(warnings.isEmpty())

        val nested = VehiclePlanResolver.parse(
            mapOf(
                "planTier" to "PAID",
                "plan" to mapOf(
                    "gpsAllowed" to "true",
                    "adsRequired" to "false",
                    "planMessageCode" to "active"
                )
            ),
            warnings
        )
        assertEquals(true, nested.gpsAllowed)
        assertEquals(false, nested.adsRequired)
        assertEquals("ACTIVE", nested.planMessageCode)
        assertTrue(warnings.isEmpty())
    }

    @Test
    fun `FREE and OVER_LIMIT zero epoch sentinels emit no warnings while negative values still warn`() {
        val freeWarnings = mutableListOf<String>()
        val freePlan = VehiclePlanResolver.parse(
            mapOf(
                "planTier" to "FREE",
                "planValidUntilMs" to 0L,
                "planGraceUntilMs" to "0"
            ),
            freeWarnings
        )
        assertNull(freePlan.validUntilMs)
        assertNull(freePlan.graceUntilMs)
        assertTrue(freeWarnings.isEmpty())

        val overLimitWarnings = mutableListOf<String>()
        val overLimitPlan = VehiclePlanResolver.parse(
            mapOf(
                "planTier" to "OVER_LIMIT",
                "planValidUntilMs" to 0.0,
                "planGraceUntilMs" to 0L
            ),
            overLimitWarnings
        )
        assertNull(overLimitPlan.validUntilMs)
        assertNull(overLimitPlan.graceUntilMs)
        assertTrue(overLimitWarnings.isEmpty())

        val negWarnings = mutableListOf<String>()
        VehiclePlanResolver.parse(
            mapOf(
                "planTier" to "FREE",
                "planValidUntilMs" to -100L,
                "planGraceUntilMs" to "bad"
            ),
            negWarnings
        )
        assertEquals(2, negWarnings.size)
    }

    @Test
    fun `planMessageCode PLAN_EXPIRED resolves to PLAN_EXPIRED with expired notice visible`() {
        val freeExpired = VehiclePlanResolver.resolve(
            VehiclePlanResolver.parse(
                mapOf(
                    "planTier" to "FREE",
                    "planValidUntilMs" to 0L,
                    "planGraceUntilMs" to 0L,
                    "planMessageCode" to "PLAN_EXPIRED"
                )
            ),
            planGatingEnabled = true,
            nowMs = nowMs
        )
        assertEquals(PlanResolutionReason.PLAN_EXPIRED, freeExpired.reason)
        assertTrue(freeExpired.isExpiredNoticeVisible)
        assertEquals(TripMode.MANUAL, freeExpired.tripMode)
        assertTrue(freeExpired.showAds)

        val overLimitExpired = VehiclePlanResolver.resolve(
            VehiclePlanResolver.parse(
                mapOf(
                    "planTier" to "OVER_LIMIT",
                    "planValidUntilMs" to 0L,
                    "planGraceUntilMs" to 0L,
                    "planMessageCode" to "PLAN_EXPIRED"
                )
            ),
            planGatingEnabled = true,
            nowMs = nowMs
        )
        assertEquals(PlanResolutionReason.PLAN_EXPIRED, overLimitExpired.reason)
        assertTrue(overLimitExpired.isExpiredNoticeVisible)
        assertTrue(overLimitExpired.isOverLimitNoticeVisible)

        val paidExpiredCode = VehiclePlanResolver.resolve(
            VehiclePlanResolver.parse(
                mapOf(
                    "planTier" to "PAID",
                    "planValidUntilMs" to nowMs + 86_400_000L,
                    "planGraceUntilMs" to nowMs + 172_800_000L,
                    "planMessageCode" to "PLAN_EXPIRED"
                )
            ),
            planGatingEnabled = true,
            nowMs = nowMs
        )
        assertEquals(PlanResolutionReason.PLAN_EXPIRED, paidExpiredCode.reason)
        assertTrue(paidExpiredCode.isExpiredNoticeVisible)
        assertEquals(TripMode.MANUAL, paidExpiredCode.tripMode)
    }
}
