package com.example.data

import com.example.domain.DesiredLocationAccuracy
import com.example.domain.LinkErrorCode
import com.example.domain.LinkErrorMapper
import com.example.domain.LinkFailure
import com.example.domain.LocationSample
import com.example.domain.PingPolicy
import com.example.domain.PingPolicyConfig
import com.example.domain.PingPolicyCounters
import com.example.domain.PingSkipReason
import com.example.domain.TimeProvider
import com.example.domain.TripSummaryBuilder
import com.example.location.LocationSource
import com.example.model.BusLiveStatusCode
import com.example.model.BusLiveStatusNoteCode
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusSummary
import com.example.model.BusTripSummary
import com.example.model.RouteShift
import com.example.model.TripEndedBy
import com.example.model.TripMode
import com.example.model.VehicleTier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class TripLifecyclePhase {
    IDLE,
    ACQUIRING_FIRST_FIX,
    RUNNING,
    ENDING
}

enum class TripSyncChip {
    SENDING_OK,
    WAITING_NETWORK,
    GPS_WEAK,
    BUDGET_REACHED
}

enum class TripEndReason {
    USER_TAP,
    NOTIFICATION_STOP,
    AUTO_MAX_DURATION,
    SIGN_OUT_OR_UNLINK,
    ACCOUNT_DELETE,
    INTERRUPTED_RECOVERY
}

data class TripSessionState(
    val phase: TripLifecyclePhase = TripLifecyclePhase.IDLE,
    val busKey: String = "",
    val orgId: String = "",
    val busName: String = "",
    val driverUid: String = "",
    val tripId: String = "",
    val shift: RouteShift = RouteShift.BOTH,
    val stops: List<BusStop> = emptyList(),
    val startedAtMs: Long? = null,
    val lastPingAtMs: Long? = null,
    val nextStopOrder: Int? = null,
    val nearestStopOrder: Int? = null,
    val nearestStopName: String? = null,
    val nearestStopDistanceM: Int? = null,
    val atStop: Boolean = false,
    val hasStopCoordinates: Boolean = false,
    val syncChip: TripSyncChip = TripSyncChip.SENDING_OK,
    val counters: PingPolicyCounters = PingPolicyCounters(),
    val budgetSnapshot: BudgetSnapshot = BudgetSnapshot(),
    val budgetLimitNotice: Boolean = false,
    val lastErrorCode: String? = null,
    val lastErrorMessage: String? = null,
    val unclosedTripRecovery: PersistedActiveTrip? = null,
    val pendingOfflineEnd: PendingEndWrite? = null,
    val permanentEndSyncFailure: PendingEndWrite? = null,
    val isDemoMode: Boolean = false,
    val tripMode: TripMode = TripMode.GPS,
    val vehicleTier: VehicleTier = VehicleTier.PAID,
    val manualStopOrdersReached: Set<Int> = emptySet(),
    val manualStopUndoOrder: Int? = null,
    val manualStopUndoExpiresAtMs: Long? = null,
    val liveStatusCode: BusLiveStatusCode = BusLiveStatusCode.RUNNING,
    val liveStatusNoteCode: BusLiveStatusNoteCode? = null
) {
    val isTripActiveOrStarting: Boolean
        get() = phase == TripLifecyclePhase.ACQUIRING_FIRST_FIX ||
            phase == TripLifecyclePhase.RUNNING ||
            phase == TripLifecyclePhase.ENDING
}

/**
 * Coordinates the full driver trip lifecycle:
 * start -> acquiring first fix -> running pings -> end trip (with offline queue, crash recovery, auto-end).
 */
class TripStateMachine(
    private val scope: CoroutineScope,
    private val timeProvider: TimeProvider,
    private val budget: SharedWriteBudget,
    private val isOnlineProvider: () -> Boolean,
    private val onStartPlatformService: (busName: String) -> Unit = {},
    private val onStopPlatformService: () -> Unit = {},
    private val onTripAutoEndedNotice: (Boolean) -> Unit = {},
    private val onAccessDeniedCallback: (orgId: String, collectionPath: String) -> Unit = { _, _ -> }
) {
    private val _state = MutableStateFlow(TripSessionState())
    val state: StateFlow<TripSessionState> = _state.asStateFlow()

    private val desiredAccuracy = MutableStateFlow(DesiredLocationAccuracy.BALANCED)
    private val pingPolicy = PingPolicy()
    private val summaryBuilder = TripSummaryBuilder()
    private val lifecycleMutex = Mutex()

    private val _completedTripSummary = MutableStateFlow<BusTripSummary?>(null)
    val completedTripSummary: StateFlow<BusTripSummary?> = _completedTripSummary.asStateFlow()

    @Volatile
    private var latestBoardedCount: Int = 0

    @Volatile
    private var latestDroppedCount: Int = 0

    @Volatile
    private var latestAbsentCount: Int = 0

    private var activeBus: BusSummary? = null
    private var activeRepository: BusLiveRepository? = null
    private var locationJob: Job? = null
    private var autoEndWatchdogJob: Job? = null
    private var manualUndoToken: TripSummaryBuilder.ManualStopUndoToken? = null

    fun updateBoardingCounts(boardedCount: Int, droppedCount: Int, absentCount: Int) {
        latestBoardedCount = boardedCount.coerceAtLeast(0)
        latestDroppedCount = droppedCount.coerceAtLeast(0)
        latestAbsentCount = absentCount.coerceAtLeast(0)
    }

    fun consumeCompletedTripSummary() {
        _completedTripSummary.value = null
    }

    suspend fun clearPersistedTripData() = lifecycleMutex.withLock {
        locationJob?.cancel()
        locationJob = null
        autoEndWatchdogJob?.cancel()
        autoEndWatchdogJob = null
        onStopPlatformService()
        budget.clearAll()
        activeBus = null
        activeRepository = null
        manualUndoToken = null
        _completedTripSummary.value = null
        _state.value = TripSessionState()
    }

    fun buildEndSummaryPreview(
        boardedCount: Int,
        droppedCount: Int,
        absentCount: Int,
        unmarkedCount: Int,
        pendingDropCount: Int
    ): BusTripSummary? {
        val current = _state.value
        if (!current.isTripActiveOrStarting) return null
        return summaryBuilder.buildSummary(
            endedAtMs = timeProvider.nowMs(),
            endedBy = TripEndedBy.DRIVER,
            pingsSent = current.counters.pingsSent,
            boardedCount = boardedCount,
            droppedCount = droppedCount,
            absentCount = absentCount,
            unmarkedCount = unmarkedCount,
            pendingDropCount = pendingDropCount
        )
    }

    fun updatePolicyConfig(config: PingPolicyConfig) {
        pingPolicy.updateConfig(config)
    }

    suspend fun inspectStartupRecovery(uid: String) {
        if (uid.isBlank()) {
            _state.value = _state.value.copy(
                unclosedTripRecovery = null,
                pendingOfflineEnd = null,
                permanentEndSyncFailure = null
            )
            return
        }
        val persisted = budget.getPersistedActiveTrip()
        val pendingEnd = budget.getPendingEndWrite()?.takeIf { it.driverUid == uid }
        val unclosed = if (persisted != null &&
            persisted.driverUid == uid &&
            !_state.value.isTripActiveOrStarting
        ) {
            persisted
        } else {
            null
        }
        val budgetSnap = if (persisted != null) {
            budget.snapshotFor(persisted.busKey, persisted.pingsSent)
        } else {
            BudgetSnapshot()
        }
        _state.value = _state.value.copy(
            unclosedTripRecovery = unclosed,
            pendingOfflineEnd = pendingEnd?.takeUnless { it.isPermanentFailure },
            permanentEndSyncFailure = pendingEnd?.takeIf { it.isPermanentFailure },
            budgetSnapshot = if (_state.value.isTripActiveOrStarting) _state.value.budgetSnapshot else budgetSnap
        )
    }

    suspend fun refreshBudgetForBus(busKey: String) {
        if (_state.value.isTripActiveOrStarting || busKey.isBlank()) return
        val snap = budget.snapshotFor(busKey, 0)
        _state.value = _state.value.copy(budgetSnapshot = snap)
    }

    suspend fun startTrip(
        bus: BusSummary,
        driverUid: String,
        shift: RouteShift,
        stops: List<BusStop>,
        repository: BusLiveRepository,
        locationSource: LocationSource,
        config: PingPolicyConfig,
        isDemoMode: Boolean,
        tripMode: TripMode = TripMode.GPS,
        vehicleTier: VehicleTier = VehicleTier.PAID
    ): Result<Unit> = lifecycleMutex.withLock {
        if (_state.value.isTripActiveOrStarting) {
            return Result.success(Unit)
        }
        if (driverUid.isBlank() || driverUid !in bus.driverUids) {
            return Result.failure(
                DriverLinkRepository.LinkFailureException(
                    LinkErrorMapper.fromLinkStatus(LinkErrorCode.PERMISSION_DENIED, "DRIVER_NOT_LINKED")
                )
            )
        }
        if (bus.status != BusStatus.ACTIVE || stops.isEmpty()) {
            return Result.failure(
                DriverLinkRepository.LinkFailureException(
                    LinkErrorMapper.fromLinkStatus(LinkErrorCode.UNKNOWN, "BUS_NOT_READY_FOR_TRIP")
                )
            )
        }

        if (tripMode == TripMode.MANUAL) {
            val nowMs = timeProvider.nowMs()
            val tripId = BusLiveRepository.generateTripId()
            val orderedStops = stops.sortedBy { it.order }
            activeBus = bus
            activeRepository = null
            manualUndoToken = null
            pingPolicy.reset(tripStartedAtMs = nowMs)
            summaryBuilder.reset(
                orgId = bus.orgId,
                busKey = bus.busKey,
                tripId = tripId,
                driverUid = driverUid,
                shift = shift,
                startedAtMs = nowMs,
                stops = orderedStops,
                isManualMode = true
            )
            _completedTripSummary.value = null
            budget.savePersistedActiveTrip(
                PersistedActiveTrip(
                    orgId = bus.orgId,
                    busKey = bus.busKey,
                    driverUid = driverUid,
                    tripId = tripId,
                    shift = shift,
                    startedAtMs = nowMs,
                    pingsSent = 0,
                    lastPingAtMs = null,
                    tripMode = TripMode.MANUAL
                )
            )
            _state.value = TripSessionState(
                phase = TripLifecyclePhase.RUNNING,
                busKey = bus.busKey,
                orgId = bus.orgId,
                busName = bus.busName.ifBlank { bus.busNumber.ifBlank { bus.busKey } },
                driverUid = driverUid,
                tripId = tripId,
                shift = shift,
                stops = orderedStops,
                startedAtMs = nowMs,
                lastPingAtMs = null,
                nextStopOrder = orderedStops.firstOrNull()?.order,
                hasStopCoordinates = orderedStops.any { it.hasCoordinates },
                syncChip = TripSyncChip.SENDING_OK,
                counters = PingPolicyCounters(),
                budgetSnapshot = budget.snapshotFor(bus.busKey, 0),
                budgetLimitNotice = false,
                unclosedTripRecovery = null,
                pendingOfflineEnd = _state.value.pendingOfflineEnd,
                permanentEndSyncFailure = _state.value.permanentEndSyncFailure,
                isDemoMode = isDemoMode,
                tripMode = TripMode.MANUAL,
                vehicleTier = vehicleTier,
                manualStopOrdersReached = emptySet(),
                manualStopUndoOrder = null,
                manualStopUndoExpiresAtMs = null
            )
            startAutoEndWatchdog(config.clampedTripMaxMinutes)
            return Result.success(Unit)
        }

        val initialBudget = budget.snapshotFor(bus.busKey, 0)
        if (!initialBudget.canWritePing) {
            _state.value = _state.value.copy(
                budgetSnapshot = initialBudget,
                budgetLimitNotice = true,
                lastErrorCode = "BUDGET_REACHED",
                lastErrorMessage = "Daily ping budget reached for this bus"
            )
            return Result.failure(IllegalStateException("BUDGET_REACHED"))
        }

        val nowMs = timeProvider.nowMs()
        val tripId = BusLiveRepository.generateTripId()
        activeBus = bus
        activeRepository = repository
        manualUndoToken = null
        pingPolicy.updateConfig(config)
        pingPolicy.reset(tripStartedAtMs = nowMs)
        desiredAccuracy.value = DesiredLocationAccuracy.BALANCED

        val orderedStops = stops.sortedBy { it.order }
        val hasCoords = orderedStops.any { it.hasCoordinates }
        summaryBuilder.reset(
            orgId = bus.orgId,
            busKey = bus.busKey,
            tripId = tripId,
            driverUid = driverUid,
            shift = shift,
            startedAtMs = nowMs,
            stops = orderedStops,
            isManualMode = false
        )
        _completedTripSummary.value = null
        val persisted = PersistedActiveTrip(
            orgId = bus.orgId,
            busKey = bus.busKey,
            driverUid = driverUid,
            tripId = tripId,
            shift = shift,
            startedAtMs = nowMs,
            pingsSent = 0,
            lastPingAtMs = null,
            tripMode = TripMode.GPS
        )
        budget.savePersistedActiveTrip(persisted)

        _state.value = TripSessionState(
            phase = TripLifecyclePhase.ACQUIRING_FIRST_FIX,
            busKey = bus.busKey,
            orgId = bus.orgId,
            busName = bus.busName.ifBlank { bus.busNumber.ifBlank { bus.busKey } },
            driverUid = driverUid,
            tripId = tripId,
            shift = shift,
            stops = orderedStops,
            startedAtMs = nowMs,
            lastPingAtMs = null,
            nextStopOrder = orderedStops.firstOrNull()?.order,
            hasStopCoordinates = hasCoords,
            syncChip = TripSyncChip.GPS_WEAK,
            counters = PingPolicyCounters(),
            budgetSnapshot = initialBudget,
            budgetLimitNotice = false,
            unclosedTripRecovery = null,
            pendingOfflineEnd = _state.value.pendingOfflineEnd,
            permanentEndSyncFailure = _state.value.permanentEndSyncFailure,
            isDemoMode = isDemoMode,
            tripMode = TripMode.GPS,
            vehicleTier = vehicleTier
        )

        onStartPlatformService(_state.value.busName)
        startAutoEndWatchdog(config.clampedTripMaxMinutes)
        startLocationCollector(bus, driverUid, shift, tripId, orderedStops, repository, locationSource, isDemoMode)
        return Result.success(Unit)
    }

    /**
     * Resumes a persisted unclosed trip after process death or device restart.
     * Returns `Result.success(true)` when resumed, or `Result.success(false)` if the trip
     * already exceeded [PingPolicyConfig.clampedTripMaxMinutes] and was cleanly auto-ended.
     */
    suspend fun resumeInterruptedTrip(
        bus: BusSummary,
        driverUid: String,
        stops: List<BusStop>,
        repository: BusLiveRepository,
        locationSource: LocationSource,
        config: PingPolicyConfig,
        isDemoMode: Boolean,
        vehicleTier: VehicleTier = VehicleTier.PAID
    ): Result<Boolean> = lifecycleMutex.withLock {
        if (_state.value.isTripActiveOrStarting) return Result.success(true)
        val persisted = _state.value.unclosedTripRecovery
            ?: budget.getPersistedActiveTrip()
            ?: return Result.failure(IllegalStateException("NO_UNCLOSED_TRIP"))

        if (driverUid.isBlank() ||
            persisted.driverUid != driverUid ||
            persisted.busKey != bus.busKey ||
            driverUid !in bus.driverUids
        ) {
            return Result.failure(
                DriverLinkRepository.LinkFailureException(
                    LinkErrorMapper.fromLinkStatus(LinkErrorCode.PERMISSION_DENIED, "DRIVER_NOT_LINKED")
                )
            )
        }
        if (bus.status != BusStatus.ACTIVE || stops.isEmpty()) {
            return Result.failure(
                DriverLinkRepository.LinkFailureException(
                    LinkErrorMapper.fromLinkStatus(LinkErrorCode.UNKNOWN, "BUS_NOT_READY_FOR_TRIP")
                )
            )
        }

        val nowMs = timeProvider.nowMs()
        val maxDurationMs = config.clampedTripMaxMinutes * 60_000L
        val elapsedMs = (nowMs - persisted.startedAtMs).coerceAtLeast(0L)
        if (elapsedMs >= maxDurationMs) {
            val endRes = recoverEndLocked(persisted, listOf(bus), repository)
            return if (endRes.isSuccess) {
                onTripAutoEndedNotice(true)
                Result.success(false)
            } else {
                Result.failure(endRes.exceptionOrNull() ?: IllegalStateException("RECOVERY_END_FAILED"))
            }
        }

        val orderedStops = stops.sortedBy { it.order }
        val busLabel = bus.busName.ifBlank { bus.busNumber.ifBlank { bus.busKey } }
        val hasCoords = orderedStops.any { it.hasCoordinates }
        manualUndoToken = null
        _completedTripSummary.value = null

        if (persisted.tripMode == TripMode.MANUAL) {
            activeBus = bus
            activeRepository = null
            pingPolicy.reset(tripStartedAtMs = persisted.startedAtMs)
            summaryBuilder.reset(
                orgId = bus.orgId,
                busKey = bus.busKey,
                tripId = persisted.tripId,
                driverUid = driverUid,
                shift = persisted.shift,
                startedAtMs = persisted.startedAtMs,
                stops = orderedStops,
                isManualMode = true
            )
            _state.value = TripSessionState(
                phase = TripLifecyclePhase.RUNNING,
                busKey = bus.busKey,
                orgId = bus.orgId,
                busName = busLabel,
                driverUid = driverUid,
                tripId = persisted.tripId,
                shift = persisted.shift,
                stops = orderedStops,
                startedAtMs = persisted.startedAtMs,
                lastPingAtMs = persisted.lastPingAtMs,
                nextStopOrder = orderedStops.firstOrNull()?.order,
                hasStopCoordinates = hasCoords,
                syncChip = TripSyncChip.SENDING_OK,
                counters = PingPolicyCounters(),
                budgetSnapshot = budget.snapshotFor(bus.busKey, 0),
                budgetLimitNotice = false,
                unclosedTripRecovery = null,
                pendingOfflineEnd = _state.value.pendingOfflineEnd,
                isDemoMode = isDemoMode,
                tripMode = TripMode.MANUAL,
                vehicleTier = vehicleTier
            )
            startAutoEndWatchdog(config.clampedTripMaxMinutes)
            return Result.success(true)
        }

        val snap = budget.snapshotFor(bus.busKey, persisted.pingsSent)
        if (persisted.pingsSent == 0 && !snap.canWritePing) {
            _state.value = _state.value.copy(
                budgetSnapshot = snap,
                budgetLimitNotice = true,
                lastErrorCode = "BUDGET_REACHED",
                lastErrorMessage = "Daily ping budget reached for this bus"
            )
            return Result.failure(IllegalStateException("BUDGET_REACHED"))
        }

        activeBus = bus
        activeRepository = repository
        pingPolicy.updateConfig(config)
        pingPolicy.reset(tripStartedAtMs = persisted.startedAtMs)
        pingPolicy.restoreResumedState(
            pingsSent = persisted.pingsSent,
            lastSentAtMs = persisted.lastPingAtMs
        )
        desiredAccuracy.value = DesiredLocationAccuracy.BALANCED
        repository.markExternalTripSession(persisted.tripId)
        summaryBuilder.reset(
            orgId = bus.orgId,
            busKey = bus.busKey,
            tripId = persisted.tripId,
            driverUid = driverUid,
            shift = persisted.shift,
            startedAtMs = persisted.startedAtMs,
            stops = orderedStops,
            isManualMode = false
        )

        val hasStartedOnServer = persisted.pingsSent > 0 || persisted.lastPingAtMs != null
        val restoredPhase = if (hasStartedOnServer) {
            TripLifecyclePhase.RUNNING
        } else {
            TripLifecyclePhase.ACQUIRING_FIRST_FIX
        }
        val restoredChip = when {
            !snap.canWritePing -> TripSyncChip.BUDGET_REACHED
            !isDemoMode && !isOnlineProvider() -> TripSyncChip.WAITING_NETWORK
            !hasStartedOnServer -> TripSyncChip.GPS_WEAK
            else -> TripSyncChip.SENDING_OK
        }
        val restoredStatus = BusLiveStatusCode.fromWireOrDefault(persisted.statusCode)
        val restoredNote = BusLiveStatusNoteCode.sanitize(restoredStatus, BusLiveStatusNoteCode.fromWireOrNull(persisted.statusNoteCode))
        _state.value = TripSessionState(
            phase = restoredPhase,
            busKey = bus.busKey,
            orgId = bus.orgId,
            busName = busLabel,
            driverUid = driverUid,
            tripId = persisted.tripId,
            shift = persisted.shift,
            stops = orderedStops,
            startedAtMs = persisted.startedAtMs,
            lastPingAtMs = persisted.lastPingAtMs,
            nextStopOrder = orderedStops.firstOrNull()?.order,
            hasStopCoordinates = hasCoords,
            syncChip = restoredChip,
            counters = pingPolicy.currentCounters(),
            budgetSnapshot = snap,
            budgetLimitNotice = !snap.canWritePing,
            unclosedTripRecovery = null,
            pendingOfflineEnd = _state.value.pendingOfflineEnd,
            isDemoMode = isDemoMode,
            tripMode = TripMode.GPS,
            vehicleTier = vehicleTier,
            liveStatusCode = restoredStatus,
            liveStatusNoteCode = restoredNote
        )

        onStartPlatformService(busLabel)
        startAutoEndWatchdog(config.clampedTripMaxMinutes)
        startLocationCollector(
            bus, driverUid, persisted.shift, persisted.tripId,
            orderedStops, repository, locationSource, isDemoMode
        )
        return Result.success(true)
    }

    fun markManualStopReached(stopOrder: Int): Boolean {
        val current = _state.value
        if (current.phase != TripLifecyclePhase.RUNNING || current.tripMode != TripMode.MANUAL) {
            return false
        }
        val token = summaryBuilder.markManualStopReached(stopOrder, timeProvider.nowMs()) ?: return false
        manualUndoToken = token
        val reached = summaryBuilder.reachedStopOrderSet()
        val nextStop = current.stops.firstOrNull { it.order > stopOrder && it.order !in reached }
            ?: current.stops.firstOrNull { it.order !in reached }
        val matched = current.stops.firstOrNull { it.order == stopOrder }
        _state.value = current.copy(
            manualStopOrdersReached = reached,
            nearestStopOrder = stopOrder,
            nearestStopName = matched?.stopName,
            nextStopOrder = nextStop?.order,
            atStop = true,
            manualStopUndoOrder = token.stopOrder,
            manualStopUndoExpiresAtMs = token.expiresAtMs
        )
        return true
    }

    fun undoLastManualStop(): Boolean {
        val current = _state.value
        val token = manualUndoToken ?: return false
        if (current.phase != TripLifecyclePhase.RUNNING || current.tripMode != TripMode.MANUAL) {
            return false
        }
        val restored = summaryBuilder.undoManualStopReached(token, timeProvider.nowMs())
        manualUndoToken = null
        if (!restored) {
            _state.value = current.copy(manualStopUndoOrder = null, manualStopUndoExpiresAtMs = null)
            return false
        }
        val reached = summaryBuilder.reachedStopOrderSet()
        val nextStop = current.stops.firstOrNull { it.order !in reached }
        val activeStop = token.previousActiveStopOrder?.let { ord ->
            current.stops.firstOrNull { it.order == ord }
        }
        _state.value = current.copy(
            manualStopOrdersReached = reached,
            nearestStopOrder = activeStop?.order,
            nearestStopName = activeStop?.stopName,
            nextStopOrder = nextStop?.order,
            atStop = activeStop != null,
            manualStopUndoOrder = null,
            manualStopUndoExpiresAtMs = null
        )
        return true
    }

    fun updateLiveStatus(statusCode: BusLiveStatusCode, noteCode: BusLiveStatusNoteCode? = null): Boolean {
        val current = _state.value
        if (!current.isTripActiveOrStarting || current.tripMode != TripMode.GPS || current.phase == TripLifecyclePhase.ENDING) return false
        val safeCode = BusLiveStatusCode.sanitizeActive(statusCode)
        val safeNote = BusLiveStatusNoteCode.sanitize(safeCode, noteCode)
        if (current.liveStatusCode == safeCode && current.liveStatusNoteCode == safeNote) return true
        _state.value = current.copy(liveStatusCode = safeCode, liveStatusNoteCode = safeNote)
        scope.launch { budget.updateActiveTripStatus(safeCode.name, safeNote?.name) }
        return true
    }

    private fun startAutoEndWatchdog(tripMaxMinutes: Int) {
        autoEndWatchdogJob?.cancel()
        autoEndWatchdogJob = scope.launch {
            val maxDurationMs = tripMaxMinutes * 60_000L
            while (true) {
                val started = _state.value.startedAtMs ?: break
                val elapsed = (timeProvider.nowMs() - started).coerceAtLeast(0L)
                if (elapsed >= maxDurationMs) {
                    autoEndWatchdogJob = null
                    scope.launch {
                        val endRes = endTrip(TripEndReason.AUTO_MAX_DURATION)
                        if (endRes.isSuccess) {
                            onTripAutoEndedNotice(true)
                        }
                    }
                    break
                }
                val remaining = (maxDurationMs - elapsed).coerceIn(1_000L, 15_000L)
                delay(remaining)
            }
        }
    }

    private fun startLocationCollector(
        bus: BusSummary,
        driverUid: String,
        shift: RouteShift,
        tripId: String,
        orderedStops: List<BusStop>,
        repository: BusLiveRepository,
        locationSource: LocationSource,
        isDemoMode: Boolean
    ) {
        locationJob?.cancel()
        locationJob = scope.launch {
            var backoffMs = 5_000L
            var consecutiveErrors = 0
            var consecutiveCompletions = 0
            while (true) {
                val active = _state.value
                if (active.tripId != tripId || !active.isTripActiveOrStarting || active.phase == TripLifecyclePhase.ENDING) {
                    break
                }
                try {
                    locationSource.observeLocations(desiredAccuracy).collect { sample ->
                        backoffMs = 5_000L
                        consecutiveErrors = 0
                        consecutiveCompletions = 0
                        handleIncomingSample(
                            sample = sample,
                            bus = bus,
                            driverUid = driverUid,
                            shift = shift,
                            tripId = tripId,
                            orderedStops = orderedStops,
                            repository = repository,
                            isDemoMode = isDemoMode
                        )
                    }
                    val after = _state.value
                    if (after.tripId != tripId || !after.isTripActiveOrStarting || after.phase == TripLifecyclePhase.ENDING) {
                        break
                    }
                    consecutiveCompletions++
                    if (consecutiveCompletions > 3) break
                    _state.value = after.copy(
                        syncChip = TripSyncChip.GPS_WEAK,
                        lastErrorCode = "LOCATION_STREAM_CLOSED"
                    )
                    delay(15_000L)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: SecurityException) {
                    CrashReporter.recordNonFatal(
                        tag = "TripStateMachine",
                        errorCode = "LOCATION_PERMISSION_REVOKED",
                        operation = "location",
                        rawPathOrHint = "location",
                        throwable = e
                    )
                    _state.value = _state.value.copy(
                        syncChip = TripSyncChip.GPS_WEAK,
                        lastErrorCode = "LOCATION_PERMISSION_REVOKED",
                        lastErrorMessage = "Location permission revoked"
                    )
                    break
                } catch (e: Exception) {
                    CrashReporter.recordNonFatal(
                        tag = "TripStateMachine",
                        errorCode = "LOCATION_STREAM_ERROR",
                        operation = "location",
                        rawPathOrHint = "location",
                        throwable = e
                    )
                    _state.value = _state.value.copy(
                        syncChip = TripSyncChip.GPS_WEAK,
                        lastErrorCode = "LOCATION_STREAM_ERROR",
                        lastErrorMessage = LogScrubber.scrub(e.message ?: "Location error")
                    )
                    consecutiveErrors++
                    if (consecutiveErrors > 8) break
                    delay(backoffMs)
                    backoffMs = (backoffMs * 2L).coerceAtMost(30_000L)
                }
            }
        }
    }

    private suspend fun handleIncomingSample(
        sample: LocationSample,
        bus: BusSummary,
        driverUid: String,
        shift: RouteShift,
        tripId: String,
        orderedStops: List<BusStop>,
        repository: BusLiveRepository,
        isDemoMode: Boolean
    ) {
        val current = _state.value
        if (current.tripId != tripId || !current.isTripActiveOrStarting || current.phase == TripLifecyclePhase.ENDING) {
            return
        }

        val online = isDemoMode || isOnlineProvider()
        val canWrite = budget.canSendPing(bus.busKey, current.counters.pingsSent)
        summaryBuilder.onLocationSample(sample)

        if (current.phase == TripLifecyclePhase.ACQUIRING_FIRST_FIX) {
            if (!PingPolicy.isValidCoordinate(sample.lat, sample.lng) || sample.accuracyM > 1000.0) {
                _state.value = current.copy(syncChip = TripSyncChip.GPS_WEAK)
                return
            }
            if (!online) {
                _state.value = current.copy(syncChip = TripSyncChip.WAITING_NETWORK)
                return
            }
            val liveNow = _state.value
            val startPayload = BusLiveStartPayload(
                orgId = bus.orgId,
                busKey = bus.busKey,
                driverUid = driverUid,
                tripId = tripId,
                shift = shift,
                lat = sample.lat,
                lng = sample.lng,
                accuracyM = sample.accuracyM.toInt().coerceIn(0, 1000),
                speedKmh = sample.speedKmh?.toInt()?.coerceIn(0, 150),
                headingDeg = sample.bearingDeg?.let { (((it.toInt()) % 360) + 360) % 360 },
                nextStopOrder = orderedStops.firstOrNull()?.order,
                atStop = false,
                startedAtMs = current.startedAtMs ?: sample.timestampMs,
                updatedAtMs = sample.timestampMs,
                statusCode = liveNow.liveStatusCode,
                statusNoteCode = liveNow.liveStatusNoteCode
            )
            when (val res = repository.startTrip(bus, startPayload)) {
                is BusLiveWriteResult.Success -> {
                    pingPolicy.evaluate(
                        sample = sample,
                        routeStops = orderedStops,
                        isOnline = true,
                        canWriteMoreToBudget = true,
                        isTripRunning = true
                    )
                    pingPolicy.recordPingSent(sample.timestampMs, wasStationary = false)
                    val updatedBudget = budget.recordPingWrite(bus.busKey, 1)
                    val evalAfter = pingPolicy.evaluate(
                        sample = sample.copy(timestampMs = sample.timestampMs + 1L),
                        routeStops = orderedStops,
                        isOnline = online,
                        canWriteMoreToBudget = updatedBudget.canWritePing,
                        isTripRunning = true
                    )
                    desiredAccuracy.value = evalAfter.desiredAccuracy
                    _state.value = _state.value.copy(
                        phase = TripLifecyclePhase.RUNNING,
                        lastPingAtMs = sample.timestampMs,
                        nextStopOrder = evalAfter.nextStopOrder ?: orderedStops.firstOrNull()?.order,
                        nearestStopOrder = evalAfter.nearestStopOrder,
                        nearestStopName = evalAfter.nearestStopName,
                        nearestStopDistanceM = evalAfter.nearestStopDistanceM,
                        atStop = evalAfter.atStop,
                        syncChip = TripSyncChip.SENDING_OK,
                        counters = pingPolicy.currentCounters(),
                        budgetSnapshot = updatedBudget,
                        lastErrorCode = null,
                        lastErrorMessage = null
                    )
                }
                is BusLiveWriteResult.Failure -> {
                    _state.value = _state.value.copy(
                        syncChip = if (res.failure.code == LinkErrorCode.OFFLINE) {
                            TripSyncChip.WAITING_NETWORK
                        } else {
                            TripSyncChip.GPS_WEAK
                        },
                        lastErrorCode = res.failure.diagnosticCode,
                        lastErrorMessage = res.failure.messageEn
                    )
                    if (res.failure.code == LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP) {
                        onAccessDeniedCallback(bus.orgId, "organisations/{orgId}/busLive")
                    }
                }
                else -> Unit
            }
            return
        }

        // Phase == RUNNING: evaluate sample through PingPolicy
        val evaluation = pingPolicy.evaluate(
            sample = sample,
            routeStops = orderedStops,
            isOnline = online,
            canWriteMoreToBudget = canWrite,
            isTripRunning = true
        )
        desiredAccuracy.value = evaluation.desiredAccuracy

        val updatedChip = when {
            evaluation.skipReason == PingSkipReason.BUDGET_EXHAUSTED || !canWrite -> TripSyncChip.BUDGET_REACHED
            !online || evaluation.skipReason == PingSkipReason.OFFLINE_DROPPED -> TripSyncChip.WAITING_NETWORK
            evaluation.isWeakGps || evaluation.skipReason == PingSkipReason.ACCURACY_TOO_POOR -> TripSyncChip.GPS_WEAK
            else -> _state.value.syncChip
        }

        if (!evaluation.shouldSend) {
            _state.value = _state.value.copy(
                nextStopOrder = evaluation.nextStopOrder ?: _state.value.nextStopOrder,
                nearestStopOrder = evaluation.nearestStopOrder ?: _state.value.nearestStopOrder,
                nearestStopName = evaluation.nearestStopName ?: _state.value.nearestStopName,
                nearestStopDistanceM = evaluation.nearestStopDistanceM ?: _state.value.nearestStopDistanceM,
                atStop = evaluation.atStop,
                hasStopCoordinates = evaluation.hasStopCoordinates,
                syncChip = updatedChip,
                counters = evaluation.counters,
                budgetLimitNotice = _state.value.budgetLimitNotice ||
                    evaluation.skipReason == PingSkipReason.BUDGET_EXHAUSTED
            )
            return
        }

        val generation = repository.currentGeneration()
        val liveNow = _state.value
        val pingPayload = BusLivePingPayload(
            orgId = bus.orgId,
            busKey = bus.busKey,
            driverUid = driverUid,
            tripId = tripId,
            lat = sample.lat,
            lng = sample.lng,
            accuracyM = evaluation.clampedAccuracyM,
            speedKmh = evaluation.clampedSpeedKmh,
            headingDeg = evaluation.clampedHeadingDeg,
            nextStopOrder = evaluation.nextStopOrder,
            atStop = evaluation.atStop,
            updatedAtMs = sample.timestampMs,
            statusCode = liveNow.liveStatusCode,
            statusNoteCode = liveNow.liveStatusNoteCode
        )
        when (val writeRes = repository.sendPing(bus, pingPayload, expectedGeneration = generation)) {
            is BusLiveWriteResult.Success -> {
                pingPolicy.recordPingSent(sample.timestampMs, wasStationary = evaluation.isStationary)
                val newCounters = pingPolicy.currentCounters()
                val newBudget = budget.recordPingWrite(bus.busKey, newCounters.pingsSent)
                _state.value = _state.value.copy(
                    lastPingAtMs = sample.timestampMs,
                    nextStopOrder = evaluation.nextStopOrder,
                    nearestStopOrder = evaluation.nearestStopOrder,
                    nearestStopName = evaluation.nearestStopName,
                    nearestStopDistanceM = evaluation.nearestStopDistanceM,
                    atStop = evaluation.atStop,
                    hasStopCoordinates = evaluation.hasStopCoordinates,
                    syncChip = if (newBudget.canWritePing) TripSyncChip.SENDING_OK else TripSyncChip.BUDGET_REACHED,
                    counters = newCounters,
                    budgetSnapshot = newBudget,
                    budgetLimitNotice = !newBudget.canWritePing,
                    lastErrorCode = null,
                    lastErrorMessage = null
                )
            }
            is BusLiveWriteResult.OfflineSkipped -> {
                pingPolicy.recordSkippedOfflineExternal()
                _state.value = _state.value.copy(
                    syncChip = TripSyncChip.WAITING_NETWORK,
                    counters = pingPolicy.currentCounters()
                )
            }
            is BusLiveWriteResult.StaleDiscarded -> Unit
            is BusLiveWriteResult.Failure -> {
                val isNet = writeRes.failure.code == LinkErrorCode.OFFLINE ||
                    writeRes.failure.code == LinkErrorCode.TIMEOUT
                _state.value = _state.value.copy(
                    syncChip = if (isNet) TripSyncChip.WAITING_NETWORK else _state.value.syncChip,
                    lastErrorCode = writeRes.failure.diagnosticCode,
                    lastErrorMessage = writeRes.failure.messageEn
                )
                if (writeRes.failure.code == LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP) {
                    onAccessDeniedCallback(bus.orgId, "organisations/{orgId}/busLive")
                }
            }
            is BusLiveWriteResult.QueuedOfflineEnd -> Unit
        }
    }

    /**
     * Ends an active trip strictly locally without attempting any Firestore busLive write
     * (used when driver/helper org membership is confirmed lost).
     */
    suspend fun endTripLocallyOnAccessLoss(): BusTripSummary? = lifecycleMutex.withLock {
        val current = _state.value
        locationJob?.cancel()
        locationJob = null
        autoEndWatchdogJob?.cancel()
        autoEndWatchdogJob = null
        onStopPlatformService()
        activeRepository?.markExternalTripSession(null)

        val shouldEmitSummary = current.isTripActiveOrStarting &&
            current.phase != TripLifecyclePhase.ACQUIRING_FIRST_FIX
        val summary = if (shouldEmitSummary) {
            summaryBuilder.buildSummary(
                endedAtMs = timeProvider.nowMs(),
                endedBy = TripEndedBy.DRIVER,
                pingsSent = current.counters.pingsSent,
                boardedCount = latestBoardedCount,
                droppedCount = latestDroppedCount,
                absentCount = latestAbsentCount
            )
        } else {
            null
        }

        budget.savePersistedActiveTrip(null)
        budget.savePendingEndWrite(null)
        activeBus = null
        activeRepository = null
        if (summary != null) {
            _completedTripSummary.value = summary
        }
        _state.value = TripSessionState(
            phase = TripLifecyclePhase.IDLE,
            counters = current.counters,
            budgetSnapshot = current.budgetSnapshot,
            lastPingAtMs = current.lastPingAtMs,
            lastErrorCode = LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP.diagnosticCode,
            isDemoMode = current.isDemoMode
        )
        summary
    }

    suspend fun endTrip(reason: TripEndReason = TripEndReason.USER_TAP): Result<BusLiveWriteResult> =
        lifecycleMutex.withLock {
            val current = _state.value
            val bus = activeBus
            val repo = activeRepository

            // Cancel collectors BEFORE ending so no in-flight location sample fires after end
            locationJob?.cancel()
            locationJob = null
            if (reason != TripEndReason.AUTO_MAX_DURATION) {
                autoEndWatchdogJob?.cancel()
            }
            autoEndWatchdogJob = null
            if (current.tripMode != TripMode.MANUAL) {
                onStopPlatformService()
            }

            if (!current.isTripActiveOrStarting || bus == null) {
                budget.savePersistedActiveTrip(null)
                _state.value = _state.value.copy(
                    phase = TripLifecyclePhase.IDLE,
                    unclosedTripRecovery = null
                )
                return Result.success(BusLiveWriteResult.Success)
            }

            _state.value = current.copy(phase = TripLifecyclePhase.ENDING)

            val writeRes = when {
                current.tripMode == TripMode.MANUAL -> BusLiveWriteResult.Success
                repo == null -> BusLiveWriteResult.Success
                current.phase == TripLifecyclePhase.ACQUIRING_FIRST_FIX -> {
                    // Never started on Firestore yet; just mark external generation cleared
                    repo.markExternalTripSession(null)
                    BusLiveWriteResult.Success
                }
                else -> {
                    repo.endTrip(
                        orgId = current.orgId,
                        busKey = current.busKey,
                        driverUid = current.driverUid,
                        busDriverUids = bus.driverUids,
                        tripId = current.tripId
                    )
                }
            }

            val endedAtMs = timeProvider.nowMs()
            val shouldEmitSummary = current.phase != TripLifecyclePhase.ACQUIRING_FIRST_FIX
            val endedBy = when (reason) {
                TripEndReason.AUTO_MAX_DURATION -> TripEndedBy.AUTO_MAX_TIME
                TripEndReason.INTERRUPTED_RECOVERY -> TripEndedBy.RECOVERY
                else -> TripEndedBy.DRIVER
            }
            val finalizedSummary = if (shouldEmitSummary) {
                summaryBuilder.buildSummary(
                    endedAtMs = endedAtMs,
                    endedBy = endedBy,
                    pingsSent = current.counters.pingsSent,
                    boardedCount = latestBoardedCount,
                    droppedCount = latestDroppedCount,
                    absentCount = latestAbsentCount
                )
            } else {
                null
            }

            return when (writeRes) {
                is BusLiveWriteResult.Success -> {
                    budget.savePersistedActiveTrip(null)
                    budget.savePendingEndWrite(null)
                    activeBus = null
                    activeRepository = null
                    _completedTripSummary.value = finalizedSummary
                    _state.value = TripSessionState(
                        phase = TripLifecyclePhase.IDLE,
                        counters = current.counters,
                        budgetSnapshot = current.budgetSnapshot,
                        lastPingAtMs = current.lastPingAtMs
                    )
                    Result.success(writeRes)
                }
                is BusLiveWriteResult.QueuedOfflineEnd -> {
                    budget.savePendingEndWrite(writeRes.pending)
                    budget.savePersistedActiveTrip(null)
                    activeBus = null
                    activeRepository = null
                    _completedTripSummary.value = finalizedSummary
                    _state.value = TripSessionState(
                        phase = TripLifecyclePhase.IDLE,
                        counters = current.counters,
                        budgetSnapshot = current.budgetSnapshot,
                        lastPingAtMs = current.lastPingAtMs,
                        pendingOfflineEnd = writeRes.pending
                    )
                    Result.success(writeRes)
                }
                is BusLiveWriteResult.Failure -> {
                    budget.savePersistedActiveTrip(null)
                    activeBus = null
                    activeRepository = null
                    if (finalizedSummary != null) {
                        _completedTripSummary.value = finalizedSummary
                    }
                    if (!BusLiveRepository.isPermanentEndTripFailure(writeRes.failure) && !current.isDemoMode) {
                        val offlinePending = PendingEndWrite(
                            orgId = current.orgId,
                            busKey = current.busKey,
                            driverUid = current.driverUid,
                            tripId = current.tripId,
                            updatedAtMs = endedAtMs,
                            isPermanentFailure = false
                        )
                        budget.savePendingEndWrite(offlinePending)
                        _state.value = TripSessionState(
                            phase = TripLifecyclePhase.IDLE,
                            counters = current.counters,
                            budgetSnapshot = current.budgetSnapshot,
                            lastPingAtMs = current.lastPingAtMs,
                            pendingOfflineEnd = offlinePending,
                            isDemoMode = current.isDemoMode
                        )
                        Result.success(BusLiveWriteResult.QueuedOfflineEnd(offlinePending))
                    } else {
                        val permanentPending = if (current.isDemoMode) {
                            budget.savePendingEndWrite(null)
                            null
                        } else {
                            PendingEndWrite(
                                orgId = current.orgId,
                                busKey = current.busKey,
                                driverUid = current.driverUid,
                                tripId = current.tripId,
                                updatedAtMs = endedAtMs,
                                isPermanentFailure = true,
                                retryAttempts = 0,
                                nextRetryAllowedAtMs = endedAtMs
                            ).also { budget.savePendingEndWrite(it) }
                        }
                        _state.value = TripSessionState(
                            phase = TripLifecyclePhase.IDLE,
                            counters = current.counters,
                            budgetSnapshot = current.budgetSnapshot,
                            lastPingAtMs = current.lastPingAtMs,
                            lastErrorCode = writeRes.failure.diagnosticCode,
                            lastErrorMessage = writeRes.failure.messageEn,
                            permanentEndSyncFailure = permanentPending,
                            isDemoMode = current.isDemoMode
                        )
                        Result.failure(DriverLinkRepository.LinkFailureException(writeRes.failure))
                    }
                }
                else -> {
                    budget.savePersistedActiveTrip(null)
                    _state.value = TripSessionState(phase = TripLifecyclePhase.IDLE)
                    Result.success(writeRes)
                }
            }
        }

    suspend fun recoverAndEndInterruptedTrip(
        buses: List<BusSummary>,
        repository: BusLiveRepository
    ): Result<BusLiveWriteResult> = lifecycleMutex.withLock {
        val unclosed = _state.value.unclosedTripRecovery
            ?: budget.getPersistedActiveTrip()
            ?: return Result.success(BusLiveWriteResult.Success)
        recoverEndLocked(unclosed, buses, repository)
    }

    private suspend fun recoverEndLocked(
        unclosed: PersistedActiveTrip,
        buses: List<BusSummary>,
        repository: BusLiveRepository
    ): Result<BusLiveWriteResult> {
        val bus = buses.firstOrNull { it.busKey == unclosed.busKey }
        val driverUids = bus?.driverUids ?: listOf(unclosed.driverUid)

        val res = if (unclosed.tripMode == TripMode.MANUAL) {
            BusLiveWriteResult.Success
        } else {
            repository.endTrip(
                orgId = unclosed.orgId,
                busKey = unclosed.busKey,
                driverUid = unclosed.driverUid,
                busDriverUids = driverUids,
                tripId = unclosed.tripId
            )
        }
        val recoverySummary = TripSummaryBuilder.buildRecoverySummary(
            orgId = unclosed.orgId,
            busKey = unclosed.busKey,
            tripId = unclosed.tripId,
            driverUid = unclosed.driverUid,
            shift = unclosed.shift,
            startedAtMs = unclosed.startedAtMs,
            endedAtMs = timeProvider.nowMs(),
            pingsSent = unclosed.pingsSent
        )

        return when (res) {
            is BusLiveWriteResult.Success -> {
                budget.savePersistedActiveTrip(null)
                budget.savePendingEndWrite(null)
                _completedTripSummary.value = recoverySummary
                _state.value = _state.value.copy(unclosedTripRecovery = null, pendingOfflineEnd = null)
                Result.success(res)
            }
            is BusLiveWriteResult.QueuedOfflineEnd -> {
                budget.savePendingEndWrite(res.pending)
                budget.savePersistedActiveTrip(null)
                _completedTripSummary.value = recoverySummary
                _state.value = _state.value.copy(
                    unclosedTripRecovery = null,
                    pendingOfflineEnd = res.pending
                )
                Result.success(res)
            }
            is BusLiveWriteResult.Failure -> {
                _state.value = _state.value.copy(
                    lastErrorCode = res.failure.diagnosticCode,
                    lastErrorMessage = res.failure.messageEn
                )
                Result.failure(DriverLinkRepository.LinkFailureException(res.failure))
            }
            else -> Result.success(res)
        }
    }

    suspend fun flushPendingEndIfOnline(
        buses: List<BusSummary>,
        repository: BusLiveRepository
    ): Boolean {
        val pending = _state.value.pendingOfflineEnd
            ?: budget.getPendingEndWrite()?.takeUnless { it.isPermanentFailure }
            ?: return false
        if (!isOnlineProvider()) return false
        val bus = buses.firstOrNull { it.busKey == pending.busKey }
        val driverUids = bus?.driverUids ?: listOf(pending.driverUid)
        val res = repository.flushPendingEndWrite(pending, driverUids)
        return if (res is BusLiveWriteResult.Success) {
            budget.savePendingEndWrite(null)
            _state.value = _state.value.copy(pendingOfflineEnd = null)
            true
        } else {
            false
        }
    }

    /**
     * Retries a permanently-failed endTrip write up to MAX_PERMANENT_END_RETRIES (3) attempts
     * with increasing backoff. Demo guests never touch Firestore.
     */
    suspend fun retryPermanentEndSync(
        buses: List<BusSummary>,
        repository: BusLiveRepository,
        isDemoGuest: Boolean
    ): Result<BusLiveWriteResult> = lifecycleMutex.withLock {
        val current = _state.value
        if (isDemoGuest || current.isDemoMode) {
            budget.savePendingEndWrite(null)
            _state.value = current.copy(permanentEndSyncFailure = null, lastErrorCode = null, lastErrorMessage = null)
            return@withLock Result.success(BusLiveWriteResult.Success)
        }
        val pending = current.permanentEndSyncFailure
            ?: budget.getPendingEndWrite()?.takeIf { it.isPermanentFailure }
            ?: return@withLock Result.success(BusLiveWriteResult.Success)

        if (pending.retryAttempts >= MAX_PERMANENT_END_RETRIES) {
            return@withLock Result.failure(IllegalStateException("MAX_PERMANENT_END_RETRIES_EXCEEDED"))
        }

        val nowMs = timeProvider.nowMs()
        val waitMs = (pending.nextRetryAllowedAtMs - nowMs).coerceIn(0L, 10_000L)
        if (waitMs > 0L) {
            delay(waitMs)
        }

        val bus = buses.firstOrNull { it.busKey == pending.busKey }
        val driverUids = bus?.driverUids ?: listOf(pending.driverUid)
        val res = repository.flushPendingEndWrite(pending, driverUids)

        return@withLock when (res) {
            is BusLiveWriteResult.Success -> {
                budget.savePendingEndWrite(null)
                _state.value = _state.value.copy(
                    permanentEndSyncFailure = null,
                    lastErrorCode = null,
                    lastErrorMessage = null
                )
                Result.success(res)
            }
            is BusLiveWriteResult.QueuedOfflineEnd -> {
                val offlinePending = res.pending.copy(
                    isPermanentFailure = false,
                    retryAttempts = pending.retryAttempts,
                    nextRetryAllowedAtMs = 0L
                )
                budget.savePendingEndWrite(offlinePending)
                _state.value = _state.value.copy(
                    permanentEndSyncFailure = null,
                    pendingOfflineEnd = offlinePending
                )
                Result.success(res)
            }
            is BusLiveWriteResult.Failure -> {
                val nextAttempts = pending.retryAttempts + 1
                val backoffMs = PERMANENT_END_RETRY_BACKOFF_MS[
                    (nextAttempts - 1).coerceIn(0, PERMANENT_END_RETRY_BACKOFF_MS.lastIndex)
                ]
                val updated = pending.copy(
                    retryAttempts = nextAttempts,
                    nextRetryAllowedAtMs = timeProvider.nowMs() + backoffMs
                )
                budget.savePendingEndWrite(updated)
                _state.value = _state.value.copy(
                    permanentEndSyncFailure = updated,
                    lastErrorCode = res.failure.diagnosticCode,
                    lastErrorMessage = res.failure.messageEn
                )
                Result.failure(DriverLinkRepository.LinkFailureException(res.failure))
            }
            else -> Result.success(res)
        }
    }

    companion object {
        const val MAX_PERMANENT_END_RETRIES = 3
        val PERMANENT_END_RETRY_BACKOFF_MS = longArrayOf(1_000L, 2_000L, 4_000L)
    }
}
