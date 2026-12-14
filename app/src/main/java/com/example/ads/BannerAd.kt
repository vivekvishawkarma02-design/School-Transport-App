package com.example.ads

import android.content.Context
import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.AppConfigState
import com.example.domain.ResolvedVehiclePlan
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import kotlinx.coroutines.delay

/**
 * Anchored bottom banner slot for eligible FREE / OVER_LIMIT vehicles.
 * Returns zero height (no AdView instantiated) for PAID vehicles, when plan_gating_enabled = false,
 * on protected screens, or while a trip is active.
 */
@Composable
fun TransportBannerSlot(
    resolvedPlan: ResolvedVehiclePlan,
    config: AppConfigState,
    consentCanRequestAds: Boolean,
    surface: AdScreenSurface,
    isTripRunning: Boolean,
    isDemoMode: Boolean,
    units: AdFormatUnits = TransportAdsConfig.current(),
    modifier: Modifier = Modifier
) {
    val visible = TransportAdsPolicy.shouldShowBanner(
        plan = resolvedPlan,
        config = config,
        consentCanRequestAds = consentCanRequestAds,
        units = units,
        surface = surface,
        isTripRunning = isTripRunning
    )
    if (!visible) return

    var refreshEpoch by remember { mutableIntStateOf(0) }
    val refreshSeconds = config.transportBannerRefreshSec.coerceIn(
        AppConfigState.MIN_BANNER_REFRESH_SEC,
        AppConfigState.MAX_BANNER_REFRESH_SEC
    )
    LaunchedEffect(refreshSeconds, visible) {
        while (visible) {
            delay(refreshSeconds * 1000L)
            refreshEpoch++
        }
    }

    val isPreviewOrRobolectric = LocalInspectionMode.current || isDemoMode
    val context = LocalContext.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .semantics { testTag = "transport_banner_slot" },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            if (isPreviewOrRobolectric) {
                DemoBannerPlaceholder(Modifier.fillMaxWidth())
            } else {
                var gmsFailed by remember { mutableStateOf(false) }
                if (gmsFailed) {
                    DemoBannerPlaceholder(Modifier.fillMaxWidth())
                } else {
                    val adViewHolder = remember(units.bannerUnitId) {
                        createSafeAdView(context, units.bannerUnitId)
                    }
                    if (adViewHolder == null) {
                        gmsFailed = true
                        DemoBannerPlaceholder(Modifier.fillMaxWidth())
                    } else {
                        DisposableEffect(adViewHolder) {
                            onDispose {
                                try {
                                    adViewHolder.destroy()
                                } catch (_: Throwable) {
                                }
                            }
                        }
                        LaunchedEffect(refreshEpoch) {
                            try {
                                adViewHolder.loadAd(AdRequest.Builder().build())
                            } catch (_: Throwable) {
                                gmsFailed = true
                            }
                        }
                        AndroidView(
                            modifier = Modifier.fillMaxWidth(),
                            factory = { adViewHolder }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DemoBannerPlaceholder(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .height(56.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.Campaign,
            contentDescription = stringResource(R.string.plan_ad_banner_desc),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.plan_ad_demo_banner_label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun createSafeAdView(context: Context, unitId: String): AdView? = try {
    AdView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        setAdSize(AdSize.BANNER)
        adUnitId = unitId
    }
} catch (_: Throwable) {
    null
}
