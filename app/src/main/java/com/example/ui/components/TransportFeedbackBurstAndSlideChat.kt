package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.TransportFeedbackEffectSpec
import com.example.domain.TransportFeedbackEmotion
import com.example.domain.TransportParticleStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import com.example.ui.i18n.transportUiStr
import com.example.ui.theme.LocalTransportArchSpec
import com.example.ui.theme.transportShapeFor

@Composable
fun TransportFeedbackBurstOverlay(
    effect: TransportFeedbackEffectSpec?,
    isHindi: Boolean,
    reduceMotion: Boolean = false,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = remember(effect?.id) { Animatable(0f) }
    LaunchedEffect(effect?.id) {
        if (effect != null) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(if (reduceMotion) 450 else effect.durationMs, easing = FastOutSlowInEasing))
            onFinished()
        }
    }
    if (effect == null) return
    val p = progress.value
    val fade = (1f - ((p - 0.72f).coerceAtLeast(0f) / 0.28f)).coerceIn(0f, 1f)
    val c1 = Color(effect.primaryColorHex)
    val c2 = Color(effect.accentColorHex)

    Box(modifier = modifier.fillMaxSize()) {
        if (!reduceMotion) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val count = effect.particleCount.coerceIn(8, 56)
                val cx = size.width * 0.5f
                val falling = effect.emotion == TransportFeedbackEmotion.FAREWELL_SAD ||
                    effect.particleStyle == TransportParticleStyle.RAINDROPS ||
                    effect.particleStyle == TransportParticleStyle.FALLING_LEAVES
                for (i in 0 until count) {
                    val col = if (i % 2 == 0) c1.copy(alpha = fade * 0.9f) else c2.copy(alpha = fade * 0.85f)
                    if (falling) {
                        val x = (((i * 137.5f) % 100f) / 100f) * size.width + sin(p * 4f + i) * 18f
                        val y = size.height * 0.08f + p * size.height * (0.45f + (i % 5) * 0.08f)
                        drawRoundRect(col, Offset(x, y), Size(10f, 14f), CornerRadius(4f, 4f))
                    } else {
                        val ang = ((i.toFloat() / count) * 2f * PI.toFloat()) + (i % 3) * 0.1f
                        val dist = p * size.minDimension * (0.18f + (i % 7) * 0.045f)
                        val x = cx + cos(ang) * dist
                        val y = size.height * 0.24f + sin(ang) * dist + p * p * 140f
                        drawCircle(col, (9f - p * 3f).coerceAtLeast(3f), Offset(x, y))
                    }
                }
            }
        }
        val burstArch = LocalTransportArchSpec.current
        val darkInk = if (MaterialTheme.colorScheme.onSurface.luminance() < 0.35f) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.surface
        }
        val lightInk = if (MaterialTheme.colorScheme.surface.luminance() > 0.65f) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.onSurface
        }
        val burstFg = if (c1.luminance() > 0.5f) darkInk else lightInk
        Surface(
            shape = transportShapeFor(burstArch, burstArch.cornerLargeDp),
            color = c1.copy(alpha = 0.95f * fade),
            tonalElevation = 6.dp,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 56.dp, start = 24.dp, end = 24.dp)
        ) {
            Text(
                text = transportUiStr(isHindi, effect.labelHi, effect.labelEn),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = burstFg,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
            )
        }
    }
}

/** Sliding Dispatch Chat Drawer — ONLY mount on HomeScreen, NEVER on RunningTripScreen. */
@Composable
fun TransportSlideChatDrawerOverlay(
    visible: Boolean,
    title: String,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    val scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.42f)
    AnimatedVisibility(visible = visible, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
        Box(modifier = Modifier.fillMaxSize().background(scrimColor).clickable(onClick = onDismiss))
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(tween(240)) { it },
            exit = slideOutHorizontally(tween(200)) { it }
        ) {
            val drawerArch = LocalTransportArchSpec.current
            Surface(
                shape = RoundedCornerShape(topStart = drawerArch.cornerLargeDp.dp, bottomStart = drawerArch.cornerLargeDp.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                modifier = Modifier.fillMaxHeight().fillMaxWidth(0.88f).widthIn(max = 420.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Forum, contentDescription = null, tint = MaterialTheme.colorScheme.primary) // decorative
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = transportUiStr(isHindi, "बंद करें", "Close"))
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)) { content() }
                }
            }
        }
    }
}
