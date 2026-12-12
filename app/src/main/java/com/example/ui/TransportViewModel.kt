package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AccountDeletionState
import com.example.data.AccountDeletionStateMachine
import com.example.data.AppConfigManager
import com.example.data.AppConfigState
import com.example.data.AppLanguage
import com.example.data.AppThemeMode
import com.example.data.BusDataSource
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
import com.example.data.ForegroundBusListenerController
import com.example.data.GoogleAuthHelper
import com.example.data.LinkActionResult
import com.example.data.LocalDataWiper
import com.example.domain.LinkErrorCode
import com.example.domain.LinkErrorMapper
import com.example.domain.LinkFailure
import com.example.domain.SystemTimeProvider
import com.example.domain.TimeProvider
import com.example.model.BusSummary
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
        connectivityChecker = ConnectivityChecker { FirebaseRuntime.isNetworkConnected(appContext) }
    )

    val configState: StateFlow<AppConfigState> = configManager.configState
    val prefsState: StateFlow<DriverPrefsState> = preferences.state
    val dataState: StateFlow<DriverUiDataState> = listenerController.state
    val deletionState: StateFlow<AccountDeletionState> = deletionStateMachine.state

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
    }

    fun onForegroundChanged(foreground: Boolean) {
        _isForeground.value = foreground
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
