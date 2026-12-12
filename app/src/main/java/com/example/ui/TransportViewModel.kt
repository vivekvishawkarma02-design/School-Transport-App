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
import com.example.data.BusUnlinkRunner
import com.example.data.ConnectivityChecker
import com.example.data.DataSourceKind
import com.example.data.DemoBusDataSource
import com.example.data.DriverLinkRepository
import com.example.data.DriverPreferences
import com.example.data.DriverPrefsState
import com.example.data.DriverUiDataState
import com.example.data.FirebaseAuthDeletionRunner
import com.example.data.FirebaseRuntime
import com.example.data.FirestoreBusDataSource
import com.example.data.FirestoreBusLiveStore
import com.example.data.ForegroundBusListenerController
import com.example.data.GoogleAuthHelper
import com.example.data.LinkActionResult
import com.example.data.LocalDataWiper
import com.example.data.TripEndReason
import com.example.data.TripSessionState
import com.example.domain.LinkErrorCode
import com.example.domain.LinkErrorMapper
import com.example.domain.LinkFailure
import com.example.domain.PingPolicyConfig
import com.example.domain.SystemTimeProvider
import com.example.domain.TimeProvider
import com.example.location.DemoLocationWalkerSource
import com.example.location.DeviceLocationHelpers
import com.example.location.PlayServicesLocationSource
import com.example.location.TripControllerRegistry
import com.example.model.BusLiveSnapshot
import com.example.model.BusStop
import com.example.model.BusSummary
import com.example.model.RouteShift
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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

    private val firestoreDataSource: FirestoreBusDataSource? by lazy {
        FirebaseRuntime.firestoreOrNull(appContext)?.let { db ->
            FirestoreBusDataSource(db, timeProvider)
        }
    }
    private val linkRepository = DriverLinkRepository(
        dbProvider = { FirebaseRuntime.firestoreOrNull(appContext) },
        timeProvider = timeProvider,
        isOnlineProvider = { FirebaseRuntime.isNetworkConnected(appContext) }
    )
    private val firestoreLiveRepository = BusLiveRepository(
        store = FirestoreBusLiveStore { FirebaseRuntime.firestoreOrNull(appContext) },
        timeProvider = timeProvider,
        isOnlineProvider = { FirebaseRuntime.isNetworkConnected(appContext) }
    )
    private val demoLiveRepository = BusLiveRepository(
        store = demoDataSource.demoLiveStore,
        timeProvider = timeProvider,
        isOnlineProvider = { true }
    )
    private val listenerController = ForegroundBusListenerController(
        scope = viewModelScope,
        timeProvider = timeProvider
    )

    private val deletionStateMachine = AccountDeletionStateMachine(
        busUnlinker = BusUnlinkRunner { orgId, busKey, uid ->
            if (configState.value.useFirestoreDataSource) {
                linkRepository.selfUnlinkBus(orgId, busKey, uid)
            } else {
                demoDataSource.demoUnlink(busKey)
                Result.success(Unit)
            }
        },
        authDeletionRunner = FirebaseAuthDeletionRunner { FirebaseRuntime.authOrNull(appContext) },
        localDataWiper = LocalDataWiper {
            listenerController.clearAll()
            demoDataSource.resetDemo()
            preferences.clearSessionAndData()
            GoogleAuthHelper.signOutSafely(appContext)
        },
        connectivityChecker = ConnectivityChecker { FirebaseRuntime.isNetworkConnected(appContext) },
        activeTripEnder = ActiveTripEnder {
            tripStateMachine.endTrip(TripEndReason.ACCOUNT_DELETE).map { Unit }
        }
    )

    val configState: StateFlow<AppConfigState> = configManager.configState
    val prefsState: StateFlow<DriverPrefsState> = preferences.state
    val dataState: StateFlow<DriverUiDataState> = listenerController.state
    val deletionState: StateFlow<AccountDeletionState> = deletionStateMachine.state
    val tripState: StateFlow<TripSessionState> = tripStateMachine.state

    private val _session = MutableStateFlow(DriverSessionInfo())
    val session: StateFlow<DriverSessionInfo> = _session.asStateFlow()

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
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = null
    )

    init {
        configManager.initializeAsync()

        viewModelScope.launch {
            configState.collect { cfg ->
                tripStateMachine.updatePolicyConfig(
                    PingPolicyConfig(
                        pingNearSeconds = cfg.pingNearSeconds,
                        pingFarSeconds = cfg.pingFarSeconds,
                        nearRadiusM = cfg.nearRadiusM,
                        tripMaxMinutes = cfg.tripMaxMinutes
                    )
                )
            }
        }

        viewModelScope.launch {
            combine(
                session,
                configState,
                _isForeground
            ) { currentSession, config, foreground ->
                Triple(currentSession, config, foreground)
            }.collect { (currentSession, config, foreground) ->
                val effectiveUid = when {
                    currentSession.uid.isNotBlank() -> currentSession.uid
                    !config.useFirestoreDataSource && prefsState.value.demoModeEntered -> DEMO_DRIVER_UID
                    else -> null
                }
                val activeSource: BusDataSource? = when {
                    effectiveUid == null -> null
                    config.useFirestoreDataSource -> firestoreDataSource
                    else -> demoDataSource
                }
                listenerController.configure(
                    uid = effectiveUid,
                    dataSource = activeSource,
                    foreground = foreground
                )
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
            TripControllerRegistry.autoEndedMessageFlag.collect { autoEnded ->
                if (autoEnded) {
                    TripControllerRegistry.consumeAutoEndedNotice()
                    showBanner(appContext.getString(com.example.R.string.trip_auto_ended_banner))
                }
            }
        }
    }

    private fun activeLiveRepository(): BusLiveRepository =
        if (configState.value.useFirestoreDataSource) firestoreLiveRepository else demoLiveRepository

    fun refreshNetworkConnectivity(): Boolean {
        val online = !configState.value.useFirestoreDataSource || FirebaseRuntime.isNetworkConnected(appContext)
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
                }
            }
        }
    }

    suspend fun refreshSelectedBusLiveConflict(bus: BusSummary): Boolean {
        val uid = _session.value.uid
        if (uid.isBlank() || uid !in bus.driverUids) {
            _otherDriverRunningTrip.value = null
            return false
        }
        val online = refreshNetworkConnectivity()
        if (!online) {
            return false
        }
        _isCheckingLiveConflict.value = true
        return try {
            val res = activeLiveRepository().fetchLiveStatus(bus.orgId, bus.busKey)
            val snap = res.getOrNull()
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

    fun prepareStartTrip(bus: BusSummary, onReady: () -> Unit) {
        viewModelScope.launch {
            val conflict = refreshSelectedBusLiveConflict(bus)
            if (!conflict && refreshNetworkConnectivity()) {
                onReady()
            }
        }
    }

    fun startConfirmedTrip(bus: BusSummary, shift: RouteShift, onStarted: () -> Unit) {
        val uid = _session.value.uid
        if (uid.isBlank() || uid !in bus.driverUids) return
        val isDemo = !configState.value.useFirestoreDataSource
        val stops = resolveStopsForShift(bus, shift)
        if (stops.isEmpty()) return

        val cfg = configState.value
        val policyCfg = PingPolicyConfig(
            pingNearSeconds = cfg.pingNearSeconds,
            pingFarSeconds = cfg.pingFarSeconds,
            nearRadiusM = cfg.nearRadiusM,
            tripMaxMinutes = cfg.tripMaxMinutes
        )
        val locationSource = if (isDemo) {
            DemoLocationWalkerSource(stops = stops, timeProvider = timeProvider)
        } else {
            PlayServicesLocationSource(appContext, timeProvider)
        }

        viewModelScope.launch {
            val res = tripStateMachine.startTrip(
                bus = bus,
                driverUid = uid,
                shift = shift,
                stops = stops,
                repository = activeLiveRepository(),
                locationSource = locationSource,
                config = policyCfg,
                isDemoMode = isDemo
            )
            if (res.isSuccess) {
                onStarted()
            }
        }
    }

    fun endRunningTrip(onlineMessage: String, offlineQueuedMessage: String, onFinished: () -> Unit = {}) {
        viewModelScope.launch {
            val res = tripStateMachine.endTrip(TripEndReason.USER_TAP)
            val writeResult = res.getOrNull()
            if (writeResult is BusLiveWriteResult.QueuedOfflineEnd) {
                showBanner(offlineQueuedMessage)
            } else if (res.isSuccess) {
                showBanner(onlineMessage)
            }
            onFinished()
        }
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

    fun updateFirebaseSession(uid: String?, displayName: String?, email: String?) {
        val cleanUid = uid.orEmpty()
        if (cleanUid.isNotBlank()) {
            _session.value = DriverSessionInfo(
                uid = cleanUid,
                displayName = displayName.orEmpty(),
                email = email.orEmpty(),
                isDemoGuest = false
            )
            if (!prefsState.value.appLockEnabled) {
                _isAppUnlocked.value = true
            }
            viewModelScope.launch {
                tripStateMachine.inspectStartupRecovery(cleanUid)
            }
        } else if (!prefsState.value.demoModeEntered || configState.value.useFirestoreDataSource) {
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
            val useFirestore = configState.value.useFirestoreDataSource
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
                if (!configState.value.useFirestoreDataSource) {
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
            demoDataSource.resetDemo()
            preferences.clearSessionAndData()
            _session.value = DriverSessionInfo()
            _isAppUnlocked.value = false
            _addBusState.value = AddBusUiState.Idle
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
        if (configState.value.useFirestoreDataSource &&
            dataState.value.diagnostics.dataSourceKind == DataSourceKind.FIRESTORE
        ) {
            "Firestore"
        } else {
            "Demo data"
        }

    companion object {
        const val DEMO_DRIVER_UID = "demo_driver_01"
    }
}

