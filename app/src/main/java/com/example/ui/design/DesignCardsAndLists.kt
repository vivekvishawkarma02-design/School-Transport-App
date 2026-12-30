package com.example.ui.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.LocalAppStrings
import com.example.ui.components.appTestTag
import com.example.ui.theme.LocalMotionPolicy
import com.example.ui.theme.LocalTransportArchPalette
import com.example.ui.theme.LocalTransportArchSpec
import com.example.ui.theme.LocalTransportColors
import com.example.ui.theme.LocalTransportUiPattern
import com.example.ui.theme.transportCardChrome
import com.example.ui.theme.transportCardShape

enum class StatusTone {
    SUCCESS,
    WARNING,
    ERROR,
    INFO,
    NEUTRAL
}

val SkeletonAnimatedKey = SemanticsPropertyKey<Boolean>("SkeletonAnimated")
var SemanticsPropertyReceiver.skeletonAnimated by SkeletonAnimatedKey

@Composable
fun InfoCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color? = null,
    borderColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val transportColors = LocalTransportColors.current
    val archSpec = LocalTransportArchSpec.current
    val archPalette = LocalTransportArchPalette.current
    val strokeWidth = archSpec.borderWidthDp.dp
    val shape = transportCardShape(archSpec)
    val baseModifier = modifier
        .fillMaxWidth()
        .widthIn(max = DesignTouch.maxContentWidth)
        .transportCardChrome(archSpec, archPalette)
        .let { m ->
            if (onClick != null) m.clip(shape).clickable(role = Role.Button, onClick = onClick) else m
        }

    Surface(
        modifier = baseModifier,
        shape = shape,
        color = containerColor ?: transportColors.cardSurface,
        border = BorderStroke(strokeWidth, borderColor ?: transportColors.cardBorder),
        tonalElevation = DesignElevation.level0,
        shadowElevation = DesignElevation.level0
    ) {
        Column(
            modifier = Modifier.padding(DesignSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
            content = content
        )
    }
}

@Composable
fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val transportColors = LocalTransportColors.current
    val archSpec = LocalTransportArchSpec.current
    val archPalette = LocalTransportArchPalette.current
    Surface(
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .transportCardChrome(archSpec, archPalette),
        shape = transportCardShape(archSpec),
        color = transportColors.cardSurface,
        border = BorderStroke(
            archSpec.borderWidthDp.dp,
            transportColors.cardBorder
        ),
        tonalElevation = DesignElevation.level0,
        shadowElevation = DesignElevation.level0
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DesignSpacing.md, vertical = DesignSpacing.md),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null, // decorative
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StatusChip(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tone: StatusTone = StatusTone.NEUTRAL,
    maxLines: Int = 3,
    shape: androidx.compose.ui.graphics.Shape = com.example.ui.theme.transportShapeFor(LocalTransportArchSpec.current, 999),
    stateDescription: String? = null
) {
    val transportColors = LocalTransportColors.current
    val (bg, fg) = when (tone) {
        StatusTone.SUCCESS -> transportColors.successContainer to transportColors.onSuccessContainer
        StatusTone.WARNING -> transportColors.warningContainer to transportColors.onWarningContainer
        StatusTone.ERROR -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        StatusTone.INFO -> transportColors.infoContainer to transportColors.onInfoContainer
        StatusTone.NEUTRAL -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }

    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {
            if (stateDescription != null) {
                this.stateDescription = stateDescription
            }
        },
        shape = shape,
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = DesignSpacing.md, vertical = DesignSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null, // decorative
                    modifier = Modifier.size(15.dp),
                    tint = fg
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = DesignTouch.maxContentWidth),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(DesignSpacing.sm))
            trailing()
        }
    }
}

@Composable
fun ListItemRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    leadingTint: Color = MaterialTheme.colorScheme.primary,
    leadingContent: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true
) {
    val rowModifier = modifier
        .fillMaxWidth()
        .heightIn(min = DesignTouch.minTarget)
        .clip(com.example.ui.theme.transportShapeFor(LocalTransportArchSpec.current, 12))
        .let { m ->
            if (onClick != null) m.clickable(enabled = enabled, role = Role.Button, onClick = onClick) else m
        }
        .padding(horizontal = DesignSpacing.sm, vertical = DesignSpacing.sm)

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.md)
    ) {
        if (leadingContent != null) {
            leadingContent()
        } else if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null, // decorative
                tint = leadingTint,
                modifier = Modifier.size(22.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun Avatar(
    name: String,
    photoUrl: String?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val initials = name.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("") { word ->
            var i = Character.charCount(word.codePointAt(0))
            while (i < word.length) {
                val cp = word.codePointAt(i)
                val type = Character.getType(cp).toByte()
                if (type == Character.NON_SPACING_MARK ||
                    type == Character.COMBINING_SPACING_MARK ||
                    type == Character.ENCLOSING_MARK ||
                    cp == 0x200D || cp == 0x200C
                ) {
                    i += Character.charCount(cp)
                } else {
                    break
                }
            }
            word.substring(0, i).uppercase(java.util.Locale.ROOT)
        }
        .ifEmpty { "S" }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
        if (!photoUrl.isNullOrBlank()) {
            AsyncImage(
                model = photoUrl,
                contentDescription = name,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    errorText: String? = null,
    supportingText: String? = null,
    textStyle: TextStyle = LocalTextStyle.current,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = 4,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    trailingIcon: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null
) {
    val motion = LocalMotionPolicy.current
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(errorText) {
        if (!errorText.isNullOrBlank() && !motion.reduceMotion) {
            val sequence = listOf(-8f, 8f, -5f, 5f, 0f)
            for (target in sequence) {
                shakeOffset.animateTo(target, animationSpec = tween(durationMillis = 36))
            }
        } else {
            shakeOffset.snapTo(0f)
        }
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        textStyle = textStyle,
        isError = !errorText.isNullOrBlank(),
        supportingText = when {
            !errorText.isNullOrBlank() -> {
                { Text(text = errorText, color = MaterialTheme.colorScheme.error) }
            }
            !supportingText.isNullOrBlank() -> {
                { Text(text = supportingText, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            else -> null
        },
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        keyboardOptions = keyboardOptions,
        shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 12),
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = shakeOffset.value }
    )
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionTestTag: String? = null
) {
    InfoCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = DesignSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null, // decorative
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(modifier = Modifier.height(DesignSpacing.xs))
                PrimaryButton(
                    text = actionLabel,
                    onClick = onAction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .let { m -> if (!actionTestTag.isNullOrBlank()) m.appTestTag(actionTestTag) else m }
                )
            }
        }
    }
}

@Composable
fun ErrorState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    technicalCode: String? = null,
    onRetry: (() -> Unit)? = null,
    retryLabel: String? = null,
    retryTestTag: String? = null,
    onReportProblem: (() -> Unit)? = null,
    reportProblemTestTag: String? = null
) {
    val strings = LocalAppStrings.current
    var showMore by remember { mutableStateOf(false) }

    InfoCard(
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        containerColor = MaterialTheme.colorScheme.errorContainer,
        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = strings.str(R.string.cd_error_icon),
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(24.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }

        if (!technicalCode.isNullOrBlank()) {
            val expandState = strings.str(
                if (showMore) R.string.a11y_state_expanded else R.string.a11y_state_collapsed
            )
            TextActionButton(
                text = if (showMore) strings.str(R.string.error_hide_info) else strings.str(R.string.error_more_info),
                onClick = { showMore = !showMore },
                leadingIcon = if (showMore) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                modifier = Modifier
                    .semantics { stateDescription = expandState }
                    .appTestTag("error_more_info_button")
            )
            AnimatedVisibility(visible = showMore) {
                Text(
                    text = technicalCode,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }

        if (onRetry != null) {
            PrimaryButton(
                text = retryLabel ?: strings.str(R.string.action_retry),
                onClick = onRetry,
                leadingIcon = Icons.Rounded.Refresh,
                modifier = Modifier
                    .fillMaxWidth()
                    .let { m -> if (!retryTestTag.isNullOrBlank()) m.appTestTag(retryTestTag) else m }
            )
        }

        if (onReportProblem != null) {
            SecondaryButton(
                text = strings.str(R.string.report_problem_title),
                onClick = onReportProblem,
                modifier = Modifier
                    .fillMaxWidth()
                    .let { m -> if (!reportProblemTestTag.isNullOrBlank()) m.appTestTag(reportProblemTestTag) else m }
            )
        }
    }
}

@Composable
fun Skeleton(
    height: Dp,
    modifier: Modifier = Modifier,
    widthFraction: Float = 1f
) {
    val motion = LocalMotionPolicy.current
    val baseColor = MaterialTheme.colorScheme.surfaceVariant

    val boxModifier = modifier
        .fillMaxWidth(widthFraction)
        .height(height)
        .clip(com.example.ui.theme.transportShapeFor(LocalTransportArchSpec.current, 12))

    val isAnimated = !motion.reduceMotion && motion.allowShimmer
    if (!isAnimated) {
        Box(
            modifier = boxModifier
                .semantics { skeletonAnimated = false }
                .background(baseColor.copy(alpha = 0.70f))
        )
        return
    }

    val transition = rememberInfiniteTransition(label = "skeleton_pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = DesignMotion.SHIMMER_MS, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_alpha"
    )
    Box(
        modifier = boxModifier
            .semantics { skeletonAnimated = true }
            .background(baseColor.copy(alpha = alpha))
    )
}

@Composable
fun LoadingSkeletonGroup(
    modifier: Modifier = Modifier,
    cardCount: Int = 3
) {
    val strings = LocalAppStrings.current
    val loadingLabel = strings.str(R.string.a11y_loading_content)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = DesignTouch.maxContentWidth)
            .semantics(mergeDescendants = true) {
                contentDescription = loadingLabel
            },
        verticalArrangement = Arrangement.spacedBy(DesignSpacing.md)
    ) {
        repeat(cardCount) { index ->
            InfoCard {
                Skeleton(height = 20.dp, widthFraction = if (index == 0) 0.65f else 0.5f)
                Spacer(modifier = Modifier.height(DesignSpacing.xs))
                Skeleton(height = 14.dp, widthFraction = 0.9f)
                Skeleton(height = 14.dp, widthFraction = if (index % 2 == 0) 0.72f else 0.6f)
            }
        }
    }
}

@Composable
fun OfflineBanner(
    isVisible: Boolean,
    modifier: Modifier = Modifier,
    pendingCount: Int = 0,
    message: String? = null,
    onRetry: (() -> Unit)? = null
) {
    if (!isVisible) return
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current

    val resolvedMessage = message ?: if (pendingCount > 0) {
        strings.str(R.string.offline_banner_pending_saved_fmt, pendingCount)
    } else {
        strings.str(R.string.offline_banner_saved_visible)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = DesignTouch.maxContentWidth)
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = com.example.ui.theme.transportShapeFor(com.example.ui.theme.LocalTransportArchSpec.current, 14),
        color = transportColors.warningContainer,
        border = BorderStroke(1.dp, transportColors.warning.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DesignSpacing.md),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudOff,
                    contentDescription = strings.str(R.string.cd_offline_icon),
                    tint = transportColors.onWarningContainer,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = resolvedMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = transportColors.onWarningContainer,
                    modifier = Modifier.weight(1f)
                )
            }
            if (onRetry != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextActionButton(
                        text = strings.str(R.string.action_retry),
                        onClick = onRetry,
                        modifier = Modifier.appTestTag("offline_banner_retry_button")
                    )
                }
            }
        }
    }
}
