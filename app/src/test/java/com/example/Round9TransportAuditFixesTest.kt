package com.example

import com.example.domain.StopEtaAndSafetyEngine
import com.example.domain.VehicleLogAnalytics
import com.example.ui.design.UiPreferencesStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Round9TransportAuditFixesTest {

    @Test
    fun parseAmountDoesNotMisclassifyDieselPetrolFullAsLitresAndHandlesCombinedEntry() {
        val dieselRupees = VehicleLogAnalytics.parseAmount("500 diesel", "FUEL")
        assertEquals(0.0, dieselRupees.litres, 0.01)
        assertEquals(500.0, dieselRupees.rupees, 0.01)

        val petrolRupees = VehicleLogAnalytics.parseAmount("1200 petrol bill", "FUEL")
        assertEquals(0.0, petrolRupees.litres, 0.01)
        assertEquals(1200.0, petrolRupees.rupees, 0.01)

        val combined = VehicleLogAnalytics.parseAmount("20L ₹1800", "FUEL")
        assertEquals(20.0, combined.litres, 0.01)
        assertEquals(1800.0, combined.rupees, 0.01)

        val summary = VehicleLogAnalytics.summarize(
            listOf(
                UiPreferencesStore.DriverVehicleLogEntry("1", "2026-12-28 08:00", "FUEL", "10000", "20L ₹1800", "Diesel full"),
                UiPreferencesStore.DriverVehicleLogEntry("2", "2026-12-28 18:00", "FUEL", "10200", "500 diesel", "Top-up"),
            )
        )
        assertEquals(20.0, summary.totalFuelLitres, 0.01)
        assertEquals(2300.0, summary.totalFuelRupees, 0.01)
        assertEquals(10.0, summary.estimatedKmPerLitre ?: 0.0, 0.01)
        assertEquals(2300.0, summary.totalExpenseAmount, 0.01)
    }

    @Test
    fun safetyReadinessDoesNotAwardFullChecksScoreWhenZeroDocsConfigured() {
        val unset = StopEtaAndSafetyEngine.computeSafetyReadiness(
            validChecks = 0,
            totalChecks = 0,
            routeCount = 1,
            stopsCount = 4,
            sweepComplete = true,
        )
        assertEquals(40, unset.scorePct)
        assertTrue(unset.checksTotal == 0)
    }
}
