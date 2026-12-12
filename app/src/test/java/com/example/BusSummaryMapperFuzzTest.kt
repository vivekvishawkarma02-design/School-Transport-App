package com.example

import com.example.domain.BusSummaryMapper
import com.example.model.BusContractCaps
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BusSummaryMapperFuzzTest {

    @Test
    fun `fuzz 350 random malformed payloads never throws and always obeys caps`() {
        val rng = Random(42)
        repeat(350) { iteration ->
            val payload = if (rng.nextInt(10) == 0) null else randomMap(rng, depth = 0)
            val result = BusSummaryMapper.map(
                documentId = "fuzz_doc_$iteration",
                raw = payload,
                fallbackOrgId = "fuzz_org"
            )
            assertTrue(result.bus.driverUids.size <= BusContractCaps.MAX_DRIVER_UIDS)
            assertTrue(result.bus.routes.size <= BusContractCaps.MAX_ROUTES)
            assertTrue(result.bus.totalStops <= BusContractCaps.MAX_STOPS_PER_BUS)
            assertTrue(result.bus.totalStudents <= BusContractCaps.MAX_STUDENTS_PER_BUS)
            result.bus.routes.flatMap { it.stops }.flatMap { it.students }.forEach { student ->
                val url = student.photoUrl
                if (url != null) {
                    assertTrue(url.startsWith("https://", ignoreCase = true))
                }
                val gc = student.guardianCount
                if (gc != null) {
                    assertTrue(gc >= 0)
                }
            }
        }
    }

    private fun randomMap(rng: Random, depth: Int): Map<String, Any?> {
        val keys = listOf(
            "schemaVersion", "orgId", "schoolId", "schoolDisplayName", "busKey",
            "busName", "busNumber", "driverUids", "status", "updatedAtMs",
            "publishedAtMs", "summaryHash", "truncated", "lastLinkCode",
            "routes", "vehicleChecks", "routeName", "shift", "stops",
            "order", "stopName", "plannedTime", "students", "childKey",
            "childName", "className", "section", "rollNo", "photoUrl",
            "guardianCount", "insuranceExpiry", "fitnessExpiry", "pucExpiry", "permitExpiry"
        )
        val map = LinkedHashMap<String, Any?>()
        val count = rng.nextInt(1, 14)
        repeat(count) {
            val k = keys[rng.nextInt(keys.size)]
            map[k] = randomValue(rng, depth + 1)
        }
        return map
    }

    private fun randomValue(rng: Random, depth: Int): Any? {
        if (depth > 4) return randomScalar(rng)
        return when (rng.nextInt(7)) {
            0 -> null
            1 -> randomScalar(rng)
            2 -> (0..rng.nextInt(6)).map { randomValue(rng, depth + 1) }
            3 -> randomMap(rng, depth + 1)
            else -> randomScalar(rng)
        }
    }

    private fun randomScalar(rng: Random): Any? = when (rng.nextInt(10)) {
        0 -> null
        1 -> rng.nextInt(-5000, 5000)
        2 -> rng.nextLong(-100_000L, 2_000_000_000_000L)
        3 -> if (rng.nextBoolean()) Double.NaN else rng.nextDouble(-100.0, 100.0)
        4 -> rng.nextBoolean()
        5 -> listOf("ACTIVE", "INACTIVE", "MORNING", "EVENING", "BOTH", "25:99", "07:30", "2026-02-30", "2027-05-01")[rng.nextInt(9)]
        6 -> listOf("http://bad.test/a.png", "https://good.test/a.png", "javascript:alert(1)", "   ", "")[rng.nextInt(5)]
        else -> "str_${rng.nextInt(1000)}"
    }
}
