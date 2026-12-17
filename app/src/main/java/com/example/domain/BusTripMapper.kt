package com.example.domain

import com.example.model.BusContractCaps
import com.example.model.BusTripSummary
import com.example.model.RouteShift
import com.example.model.StopArrivalRecord
import com.example.model.TripEndedBy
import com.google.firebase.Timestamp

/**
 * Tolerant mapper for organisations/{orgId}/busTrips/{busKey}_{tripId}.
 * Every field is optional on read; malformed types never throw.
 */
object BusTripMapper {

    const val MAX_STOPS_REACHED = 40
    const val MAX_DISTANCE_KM = 500.0

    fun map(
        documentId: String,
        raw: Map<String, Any?>?,
        fallbackOrgId: String = "",
        fallbackBusKey: String = ""
    ): BusTripSummary? {
        if (raw == null) return null

        val orgId = coerceString(raw["orgId"])?.takeIf { it.isNotEmpty() } ?: fallbackOrgId
        val busKey = coerceString(raw["busKey"])?.takeIf { it.isNotEmpty() }
            ?: inferBusKeyFromDocId(documentId, fallbackBusKey)
        val tripId = coerceString(raw["tripId"])?.takeIf { it.isNotEmpty() }
            ?: inferTripIdFromDocId(documentId, busKey)
        if (tripId.isBlank() && busKey.isBlank()) return null

        val driverUid = coerceString(raw["driverUid"]).orEmpty()
        val shift = when (coerceString(raw["shift"])?.uppercase()) {
            "MORNING" -> RouteShift.MORNING
            "EVENING" -> RouteShift.EVENING
            "BOTH" -> RouteShift.BOTH
            else -> RouteShift.BOTH
        }
        val startedAtMs = coerceNonNegativeLong(raw["startedAtMs"]) ?: 0L
        val endedAtMs = coerceNonNegativeLong(raw["endedAtMs"]) ?: startedAtMs
        val date = coerceString(raw["date"])?.takeIf { IstDateClassifier.parseIsoDateOrNull(it) != null }
            ?: if (startedAtMs > 0L) IstDateClassifier.epochMsToIstDate(startedAtMs).toIsoString() else ""
        val endedBy = when (coerceString(raw["endedBy"])?.uppercase()) {
            "AUTO_MAX_TIME" -> TripEndedBy.AUTO_MAX_TIME
            "RECOVERY" -> TripEndedBy.RECOVERY
            else -> TripEndedBy.DRIVER
        }
        val distanceKm = (coerceFiniteDouble(raw["distanceKm"]) ?: 0.0)
            .coerceIn(0.0, MAX_DISTANCE_KM)
        val pingsSent = (coerceInt(raw["pingsSent"]) ?: 0).coerceAtLeast(0)
        val stopsReached = parseStopsReached(raw["stopsReached"])
        val maxCount = BusContractCaps.MAX_STUDENTS_PER_BUS_V11
        val boardedCount = (coerceInt(raw["boardedCount"]) ?: 0).coerceIn(0, maxCount)
        val droppedCount = (coerceInt(raw["droppedCount"]) ?: 0).coerceIn(0, maxCount)
        val absentCount = (coerceInt(raw["absentCount"]) ?: 0).coerceIn(0, maxCount)
        val expireAtMs = coerceNonNegativeLong(raw["expireAtMs"]) ?: 0L

        return BusTripSummary(
            orgId = orgId,
            busKey = busKey,
            tripId = tripId,
            driverUid = driverUid,
            shift = shift,
            date = date,
            startedAtMs = startedAtMs,
            endedAtMs = endedAtMs.coerceAtLeast(startedAtMs),
            endedBy = endedBy,
            distanceKm = Math.round(distanceKm * 10.0) / 10.0,
            pingsSent = pingsSent,
            stopsReached = stopsReached,
            boardedCount = boardedCount,
            droppedCount = droppedCount,
            absentCount = absentCount,
            expireAtMs = expireAtMs,
            isPendingUpload = false,
            hasStopCoordinates = stopsReached.isNotEmpty()
        )
    }

    private fun parseStopsReached(raw: Any?): List<StopArrivalRecord> {
        val list = raw as? List<*> ?: return emptyList()
        val parsed = mutableListOf<StopArrivalRecord>()
        for (item in list) {
            if (parsed.size >= MAX_STOPS_REACHED) break
            val map = item as? Map<*, *> ?: continue
            val order = coerceInt(map["order"]) ?: continue
            if (order < 0) continue
            val arrivedAtMs = coerceNonNegativeLong(map["arrivedAtMs"]) ?: continue
            val departedAtMs = coerceNonNegativeLong(map["departedAtMs"])
                ?.takeIf { it >= arrivedAtMs }
            parsed += StopArrivalRecord(
                order = order,
                arrivedAtMs = arrivedAtMs,
                departedAtMs = departedAtMs
            )
        }
        return parsed.sortedBy { it.arrivedAtMs }
    }

    private fun inferBusKeyFromDocId(docId: String, fallbackBusKey: String): String {
        if (fallbackBusKey.isNotBlank()) return fallbackBusKey
        val idx = docId.lastIndexOf('_')
        return if (idx > 0) docId.substring(0, idx) else ""
    }

    private fun inferTripIdFromDocId(docId: String, busKey: String): String {
        val prefix = if (busKey.isNotBlank()) "${busKey}_" else ""
        return if (prefix.isNotEmpty() && docId.startsWith(prefix)) {
            docId.removePrefix(prefix)
        } else {
            val idx = docId.lastIndexOf('_')
            if (idx >= 0 && idx + 1 < docId.length) docId.substring(idx + 1) else docId
        }
    }

    private fun coerceString(value: Any?): String? = (value as? String)?.trim()

    private fun coerceInt(value: Any?): Int? = when (value) {
        is Number -> {
            val d = value.toDouble()
            if (d.isFinite() && d >= Int.MIN_VALUE && d <= Int.MAX_VALUE) value.toInt() else null
        }
        is String -> value.trim().toIntOrNull()
        else -> null
    }

    private fun coerceFiniteDouble(value: Any?): Double? = when (value) {
        is Number -> value.toDouble().takeIf { it.isFinite() }
        is String -> value.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
        else -> null
    }

    private fun coerceNonNegativeLong(value: Any?): Long? {
        val raw = when (value) {
            is Number -> {
                val d = value.toDouble()
                if (d.isFinite()) value.toLong() else null
            }
            is Timestamp -> value.toDate().time
            is String -> value.trim().toLongOrNull()
            else -> null
        } ?: return null
        return raw.takeIf { it >= 0L }
    }
}
