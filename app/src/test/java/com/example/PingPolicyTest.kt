package com.example

import com.example.data.AppConfigState
import com.example.domain.DesiredLocationAccuracy
import com.example.domain.LocationSample
import com.example.domain.PingPolicy
import com.example.domain.PingPolicyConfig
import com.example.domain.PingSkipReason
import com.example.model.BusStop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PingPolicyTest {

    private val coordinatedStops = listOf(
        BusStop(order = 1, stopName = "Stop 1", lat = 28.6279, lng = 77.3649),
        BusStop(order = 2, stopName = "Stop 2", lat = 28.6500, lng = 77.3649)
    )

    private val uncoordinatedStops = listOf(
        BusStop(order = 1, stopName = "Stop 1", plannedTime = "07:10", lat = null, lng = null),
        BusStop(order = 2, stopName = "Stop 2", plannedTime = "07:25", lat = null, lng = null)
    )

    @Test
    fun `remote config clamp bounds enforce safe ranges`() {
        assertEquals(20, AppConfigState.clampPingNearSeconds(5))
        assertEquals(300, AppConfigState.clampPingNearSeconds(999))
        assertEquals(60, AppConfigState.clampPingFarSeconds(10))
        assertEquals(600, AppConfigState.clampPingFarSeconds(1200))
        assertEquals(200, AppConfigState.clampNearRadiusM(50))
        assertEquals(3000, AppConfigState.clampNearRadiusM(9000))
        assertEquals(30, AppConfigState.clampTripMaxMinutes(5))
        assertEquals(720, AppConfigState.clampTripMaxMinutes(2000))
    }

    @Test
    fun `near stop switches to HIGH_ACCURACY and near interval, far switches to BALANCED and far interval`() {
        val policy = PingPolicy(
            PingPolicyConfig(pingNearSeconds = 60, pingFarSeconds = 120, nearRadiusM = 1000)
        )
        val t0 = 1_000_000L
        policy.reset(t0)

        // Near stop 1 (~110m north)
        val first = policy.evaluate(
            sample = LocationSample(lat = 28.6289, lng = 77.3649, accuracyM = 15.0, speedMps = 8f, timestampMs = t0),
            routeStops = coordinatedStops,
            isOnline = true,
            canWriteMoreToBudget = true
        )
        assertTrue(first.shouldSend)
        assertTrue(first.isNearStop)
        assertEquals(DesiredLocationAccuracy.HIGH_ACCURACY, first.desiredAccuracy)
        policy.recordPingSent(t0, wasStationary = false)

        // Move ~1.45km west (> 1000m from both stops, ~75 km/h < 120 km/h speed limit)
        val farLng = 77.3500
        val tooSoonForFar = policy.evaluate(
            sample = LocationSample(lat = 28.6289, lng = farLng, accuracyM = 20.0, speedMps = 10f, timestampMs = t0 + 70_000L),
            routeStops = coordinatedStops,
            isOnline = true,
            canWriteMoreToBudget = true
        )
        assertFalse(tooSoonForFar.shouldSend)
        assertFalse(tooSoonForFar.isNearStop)
        assertEquals(DesiredLocationAccuracy.BALANCED, tooSoonForFar.desiredAccuracy)
        assertEquals(PingSkipReason.INTERVAL_NOT_ELAPSED, tooSoonForFar.skipReason)

        // At 125s elapsed, far ping succeeds
        val farDue = policy.evaluate(
            sample = LocationSample(lat = 28.6289, lng = farLng - 0.002, accuracyM = 20.0, speedMps = 10f, timestampMs = t0 + 125_000L),
            routeStops = coordinatedStops,
            isOnline = true,
            canWriteMoreToBudget = true
        )
        assertTrue(farDue.shouldSend)
    }

    @Test
    fun `stops without coordinates use time-only far interval and BALANCED accuracy`() {
        val policy = PingPolicy(PingPolicyConfig(pingNearSeconds = 30, pingFarSeconds = 90))
        val t0 = 2_000_000L
        policy.reset(t0)

        val e1 = policy.evaluate(
            sample = LocationSample(lat = 28.63, lng = 77.36, accuracyM = 12.0, speedMps = 5f, timestampMs = t0),
            routeStops = uncoordinatedStops,
            isOnline = true,
            canWriteMoreToBudget = true
        )
        assertTrue(e1.shouldSend)
        assertFalse(e1.hasStopCoordinates)
        assertEquals(DesiredLocationAccuracy.BALANCED, e1.desiredAccuracy)
        policy.recordPingSent(t0, wasStationary = false)

        // At 45s (< 90s far fallback), must wait
        val e2 = policy.evaluate(
            sample = LocationSample(lat = 28.632, lng = 77.36, accuracyM = 12.0, speedMps = 5f, timestampMs = t0 + 45_000L),
            routeStops = uncoordinatedStops,
            isOnline = true,
            canWriteMoreToBudget = true
        )
        assertFalse(e2.shouldSend)
        assertEquals(PingSkipReason.INTERVAL_NOT_ELAPSED, e2.skipReason)

        // At 92s, sends cleanly
        val e3 = policy.evaluate(
            sample = LocationSample(lat = 28.634, lng = 77.36, accuracyM = 12.0, speedMps = 5f, timestampMs = t0 + 92_000L),
            routeStops = uncoordinatedStops,
            isOnline = true,
            canWriteMoreToBudget = true
        )
        assertTrue(e3.shouldSend)
    }

    @Test
    fun `stationary sends one atStop ping after 3 samples then suppresses until movement resumes`() {
        val policy = PingPolicy(PingPolicyConfig(pingNearSeconds = 30, pingFarSeconds = 60))
        val t0 = 3_000_000L
        policy.reset(t0)

        // Sample 1 sends initial
        val s1 = policy.evaluate(
            LocationSample(lat = 28.6350, lng = 77.3649, accuracyM = 10.0, speedMps = 0.2f, timestampMs = t0),
            coordinatedStops, isOnline = true, canWriteMoreToBudget = true
        )
        assertTrue(s1.shouldSend)
        policy.recordPingSent(t0, wasStationary = false)

        // Sample 2 at 10s (< 20s floor, stationary count = 2)
        val s2 = policy.evaluate(
            LocationSample(lat = 28.63501, lng = 77.3649, accuracyM = 10.0, speedMps = 0.1f, timestampMs = t0 + 10_000L),
            coordinatedStops, isOnline = true, canWriteMoreToBudget = true
        )
        assertFalse(s2.shouldSend)
        assertEquals(PingSkipReason.HARD_RATE_LIMIT_20S, s2.skipReason)

        // Sample 3 at 22s (stationary count = 3 -> emits ONE stationary/atStop ping)
        val s3 = policy.evaluate(
            LocationSample(lat = 28.63502, lng = 77.3649, accuracyM = 10.0, speedMps = 0.1f, timestampMs = t0 + 22_000L),
            coordinatedStops, isOnline = true, canWriteMoreToBudget = true
        )
        assertTrue(s3.shouldSend)
        assertTrue(s3.isStationary)
        assertTrue(s3.atStop)
        policy.recordPingSent(t0 + 22_000L, wasStationary = true)

        // Sample 4 still stationary at +90s -> suppressed!
        val s4 = policy.evaluate(
            LocationSample(lat = 28.63502, lng = 77.3649, accuracyM = 10.0, speedMps = 0.2f, timestampMs = t0 + 90_000L),
            coordinatedStops, isOnline = true, canWriteMoreToBudget = true
        )
        assertFalse(s4.shouldSend)
        assertEquals(PingSkipReason.STATIONARY_SUPPRESSED, s4.skipReason)

        // Sample 5 resumes moving (> 50m away, 8 m/s) at +160s -> sends normally
        val s5 = policy.evaluate(
            LocationSample(lat = 28.6370, lng = 77.3649, accuracyM = 10.0, speedMps = 8f, timestampMs = t0 + 160_000L),
            coordinatedStops, isOnline = true, canWriteMoreToBudget = true
        )
        assertTrue(s5.shouldSend)
        assertFalse(s5.isStationary)
    }

    @Test
    fun `drops accuracy over 100m until 5min fallback and rejects speed jump over 120 kmh`() {
        val policy = PingPolicy(PingPolicyConfig(pingNearSeconds = 20, pingFarSeconds = 60))
        val t0 = 5_000_000L
        policy.reset(t0)

        // Good initial fix
        val init = policy.evaluate(
            LocationSample(lat = 28.6279, lng = 77.3649, accuracyM = 15.0, speedMps = 5f, timestampMs = t0),
            coordinatedStops, isOnline = true, canWriteMoreToBudget = true
        )
        assertTrue(init.shouldSend)
        policy.recordPingSent(t0, wasStationary = false)

        // Unrealistic jump 20km in 10 seconds -> rejected
        val jump = policy.evaluate(
            LocationSample(lat = 28.8079, lng = 77.3649, accuracyM = 15.0, timestampMs = t0 + 10_000L),
            coordinatedStops, isOnline = true, canWriteMoreToBudget = true
        )
        assertFalse(jump.shouldSend)
        assertEquals(PingSkipReason.SPEED_JUMP_REJECTED, jump.skipReason)

        // Poor accuracy (180m) before 5-min window -> dropped
        val poorEarly = policy.evaluate(
            LocationSample(lat = 28.6281, lng = 77.3649, accuracyM = 180.0, timestampMs = t0 + 30_000L),
            coordinatedStops, isOnline = true, canWriteMoreToBudget = true
        )
        assertFalse(poorEarly.shouldSend)
        assertEquals(PingSkipReason.ACCURACY_TOO_POOR, poorEarly.skipReason)

        // After 5+ minutes without good fix, 180m (<= 1000m contract max) is permitted
        val poorFallback = policy.evaluate(
            LocationSample(lat = 28.6285, lng = 77.3649, accuracyM = 180.0, timestampMs = t0 + 310_000L),
            coordinatedStops, isOnline = true, canWriteMoreToBudget = true
        )
        assertTrue(poorFallback.shouldSend)
        assertTrue(poorFallback.isWeakGps)

        // Accuracy > 1000m is ALWAYS dropped
        val overContract = policy.evaluate(
            LocationSample(lat = 28.6286, lng = 77.3649, accuracyM = 1200.0, timestampMs = t0 + 650_000L),
            coordinatedStops, isOnline = true, canWriteMoreToBudget = true
        )
        assertFalse(overContract.shouldSend)
        assertEquals(PingSkipReason.ACCURACY_TOO_POOR, overContract.skipReason)
    }

    @Test
    fun `enforces 20s hard floor offline drop and budget exhaustion`() {
        val policy = PingPolicy(PingPolicyConfig(pingNearSeconds = 20, pingFarSeconds = 60))
        val t0 = 6_000_000L
        policy.reset(t0)

        val e1 = policy.evaluate(
            LocationSample(lat = 28.6279, lng = 77.3649, accuracyM = 10.0, speedMps = 6f, timestampMs = t0),
            coordinatedStops, isOnline = true, canWriteMoreToBudget = true
        )
        assertTrue(e1.shouldSend)
        policy.recordPingSent(t0, wasStationary = false)

        // Budget exhausted overrides
        val budgetHit = policy.evaluate(
            LocationSample(lat = 28.6290, lng = 77.3649, accuracyM = 10.0, speedMps = 6f, timestampMs = t0 + 60_000L),
            coordinatedStops, isOnline = true, canWriteMoreToBudget = false
        )
        assertFalse(budgetHit.shouldSend)
        assertEquals(PingSkipReason.BUDGET_EXHAUSTED, budgetHit.skipReason)

        // Offline drops cleanly
        val offline = policy.evaluate(
            LocationSample(lat = 28.6300, lng = 77.3649, accuracyM = 10.0, speedMps = 6f, timestampMs = t0 + 120_000L),
            coordinatedStops, isOnline = false, canWriteMoreToBudget = true
        )
        assertFalse(offline.shouldSend)
        assertEquals(PingSkipReason.OFFLINE_DROPPED, offline.skipReason)
    }
}
