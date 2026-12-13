package com.example.data

import com.example.domain.LinkErrorCode
import com.example.domain.LinkErrorMapper
import com.example.domain.LinkFailure
import com.example.model.BusSummary
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

sealed interface AccountDeletionState {
    data object Idle : AccountDeletionState
    data object CheckingConnectivity : AccountDeletionState
    data object EndingActiveTrip : AccountDeletionState
    data class UnlinkingBuses(val completed: Int, val total: Int) : AccountDeletionState
    data object CleaningJoinRequests : AccountDeletionState
    data object DeletingAuthUser : AccountDeletionState
    data object NeedsReauthentication : AccountDeletionState
    data object WipingLocalData : AccountDeletionState
    data object Completed : AccountDeletionState
    data class Failed(val failure: LinkFailure, val isOffline: Boolean = false) : AccountDeletionState
}

fun interface ActiveTripEnder {
    suspend fun endActiveTripIfRunning(): Result<Unit>
}

fun interface BusUnlinkRunner {
    suspend fun unlinkBus(orgId: String, busKey: String, uid: String): Result<Unit>
}

fun interface PendingJoinCleanupRunner {
    suspend fun cleanupPendingRequests(uid: String)
}

interface AuthDeletionRunner {
    suspend fun deleteCurrentUser(): AuthDeleteResult
    suspend fun reauthenticateWithGoogleIdToken(idToken: String): Result<Unit>
}

sealed interface AuthDeleteResult {
    data object Deleted : AuthDeleteResult
    data object RequiresRecentLogin : AuthDeleteResult
    data class Failed(val error: Throwable) : AuthDeleteResult
}

fun interface LocalDataWiper {
    suspend fun wipeAll()
}

fun interface ConnectivityChecker {
    fun isOnline(): Boolean
}

class FirebaseAuthDeletionRunner(
    private val authProvider: () -> FirebaseAuth?
) : AuthDeletionRunner {
    override suspend fun deleteCurrentUser(): AuthDeleteResult {
        val user = authProvider()?.currentUser
            ?: return AuthDeleteResult.Deleted
        return try {
            user.delete().await()
            AuthDeleteResult.Deleted
        } catch (e: CancellationException) {
            throw e
        } catch (_: FirebaseAuthRecentLoginRequiredException) {
            AuthDeleteResult.RequiresRecentLogin
        } catch (e: Exception) {
            AuthDeleteResult.Failed(e)
        }
    }

    override suspend fun reauthenticateWithGoogleIdToken(idToken: String): Result<Unit> {
        val user = authProvider()?.currentUser
            ?: return Result.failure(IllegalStateException("No signed-in user"))
        return try {
            val cred = GoogleAuthProvider.getCredential(idToken, null)
            user.reauthenticate(cred).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

class AccountDeletionStateMachine(
    private val busUnlinker: BusUnlinkRunner,
    private val authDeletionRunner: AuthDeletionRunner,
    private val localDataWiper: LocalDataWiper,
    private val connectivityChecker: ConnectivityChecker,
    private val activeTripEnder: ActiveTripEnder = ActiveTripEnder { Result.success(Unit) },
    private val pendingJoinCleanupRunner: PendingJoinCleanupRunner = PendingJoinCleanupRunner { }
) {
    private val _state = MutableStateFlow<AccountDeletionState>(AccountDeletionState.Idle)
    val state: StateFlow<AccountDeletionState> = _state.asStateFlow()

    private var pendingUid: String = ""
    private var pendingBuses: List<BusSummary> = emptyList()

    fun reset() {
        pendingUid = ""
        pendingBuses = emptyList()
        _state.value = AccountDeletionState.Idle
    }

    suspend fun startDeletion(uid: String, linkedBuses: List<BusSummary>) {
        pendingUid = uid
        pendingBuses = linkedBuses

        _state.value = AccountDeletionState.CheckingConnectivity
        if (!connectivityChecker.isOnline()) {
            _state.value = AccountDeletionState.Failed(
                failure = LinkErrorMapper.fromLinkStatus(LinkErrorCode.OFFLINE).copy(
                    titleEn = "Offline — cannot delete account",
                    titleHi = "ऑफ़लाइन — खाता हटाया नहीं जा सकता",
                    messageEn = "You are offline. Please connect to the internet so we can unlink your buses and delete your account safely.",
                    messageHi = "आप ऑफ़लाइन हैं। कृपया इंटरनेट से जुड़ें ताकि आपकी बसें हटाई जा सकें और खाता सुरक्षित रूप से डिलीट हो सके।"
                ),
                isOffline = true
            )
            return
        }

        // Step 0: End active trip first so busLive never stays RUNNING after account deletion
        _state.value = AccountDeletionState.EndingActiveTrip
        val tripEndResult = activeTripEnder.endActiveTripIfRunning()
        if (tripEndResult.isFailure) {
            val err = tripEndResult.exceptionOrNull()
            val failure = (err as? DriverLinkRepository.LinkFailureException)?.failure
                ?: err?.let { FirestoreThrowableMapper.fromThrowable(it) }
                ?: LinkErrorMapper.fromLinkStatus(LinkErrorCode.UNKNOWN)
            _state.value = AccountDeletionState.Failed(
                failure = failure,
                isOffline = failure.code == LinkErrorCode.OFFLINE
            )
            return
        }

        // Step 1: Unlink from every bus first via self-unlink
        val total = linkedBuses.size
        for ((index, bus) in linkedBuses.withIndex()) {
            _state.value = AccountDeletionState.UnlinkingBuses(completed = index, total = total)
            val result = busUnlinker.unlinkBus(bus.orgId, bus.busKey, uid)
            if (result.isFailure) {
                val err = result.exceptionOrNull()
                val failure = (err as? DriverLinkRepository.LinkFailureException)?.failure
                    ?: (err as? DemoBusDataSource.DemoLinkException)?.failure
                    ?: err?.let { FirestoreThrowableMapper.fromThrowable(it) }
                    ?: LinkErrorMapper.fromLinkStatus(LinkErrorCode.UNKNOWN)
                _state.value = AccountDeletionState.Failed(
                    failure = failure,
                    isOffline = failure.code == LinkErrorCode.OFFLINE
                )
                return
            }
        }
        _state.value = AccountDeletionState.UnlinkingBuses(completed = total, total = total)

        // Step 1.5: Best-effort cleanup of own pending joinRequests/{uid} and users/{uid}.pendingRequests
        // Note: Do NOT touch members/{uid} — only the school admin removes org memberships.
        _state.value = AccountDeletionState.CleaningJoinRequests
        try {
            pendingJoinCleanupRunner.cleanupPendingRequests(uid)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Best effort only; never block Firebase Auth deletion
        }

        // Step 2: Delete Firebase Auth user
        attemptAuthDeletionAndWipe()
    }

    suspend fun completeReauthenticationAndDelete(idToken: String) {
        if (!connectivityChecker.isOnline()) {
            _state.value = AccountDeletionState.Failed(
                failure = LinkErrorMapper.fromLinkStatus(LinkErrorCode.OFFLINE),
                isOffline = true
            )
            return
        }
        _state.value = AccountDeletionState.DeletingAuthUser
        val reauthResult = authDeletionRunner.reauthenticateWithGoogleIdToken(idToken)
        if (reauthResult.isFailure) {
            val err = reauthResult.exceptionOrNull()
            _state.value = AccountDeletionState.Failed(
                failure = err?.let { FirestoreThrowableMapper.fromThrowable(it) }
                    ?: LinkErrorMapper.fromLinkStatus(LinkErrorCode.UNKNOWN)
            )
            return
        }
        attemptAuthDeletionAndWipe()
    }

    private suspend fun attemptAuthDeletionAndWipe() {
        _state.value = AccountDeletionState.DeletingAuthUser
        when (val deleteResult = authDeletionRunner.deleteCurrentUser()) {
            is AuthDeleteResult.Deleted -> {
                _state.value = AccountDeletionState.WipingLocalData
                localDataWiper.wipeAll()
                _state.value = AccountDeletionState.Completed
            }
            is AuthDeleteResult.RequiresRecentLogin -> {
                _state.value = AccountDeletionState.NeedsReauthentication
            }
            is AuthDeleteResult.Failed -> {
                _state.value = AccountDeletionState.Failed(
                    failure = FirestoreThrowableMapper.fromThrowable(deleteResult.error)
                )
            }
        }
    }
}
