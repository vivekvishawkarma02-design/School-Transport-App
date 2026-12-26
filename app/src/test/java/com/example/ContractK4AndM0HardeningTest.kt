package com.example

import com.example.domain.BoardingStateMachine
import com.example.domain.IstDate
import com.example.domain.IstDateClassifier
import com.example.domain.LocationSample
import com.example.domain.PingPolicy
import com.example.domain.PlanResolutionReason
import com.example.domain.TripSummaryBuilder
import com.example.domain.VehiclePlanResolver
import com.example.model.BoardingStatus
import com.example.model.BusStop
import com.example.model.RouteShift
import com.example.model.TripEndedBy
import com.example.model.TripMode
import com.example.model.VehicleTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies Transport alignment with Main firestore.rules K4 transitions,
 * Main M0 planMessageCode/gpsAllowed/0L sentinel contract, and unified 120m stop geofence.
 */
class ContractK4AndM0HardeningTest {

    @Test
    fun `isValidTransition blocks DROPPED to NOT_BOARDED matching firestore rules K4`() {
        assertTrue(BoardingStateMachine.isValidTransition(BoardingStatus.DROPPED, BoardingStatus.BOARDED))
        assertFalse(BoardingStateMachine.isValidTransition(BoardingStatus.DROPPED, BoardingStatus.NOT_BOARDED))
        assertFalse(BoardingStateMachine.isValidTransition(BoardingStatus.DROPPED, BoardingStatus.ABSENT))
    }

    @Test
    fun `VehiclePlanResolver handles Main M0 FREE PLAN_EXPIRED document cleanly with zero warnings`() {
        val warnings = mutableListOf<String>()
        val rawM0 = mapOf(
            "planTier" to "FREE",
            "gpsAllowed" to false,
            "adsRequired" to true,
            "planValidUntilMs" to 0L,
            "planGraceUntilMs" to 0L,
            "planMessageCode" to "PLAN_EXPIRED"
        )
        val plan = VehiclePlanResolver.parse(rawM0, warnings)
        assertTrue(warnings.isEmpty())
        assertEquals(VehicleTier.FREE, plan.tier)
        assertEquals(false, plan.gpsAllowed)
        assertEquals(true, plan.adsRequired)
        assertEquals("PLAN_EXPIRED", plan.planMessageCode)

        val resolved = VehiclePlanResolver.resolve(
            plan = plan,
            planGatingEnabled = true,
            nowMs = 1_765_000_000_000L
        )
        assertEquals(VehicleTier.FREE, resolved.effectiveTier)
        assertEquals(TripMode.MANUAL, resolved.tripMode)
        assertEquals(PlanResolutionReason.PLAN_EXPIRED, resolved.reason)
        assertTrue(resolved.isExpiredNoticeVisible)
        assertTrue(resolved.showAds)
    }

    @Test
    fun `VehiclePlanResolver respects M0 gpsAllowed false override even if raw planTier says PAID`() {
        val raw = mapOf(
            "planTier" to "PAID",
            "gpsAllowed" to false,
            "adsRequired" to true,
            "planMessageCode" to "PLAN_EXPIRED"
        )
        val plan = VehiclePlanResolver.parse(raw)
        val resolved = VehiclePlanResolver.resolve(
            plan = plan,
            planGatingEnabled = true,
            nowMs = 1_765_000_000_000L
        )
        assertEquals(VehicleTier.FREE, resolved.effectiveTier)
        assertEquals(TripMode.MANUAL, resolved.tripMode)
        assertEquals(PlanResolutionReason.PLAN_EXPIRED, resolved.reason)
        assertTrue(resolved.showAds)
        assertTrue(resolved.isExpiredNoticeVisible)
    }

    @Test
    fun `TripSummaryBuilder geofence matches PingPolicy 120m stop arrival radius`() {
        assertEquals(PingPolicy.STOP_ARRIVAL_RADIUS_M, TripSummaryBuilder.STOP_GEOFENCE_METERS, 0.0)
        val t0 = IstDateClassifier.daysBetween(IstDate(1970, 1, 1), IstDate(2026, 12, 12)) * 86_400_000L + 8L * 3600_000L
        val stops = listOf(BusStop(order = 1, stopName = "Stop 1", lat = 28.6000, lng = 77.3000))
        val builder = TripSummaryBuilder()
        builder.reset("org1", "bus_01", "T1", "d1", RouteShift.MORNING, t0, stops)

        // ~111m north of stop (0.001 deg latitude ~= 111.19m) — inside 120m PingPolicy/TripSummaryBuilder radius
        assertTrue(builder.onLocationSample(LocationSample(28.6010, 77.3000, 10.0, 5f, 0f, t0 + 10_000L)))
        val summary = builder.buildSummary(t0 + 20_000L, TripEndedBy.DRIVER, 1, 0, 0, 0)
        assertEquals(listOf(1), summary.stopsReached.map { it.order })
    }
}
