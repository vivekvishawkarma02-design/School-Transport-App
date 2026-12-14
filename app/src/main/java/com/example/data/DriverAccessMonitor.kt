package com.example.data

import com.example.domain.LinkErrorCode
import com.example.domain.TimeProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object DemoAccessSimulation {
    private val _membershipRemoved = MutableStateFlow(false)
    val membershipRemoved: StateFlow<Boolean> = _membershipRemoved.asStateFlow()

    fun setMembershipRemoved(removed: Boolean) {
        _membershipRemoved.value = removed
    }

    fun isRemoved(): Boolean = _membershipRemoved.value
}

data class DriverAccessState(
    val isPausedForAccess: Boolean = false,
    val lastDeniedOrgId: String? = null,
    val lastDeniedPath: String? = null,
    val lastErrorCode: String? = null,
    val lastMemberStatus: String = "UNKNOWN",
    val lastCheckedAtMs: Long? = null,
    val isCheckingAgain: Boolean = false,
    val pendingUploadsCount: Int = 0,
    val demoMembershipRemoved: Boolean = false
)

/**
 * Coordinates M13-ready membership access loss detection and recovery.
 *
 * Guarantees at most ONE automatic single-get() re-check of own
 * `organisations/{orgId}/members/{uid}` per denial episode, stops any running trip
 * cleanly on confirmed loss, pauses pending queues without dropping them, and
 * resumes uploads in order when access is active again.
 */
class DriverAccessMonitor(
    private val scope: CoroutineScope,
    private val timeProvider: TimeProvider,
    private val memberActiveChecker: suspend (orgId: String, uid: String) -> Result<Boolean>,
    private val onConfirmedAccessLost: suspend () -> Unit = {},
    private val onAccessRestored: suspend () -> Unit = {},
    private val currentUidProvider: () -> String = { "" },
    private val currentOrgIdProvider: () -> String? = { null }
) {
    private val _state = MutableStateFlow(DriverAccessState())
    val state: StateFlow<DriverAccessState> = _state.asStateFlow()

    @Volatile
    private var autoRecheckedThisEpisode: Boolean = false

    private val checkMutex = Mutex()

    fun onWritePermissionDenied(orgId: String, collectionPath: String) {
        val cleanOrgId = orgId.trim()
        val sanitizedPath = sanitizeCollectionPath(collectionPath)
        _state.value = _state.value.copy(
            lastDeniedOrgId = cleanOrgId.ifBlank { _state.value.lastDeniedOrgId },
            lastDeniedPath = sanitizedPath,
            lastErrorCode = LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP.diagnosticCode
        )
        scope.launch {
            performAutoRecheckIfNeeded(cleanOrgId)
        }
    }

    private suspend fun performAutoRecheckIfNeeded(orgIdHint: String) {
        var shouldNotifyLost = false
        checkMutex.withLock {
            if (autoRecheckedThisEpisode) {
                return@withLock
            }
            autoRecheckedThisEpisode = true

            val uid = currentUidProvider().trim()
            val orgId = orgIdHint.ifBlank { currentOrgIdProvider().orEmpty().trim() }
            if (uid.isBlank() || orgId.isBlank()) {
                val label = if (_state.value.demoMembershipRemoved) "REMOVED (DEMO)" else "INACTIVE / MISSING"
                _state.value = _state.value.copy(
                    isPausedForAccess = true,
                    lastMemberStatus = label,
                    lastCheckedAtMs = timeProvider.nowMs()
                )
                shouldNotifyLost = true
                return@withLock
            }

            val res = try {
                memberActiveChecker(orgId, uid)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            val checkedAt = timeProvider.nowMs()
            if (res.getOrNull() == true) {
                _state.value = _state.value.copy(
                    isPausedForAccess = false,
                    lastMemberStatus = "ACTIVE",
                    lastCheckedAtMs = checkedAt
                )
            } else {
                val statusLabel = when {
                    _state.value.demoMembershipRemoved -> "REMOVED (DEMO)"
                    res.isFailure -> "DENIED / ERROR"
                    else -> "INACTIVE / MISSING"
                }
                _state.value = _state.value.copy(
                    isPausedForAccess = true,
                    lastMemberStatus = statusLabel,
                    lastCheckedAtMs = checkedAt
                )
                shouldNotifyLost = true
            }
        }
        if (shouldNotifyLost) {
            onConfirmedAccessLost()
        }
    }

    suspend fun checkAgain(orgIdOverride: String? = null, uidOverride: String? = null): Boolean {
        var restored = false
        checkMutex.withLock {
            val uid = uidOverride?.trim()?.ifBlank { null } ?: currentUidProvider().trim()
            val orgId = orgIdOverride?.trim()?.ifBlank { null }
                ?: _state.value.lastDeniedOrgId?.trim()?.ifBlank { null }
                ?: currentOrgIdProvider()?.trim()?.ifBlank { null }
            if (uid.isBlank() || orgId.isNullOrBlank()) {
                _state.value = _state.value.copy(isCheckingAgain = false)
                return@withLock
            }
            _state.value = _state.value.copy(isCheckingAgain = true)
            val res = try {
                memberActiveChecker(orgId, uid)
            } catch (e: CancellationException) {
                _state.value = _state.value.copy(isCheckingAgain = false)
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            val checkedAt = timeProvider.nowMs()
            if (res.getOrNull() == true) {
                autoRecheckedThisEpisode = false
                _state.value = _state.value.copy(
                    isPausedForAccess = false,
                    isCheckingAgain = false,
                    lastMemberStatus = "ACTIVE",
                    lastCheckedAtMs = checkedAt
                )
                restored = true
            } else {
                val statusLabel = when {
                    _state.value.demoMembershipRemoved -> "REMOVED (DEMO)"
                    res.isFailure -> "DENIED / ERROR"
                    else -> "INACTIVE / MISSING"
                }
                _state.value = _state.value.copy(
                    isPausedForAccess = true,
                    isCheckingAgain = false,
                    lastMemberStatus = statusLabel,
                    lastCheckedAtMs = checkedAt
                )
            }
        }
        if (restored) {
            onAccessRestored()
        }
        return restored
    }

    fun updatePendingUploadsCount(count: Int) {
        val safe = count.coerceAtLeast(0)
        if (_state.value.pendingUploadsCount != safe) {
            _state.value = _state.value.copy(pendingUploadsCount = safe)
        }
    }

    fun setDemoMembershipRemoved(removed: Boolean) {
        _state.value = _state.value.copy(demoMembershipRemoved = removed)
    }

    fun resetOnSignOut() {
        autoRecheckedThisEpisode = false
        _state.value = DriverAccessState()
    }

    companion object {
        private val KNOWN_COLLECTIONS = listOf(
            "childBusStatus",
            "busTrips",
            "busLive",
            "driverLinkCodes",
            "busSummaries",
            "members",
            "joinRequests"
        )

        /**
         * Strips any document IDs so diagnostics only ever retain collection-level path patterns.
         */
        fun sanitizeCollectionPath(rawPath: String): String {
            val trimmed = rawPath.trim()
            if (trimmed.isBlank()) return "unknown"
            if (trimmed == "organisations/{orgId}/driverLinkCodes -> busSummaries") {
                return trimmed
            }
            for (collection in KNOWN_COLLECTIONS) {
                if (trimmed.contains(collection)) {
                    return "organisations/{orgId}/$collection"
                }
            }
            val segments = trimmed.split('/').filter { it.isNotBlank() }
            return when {
                segments.size >= 3 && segments[0] == "organisations" ->
                    "organisations/{orgId}/${segments[2]}"
                segments.isNotEmpty() -> segments[0]
                else -> "unknown"
            }
        }
    }
}
