package com.example

import com.example.domain.DelayReasonPreset
import com.example.domain.PostTripSweepState
import com.example.domain.StopEtaAndSafetyEngine
import com.example.domain.VehicleLogAnalytics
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
        assertEquals(500.0, summary.maintenanceTotal, 0.01)
        assertEquals(120.0, summary.tollTotal, 0.01)
        assertEquals(660.0, summary.totalExpenseAmount, 0.01)
        val report = VehicleLogAnalytics.buildExpenseReport("Bus 1", entries)
        assertTrue(report.contains("Maintenance: 500.0"))
        assertTrue(report.contains("Toll/Parking: 120.0"))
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
}
