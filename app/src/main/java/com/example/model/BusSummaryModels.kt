package com.example.model

import androidx.annotation.Keep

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
    val students: List<BusStudent> = emptyList()
)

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
data class BusSummary(
    val schemaVersion: Int = 1,
    val orgId: String = "",
    val schoolId: String = "",
    val schoolDisplayName: String = "",
    val busKey: String = "",
    val busName: String = "",
    val busNumber: String = "",
    val driverUids: List<String> = emptyList(),
    val status: BusStatus = BusStatus.UNKNOWN,
    val updatedAtMs: Long? = null,
    val publishedAtMs: Long? = null,
    val summaryHash: String? = null,
    val truncated: Boolean = false,
    val lastLinkCode: String? = null,
    val routes: List<BusRoute> = emptyList(),
    val vehicleChecks: VehicleChecks? = null
) {
    val totalStops: Int
        get() = routes.sumOf { it.stops.size }

    val totalStudents: Int
        get() = routes.flatMap { it.stops }.sumOf { it.students.size }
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
}
