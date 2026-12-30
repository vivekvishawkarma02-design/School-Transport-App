package com.example.ui.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.LocalAppStrings
import com.example.ui.components.appTestTag
import com.example.ui.theme.LocalMotionPolicy
import com.example.ui.theme.LocalTransportColors
import kotlinx.coroutines.delay

enum class FeedbackKind {
    SUCCESS,
    ERROR,
    INFO,
    UNDO
}

@Immutable
data class FeedbackEvent(
    val id: Long,
    val kind: FeedbackKind,
    val message: String,
    val isCritical: Boolean = false,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)

/**
 * Single-channel feedback controller mounted at root in MainActivity.
 * Only one active message exists at a time; showing a new event immediately replaces any prior one.
 */
@Stable
class FeedbackController {
    private var nextId by mutableLongStateOf(1L)

    var currentEvent: FeedbackEvent? by mutableStateOf(null)
        private set

    fun showSuccess(message: String, isCritical: Boolean = true) {
        if (message.isBlank()) return
        currentEvent = FeedbackEvent(
            id = nextId++,
            kind = FeedbackKind.SUCCESS,
            message = message,
            isCritical = isCritical
        )
    }

    fun showError(
        message: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
        isCritical: Boolean = true
    ) {
        if (message.isBlank()) return
        currentEvent = FeedbackEvent(
            id = nextId++,
            kind = FeedbackKind.ERROR,
            message = message,
            isCritical = isCritical,
            actionLabel = actionLabel,
            onAction = onAction
        )
    }

    fun showInfo(message: String, isCritical: Boolean = false) {
        if (message.isBlank()) return
        currentEvent = FeedbackEvent(
            id = nextId++,
            kind = FeedbackKind.INFO,
            message = message,
            isCritical = isCritical
        )
    }

    fun showUndo(
        message: String,
        undoLabel: String,
        onUndo: () -> Unit,
        isCritical: Boolean = true
    ) {
        if (message.isBlank()) return
        currentEvent = FeedbackEvent(
            id = nextId++,
            kind = FeedbackKind.UNDO,
            message = message,
            isCritical = isCritical,
            actionLabel = undoLabel,
            onAction = onUndo
        )
    }

    fun dismiss(eventId: Long? = null) {
        val current = currentEvent ?: return
        if (eventId == null || current.id == eventId) {
            currentEvent = null
        }
    }
}

@Composable
fun rememberFeedbackController(): FeedbackController = remember { FeedbackController() }

val LocalFeedbackController = staticCompositionLocalOf<FeedbackController?> { null }

@Composable
fun FeedbackHost(
    controller: FeedbackController,
    isTripRunning: Boolean = false,
    bottomInsetPadding: Dp = DesignSpacing.md,
    modifier: Modifier = Modifier
) {
    val event = controller.currentEvent
    val visibleEvent = if (event != null && (!isTripRunning || event.isCritical)) event else null
    val haptics = LocalHapticFeedback.current
    val vibrationEnabled = LocalVibrationEnabled.current
    val motion = LocalMotionPolicy.current
    val transportColors = LocalTransportColors.current
    val strings = LocalAppStrings.current

    LaunchedEffect(visibleEvent?.id) {
        val active = visibleEvent ?: return@LaunchedEffect
        when (active.kind) {
            FeedbackKind.SUCCESS, FeedbackKind.UNDO -> haptics.performLightHapticIfEnabled(vibrationEnabled)
            FeedbackKind.ERROR -> haptics.performConfirmHapticIfEnabled(vibrationEnabled)
            FeedbackKind.INFO -> Unit
        }
        when (active.kind) {
            FeedbackKind.SUCCESS, FeedbackKind.INFO -> {
                delay(DesignMotion.FEEDBACK_AUTO_DISMISS_MS)
                controller.dismiss(active.id)
            }
            FeedbackKind.UNDO -> {
                delay(DesignMotion.UNDO_AUTO_DISMISS_MS)
                controller.dismiss(active.id)
            }
            FeedbackKind.ERROR -> {
                // Stay visible until the user taps Retry or Close.
            }
        }
    }

    val isUndo = visibleEvent?.kind == FeedbackKind.UNDO
    val enterAnim = if (motion.reduceMotion) {
        fadeIn(tween(DesignMotion.MICRO_MS))
    } else {
        fadeIn(tween(DesignMotion.STANDARD_MS)) + slideInVertically { if (isUndo) it / 2 else -it }
    }
    val exitAnim = if (motion.reduceMotion) {
        fadeOut(tween(DesignMotion.MICRO_MS))
    } else {
        fadeOut(tween(DesignMotion.MICRO_MS)) + slideOutVertically { if (isUndo) it / 2 else -it }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Top banner slot for SUCCESS / ERROR / INFO
        AnimatedVisibility(
            visible = visibleEvent != null && visibleEvent.kind != FeedbackKind.UNDO,
            enter = enterAnim,
            exit = exitAnim,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.statusBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
                .padding(horizontal = DesignSpacing.screenMargin, vertical = DesignSpacing.sm)
        ) {
            visibleEvent?.let { active ->
                val (bg, fg, icon) = when (active.kind) {
                    FeedbackKind.SUCCESS -> Triple(
                        transportColors.successContainer,
                        transportColors.onSuccessContainer,
                        Icons.Rounded.CheckCircle
                    )
                    FeedbackKind.ERROR -> Triple(
                        MaterialTheme.colorScheme.errorContainer,
                        MaterialTheme.colorScheme.onErrorContainer,
                        Icons.Rounded.ErrorOutline
                    )
                    FeedbackKind.INFO, FeedbackKind.UNDO -> Triple(
                        transportColors.infoContainer,
                        transportColors.onInfoContainer,
                        Icons.Rounded.Info
                    )
                }

                val checkScale = remember(active.id) { Animatable(if (active.kind == FeedbackKind.SUCCESS && !motion.reduceMotion) 0.7f else 1f) }
                LaunchedEffect(active.id) {
                    if (active.kind == FeedbackKind.SUCCESS && !motion.reduceMotion) {
                        checkScale.animateTo(1f, tween(durationMillis = DesignMotion.SUCCESS_CHECK_MS))
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = DesignTouch.maxContentWidth)
                        .semantics {
                            liveRegion = if (active.kind == FeedbackKind.ERROR) {
                                LiveRegionMode.Assertive
                            } else {
                                LiveRegionMode.Polite
                            }
                        }
                        .appTestTag("feedback_banner_${active.kind.name.lowercase()}"),
                    shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 14),
                    color = bg,
                    border = BorderStroke(1.dp, fg.copy(alpha = 0.25f)),
                    tonalElevation = DesignElevation.level6,
                    shadowElevation = DesignElevation.level6
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DesignSpacing.md, vertical = DesignSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
                        ) {
                            val iconDescRes = when (active.kind) {
                                FeedbackKind.SUCCESS -> R.string.cd_success_icon
                                FeedbackKind.ERROR -> R.string.cd_error_icon
                                FeedbackKind.INFO, FeedbackKind.UNDO -> R.string.cd_info_icon
                            }
                            Icon(
                                imageVector = icon,
                                contentDescription = strings.str(iconDescRes),
                                tint = fg,
                                modifier = Modifier
                                    .size(if (isTripRunning) 26.dp else 22.dp)
                                    .scale(checkScale.value)
                            )
                            Text(
                                text = active.message,
                                style = if (isTripRunning) {
                                    MaterialTheme.typography.titleMedium
                                } else {
                                    MaterialTheme.typography.bodyMedium
                                },
                                fontWeight = FontWeight.SemiBold,
                                color = fg,
                                maxLines = 4,
                                softWrap = true,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { controller.dismiss(active.id) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .appTestTag("feedback_dismiss_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = strings.str(R.string.action_close),
                                    tint = fg
                                )
                            }
                        }
                        if (!active.actionLabel.isNullOrBlank() && active.onAction != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = {
                                        controller.dismiss(active.id)
                                        active.onAction.invoke()
                                    },
                                    contentPadding = PaddingValues(horizontal = DesignSpacing.sm),
                                    modifier = Modifier.appTestTag("feedback_action_button")
                                ) {
                                    Text(
                                        text = active.actionLabel,
                                        color = fg,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        softWrap = true,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Undo snackbar slot
        AnimatedVisibility(
            visible = visibleEvent != null && visibleEvent.kind == FeedbackKind.UNDO,
            enter = enterAnim,
            exit = exitAnim,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.navigationBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
                .padding(
                    start = DesignSpacing.screenMargin,
                    end = DesignSpacing.screenMargin,
                    bottom = bottomInsetPadding
                )
        ) {
            visibleEvent?.let { active ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = DesignTouch.maxContentWidth)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .appTestTag("feedback_snackbar_undo"),
                    shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
                    color = MaterialTheme.colorScheme.inverseSurface,
                    tonalElevation = DesignElevation.level6,
                    shadowElevation = DesignElevation.level6
                ) {
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DesignSpacing.md, vertical = DesignSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = active.message,
                            style = if (isTripRunning) {
                                MaterialTheme.typography.titleMedium
                            } else {
                                MaterialTheme.typography.bodyMedium
                            },
                            color = MaterialTheme.colorScheme.inverseOnSurface,
                            maxLines = 3,
                            softWrap = true,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
                                .padding(end = DesignSpacing.sm)
                        )
                        if (!active.actionLabel.isNullOrBlank() && active.onAction != null) {
                            TextButton(
                                onClick = {
                                    controller.dismiss(active.id)
                                    active.onAction.invoke()
                                },
                                modifier = Modifier
                                    .align(Alignment.CenterVertically)
                                    .appTestTag("feedback_undo_action_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                                    contentDescription = null, // decorative
                                    tint = MaterialTheme.colorScheme.inversePrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = active.actionLabel,
                                    color = MaterialTheme.colorScheme.inversePrimary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(start = DesignSpacing.xs)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
