package com.example.ui.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalMotionPolicy

/**
 * Canonical design tokens for the School Transport driver app.
 * Keep every screen, card, dialog, and running-trip control aligned to these tokens.
 */
object DesignSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 48.dp
    val screenMargin = 16.dp
}

object DesignRadius {
    val card = 16.dp
    val button = 14.dp
    val chip = 999.dp
    val dialog = 28.dp
    val sheet = 28.dp
    val floatingActionBar = 20.dp
}

object DesignElevation {
    val level0 = 0.dp
    val level1 = 1.dp
    val level3 = 3.dp
    val level6 = 6.dp
}

object DesignTouch {
    val minTarget = 48.dp
    val runningTripButtonHeight = 72.dp
    val runningTripButtonSpacing = 16.dp
    val maxContentWidth = 600.dp
}

object DesignMotion {
    const val MICRO_MS = 120
    const val STANDARD_MS = 250
    const val SCREEN_TRANSITION_MS = 300
    val screenSlideOffset = 24.dp
    const val SUCCESS_CHECK_MS = 400
    const val SHIMMER_MS = 1200
    const val PRESS_SCALE = 0.97f
    const val FEEDBACK_AUTO_DISMISS_MS = 3000L
    const val UNDO_AUTO_DISMISS_MS = 5000L
}

@Composable
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    enabled: Boolean = true
): Modifier {
    val motion = LocalMotionPolicy.current
    val isPressed by interactionSource.collectIsPressedAsState()
    val targetScale = if (enabled && isPressed && !motion.reduceMotion) {
        DesignMotion.PRESS_SCALE
    } else {
        1f
    }
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = DesignMotion.MICRO_MS),
        label = "press_scale"
    )
    return if (motion.reduceMotion) this else this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
