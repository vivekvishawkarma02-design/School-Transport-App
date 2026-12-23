package com.example.ui

import android.app.Activity
import android.content.Context
import com.example.ads.AdFormatUnits
import com.example.ads.AdManager
import com.example.ads.AdRuntimeDiagnostics
import com.example.ads.AdScreenSurface
import com.example.ads.ConsentManager
import com.example.ads.ConsentUiState
import com.example.ads.DataStoreRewardedCreditsGateway
import com.example.ads.RewardedCreditsGateway
import com.example.ads.RewardedCreditsSnapshot
import com.example.ads.RewardedGateEvaluation
import com.example.ads.RewardedGateOutcome
import com.example.ads.TransportAdsConfig
import com.example.ads.TransportAdsPolicy
import com.example.data.AppConfigState
import com.example.data.DataSourcePolicy
import com.example.data.TripSessionState
import com.example.data.TrustedClockGateway
import com.example.domain.ResolvedVehiclePlan
import com.example.domain.TimeProvider
import com.example.domain.TrustedClockSnapshot
import com.example.domain.VehiclePlan
import com.example.domain.VehiclePlanResolver
import com.example.model.BusSummary
import com.example.model.RouteShift
import com.example.model.TripMode
import com.example.model.VehicleTier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RewardedGateDialogState(
    val bus: BusSummary,
    val shift: RouteShift,
    val resolvedPlan: ResolvedVehiclePlan,
    val evaluation: RewardedGateEvaluation,
    val isWatchingAd: Boolean = false,
    val lastFailureMessage: String? = null
)

data class PlanAndAdsUiState(
    val resolvedPlan: ResolvedVehiclePlan = ResolvedVehiclePlan(),
    val effectiveConfig: AppConfigState = AppConfigState(),
    val isDemoMode: Boolean = false,
    val demoPlanGatingOverride: Boolean = false,
    val demoSimulateRewardedFailure: Boolean = false,
    val trustedClock: TrustedClockSnapshot = TrustedClockSnapshot(),
    val consentState: ConsentUiState = ConsentUiState(),
    val rewardedCredits: RewardedCreditsSnapshot = RewardedCreditsSnapshot(),
    val adDiagnostics: AdRuntimeDiagnostics = AdRuntimeDiagnostics(),
    val pendingGate: RewardedGateDialogState? = null
)

/**
 * Coordinates per-vehicle plan evaluation, mid-trip lock, UMP consent, rewarded trip gate,
 * banner/app-open/interstitial lifecycle, and Diagnostics inspection — keeping TransportViewModel compact.
 */
class PlanAndAdsCoordinator(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val timeProvider: TimeProvider,
    private val configState: StateFlow<AppConfigState>,
    private val selectedBus: StateFlow<BusSummary?>,
    private val tripState: StateFlow<TripSessionState>,
    private val trustedClockGateway: TrustedClockGateway,
    private val rewardedCreditsGateway: RewardedCreditsGateway = DataStoreRewardedCreditsGateway(appContext, timeProvider),
    private val consentManager: ConsentManager = ConsentManager(appContext),
    private val adManager: AdManager = AdManager(appContext, timeProvider),
    private val unitsProvider: () -> AdFormatUnits = { TransportAdsConfig.current() },
    private val isDemoGuestFlow: StateFlow<Boolean> = MutableStateFlow(false)
) {
    private val _demoPlanGatingOverride = MutableStateFlow(false)
    private val _demoSimulateRewardedFailure = MutableStateFlow(false)
    private val _pendingGate = MutableStateFlow<RewardedGateDialogState?>(null)
    private var pendingGateProceedCallback: (() -> Unit)? = null

    private data class CoreInputs(
        val bus: BusSummary?,
        val cfg: AppConfigState,
        val clock: TrustedClockSnapshot,
        val trip: TripSessionState,
        val demoGating: Boolean,
        val demoGuest: Boolean
    )

    private data class AdInputs(
        val consent: ConsentUiState,
        val credits: RewardedCreditsSnapshot,
        val diag: AdRuntimeDiagnostics,
        val gate: RewardedGateDialogState?,
        val demoFail: Boolean
    )

    private val coreFlow = combine(
        combine(selectedBus, configState, trustedClockGateway.snapshotFlow) { bus, cfg, clock ->
            Triple(bus, cfg, clock)
        },
        tripState,
        _demoPlanGatingOverride,
        isDemoGuestFlow
    ) { (bus, cfg, clock), trip, demoGating, demoGuest ->
        CoreInputs(bus, cfg, clock, trip, demoGating, demoGuest)
    }

    private val adFlow = combine(
        consentManager.state,
        rewardedCreditsGateway.state,
        adManager.diagnostics,
        _pendingGate,
        _demoSimulateRewardedFailure
    ) { consent, credits, diag, gate, demoFail ->
        AdInputs(consent, credits, diag, gate, demoFail)
    }

    val uiState: StateFlow<PlanAndAdsUiState> = combine(coreFlow, adFlow) { core, ads ->
        val isDemo = DataSourcePolicy.isDemoSessionActive(core.cfg.useFirestoreDataSource, core.demoGuest)
        val effCfg = effectiveConfigFor(core.cfg, core.demoGating, core.demoGuest)
        val resolved = resolveEffectivePlanWithMidTripLock(
            bus = core.bus,
            cfg = effCfg,
            clock = core.clock,
            trip = core.trip
        )
        PlanAndAdsUiState(
            resolvedPlan = resolved,
            effectiveConfig = effCfg,
            isDemoMode = isDemo,
            demoPlanGatingOverride = core.demoGating,
            demoSimulateRewardedFailure = ads.demoFail,
            trustedClock = core.clock,
            consentState = ads.consent,
            rewardedCredits = ads.credits,
            adDiagnostics = ads.diag,
            pendingGate = ads.gate
        )
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000L), PlanAndAdsUiState())

    init {
        scope.launch {
            trustedClockGateway.loadInitialSnapshot()
            rewardedCreditsGateway.loadCredits(timeProvider.nowMs())
            consentManager.refreshCachedState(currentIsDemo())
        }
    }

    private fun currentIsDemo(): Boolean =
        DataSourcePolicy.isDemoSessionActive(configState.value.useFirestoreDataSource, isDemoGuestFlow.value)

    fun effectiveConfig(): AppConfigState =
        effectiveConfigFor(configState.value, _demoPlanGatingOverride.value, isDemoGuestFlow.value)

    fun resolveForBus(bus: BusSummary?): ResolvedVehiclePlan {
        val cfg = effectiveConfig()
        return resolveEffectivePlanWithMidTripLock(
            bus = bus,
            cfg = cfg,
            clock = trustedClockGateway.snapshotFlow.value,
            trip = tripState.value
        )
    }

    fun onActivityForeground(activity: Activity?, surface: AdScreenSurface) {
        scope.launch {
            val nowMs = timeProvider.nowMs()
            trustedClockGateway.loadInitialSnapshot()
            rewardedCreditsGateway.loadCredits(nowMs)
            val cfg = effectiveConfig()
            val isDemo = DataSourcePolicy.isDemoSessionActive(cfg.useFirestoreDataSource, isDemoGuestFlow.value)
            val plan = resolveForBus(selectedBus.value)
            val tripRunning = tripState.value.isTripActiveOrStarting

            // Strictly do nothing with UMP / MobileAds when gating OFF, ads disabled, or vehicle is PAID
            if (!cfg.planGatingEnabled || !cfg.adsEnabledTransport || plan.effectiveTier == VehicleTier.PAID) {
                return@launch
            }
            if (activity != null) {
                consentManager.requestConsentIfNeeded(activity, isDemo) { canRequest ->
                    if (canRequest && !tripRunning) {
                        adManager.preloadFormatsIfEligible(plan, cfg, canRequest, tripRunning)
                        adManager.maybeShowStartupAppOpen(
                            activity = activity,
                            plan = plan,
                            config = cfg,
                            consentCanRequestAds = canRequest,
                            surface = surface,
                            isTripRunning = tripRunning
                        )
                    }
                }
            }
        }
    }

    fun showPrivacyOptionsForm(activity: Activity?) {
        if (activity == null) return
        consentManager.showPrivacyOptionsForm(activity)
    }

    fun setDemoPlanGatingOverride(enabled: Boolean) {
        _demoPlanGatingOverride.value = enabled
        consentManager.refreshCachedState(currentIsDemo())
    }

    fun setDemoSimulateRewardedFailure(enabled: Boolean) {
        _demoSimulateRewardedFailure.value = enabled
    }

    fun prepareTripStartFlow(
        bus: BusSummary,
        shift: RouteShift,
        refreshConflictAndStartGps: suspend (BusSummary) -> Unit,
        onProceedToConsent: () -> Unit
    ) {
        scope.launch {
            val nowMs = timeProvider.nowMs()
            val cfg = effectiveConfig()
            val credits = rewardedCreditsGateway.loadCredits(nowMs)
            val plan = VehiclePlanResolver.resolve(
                plan = bus.vehiclePlan,
                planGatingEnabled = cfg.planGatingEnabled,
                nowMs = nowMs,
                trustedClock = trustedClockGateway.snapshotFlow.value
            )
            val diag = adManager.diagnostics.value
            val consentOk = consentManager.state.value.canRequestAds || currentIsDemo()
            val eval = TransportAdsPolicy.evaluateRewardedGate(
                plan = plan,
                config = cfg,
                consentCanRequestAds = consentOk,
                units = unitsProvider(),
                currentCredits = credits.credits,
                consecutiveFailures = diag.consecutiveRewardedFailures,
                firstFailureAtMs = diag.firstRewardedFailureAtMs,
                nowMs = nowMs
            )

            when (eval.outcome) {
                RewardedGateOutcome.NOT_NEEDED,
                RewardedGateOutcome.READY_CREDITS_MET -> {
                    proceedAfterGate(bus, plan, refreshConflictAndStartGps, onProceedToConsent)
                }
                RewardedGateOutcome.FAIL_OPEN_ALLOWED -> {
                    eval.failOpenReason?.let { adManager.recordFailOpenUsed(it) }
                    if (eval.failOpenReason == "FAIL_OPEN_3_FAILURES" ||
                        eval.failOpenReason == "FAIL_OPEN_60S_TIMEOUT"
                    ) {
                        pendingGateProceedCallback = {
                            scope.launch {
                                proceedAfterGate(bus, plan, refreshConflictAndStartGps, onProceedToConsent)
                            }
                        }
                        _pendingGate.value = RewardedGateDialogState(
                            bus = bus,
                            shift = shift,
                            resolvedPlan = plan,
                            evaluation = eval
                        )
                    } else {
                        proceedAfterGate(bus, plan, refreshConflictAndStartGps, onProceedToConsent)
                    }
                }
                RewardedGateOutcome.WATCH_AD_REQUIRED,
                RewardedGateOutcome.BLOCKED_AD_UNAVAILABLE -> {
                    pendingGateProceedCallback = {
                        scope.launch {
                            proceedAfterGate(bus, plan, refreshConflictAndStartGps, onProceedToConsent)
                        }
                    }
                    _pendingGate.value = RewardedGateDialogState(
                        bus = bus,
                        shift = shift,
                        resolvedPlan = plan,
                        evaluation = eval
                    )
                }
            }
        }
    }

    fun watchRewardedAdInGate(activity: Activity?) {
        val currentGate = _pendingGate.value ?: return
        if (currentGate.isWatchingAd) return
        val cfg = effectiveConfig()
        val isDemo = DataSourcePolicy.isDemoSessionActive(cfg.useFirestoreDataSource, isDemoGuestFlow.value)
        val consentOk = consentManager.state.value.canRequestAds || isDemo

        _pendingGate.value = currentGate.copy(isWatchingAd = true, lastFailureMessage = null)
        adManager.showRewardedToEarnCredit(
            activity = activity,
            plan = currentGate.resolvedPlan,
            config = cfg,
            consentCanRequestAds = consentOk,
            isDemoMode = isDemo,
            simulateFailureInDemo = _demoSimulateRewardedFailure.value,
            onEarned = {
                scope.launch {
                    val nowMs = timeProvider.nowMs()
                    val updatedCredits = rewardedCreditsGateway.grantEarnedCredit(nowMs)
                    val diag = adManager.diagnostics.value
                    val eval = TransportAdsPolicy.evaluateRewardedGate(
                        plan = currentGate.resolvedPlan,
                        config = cfg,
                        consentCanRequestAds = consentOk,
                        units = unitsProvider(),
                        currentCredits = updatedCredits.credits,
                        consecutiveFailures = diag.consecutiveRewardedFailures,
                        firstFailureAtMs = diag.firstRewardedFailureAtMs,
                        nowMs = nowMs
                    )
                    if (eval.outcome == RewardedGateOutcome.READY_CREDITS_MET ||
                        eval.outcome == RewardedGateOutcome.NOT_NEEDED
                    ) {
                        val cb = pendingGateProceedCallback
                        pendingGateProceedCallback = null
                        _pendingGate.value = null
                        cb?.invoke()
                    } else {
                        _pendingGate.value = currentGate.copy(
                            isWatchingAd = false,
                            evaluation = eval,
                            lastFailureMessage = null
                        )
                    }
                }
            },
            onFailed = { reason ->
                scope.launch {
                    val nowMs = timeProvider.nowMs()
                    val credits = rewardedCreditsGateway.loadCredits(nowMs)
                    val diag = adManager.diagnostics.value
                    val eval = TransportAdsPolicy.evaluateRewardedGate(
                        plan = currentGate.resolvedPlan,
                        config = cfg,
                        consentCanRequestAds = consentOk,
                        units = unitsProvider(),
                        currentCredits = credits.credits,
                        consecutiveFailures = diag.consecutiveRewardedFailures,
                        firstFailureAtMs = diag.firstRewardedFailureAtMs,
                        nowMs = nowMs
                    )
                    if (eval.outcome == RewardedGateOutcome.FAIL_OPEN_ALLOWED) {
                        eval.failOpenReason?.let { adManager.recordFailOpenUsed(it) }
                    }
                    _pendingGate.value = currentGate.copy(
                        isWatchingAd = false,
                        evaluation = eval,
                        lastFailureMessage = reason
                    )
                }
            }
        )
    }

    fun continueFromFailOpenGate() {
        val gate = _pendingGate.value ?: return
        if (gate.evaluation.outcome != RewardedGateOutcome.FAIL_OPEN_ALLOWED &&
            gate.evaluation.outcome != RewardedGateOutcome.READY_CREDITS_MET &&
            gate.evaluation.outcome != RewardedGateOutcome.NOT_NEEDED
        ) {
            return
        }
        val cb = pendingGateProceedCallback
        pendingGateProceedCallback = null
        _pendingGate.value = null
        cb?.invoke()
    }

    fun dismissRewardedGate() {
        pendingGateProceedCallback = null
        _pendingGate.value = null
    }

    fun onTripStartedConsumeGateCreditsIfNeeded() {
        scope.launch {
            rewardedCreditsGateway.consumeCreditsForTripStart(timeProvider.nowMs())
            adManager.resetRewardedFailures()
        }
    }

    fun showPostSummaryInterstitial(activity: Activity?, onDone: () -> Unit) {
        val cfg = effectiveConfig()
        val isDemo = DataSourcePolicy.isDemoSessionActive(cfg.useFirestoreDataSource, isDemoGuestFlow.value)
        val plan = resolveForBus(selectedBus.value)
        val consentOk = consentManager.state.value.canRequestAds || isDemo
        adManager.showPostSummaryInterstitialIfEligible(
            activity = activity,
            plan = plan,
            config = cfg,
            consentCanRequestAds = consentOk,
            isTripRunning = tripState.value.isTripActiveOrStarting,
            isDemoMode = isDemo,
            onComplete = onDone
        )
    }

    suspend fun wipeAllOnSignOutOrDelete() {
        _demoPlanGatingOverride.value = false
        _demoSimulateRewardedFailure.value = false
        _pendingGate.value = null
        pendingGateProceedCallback = null
        trustedClockGateway.clearAll()
        rewardedCreditsGateway.resetAll()
    }

    private suspend fun proceedAfterGate(
        bus: BusSummary,
        plan: ResolvedVehiclePlan,
        refreshConflictAndStartGps: suspend (BusSummary) -> Unit,
        onProceedToConsent: () -> Unit
    ) {
        if (plan.tripMode == TripMode.MANUAL) {
            onProceedToConsent()
        } else {
            refreshConflictAndStartGps(bus)
            onProceedToConsent()
        }
    }

    private fun effectiveConfigFor(cfg: AppConfigState, demoGating: Boolean, demoGuest: Boolean): AppConfigState =
        if (DataSourcePolicy.isDemoSessionActive(cfg.useFirestoreDataSource, demoGuest) && demoGating && !cfg.planGatingEnabled) {
            cfg.copy(planGatingEnabled = true)
        } else {
            cfg
        }

    private fun resolveEffectivePlanWithMidTripLock(
        bus: BusSummary?,
        cfg: AppConfigState,
        clock: TrustedClockSnapshot,
        trip: TripSessionState
    ): ResolvedVehiclePlan {
        val base = if (bus != null) {
            VehiclePlanResolver.resolve(
                plan = bus.vehiclePlan,
                planGatingEnabled = cfg.planGatingEnabled,
                nowMs = timeProvider.nowMs(),
                trustedClock = clock
            )
        } else {
            VehiclePlanResolver.resolve(
                plan = VehiclePlan(),
                planGatingEnabled = cfg.planGatingEnabled,
                nowMs = timeProvider.nowMs(),
                trustedClock = clock
            )
        }
        // Mid-trip lock: never switch TripMode while a trip is running
        return if (trip.isTripActiveOrStarting && bus?.busKey == trip.busKey) {
            base.copy(
                effectiveTier = trip.vehicleTier,
                tripMode = trip.tripMode,
                showAds = false // Never show ads mid-trip
            )
        } else {
            base
        }
    }
}
