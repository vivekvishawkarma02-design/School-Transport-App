package com.example

import com.example.domain.IstDate
import com.example.domain.IstDateClassifier
import com.example.domain.LocationSample
import com.example.domain.TripSummaryBuilder
import com.example.model.BusStop
import com.example.model.RouteShift
import com.example.model.TripEndedBy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripSummaryBuilderTest {

    private val t0 =
        IstDateClassifier.daysBetween(IstDate(1970, 1, 1), IstDate(2026, 12, 12)) * 86_400_000L +
            8L * 3600_000L

    @Test
    fun `distance filters accuracy spikes and speed jumps while tracking 100m stop arrival and departure`() {
        val stops = listOf(
            BusStop(order = 1, stopName = "Stop 1", lat = 28.6000, lng = 77.3000),
            BusStop(order = 2, stopName = "Stop 2", lat = 28.6090, lng = 77.3000) // ~1.0 km north
        )
        val builder = TripSummaryBuilder()
        builder.reset("org1", "bus_07", "T1", "d1", RouteShift.MORNING, t0, stops)

        // Inside Stop 1
        assertTrue(builder.onLocationSample(LocationSample(28.6000, 77.3000, 10.0, null, null, t0 + 10_000L)))
        // Poor accuracy (>100m inside 5-min window) rejected
        assertFalse(builder.onLocationSample(LocationSample(28.6050, 77.3000, 250.0, null, null, t0 + 30_000L)))
        // Unrealistic speed jump (>120 km/h in 2 sec) rejected
        assertFalse(builder.onLocationSample(LocationSample(28.6500, 77.3000, 10.0, null, null, t0 + 32_000L)))
        // Normal travel to Stop 2 (1 km in 100s = 36 km/h)
        assertTrue(builder.onLocationSample(LocationSample(28.6090, 77.3000, 10.0, 36.0f, 0.0f, t0 + 110_000L)))

        val summary = builder.buildSummary(
            endedAtMs = t0 + 120_000L,
            endedBy = TripEndedBy.DRIVER,
            pingsSent = 3,
            boardedCount = 10,
            droppedCount = 9,
            absentCount = 1
        )

        assertTrue(summary.hasStopCoordinates)
        assertEquals(1.0, summary.distanceKm, 0.15)
        assertEquals(2, summary.stopsReached.size)
        assertEquals(1, summary.stopsReached[0].order)
        assertEquals(t0 + 10_000L, summary.stopsReached[0].arrivedAtMs)
        assertNotNull(summary.stopsReached[0].departedAtMs)
        assertEquals(2, summary.stopsReached[1].order)
        assertNull(summary.stopsReached[1].departedAtMs)
        assertEquals(10, summary.boardedCount)
        assertEquals(9, summary.droppedCount)
        assertEquals(1, summary.absentCount)
    }

    @Test
    fun `coordinate-less bus stops yield empty stopsReached and buildRecoverySummary sets RECOVERY`() {
        val stops = listOf(BusStop(order = 1, stopName = "Stop A", lat = null, lng = null))
        val builder = TripSummaryBuilder()
        builder.reset("org1", "bus_07", "T2", "d1", RouteShift.EVENING, t0, stops)
        assertTrue(builder.onLocationSample(LocationSample(28.6, 77.3, 15.0, null, null, t0 + 5_000L)))

        val summary = builder.buildSummary(t0 + 60_000L, TripEndedBy.AUTO_MAX_TIME, 2, 0, 0, 0)
        assertFalse(summary.hasStopCoordinates)
        assertTrue(summary.stopsReached.isEmpty())
        assertEquals(TripEndedBy.AUTO_MAX_TIME, summary.endedBy)

        val recovery = TripSummaryBuilder.buildRecoverySummary("org1", "bus_07", "T3", "d1", RouteShift.MORNING, t0, t0 + 90_000L, 4)
        assertEquals(TripEndedBy.RECOVERY, recovery.endedBy)
        assertEquals(0.0, recovery.distanceKm, 0.001)
        assertTrue(recovery.stopsReached.isEmpty())
        assertEquals(IstDateClassifier.expireAtMsFromEpochPlusDays(t0 + 90_000L, 8), recovery.expireAtMs)
    }

    @Test
    fun `invalid stop coordinates are skipped and departedAtMs never regresses on earlier sample`() {
        val stops = listOf(
            BusStop(order = 1, stopName = "Bad Null", lat = null, lng = 77.3000),
            BusStop(order = 2, stopName = "Bad NaN", lat = Double.NaN, lng = 77.3000),
            BusStop(order = 3, stopName = "Good 1", lat = 28.6000, lng = 77.3000),
            BusStop(order = 4, stopName = "Good 2", lat = 28.6090, lng = 77.3000)
        )
        val builder = TripSummaryBuilder()
        builder.reset("org1", "bus_07", "T4", "d1", RouteShift.MORNING, t0, stops)

        assertTrue(builder.onLocationSample(LocationSample(28.6000, 77.3000, 10.0, null, null, t0 + 10_000L)))
        assertTrue(builder.onLocationSample(LocationSample(28.6090, 77.3000, 10.0, 36.0f, 0.0f, t0 + 120_000L)))
        // Re-enter Stop 3 and leave with an earlier timestamp than recorded departure (rejected by monotonic check)
        assertTrue(builder.onLocationSample(LocationSample(28.6000, 77.3000, 10.0, 36.0f, 180.0f, t0 + 230_000L)))
        assertFalse(builder.onLocationSample(LocationSample(28.6090, 77.3000, 10.0, 36.0f, 0.0f, t0 + 100_000L)))

        val summary = builder.buildSummary(t0 + 250_000L, TripEndedBy.DRIVER, 4, 2, 2, 0)
        val stop3 = summary.stopsReached.first { it.order == 3 }
        assertEquals(t0 + 10_000L, stop3.arrivedAtMs)
        assertEquals(t0 + 120_000L, stop3.departedAtMs)
        assertEquals(setOf(3, 4), summary.stopsReached.map { it.order }.toSet())
    }

    @Test
    fun `manual stop reached updates departedAtMs monotonically and supports undo`() {
        val stops = listOf(
            BusStop(order = 1, stopName = "Stop 1"),
            BusStop(order = 2, stopName = "Stop 2")
        )
        val builder = TripSummaryBuilder()
        builder.reset("org1", "bus_07", "T5", "d1", RouteShift.MORNING, t0, stops, isManualMode = true)

        assertNotNull(builder.markManualStopReached(1, t0 + 10_000L))
        assertNotNull(builder.markManualStopReached(2, t0 + 60_000L))
        // Move back to stop 1 then to stop 2 at an earlier timestamp — stop 1 departedAtMs stays t0 + 60_000L
        assertNotNull(builder.markManualStopReached(1, t0 + 65_000L))
        val undoToken = requireNotNull(builder.markManualStopReached(2, t0 + 50_000L))
        assertEquals(
            t0 + 60_000L,
            builder.buildSummary(t0 + 70_000L, TripEndedBy.DRIVER, 0, 0, 0, 0).stopsReached.first { it.order == 1 }.departedAtMs
        )
        assertTrue(builder.undoManualStopReached(undoToken, t0 + 55_000L))
        assertEquals(
            t0 + 60_000L,
            builder.buildSummary(t0 + 70_000L, TripEndedBy.DRIVER, 0, 0, 0, 0).stopsReached.first { it.order == 1 }.departedAtMs
        )
    }

    @Test
    fun `stop geofence matches PingPolicy 120m arrival radius so 110m sample reaches stop`() {
        assertEquals(
            com.example.domain.PingPolicy.STOP_ARRIVAL_RADIUS_M,
            TripSummaryBuilder.STOP_GEOFENCE_METERS,
            0.001
        )
        val stopLat = 28.6000
        val stopLng = 77.3000
        val stops = listOf(BusStop(order = 1, stopName = "Stop 120m", lat = stopLat, lng = stopLng))
        // ~0.00099 deg latitude ≈ 110m; ~0.00122 deg latitude ≈ 135m
        val dist110 = com.example.domain.PingPolicy.haversineMeters(stopLat + 0.00099, stopLng, stopLat, stopLng)
        val dist135 = com.example.domain.PingPolicy.haversineMeters(stopLat + 0.00122, stopLng, stopLat, stopLng)
        assertTrue("Expected ~110m, got $dist110", dist110 in 101.0..119.0)
        assertTrue("Expected ~135m, got $dist135", dist135 > 121.0)

        val outsideBuilder = TripSummaryBuilder()
        outsideBuilder.reset("org1", "bus_07", "T6", "d1", RouteShift.MORNING, t0, stops)
        assertTrue(outsideBuilder.onLocationSample(LocationSample(stopLat + 0.00122, stopLng, 10.0, null, null, t0 + 10_000L)))
        assertTrue(outsideBuilder.reachedStopOrderSet().isEmpty())

        val insideBuilder = TripSummaryBuilder()
        insideBuilder.reset("org1", "bus_07", "T7", "d1", RouteShift.MORNING, t0, stops)
        assertTrue(insideBuilder.onLocationSample(LocationSample(stopLat + 0.00099, stopLng, 10.0, null, null, t0 + 10_000L)))
        assertEquals(setOf(1), insideBuilder.reachedStopOrderSet())
    }
}
