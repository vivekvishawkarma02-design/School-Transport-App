package com.example.ads

import android.app.Activity
import android.content.Context
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ConsentUiState(
    val canRequestAds: Boolean = false,
    val isPrivacyOptionsRequired: Boolean = false,
    val statusLabel: String = "NOT_REQUESTED",
    val lastError: String? = null
)

/**
 * Wraps Google User Messaging Platform (UMP) SDK safely.
 * No crash when Play Services / UMP is unavailable (e.g., Robolectric JVM tests)
 * or when ADMOB_APPLICATION_ID is empty.
 */
class ConsentManager(private val appContext: Context) {

    private val _state = MutableStateFlow(ConsentUiState())
    val state: StateFlow<ConsentUiState> = _state.asStateFlow()

    @Volatile
    private var requestedThisLaunch = false

    fun refreshCachedState(isDemoMode: Boolean) {
        if (isDemoMode) {
            _state.value = ConsentUiState(
                canRequestAds = true,
                isPrivacyOptionsRequired = false,
                statusLabel = "DEMO_CONSENT_OK",
                lastError = null
            )
            return
        }
        try {
            val consentInfo = UserMessagingPlatform.getConsentInformation(appContext)
            _state.value = snapshotFromInfo(consentInfo, null)
        } catch (e: Throwable) {
            _state.value = ConsentUiState(
                canRequestAds = false,
                isPrivacyOptionsRequired = false,
                statusLabel = "UNAVAILABLE",
                lastError = e.message
            )
        }
    }

    fun requestConsentIfNeeded(
        activity: Activity,
        isDemoMode: Boolean,
        onConsentReady: (Boolean) -> Unit = {}
    ) {
        if (isDemoMode) {
            val demoState = ConsentUiState(
                canRequestAds = true,
                isPrivacyOptionsRequired = false,
                statusLabel = "DEMO_CONSENT_OK"
            )
            _state.value = demoState
            onConsentReady(true)
            return
        }
        if (requestedThisLaunch && _state.value.canRequestAds) {
            onConsentReady(true)
            return
        }
        requestedThisLaunch = true
        try {
            val consentInfo = UserMessagingPlatform.getConsentInformation(activity)
            val params = ConsentRequestParameters.Builder()
                .setTagForUnderAgeOfConsent(false)
                .build()
            consentInfo.requestConsentInfoUpdate(
                activity,
                params,
                {
                    try {
                        UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                            val updated = snapshotFromInfo(consentInfo, formError?.message)
                            _state.value = updated
                            onConsentReady(updated.canRequestAds)
                        }
                    } catch (e: Throwable) {
                        val updated = snapshotFromInfo(consentInfo, e.message)
                        _state.value = updated
                        onConsentReady(updated.canRequestAds)
                    }
                },
                { requestError ->
                    val updated = snapshotFromInfo(consentInfo, requestError.message)
                    _state.value = updated
                    onConsentReady(updated.canRequestAds)
                }
            )
        } catch (e: Throwable) {
            _state.value = ConsentUiState(
                canRequestAds = false,
                isPrivacyOptionsRequired = false,
                statusLabel = "UMP_ERROR",
                lastError = e.message
            )
            onConsentReady(false)
        }
    }

    fun showPrivacyOptionsForm(activity: Activity, onDismissed: (String?) -> Unit = {}) {
        try {
            UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
                try {
                    val consentInfo = UserMessagingPlatform.getConsentInformation(activity)
                    _state.value = snapshotFromInfo(consentInfo, formError?.message)
                } catch (_: Throwable) {
                    // Ignore UMP refresh error after privacy options form closes
                }
                onDismissed(formError?.message)
            }
        } catch (e: Throwable) {
            onDismissed(e.message)
        }
    }

    private fun snapshotFromInfo(info: ConsentInformation, errorMsg: String?): ConsentUiState {
        val statusName = when (info.consentStatus) {
            ConsentInformation.ConsentStatus.OBTAINED -> "OBTAINED"
            ConsentInformation.ConsentStatus.NOT_REQUIRED -> "NOT_REQUIRED"
            ConsentInformation.ConsentStatus.REQUIRED -> "REQUIRED"
            else -> "UNKNOWN"
        }
        val privacyRequired = info.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        return ConsentUiState(
            canRequestAds = info.canRequestAds(),
            isPrivacyOptionsRequired = privacyRequired,
            statusLabel = statusName,
            lastError = errorMsg
        )
    }
}
