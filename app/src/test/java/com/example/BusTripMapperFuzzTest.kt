package com.example

import com.example.domain.BusSummaryMapper
import com.example.domain.BusTripMapper
import com.example.model.BusContractCaps
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BusTripMapperFuzzTest {

    @Test
    fun `350 seeded adversarial busTrips and busSummaries payloads never throw and obey caps`() {
        val rng = Random(20261212)
        val weirdValues: List<Any?> = listOf(
            null,
            "",
            "   ",
            "not-a-number",
            "NaN",
            Double.NaN,
            Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY,
            -9999999999L,
            Long.MAX_VALUE,
            0,
            42.75,
            true,
            false,
            emptyList<Any>(),
            emptyMap<String, Any>(),
            mapOf("bad" to "nested")
        )

        repeat(350) { idx ->
            val rawTrip = HashMap<String, Any?>()
            val keys = listOf(
                "orgId", "busKey", "tripId", "driverUid", "shift", "date",
                "startedAtMs", "endedAtMs", "endedBy", "distanceKm", "pingsSent",
                "stopsReached", "boardedCount", "droppedCount", "absentCount", "expireAtMs"
            )
            for (k in keys) {
                if (rng.nextBoolean()) {
                    rawTrip[k] = when {
                        k == "stopsReached" && rng.nextInt(3) == 0 -> List(rng.nextInt(0, 65)) { sIdx ->
                            mapOf(
                                "order" to if (rng.nextBoolean()) sIdx else weirdValues.random(rng),
                                "arrivedAtMs" to weirdValues.random(rng),
                                "departedAtMs" to weirdValues.random(rng)
                            )
                        }
                        k == "endedBy" && rng.nextBoolean() -> listOf("DRIVER", "AUTO_MAX_TIME", "RECOVERY", "BAD").random(rng)
                        else -> weirdValues.random(rng)
                    }
                }
            }
            val parsedTrip = BusTripMapper.map("bus_${idx}_TRIP$idx", rawTrip)
            if (parsedTrip != null) {
                assertTrue(parsedTrip.distanceKm in 0.0..BusTripMapper.MAX_DISTANCE_KM)
                assertTrue(parsedTrip.stopsReached.size <= BusTripMapper.MAX_STOPS_REACHED)
                assertTrue(parsedTrip.boardedCount >= 0)
                assertTrue(parsedTrip.droppedCount >= 0)
                assertTrue(parsedTrip.absentCount >= 0)
                assertTrue(parsedTrip.pingsSent >= 0)
            }

            // Also fuzz BusSummaryMapper with childKeys and driverChecks
            val rawSummary = HashMap<String, Any?>()
            rawSummary["orgId"] = weirdValues.random(rng)
            rawSummary["childKeys"] = if (rng.nextBoolean()) List(rng.nextInt(0, 80)) {
                if (rng.nextBoolean()) "child_$it" else weirdValues.random(rng)
            } else weirdValues.random(rng)
            rawSummary["driverChecks"] = if (rng.nextBoolean()) mapOf(
                "licenseExpiry" to weirdValues.random(rng),
                "medicalExpiry" to weirdValues.random(rng),
                "policeVerificationExpiry" to weirdValues.random(rng),
                "trainingExpiry" to weirdValues.random(rng)
            ) else weirdValues.random(rng)
            val parsedSummary = BusSummaryMapper.map("bus_fuzz_$idx", rawSummary)
            assertTrue(parsedSummary.bus.childKeys.size <= BusContractCaps.MAX_STUDENTS_PER_BUS)
        }
    }
}
