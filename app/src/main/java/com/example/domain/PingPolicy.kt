package com.example.domain

import com.example.data.AppConfigState
import com.example.model.BusStop
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class DesiredLocationAccuracy {
    BALANCED,
    HIGH_ACCURACY
}

enum class PingSkipReason {
    INVALID_SAMPLE,
    NOT_RUNNING,
    BUDGET_EXHAUSTED,
    OFFLINE_DROPPED,
    ACCURACY_TOO_POOR,
    SPEED_JUMP_REJECTED,
    STATIONARY_SUPPRESSED,
    HARD_RATE_LIMIT_20S,
    INTERVAL_NOT_ELAPSED
}

data class LocationSample(
    val lat: Double,
    val lng: Double,
    val accuracyM: Double,
    val speedMps: Float? = null,
    val bearingDeg: Float? = null,
    val timestampMs: Long
) {
    val speedKmh: Double?
        get() = speedMps?.takeIf { it.isFinite() && it >= 0f }?.let { it * 3.6 }
}

data class PingPolicyConfig(
    val pingNearSeconds: Int = AppConfigState.DEFAULT_PING_NEAR_SECONDS,
    val pingFarSeconds: Int = AppConfigState.DEFAULT_PING_FAR_SECONDS,
    val nearRadiusM: Int = AppConfigState.DEFAULT_NEAR_RADIUS_M,
    val tripMaxMinutes: Int = AppConfigState.DEFAULT_TRIP_MAX_MINUTES
) {
    val clampedNearSeconds: Int
        get() = AppConfigState.clampPingNearSeconds(pingNearSeconds.toLong())

    val clampedFarSeconds: Int
        get() = AppConfigState.clampPingFarSeconds(pingFarSeconds.toLong())

    val clampedNearRadiusM: Int
        get() = AppConfigState.clampNearRadiusM(nearRadiusM.toLong())

    val clampedTripMaxMinutes: Int
        get() = AppConfigState.clampTripMaxMinutes(tripMaxMinutes.toLong())

    companion object {
        const val PAID_PLAN_PING_INTERVAL_SECONDS = 120

        fun forResolvedPlan(
            cfg: AppConfigState,
            effectiveTier: com.example.model.VehicleTier,
            planGatingEnabled: Boolean
        ): PingPolicyConfig {
            return if (planGatingEnabled && effectiveTier == com.example.model.VehicleTier.PAID) {
                PingPolicyConfig(
                    pingNearSeconds = PAID_PLAN_PING_INTERVAL_SECONDS,
                    pingFarSeconds = PAID_PLAN_PING_INTERVAL_SECONDS,
                    nearRadiusM = cfg.nearRadiusM,
                    tripMaxMinutes = cfg.tripMaxMinutes
                )
            } else {
                PingPolicyConfig(
                    pingNearSeconds = cfg.pingNearSeconds,
                    pingFarSeconds = cfg.pingFarSeconds,
                    nearRadiusM = cfg.nearRadiusM,
                    tripMaxMinutes = cfg.tripMaxMinutes
                )
            }
        }
    }
}

data class PingPolicyCounters(
    val pingsSent: Int = 0,
    val skippedOffline: Int = 0,
    val skippedInterval: Int = 0,
    val suppressedStationary: Int = 0,
    val skippedRateLimit: Int = 0,
    val droppedPoorAccuracy: Int = 0,
    val droppedSpeedJump: Int = 0,
    val skippedBudgetExhausted: Int = 0
)

data class PingEvaluation(
    val shouldSend: Boolean,
    val skipReason: PingSkipReason? = null,
    val desiredAccuracy: DesiredLocationAccuracy = DesiredLocationAccuracy.BALANCED,
    val isNearStop: Boolean = false,
    val hasStopCoordinates: Boolean = false,
    val nextStopOrder: Int? = null,
    val nearestStopOrder: Int? = null,
    val nearestStopName: String? = null,
    val nearestStopDistanceM: Int? = null,
    val atStop: Boolean = false,
    val isStationary: Boolean = false,
    val isWeakGps: Boolean = false,
    val clampedSpeedKmh: Int? = null,
    val clampedHeadingDeg: Int? = null,
    val clampedAccuracyM: Int = 0,
    val counters: PingPolicyCounters = PingPolicyCounters()
)

/**
 * Pure Kotlin, side-effect-free location sampling and rate-limiting policy.
 * Enforces all cost-control caps cleanly without referencing Android framework APIs.
 */
class PingPolicy(
    private var config: PingPolicyConfig = PingPolicyConfig()
) {
    private var lastEvaluatedTimestampMs: Long = Long.MIN_VALUE
    private var lastAcceptedSample: LocationSample? = null
    private var lastGoodFixOrStartMs: Long = 0L
    private var lastSentAtMs: Long = 0L

    private var stationaryAnchor: LocationSample? = null
    private var consecutiveStationarySamples: Int = 0
    private var stationaryPingEmitted: Boolean = false
    private val reachedStopOrders = mutableSetOf<Int>()

    private var counters = PingPolicyCounters()

    fun updateConfig(newConfig: PingPolicyConfig) {
        config = newConfig
    }

    fun reset(tripStartedAtMs: Long = 0L) {
        lastEvaluatedTimestampMs = Long.MIN_VALUE
        lastAcceptedSample = null
        lastGoodFixOrStartMs = tripStartedAtMs
        lastSentAtMs = 0L
        stationaryAnchor = null
        consecutiveStationarySamples = 0
        stationaryPingEmitted = false
        reachedStopOrders.clear()
        counters = PingPolicyCounters()
    }

    fun restoreResumedState(pingsSent: Int, lastSentAtMs: Long?) {
        counters = counters.copy(pingsSent = pingsSent.coerceAtLeast(0))
        val safeLastSent = lastSentAtMs?.takeIf { it > 0L } ?: 0L
        this.lastSentAtMs = safeLastSent
        if (safeLastSent > 0L) {
            lastGoodFixOrStartMs = safeLastSent
        }
    }

    fun currentCounters(): PingPolicyCounters = counters

    fun evaluate(
        sample: LocationSample,
        routeStops: List<BusStop>,
        isOnline: Boolean,
        canWriteMoreToBudget: Boolean,
        isTripRunning: Boolean = true
    ): PingEvaluation {
        if (!isTripRunning) {
            return PingEvaluation(
                shouldSend = false,
                skipReason = PingSkipReason.NOT_RUNNING,
                counters = counters
            )
        }

        if (!isValidCoordinate(sample.lat, sample.lng) ||
            !sample.accuracyM.isFinite() || sample.accuracyM < 0.0 ||
            sample.timestampMs <= lastEvaluatedTimestampMs
        ) {
            return PingEvaluation(
                shouldSend = false,
                skipReason = PingSkipReason.INVALID_SAMPLE,
                counters = counters
            )
        }
        lastEvaluatedTimestampMs = sample.timestampMs
        if (lastGoodFixOrStartMs <= 0L) {
            lastGoodFixOrStartMs = sample.timestampMs
        }

        val coordinatedStops = routeStops.filter { it.hasCoordinates }
        val hasStopCoordinates = coordinatedStops.isNotEmpty()
        val proximity = computeStopProximity(sample.lat, sample.lng, routeStops)
        val isNearStop = if (hasStopCoordinates && proximity.nearestRemainingDistM != null) {
            proximity.nearestRemainingDistM <= config.clampedNearRadiusM
        } else {
            false
        }
        val desiredAccuracy = if (hasStopCoordinates && isNearStop) {
            DesiredLocationAccuracy.HIGH_ACCURACY
        } else {
            DesiredLocationAccuracy.BALANCED
        }

        // 1. Speed jump rejection (> 120 km/h from last accepted sample)
        val prevAccepted = lastAcceptedSample
        var impliedSpeedKmh: Double? = null
        if (prevAccepted != null) {
            val dtSec = (sample.timestampMs - prevAccepted.timestampMs) / 1000.0
            if (dtSec > 0.0) {
                val distM = haversineMeters(prevAccepted.lat, prevAccepted.lng, sample.lat, sample.lng)
                val speedKmh = (distM / dtSec) * 3.6
                impliedSpeedKmh = speedKmh
                if (speedKmh > MAX_IMPLIED_SPEED_KMH) {
                    counters = counters.copy(droppedSpeedJump = counters.droppedSpeedJump + 1)
                    return PingEvaluation(
                        shouldSend = false,
                        skipReason = PingSkipReason.SPEED_JUMP_REJECTED,
                        desiredAccuracy = desiredAccuracy,
                        isNearStop = isNearStop,
                        hasStopCoordinates = hasStopCoordinates,
                        nextStopOrder = proximity.nextStopOrder,
                        nearestStopOrder = proximity.nearestOverallOrder,
                        nearestStopName = proximity.nearestOverallName,
                        nearestStopDistanceM = proximity.nearestRemainingDistM?.roundToInt(),
                        counters = counters
                    )
                }
            }
        }

        // 2. Accuracy gate (> 100 m dropped unless 5 minutes elapsed without acceptable sample)
        val msWithoutGoodSample = sample.timestampMs - lastGoodFixOrStartMs
        val isWeakGps = sample.accuracyM > MAX_PREFERRED_ACCURACY_M
        if (isWeakGps && msWithoutGoodSample < ACCURACY_FALLBACK_WINDOW_MS) {
            counters = counters.copy(droppedPoorAccuracy = counters.droppedPoorAccuracy + 1)
            return PingEvaluation(
                shouldSend = false,
                skipReason = PingSkipReason.ACCURACY_TOO_POOR,
                desiredAccuracy = desiredAccuracy,
                isNearStop = isNearStop,
                hasStopCoordinates = hasStopCoordinates,
                nextStopOrder = proximity.nextStopOrder,
                nearestStopOrder = proximity.nearestOverallOrder,
                nearestStopName = proximity.nearestOverallName,
                nearestStopDistanceM = proximity.nearestRemainingDistM?.roundToInt(),
                isWeakGps = true,
                counters = counters
            )
        }
        if (sample.accuracyM > MAX_CONTRACT_ACCURACY_M) {
            counters = counters.copy(droppedPoorAccuracy = counters.droppedPoorAccuracy + 1)
            return PingEvaluation(
                shouldSend = false,
                skipReason = PingSkipReason.ACCURACY_TOO_POOR,
                desiredAccuracy = desiredAccuracy,
                isNearStop = isNearStop,
                hasStopCoordinates = hasStopCoordinates,
                nextStopOrder = proximity.nextStopOrder,
                nearestStopOrder = proximity.nearestOverallOrder,
                nearestStopName = proximity.nearestOverallName,
                nearestStopDistanceM = proximity.nearestRemainingDistM?.roundToInt(),
                isWeakGps = true,
                counters = counters
            )
        }

        // Sample passed accuracy + jump validation
        lastAcceptedSample = sample
        if (!isWeakGps) {
            lastGoodFixOrStartMs = sample.timestampMs
        }

        // Track visited stops if within arrival threshold
        proximity.nearestOverallOrder?.let { nearestOrd ->
            val nearestDist = proximity.nearestOverallDistM ?: Double.MAX_VALUE
            if (nearestDist <= STOP_ARRIVAL_RADIUS_M) {
                reachedStopOrders += nearestOrd
            }
        }

        // 3. Stationary detection (< 30 m moved and speed < 2 km/h for >= 3 consecutive samples)
        val anchor = stationaryAnchor
        val reportedOrImpliedSpeedKmh = sample.speedKmh ?: impliedSpeedKmh ?: 0.0
        val movedFromAnchorM = if (anchor != null) {
            haversineMeters(anchor.lat, anchor.lng, sample.lat, sample.lng)
        } else {
            Double.MAX_VALUE
        }
        if (anchor == null ||
            movedFromAnchorM >= STATIONARY_MOVE_THRESHOLD_M ||
            reportedOrImpliedSpeedKmh >= STATIONARY_SPEED_THRESHOLD_KMH
        ) {
            stationaryAnchor = sample
            consecutiveStationarySamples = 1
            stationaryPingEmitted = false
        } else {
            consecutiveStationarySamples++
        }

        val isStationary = consecutiveStationarySamples >= STATIONARY_MIN_SAMPLES
        val nearStopArrival = (proximity.nearestOverallDistM ?: Double.MAX_VALUE) <= STOP_ARRIVAL_RADIUS_M
        val atStop = isStationary || nearStopArrival

        val clampedAcc = sample.accuracyM.roundToInt().coerceIn(0, MAX_CONTRACT_ACCURACY_M.toInt())
        val clampedSpeed = (sample.speedKmh ?: impliedSpeedKmh)?.takeIf { it.isFinite() }
            ?.roundToInt()?.coerceIn(0, MAX_CONTRACT_SPEED_KMH)
        val clampedHeading = sample.bearingDeg?.takeIf { it.isFinite() }
            ?.let { (((it.roundToInt()) % 360) + 360) % 360 }

        fun buildEval(shouldSend: Boolean, reason: PingSkipReason? = null): PingEvaluation =
            PingEvaluation(
                shouldSend = shouldSend,
                skipReason = reason,
                desiredAccuracy = desiredAccuracy,
                isNearStop = isNearStop,
                hasStopCoordinates = hasStopCoordinates,
                nextStopOrder = proximity.nextStopOrder,
                nearestStopOrder = proximity.nearestOverallOrder,
                nearestStopName = proximity.nearestOverallName,
                nearestStopDistanceM = proximity.nearestRemainingDistM?.roundToInt(),
                atStop = atStop,
                isStationary = isStationary,
                isWeakGps = isWeakGps,
                clampedSpeedKmh = clampedSpeed,
                clampedHeadingDeg = clampedHeading,
                clampedAccuracyM = clampedAcc,
                counters = counters
            )

        if (isStationary && stationaryPingEmitted) {
            counters = counters.copy(suppressedStationary = counters.suppressedStationary + 1)
            return buildEval(false, PingSkipReason.STATIONARY_SUPPRESSED)
        }

        // 4. Budget guard (max 600 pings/trip and 1500/bus/day)
        if (!canWriteMoreToBudget) {
            counters = counters.copy(skippedBudgetExhausted = counters.skippedBudgetExhausted + 1)
            return buildEval(false, PingSkipReason.BUDGET_EXHAUSTED)
        }

        // 5. Hard 20-second rate-limit floor (invariant even if stationary ping wants to fire)
        val elapsedSinceLastSentMs = if (lastSentAtMs > 0L) sample.timestampMs - lastSentAtMs else Long.MAX_VALUE
        if (lastSentAtMs > 0L && elapsedSinceLastSentMs < HARD_MIN_WRITE_INTERVAL_MS) {
            counters = counters.copy(skippedRateLimit = counters.skippedRateLimit + 1)
            return buildEval(false, PingSkipReason.HARD_RATE_LIMIT_20S)
        }

        // 6. Near / far interval (or time-only fallback when stops have no coordinates)
        val requiredIntervalMs = when {
            isStationary && !stationaryPingEmitted -> HARD_MIN_WRITE_INTERVAL_MS
            !hasStopCoordinates -> config.clampedFarSeconds * 1000L
            isNearStop -> config.clampedNearSeconds * 1000L
            else -> config.clampedFarSeconds * 1000L
        }

        if (lastSentAtMs > 0L && elapsedSinceLastSentMs < requiredIntervalMs) {
            counters = counters.copy(skippedInterval = counters.skippedInterval + 1)
            return buildEval(false, PingSkipReason.INTERVAL_NOT_ELAPSED)
        }

        // 7. Offline drop: never queue stale pings
        if (!isOnline) {
            counters = counters.copy(skippedOffline = counters.skippedOffline + 1)
            return buildEval(false, PingSkipReason.OFFLINE_DROPPED)
        }

        return buildEval(shouldSend = true, reason = null)
    }

    /**
     * Must be invoked when a write actually succeeds (or is dispatched by repository) so interval timing
     * advances accurately and stationary suppression kicks in after the one stationary/atStop ping.
     */
    fun recordPingSent(timestampMs: Long, wasStationary: Boolean) {
        lastSentAtMs = timestampMs
        lastGoodFixOrStartMs = timestampMs
        counters = counters.copy(pingsSent = counters.pingsSent + 1)
        if (wasStationary) {
            stationaryPingEmitted = true
        }
    }

    fun recordSkippedOfflineExternal() {
        counters = counters.copy(skippedOffline = counters.skippedOffline + 1)
    }

    private data class StopProximity(
        val nextStopOrder: Int?,
        val nearestRemainingDistM: Double?,
        val nearestOverallOrder: Int?,
        val nearestOverallName: String?,
        val nearestOverallDistM: Double?
    )

    private fun computeStopProximity(lat: Double, lng: Double, stops: List<BusStop>): StopProximity {
        if (stops.isEmpty()) return StopProximity(null, null, null, null, null)
        val orderedStops = stops.sortedBy { it.order }
        val coordinated = orderedStops.filter { it.hasCoordinates }
        if (coordinated.isEmpty()) {
            return StopProximity(
                nextStopOrder = orderedStops.firstOrNull()?.order,
                nearestRemainingDistM = null,
                nearestOverallOrder = orderedStops.firstOrNull()?.order,
                nearestOverallName = orderedStops.firstOrNull()?.stopName,
                nearestOverallDistM = null
            )
        }

        var nearestOverall: BusStop? = null
        var nearestOverallDist = Double.MAX_VALUE
        for (stop in coordinated) {
            val stopLat = stop.lat ?: continue
            val stopLng = stop.lng ?: continue
            val d = haversineMeters(lat, lng, stopLat, stopLng)
            if (d < nearestOverallDist) {
                nearestOverallDist = d
                nearestOverall = stop
            }
        }

        val maxVisited = reachedStopOrders.maxOrNull() ?: Int.MIN_VALUE
        val remaining = coordinated.filter { it.order > maxVisited && it.order !in reachedStopOrders }
            .ifEmpty { coordinated }

        var nearestRemaining: BusStop? = null
        var nearestRemainingDist = Double.MAX_VALUE
        for (stop in remaining) {
            val stopLat = stop.lat ?: continue
            val stopLng = stop.lng ?: continue
            val d = haversineMeters(lat, lng, stopLat, stopLng)
            if (d < nearestRemainingDist) {
                nearestRemainingDist = d
                nearestRemaining = stop
            }
        }

        return StopProximity(
            nextStopOrder = (nearestRemaining ?: remaining.firstOrNull())?.order,
            nearestRemainingDistM = nearestRemainingDist.takeIf { it < Double.MAX_VALUE },
            nearestOverallOrder = nearestOverall?.order,
            nearestOverallName = nearestOverall?.stopName,
            nearestOverallDistM = nearestOverallDist.takeIf { it < Double.MAX_VALUE }
        )
    }

    companion object {
        const val HARD_MIN_WRITE_INTERVAL_MS = 20_000L
        const val MAX_PREFERRED_ACCURACY_M = 100.0
        const val MAX_CONTRACT_ACCURACY_M = 1000.0
        const val ACCURACY_FALLBACK_WINDOW_MS = 5L * 60L * 1000L
        const val MAX_IMPLIED_SPEED_KMH = 120.0
        const val MAX_CONTRACT_SPEED_KMH = 150
        const val STATIONARY_MOVE_THRESHOLD_M = 30.0
        const val STATIONARY_SPEED_THRESHOLD_KMH = 2.0
        const val STATIONARY_MIN_SAMPLES = 3
        const val STOP_ARRIVAL_RADIUS_M = 120.0
        private const val EARTH_RADIUS_M = 6_371_000.0

        fun isValidCoordinate(lat: Double, lng: Double): Boolean =
            lat.isFinite() && lng.isFinite() && lat in -90.0..90.0 && lng in -180.0..180.0

        fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLng = Math.toRadians(lng2 - lng1)
            val rLat1 = Math.toRadians(lat1)
            val rLat2 = Math.toRadians(lat2)
            val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
                cos(rLat1) * cos(rLat2) * sin(dLng / 2.0) * sin(dLng / 2.0)
            val c = 2.0 * atan2(sqrt(a), sqrt(max(0.0, 1.0 - a)))
            return EARTH_RADIUS_M * c
        }
    }
}
