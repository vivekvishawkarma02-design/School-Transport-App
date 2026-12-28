package com.example.ui.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.LocalAppStrings
import com.example.ui.components.DemoDataChip
import com.example.ui.components.TransportBackdrop
import com.example.ui.components.appTestTag
import com.example.ui.theme.LocalTransportColors
import com.example.ui.theme.LocalTransportUiPattern

/**
 * Shared AppTopBar used on every screen.
 * Intentionally excludes any language switcher or plan badge per UI-T1 guidelines.
 */
@Composable
fun AppTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    backTestTag: String? = null,
    showDemoChip: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current
    val uiPattern = LocalTransportUiPattern.current
    val topBarColor = when (uiPattern) {
        TransportUiPattern.CLEAN_PAPER -> MaterialTheme.colorScheme.surface.copy(alpha = 0.98f)
        TransportUiPattern.ROYAL_CAMPUS -> transportColors.cardSurface.copy(alpha = 0.97f)
        TransportUiPattern.AURORA_GLASS -> transportColors.cardSurface.copy(alpha = 0.94f)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                isTraversalGroup = true
                traversalIndex = -2f
            },
        color = topBarColor,
        tonalElevation = DesignElevation.level1,
        shadowElevation = DesignElevation.level0
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.statusBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
                .padding(horizontal = DesignSpacing.sm, vertical = DesignSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .semantics { traversalIndex = 0f }
                        .let { m -> if (!backTestTag.isNullOrBlank()) m.appTestTag(backTestTag) else m }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = strings.str(R.string.action_back),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(DesignSpacing.sm))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = DesignSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics {
                        heading()
                        traversalIndex = -2f
                    }
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (showDemoChip) {
                DemoDataChip(modifier = Modifier.padding(end = DesignSpacing.xs))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                content = actions
            )
        }
    }
}

@Composable
fun ScreenScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    containerColor: Color = Color.Transparent,
    useBackdrop: Boolean = true,
    content: @Composable (PaddingValues) -> Unit
) {
    val scaffoldBody: @Composable () -> Unit = {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .semantics { isTraversalGroup = true },
            containerColor = containerColor,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = topBar,
            bottomBar = bottomBar,
            content = content
        )
    }

    if (useBackdrop) {
        TransportBackdrop(modifier = modifier.fillMaxSize()) {
            scaffoldBody()
        }
    } else {
        Box(modifier = modifier.fillMaxSize()) {
            scaffoldBody()
        }
    }
}

@Composable
fun FloatingActionBar(
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val transportColors = LocalTransportColors.current
    val uiPattern = LocalTransportUiPattern.current
    val barShape = when (uiPattern) {
        TransportUiPattern.CLEAN_PAPER -> RoundedCornerShape(DesignRadius.button)
        TransportUiPattern.ROYAL_CAMPUS -> RoundedCornerShape(DesignRadius.card)
        TransportUiPattern.AURORA_GLASS -> RoundedCornerShape(DesignRadius.floatingActionBar)
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.navigationBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
            )
            .imePadding()
            .padding(horizontal = DesignSpacing.screenMargin, vertical = DesignSpacing.md),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = DesignTouch.maxContentWidth),
            shape = barShape,
            color = containerColor ?: transportColors.floatingBarSurface,
            border = BorderStroke(
                if (uiPattern == TransportUiPattern.ROYAL_CAMPUS) 1.5.dp else 1.dp,
                transportColors.floatingBarBorder
            ),
            tonalElevation = DesignElevation.level6,
            shadowElevation = DesignElevation.level6
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(DesignSpacing.md),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
                content = content
            )
        }
    }
}
