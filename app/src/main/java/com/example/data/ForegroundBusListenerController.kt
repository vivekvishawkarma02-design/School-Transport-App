package com.example.data

import com.example.domain.LinkErrorCode
import com.example.domain.LinkErrorMapper
import com.example.domain.TimeProvider
import com.example.model.BusSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ForegroundBusListenerController(
    private val scope: CoroutineScope,
    private val timeProvider: TimeProvider,
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS
) {
    private val _state = MutableStateFlow(DriverUiDataState())
    val state: StateFlow<DriverUiDataState> = _state.asStateFlow()

    private var activeDataSource: BusDataSource? = null
    private var activeUid: String? = null
    private var isForeground: Boolean = false
    private var listenerJob: Job? = null
    private var timeoutJob: Job? = null
    private var lastKnownBuses: Map<String, BusSummary> = emptyMap()
    private val locallyUnlinkedKeys = mutableSetOf<String>()

    fun configure(uid: String?, dataSource: BusDataSource?, foreground: Boolean) {
        val sourceChanged = activeDataSource !== dataSource
        val uidChanged = activeUid != uid
        val foregroundChanged = isForeground != foreground

        if (uidChanged) {
            lastKnownBuses = emptyMap()
            locallyUnlinkedKeys.clear()
        }
        if (sourceChanged && activeDataSource != null) {
            lastKnownBuses = emptyMap()
            locallyUnlinkedKeys.clear()
        }

        activeUid = uid?.takeIf { it.isNotBlank() }
        activeDataSource = dataSource
        isForeground = foreground

        if (activeUid == null || activeDataSource == null) {
            stopAndClearAll(dataSource?.kind ?: DataSourceKind.DEMO)
            return
        }

        if (!isForeground) {
            pauseForBackground()
            return
        }

        if (sourceChanged || uidChanged || foregroundChanged || listenerJob?.isActive != true) {
            startSharedListener()
        }
    }

    fun markLocallyUnlinked(busKey: String) {
        locallyUnlinkedKeys += busKey
    }

    fun dismissRemovedBusNotice() {
        _state.value = _state.value.copy(removedBusNoticeName = null)
    }

    fun retry() {
        if (activeUid != null && activeDataSource != null && isForeground) {
            stopListenerJobs()
            startSharedListener()
        }
    }

    fun clearAll() {
        activeUid = null
        activeDataSource = null
        lastKnownBuses = emptyMap()
        locallyUnlinkedKeys.clear()
        stopAndClearAll(DataSourceKind.DEMO)
    }

    private fun startSharedListener() {
        val uid = activeUid ?: return
        val source = activeDataSource ?: return
        if (listenerJob?.isActive == true) return

        stopListenerJobs()

        _state.value = _state.value.copy(
            isLoading = _state.value.buses.isEmpty(),
            failure = null,
            diagnostics = _state.value.diagnostics.copy(
                state = ListenerLifecycleState.CONNECTING,
                dataSourceKind = source.kind,
                errorCode = null,
                errorMessage = null
            )
        )

        var receivedFirstEmission = false
        timeoutJob = scope.launch {
            delay(timeoutMs)
            if (!receivedFirstEmission && _state.value.buses.isEmpty()) {
                val timeoutFailure = LinkErrorMapper.fromLinkStatus(LinkErrorCode.TIMEOUT)
                _state.value = _state.value.copy(
                    isLoading = false,
                    failure = timeoutFailure,
                    diagnostics = _state.value.diagnostics.copy(
                        state = ListenerLifecycleState.ERROR,
                        dataSourceKind = source.kind,
                        errorCode = timeoutFailure.diagnosticCode,
                        errorMessage = timeoutFailure.messageEn
                    )
                )
                listenerJob?.cancel()
                listenerJob = null
                timeoutJob = null
            }
        }

        listenerJob = scope.launch {
            try {
                source.observeDriverBuses(uid).collect { event ->
                    receivedFirstEmission = true
                    timeoutJob?.cancel()
                    timeoutJob = null

                    val newBusMap = event.buses.associateBy { it.busKey }
                    val removedNotice = detectRemovedBusNotice(newBusMap, event.isFromCache)
                    lastKnownBuses = newBusMap

                    _state.value = _state.value.copy(
                        isLoading = false,
                        buses = event.buses,
                        isFromCache = event.isFromCache,
                        failure = null,
                        removedBusNoticeName = removedNotice ?: _state.value.removedBusNoticeName,
                        diagnostics = ListenerDiagnostics(
                            state = ListenerLifecycleState.ACTIVE,
                            dataSourceKind = source.kind,
                            lastUpdatedMs = event.receivedAtMs,
                            isFromCache = event.isFromCache,
                            documentCount = event.buses.size,
                            approxPayloadBytes = event.approxPayloadBytes,
                            errorCode = null,
                            errorMessage = null,
                            parseWarnings = event.parseWarnings
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                timeoutJob?.cancel()
                timeoutJob = null
                val mapped = FirestoreThrowableMapper.fromThrowable(e)
                _state.value = _state.value.copy(
                    isLoading = false,
                    failure = mapped,
                    diagnostics = _state.value.diagnostics.copy(
                        state = ListenerLifecycleState.ERROR,
                        dataSourceKind = source.kind,
                        errorCode = mapped.diagnosticCode,
                        errorMessage = mapped.messageEn
                    )
                )
            }
        }
    }

    private fun detectRemovedBusNotice(
        newBusMap: Map<String, BusSummary>,
        isFromCache: Boolean
    ): String? {
        if (isFromCache || lastKnownBuses.isEmpty()) return null
        val disappeared = lastKnownBuses.keys - newBusMap.keys
        val externallyRemoved = disappeared.firstOrNull { it !in locallyUnlinkedKeys }
        locallyUnlinkedKeys.retainAll(lastKnownBuses.keys)
        return externallyRemoved?.let { key ->
            val bus = lastKnownBuses[key]
            bus?.busName?.ifBlank { bus.busNumber } ?: key
        }
    }

    private fun pauseForBackground() {
        stopListenerJobs()
        val sourceKind = activeDataSource?.kind ?: _state.value.diagnostics.dataSourceKind
        _state.value = _state.value.copy(
            isLoading = false,
            diagnostics = _state.value.diagnostics.copy(
                state = ListenerLifecycleState.PAUSED_BACKGROUND,
                dataSourceKind = sourceKind
            )
        )
    }

    private fun stopAndClearAll(sourceKind: DataSourceKind) {
        stopListenerJobs()
        _state.value = DriverUiDataState(
            diagnostics = ListenerDiagnostics(
                state = ListenerLifecycleState.STOPPED,
                dataSourceKind = sourceKind
            )
        )
    }

    private fun stopListenerJobs() {
        timeoutJob?.cancel()
        timeoutJob = null
        listenerJob?.cancel()
        listenerJob = null
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 12_000L
    }
}
