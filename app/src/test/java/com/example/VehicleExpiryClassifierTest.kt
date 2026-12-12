package com.example

import com.example.domain.ExpirySeverity
import com.example.domain.IstDate
import com.example.domain.IstDateClassifier
import com.example.domain.VehicleCheckType
import com.example.domain.VehicleExpiryClassifier
import com.example.model.VehicleChecks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VehicleExpiryClassifierTest {

    // 2026-12-12 12:00 IST
    private val nowMs: Long =
        IstDateClassifier.daysBetween(IstDate(1970, 1, 1), IstDate(2026, 12, 12)) * 86_400_000L +
            6L * 3600_000L + 30L * 60_000L

    @Test
    fun `classifies expired expiring soon and valid accurately`() {
        val expired = VehicleExpiryClassifier.classifyDate(VehicleCheckType.PUC, "2026-12-11", nowMs)!!
        assertEquals(ExpirySeverity.EXPIRED, expired.severity)
        assertEquals(-1, expired.daysDelta)

        val today = VehicleExpiryClassifier.classifyDate(VehicleCheckType.FITNESS, "2026-12-12", nowMs)!!
        assertEquals(ExpirySeverity.EXPIRING_SOON, today.severity)
        assertEquals(0, today.daysDelta)

        val day30 = VehicleExpiryClassifier.classifyDate(VehicleCheckType.PERMIT, "2027-01-11", nowMs)!!
        assertEquals(ExpirySeverity.EXPIRING_SOON, day30.severity)
        assertEquals(30, day30.daysDelta)

        val day31 = VehicleExpiryClassifier.classifyDate(VehicleCheckType.INSURANCE, "2027-01-12", nowMs)!!
        assertEquals(ExpirySeverity.VALID, day31.severity)
        assertEquals(31, day31.daysDelta)
    }

    @Test
    fun `hides missing and invalid dates`() {
        assertNull(VehicleExpiryClassifier.classifyDate(VehicleCheckType.PUC, null, nowMs))
        assertNull(VehicleExpiryClassifier.classifyDate(VehicleCheckType.PUC, "  ", nowMs))
        assertNull(VehicleExpiryClassifier.classifyDate(VehicleCheckType.PUC, "2026-02-30", nowMs))

        val list = VehicleExpiryClassifier.classifyAll(
            VehicleChecks(
                insuranceExpiry = "2027-05-01",
                fitnessExpiry = null,
                pucExpiry = "invalid",
                permitExpiry = "2026-12-20"
            ),
            nowMs
        )
        assertEquals(2, list.size)
        assertEquals(VehicleCheckType.INSURANCE, list[0].type)
        assertEquals(VehicleCheckType.PERMIT, list[1].type)
    }
}
