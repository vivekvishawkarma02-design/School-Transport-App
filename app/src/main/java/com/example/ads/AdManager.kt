package com.example.ads

import android.app.Activity
import android.content.Context
import com.example.data.AppConfigState
import com.example.domain.ResolvedVehiclePlan
import com.example.domain.TimeProvider
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AdRuntimeDiagnostics(
    val sdkInitialized: Boolean = false,
    val lastAppOpenShownAtMs: Long? = null,
    val lastInterstitialShownAtMs: Long? = null,
    val consecutiveRewardedFailures: Int = 0,
    val firstRewardedFailureAtMs: Long? = null,
    val lastFailOpenReason: String? = null,
    val lastAdErrorNote: String? = null,
    val isInterstitialReady: Boolean = false,
    val isAppOpenReady: Boolean = false,
    val isRewardedLoading: Boolean = false
)

/**
 * Coordinates Mobile Ads SDK lifecycle, child-safe RequestConfiguration, App Open, Interstitial, and Rewarded formats.
 * Never loads or initializes ads for PAID vehicles, when plan_gating_enabled = false, when ads_enabled_transport = false,
 * when UMP consent denies requests, or when ad unit secrets are missing.
 */
class AdManager(
    private val appContext: Context,
    private val timeProvider: TimeProvider,
    private val unitsProvider: () -> AdFormatUnits = { TransportAdsConfig.current() }
) {
    private val _diagnostics = MutableStateFlow(AdRuntimeDiagnostics())
    val diagnostics: StateFlow<AdRuntimeDiagnostics> = _diagnostics.asStateFlow()

    private var appOpenAd: AppOpenAd? = null
    private var interstitialAd: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null
    private var isInitializingSdk = false
    private var isLoadingAppOpen = false
    private var isLoadingInterstitial = false

    @Suppress("DEPRECATION")
    fun ensureSdkInitializedIfAllowed(
        plan: ResolvedVehiclePlan,
        config: AppConfigState,
        consentCanRequestAds: Boolean
    ): Boolean {
        val units = unitsProvider()
        if (!TransportAdsPolicy.isBaseAdEligible(plan, config, consentCanRequestAds)) return false
        if (!units.isAppIdConfigured) return false
        if (_diagnostics.value.sdkInitialized || isInitializingSdk) return _diagnostics.value.sdkInitialized

        isInitializingSdk = true
        return try {
            val reqConfig = RequestConfiguration.Builder()
                .setTagForChildDirectedTreatment(RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_FALSE)
                .setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_G)
                .build()
            MobileAds.setRequestConfiguration(reqConfig)
            MobileAds.initialize(appContext) {
                isInitializingSdk = false
                _diagnostics.value = _diagnostics.value.copy(sdkInitialized = true)
            }
            _diagnostics.value = _diagnostics.value.copy(sdkInitialized = true)
            true
        } catch (e: Throwable) {
            isInitializingSdk = false
            _diagnostics.value = _diagnostics.value.copy(lastAdErrorNote = e.message ?: "SDK_INIT_ERROR")
            false
        }
    }

    fun preloadFormatsIfEligible(
        plan: ResolvedVehiclePlan,
        config: AppConfigState,
        consentCanRequestAds: Boolean,
        isTripRunning: Boolean
    ) {
        val units = unitsProvider()
        if (!TransportAdsPolicy.isBaseAdEligible(plan, config, consentCanRequestAds)) return
        if (isTripRunning) return
        ensureSdkInitializedIfAllowed(plan, config, consentCanRequestAds)
        if (units.isInterstitialEnabled && interstitialAd == null && !isLoadingInterstitial) {
            loadInterstitial(units.interstitialUnitId)
        }
        if (units.isAppOpenEnabled && appOpenAd == null && !isLoadingAppOpen) {
            loadAppOpen(units.appOpenUnitId)
        }
    }

    fun maybeShowStartupAppOpen(
        activity: Activity?,
        plan: ResolvedVehiclePlan,
        config: AppConfigState,
        consentCanRequestAds: Boolean,
        surface: AdScreenSurface,
        isTripRunning: Boolean
    ): Boolean {
        val units = unitsProvider()
        val nowMs = timeProvider.nowMs()
        val eligible = TransportAdsPolicy.shouldShowStartupAppOpen(
            plan = plan,
            config = config,
            consentCanRequestAds = consentCanRequestAds,
            units = units,
            surface = surface,
            isTripRunning = isTripRunning,
            lastShownAtMs = _diagnostics.value.lastAppOpenShownAtMs,
            nowMs = nowMs
        )
        if (!eligible || activity == null || activity.isFinishing || activity.isDestroyed) return false
        val readyAd = appOpenAd
        if (readyAd == null) {
            loadAppOpen(units.appOpenUnitId)
            return false
        }
        appOpenAd = null
        _diagnostics.value = _diagnostics.value.copy(isAppOpenReady = false)
        return try {
            readyAd.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdShowedFullScreenContent() {
                    _diagnostics.value = _diagnostics.value.copy(lastAppOpenShownAtMs = timeProvider.nowMs())
                }
                override fun onAdFailedToShowFullScreenContent(error: AdError) {
                    _diagnostics.value = _diagnostics.value.copy(lastAdErrorNote = "AppOpen: ${error.code}")
                }
            }
            readyAd.show(activity)
            true
        } catch (e: Throwable) {
            _diagnostics.value = _diagnostics.value.copy(lastAdErrorNote = e.message)
            false
        }
    }

    fun showPostSummaryInterstitialIfEligible(
        activity: Activity?,
        plan: ResolvedVehiclePlan,
        config: AppConfigState,
        consentCanRequestAds: Boolean,
        isTripRunning: Boolean,
        isDemoMode: Boolean,
        onComplete: () -> Unit
    ) {
        val units = unitsProvider()
        val nowMs = timeProvider.nowMs()
        val eligible = TransportAdsPolicy.shouldShowPostSummaryInterstitial(
            plan = plan,
            config = config,
            consentCanRequestAds = consentCanRequestAds,
            units = units,
            isTripRunning = isTripRunning,
            lastShownAtMs = _diagnostics.value.lastInterstitialShownAtMs,
            nowMs = nowMs
        )
        if (!eligible || activity == null || activity.isFinishing || activity.isDestroyed) {
            onComplete()
            return
        }
        if (isDemoMode) {
            _diagnostics.value = _diagnostics.value.copy(lastInterstitialShownAtMs = nowMs)
            onComplete()
            return
        }
        val ad = interstitialAd
        if (ad == null) {
            loadInterstitial(units.interstitialUnitId)
            onComplete()
            return
        }
        interstitialAd = null
        _diagnostics.value = _diagnostics.value.copy(isInterstitialReady = false)
        try {
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdShowedFullScreenContent() {
                    _diagnostics.value = _diagnostics.value.copy(lastInterstitialShownAtMs = timeProvider.nowMs())
                }
                override fun onAdDismissedFullScreenContent() {
                    onComplete()
                }
                override fun onAdFailedToShowFullScreenContent(error: AdError) {
                    _diagnostics.value = _diagnostics.value.copy(lastAdErrorNote = "Interstitial: ${error.code}")
                    onComplete()
                }
            }
            ad.show(activity)
        } catch (e: Throwable) {
            _diagnostics.value = _diagnostics.value.copy(lastAdErrorNote = e.message)
            onComplete()
        }
    }

    fun showRewardedToEarnCredit(
        activity: Activity?,
        plan: ResolvedVehiclePlan,
        config: AppConfigState,
        consentCanRequestAds: Boolean,
        isDemoMode: Boolean,
        simulateFailureInDemo: Boolean,
        onEarned: () -> Unit,
        onFailed: (String) -> Unit
    ) {
        val units = unitsProvider()
        if (!TransportAdsPolicy.isBaseAdEligible(plan, config, consentCanRequestAds) || !units.isRewardedEnabled) {
            recordRewardedFailure("NOT_CONFIGURED")
            onFailed("AD_UNAVAILABLE")
            return
        }

        if (isDemoMode) {
            if (simulateFailureInDemo) {
                recordRewardedFailure("DEMO_SIMULATED_NO_FILL")
                onFailed("DEMO_SIMULATED_NO_FILL")
            } else {
                recordRewardedSuccess()
                onEarned()
            }
            return
        }

        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            recordRewardedFailure("NO_ACTIVITY")
            onFailed("NO_ACTIVITY")
            return
        }

        ensureSdkInitializedIfAllowed(plan, config, consentCanRequestAds)
        val cached = rewardedAd
        if (cached != null) {
            rewardedAd = null
            presentRewardedAd(activity, cached, onEarned, onFailed)
            return
        }

        _diagnostics.value = _diagnostics.value.copy(isRewardedLoading = true)
        try {
            RewardedAd.load(
                appContext,
                units.rewardedUnitId,
                AdRequest.Builder().build(),
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        _diagnostics.value = _diagnostics.value.copy(isRewardedLoading = false)
                        presentRewardedAd(activity, ad, onEarned, onFailed)
                    }
                    override fun onAdFailedToLoad(error: LoadAdError) {
                        _diagnostics.value = _diagnostics.value.copy(isRewardedLoading = false)
                        recordRewardedFailure("LOAD_${error.code}")
                        onFailed("LOAD_${error.code}")
                    }
                }
            )
        } catch (e: Throwable) {
            _diagnostics.value = _diagnostics.value.copy(isRewardedLoading = false)
            recordRewardedFailure(e.message ?: "EXCEPTION")
            onFailed(e.message ?: "EXCEPTION")
        }
    }

    fun recordFailOpenUsed(reason: String) {
        _diagnostics.value = _diagnostics.value.copy(lastFailOpenReason = reason)
    }

    fun resetRewardedFailures() {
        _diagnostics.value = _diagnostics.value.copy(
            consecutiveRewardedFailures = 0,
            firstRewardedFailureAtMs = null,
            lastFailOpenReason = null
        )
    }

    private fun presentRewardedAd(
        activity: Activity,
        ad: RewardedAd,
        onEarned: () -> Unit,
        onFailed: (String) -> Unit
    ) {
        var rewarded = false
        try {
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    if (!rewarded) {
                        onFailed("DISMISSED_BEFORE_REWARD")
                    }
                }
                override fun onAdFailedToShowFullScreenContent(error: AdError) {
                    recordRewardedFailure("SHOW_${error.code}")
                    onFailed("SHOW_${error.code}")
                }
            }
            ad.show(activity) {
                rewarded = true
                recordRewardedSuccess()
                onEarned()
            }
        } catch (e: Throwable) {
            recordRewardedFailure(e.message ?: "SHOW_EXCEPTION")
            onFailed(e.message ?: "SHOW_EXCEPTION")
        }
    }

    private fun recordRewardedFailure(note: String) {
        val nowMs = timeProvider.nowMs()
        val prev = _diagnostics.value
        _diagnostics.value = prev.copy(
            consecutiveRewardedFailures = prev.consecutiveRewardedFailures + 1,
            firstRewardedFailureAtMs = prev.firstRewardedFailureAtMs ?: nowMs,
            lastAdErrorNote = note
        )
    }

    private fun recordRewardedSuccess() {
        _diagnostics.value = _diagnostics.value.copy(
            consecutiveRewardedFailures = 0,
            firstRewardedFailureAtMs = null,
            lastAdErrorNote = null,
            lastFailOpenReason = null
        )
    }

    private fun loadAppOpen(unitId: String) {
        if (isLoadingAppOpen || unitId.isBlank()) return
        isLoadingAppOpen = true
        try {
            AppOpenAd.load(
                appContext,
                unitId,
                AdRequest.Builder().build(),
                object : AppOpenAd.AppOpenAdLoadCallback() {
                    override fun onAdLoaded(ad: AppOpenAd) {
                        isLoadingAppOpen = false
                        appOpenAd = ad
                        _diagnostics.value = _diagnostics.value.copy(isAppOpenReady = true)
                    }
                    override fun onAdFailedToLoad(error: LoadAdError) {
                        isLoadingAppOpen = false
                        _diagnostics.value = _diagnostics.value.copy(
                            isAppOpenReady = false,
                            lastAdErrorNote = "AppOpenLoad: ${error.code}"
                        )
                    }
                }
            )
        } catch (_: Throwable) {
            isLoadingAppOpen = false
        }
    }

    private fun loadInterstitial(unitId: String) {
        if (isLoadingInterstitial || unitId.isBlank()) return
        isLoadingInterstitial = true
        try {
            InterstitialAd.load(
                appContext,
                unitId,
                AdRequest.Builder().build(),
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        isLoadingInterstitial = false
                        interstitialAd = ad
                        _diagnostics.value = _diagnostics.value.copy(isInterstitialReady = true)
                    }
                    override fun onAdFailedToLoad(error: LoadAdError) {
                        isLoadingInterstitial = false
                        _diagnostics.value = _diagnostics.value.copy(
                            isInterstitialReady = false,
                            lastAdErrorNote = "InterstitialLoad: ${error.code}"
                        )
                    }
                }
            )
        } catch (_: Throwable) {
            isLoadingInterstitial = false
        }
    }
}
