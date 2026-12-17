package com.example.model

/**
 * Student boarding / drop status for a child on a given IST date and bus.
 * WAITING is a local UI-only unmarked state (never written directly to Firestore).
 */
enum class BoardingStatus {
    WAITING,
    BOARDED,
    DROPPED,
    ABSENT,
    NOT_BOARDED
}

enum class MarkSyncState {
    SYNCED,
    PENDING,
    FAILED
}

enum class PendingMarkOpType {
    CREATE,
    UPDATE
}

data class ChildBusStatusRecord(
    val orgId: String,
    val busKey: String,
    val childKey: String,
    val date: String,
    val shift: RouteShift,
    val tripId: String,
    val driverUid: String,
    val status: BoardingStatus,
    val boardedAtMs: Long? = null,
    val boardedStopOrder: Int? = null,
    val droppedAtMs: Long? = null,
    val droppedStopOrder: Int? = null,
    val updatedAtMs: Long = 0L,
    val expireAtMs: Long = 0L,
    val syncState: MarkSyncState = MarkSyncState.SYNCED,
    val lastError: String? = null,
    val serverExists: Boolean = false,
    val docId: String = ""
)

data class PendingMarkOp(
    val docId: String,
    val orgId: String,
    val busKey: String,
    val childKey: String,
    val date: String,
    val shift: RouteShift,
    val tripId: String,
    val driverUid: String,
    val opType: PendingMarkOpType,
    val status: BoardingStatus,
    val boardedAtMs: Long? = null,
    val boardedStopOrder: Int? = null,
    val droppedAtMs: Long? = null,
    val droppedStopOrder: Int? = null,
    val updatedAtMs: Long,
    val expireAtMs: Long,
    val attempts: Int = 0,
    val nextRetryAtMs: Long = 0L,
    val lastError: String? = null,
    val includeExpireAtTimestamp: Boolean = false
)

enum class TripEndedBy {
    DRIVER,
    AUTO_MAX_TIME,
    RECOVERY
}

data class StopArrivalRecord(
    val order: Int,
    val arrivedAtMs: Long,
    val departedAtMs: Long? = null
)

data class BusTripSummary(
    val orgId: String,
    val busKey: String,
    val tripId: String,
    val driverUid: String,
    val shift: RouteShift,
    val date: String,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val endedBy: TripEndedBy,
    val distanceKm: Double,
    val pingsSent: Int,
    val stopsReached: List<StopArrivalRecord>,
    val boardedCount: Int,
    val droppedCount: Int,
    val absentCount: Int,
    val expireAtMs: Long,
    val isPendingUpload: Boolean = false,
    val hasStopCoordinates: Boolean = true,
    val unmarkedCount: Int = 0,
    val pendingDropCount: Int = 0,
    val includeExpireAtTimestamp: Boolean = false
) {
    val docId: String
        get() = "${busKey}_${tripId}"

    val durationMinutes: Int
        get() = (((endedAtMs - startedAtMs).coerceAtLeast(0L)) / 60_000L).toInt()
}
