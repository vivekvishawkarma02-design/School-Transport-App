package com.example.ui.theme

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.AppThemeMode
import com.example.ui.design.TransportUiPattern
import com.example.ui.design.UiPreferencesStore

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer
)

private val TransportShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Immutable
data class TransportExtendedColors(
    val success: Color = SuccessLight,
    val onSuccess: Color = OnSuccessLight,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color = WarningLight,
    val onWarning: Color = OnWarningLight,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color = InfoLight,
    val onInfo: Color = OnInfoLight,
    val infoContainer: Color = InfoContainerLight,
    val onInfoContainer: Color = OnInfoContainerLight,
    val cardSurface: Color,
    val cardBorder: Color,
    val floatingBarSurface: Color,
    val floatingBarBorder: Color,
    val useLiquidGlass: Boolean,
    val isDark: Boolean = false
)

@Immutable
data class TransportMotionPolicy(
    val reduceMotion: Boolean = false,
    val isLowRamDevice: Boolean = false
) {
    val allowShimmer: Boolean get() = !reduceMotion && !isLowRamDevice
    val allowStagger: Boolean get() = !reduceMotion && !isLowRamDevice
}

val LocalTransportColors = staticCompositionLocalOf {
    TransportExtendedColors(
        success = SuccessLight,
        onSuccess = OnSuccessLight,
        successContainer = SuccessContainerLight,
        onSuccessContainer = OnSuccessContainerLight,
        warning = WarningLight,
        onWarning = OnWarningLight,
        warningContainer = WarningContainerLight,
        onWarningContainer = OnWarningContainerLight,
        info = InfoLight,
        onInfo = OnInfoLight,
        infoContainer = InfoContainerLight,
        onInfoContainer = OnInfoContainerLight,
        cardSurface = SolidSurfaceLight,
        cardBorder = SolidBorderLight,
        floatingBarSurface = SolidSurfaceLight,
        floatingBarBorder = SolidBorderLight,
        useLiquidGlass = false,
        isDark = false
    )
}

val LocalMotionPolicy = staticCompositionLocalOf { TransportMotionPolicy() }
val LocalTransportUiPattern = staticCompositionLocalOf { TransportUiPattern.AURORA_GLASS }

fun isLiquidGlassSupported(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    return am?.isLowRamDevice != true
}

fun readMotionPolicy(context: Context): TransportMotionPolicy {
    val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val isLowRam = am?.isLowRamDevice == true
    val animatorScale = runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
    }.getOrDefault(1f)
    return TransportMotionPolicy(
        reduceMotion = animatorScale == 0f,
        isLowRamDevice = isLowRam
    )
}

@Composable
fun SchoolTransportTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    isHindi: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val uiPattern by UiPreferencesStore.rememberUiPattern(context)
    val useGlass = remember(context, uiPattern) {
        isLiquidGlassSupported(context) && uiPattern != TransportUiPattern.CLEAN_PAPER
    }
    val motionPolicy = remember(context) { readMotionPolicy(context) }
    val typography = remember(isHindi) { transportTypography(isHindi) }
    val resolvedShapes = remember(uiPattern) {
        when (uiPattern) {
            TransportUiPattern.AURORA_GLASS -> TransportShapes
            TransportUiPattern.CLEAN_PAPER -> Shapes(
                small = RoundedCornerShape(6.dp),
                medium = RoundedCornerShape(10.dp),
                large = RoundedCornerShape(12.dp),
                extraLarge = RoundedCornerShape(16.dp)
            )
            TransportUiPattern.ROYAL_CAMPUS -> Shapes(
                small = RoundedCornerShape(10.dp),
                medium = RoundedCornerShape(12.dp),
                large = RoundedCornerShape(16.dp),
                extraLarge = RoundedCornerShape(22.dp)
            )
        }
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extended = remember(darkTheme, useGlass, uiPattern) {
        val patternBorderDark = when (uiPattern) {
            TransportUiPattern.ROYAL_CAMPUS -> Color(0xFFD9B25F)
            TransportUiPattern.CLEAN_PAPER -> Color(0xFF475569)
            TransportUiPattern.AURORA_GLASS -> if (useGlass) GlassBorderDark else SolidBorderDark
        }
        val patternBorderLight = when (uiPattern) {
            TransportUiPattern.ROYAL_CAMPUS -> Color(0xFFB48228)
            TransportUiPattern.CLEAN_PAPER -> Color(0xFF94A3B8)
            TransportUiPattern.AURORA_GLASS -> if (useGlass) GlassBorderLight else SolidBorderLight
        }
        val cardSurfaceResolved = when (uiPattern) {
            TransportUiPattern.CLEAN_PAPER -> if (darkTheme) Color(0xFF0F172A) else Color(0xFFFFFFFF)
            TransportUiPattern.ROYAL_CAMPUS -> if (darkTheme) Color(0xFF141D33) else Color(0xFFFFFCF3)
            TransportUiPattern.AURORA_GLASS -> if (darkTheme) {
                if (useGlass) GlassSurfaceDark else SolidSurfaceDark
            } else {
                if (useGlass) GlassSurfaceLight else SolidSurfaceLight
            }
        }
        if (darkTheme) {
            TransportExtendedColors(
                success = SuccessDark,
                onSuccess = OnSuccessDark,
                successContainer = SuccessContainerDark,
                onSuccessContainer = OnSuccessContainerDark,
                warning = WarningDark,
                onWarning = OnWarningDark,
                warningContainer = WarningContainerDark,
                onWarningContainer = OnWarningContainerDark,
                info = InfoDark,
                onInfo = OnInfoDark,
                infoContainer = InfoContainerDark,
                onInfoContainer = OnInfoContainerDark,
                cardSurface = cardSurfaceResolved,
                cardBorder = patternBorderDark,
                floatingBarSurface = cardSurfaceResolved,
                floatingBarBorder = patternBorderDark,
                useLiquidGlass = useGlass,
                isDark = true
            )
        } else {
            TransportExtendedColors(
                success = SuccessLight,
                onSuccess = OnSuccessLight,
                successContainer = SuccessContainerLight,
                onSuccessContainer = OnSuccessContainerLight,
                warning = WarningLight,
                onWarning = OnWarningLight,
                warningContainer = WarningContainerLight,
                onWarningContainer = OnWarningContainerLight,
                info = InfoLight,
                onInfo = OnInfoLight,
                infoContainer = InfoContainerLight,
                onInfoContainer = OnInfoContainerLight,
                cardSurface = cardSurfaceResolved,
                cardBorder = patternBorderLight,
                floatingBarSurface = cardSurfaceResolved,
                floatingBarBorder = patternBorderLight,
                useLiquidGlass = useGlass,
                isDark = false
            )
        }
    }

    CompositionLocalProvider(
        LocalTransportColors provides extended,
        LocalMotionPolicy provides motionPolicy,
        LocalTransportUiPattern provides uiPattern
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = resolvedShapes,
            content = content
        )
    }
}
