package com.example

import com.example.data.AppConfigState
import com.example.data.TransportSyncedPolicy
import com.example.domain.VehicleLogAnalytics
import com.example.ui.design.UiPreferencesStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransportRoundTASecurityAndCsvTest {

    @Test
    fun `T-A safe defaults disable bus contract v11 driver game and dispatch chat`() {
        assertFalse(AppConfigState.DEFAULT_BUS_CONTRACT_V11_ENABLED)
        assertFalse(AppConfigState().busContractV11Enabled)

        val defaultPolicy = TransportSyncedPolicy()
        assertFalse("Driver offline game must default to false", defaultPolicy.allowTransportOfflineGame)
        assertFalse("Transport dispatch chat must default to false", defaultPolicy.allowTransportCommunityChat)
        assertTrue("Pre-trip checklists stay enabled by default", defaultPolicy.studyToolsEnabled)
    }

    @Test
    fun `T-A CSV export adds UTF-8 BOM escapes quotes and neutralizes formula injection`() {
        val entries = listOf(
            UiPreferencesStore.DriverVehicleLogEntry("1", "2026-12-28 07:30", "FUEL", "12000", "=SUM(A1:A2)", "+alert \"quoted\""),
            UiPreferencesStore.DriverVehicleLogEntry("2", "2026-12-28 08:00", "TOLL", "12010", "-50", "@cmd"),
            UiPreferencesStore.DriverVehicleLogEntry("3", "2026-12-28 08:15", "INCIDENT", "12015", "\t123", "\rnote")
        )
        val csv = VehicleLogAnalytics.buildCsvReport("=Bus 01", entries)
        assertTrue("CSV must start with UTF-8 BOM", csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("\"'=Bus 01\""))
        assertTrue(csv.contains("\"'=SUM(A1:A2)\""))
        assertTrue(csv.contains("\"'+alert \"\"quoted\"\"\""))
        assertTrue(csv.contains("\"'-50\""))
        assertTrue(csv.contains("\"'@cmd\""))
        assertTrue(csv.contains("\"'\t123\""))
        assertTrue(csv.contains("\"'\rnote\""))
        // Split on '\n' because entry 3 intentionally contains an embedded '\r' inside quotes.
        assertEquals(4, csv.split('\n').size)
    }
}
