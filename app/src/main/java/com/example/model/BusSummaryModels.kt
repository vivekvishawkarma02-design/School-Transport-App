package com.example.model

import androidx.annotation.Keep
import com.example.domain.VehiclePlan

@Keep
enum class BusStatus {
    ACTIVE,
    INACTIVE,
    UNKNOWN
}

@Keep
enum class RouteShift {
    MORNING,
    EVENING,
    BOTH
}

@Keep
enum class TripMode {
    GPS,
    MANUAL
}

@Keep
enum class VehicleTier {
    PAID,
    FREE,
    OVER_LIMIT
}

@Keep
data class BusStudent(
    val childKey: String = "",
    val childName: String = "",
    val className: String = "",
    val section: String = "",
    val rollNo: String? = null,
    val photoUrl: String? = null,
    val guardianCount: Int? = null
)

@Keep
data class BusStop(
    val order: Int = 0,
    val stopName: String = "",
    val plannedTime: String? = null,
    val students: List<BusStudent> = emptyList(),
    val lat: Double? = null,
    val lng: Double? = null
) {
    val hasCoordinates: Boolean
        get() = lat != null && lng != null &&
            lat.isFinite() && lng.isFinite() &&
            lat in -90.0..90.0 && lng in -180.0..180.0
}

@Keep
data class BusRoute(
    val routeName: String = "",
    val shift: RouteShift = RouteShift.BOTH,
    val stops: List<BusStop> = emptyList()
)

@Keep
data class VehicleChecks(
    val insuranceExpiry: String? = null,
    val fitnessExpiry: String? = null,
    val pucExpiry: String? = null,
    val permitExpiry: String? = null
)

@Keep
data class DriverChecks(
    val licenseExpiry: String? = null,
    val medicalExpiry: String? = null,
    val policeVerificationExpiry: String? = null,
    val trainingExpiry: String? = null
)

@Keep
data class BusSummary(
    val schemaVersion: Int = 1,
    val orgId: String = "",
    val schoolId: String = "",
    val schoolDisplayName: String = "",
    val busKey: String = "",
    val busName: String = "",
    val busNumber: String = "",
    val driverUids: List<String> = emptyList(),
    val childKeys: List<String> = emptyList(),
    val hasExplicitChildKeys: Boolean = false,
    val status: BusStatus = BusStatus.UNKNOWN,
    val updatedAtMs: Long? = null,
    val publishedAtMs: Long? = null,
    val summaryHash: String? = null,
    val truncated: Boolean = false,
    val childKeysTruncated: Boolean = false,
    val lastLinkCode: String? = null,
    val routes: List<BusRoute> = emptyList(),
    val vehicleChecks: VehicleChecks? = null,
    val driverChecks: DriverChecks? = null,
    val vehiclePlan: VehiclePlan = VehiclePlan()
) {
    val totalStops: Int
        get() = routes.sumOf { it.stops.size }

    val totalStudents: Int
        get() = routes.flatMap { it.stops }.sumOf { it.students.size }

    val hasAnyStops: Boolean
        get() = routes.any { it.stops.isNotEmpty() }

    /**
     * Authoritative student allow-list for boarding/drop marks.
     * When busSummaries.childKeys is present on the document, enforces it strictly;
     * falls back to route-assigned students when older M10 summaries omit childKeys.
     */
    fun allowedChildKeys(): Set<String> {
        if (hasExplicitChildKeys || childKeys.isNotEmpty()) {
            return childKeys.asSequence()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toSet()
        }
        return routes.asSequence()
            .flatMap { it.stops.asSequence() }
            .flatMap { it.students.asSequence() }
            .map { it.childKey.trim() }
            .filter { it.isNotBlank() }
            .toSet()
    }
}

@Keep
enum class LiveTripStatus {
    RUNNING,
    ENDED,
    UNKNOWN
}

@Keep
data class BusLiveSnapshot(
    val busKey: String = "",
    val orgId: String = "",
    val driverUid: String = "",
    val tripId: String = "",
    val shift: RouteShift = RouteShift.BOTH,
    val status: LiveTripStatus = LiveTripStatus.UNKNOWN,
    val updatedAtMs: Long? = null,
    val startedAtMs: Long? = null,
    val nextStopOrder: Int? = null,
    val atStop: Boolean? = null
) {
    fun isActivelyRunning(nowMs: Long): Boolean {
        if (status != LiveTripStatus.RUNNING) return false
        val updated = updatedAtMs ?: return false
        return (nowMs - updated) <= BusContractCaps.LIVE_TRIP_STALE_MS
    }
}

data class MappedBusResult(
    val bus: BusSummary,
    val warnings: List<String>
)

object BusContractCaps {
    const val MAX_SCHEMA_VERSION = 1
    const val MAX_DRIVER_UIDS = 2
    const val MAX_ROUTES = 2
    const val MAX_STOPS_PER_BUS = 40
    const val MAX_STUDENTS_PER_BUS = 60
    const val MAX_STUDENTS_PER_BUS_V11 = 120
    const val MAX_STUDENTS_PER_STOP = 60
    const val LIVE_TRIP_STALE_MS = 10L * 60L * 1000L

    fun maxStudentsPerBus(contractV11Enabled: Boolean): Int =
        if (contractV11Enabled) MAX_STUDENTS_PER_BUS_V11 else MAX_STUDENTS_PER_BUS
}
