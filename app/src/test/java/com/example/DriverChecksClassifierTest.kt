package com.example

import com.example.domain.DriverCheckType
import com.example.domain.DriverChecksClassifier
import com.example.domain.ExpirySeverity
import com.example.domain.IstDate
import com.example.domain.IstDateClassifier
import com.example.model.DriverChecks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DriverChecksClassifierTest {

    private val nowMs =
        IstDateClassifier.daysBetween(IstDate(1970, 1, 1), IstDate(2026, 12, 12)) * 86_400_000L +
            9L * 3600_000L

    @Test
    fun `null checks returns empty list and invalid ISO dates are ignored`() {
        assertTrue(DriverChecksClassifier.classifyAll(null, nowMs).isEmpty())
        assertTrue(
            DriverChecksClassifier.classifyAll(
                DriverChecks(licenseExpiry = "12-12-2026", medicalExpiry = "invalid"),
                nowMs
            ).isEmpty()
        )
    }

    @Test
    fun `valid expiring soon and expired driver dates classify in IST`() {
        val checks = DriverChecks(
            licenseExpiry = "2028-06-15",
            medicalExpiry = "2026-12-12", // today -> 0 days -> EXPIRING_SOON
            policeVerificationExpiry = "2026-12-22", // 10 days -> EXPIRING_SOON
            trainingExpiry = "2026-12-01" // past -> EXPIRED
        )
        val result = DriverChecksClassifier.classifyAll(checks, nowMs)
        assertEquals(4, result.size)

        assertEquals(DriverCheckType.LICENSE, result[0].type)
        assertEquals(ExpirySeverity.VALID, result[0].severity)

        assertEquals(DriverCheckType.MEDICAL, result[1].type)
        assertEquals(ExpirySeverity.EXPIRING_SOON, result[1].severity)
        assertEquals(0, result[1].daysDelta)

        assertEquals(DriverCheckType.POLICE_VERIFICATION, result[2].type)
        assertEquals(ExpirySeverity.EXPIRING_SOON, result[2].severity)
        assertEquals(10, result[2].daysDelta)

        assertEquals(DriverCheckType.TRAINING, result[3].type)
        assertEquals(ExpirySeverity.EXPIRED, result[3].severity)
    }
}
