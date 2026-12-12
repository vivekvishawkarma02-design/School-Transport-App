package com.example

import com.example.domain.IstDate
import com.example.domain.IstDateClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IstDateClassifierTest {

    @Test
    fun `converts UTC timestamp near midnight across IST boundary correctly`() {
        // 2026-12-12 18:45:00 UTC -> 2026-12-13 00:15:00 IST
        val utcMillis = 1797101100_000L
        val date = IstDateClassifier.epochMsToIstDate(utcMillis)
        assertEquals(IstDate(2026, 12, 13), date)
    }

    @Test
    fun `validates leap year dates strictly`() {
        assertEquals(IstDate(2024, 2, 29), IstDateClassifier.parseIsoDateOrNull("2024-02-29"))
        assertNull(IstDateClassifier.parseIsoDateOrNull("2025-02-29"))
        assertNull(IstDateClassifier.parseIsoDateOrNull("2026-04-31"))
        assertNull(IstDateClassifier.parseIsoDateOrNull("bad-date"))
    }

    @Test
    fun `detects 48h staleness accurately`() {
        val now = 1_765_500_000_000L
        assertFalse(IstDateClassifier.isStale48h(now - 47L * 3600_000L, now))
        assertFalse(IstDateClassifier.isStale48h(now - 48L * 3600_000L, now))
        assertTrue(IstDateClassifier.isStale48h(now - 48L * 3600_000L - 1L, now))
        assertFalse(IstDateClassifier.isStale48h(null, now))
    }

    @Test
    fun `formats Today and Yesterday in IST`() {
        // 2026-12-12 10:00 IST = 2026-12-12 04:30 UTC
        // Compute exact epoch via known reference: 2026-12-12 00:00 UTC
        val day0Utc = IstDateClassifier.daysBetween(IstDate(1970, 1, 1), IstDate(2026, 12, 12)) * 86_400_000L
        val now = day0Utc + 4L * 3600_000L + 30L * 60_000L // 10:00 IST
        val sameDay = IstDateClassifier.formatLastUpdated(now - 60 * 60_000L, now)
        assertEquals("Today, 09:00 IST", sameDay.formattedTextEn)
        assertEquals("आज, 09:00 IST", sameDay.formattedTextHi)

        val yesterday = IstDateClassifier.formatLastUpdated(now - 24 * 3600_000L, now)
        assertEquals("Yesterday, 10:00 IST", yesterday.formattedTextEn)
        assertEquals("कल, 10:00 IST", yesterday.formattedTextHi)
    }
}
