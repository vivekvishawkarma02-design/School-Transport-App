package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AccountDeletionState
import com.example.data.AccountDeletionStateMachine
import com.example.data.ActiveTripEnder
import com.example.data.AppConfigManager
import com.example.data.AppConfigState
import com.example.data.AppLanguage
import com.example.data.AppThemeMode
import com.example.data.BusDataSource
import com.example.data.BusLiveRepository
import com.example.data.BusLiveWriteResult
import com.example.data.BusTripRepository
import com.example.data.BusUnlinkRunner
import com.example.data.ChildBusStatusRepository
import com.example.data.ConnectivityChecker
import com.example.data.DataSourceKind
import com.example.data.DataSourcePolicy
import com.example.data.DemoAccessSimulation
import com.example.data.DemoBusDataSource
import com.example.data.DriverAccessMonitor
import com.example.data.DriverAccessState
import com.example.data.DriverLinkRepository
import com.example.data.DriverPreferences
import com.example.data.DriverPrefsState
import com.example.data.DriverUiDataState
import com.example.data.FirebaseAuthDeletionRunner
import com.example.data.FirebaseRuntime
import com.example.data.ForegroundBusListenerController
import com.example.data.GoogleAuthHelper
import com.example.data.LinkActionResult
import com.example.data.LocalDataWiper
import com.example.data.TransportRepoBundle
import com.example.data.TripEndReason
import com.example.data.TripHistoryDiagnostics
import com.example.data.TripLifecyclePhase
import com.example.data.TripSessionState
import com.example.data.BoardingSyncDiagnostics
import com.example.domain.BoardingConflictNotice
import com.example.domain.BoardingCounters
import com.example.domain.BoardingStateMachine
import com.example.domain.BoardingUndoToken
import com.example.domain.IstDateClassifier
import com.example.domain.LinkErrorCode
import com.example.domain.LinkErrorMapper
import com.example.domain.LinkFailure
import com.example.domain.MarkTransitionResult
import com.example.domain.PingPolicyConfig
import com.example.domain.SystemTimeProvider
import com.example.domain.TimeProvider
import com.example.location.DemoLocationWalkerSource
import com.example.location.DeviceLocationHelpers
import com.example.location.PlayServicesLocationSource
import com.example.location.TripControllerRegistry
import com.example.model.BoardingStatus
import com.example.model.BusLiveSnapshot
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.BusSummary
import com.example.model.BusTripSummary
import com.example.model.ChildBusStatusRecord
import com.example.model.RouteShift
import com.example.model.TripMode
import com.example.ui.screens.BoardingScreenState
import com.example.ui.screens.TripHistoryUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class DriverSessionInfo(
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val isDemoGuest: Boolean = false
) {
    val uidTail: String
        get() = if (uid.length > 6) uid.takeLast(6) else uid.ifBlank { "—" }
}

sealed interface AddBusUiState {
    data object Idle : AddBusUiState
    data object Submitting : AddBusUiState
    data class Error(val failure: LinkFailure) : AddBusUiState
}

class TransportViewModel(
    private val appContext: Context,
    private val timeProvider: TimeProvider = SystemTimeProvider
) : ViewModel() {

    private val configManager = AppConfigManager(appContext)
    private val preferences = DriverPreferences(appContext)
    private val demoDataSource = DemoBusDataSource(timeProvider)
    private val tripStateMachine = TripControllerRegistry.getOrCreate(appContext)

    var pendingJoinCleanupHook: suspend (String) -> Unit = {}
    var memberActiveCheckHook: suspend (orgId: String, uid: String) -> Result<Boolean> = { _, _ -> Result.success(false) }
    var activeOrgIdProviderHook: () -> String? = { selectedBus.value?.orgId }

    private val accessMonitor: DriverAccessMonitor = DriverAccessMonitor(
        scope = viewModelScope,
        timeProvider = timeProvider,
        memberActiveChecker = { orgId, uid -> memberActiveCheckHook(orgId, uid) },
        onConfirmedAccessLost = {
            tripStateMachine.endTripLocallyOnAccessLoss()
        },
        onAccessRestored = {
            val bus = selectedBus.value
            val todayIso = IstDateClassifier.todayIst(timeProvider.nowMs()).toIsoString()
            val flushed = activeBoardingRepository().flushPendingQueue(bus?.busKey.orEmpty(), todayIso, _boardingRecords.value, forceRetry = true, activeShift = activeBoardingShiftFilter())
            if (bus != null) _boardingRecords.value = flushed
            activeTripRepository().flushPendingTrips()
        },
        currentUidProvider = { _session.value.uid },
        currentOrgIdProvider = { selectedBus.value?.orgId ?: activeOrgIdProviderHook() }
    )

    private val repos = TransportRepoBundle(
        appContext = appContext,
        timeProvider = timeProvider,
        demoDataSource = demoDataSource,
        writeExpireAtTimestampProvider = { configState.value.writeExpireAtTimestamp },
        isUploadPausedProvider = { accessMonitor.state.value.isPausedForAccess },
        onWritePermissionDenied = { orgId, path -> accessMonitor.onWritePermissionDenied(orgId, path) },
        contractV11EnabledProvider = { configState.value.busContractV11Enabled },
        activeTripIdProvider = { tripStateMachine.state.value.takeIf { it.isTripActiveOrStarting }?.tripId }
    )
    private val linkRepository get() = repos.linkRepository
    private val firestoreLiveRepository get() = repos.firestoreLiveRepository
    private val demoLiveRepository get() = repos.demoLiveRepository
    private val firestoreBoardingRepository get() = repos.firestoreBoardingRepository
    private val demoBoardingRepository get() = repos.demoBoardingRepository
    private val firestoreTripRepository get() = repos.firestoreTripRepository
    private val demoTripRepository get() = repos.demoTripRepository

    private val listenerController = ForegroundBusListenerController(viewModelScope, timeProvider)

    private val deletionStateMachine = AccountDeletionStateMachine(
        busUnlinker = BusUnlinkRunner { orgId, busKey, uid ->
            if (isUsingFirestoreForCurrentSession()) {
                linkRepository.selfUnlinkBus(orgId, busKey, uid)
            } else {
                demoDataSource.demoUnlink(busKey)
                Result.success(Unit)
            }
        },
        authDeletionRunner = FirebaseAuthDeletionRunner { FirebaseRuntime.authOrNull(appContext) },
        localDataWiper = LocalDataWiper {
            listenerController.clearAll()
            firestoreBoardingRepository.clearAllLocal(); demoBoardingRepository.clearAllLocal()
            firestoreTripRepository.clearAllLocal(); demoTripRepository.clearAllLocal()
            demoDataSource.resetDemo(); DemoAccessSimulation.setMembershipRemoved(false)
            accessMonitor.resetOnSignOut(); preferences.clearSessionAndData(); tripStateMachine.clearPersistedTripData()
            planCoordinator.wipeAllOnSignOutOrDelete(); FirebaseRuntime.clearFirestorePersistence(appContext)
            GoogleAuthHelper.signOutSafely(appContext)
        },
        connectivityChecker = ConnectivityChecker { FirebaseRuntime.isNetworkConnected(appContext) },
        activeTripEnder = ActiveTripEnder { tripStateMachine.endTrip(TripEndReason.ACCOUNT_DELETE).map { } },
        pendingJoinCleanupRunner = com.example.data.PendingJoinCleanupRunner { uid -> pendingJoinCleanupHook(uid) }
    )

    val configState: StateFlow<AppConfigState> = configManager.configState
    val prefsState: StateFlow<DriverPrefsState> = preferences.state
    val dataState: StateFlow<DriverUiDataState> = listenerController.state
    val deletionState: StateFlow<AccountDeletionState> = deletionStateMachine.state
    val tripState: StateFlow<TripSessionState> = tripStateMachine.state
    val accessState: StateFlow<DriverAccessState> = accessMonitor.state

    private val _session = MutableStateFlow(DriverSessionInfo())
    val session: StateFlow<DriverSessionInfo> = _session.asStateFlow()

    private val isDemoGuestState: StateFlow<Boolean> = _session
        .map { it.isDemoGuest }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private fun isUsingFirestoreForCurrentSession(): Boolean =
        DataSourcePolicy.shouldUseFirestoreForSession(
            useFirestoreDataSource = configState.value.useFirestoreDataSource,
            isDemoGuest = _session.value.isDemoGuest
        )

    private val _isForeground = MutableStateFlow(false)
    private val _isAppUnlocked = MutableStateFlow(false)
    val isAppUnlocked: StateFlow<Boolean> = _isAppUnlocked.asStateFlow()

    private val _addBusState = MutableStateFlow<AddBusUiState>(AddBusUiState.Idle)
    val addBusState: StateFlow<AddBusUiState> = _addBusState.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isUnlinking = MutableStateFlow(false)
    val isUnlinking: StateFlow<Boolean> = _isUnlinking.asStateFlow()

    private val _otherDriverRunningTrip = MutableStateFlow<BusLiveSnapshot?>(null)
    val otherDriverRunningTrip: StateFlow<BusLiveSnapshot?> = _otherDriverRunningTrip.asStateFlow()

    private val _isCheckingLiveConflict = MutableStateFlow(false)
    val isCheckingLiveConflict: StateFlow<Boolean> = _isCheckingLiveConflict.asStateFlow()

    private val _isNetworkOnline = MutableStateFlow(true)
    val isNetworkOnline: StateFlow<Boolean> = _isNetworkOnline.asStateFlow()

    private val _boardingShift = MutableStateFlow(RouteShift.MORNING)
    private val _boardingRecords = MutableStateFlow<Map<String, ChildBusStatusRecord>>(emptyMap())
    private val _boardingLoading = MutableStateFlow(false)
    private val _activeUndo = MutableStateFlow<BoardingUndoToken?>(null)
    private val _conflictNotice = MutableStateFlow<BoardingConflictNotice?>(null)

    private val _historyState = MutableStateFlow(TripHistoryUiState())
    val historyState: StateFlow<TripHistoryUiState> = _historyState.asStateFlow()

    private val _selectedHistoryTrip = MutableStateFlow<BusTripSummary?>(null)
    val selectedHistoryTrip: StateFlow<BusTripSummary?> = _selectedHistoryTrip.asStateFlow()

    private val _endSummaryToDisplay = MutableStateFlow<BusTripSummary?>(null)
    val endSummaryToDisplay: StateFlow<BusTripSummary?> = _endSummaryToDisplay.asStateFlow()

    private val _isFinishingTripFromScreen = MutableStateFlow(false)
    val isFinishingTripFromScreen: StateFlow<Boolean> = _isFinishingTripFromScreen.asStateFlow()

    private val _isRetryingEndSync = MutableStateFlow(false)
    val isRetryingEndSync: StateFlow<Boolean> = _isRetryingEndSync.asStateFlow()

    private val completedSummaryMutex = Mutex()
    private var lastHandledCompletedTripKey: String? = null

    val boardingDiagnostics: StateFlow<BoardingSyncDiagnostics> = combine(
        configState,
        session,
        firestoreBoardingRepository.diagnostics,
        demoBoardingRepository.diagnostics
    ) { cfg, sess, fsDiag, demoDiag ->
        if (DataSourcePolicy.shouldUseFirestoreForSession(cfg.useFirestoreDataSource, sess.isDemoGuest)) fsDiag else demoDiag
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), BoardingSyncDiagnostics())

    val tripHistoryDiagnostics: StateFlow<TripHistoryDiagnostics> = combine(
        configState,
        session,
        firestoreTripRepository.diagnostics,
        demoTripRepository.diagnostics
    ) { cfg, sess, fsDiag, demoDiag ->
        if (DataSourcePolicy.shouldUseFirestoreForSession(cfg.useFirestoreDataSource, sess.isDemoGuest)) fsDiag else demoDiag
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), TripHistoryDiagnostics())

    val selectedBus: StateFlow<BusSummary?> = combine(
        dataState,
        prefsState
    ) { uiData, prefs ->
        val buses = uiData.buses
        if (buses.isEmpty()) {
            null
        } else {
            val savedKey = prefs.selectedBusKey
            buses.firstOrNull { it.busKey == savedKey } ?: buses.first()
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    val planCoordinator: PlanAndAdsCoordinator = PlanAndAdsCoordinator(
        appContext, viewModelScope, timeProvider, configState, selectedBus, tripState, repos.trustedClockGateway,
        isDemoGuestFlow = isDemoGuestState
    )

    val boardingScreenState: StateFlow<BoardingScreenState> = combine(
        selectedBus, tripState, _boardingShift, _boardingRecords, boardingDiagnostics
    ) { bus, trip, chosenShift, records, diag ->
        Triple(Triple(bus, trip, chosenShift), records, diag)
    }.combine(
        combine(
            _otherDriverRunningTrip, _boardingLoading, _isNetworkOnline, _activeUndo, _conflictNotice
        ) { otherTrip, loading, online, undo, conflict ->
            listOf<Any?>(otherTrip, loading, online, undo, conflict)
        }
    ) { left, extras -> left to extras }.combine(
        combine(configState, session) { cfg, sess -> cfg to sess.isDemoGuest }
    ) { (left, extras), (cfg, isDemoGuest) ->
        buildBoardingScreenState(
            bus = left.first.first, trip = left.first.second, chosenShift = left.first.third,
            records = left.second, diag = left.third,
            otherTrip = extras[0] as BusLiveSnapshot?, loading = extras[1] as Boolean,
            online = extras[2] as Boolean, undo = extras[3] as BoardingUndoToken?,
            conflict = extras[4] as BoardingConflictNotice?, config = cfg, nowMs = timeProvider.nowMs(),
            isDemoGuest = isDemoGuest
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), BoardingScreenState())

    init {
        configManager.initializeAsync()

        viewModelScope.launch {
            planCoordinator.uiState.collect { u ->
                tripStateMachine.updatePolicyConfig(
                    PingPolicyConfig.forResolvedPlan(u.effectiveConfig, u.resolvedPlan.effectiveTier, u.effectiveConfig.planGatingEnabled)
                )
            }
        }

        viewModelScope.launch {
            var lastV11 = configState.value.busContractV11Enabled
            combine(
                session,
                configState,
                _isForeground
            ) { currentSession, config, foreground ->
                Triple(currentSession, config, foreground)
            }.collect { (currentSession, config, foreground) ->
                val useFirestoreForSession = DataSourcePolicy.shouldUseFirestoreForSession(
                    useFirestoreDataSource = config.useFirestoreDataSource,
                    isDemoGuest = currentSession.isDemoGuest
                )
                val effectiveUid = when {
                    currentSession.uid.isNotBlank() -> currentSession.uid
                    !config.useFirestoreDataSource && prefsState.value.demoModeEntered -> DEMO_DRIVER_UID
                    else -> null
                }
                val activeSource: BusDataSource? = when {
                    effectiveUid == null -> null
                    useFirestoreForSession -> repos.firestoreDataSource
                    else -> demoDataSource
                }
                listenerController.configure(
                    uid = effectiveUid,
                    dataSource = activeSource,
                    foreground = foreground
                )
                if (config.busContractV11Enabled != lastV11) {
                    lastV11 = config.busContractV11Enabled
                    if (useFirestoreForSession && foreground && dataState.value.buses.isNotEmpty()) {
                        listenerController.retry()
                    }
                }
                if (foreground) {
                    refreshNetworkConnectivity()
                    effectiveUid?.let { tripStateMachine.inspectStartupRecovery(it) }
                    tripStateMachine.flushPendingEndIfOnline(
                        buses = dataState.value.buses,
                        repository = activeLiveRepository()
                    )
                }
            }
        }

        // Single-get check on selected bus open + budget refresh
        viewModelScope.launch {
            selectedBus.collect { bus ->
                if (bus != null && _isForeground.value) {
                    tripStateMachine.refreshBudgetForBus(bus.busKey)
                    refreshSelectedBusLiveConflict(bus)
                } else {
                    _otherDriverRunningTrip.value = null
                }
            }
        }

        // Auto-clear selectedBusKey if the selected bus is no longer returned by the server
        viewModelScope.launch {
            dataState.collect { state ->
                if (!state.isLoading && !state.isFromCache) {
                    val saved = prefsState.value.selectedBusKey
                    if (saved != null && state.buses.isNotEmpty() && state.buses.none { it.busKey == saved }) {
                        preferences.putSelectedBusKey(state.buses.first().busKey)
                    } else if (saved != null && state.buses.isEmpty() && state.removedBusNoticeName != null) {
                        preferences.putSelectedBusKey(null)
                    }
                }
            }
        }

        viewModelScope.launch {
            firestoreBoardingRepository.initializeDiagnostics()
            demoBoardingRepository.initializeDiagnostics()
            firestoreTripRepository.initializeDiagnostics()
            demoTripRepository.initializeDiagnostics()
        }

        // Persist completed trip summaries (user stop, notification stop, auto-end, or crash recovery)
        viewModelScope.launch {
            tripStateMachine.completedTripSummary.collect { summary ->
                if (summary != null) {
                    handleCompletedSummary(summary = summary, openSummaryScreen = false)
                }
            }
        }

        TripControllerRegistry.accessDeniedListener = { orgId, path ->
            accessMonitor.onWritePermissionDenied(orgId, path)
        }
        viewModelScope.launch {
            combine(boardingDiagnostics, tripHistoryDiagnostics) { b, t -> b.pendingCount + t.pendingTripsCount }
                .collect { accessMonitor.updatePendingUploadsCount(it) }
        }
        viewModelScope.launch {
            TripControllerRegistry.autoEndedMessageFlag.collect { autoEnded ->
                if (autoEnded) {
                    TripControllerRegistry.consumeAutoEndedNotice()
                    showBanner(appContext.getString(com.example.R.string.trip_auto_ended_banner))
                }
            }
        }
    }

    fun checkAccessAgain() {
        viewModelScope.launch { accessMonitor.checkAgain() }
    }

    fun setDemoMembershipRemoved(removed: Boolean) {
        DemoAccessSimulation.setMembershipRemoved(removed)
        accessMonitor.setDemoMembershipRemoved(removed)
    }

    private fun activeLiveRepository(): BusLiveRepository =
        if (isUsingFirestoreForCurrentSession()) firestoreLiveRepository else demoLiveRepository

    private fun activeBoardingRepository(): ChildBusStatusRepository =
        if (isUsingFirestoreForCurrentSession()) firestoreBoardingRepository else demoBoardingRepository

    private fun activeTripRepository(): BusTripRepository =
        if (isUsingFirestoreForCurrentSession()) firestoreTripRepository else demoTripRepository

    fun refreshNetworkConnectivity(): Boolean {
        val online = !isUsingFirestoreForCurrentSession() || FirebaseRuntime.isNetworkConnected(appContext)
        _isNetworkOnline.value = online
        return online
    }

    fun onForegroundChanged(foreground: Boolean) {
        _isForeground.value = foreground
        if (foreground) {
            refreshNetworkConnectivity()
            selectedBus.value?.let { bus ->
                viewModelScope.launch {
                    refreshSelectedBusLiveConflict(bus)
                    tripStateMachine.flushPendingEndIfOnline(
                        buses = dataState.value.buses,
                        repository = activeLiveRepository()
                    )
                    val todayIso = IstDateClassifier.todayIst(timeProvider.nowMs()).toIsoString()
                    val flushed = activeBoardingRepository().flushPendingQueue(
                        busKey = bus.busKey,
                        dateIso = todayIso,
                        currentRecords = _boardingRecords.value,
                        activeShift = activeBoardingShiftFilter()
                    )
                    _boardingRecords.value = flushed
                    activeTripRepository().flushPendingTrips()
                }
            }
        }
    }

    suspend fun refreshSelectedBusLiveConflict(bus: BusSummary): Boolean {
        val uid = _session.value.uid
        if (uid.isBlank() || uid !in bus.driverUids || planCoordinator.resolveForBus(bus).tripMode == TripMode.MANUAL) {
            _otherDriverRunningTrip.value = null
            return false
        }
        val online = refreshNetworkConnectivity()
        if (!online) return false
        _isCheckingLiveConflict.value = true
        return try {
            val snap = activeLiveRepository().fetchLiveStatus(bus.orgId, bus.busKey).getOrNull()
            val otherRunning = snap != null &&
                snap.isActivelyRunning(timeProvider.nowMs()) &&
                snap.driverUid.isNotBlank() &&
                snap.driverUid != uid
            _otherDriverRunningTrip.value = if (otherRunning) snap else null
            otherRunning
        } finally {
            _isCheckingLiveConflict.value = false
        }
    }

    fun prepareStartTrip(bus: BusSummary, shift: RouteShift = RouteShift.MORNING, onReady: () -> Unit) {
        planCoordinator.prepareTripStartFlow(
            bus = bus,
            shift = shift,
            refreshConflictAndStartGps = { target -> refreshSelectedBusLiveConflict(target) },
            onProceedToConsent = {
                val isManual = planCoordinator.resolveForBus(bus).tripMode == TripMode.MANUAL
                if (isManual || (_otherDriverRunningTrip.value == null && refreshNetworkConnectivity())) {
                    onReady()
                }
            }
        )
    }

    private fun launchTrip(bus: BusSummary, shift: RouteShift, resume: Boolean, onDone: () -> Unit, onExpired: () -> Unit = {}) {
        val uid = _session.value.uid.takeIf { it.isNotBlank() && it in bus.driverUids } ?: return
        val isDemo = !isUsingFirestoreForCurrentSession()
        val stops = resolveStopsForShift(bus, shift).ifEmpty { return }
        val cfg = planCoordinator.effectiveConfig()
        val resolved = planCoordinator.resolveForBus(bus)
        val policyCfg = PingPolicyConfig.forResolvedPlan(cfg, resolved.effectiveTier, cfg.planGatingEnabled)
        val effectiveMode = if (resume) tripState.value.unclosedTripRecovery?.tripMode ?: resolved.tripMode else resolved.tripMode
        val src = if (effectiveMode == TripMode.MANUAL || isDemo) DemoLocationWalkerSource(stops, timeProvider) else PlayServicesLocationSource(appContext, timeProvider)
        viewModelScope.launch {
            if (resume) {
                val r = tripStateMachine.resumeInterruptedTrip(bus, uid, stops, activeLiveRepository(), src, policyCfg, isDemo, resolved.effectiveTier)
                if (r.getOrNull() == true) onDone() else if (r.getOrNull() == false) onExpired()
            } else {
                val r = tripStateMachine.startTrip(bus, uid, shift, stops, activeLiveRepository(), src, policyCfg, isDemo, resolved.tripMode, resolved.effectiveTier)
                if (r.isSuccess) { planCoordinator.onTripStartedConsumeGateCreditsIfNeeded(); onDone() }
            }
        }
    }

    fun startConfirmedTrip(bus: BusSummary, shift: RouteShift, onStarted: () -> Unit) =
        launchTrip(bus, shift, resume = false, onDone = onStarted)

    fun resumeInterruptedTrip(bus: BusSummary, shift: RouteShift, onResumed: () -> Unit, onExpiredEnded: () -> Unit = {}) =
        launchTrip(bus, shift, resume = true, onDone = onResumed, onExpired = onExpiredEnded)

    fun markManualStopReached(stopOrder: Int) = tripStateMachine.markManualStopReached(stopOrder)
    fun undoLastManualStop() = tripStateMachine.undoLastManualStop()
    fun updateTripLiveStatus(code: com.example.model.BusLiveStatusCode, note: com.example.model.BusLiveStatusNoteCode?) =
        tripStateMachine.updateLiveStatus(code, note)

    fun unmarkedOrNotDroppedCountForActiveTrip(): Int {
        val counters = boardingScreenState.value.counters
        return counters.waiting + counters.boarded
    }

    private suspend fun handleCompletedSummary(
        summary: BusTripSummary,
        openSummaryScreen: Boolean
    ): BusTripSummary = completedSummaryMutex.withLock {
        val key = "${summary.busKey}_${summary.tripId}"
        val saved = if (lastHandledCompletedTripKey == key) {
            _endSummaryToDisplay.value ?: summary
        } else {
            lastHandledCompletedTripKey = key
            val submitted = activeTripRepository().submitCompletedTrip(summary)
            tripStateMachine.consumeCompletedTripSummary()
            selectedBus.value?.let { bus ->
                if (bus.busKey == submitted.busKey) {
                    val cached = activeTripRepository().loadCachedHistory(bus.busKey)
                    _historyState.value = _historyState.value.copy(trips = cached)
                }
            }
            submitted
        }
        if (openSummaryScreen) {
            _endSummaryToDisplay.value = saved
        }
        saved
    }

    fun endRunningTrip(
        onlineMessage: String,
        offlineQueuedMessage: String,
        permanentFailureMessage: String = "",
        onFinished: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isFinishingTripFromScreen.value = true
            try {
                val counters = boardingScreenState.value.counters
                tripStateMachine.updateBoardingCounts(
                    boardedCount = counters.boarded + counters.dropped,
                    droppedCount = counters.dropped,
                    absentCount = counters.absent
                )
                val res = tripStateMachine.endTrip(TripEndReason.USER_TAP)
                val writeResult = res.getOrNull()
                if (writeResult is BusLiveWriteResult.QueuedOfflineEnd) {
                    showBanner(offlineQueuedMessage)
                } else if (res.isFailure && permanentFailureMessage.isNotBlank()) {
                    showBanner(permanentFailureMessage)
                } else if (res.isSuccess) {
                    showBanner(onlineMessage)
                }
                val summary = tripStateMachine.completedTripSummary.value
                val producedSummary = if (summary != null) {
                    handleCompletedSummary(summary = summary, openSummaryScreen = true)
                    true
                } else {
                    false
                }
                onFinished(producedSummary)
            } finally {
                _isFinishingTripFromScreen.value = false
            }
        }
    }

    fun retryPermanentEndTripSync(
        successMessage: String,
        offlineQueuedMessage: String,
        exhaustedMessage: String,
        failedMessage: String
    ) {
        if (_isRetryingEndSync.value) return
        viewModelScope.launch {
            _isRetryingEndSync.value = true
            try {
                val isDemo = !isUsingFirestoreForCurrentSession()
                val res = tripStateMachine.retryPermanentEndSync(
                    buses = dataState.value.buses,
                    repository = if (isDemo) demoLiveRepository else activeLiveRepository(),
                    isDemoGuest = isDemo
                )
                val writeResult = res.getOrNull()
                when {
                    writeResult is BusLiveWriteResult.QueuedOfflineEnd -> showBanner(offlineQueuedMessage)
                    res.isSuccess -> showBanner(successMessage)
                    else -> {
                        val pending = tripStateMachine.state.value.permanentEndSyncFailure
                        if (pending != null && pending.retryAttempts >= com.example.data.TripStateMachine.MAX_PERMANENT_END_RETRIES) {
                            showBanner(exhaustedMessage)
                        } else {
                            showBanner(failedMessage)
                        }
                    }
                }
            } finally {
                _isRetryingEndSync.value = false
            }
        }
    }

    fun dismissEndSummary() {
        _endSummaryToDisplay.value = null
    }

    fun openBoardingForSelectedBus(shiftOverride: RouteShift? = null) {
        val bus = selectedBus.value ?: return
        val trip = tripState.value
        val activeShift = when {
            shiftOverride != null -> BoardingStateMachine.normalizeShift(shiftOverride)
            trip.isTripActiveOrStarting && trip.busKey == bus.busKey -> BoardingStateMachine.normalizeShift(trip.shift)
            else -> {
                val firstShift = bus.routes.firstOrNull { it.stops.isNotEmpty() }?.shift
                BoardingStateMachine.normalizeShift(firstShift ?: RouteShift.MORNING)
            }
        }
        _boardingShift.value = activeShift
        refreshBoardingData()
    }

    private fun resolveActiveBoardingShift(): RouteShift {
        val bus = selectedBus.value
        val trip = tripState.value
        return if (trip.isTripActiveOrStarting && bus != null && trip.busKey == bus.busKey) {
            BoardingStateMachine.normalizeShift(trip.shift)
        } else {
            BoardingStateMachine.normalizeShift(_boardingShift.value)
        }
    }

    private fun activeBoardingShiftFilter(): RouteShift? =
        if (configState.value.busContractV11Enabled) resolveActiveBoardingShift() else null

    fun selectBoardingShift(shift: RouteShift) {
        _boardingShift.value = BoardingStateMachine.normalizeShift(shift)
        if (configState.value.busContractV11Enabled) {
            _boardingRecords.value = emptyMap()
            _activeUndo.value = null
            refreshBoardingData()
        }
    }

    fun refreshBoardingData() {
        val bus = selectedBus.value ?: return
        val uid = _session.value.uid
        val repo = activeBoardingRepository()
        val todayIso = IstDateClassifier.todayIst(timeProvider.nowMs()).toIsoString()
        val v11 = configState.value.busContractV11Enabled
        val shiftFilter = if (v11) resolveActiveBoardingShift() else null
        fun isStillCurrent() = selectedBus.value?.busKey == bus.busKey && (!v11 || activeBoardingShiftFilter() == shiftFilter)

        viewModelScope.launch {
            _boardingLoading.value = true
            try {
                val cached = repo.loadCachedToday(bus.busKey, todayIso, shiftFilter)
                if (!isStillCurrent()) return@launch
                if (v11 || (_boardingRecords.value.isEmpty() && cached.isNotEmpty())) {
                    _boardingRecords.value = cached
                }
                if (refreshNetworkConnectivity()) {
                    refreshSelectedBusLiveConflict(bus)
                    val base = if (v11) _boardingRecords.value.filterValues {
                        BoardingStateMachine.normalizeShift(it.shift) == shiftFilter
                    } else _boardingRecords.value
                    val flushed = repo.flushPendingQueue(bus.busKey, todayIso, base, activeShift = shiftFilter)
                    if (!isStillCurrent()) return@launch
                    _boardingRecords.value = flushed

                    val serverRecords = repo.fetchServerToday(bus, todayIso, shiftFilter).getOrNull()
                    if (serverRecords != null) {
                        val pendingOps = repo.loadPendingOpsMap(shiftFilter)
                        val studentNames = bus.routes.flatMap { it.stops }.flatMap { it.students }
                            .associate { it.childKey to it.childName }
                        val (merged, conflict) = BoardingStateMachine.mergeServerRecords(
                            localRecords = flushed, serverRecords = serverRecords,
                            pendingOpsByChildKey = pendingOps, currentUid = uid, studentNamesByKey = studentNames
                        )
                        if (!isStillCurrent()) return@launch
                        _boardingRecords.value = merged
                        repo.saveLocalRecordsSnapshot(bus.busKey, todayIso, merged, activeShift = shiftFilter)
                        if (conflict != null) _conflictNotice.value = conflict
                    }
                }
                syncBoardingCountsToTripStateMachine()
            } finally {
                _boardingLoading.value = false
            }
        }
    }

    fun retryBoardingSync() {
        val bus = selectedBus.value ?: return
        val todayIso = IstDateClassifier.todayIst(timeProvider.nowMs()).toIsoString()
        val shiftFilter = activeBoardingShiftFilter()
        viewModelScope.launch {
            if (!refreshNetworkConnectivity()) return@launch
            _boardingRecords.value = activeBoardingRepository().flushPendingQueue(
                bus.busKey, todayIso, _boardingRecords.value, forceRetry = true, activeShift = shiftFilter
            )
        }
    }

    fun markStudentStatus(student: BusStudent, stopOrder: Int?, targetStatus: BoardingStatus) {
        val bus = selectedBus.value ?: return
        val uid = _session.value.uid
        val v11 = configState.value.busContractV11Enabled
        val activeShift = resolveActiveBoardingShift()
        val shiftFilter = if (v11) activeShift else null
        val blocked = !v11 && _otherDriverRunningTrip.value != null
        val activeTripId = tripState.value.takeIf { it.isTripActiveOrStarting && it.busKey == bus.busKey }
            ?.tripId ?: "DAY_${IstDateClassifier.todayIst(timeProvider.nowMs()).toCompactString()}"
        val todayIst = IstDateClassifier.todayIst(timeProvider.nowMs())
        val docId = BoardingStateMachine.resolveDocId(student.childKey, todayIst, activeShift, v11)

        viewModelScope.launch {
            val repo = activeBoardingRepository()
            val pendingOps = repo.loadPendingOpsMap(shiftFilter)
            val existingRec = _boardingRecords.value[student.childKey]
            val hasUnsentCreate = pendingOps[student.childKey]?.docId == docId && existingRec?.serverExists != true
            val res = BoardingStateMachine.applySingleMark(
                bus, uid, activeTripId, activeShift, student.childKey, student.childName, stopOrder,
                targetStatus, existingRec, hasUnsentCreate, blocked, timeProvider.nowMs(), useShiftAwareDocIds = v11
            )
            if (res is MarkTransitionResult.Applied) {
                _activeUndo.value = res.undoToken
                _boardingRecords.value = repo.enqueueAndSync(
                    bus, todayIst.toIsoString(), res.ops, res.cancelPendingDocIds, _boardingRecords.value, activeShift = shiftFilter
                )
                syncBoardingCountsToTripStateMachine()
            }
        }
    }

    fun markStopAllBoarded(stop: BusStop) {
        val bus = selectedBus.value ?: return
        val uid = _session.value.uid
        val v11 = configState.value.busContractV11Enabled
        val activeShift = resolveActiveBoardingShift()
        val shiftFilter = if (v11) activeShift else null
        val blocked = !v11 && _otherDriverRunningTrip.value != null
        val activeTripId = tripState.value.takeIf { it.isTripActiveOrStarting && it.busKey == bus.busKey }
            ?.tripId ?: "DAY_${IstDateClassifier.todayIst(timeProvider.nowMs()).toCompactString()}"
        val todayIst = IstDateClassifier.todayIst(timeProvider.nowMs())

        viewModelScope.launch {
            val repo = activeBoardingRepository()
            val unsentIds = repo.loadPendingOpsMap(shiftFilter).values.map { it.docId }.toSet()
            val studentsAtStop = BoardingStateMachine.resolveStopsForShift(bus, activeShift)
                .firstOrNull { it.stop.order == stop.order }?.students.orEmpty()
            val res = BoardingStateMachine.applyStopAllBoarded(
                bus, uid, activeTripId, activeShift, stop.order, studentsAtStop,
                _boardingRecords.value, unsentIds, blocked, timeProvider.nowMs(), useShiftAwareDocIds = v11
            )
            if (res is MarkTransitionResult.Applied) {
                _activeUndo.value = res.undoToken
                _boardingRecords.value = repo.enqueueAndSync(
                    bus, todayIst.toIsoString(), res.ops, res.cancelPendingDocIds, _boardingRecords.value, activeShift = shiftFilter
                )
                syncBoardingCountsToTripStateMachine()
            }
        }
    }

    fun markSchoolDropAll(schoolStopOrder: Int?) {
        val bus = selectedBus.value ?: return
        val uid = _session.value.uid
        val v11 = configState.value.busContractV11Enabled
        val activeShift = resolveActiveBoardingShift()
        val shiftFilter = if (v11) activeShift else null
        val blocked = !v11 && _otherDriverRunningTrip.value != null
        val activeTripId = tripState.value.takeIf { it.isTripActiveOrStarting && it.busKey == bus.busKey }
            ?.tripId ?: "DAY_${IstDateClassifier.todayIst(timeProvider.nowMs()).toCompactString()}"
        val todayIst = IstDateClassifier.todayIst(timeProvider.nowMs())

        viewModelScope.launch {
            val repo = activeBoardingRepository()
            val res = BoardingStateMachine.applySchoolDropAllBoarded(
                bus, uid, activeTripId, activeShift, schoolStopOrder,
                _boardingRecords.value, blocked, timeProvider.nowMs(), useShiftAwareDocIds = v11
            )
            if (res is MarkTransitionResult.Applied) {
                _activeUndo.value = res.undoToken
                _boardingRecords.value = repo.enqueueAndSync(
                    bus, todayIst.toIsoString(), res.ops, res.cancelPendingDocIds, _boardingRecords.value, activeShift = shiftFilter
                )
                syncBoardingCountsToTripStateMachine()
            }
        }
    }

    fun undoLastBoardingMark() {
        val bus = selectedBus.value ?: return
        val token = _activeUndo.value ?: return
        val uid = _session.value.uid
        val v11 = configState.value.busContractV11Enabled
        val activeShift = resolveActiveBoardingShift()
        val shiftFilter = if (v11) activeShift else null
        val activeTripId = tripState.value.takeIf { it.isTripActiveOrStarting && it.busKey == bus.busKey }
            ?.tripId ?: "DAY_${IstDateClassifier.todayIst(timeProvider.nowMs()).toCompactString()}"
        val todayIst = IstDateClassifier.todayIst(timeProvider.nowMs())

        viewModelScope.launch {
            val repo = activeBoardingRepository()
            val unsentIds = repo.loadAllPendingDocIds()
            val res = BoardingStateMachine.applyUndo(
                bus, uid, activeTripId, activeShift, token,
                _boardingRecords.value, unsentIds, timeProvider.nowMs(), useShiftAwareDocIds = v11
            )
            _activeUndo.value = null
            if (res is MarkTransitionResult.Applied) {
                _boardingRecords.value = repo.enqueueAndSync(
                    bus, todayIst.toIsoString(), res.ops, res.cancelPendingDocIds, _boardingRecords.value, activeShift = shiftFilter
                )
                syncBoardingCountsToTripStateMachine()
            }
        }
    }

    fun dismissConflictNotice() {
        _conflictNotice.value = null
    }

    fun openTripHistory() {
        refreshTripHistory()
    }

    fun refreshTripHistory() {
        val bus = selectedBus.value ?: return
        val tripRepo = activeTripRepository()
        viewModelScope.launch {
            _historyState.value = _historyState.value.copy(isRefreshing = true)
            val cached = tripRepo.loadCachedHistory(bus.busKey)
            if (cached.isNotEmpty()) {
                _historyState.value = _historyState.value.copy(trips = cached)
            }
            val online = refreshNetworkConnectivity()
            if (online) {
                tripRepo.flushPendingTrips()
                val res = tripRepo.fetch7DayHistory(bus.orgId, bus.busKey)
                val trips = res.getOrNull()
                if (trips != null) {
                    _historyState.value = TripHistoryUiState(
                        trips = trips,
                        isRefreshing = false,
                        isOfflineCachedFallback = false
                    )
                    return@launch
                }
            }
            val latestCached = tripRepo.loadCachedHistory(bus.busKey)
            _historyState.value = TripHistoryUiState(
                trips = latestCached,
                isRefreshing = false,
                isOfflineCachedFallback = !online
            )
        }
    }

    fun selectHistoryTrip(trip: BusTripSummary?) {
        _selectedHistoryTrip.value = trip
    }

    private fun syncBoardingCountsToTripStateMachine() {
        val bus = selectedBus.value ?: return
        val activeShift = resolveActiveBoardingShift()
        val scoped = if (configState.value.busContractV11Enabled) {
            _boardingRecords.value.filterValues { BoardingStateMachine.normalizeShift(it.shift) == activeShift }
        } else {
            _boardingRecords.value
        }
        val counters = BoardingStateMachine.computeCounters(BoardingStateMachine.resolveStopsForShift(bus, activeShift), scoped)
        tripStateMachine.updateBoardingCounts(counters.boarded + counters.dropped, counters.dropped, counters.absent)
    }

    fun recoverInterruptedTrip(onlineMessage: String, offlineQueuedMessage: String) {
        viewModelScope.launch {
            val res = tripStateMachine.recoverAndEndInterruptedTrip(
                buses = dataState.value.buses,
                repository = activeLiveRepository()
            )
            val writeResult = res.getOrNull()
            if (writeResult is BusLiveWriteResult.QueuedOfflineEnd) {
                showBanner(offlineQueuedMessage)
            } else if (res.isSuccess) {
                showBanner(onlineMessage)
            }
        }
    }

    fun isIgnoringBatteryOptimizations(): Boolean =
        DeviceLocationHelpers.isIgnoringBatteryOptimizations(appContext)

    private fun resolveStopsForShift(bus: BusSummary, shift: RouteShift): List<BusStop> {
        val direct = bus.routes.firstOrNull { it.shift == shift && it.stops.isNotEmpty() }
            ?: bus.routes.firstOrNull { it.stops.isNotEmpty() }
        return direct?.stops.orEmpty().sortedBy { it.order }
    }

    private fun clearTransientSessionCaches() {
        _boardingRecords.value = emptyMap(); _activeUndo.value = null; _conflictNotice.value = null
        _historyState.value = TripHistoryUiState(); _selectedHistoryTrip.value = null; _endSummaryToDisplay.value = null
        _otherDriverRunningTrip.value = null; _addBusState.value = AddBusUiState.Idle; lastHandledCompletedTripKey = null
    }

    fun clearCachesOnOrgSwitch() {
        listenerController.clearAll(); preferences.putSelectedBusKey(null); clearTransientSessionCaches()
        viewModelScope.launch {
            firestoreBoardingRepository.clearAllLocal(); demoBoardingRepository.clearAllLocal()
            firestoreTripRepository.clearAllLocal(); demoTripRepository.clearAllLocal()
        }
    }

    fun updateFirebaseSession(uid: String?, displayName: String?, email: String?) {
        val cleanUid = uid.orEmpty()
        if (cleanUid.isNotBlank()) {
            val prevUid = _session.value.uid
            val fromDemo = _session.value.isDemoGuest || prefsState.value.demoModeEntered
            val uidSwitched = prevUid.isNotBlank() && prevUid != cleanUid
            if (fromDemo || uidSwitched) {
                if (fromDemo) {
                    preferences.putDemoModeEntered(false); demoDataSource.resetDemo(); DemoAccessSimulation.setMembershipRemoved(false)
                }
                if (uidSwitched) {
                    accessMonitor.resetOnSignOut(); preferences.putSelectedBusKey(null)
                }
                listenerController.clearAll(); clearTransientSessionCaches()
            }
            _session.value = DriverSessionInfo(uid = cleanUid, displayName = displayName.orEmpty(), email = email.orEmpty(), isDemoGuest = false)
            if (!prefsState.value.appLockEnabled) _isAppUnlocked.value = true
            viewModelScope.launch {
                if (fromDemo || uidSwitched) {
                    demoBoardingRepository.clearAllLocal(); demoTripRepository.clearAllLocal()
                }
                if (uidSwitched) {
                    firestoreBoardingRepository.clearAllLocal(); firestoreTripRepository.clearAllLocal()
                    planCoordinator.wipeAllOnSignOutOrDelete(); FirebaseRuntime.clearFirestorePersistence(appContext)
                }
                tripStateMachine.inspectStartupRecovery(cleanUid)
            }
        } else if (!_session.value.isDemoGuest && (!prefsState.value.demoModeEntered || configState.value.useFirestoreDataSource)) {
            _session.value = DriverSessionInfo()
        }
    }

    fun enterDemoMode() {
        preferences.putDemoModeEntered(true)
        _session.value = DriverSessionInfo(
            uid = DEMO_DRIVER_UID,
            displayName = "Demo Driver",
            email = "demo@schooltransport.app",
            isDemoGuest = true
        )
        _isAppUnlocked.value = true
    }

    fun markAppUnlocked() {
        _isAppUnlocked.value = true
    }

    fun selectBus(busKey: String) {
        preferences.putSelectedBusKey(busKey)
    }

    fun setLanguage(language: AppLanguage) {
        preferences.putLanguage(language)
    }

    fun setThemeMode(themeMode: AppThemeMode) {
        preferences.putThemeMode(themeMode)
    }

    fun setAppLockEnabled(enabled: Boolean) {
        preferences.putAppLockEnabled(enabled)
        if (!enabled) {
            _isAppUnlocked.value = true
        }
    }

    fun retrySync() {
        refreshNetworkConnectivity()
        listenerController.retry()
    }

    fun dismissRemovedBusNotice() {
        listenerController.dismissRemovedBusNotice()
    }

    fun dismissBanner() {
        _bannerMessage.value = null
    }

    fun showBanner(message: String) {
        _bannerMessage.value = message
        viewModelScope.launch {
            delay(3_500L)
            if (_bannerMessage.value == message) {
                _bannerMessage.value = null
            }
        }
    }

    fun resetAddBusState() {
        _addBusState.value = AddBusUiState.Idle
    }

    fun linkBus(rawInput: String, successMessage: String, onSuccess: () -> Unit) {
        if (_addBusState.value is AddBusUiState.Submitting) return
        val uid = _session.value.uid
        if (uid.isBlank()) {
            _addBusState.value = AddBusUiState.Error(
                LinkErrorMapper.fromLinkStatus(LinkErrorCode.UNAUTHENTICATED)
            )
            return
        }

        _addBusState.value = AddBusUiState.Submitting
        viewModelScope.launch {
            val useFirestore = isUsingFirestoreForCurrentSession()
            if (!useFirestore) {
                val demoResult = demoDataSource.demoLink(rawInput, uid)
                if (demoResult.isSuccess) {
                    val linkedKey = demoResult.getOrThrow()
                    preferences.putSelectedBusKey(linkedKey)
                    _addBusState.value = AddBusUiState.Idle
                    showBanner(successMessage)
                    onSuccess()
                } else {
                    val failure = (demoResult.exceptionOrNull() as? DemoBusDataSource.DemoLinkException)?.failure
                        ?: LinkErrorMapper.fromLinkStatus(LinkErrorCode.UNKNOWN)
                    _addBusState.value = AddBusUiState.Error(failure)
                }
                return@launch
            }

            val currentKeys = dataState.value.buses.map { it.busKey }.toSet()
            when (val result = linkRepository.redeemLinkToken(rawInput, uid, currentKeys)) {
                is LinkActionResult.Success -> {
                    preferences.putSelectedBusKey(result.busKey)
                    _addBusState.value = AddBusUiState.Idle
                    showBanner(successMessage)
                    onSuccess()
                }
                is LinkActionResult.Failure -> {
                    _addBusState.value = AddBusUiState.Error(result.failure)
                }
            }
        }
    }

    fun selfUnlinkSelectedBus(successMessage: String) {
        val bus = selectedBus.value ?: return
        val uid = _session.value.uid.takeIf { it.isNotBlank() } ?: return
        if (_isUnlinking.value) return

        _isUnlinking.value = true
        listenerController.markLocallyUnlinked(bus.busKey)
        viewModelScope.launch {
            try {
                // End active trip on this bus first
                if (tripState.value.isTripActiveOrStarting && tripState.value.busKey == bus.busKey) {
                    tripStateMachine.endTrip(TripEndReason.SIGN_OUT_OR_UNLINK)
                }
                if (!isUsingFirestoreForCurrentSession()) {
                    demoDataSource.demoUnlink(bus.busKey)
                    preferences.putSelectedBusKey(null)
                    showBanner(successMessage)
                } else {
                    val res = linkRepository.selfUnlinkBus(bus.orgId, bus.busKey, uid)
                    if (res.isSuccess) {
                        preferences.putSelectedBusKey(null)
                        showBanner(successMessage)
                    } else {
                        val failure = (res.exceptionOrNull() as? DriverLinkRepository.LinkFailureException)?.failure
                            ?: LinkErrorMapper.fromLinkStatus(LinkErrorCode.UNKNOWN)
                        showBanner(failure.messageEn)
                    }
                }
            } finally {
                _isUnlinking.value = false
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            if (tripState.value.isTripActiveOrStarting) {
                tripStateMachine.endTrip(TripEndReason.SIGN_OUT_OR_UNLINK)
            }
            listenerController.clearAll()
            firestoreBoardingRepository.clearAllLocal(); demoBoardingRepository.clearAllLocal()
            firestoreTripRepository.clearAllLocal(); demoTripRepository.clearAllLocal()
            demoDataSource.resetDemo(); DemoAccessSimulation.setMembershipRemoved(false)
            accessMonitor.resetOnSignOut(); preferences.clearSessionAndData(); tripStateMachine.clearPersistedTripData()
            planCoordinator.wipeAllOnSignOutOrDelete(); FirebaseRuntime.clearFirestorePersistence(appContext)
            clearTransientSessionCaches()
            _session.value = DriverSessionInfo(); _isAppUnlocked.value = false
            GoogleAuthHelper.signOutSafely(appContext)
        }
    }

    fun startAccountDeletion() {
        val uid = _session.value.uid
        val buses = dataState.value.buses
        viewModelScope.launch {
            deletionStateMachine.startDeletion(uid, buses)
            if (deletionStateMachine.state.value is AccountDeletionState.Completed) {
                _session.value = DriverSessionInfo()
                _isAppUnlocked.value = false
            }
        }
    }

    fun completeDeletionReauth(idToken: String) {
        viewModelScope.launch {
            deletionStateMachine.completeReauthenticationAndDelete(idToken)
            if (deletionStateMachine.state.value is AccountDeletionState.Completed) {
                _session.value = DriverSessionInfo()
                _isAppUnlocked.value = false
            }
        }
    }

    fun resetDeletionState() {
        deletionStateMachine.reset()
    }

    fun activeDataSourceLabel(): String =
        if (isUsingFirestoreForCurrentSession() && dataState.value.diagnostics.dataSourceKind == DataSourceKind.FIRESTORE) "Firestore" else "Demo data"

    companion object { const val DEMO_DRIVER_UID = "demo_driver_01" }
}
