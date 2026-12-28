package com.example.data

import android.content.Context
import com.example.BuildConfig
import com.example.ui.design.UiPreferencesStore
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

enum class AppCheckState {
    DISABLED_BY_FLAG,
    ENABLED_PLAY_INTEGRITY,
    ENABLED_DEBUG,
    FIREBASE_NOT_CONFIGURED,
    INIT_ERROR
}

enum class RemoteConfigFetchStatus {
    DEFAULT_ONLY,
    FETCHING,
    ACTIVATED,
    FETCH_FAILED,
    FIREBASE_NOT_CONFIGURED
}

data class AppConfigState(
    val useFirestoreDataSource: Boolean = BuildConfig.USE_FIRESTORE_DATA_SOURCE,
    val isSetupIncomplete: Boolean = false,
    val appCheckEnabled: Boolean = false,
    val appCheckState: AppCheckState = AppCheckState.DISABLED_BY_FLAG,
    val remoteConfigStatus: RemoteConfigFetchStatus = RemoteConfigFetchStatus.DEFAULT_ONLY,
    val privacyPolicyUrl: String = BuildConfig.PRIVACY_POLICY_URL,
    val termsUrl: String = BuildConfig.TERMS_URL,
    val supportEmail: String = BuildConfig.SUPPORT_EMAIL,
    val locationNoticeUrl: String = BuildConfig.LOCATION_NOTICE_URL,
    val pingNearSeconds: Int = DEFAULT_PING_NEAR_SECONDS,
    val pingFarSeconds: Int = DEFAULT_PING_FAR_SECONDS,
    val nearRadiusM: Int = DEFAULT_NEAR_RADIUS_M,
    val tripMaxMinutes: Int = DEFAULT_TRIP_MAX_MINUTES,
    val joinRequestedRoleRaw: String = DEFAULT_JOIN_REQUESTED_ROLE,
    val joinRoleModeRaw: String = DEFAULT_JOIN_ROLE_MODE,
    val writeExpireAtTimestamp: Boolean = DEFAULT_WRITE_EXPIRE_AT_TIMESTAMP,
    val planGatingEnabled: Boolean = DEFAULT_PLAN_GATING_ENABLED,
    val adsEnabledTransport: Boolean = DEFAULT_ADS_ENABLED_TRANSPORT,
    val transportBannerRefreshSec: Int = DEFAULT_BANNER_REFRESH_SEC,
    val transportStartupIntervalMin: Int = DEFAULT_STARTUP_INTERVAL_MIN,
    val transportInterstitialMinGapMin: Int = DEFAULT_INTERSTITIAL_MIN_GAP_MIN,
    val freeTripAdCreditsRequired: Int = DEFAULT_FREE_TRIP_AD_CREDITS_REQUIRED,
    val rewardedGateFailOpen: Boolean = DEFAULT_REWARDED_GATE_FAIL_OPEN,
    val busContractV11Enabled: Boolean = DEFAULT_BUS_CONTRACT_V11_ENABLED
) {
    val effectiveJoinRequestedRole: String
        get() = com.example.domain.OrgJoinPayloadBuilder.resolveRequestedRole(joinRequestedRoleRaw)

    val effectiveJoinRoleMode: String
        get() = com.example.domain.OrgJoinPayloadBuilder.resolveJoinRoleMode(joinRoleModeRaw)

    companion object {
        const val DEFAULT_PING_NEAR_SECONDS = 60
        const val MIN_PING_NEAR_SECONDS = 20
        const val MAX_PING_NEAR_SECONDS = 300

        const val DEFAULT_PING_FAR_SECONDS = 120
        const val MIN_PING_FAR_SECONDS = 60
        const val MAX_PING_FAR_SECONDS = 600

        const val DEFAULT_NEAR_RADIUS_M = 1000
        const val MIN_NEAR_RADIUS_M = 200
        const val MAX_NEAR_RADIUS_M = 3000

        const val DEFAULT_TRIP_MAX_MINUTES = 240
        const val MIN_TRIP_MAX_MINUTES = 30
        const val MAX_TRIP_MAX_MINUTES = 720

        const val DEFAULT_JOIN_REQUESTED_ROLE = "OTHER"
        const val DEFAULT_JOIN_ROLE_MODE = "single"
        const val DEFAULT_WRITE_EXPIRE_AT_TIMESTAMP = false

        const val DEFAULT_PLAN_GATING_ENABLED = false
        const val DEFAULT_ADS_ENABLED_TRANSPORT = true
        const val DEFAULT_BANNER_REFRESH_SEC = 60
        const val MIN_BANNER_REFRESH_SEC = 30
        const val MAX_BANNER_REFRESH_SEC = 300
        const val DEFAULT_STARTUP_INTERVAL_MIN = 30
        const val MIN_STARTUP_INTERVAL_MIN = 10
        const val MAX_STARTUP_INTERVAL_MIN = 240
        const val DEFAULT_INTERSTITIAL_MIN_GAP_MIN = 5
        const val MIN_INTERSTITIAL_MIN_GAP_MIN = 1
        const val MAX_INTERSTITIAL_MIN_GAP_MIN = 60
        const val DEFAULT_FREE_TRIP_AD_CREDITS_REQUIRED = 4
        const val MIN_FREE_TRIP_AD_CREDITS_REQUIRED = 0
        const val MAX_FREE_TRIP_AD_CREDITS_REQUIRED = 6
        const val DEFAULT_REWARDED_GATE_FAIL_OPEN = true
        const val DEFAULT_BUS_CONTRACT_V11_ENABLED = false

        fun clampPingNearSeconds(raw: Long): Int =
            raw.coerceIn(MIN_PING_NEAR_SECONDS.toLong(), MAX_PING_NEAR_SECONDS.toLong()).toInt()

        fun clampPingFarSeconds(raw: Long): Int =
            raw.coerceIn(MIN_PING_FAR_SECONDS.toLong(), MAX_PING_FAR_SECONDS.toLong()).toInt()

        fun clampNearRadiusM(raw: Long): Int =
            raw.coerceIn(MIN_NEAR_RADIUS_M.toLong(), MAX_NEAR_RADIUS_M.toLong()).toInt()

        fun clampTripMaxMinutes(raw: Long): Int =
            raw.coerceIn(MIN_TRIP_MAX_MINUTES.toLong(), MAX_TRIP_MAX_MINUTES.toLong()).toInt()

        fun parseWriteExpireAtFlag(raw: Any?): Boolean = when (raw) {
            is Boolean -> raw
            is String -> raw.trim().equals("true", ignoreCase = true)
            else -> false
        }

        fun parsePlanGatingEnabled(raw: Any?): Boolean = when (raw) {
            is Boolean -> raw
            is String -> raw.trim().equals("true", ignoreCase = true)
            else -> false
        }

        fun parseBusContractV11Enabled(raw: Any?): Boolean = when (raw) {
            is Boolean -> raw
            is String -> raw.trim().equals("true", ignoreCase = true)
            else -> false
        }

        fun parseAdsEnabledTransport(raw: Any?): Boolean = when (raw) {
            is Boolean -> raw
            is String -> {
                val t = raw.trim()
                when {
                    t.isEmpty() -> DEFAULT_ADS_ENABLED_TRANSPORT
                    t.equals("true", ignoreCase = true) -> true
                    t.equals("false", ignoreCase = true) -> false
                    else -> false
                }
            }
            null -> DEFAULT_ADS_ENABLED_TRANSPORT
            else -> false
        }

        fun parseRewardedGateFailOpen(raw: Any?): Boolean = when (raw) {
            is Boolean -> raw
            is String -> {
                val t = raw.trim()
                when {
                    t.isEmpty() -> DEFAULT_REWARDED_GATE_FAIL_OPEN
                    t.equals("true", ignoreCase = true) -> true
                    t.equals("false", ignoreCase = true) -> false
                    else -> DEFAULT_REWARDED_GATE_FAIL_OPEN
                }
            }
            null -> DEFAULT_REWARDED_GATE_FAIL_OPEN
            else -> DEFAULT_REWARDED_GATE_FAIL_OPEN
        }

        fun clampBannerRefreshSec(raw: Any?): Int = parseLongOrNull(raw)
            ?.coerceIn(MIN_BANNER_REFRESH_SEC.toLong(), MAX_BANNER_REFRESH_SEC.toLong())
            ?.toInt()
            ?: DEFAULT_BANNER_REFRESH_SEC

        fun clampStartupIntervalMin(raw: Any?): Int = parseLongOrNull(raw)
            ?.coerceIn(MIN_STARTUP_INTERVAL_MIN.toLong(), MAX_STARTUP_INTERVAL_MIN.toLong())
            ?.toInt()
            ?: DEFAULT_STARTUP_INTERVAL_MIN

        fun clampInterstitialMinGapMin(raw: Any?): Int = parseLongOrNull(raw)
            ?.coerceIn(MIN_INTERSTITIAL_MIN_GAP_MIN.toLong(), MAX_INTERSTITIAL_MIN_GAP_MIN.toLong())
            ?.toInt()
            ?: DEFAULT_INTERSTITIAL_MIN_GAP_MIN

        fun clampFreeTripCreditsRequired(raw: Any?): Int = parseLongOrNull(raw)
            ?.coerceIn(MIN_FREE_TRIP_AD_CREDITS_REQUIRED.toLong(), MAX_FREE_TRIP_AD_CREDITS_REQUIRED.toLong())
            ?.toInt()
            ?: DEFAULT_FREE_TRIP_AD_CREDITS_REQUIRED

        private fun parseLongOrNull(raw: Any?): Long? = when (raw) {
            is Number -> {
                val d = raw.toDouble()
                if (d.isFinite()) d.toLong() else null
            }
            is String -> raw.trim().toLongOrNull()
            else -> null
        }

        fun normalizeJoinRoleMode(raw: String?): String =
            com.example.domain.OrgJoinPayloadBuilder.resolveJoinRoleMode(raw)
    }
}

class AppConfigManager(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val initialFirebaseConfigured = FirebaseRuntime.isFirebaseConfigured(appContext)
    private val initialDecision = DataSourcePolicy.resolve(
        buildConfigDefault = BuildConfig.USE_FIRESTORE_DATA_SOURCE,
        isFirebaseConfigured = initialFirebaseConfigured,
        remoteValue = null,
        remoteSource = RemoteFlagSource.NONE
    )

    private val _configState = MutableStateFlow(
        AppConfigState(
            useFirestoreDataSource = initialDecision != DataSourceDecision.UseDemo,
            isSetupIncomplete = initialDecision == DataSourceDecision.SetupIncomplete,
            appCheckState = if (initialFirebaseConfigured) {
                AppCheckState.DISABLED_BY_FLAG
            } else {
                AppCheckState.FIREBASE_NOT_CONFIGURED
            },
            remoteConfigStatus = if (initialFirebaseConfigured) {
                RemoteConfigFetchStatus.DEFAULT_ONLY
            } else {
                RemoteConfigFetchStatus.FIREBASE_NOT_CONFIGURED
            }
        )
    )
    val configState: StateFlow<AppConfigState> = _configState.asStateFlow()

    @Volatile
    private var appCheckInstalled = false

    fun initializeAsync() {
        MaskedErrorDiagnosticsStore.initialize(appContext)
        CrashReporter.initialize(appContext)

        val rc = FirebaseRuntime.remoteConfigOrNull(appContext)
        if (rc == null) {
            val missingDecision = DataSourcePolicy.resolve(
                buildConfigDefault = BuildConfig.USE_FIRESTORE_DATA_SOURCE,
                isFirebaseConfigured = false,
                remoteValue = null,
                remoteSource = RemoteFlagSource.NONE
            )
            _configState.value = _configState.value.copy(
                useFirestoreDataSource = missingDecision != DataSourceDecision.UseDemo,
                isSetupIncomplete = missingDecision == DataSourceDecision.SetupIncomplete,
                appCheckState = AppCheckState.FIREBASE_NOT_CONFIGURED,
                remoteConfigStatus = RemoteConfigFetchStatus.FIREBASE_NOT_CONFIGURED
            )
            return
        }

        val userCrashEnabled = UiPreferencesStore.isCrashlyticsEnabled(appContext)
        // Configure Crashlytics non-PII collection respecting user opt-out
        FirebaseRuntime.crashlyticsOrNull(appContext)?.let { crashlytics ->
            crashlytics.setCrashlyticsCollectionEnabled(userCrashEnabled && !BuildConfig.DEBUG)
            crashlytics.setCustomKey("use_firestore_default", BuildConfig.USE_FIRESTORE_DATA_SOURCE)
        }

        // Non-blocking Remote Config fetch & App Check activation
        scope.launch {
            try {
                val settings = remoteConfigSettings {
                    minimumFetchIntervalInSeconds = if (BuildConfig.DEBUG) 60L else 3600L
                }
                rc.setConfigSettingsAsync(settings).await()
                val defaults = mapOf(
                    KEY_USE_FIRESTORE to BuildConfig.USE_FIRESTORE_DATA_SOURCE,
                    KEY_APP_CHECK_ENABLED to false,
                    KEY_PRIVACY_POLICY_URL to BuildConfig.PRIVACY_POLICY_URL,
                    KEY_TERMS_URL to BuildConfig.TERMS_URL,
                    KEY_SUPPORT_EMAIL to BuildConfig.SUPPORT_EMAIL,
                    KEY_LOCATION_NOTICE_URL to BuildConfig.LOCATION_NOTICE_URL,
                    KEY_PING_NEAR_SECONDS to AppConfigState.DEFAULT_PING_NEAR_SECONDS.toLong(),
                    KEY_PING_FAR_SECONDS to AppConfigState.DEFAULT_PING_FAR_SECONDS.toLong(),
                    KEY_NEAR_RADIUS_M to AppConfigState.DEFAULT_NEAR_RADIUS_M.toLong(),
                    KEY_TRIP_MAX_MINUTES to AppConfigState.DEFAULT_TRIP_MAX_MINUTES.toLong(),
                    KEY_JOIN_REQUESTED_ROLE to AppConfigState.DEFAULT_JOIN_REQUESTED_ROLE,
                    KEY_JOIN_ROLE_MODE to AppConfigState.DEFAULT_JOIN_ROLE_MODE,
                    KEY_WRITE_EXPIRE_AT_TIMESTAMP to AppConfigState.DEFAULT_WRITE_EXPIRE_AT_TIMESTAMP,
                    KEY_PLAN_GATING_ENABLED to AppConfigState.DEFAULT_PLAN_GATING_ENABLED,
                    KEY_ADS_ENABLED_TRANSPORT to AppConfigState.DEFAULT_ADS_ENABLED_TRANSPORT,
                    KEY_TRANSPORT_BANNER_REFRESH_SEC to AppConfigState.DEFAULT_BANNER_REFRESH_SEC.toLong(),
                    KEY_TRANSPORT_STARTUP_INTERVAL_MIN to AppConfigState.DEFAULT_STARTUP_INTERVAL_MIN.toLong(),
                    KEY_TRANSPORT_INTERSTITIAL_MIN_GAP_MIN to AppConfigState.DEFAULT_INTERSTITIAL_MIN_GAP_MIN.toLong(),
                    KEY_FREE_TRIP_AD_CREDITS_REQUIRED to AppConfigState.DEFAULT_FREE_TRIP_AD_CREDITS_REQUIRED.toLong(),
                    KEY_REWARDED_GATE_FAIL_OPEN to AppConfigState.DEFAULT_REWARDED_GATE_FAIL_OPEN,
                    KEY_BUS_CONTRACT_V11_ENABLED to AppConfigState.DEFAULT_BUS_CONTRACT_V11_ENABLED
                )
                rc.setDefaultsAsync(defaults).await()

                // Apply any cached RC values immediately before network fetch
                applyRemoteConfigValues(rc, RemoteConfigFetchStatus.FETCHING)

                val activated = withTimeoutOrNull(8_000L) {
                    rc.fetchAndActivate().await()
                }
                val status = if (activated != null) {
                    RemoteConfigFetchStatus.ACTIVATED
                } else {
                    RemoteConfigFetchStatus.FETCH_FAILED
                }
                applyRemoteConfigValues(rc, status)
            } catch (e: Exception) {
                CrashReporter.recordNonFatal(
                    context = appContext,
                    tag = TAG,
                    errorCode = "REMOTE_CONFIG_FETCH_FAILED",
                    operation = "remote_config",
                    rawPathOrHint = "remote_config",
                    throwable = e
                )
                _configState.value = _configState.value.copy(
                    remoteConfigStatus = RemoteConfigFetchStatus.FETCH_FAILED
                )
            }
        }
    }

    private fun applyRemoteConfigValues(
        rc: FirebaseRemoteConfig,
        status: RemoteConfigFetchStatus
    ) {
        val rcUseFirestore = try {
            rc.getValue(KEY_USE_FIRESTORE)
        } catch (_: Exception) {
            null
        }
        val remoteSource = when (rcUseFirestore?.source) {
            FirebaseRemoteConfig.VALUE_SOURCE_REMOTE -> RemoteFlagSource.REMOTE
            FirebaseRemoteConfig.VALUE_SOURCE_DEFAULT -> RemoteFlagSource.DEFAULT
            FirebaseRemoteConfig.VALUE_SOURCE_STATIC -> RemoteFlagSource.STATIC
            else -> RemoteFlagSource.NONE
        }
        val remoteUseFirestoreValue = if (remoteSource == RemoteFlagSource.REMOTE && rcUseFirestore != null) {
            try {
                rcUseFirestore.asBoolean()
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        val dataSourceDecision = DataSourcePolicy.resolve(
            buildConfigDefault = BuildConfig.USE_FIRESTORE_DATA_SOURCE,
            isFirebaseConfigured = true,
            remoteValue = remoteUseFirestoreValue,
            remoteSource = remoteSource
        )
        val useFirestore = dataSourceDecision != DataSourceDecision.UseDemo
        val appCheckFlag = rc.getBoolean(KEY_APP_CHECK_ENABLED)
        val privacyUrl = rc.getString(KEY_PRIVACY_POLICY_URL).trim().ifEmpty { BuildConfig.PRIVACY_POLICY_URL }
        val termsUrl = rc.getString(KEY_TERMS_URL).trim().ifEmpty { BuildConfig.TERMS_URL }
        val supportEmail = rc.getString(KEY_SUPPORT_EMAIL).trim().ifEmpty { BuildConfig.SUPPORT_EMAIL }
        val locationNoticeUrl = rc.getString(KEY_LOCATION_NOTICE_URL).trim().ifEmpty { BuildConfig.LOCATION_NOTICE_URL }
        val pingNearSeconds = AppConfigState.clampPingNearSeconds(rc.getLong(KEY_PING_NEAR_SECONDS))
        val pingFarSeconds = AppConfigState.clampPingFarSeconds(rc.getLong(KEY_PING_FAR_SECONDS))
        val nearRadiusM = AppConfigState.clampNearRadiusM(rc.getLong(KEY_NEAR_RADIUS_M))
        val tripMaxMinutes = AppConfigState.clampTripMaxMinutes(rc.getLong(KEY_TRIP_MAX_MINUTES))
        val joinRequestedRoleRaw = rc.getString(KEY_JOIN_REQUESTED_ROLE)
            .trim()
            .ifEmpty { AppConfigState.DEFAULT_JOIN_REQUESTED_ROLE }
        val joinRoleModeRaw = AppConfigState.normalizeJoinRoleMode(
            try {
                rc.getString(KEY_JOIN_ROLE_MODE)
            } catch (_: Exception) {
                AppConfigState.DEFAULT_JOIN_ROLE_MODE
            }
        )
        val writeExpireAtTimestamp = try {
            val rawVal = rc.getValue(KEY_WRITE_EXPIRE_AT_TIMESTAMP).asString()
            if (rawVal.isNotBlank()) AppConfigState.parseWriteExpireAtFlag(rawVal) else false
        } catch (_: Exception) {
            false
        }
        val planGatingEnabled = try {
            AppConfigState.parsePlanGatingEnabled(rc.getValue(KEY_PLAN_GATING_ENABLED).asString())
        } catch (_: Exception) {
            AppConfigState.DEFAULT_PLAN_GATING_ENABLED
        }
        val adsEnabledTransport = try {
            AppConfigState.parseAdsEnabledTransport(rc.getValue(KEY_ADS_ENABLED_TRANSPORT).asString())
        } catch (_: Exception) {
            AppConfigState.DEFAULT_ADS_ENABLED_TRANSPORT
        }
        val bannerRefreshSec = try {
            AppConfigState.clampBannerRefreshSec(rc.getValue(KEY_TRANSPORT_BANNER_REFRESH_SEC).asString())
        } catch (_: Exception) {
            AppConfigState.DEFAULT_BANNER_REFRESH_SEC
        }
        val startupIntervalMin = try {
            AppConfigState.clampStartupIntervalMin(rc.getValue(KEY_TRANSPORT_STARTUP_INTERVAL_MIN).asString())
        } catch (_: Exception) {
            AppConfigState.DEFAULT_STARTUP_INTERVAL_MIN
        }
        val interstitialMinGapMin = try {
            AppConfigState.clampInterstitialMinGapMin(rc.getValue(KEY_TRANSPORT_INTERSTITIAL_MIN_GAP_MIN).asString())
        } catch (_: Exception) {
            AppConfigState.DEFAULT_INTERSTITIAL_MIN_GAP_MIN
        }
        val freeTripAdCreditsRequired = try {
            AppConfigState.clampFreeTripCreditsRequired(rc.getValue(KEY_FREE_TRIP_AD_CREDITS_REQUIRED).asString())
        } catch (_: Exception) {
            AppConfigState.DEFAULT_FREE_TRIP_AD_CREDITS_REQUIRED
        }
        val rewardedGateFailOpen = try {
            AppConfigState.parseRewardedGateFailOpen(rc.getValue(KEY_REWARDED_GATE_FAIL_OPEN).asString())
        } catch (_: Exception) {
            AppConfigState.DEFAULT_REWARDED_GATE_FAIL_OPEN
        }
        val busContractV11Enabled = try {
            val rcVal = rc.getValue(KEY_BUS_CONTRACT_V11_ENABLED)
            if (rcVal.source == com.google.firebase.remoteconfig.FirebaseRemoteConfig.VALUE_SOURCE_STATIC) {
                AppConfigState.DEFAULT_BUS_CONTRACT_V11_ENABLED
            } else {
                AppConfigState.parseBusContractV11Enabled(rcVal.asString())
            }
        } catch (_: Exception) {
            AppConfigState.DEFAULT_BUS_CONTRACT_V11_ENABLED
        }

        val appCheckState = if (appCheckFlag) {
            installAppCheckIfNeeded()
        } else {
            AppCheckState.DISABLED_BY_FLAG
        }

        FirebaseRuntime.crashlyticsOrNull(appContext)?.let { crashlytics ->
            crashlytics.setCustomKey("use_firestore_data_source", useFirestore)
            crashlytics.setCustomKey("app_check_enabled", appCheckFlag)
            crashlytics.setCustomKey("ping_near_seconds", pingNearSeconds)
            crashlytics.setCustomKey("ping_far_seconds", pingFarSeconds)
            crashlytics.setCustomKey("trip_max_minutes", tripMaxMinutes)
            crashlytics.setCustomKey("join_requested_role", joinRequestedRoleRaw)
            crashlytics.setCustomKey("join_role_mode", joinRoleModeRaw)
            crashlytics.setCustomKey("write_expire_at_timestamp", writeExpireAtTimestamp)
            crashlytics.setCustomKey("plan_gating_enabled", planGatingEnabled)
            crashlytics.setCustomKey("ads_enabled_transport", adsEnabledTransport)
            crashlytics.setCustomKey("bus_contract_v11_enabled", busContractV11Enabled)
        }

        _configState.value = AppConfigState(
            useFirestoreDataSource = useFirestore,
            isSetupIncomplete = dataSourceDecision == DataSourceDecision.SetupIncomplete,
            appCheckEnabled = appCheckFlag,
            appCheckState = appCheckState,
            remoteConfigStatus = status,
            privacyPolicyUrl = privacyUrl,
            termsUrl = termsUrl,
            supportEmail = supportEmail,
            locationNoticeUrl = locationNoticeUrl,
            pingNearSeconds = pingNearSeconds,
            pingFarSeconds = pingFarSeconds,
            nearRadiusM = nearRadiusM,
            tripMaxMinutes = tripMaxMinutes,
            joinRequestedRoleRaw = joinRequestedRoleRaw,
            joinRoleModeRaw = joinRoleModeRaw,
            writeExpireAtTimestamp = writeExpireAtTimestamp,
            planGatingEnabled = planGatingEnabled,
            adsEnabledTransport = adsEnabledTransport,
            transportBannerRefreshSec = bannerRefreshSec,
            transportStartupIntervalMin = startupIntervalMin,
            transportInterstitialMinGapMin = interstitialMinGapMin,
            freeTripAdCreditsRequired = freeTripAdCreditsRequired,
            rewardedGateFailOpen = rewardedGateFailOpen,
            busContractV11Enabled = busContractV11Enabled
        )
    }

    @Synchronized
    private fun installAppCheckIfNeeded(): AppCheckState {
        if (!FirebaseRuntime.isFirebaseConfigured(appContext)) {
            return AppCheckState.FIREBASE_NOT_CONFIGURED
        }
        return try {
            val choice: AppCheckProviderChoice = AppCheckProviderChoiceProvider
            if (!appCheckInstalled) {
                val appCheck = FirebaseAppCheck.getInstance()
                appCheck.installAppCheckProviderFactory(choice.providerFactory())
                appCheckInstalled = true
            }
            choice.enabledState()
        } catch (e: Exception) {
            CrashReporter.recordNonFatal(
                context = appContext,
                tag = TAG,
                errorCode = "APP_CHECK_INIT_FAILED",
                operation = "app_check",
                rawPathOrHint = "app_check",
                throwable = e
            )
            AppCheckState.INIT_ERROR
        }
    }

    companion object {
        private const val TAG = "AppConfigManager"
        const val KEY_USE_FIRESTORE = "use_firestore_data_source"
        const val KEY_APP_CHECK_ENABLED = "app_check_enabled"
        const val KEY_PRIVACY_POLICY_URL = "privacy_policy_url"
        const val KEY_TERMS_URL = "terms_url"
        const val KEY_SUPPORT_EMAIL = "support_email"
        const val KEY_LOCATION_NOTICE_URL = "location_notice_url"
        const val KEY_PING_NEAR_SECONDS = "ping_near_seconds"
        const val KEY_PING_FAR_SECONDS = "ping_far_seconds"
        const val KEY_NEAR_RADIUS_M = "near_radius_m"
        const val KEY_TRIP_MAX_MINUTES = "trip_max_minutes"
        const val KEY_JOIN_REQUESTED_ROLE = "join_requested_role"
        const val KEY_JOIN_ROLE_MODE = "join_role_mode"
        const val KEY_WRITE_EXPIRE_AT_TIMESTAMP = "write_expire_at_timestamp"
        const val KEY_PLAN_GATING_ENABLED = "plan_gating_enabled"
        const val KEY_ADS_ENABLED_TRANSPORT = "ads_enabled_transport"
        const val KEY_TRANSPORT_BANNER_REFRESH_SEC = "transport_banner_refresh_sec"
        const val KEY_TRANSPORT_STARTUP_INTERVAL_MIN = "transport_startup_interval_min"
        const val KEY_TRANSPORT_INTERSTITIAL_MIN_GAP_MIN = "transport_interstitial_min_gap_min"
        const val KEY_FREE_TRIP_AD_CREDITS_REQUIRED = "free_trip_ad_credits_required"
        const val KEY_REWARDED_GATE_FAIL_OPEN = "rewarded_gate_fail_open"
        const val KEY_BUS_CONTRACT_V11_ENABLED = "bus_contract_v11_enabled"
    }
}
