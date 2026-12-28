package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.ui.LocalAppStrings
import com.example.ui.design.DesignRadius
import com.example.ui.theme.LocalMotionPolicy
import com.example.ui.theme.LocalTransportColors

fun Modifier.appTestTag(tag: String): Modifier =
    if (BuildConfig.ALLOW_TEST_TAGS) this.testTag(tag) else this

@Composable
fun TransportBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val uiPattern = com.example.ui.theme.LocalTransportUiPattern.current
    val transportColors = LocalTransportColors.current
    val bgColor = when (uiPattern) {
        com.example.ui.design.TransportUiPattern.CLEAN_PAPER -> MaterialTheme.colorScheme.surface
        com.example.ui.design.TransportUiPattern.ROYAL_CAMPUS -> if (transportColors.isDark) {
            MaterialTheme.colorScheme.background
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        }
        com.example.ui.design.TransportUiPattern.AURORA_GLASS -> MaterialTheme.colorScheme.background
    }
    val tintColor = when (uiPattern) {
        com.example.ui.design.TransportUiPattern.CLEAN_PAPER -> Color.Transparent
        com.example.ui.design.TransportUiPattern.ROYAL_CAMPUS -> MaterialTheme.colorScheme.tertiary.copy(
            alpha = if (transportColors.isDark) 0.08f else 0.04f
        )
        com.example.ui.design.TransportUiPattern.AURORA_GLASS -> MaterialTheme.colorScheme.primary.copy(
            alpha = if (transportColors.isDark) 0.07f else 0.03f
        )
    }
    Box(
        modifier = modifier
            .background(bgColor)
            .background(tintColor)
    ) {
        content()
    }
}

@Composable
fun TransportCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val transportColors = LocalTransportColors.current
    val uiPattern = com.example.ui.theme.LocalTransportUiPattern.current
    val shape = when (uiPattern) {
        com.example.ui.design.TransportUiPattern.CLEAN_PAPER -> MaterialTheme.shapes.medium
        com.example.ui.design.TransportUiPattern.ROYAL_CAMPUS,
        com.example.ui.design.TransportUiPattern.AURORA_GLASS -> MaterialTheme.shapes.large
    }
    val borderWidth = when (uiPattern) {
        com.example.ui.design.TransportUiPattern.ROYAL_CAMPUS -> 1.5.dp
        com.example.ui.design.TransportUiPattern.CLEAN_PAPER -> 1.25.dp
        com.example.ui.design.TransportUiPattern.AURORA_GLASS -> 1.dp
    }
    val cardModifier = modifier
        .fillMaxWidth()
        .widthIn(max = 600.dp)
        .let { m ->
            if (onClick != null) m.clip(shape).clickable(role = Role.Button, onClick = onClick) else m
        }

    Surface(
        modifier = cardModifier,
        shape = shape,
        color = transportColors.cardSurface,
        border = BorderStroke(borderWidth, transportColors.cardBorder),
        tonalElevation = if (transportColors.useLiquidGlass) 2.dp else 1.dp,
        shadowElevation = if (transportColors.useLiquidGlass && uiPattern == com.example.ui.design.TransportUiPattern.AURORA_GLASS) 4.dp else 1.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

@Composable
fun LogoLoadingCard(
    message: String,
    modifier: Modifier = Modifier
) {
    val motion = LocalMotionPolicy.current
    val pulseScale = if (motion.reduceMotion) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "logo_pulse")
        val animated by transition.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "logo_pulse_scale"
        )
        animated
    }

    TransportCard(
        modifier = modifier
            .padding(horizontal = 24.dp)
            .appTestTag("logo_loading_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_bus_glyph),
                    contentDescription = message,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(colorResource(id = R.color.ic_icon_background))
                        .appTestTag("logo_loading_image"),
                    contentScale = ContentScale.Fit
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun TopSuccessBanner(
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current
    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.statusBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            )
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .appTestTag("top_success_banner"),
            shape = RoundedCornerShape(DesignRadius.floatingActionBar),
            color = transportColors.successContainer,
            tonalElevation = 4.dp,
            shadowElevation = 6.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = strings.str(R.string.cd_success_icon),
                    tint = transportColors.onSuccessContainer
                )
                Text(
                    text = message.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = transportColors.onSuccessContainer,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = strings.str(R.string.action_close),
                        tint = transportColors.onSuccessContainer
                    )
                }
            }
        }
    }
}

@Composable
fun CenterConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    cancelText: String,
    isDestructive: Boolean = false,
    destructiveWarningSentence: String? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    com.example.ui.design.ConfirmDialog(
        title = title,
        message = message,
        confirmText = confirmText,
        cancelText = cancelText,
        isDestructive = isDestructive,
        destructiveWarningSentence = destructiveWarningSentence,
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}

@Composable
fun DemoDataChip(modifier: Modifier = Modifier) {
    val strings = LocalAppStrings.current
    Surface(
        modifier = modifier.appTestTag("demo_data_badge"),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Science,
                contentDescription = null, // decorative
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                text = strings.str(R.string.demo_data_badge),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = if (LocalDensity.current.fontScale >= 1.5f) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 2,
    stateDescription: String? = null
) {
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {
            if (stateDescription != null) {
                this.stateDescription = stateDescription
            }
        },
        shape = CircleShape,
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null, // decorative
                modifier = Modifier.size(15.dp),
                tint = contentColor
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PillGroup(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = { content() }
    )
}

enum class MainTab {
    HOME,
    STUDENTS,
    SETTINGS
}

@Composable
fun FloatingTransportBottomBar(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .appTestTag("floating_bottom_bar"),
            shape = RoundedCornerShape(DesignRadius.dialog),
            color = transportColors.floatingBarSurface,
            border = BorderStroke(1.dp, transportColors.floatingBarBorder),
            tonalElevation = if (transportColors.useLiquidGlass) 6.dp else 3.dp,
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FloatingTabItem(
                    label = strings.str(R.string.nav_routes),
                    icon = Icons.Rounded.DirectionsBus,
                    selected = selectedTab == MainTab.HOME,
                    testTag = "nav_tab_routes",
                    onClick = { onSelectTab(MainTab.HOME) },
                    modifier = Modifier.weight(1f)
                )
                FloatingTabItem(
                    label = strings.str(R.string.nav_students),
                    icon = Icons.Rounded.Groups,
                    selected = selectedTab == MainTab.STUDENTS,
                    testTag = "nav_tab_students",
                    onClick = { onSelectTab(MainTab.STUDENTS) },
                    modifier = Modifier.weight(1f)
                )
                FloatingTabItem(
                    label = strings.str(R.string.nav_settings),
                    icon = Icons.Rounded.Settings,
                    selected = selectedTab == MainTab.SETTINGS,
                    testTag = "nav_tab_settings",
                    onClick = { onSelectTab(MainTab.SETTINGS) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun FloatingTabItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.Transparent
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val strings = LocalAppStrings.current
    val selectionState = strings.str(
        if (selected) R.string.a11y_state_selected else R.string.a11y_state_not_selected
    )

    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(DesignRadius.floatingActionBar))
            .selectable(
                selected = selected,
                role = Role.Tab,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {
                stateDescription = selectionState
            }
            .appTestTag(testTag),
        shape = RoundedCornerShape(DesignRadius.floatingActionBar),
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            val allowTwoLineLabels = LocalDensity.current.fontScale >= 1.5f
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = if (allowTwoLineLabels) 2 else 1,
                softWrap = allowTwoLineLabels,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun StudentAvatar(
    name: String,
    photoUrl: String?,
    modifier: Modifier = Modifier
) {
    com.example.ui.design.Avatar(
        name = name,
        photoUrl = photoUrl,
        modifier = modifier
    )
}
