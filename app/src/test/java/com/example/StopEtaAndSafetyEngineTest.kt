package com.example

import com.example.domain.DelayReasonPreset
import com.example.domain.PostTripSweepState
import com.example.domain.StopEtaAndSafetyEngine
import com.example.domain.VehicleLogAnalytics
import com.example.model.BusTripSummary
import com.example.model.RouteShift
import com.example.model.TripEndedBy
import com.example.ui.components.RouteTimelineHelper
import com.example.ui.design.UiPreferencesStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StopEtaAndSafetyEngineTest {

    @Test
    fun delayPresetsFormatDispatchAlertWithStopContext() {
        val msg = DelayReasonPreset.TRAFFIC_10.buildDispatchMessage("Bus 3", "City Park")
        assertTrue(msg.contains("+10 min"))
        assertTrue(msg.contains("Bus 3"))
        assertTrue(msg.contains("City Park"))
    }

    @Test
    fun postTripSweepRequiresAllFourChecks() {
        val partial = PostTripSweepState(backSeatsClear = true, underSeatsClear = true)
        assertFalse(partial.isComplete)
        assertEquals(2, partial.completedCount)
        assertTrue(partial.buildStamp(isHindi = false).contains("Pending (2/4)"))

        val done = partial.copy(sleepingChildChecked = true, doorsWindowsSecured = true)
        assertTrue(done.isComplete)
        assertTrue(done.buildStamp(isHindi = false).contains("Verified (4/4)"))
    }

    @Test
    fun etaEstimatorHandlesDistanceAndStopFallbackAndHelplinesExist() {
        val etaByDistance = StopEtaAndSafetyEngine.estimateRemainingMinutes(stopsRemaining = 3, distanceKm = 5.0)
        assertTrue(etaByDistance >= 15)
        assertEquals("Arriving", StopEtaAndSafetyEngine.formatEtaChip(0, isHindi = false))
        assertTrue(StopEtaAndSafetyEngine.emergencyHelplines.any { it.number == "1098" && it.dialUri == "tel:1098" })
    }

    @Test
    fun vehicleLogAnalyticsTracksMaintenanceAndTollExpenses() {
        val entries = listOf(
            UiPreferencesStore.DriverVehicleLogEntry("1", "2026-12-27 09:00", "FUEL", "10500", "40", "Diesel"),
            UiPreferencesStore.DriverVehicleLogEntry("2", "2026-12-27 12:00", "MAINTENANCE", "10580", "500", "Wiper"),
            UiPreferencesStore.DriverVehicleLogEntry("3", "2026-12-27 15:00", "TOLL", "10620", "120", "Highway"),
        )
        val summary = VehicleLogAnalytics.summarize(entries)
        assertEquals(120, summary.kmSpan)
        assertEquals(40.0, summary.totalFuelLitres, 0.01)
        assertEquals(500.0, summary.maintenanceTotal, 0.01)
        assertEquals(120.0, summary.tollTotal, 0.01)
        assertEquals(620.0, summary.totalExpenseAmount, 0.01)
        val report = VehicleLogAnalytics.buildExpenseReport("Bus 1", entries)
        assertTrue(report.contains("Maintenance: ₹500"))
        assertTrue(report.contains("Toll/Parking: ₹120"))
    }

    @Test
    fun safetyReadinessComputesWeightedScoreAndFlagsIncompleteItems() {
        val partial = StopEtaAndSafetyEngine.computeSafetyReadiness(
            validChecks = 2,
            totalChecks = 4,
            routeCount = 1,
            stopsCount = 5,
            sweepComplete = false,
        )
        assertEquals(50, partial.scorePct)
        assertFalse(partial.isAllReady)

        val full = StopEtaAndSafetyEngine.computeSafetyReadiness(
            validChecks = 4,
            totalChecks = 4,
            routeCount = 2,
            stopsCount = 8,
            sweepComplete = true,
        )
        assertEquals(100, full.scorePct)
        assertTrue(full.isAllReady)
    }

    @Test
    fun fleetKpiSummaryAggregatesDistanceBoardedAndDropRate() {
        val t1 = BusTripSummary(
            orgId = "org1",
            busKey = "bus1",
            tripId = "tr1",
            driverUid = "d1",
            shift = RouteShift.MORNING,
            date = "2026-12-27",
            startedAtMs = 1000L,
            endedAtMs = 2000L,
            endedBy = TripEndedBy.DRIVER,
            distanceKm = 12.5,
            pingsSent = 10,
            stopsReached = emptyList(),
            boardedCount = 20,
            droppedCount = 19,
            absentCount = 1,
            expireAtMs = 999999L,
        )
        val t2 = t1.copy(tripId = "tr2", distanceKm = 7.5, boardedCount = 10, droppedCount = 8)
        val kpi = RouteTimelineHelper.computeFleetKpiSummary(listOf(t1, t2))
        assertEquals(2, kpi.tripCount)
        assertEquals(20.0, kpi.totalDistanceKm, 0.01)
        assertEquals(30, kpi.totalBoarded)
        assertEquals(90, kpi.dropCompletionPct)
    }
}
