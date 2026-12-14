package com.example.ads

import com.example.BuildConfig

data class AdFormatUnits(
    val appId: String,
    val bannerUnitId: String,
    val interstitialUnitId: String,
    val appOpenUnitId: String,
    val rewardedUnitId: String
) {
    val isAppIdConfigured: Boolean get() = appId.isNotBlank()
    val isBannerEnabled: Boolean get() = isAppIdConfigured && bannerUnitId.isNotBlank()
    val isInterstitialEnabled: Boolean get() = isAppIdConfigured && interstitialUnitId.isNotBlank()
    val isAppOpenEnabled: Boolean get() = isAppIdConfigured && appOpenUnitId.isNotBlank()
    val isRewardedEnabled: Boolean get() = isAppIdConfigured && rewardedUnitId.isNotBlank()
}

/**
 * Resolves AdMob IDs strictly without hardcoding production IDs:
 * - Debug builds use Google Mobile Ads official test IDs.
 * - Release builds read from BuildConfig fields injected from secrets/env; blank = format disabled.
 */
object TransportAdsConfig {
    const val GOOGLE_TEST_APP_ID = "ca-app-pub-3940256099942544~3347511713"
    const val GOOGLE_TEST_BANNER_ID = "ca-app-pub-3940256099942544/6300978111"
    const val GOOGLE_TEST_INTERSTITIAL_ID = "ca-app-pub-3940256099942544/1033173712"
    const val GOOGLE_TEST_APP_OPEN_ID = "ca-app-pub-3940256099942544/9257395921"
    const val GOOGLE_TEST_REWARDED_ID = "ca-app-pub-3940256099942544/5224354917"

    fun current(): AdFormatUnits = fromValues(
        isDebug = BuildConfig.DEBUG,
        releaseAppId = BuildConfig.ADMOB_APP_ID_TRANSPORT,
        releaseBannerId = BuildConfig.ADMOB_BANNER_TRANSPORT,
        releaseInterstitialId = BuildConfig.ADMOB_INTERSTITIAL_TRANSPORT,
        releaseAppOpenId = BuildConfig.ADMOB_APPOPEN_TRANSPORT,
        releaseRewardedId = BuildConfig.ADMOB_REWARDED_TRANSPORT
    )

    fun fromValues(
        isDebug: Boolean,
        releaseAppId: String,
        releaseBannerId: String,
        releaseInterstitialId: String,
        releaseAppOpenId: String,
        releaseRewardedId: String
    ): AdFormatUnits {
        return if (isDebug) {
            AdFormatUnits(
                appId = releaseAppId.trim().ifBlank { GOOGLE_TEST_APP_ID },
                bannerUnitId = GOOGLE_TEST_BANNER_ID,
                interstitialUnitId = GOOGLE_TEST_INTERSTITIAL_ID,
                appOpenUnitId = GOOGLE_TEST_APP_OPEN_ID,
                rewardedUnitId = GOOGLE_TEST_REWARDED_ID
            )
        } else {
            AdFormatUnits(
                appId = releaseAppId.trim(),
                bannerUnitId = releaseBannerId.trim(),
                interstitialUnitId = releaseInterstitialId.trim(),
                appOpenUnitId = releaseAppOpenId.trim(),
                rewardedUnitId = releaseRewardedId.trim()
            )
        }
    }
}
