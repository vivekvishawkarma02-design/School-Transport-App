package com.example.ui.theme

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.AppThemeMode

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
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Immutable
data class TransportExtendedColors(
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val cardSurface: Color,
    val cardBorder: Color,
    val floatingBarSurface: Color,
    val floatingBarBorder: Color,
    val useLiquidGlass: Boolean
)

val LocalTransportColors = staticCompositionLocalOf {
    TransportExtendedColors(
        successContainer = SuccessContainerLight,
        onSuccessContainer = OnSuccessContainerLight,
        warningContainer = WarningContainerLight,
        onWarningContainer = OnWarningContainerLight,
        cardSurface = SolidSurfaceLight,
        cardBorder = SolidBorderLight,
        floatingBarSurface = SolidSurfaceLight,
        floatingBarBorder = SolidBorderLight,
        useLiquidGlass = false
    )
}

fun isLiquidGlassSupported(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    return am?.isLowRamDevice != true
}

@Composable
fun SchoolTransportTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val useGlass = remember(context) { isLiquidGlassSupported(context) }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extended = remember(darkTheme, useGlass) {
        if (darkTheme) {
            TransportExtendedColors(
                successContainer = SuccessContainerDark,
                onSuccessContainer = OnSuccessContainerDark,
                warningContainer = WarningContainerDark,
                onWarningContainer = OnWarningContainerDark,
                cardSurface = if (useGlass) GlassSurfaceDark else SolidSurfaceDark,
                cardBorder = if (useGlass) GlassBorderDark else SolidBorderDark,
                floatingBarSurface = if (useGlass) GlassSurfaceDark else SolidSurfaceDark,
                floatingBarBorder = if (useGlass) GlassBorderDark else SolidBorderDark,
                useLiquidGlass = useGlass
            )
        } else {
            TransportExtendedColors(
                successContainer = SuccessContainerLight,
                onSuccessContainer = OnSuccessContainerLight,
                warningContainer = WarningContainerLight,
                onWarningContainer = OnWarningContainerLight,
                cardSurface = if (useGlass) GlassSurfaceLight else SolidSurfaceLight,
                cardBorder = if (useGlass) GlassBorderLight else SolidBorderLight,
                floatingBarSurface = if (useGlass) GlassSurfaceLight else SolidSurfaceLight,
                floatingBarBorder = if (useGlass) GlassBorderLight else SolidBorderLight,
                useLiquidGlass = useGlass
            )
        }
    }

    CompositionLocalProvider(LocalTransportColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = TransportShapes,
            content = content
        )
    }
}
