package com.example.data

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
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
    val appCheckEnabled: Boolean = false,
    val appCheckState: AppCheckState = AppCheckState.DISABLED_BY_FLAG,
    val remoteConfigStatus: RemoteConfigFetchStatus = RemoteConfigFetchStatus.DEFAULT_ONLY,
    val privacyPolicyUrl: String = BuildConfig.PRIVACY_POLICY_URL,
    val termsUrl: String = BuildConfig.TERMS_URL,
    val supportEmail: String = BuildConfig.SUPPORT_EMAIL
)

class AppConfigManager(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _configState = MutableStateFlow(
        AppConfigState(
            appCheckState = if (FirebaseRuntime.isFirebaseConfigured(appContext)) {
                AppCheckState.DISABLED_BY_FLAG
            } else {
                AppCheckState.FIREBASE_NOT_CONFIGURED
            },
            remoteConfigStatus = if (FirebaseRuntime.isFirebaseConfigured(appContext)) {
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
        val rc = FirebaseRuntime.remoteConfigOrNull(appContext)
        if (rc == null) {
            _configState.value = _configState.value.copy(
                appCheckState = AppCheckState.FIREBASE_NOT_CONFIGURED,
                remoteConfigStatus = RemoteConfigFetchStatus.FIREBASE_NOT_CONFIGURED
            )
            return
        }

        // Configure Crashlytics non-PII collection
        FirebaseRuntime.crashlyticsOrNull(appContext)?.let { crashlytics ->
            crashlytics.setCrashlyticsCollectionEnabled(!BuildConfig.DEBUG)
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
                    KEY_SUPPORT_EMAIL to BuildConfig.SUPPORT_EMAIL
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
                Log.w(TAG, "Remote Config fetch failed, keeping safe defaults: ${e.message}")
                _configState.value = _configState.value.copy(
                    remoteConfigStatus = RemoteConfigFetchStatus.FETCH_FAILED
                )
            }
        }
    }

    private fun applyRemoteConfigValues(
        rc: com.google.firebase.remoteconfig.FirebaseRemoteConfig,
        status: RemoteConfigFetchStatus
    ) {
        val useFirestore = rc.getBoolean(KEY_USE_FIRESTORE)
        val appCheckFlag = rc.getBoolean(KEY_APP_CHECK_ENABLED)
        val privacyUrl = rc.getString(KEY_PRIVACY_POLICY_URL).trim().ifEmpty { BuildConfig.PRIVACY_POLICY_URL }
        val termsUrl = rc.getString(KEY_TERMS_URL).trim().ifEmpty { BuildConfig.TERMS_URL }
        val supportEmail = rc.getString(KEY_SUPPORT_EMAIL).trim().ifEmpty { BuildConfig.SUPPORT_EMAIL }

        val appCheckState = if (appCheckFlag) {
            installAppCheckIfNeeded()
        } else {
            AppCheckState.DISABLED_BY_FLAG
        }

        FirebaseRuntime.crashlyticsOrNull(appContext)?.let { crashlytics ->
            crashlytics.setCustomKey("use_firestore_data_source", useFirestore)
            crashlytics.setCustomKey("app_check_enabled", appCheckFlag)
        }

        _configState.value = AppConfigState(
            useFirestoreDataSource = useFirestore,
            appCheckEnabled = appCheckFlag,
            appCheckState = appCheckState,
            remoteConfigStatus = status,
            privacyPolicyUrl = privacyUrl,
            termsUrl = termsUrl,
            supportEmail = supportEmail
        )
    }

    @Synchronized
    private fun installAppCheckIfNeeded(): AppCheckState {
        if (!FirebaseRuntime.isFirebaseConfigured(appContext)) {
            return AppCheckState.FIREBASE_NOT_CONFIGURED
        }
        return try {
            if (!appCheckInstalled) {
                val appCheck = FirebaseAppCheck.getInstance()
                val factory = if (BuildConfig.DEBUG) {
                    DebugAppCheckProviderFactory.getInstance()
                } else {
                    PlayIntegrityAppCheckProviderFactory.getInstance()
                }
                appCheck.installAppCheckProviderFactory(factory)
                appCheckInstalled = true
            }
            if (BuildConfig.DEBUG) AppCheckState.ENABLED_DEBUG else AppCheckState.ENABLED_PLAY_INTEGRITY
        } catch (e: Exception) {
            Log.w(TAG, "App Check installation failed: ${e.message}")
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
    }
}
