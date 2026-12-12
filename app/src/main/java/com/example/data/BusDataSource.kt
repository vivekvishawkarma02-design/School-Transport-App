package com.example.data

import com.example.domain.LinkFailure
import com.example.model.BusSummary
import kotlinx.coroutines.flow.Flow

enum class DataSourceKind {
    DEMO,
    FIRESTORE
}

enum class ListenerLifecycleState {
    IDLE,
    CONNECTING,
    ACTIVE,
    PAUSED_BACKGROUND,
    ERROR,
    STOPPED
}

data class ListenerDiagnostics(
    val state: ListenerLifecycleState = ListenerLifecycleState.IDLE,
    val dataSourceKind: DataSourceKind = DataSourceKind.DEMO,
    val lastUpdatedMs: Long? = null,
    val isFromCache: Boolean = false,
    val documentCount: Int = 0,
    val approxPayloadBytes: Int = 0,
    val errorCode: String? = null,
    val errorMessage: String? = null,
    val parseWarnings: List<String> = emptyList()
)

data class BusSyncEvent(
    val buses: List<BusSummary>,
    val isFromCache: Boolean,
    val approxPayloadBytes: Int,
    val parseWarnings: List<String>,
    val receivedAtMs: Long
)

interface BusDataSource {
    val kind: DataSourceKind
    fun observeDriverBuses(uid: String): Flow<BusSyncEvent>
}

data class DriverUiDataState(
    val isLoading: Boolean = false,
    val buses: List<BusSummary> = emptyList(),
    val isFromCache: Boolean = false,
    val failure: LinkFailure? = null,
    val removedBusNoticeName: String? = null,
    val diagnostics: ListenerDiagnostics = ListenerDiagnostics()
)
