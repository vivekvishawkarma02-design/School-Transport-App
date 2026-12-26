package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DataStoreOrgJoinCooldownStore
import com.example.data.DataStoreOrgSelectionLocalStore
import com.example.data.DemoAccessSimulation
import com.example.data.DemoOrgJoinStore
import com.example.data.FirebaseRuntime
import com.example.data.FirestoreOrgJoinStore
import com.example.data.InMemoryOrgJoinCooldownStore
import com.example.data.InMemoryOrgSelectionLocalStore
import com.example.data.InviteRedeemOutcome
import com.example.data.OrgJoinActionOutcome
import com.example.data.OrgJoinCooldownStore
import com.example.data.OrgJoinRepository
import com.example.data.OrgLookupOutcome
import com.example.data.OrgSelectionLocalStore
import com.example.domain.BusLinkGateResult
import com.example.domain.ElapsedRealtimeProvider
import com.example.domain.InviteCodeResult
import com.example.domain.OrgJoinCooldownPolicy
import com.example.domain.OrgJoinCooldownState
import com.example.domain.OrgJoinErrorCode
import com.example.domain.OrgJoinErrorMapper
import com.example.domain.OrgJoinFailure
import com.example.domain.OrgJoinStatusResolver
import com.example.domain.SchoolCodeNormalizer
import com.example.domain.SchoolCodeResult
import com.example.domain.SystemElapsedRealtimeProvider
import com.example.domain.SystemTimeProvider
import com.example.domain.TimeProvider
import com.example.model.JoinApprovalState
import com.example.model.OrgCodeLookupResult
import com.example.model.OrgJoinListenerDiagnostics
import com.example.model.OrgMembership
import com.example.model.PendingJoinRequest
import com.example.model.TransportJoinRoleChoice
import com.example.model.UserJoinProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class OrgJoinUiState(
    val uid: String = "",
    val isDemoMode: Boolean = false,
    val isInitialCheckRunning: Boolean = false,
    val hasCompletedInitialCheck: Boolean = false,
    val userProfile: UserJoinProfile = UserJoinProfile(),
    val selectedOrgId: String? = null,
    val lookupCodeInput: String = "",
    val isLookingUpSchool: Boolean = false,
    val lookedUpOrg: OrgCodeLookupResult? = null,
    val isSchoolConfirmed: Boolean = false,
    val lookupFailure: OrgJoinFailure? = null,
    val fullNameInput: String = "",
    val phoneInput: String = "",
    val roleChoice: TransportJoinRoleChoice = TransportJoinRoleChoice.DRIVER,
    val freeMessageInput: String = "",
    val isSubmittingRequest: Boolean = false,
    val submitFailure: OrgJoinFailure? = null,
    val inviteSchoolCodeInput: String = "",
    val inviteCodeInput: String = "",
    val isRedeemingInvite: Boolean = false,
    val inviteFailure: OrgJoinFailure? = null,
    val waitingOrgId: String? = null,
    val waitingOrgName: String = "",
    val waitingOrgCode: String = "",
    val waitingRequest: PendingJoinRequest? = null,
    val directMemberDocActive: Boolean = false,
    val joinReqDocExistsOnServer: Boolean = true,
    val locallyCancelledWaiting: Boolean = false,
    val approvalState: JoinApprovalState = JoinApprovalState.NONE,
    val isCheckingStatus: Boolean = false,
    val isCancellingRequest: Boolean = false,
    val waitingFailure: OrgJoinFailure? = null,
    val listenerDiagnostics: OrgJoinListenerDiagnostics = OrgJoinListenerDiagnostics(),
    val busGateError: OrgJoinFailure? = null,
    val isSetupIncomplete: Boolean = false,
    val cooldownRemainingSeconds: Int = 0,
    val consecutiveWrongCodes: Int = 0
) {
    val isCooldownActive: Boolean
        get() = cooldownRemainingSeconds > 0
    val activeMemberships: List<OrgMembership>
        get() = userProfile.memberships.filter { it.isActive }

    val hasActiveMembership: Boolean
        get() = activeMemberships.isNotEmpty()

    val selectedMembership: OrgMembership?
        get() = activeMemberships.firstOrNull { it.orgId == selectedOrgId } ?: activeMemberships.firstOrNull()

    val activePendingOrRejectedRequest: PendingJoinRequest?
        get() = userProfile.pendingRequests.firstOrNull { it.isPending || it.isRejected || it.isApproved }

    val selectedOrgIdTail: String
        get() {
            val id = selectedMembership?.orgId ?: selectedOrgId.orEmpty()
            return if (id.length > 6) id.takeLast(6) else id.ifBlank { "—" }
        }
}

class OrgJoinViewModel(
    appContext: Context,
    private val timeProvider: TimeProvider = SystemTimeProvider,
    private val elapsedProvider: ElapsedRealtimeProvider = SystemElapsedRealtimeProvider
) : ViewModel() {

    private val context = appContext.applicationContext
    private val demoStore = DemoOrgJoinStore(timeProvider)
    private val selectionStore: OrgSelectionLocalStore = DataStoreOrgSelectionLocalStore(context)
    private val demoSelectionStore: OrgSelectionLocalStore = InMemoryOrgSelectionLocalStore()
    private val cooldownStore: OrgJoinCooldownStore = DataStoreOrgJoinCooldownStore(context)
    private val demoCooldownStore: OrgJoinCooldownStore = InMemoryOrgJoinCooldownStore()

    private val firestoreRepo = OrgJoinRepository(
        store = FirestoreOrgJoinStore { FirebaseRuntime.firestoreOrNull(context) },
        timeProvider = timeProvider,
        isOnlineProvider = { FirebaseRuntime.isNetworkConnected(context) }
    )
    private val demoRepo = OrgJoinRepository(
        store = demoStore,
        timeProvider = timeProvider,
        isOnlineProvider = { true },
        serverTimestampToken = { DemoOrgJoinStore.DEMO_SERVER_TS }
    )

    private val _uiState = MutableStateFlow(OrgJoinUiState())
    val uiState: StateFlow<OrgJoinUiState> = _uiState.asStateFlow()

    private val _shouldOpenInitialJoinOrWaiting = MutableStateFlow<String?>(null)
    val shouldOpenInitialJoinOrWaiting: StateFlow<String?> = _shouldOpenInitialJoinOrWaiting.asStateFlow()

    private var userDocListenerJob: Job? = null
    private var joinReqListenerJob: Job? = null
    private var cooldownTickerJob: Job? = null
    private var activeListenerKey: String? = null
    private var cachedCooldownState: OrgJoinCooldownState = OrgJoinCooldownState()
    var onOrganisationSwitchedHook: (prevOrgId: String, nextOrgId: String) -> Unit = { _, _ -> }

    private var lastSessionUid: String = ""
    private var lastDisplayName: String = ""
    private var lastEmail: String = ""
    private var lastUseFirestore: Boolean = false
    private var lastIsSetupIncomplete: Boolean = false
    private var isForeground: Boolean = false
    private var isWaitingScreenVisible: Boolean = false
    private var remoteConfigRoleRaw: String = "OTHER"
    private var remoteConfigRoleModeRaw: String = "single"
    private var initialCheckDoneForUid: String? = null
    var onOrgSwitchedHook: () -> Unit = {}

    private fun activeRepo(): OrgJoinRepository =
        if (lastUseFirestore) firestoreRepo else demoRepo

    private fun activeSelectionStore(): OrgSelectionLocalStore =
        if (lastUseFirestore) selectionStore else demoSelectionStore

    private fun activeCooldownStore(): OrgJoinCooldownStore =
        if (lastUseFirestore) cooldownStore else demoCooldownStore

    fun syncEnvironment(
        uid: String,
        displayName: String,
        email: String,
        useFirestoreDataSource: Boolean,
        remoteJoinRequestedRole: String,
        foreground: Boolean,
        remoteJoinRoleMode: String = "single",
        isSetupIncomplete: Boolean = false
    ) {
        val previousUid = lastSessionUid
        val sessionChanged = uid != previousUid || useFirestoreDataSource != lastUseFirestore
        lastSessionUid = uid
        lastDisplayName = displayName
        lastEmail = email
        lastUseFirestore = useFirestoreDataSource
        lastIsSetupIncomplete = isSetupIncomplete
        remoteConfigRoleRaw = remoteJoinRequestedRole
        remoteConfigRoleModeRaw = remoteJoinRoleMode
        isForeground = foreground

        if (uid.isBlank()) {
            stopAllListeners()
            stopCooldownTicker()
            initialCheckDoneForUid = null
            _shouldOpenInitialJoinOrWaiting.value = null
            _uiState.value = OrgJoinUiState(
                isDemoMode = !useFirestoreDataSource,
                isSetupIncomplete = isSetupIncomplete
            )
            return
        }

        if (sessionChanged) {
            stopAllListeners()
            stopCooldownTicker()
            if (previousUid.isNotBlank() && previousUid != uid) {
                initialCheckDoneForUid = null
                _shouldOpenInitialJoinOrWaiting.value = null
            }
            val prevName = if (previousUid == uid) _uiState.value.fullNameInput else ""
            _uiState.value = OrgJoinUiState(
                uid = uid,
                isDemoMode = !useFirestoreDataSource,
                fullNameInput = prevName.ifBlank { displayName },
                isInitialCheckRunning = true,
                isSetupIncomplete = isSetupIncomplete
            )
            refreshCooldownFromStore()
            runInitialProfileLoad(uid)
        } else {
            _uiState.value = _uiState.value.copy(
                uid = uid,
                isDemoMode = !useFirestoreDataSource,
                fullNameInput = _uiState.value.fullNameInput.ifBlank { displayName },
                isSetupIncomplete = isSetupIncomplete
            )
            applyCooldownCheck(persistIfChanged = false)
        }

        syncWaitingListenersIfNeeded()
    }

    private fun refreshCooldownFromStore() {
        viewModelScope.launch {
            val loaded = activeCooldownStore().load()
            cachedCooldownState = loaded
            applyCooldownCheck(persistIfChanged = true)
        }
    }

    private fun applyCooldownCheck(persistIfChanged: Boolean): Boolean {
        val res = OrgJoinCooldownPolicy.evaluate(cachedCooldownState, elapsedProvider.elapsedRealtimeMs())
        val changed = res.normalizedState != cachedCooldownState
        cachedCooldownState = res.normalizedState
        _uiState.value = _uiState.value.copy(
            cooldownRemainingSeconds = res.remainingSeconds,
            consecutiveWrongCodes = res.normalizedState.consecutiveFailures
        )
        if (persistIfChanged && changed) {
            val snapshot = cachedCooldownState
            viewModelScope.launch { activeCooldownStore().save(snapshot) }
        }
        if (res.isActive) {
            ensureCooldownTickerRunning()
        } else {
            stopCooldownTicker()
        }
        return res.isActive
    }

    private fun ensureCooldownTickerRunning() {
        if (cooldownTickerJob?.isActive == true) return
        cooldownTickerJob = viewModelScope.launch {
            while (true) {
                delay(1_000L)
                val stillActive = applyCooldownCheck(persistIfChanged = false)
                if (!stillActive) {
                    val snapshot = cachedCooldownState
                    activeCooldownStore().save(snapshot)
                    break
                }
            }
        }
    }

    private fun stopCooldownTicker() {
        cooldownTickerJob?.cancel()
        cooldownTickerJob = null
    }

    private fun recordFailureForCooldown(failure: OrgJoinFailure) {
        if (!OrgJoinCooldownPolicy.isWrongCodeError(failure.code)) return
        val next = OrgJoinCooldownPolicy.recordWrongAttempt(
            cachedCooldownState,
            elapsedProvider.elapsedRealtimeMs()
        )
        cachedCooldownState = next
        viewModelScope.launch { activeCooldownStore().save(next) }
        applyCooldownCheck(persistIfChanged = false)
    }

    private fun resetCooldownOnSuccess() {
        if (cachedCooldownState.consecutiveFailures == 0 && !cachedCooldownState.hasActiveWindow) return
        val cleared = OrgJoinCooldownPolicy.reset()
        cachedCooldownState = cleared
        stopCooldownTicker()
        _uiState.value = _uiState.value.copy(
            cooldownRemainingSeconds = 0,
            consecutiveWrongCodes = 0
        )
        viewModelScope.launch { activeCooldownStore().clear() }
    }

    private fun runInitialProfileLoad(uid: String) {
        viewModelScope.launch {
            val savedOrg = activeSelectionStore().loadSelectedOrgId(uid)
            val res = if (lastIsSetupIncomplete && lastUseFirestore) {
                Result.failure(IllegalStateException("FIREBASE_NOT_CONFIGURED"))
            } else {
                activeRepo().fetchUserProfileOnce(uid)
            }
            val profile = res.getOrNull() ?: UserJoinProfile(uid = uid)
            val effectiveOrg = OrgJoinStatusResolver.selectEffectiveOrgId(profile.memberships, savedOrg)
            if (effectiveOrg != null && effectiveOrg != savedOrg) {
                activeSelectionStore().saveSelectedOrgId(uid, effectiveOrg)
            }

            val pending = profile.pendingRequests.firstOrNull { it.isPending || it.isRejected || it.isApproved }
            val memberActive = if (pending != null && pending.isApproved) {
                activeRepo().isMemberActiveOnce(pending.orgId, uid).getOrDefault(false)
            } else {
                false
            }
            val current = _uiState.value
            val waitingOrgId = pending?.orgId ?: current.waitingOrgId
            val approval = if (waitingOrgId != null) {
                OrgJoinStatusResolver.resolveApprovalState(
                    orgId = waitingOrgId,
                    userProfile = profile,
                    joinRequestDocExists = pending != null,
                    joinRequestDoc = pending,
                    directMemberDocActive = memberActive,
                    locallyCancelled = false
                )
            } else {
                JoinApprovalState.NONE
            }

            _uiState.value = current.copy(
                isInitialCheckRunning = false,
                hasCompletedInitialCheck = true,
                userProfile = profile,
                selectedOrgId = effectiveOrg,
                waitingOrgId = waitingOrgId,
                waitingOrgName = pending?.orgName ?: current.waitingOrgName,
                waitingOrgCode = pending?.orgCode ?: current.waitingOrgCode,
                waitingRequest = pending,
                directMemberDocActive = memberActive,
                approvalState = approval,
                listenerDiagnostics = current.listenerDiagnostics.copy(
                    lastErrorCode = res.exceptionOrNull()?.let { OrgJoinErrorMapper.fromThrowable(it).diagnosticCode }
                )
            )

            // Resume waiting screen on next app start if a request already exists,
            // or open Join flow once if user has zero active memberships.
            if (initialCheckDoneForUid != uid) {
                initialCheckDoneForUid = uid
                if (profile.memberships.none { it.isActive }) {
                    _shouldOpenInitialJoinOrWaiting.value = if (pending != null) "waiting" else "join"
                }
            }
            syncWaitingListenersIfNeeded()
        }
    }

    fun consumeInitialAutoRoute() {
        _shouldOpenInitialJoinOrWaiting.value = null
    }

    fun setWaitingScreenVisible(visible: Boolean) {
        if (isWaitingScreenVisible == visible) return
        isWaitingScreenVisible = visible
        syncWaitingListenersIfNeeded()
    }

    private fun syncWaitingListenersIfNeeded() {
        val state = _uiState.value
        val uid = state.uid
        val targetOrgId = state.waitingOrgId ?: state.activePendingOrRejectedRequest?.orgId
        val shouldListen = isForeground && isWaitingScreenVisible && uid.isNotBlank() && !targetOrgId.isNullOrBlank()
        val desiredKey = if (shouldListen) "$uid|$targetOrgId|$lastUseFirestore" else null

        if (desiredKey == activeListenerKey) return
        stopAllListeners()
        if (desiredKey == null || targetOrgId.isNullOrBlank()) return

        activeListenerKey = desiredKey
        _uiState.value = _uiState.value.copy(
            waitingOrgId = targetOrgId,
            listenerDiagnostics = _uiState.value.listenerDiagnostics.copy(
                usersDocListenerActive = true,
                joinRequestDocListenerActive = true,
                activeJoinRequestOrgId = targetOrgId
            )
        )

        val fallbackName = _uiState.value.waitingOrgName
        val fallbackCode = _uiState.value.waitingOrgCode
        val repo = activeRepo()

        userDocListenerJob = viewModelScope.launch {
            repo.observeUserProfile(uid).collect { res ->
                res.onSuccess { profile ->
                    recomputeFromProfileAndRequest(profile = profile, err = null)
                }.onFailure { err ->
                    recomputeFromProfileAndRequest(profile = null, err = err)
                }
            }
        }
        joinReqListenerJob = viewModelScope.launch {
            repo.observeOwnJoinRequest(targetOrgId, uid, fallbackName, fallbackCode).collect { res ->
                res.onSuccess { req ->
                    recomputeFromJoinReqDoc(reqExists = req != null, reqDoc = req, err = null)
                }.onFailure { err ->
                    recomputeFromJoinReqDoc(reqExists = false, reqDoc = null, err = err)
                }
            }
        }
    }

    private fun stopAllListeners() {
        userDocListenerJob?.cancel()
        joinReqListenerJob?.cancel()
        userDocListenerJob = null
        joinReqListenerJob = null
        activeListenerKey = null
        val diag = _uiState.value.listenerDiagnostics
        if (diag.usersDocListenerActive || diag.joinRequestDocListenerActive) {
            _uiState.value = _uiState.value.copy(
                listenerDiagnostics = diag.copy(
                    usersDocListenerActive = false,
                    joinRequestDocListenerActive = false,
                    activeJoinRequestOrgId = null
                )
            )
        }
    }

    private suspend fun recomputeFromProfileAndRequest(profile: UserJoinProfile?, err: Throwable?) {
        val current = _uiState.value
        val newProfile = profile ?: current.userProfile
        val savedOrg = current.selectedOrgId ?: activeSelectionStore().loadSelectedOrgId(current.uid)
        val effectiveOrgId = OrgJoinStatusResolver.selectEffectiveOrgId(newProfile.memberships, savedOrg)
        if (effectiveOrgId != null && effectiveOrgId != savedOrg) {
            activeSelectionStore().saveSelectedOrgId(current.uid, effectiveOrgId)
        }
        val orgId = current.waitingOrgId ?: newProfile.pendingRequests.firstOrNull()?.orgId.orEmpty()
        val approval = if (orgId.isNotEmpty()) {
            OrgJoinStatusResolver.resolveApprovalState(
                orgId = orgId,
                userProfile = newProfile,
                joinRequestDocExists = current.joinReqDocExistsOnServer,
                joinRequestDoc = current.waitingRequest,
                directMemberDocActive = current.directMemberDocActive,
                locallyCancelled = current.locallyCancelledWaiting
            )
        } else {
            current.approvalState
        }
        val mappedFailure = err?.let { OrgJoinErrorMapper.fromThrowable(it) }
        _uiState.value = current.copy(
            userProfile = newProfile,
            selectedOrgId = effectiveOrgId,
            approvalState = approval,
            waitingFailure = mappedFailure ?: current.waitingFailure,
            listenerDiagnostics = current.listenerDiagnostics.copy(
                lastErrorCode = mappedFailure?.diagnosticCode ?: current.listenerDiagnostics.lastErrorCode
            )
        )
    }

    private fun recomputeFromJoinReqDoc(
        reqExists: Boolean,
        reqDoc: PendingJoinRequest?,
        err: Throwable?
    ) {
        val current = _uiState.value
        val orgId = current.waitingOrgId.orEmpty()
        val resolvedReq = reqDoc ?: current.userProfile.pendingRequests.firstOrNull { it.orgId == orgId }
        val approval = if (orgId.isNotEmpty()) {
            OrgJoinStatusResolver.resolveApprovalState(
                orgId = orgId,
                userProfile = current.userProfile,
                joinRequestDocExists = reqExists,
                joinRequestDoc = reqDoc,
                directMemberDocActive = current.directMemberDocActive,
                locallyCancelled = current.locallyCancelledWaiting
            )
        } else {
            current.approvalState
        }
        val mappedFailure = err?.let { OrgJoinErrorMapper.fromThrowable(it) }
        _uiState.value = current.copy(
            waitingRequest = resolvedReq,
            joinReqDocExistsOnServer = reqExists,
            approvalState = approval,
            waitingFailure = mappedFailure ?: current.waitingFailure,
            listenerDiagnostics = current.listenerDiagnostics.copy(
                lastErrorCode = mappedFailure?.diagnosticCode ?: current.listenerDiagnostics.lastErrorCode
            )
        )
    }

    fun onLookupCodeChanged(value: String) {
        _uiState.value = _uiState.value.copy(
            lookupCodeInput = value,
            lookupFailure = null
        )
    }

    fun findSchoolByCode() {
        val raw = _uiState.value.lookupCodeInput
        if (_uiState.value.isLookingUpSchool) return
        if (lastIsSetupIncomplete && lastUseFirestore) {
            _uiState.value = _uiState.value.copy(
                lookupFailure = OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.SETUP_INCOMPLETE)
            )
            return
        }
        if (applyCooldownCheck(persistIfChanged = true)) return

        _uiState.value = _uiState.value.copy(
            isLookingUpSchool = true,
            lookupFailure = null,
            isSchoolConfirmed = false
        )
        viewModelScope.launch {
            when (val res = activeRepo().lookupSchoolCode(raw)) {
                is OrgLookupOutcome.Found -> {
                    resetCooldownOnSuccess()
                    _uiState.value = _uiState.value.copy(
                        isLookingUpSchool = false,
                        lookedUpOrg = res.org,
                        isSchoolConfirmed = false,
                        inviteSchoolCodeInput = res.org.orgCode,
                        lookupFailure = null
                    )
                }
                is OrgLookupOutcome.Failure -> {
                    recordFailureForCooldown(res.failure)
                    _uiState.value = _uiState.value.copy(
                        isLookingUpSchool = false,
                        lookedUpOrg = null,
                        isSchoolConfirmed = false,
                        lookupFailure = res.failure,
                        listenerDiagnostics = _uiState.value.listenerDiagnostics.copy(
                            lastErrorCode = res.failure.diagnosticCode
                        )
                    )
                }
            }
        }
    }

    fun confirmLookedUpSchool() {
        _uiState.value = _uiState.value.copy(
            isSchoolConfirmed = true,
            submitFailure = null
        )
    }

    fun resetSchoolLookup() {
        _uiState.value = _uiState.value.copy(
            lookedUpOrg = null,
            isSchoolConfirmed = false,
            lookupFailure = null,
            submitFailure = null
        )
    }

    fun onJoinFormChanged(
        fullName: String = _uiState.value.fullNameInput,
        phone: String = _uiState.value.phoneInput,
        roleChoice: TransportJoinRoleChoice = _uiState.value.roleChoice,
        freeMessage: String = _uiState.value.freeMessageInput
    ) {
        _uiState.value = _uiState.value.copy(
            fullNameInput = fullName,
            phoneInput = phone,
            roleChoice = roleChoice,
            freeMessageInput = freeMessage,
            submitFailure = null
        )
    }

    fun prepareEditAndResend() {
        val current = _uiState.value
        val req = current.waitingRequest ?: current.activePendingOrRejectedRequest ?: return
        val code = req.orgCode.ifBlank { current.waitingOrgCode }
        val org = OrgCodeLookupResult(
            orgId = req.orgId,
            orgName = req.orgName.ifBlank { current.waitingOrgName },
            orgCode = code
        )
        _uiState.value = current.copy(
            lookupCodeInput = code,
            lookedUpOrg = org,
            isSchoolConfirmed = true,
            fullNameInput = current.fullNameInput.ifBlank { lastDisplayName },
            phoneInput = req.phone,
            freeMessageInput = "",
            submitFailure = null
        )
    }

    fun submitJoinRequest(onSubmitted: () -> Unit) {
        val current = _uiState.value
        val org = current.lookedUpOrg ?: return
        if (current.isSubmittingRequest) return
        _uiState.value = current.copy(isSubmittingRequest = true, submitFailure = null)

        viewModelScope.launch {
            when (
                val res = activeRepo().submitJoinRequest(
                    uid = lastSessionUid,
                    email = lastEmail,
                    org = org,
                    fullName = current.fullNameInput,
                    phone = current.phoneInput,
                    roleChoice = current.roleChoice,
                    freeMessage = current.freeMessageInput,
                    remoteConfigRole = remoteConfigRoleRaw,
                    joinRoleMode = remoteConfigRoleModeRaw
                )
            ) {
                is OrgJoinActionOutcome.Success -> {
                    val refreshed = activeRepo().fetchUserProfileOnce(lastSessionUid).getOrNull()
                    val req = activeRepo().fetchJoinRequestOnce(
                        orgId = org.orgId,
                        uid = lastSessionUid,
                        orgName = org.orgName,
                        orgCode = org.orgCode
                    ).getOrNull()
                    _uiState.value = _uiState.value.copy(
                        isSubmittingRequest = false,
                        userProfile = refreshed ?: _uiState.value.userProfile,
                        waitingOrgId = org.orgId,
                        waitingOrgName = org.orgName,
                        waitingOrgCode = org.orgCode,
                        waitingRequest = req,
                        joinReqDocExistsOnServer = true,
                        locallyCancelledWaiting = false,
                        approvalState = JoinApprovalState.PENDING,
                        waitingFailure = null
                    )
                    syncWaitingListenersIfNeeded()
                    onSubmitted()
                }
                is OrgJoinActionOutcome.Failure -> {
                    _uiState.value = _uiState.value.copy(
                        isSubmittingRequest = false,
                        submitFailure = res.failure,
                        listenerDiagnostics = _uiState.value.listenerDiagnostics.copy(
                            lastErrorCode = res.failure.diagnosticCode
                        )
                    )
                }
            }
        }
    }

    fun onInviteInputsChanged(
        schoolCode: String = _uiState.value.inviteSchoolCodeInput,
        inviteCode: String = _uiState.value.inviteCodeInput
    ) {
        _uiState.value = _uiState.value.copy(
            inviteSchoolCodeInput = schoolCode,
            inviteCodeInput = inviteCode,
            inviteFailure = null
        )
    }

    fun redeemInviteCode(onSuccess: (OrgMembership) -> Unit) {
        val current = _uiState.value
        if (current.isRedeemingInvite) return
        if (lastIsSetupIncomplete && lastUseFirestore) {
            _uiState.value = current.copy(
                inviteFailure = OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.SETUP_INCOMPLETE)
            )
            return
        }
        if (applyCooldownCheck(persistIfChanged = true)) return

        val knownOrg = current.lookedUpOrg?.takeIf {
            SchoolCodeNormalizer.matchesSchoolCode(current.inviteSchoolCodeInput, it.orgCode)
        }
        val invCheck = SchoolCodeNormalizer.normalizeInviteCode(current.inviteCodeInput)
        if (invCheck is InviteCodeResult.Invalid) {
            val failure = OrgJoinErrorMapper.fromInviteCodeError(invCheck.reason)
            recordFailureForCooldown(failure)
            _uiState.value = _uiState.value.copy(inviteFailure = failure)
            return
        }

        _uiState.value = current.copy(isRedeemingInvite = true, inviteFailure = null)
        viewModelScope.launch {
            when (
                val res = activeRepo().redeemInviteCode(
                    rawSchoolCode = current.inviteSchoolCodeInput,
                    rawInviteCode = current.inviteCodeInput,
                    uid = lastSessionUid,
                    name = current.fullNameInput.ifBlank { lastDisplayName },
                    email = lastEmail,
                    knownOrg = knownOrg
                )
            ) {
                is InviteRedeemOutcome.Success -> {
                    resetCooldownOnSuccess()
                    activeSelectionStore().saveSelectedOrgId(lastSessionUid, res.membership.orgId)
                    val refreshed = activeRepo().fetchUserProfileOnce(lastSessionUid).getOrNull()
                    val fallbackMemberships = (listOf(res.membership) + _uiState.value.userProfile.memberships)
                        .distinctBy { it.orgId }
                    val updatedProfile = refreshed ?: _uiState.value.userProfile.copy(memberships = fallbackMemberships)
                    _uiState.value = _uiState.value.copy(
                        isRedeemingInvite = false,
                        userProfile = updatedProfile,
                        selectedOrgId = res.membership.orgId,
                        waitingOrgId = res.membership.orgId,
                        approvalState = JoinApprovalState.ACTIVE,
                        inviteFailure = null,
                        busGateError = null
                    )
                    onSuccess(res.membership)
                }
                is InviteRedeemOutcome.Failure -> {
                    recordFailureForCooldown(res.failure)
                    _uiState.value = _uiState.value.copy(
                        isRedeemingInvite = false,
                        inviteFailure = res.failure,
                        listenerDiagnostics = _uiState.value.listenerDiagnostics.copy(
                            lastErrorCode = res.failure.diagnosticCode
                        )
                    )
                }
            }
        }
    }

    fun checkApprovalStatusAgain(onBecameActive: (OrgMembership) -> Unit) {
        val current = _uiState.value
        val uid = lastSessionUid
        val orgId = current.waitingOrgId ?: current.activePendingOrRejectedRequest?.orgId
        if (uid.isBlank() || orgId.isNullOrBlank() || current.isCheckingStatus) return

        _uiState.value = current.copy(isCheckingStatus = true, waitingFailure = null)
        viewModelScope.launch {
            val repo = activeRepo()
            val userRes = repo.fetchUserProfileOnce(uid)
            val reqRes = repo.fetchJoinRequestOnce(orgId, uid, current.waitingOrgName, current.waitingOrgCode)
            val memberRes = repo.isMemberActiveOnce(orgId, uid)

            val profile = userRes.getOrNull() ?: _uiState.value.userProfile
            val reqDoc = reqRes.getOrNull()
            val memberActive = memberRes.getOrDefault(false)
            val approval = OrgJoinStatusResolver.resolveApprovalState(
                orgId = orgId,
                userProfile = profile,
                joinRequestDocExists = reqDoc != null,
                joinRequestDoc = reqDoc,
                directMemberDocActive = memberActive,
                locallyCancelled = false
            )

            var activeMem = profile.memberships.firstOrNull { it.orgId == orgId && it.isActive }
            if (approval == JoinApprovalState.ACTIVE && activeMem == null) {
                activeMem = OrgMembership(
                    orgId = orgId,
                    orgName = current.waitingOrgName.ifBlank { orgId },
                    orgCode = current.waitingOrgCode,
                    role = reqDoc?.requestedRole ?: "OTHER",
                    status = "active"
                )
            }

            val updatedMemberships = if (activeMem != null && profile.memberships.none { it.orgId == orgId && it.isActive }) {
                profile.memberships.filterNot { it.orgId == orgId } + activeMem
            } else {
                profile.memberships
            }
            val effectiveProfile = profile.copy(memberships = updatedMemberships)

            if (approval == JoinApprovalState.ACTIVE && activeMem != null) {
                activeSelectionStore().saveSelectedOrgId(uid, activeMem.orgId)
            }

            val firstErr = userRes.exceptionOrNull() ?: reqRes.exceptionOrNull() ?: memberRes.exceptionOrNull()
            val errFailure = firstErr?.let { OrgJoinErrorMapper.fromThrowable(it) }

            _uiState.value = _uiState.value.copy(
                isCheckingStatus = false,
                userProfile = effectiveProfile,
                selectedOrgId = if (approval == JoinApprovalState.ACTIVE) orgId else _uiState.value.selectedOrgId,
                waitingRequest = reqDoc ?: effectiveProfile.pendingRequests.firstOrNull { it.orgId == orgId },
                joinReqDocExistsOnServer = reqDoc != null,
                directMemberDocActive = memberActive,
                approvalState = approval,
                waitingFailure = errFailure,
                listenerDiagnostics = _uiState.value.listenerDiagnostics.copy(
                    lastErrorCode = errFailure?.diagnosticCode ?: _uiState.value.listenerDiagnostics.lastErrorCode
                )
            )

            if (approval == JoinApprovalState.ACTIVE && activeMem != null) {
                onBecameActive(activeMem)
            }
        }
    }

    fun cancelPendingRequest(onCancelled: () -> Unit) {
        val current = _uiState.value
        val uid = lastSessionUid
        val orgId = current.waitingOrgId ?: current.activePendingOrRejectedRequest?.orgId
        if (uid.isBlank() || orgId.isNullOrBlank() || current.isCancellingRequest) return

        _uiState.value = current.copy(isCancellingRequest = true, waitingFailure = null)
        viewModelScope.launch {
            when (val res = activeRepo().cancelJoinRequest(orgId, uid)) {
                is OrgJoinActionOutcome.Success -> {
                    val refreshed = activeRepo().fetchUserProfileOnce(uid).getOrNull()
                    _uiState.value = _uiState.value.copy(
                        isCancellingRequest = false,
                        userProfile = refreshed ?: _uiState.value.userProfile,
                        waitingOrgId = null,
                        waitingRequest = null,
                        locallyCancelledWaiting = true,
                        approvalState = JoinApprovalState.NONE,
                        waitingFailure = null
                    )
                    stopAllListeners()
                    onCancelled()
                }
                is OrgJoinActionOutcome.Failure -> {
                    _uiState.value = _uiState.value.copy(
                        isCancellingRequest = false,
                        waitingFailure = res.failure,
                        listenerDiagnostics = _uiState.value.listenerDiagnostics.copy(
                            lastErrorCode = res.failure.diagnosticCode
                        )
                    )
                }
            }
        }
    }

    fun selectOrganisation(orgId: String) {
        val uid = lastSessionUid
        val prevOrgId = _uiState.value.selectedOrgId ?: _uiState.value.selectedMembership?.orgId
        val orgChanged = !prevOrgId.isNullOrBlank() && prevOrgId != orgId
        _uiState.value = _uiState.value.copy(selectedOrgId = orgId, busGateError = null)
        if (orgChanged) {
            onOrganisationSwitchedHook(prevOrgId!!, orgId)
            onOrgSwitchedHook()
        }
        if (uid.isNotBlank()) {
            viewModelScope.launch {
                activeSelectionStore().saveSelectedOrgId(uid, orgId)
            }
        }
    }

    fun validateBusTokenAgainstSelectedOrg(rawBusToken: String): OrgJoinFailure? {
        val current = _uiState.value
        return when (
            val gate = OrgJoinStatusResolver.checkBusLinkGate(
                activeMemberships = current.activeMemberships,
                selectedOrgId = current.selectedOrgId,
                rawBusToken = rawBusToken
            )
        ) {
            is BusLinkGateResult.Allowed -> {
                _uiState.value = current.copy(busGateError = null)
                null
            }
            BusLinkGateResult.BlockedNoMembership -> {
                val f = OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.MEMBERSHIP_REQUIRED)
                _uiState.value = current.copy(busGateError = f)
                f
            }
            is BusLinkGateResult.BlockedWrongOrg -> {
                val msgEn = "This bus code is for school \"${gate.tokenOrgId}\", not \"${gate.chosenOrgName}\" (${gate.chosenOrgId}). Switch school above or use a bus code from ${gate.chosenOrgName}."
                val msgHi = "यह बस कोड दूसरे स्कूल (${gate.tokenOrgId}) का है, \"${gate.chosenOrgName}\" का नहीं। ऊपर से सही स्कूल चुनें या सही बस कोड डालें।"
                val f = OrgJoinErrorMapper.fromCode(OrgJoinErrorCode.WRONG_ORG_FOR_BUS, msgEn)
                    .copy(messageHi = msgHi)
                _uiState.value = current.copy(busGateError = f)
                f
            }
        }
    }

    fun clearBusGateError() {
        if (_uiState.value.busGateError != null) {
            _uiState.value = _uiState.value.copy(busGateError = null)
        }
    }

    suspend fun cleanupPendingRequestsForAccountDeletion(uid: String) {
        try {
            activeRepo().cleanupPendingRequestsForAccountDeletion(uid)
            selectionStore.clearAll()
            demoSelectionStore.clearAll()
            cooldownStore.clear()
            demoCooldownStore.clear()
            demoStore.resetDemoState()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Best-effort cleanup only
        }
    }

    fun wipeOnSignOut() {
        stopAllListeners()
        stopCooldownTicker()
        cachedCooldownState = OrgJoinCooldownPolicy.reset()
        viewModelScope.launch {
            selectionStore.clearAll()
            demoSelectionStore.clearAll()
            cooldownStore.clear()
            demoCooldownStore.clear()
        }
        demoStore.resetDemoState()
        initialCheckDoneForUid = null
        _shouldOpenInitialJoinOrWaiting.value = null
        _uiState.value = OrgJoinUiState(
            isDemoMode = !lastUseFirestore,
            isSetupIncomplete = lastIsSetupIncomplete
        )
    }

    suspend fun checkMemberActiveOnce(orgId: String, uid: String): Result<Boolean> {
        if (!lastUseFirestore) {
            if (DemoAccessSimulation.isRemoved()) {
                return Result.success(false)
            }
            if (uid == "demo_driver_01" && orgId == DemoOrgJoinStore.DEMO_ORG_ID) {
                return Result.success(true)
            }
        }
        return activeRepo().isMemberActiveOnce(orgId, uid)
    }

    override fun onCleared() {
        stopAllListeners()
        stopCooldownTicker()
        super.onCleared()
    }
}
