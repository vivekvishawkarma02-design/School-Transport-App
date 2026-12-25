package com.example.domain

import com.example.model.BusStop
import com.example.model.BusTripSummary
import com.example.model.RouteShift
import com.example.model.StopArrivalRecord
import com.example.model.TripEndedBy
import kotlin.math.roundToLong

/**
 * Computes end-of-trip summary metrics incrementally from accepted location samples
 * WITHOUT storing any raw GPS breadcrumbs or coordinate history.
 * Applies accuracy & speed-jump filtering identical to PingPolicy so noisy fixes do not inflate distance.
 */
class TripSummaryBuilder {

    private var orgId: String = ""
    private var busKey: String = ""
    private var tripId: String = ""
    private var driverUid: String = ""
    private var shift: RouteShift = RouteShift.MORNING
    private var startedAtMs: Long = 0L
    private var stops: List<BusStop> = emptyList()
    private var hasStopCoordinates: Boolean = false
    private var isManualMode: Boolean = false

    private var lastAcceptedSample: LocationSample? = null
    private var lastGoodFixOrStartMs: Long = 0L
    private var cumulativeMeters: Double = 0.0

    private val arrivalMap = LinkedHashMap<Int, StopArrivalState>()
    private var currentlyInsideStopOrder: Int? = null

    data class ManualStopUndoToken(
        val stopOrder: Int,
        val createdNewRecord: Boolean,
        val previousActiveStopOrder: Int?,
        val previousDepartedAtMs: Long?,
        val expiresAtMs: Long
    ) {
        fun isExpired(nowMs: Long): Boolean = nowMs > expiresAtMs
    }

    private data class StopArrivalState(
        val order: Int,
        val arrivedAtMs: Long,
        var departedAtMs: Long? = null
    )

    fun reset(
        orgId: String,
        busKey: String,
        tripId: String,
        driverUid: String,
        shift: RouteShift,
        startedAtMs: Long,
        stops: List<BusStop>,
        isManualMode: Boolean = false
    ) {
        this.orgId = orgId
        this.busKey = busKey
        this.tripId = tripId
        this.driverUid = driverUid
        this.shift = shift
        this.startedAtMs = startedAtMs
        this.stops = stops.sortedBy { it.order }
        this.hasStopCoordinates = this.stops.any { it.hasCoordinates }
        this.isManualMode = isManualMode
        this.lastAcceptedSample = null
        this.lastGoodFixOrStartMs = startedAtMs
        this.cumulativeMeters = 0.0
        this.arrivalMap.clear()
        this.currentlyInsideStopOrder = null
    }

    /**
     * Ingests a raw LocationSample, filtering invalid coordinates, speed jumps (> 120 km/h),
     * and poor accuracy (> 100 m unless 5 minutes without a good fix, never > 1000 m).
     * Returns true if the sample was accepted into summary metrics.
     */
    fun onLocationSample(sample: LocationSample): Boolean {
        if (!PingPolicy.isValidCoordinate(sample.lat, sample.lng) ||
            !sample.accuracyM.isFinite() || sample.accuracyM < 0.0 ||
            sample.accuracyM > PingPolicy.MAX_CONTRACT_ACCURACY_M
        ) {
            return false
        }

        val prev = lastAcceptedSample
        if (prev != null && sample.timestampMs <= prev.timestampMs) {
            return false
        }

        val distFromPrevM = if (prev != null) {
            val dtSec = (sample.timestampMs - prev.timestampMs) / 1000.0
            val distM = PingPolicy.haversineMeters(prev.lat, prev.lng, sample.lat, sample.lng)
            if (dtSec > 0.0) {
                val speedKmh = (distM / dtSec) * 3.6
                if (speedKmh > PingPolicy.MAX_IMPLIED_SPEED_KMH) {
                    return false
                }
            }
            distM
        } else {
            0.0
        }

        val msSinceGood = sample.timestampMs - lastGoodFixOrStartMs
        val isWeak = sample.accuracyM > PingPolicy.MAX_PREFERRED_ACCURACY_M
        if (isWeak && msSinceGood < PingPolicy.ACCURACY_FALLBACK_WINDOW_MS) {
            return false
        }

        if (prev != null) {
            cumulativeMeters += distFromPrevM
        }
        lastAcceptedSample = sample
        if (!isWeak) {
            lastGoodFixOrStartMs = sample.timestampMs
        }

        updateStopArrivals(sample)
        return true
    }

    private fun updateStopArrivals(sample: LocationSample) {
        if (!hasStopCoordinates) return
        var matchingStop: BusStop? = null
        var bestDist = Double.MAX_VALUE
        for (stop in stops) {
            if (!stop.hasCoordinates) continue
            val stopLat = stop.lat ?: continue
            val stopLng = stop.lng ?: continue
            val d = PingPolicy.haversineMeters(sample.lat, sample.lng, stopLat, stopLng)
            if (d <= STOP_GEOFENCE_METERS && d < bestDist) {
                bestDist = d
                matchingStop = stop
            }
        }

        val activeOrder = currentlyInsideStopOrder
        if (activeOrder != null && matchingStop?.order != activeOrder) {
            arrivalMap[activeOrder]?.let { state ->
                val existingDepartedAtMs = state.departedAtMs
                if (existingDepartedAtMs == null || sample.timestampMs > existingDepartedAtMs) {
                    state.departedAtMs = sample.timestampMs
                }
            }
            currentlyInsideStopOrder = null
        }

        if (matchingStop != null) {
            val order = matchingStop.order
            if (order !in arrivalMap && arrivalMap.size < MAX_STOPS_REACHED) {
                arrivalMap[order] = StopArrivalState(
                    order = order,
                    arrivedAtMs = sample.timestampMs,
                    departedAtMs = null
                )
            }
            currentlyInsideStopOrder = order
        }
    }

    fun markManualStopReached(stopOrder: Int, nowMs: Long): ManualStopUndoToken? {
        if (!isManualMode) return null
        if (stops.none { it.order == stopOrder }) return null

        val prevOrder = currentlyInsideStopOrder?.takeIf { it != stopOrder }
        val prevState = prevOrder?.let { arrivalMap[it] }
        val prevDepartedBefore = prevState?.departedAtMs
        if (prevState != null && (prevDepartedBefore == null || nowMs > prevDepartedBefore)) {
            prevState.departedAtMs = nowMs
        }

        val existing = arrivalMap[stopOrder]
        val createdNew = if (existing == null && arrivalMap.size < MAX_STOPS_REACHED) {
            arrivalMap[stopOrder] = StopArrivalState(
                order = stopOrder,
                arrivedAtMs = nowMs,
                departedAtMs = null
            )
            true
        } else {
            false
        }
        currentlyInsideStopOrder = stopOrder
        return ManualStopUndoToken(
            stopOrder = stopOrder,
            createdNewRecord = createdNew,
            previousActiveStopOrder = prevOrder,
            previousDepartedAtMs = prevDepartedBefore,
            expiresAtMs = nowMs + MANUAL_STOP_UNDO_WINDOW_MS
        )
    }

    fun undoManualStopReached(token: ManualStopUndoToken, nowMs: Long): Boolean {
        if (!isManualMode || token.isExpired(nowMs)) return false
        if (token.createdNewRecord) {
            arrivalMap.remove(token.stopOrder)
        }
        val prevOrder = token.previousActiveStopOrder
        if (prevOrder != null) {
            arrivalMap[prevOrder]?.departedAtMs = token.previousDepartedAtMs
        }
        currentlyInsideStopOrder = prevOrder
        return true
    }

    fun reachedStopOrderSet(): Set<Int> = arrivalMap.keys.toSet()

    fun currentDistanceKm(): Double {
        if (isManualMode) return 0.0
        val km = (cumulativeMeters / 1000.0).coerceIn(0.0, MAX_DISTANCE_KM)
        return (km * 10.0).roundToLong() / 10.0
    }

    fun currentStopsReached(): List<StopArrivalRecord> {
        if (!isManualMode && !hasStopCoordinates) return emptyList()
        return arrivalMap.values
            .take(MAX_STOPS_REACHED)
            .map { StopArrivalRecord(order = it.order, arrivedAtMs = it.arrivedAtMs, departedAtMs = it.departedAtMs) }
            .sortedBy { it.arrivedAtMs }
    }

    fun buildSummary(
        endedAtMs: Long,
        endedBy: TripEndedBy,
        pingsSent: Int,
        boardedCount: Int,
        droppedCount: Int,
        absentCount: Int,
        unmarkedCount: Int = 0,
        pendingDropCount: Int = 0,
        maxStudentCount: Int = com.example.model.BusContractCaps.MAX_STUDENTS_PER_BUS_V11
    ): BusTripSummary {
        val safeEnded = endedAtMs.coerceAtLeast(startedAtMs)
        val dateIso = IstDateClassifier.epochMsToIstDate(startedAtMs.coerceAtLeast(1L)).toIsoString()
        val normalizedShift = if (shift == RouteShift.EVENING) RouteShift.EVENING else RouteShift.MORNING
        val countCap = maxStudentCount.coerceIn(0, com.example.model.BusContractCaps.MAX_STUDENTS_PER_BUS_V11)
        return BusTripSummary(
            orgId = orgId,
            busKey = busKey,
            tripId = tripId,
            driverUid = driverUid,
            shift = normalizedShift,
            date = dateIso,
            startedAtMs = startedAtMs,
            endedAtMs = safeEnded,
            endedBy = endedBy,
            distanceKm = currentDistanceKm(),
            pingsSent = pingsSent.coerceAtLeast(0),
            stopsReached = currentStopsReached(),
            boardedCount = boardedCount.coerceIn(0, countCap),
            droppedCount = droppedCount.coerceIn(0, countCap),
            absentCount = absentCount.coerceIn(0, countCap),
            expireAtMs = IstDateClassifier.expireAtMsFromEpochPlusDays(safeEnded, 8),
            isPendingUpload = true,
            hasStopCoordinates = hasStopCoordinates,
            unmarkedCount = unmarkedCount.coerceAtLeast(0),
            pendingDropCount = pendingDropCount.coerceAtLeast(0)
        )
    }

    companion object {
        const val STOP_GEOFENCE_METERS = PingPolicy.STOP_ARRIVAL_RADIUS_M
        const val MAX_DISTANCE_KM = 500.0
        const val MAX_STOPS_REACHED = 40
        const val MANUAL_STOP_UNDO_WINDOW_MS = 120_000L

        fun buildRecoverySummary(
            orgId: String,
            busKey: String,
            tripId: String,
            driverUid: String,
            shift: RouteShift,
            startedAtMs: Long,
            endedAtMs: Long,
            pingsSent: Int
        ): BusTripSummary {
            val safeEnded = endedAtMs.coerceAtLeast(startedAtMs)
            val dateIso = IstDateClassifier.epochMsToIstDate(startedAtMs.coerceAtLeast(1L)).toIsoString()
            val normalizedShift = if (shift == RouteShift.EVENING) RouteShift.EVENING else RouteShift.MORNING
            return BusTripSummary(
                orgId = orgId,
                busKey = busKey,
                tripId = tripId,
                driverUid = driverUid,
                shift = normalizedShift,
                date = dateIso,
                startedAtMs = startedAtMs,
                endedAtMs = safeEnded,
                endedBy = TripEndedBy.RECOVERY,
                distanceKm = 0.0,
                pingsSent = pingsSent.coerceAtLeast(0),
                stopsReached = emptyList(),
                boardedCount = 0,
                droppedCount = 0,
                absentCount = 0,
                expireAtMs = IstDateClassifier.expireAtMsFromEpochPlusDays(safeEnded, 8),
                isPendingUpload = true,
                hasStopCoordinates = false
            )
        }
    }
}
