package com.example

import com.example.domain.VehicleLogAnalytics
import com.example.ui.design.UiPreferencesStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Round8VehicleLogAndSafetyTest {

    @Test
    fun parseAmountAndSummarizeHandleUnitSuffixedLitresAndRupeesAccurately() {
        val entries = listOf(
            UiPreferencesStore.DriverVehicleLogEntry("1", "2026-12-27 08:00", "FUEL", "10000", "20L", "Full tank"),
            UiPreferencesStore.DriverVehicleLogEntry("2", "2026-12-28 08:00", "FUEL", "10240", "₹500", "Top-up"),
            UiPreferencesStore.DriverVehicleLogEntry("3", "2026-12-28 10:00", "MAINTENANCE", "10240", "Rs 1,200", "Brake pad"),
            UiPreferencesStore.DriverVehicleLogEntry("4", "2026-12-28 12:00", "TOLL", "10240", "150", "Highway"),
            UiPreferencesStore.DriverVehicleLogEntry("5", "2026-12-28 13:00", "INCIDENT", "10240", "", "Minor puncture"),
        )
        val summary = VehicleLogAnalytics.summarize(entries)
        assertEquals(20.0, summary.totalFuelLitres, 0.01)
        assertEquals(500.0, summary.totalFuelRupees, 0.01)
        assertEquals(240, summary.kmSpan)
        assertNotNull(summary.estimatedKmPerLitre)
        assertEquals(12.0, summary.estimatedKmPerLitre ?: 0.0, 0.01)
        assertEquals(1200.0, summary.maintenanceTotal, 0.01)
        assertEquals(150.0, summary.tollTotal, 0.01)
        assertEquals(1850.0, summary.totalExpenseAmount, 0.01)
        assertEquals(1, summary.incidentCount)

        val csv = VehicleLogAnalytics.buildCsvReport("Bus 07", entries)
        assertTrue("CSV must start with UTF-8 BOM", csv.startsWith("\uFEFFVehicle,Timestamp,Category,OdometerKm,FuelOrAmount,Note"))
        assertTrue(csv.contains("\"20L\""))
        assertTrue(csv.contains("\"Brake pad\""))
    }
}
