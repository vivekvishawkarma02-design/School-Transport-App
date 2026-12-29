package com.example.ui.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalTransportArchPalette
import com.example.ui.theme.LocalTransportArchSpec
import com.example.ui.theme.transportButtonShape

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    isGiant: Boolean = false,
    leadingIcon: ImageVector? = null,
    colors: ButtonColors = ButtonDefaults.buttonColors()
) {
    val interactionSource = remember { MutableInteractionSource() }
    val minHeight = if (isGiant) DesignTouch.runningTripButtonHeight else DesignTouch.minTarget
    val archSpec = LocalTransportArchSpec.current

    Button(
        onClick = onClick,
        enabled = enabled && !isLoading,
        interactionSource = interactionSource,
        shape = transportButtonShape(archSpec),
        colors = colors,
        contentPadding = PaddingValues(
            horizontal = DesignSpacing.lg,
            vertical = if (isGiant) DesignSpacing.md else DesignSpacing.sm
        ),
        modifier = modifier
            .heightIn(min = minHeight)
            .pressScale(interactionSource, enabled && !isLoading)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary
            )
            Spacer(modifier = Modifier.width(DesignSpacing.sm))
        } else if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null, // decorative
                modifier = Modifier.size(if (isGiant) 24.dp else 20.dp)
            )
            Spacer(modifier = Modifier.width(DesignSpacing.sm))
        }
        Text(
            text = text,
            style = if (isGiant) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isGiant: Boolean = false,
    leadingIcon: ImageVector? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val minHeight = if (isGiant) DesignTouch.runningTripButtonHeight else DesignTouch.minTarget

    val archSpec = LocalTransportArchSpec.current
    val archPalette = LocalTransportArchPalette.current

    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = transportButtonShape(archSpec),
        border = BorderStroke(archSpec.borderWidthDp.dp, archPalette.border),
        contentPadding = PaddingValues(horizontal = DesignSpacing.lg, vertical = DesignSpacing.sm),
        modifier = modifier
            .heightIn(min = minHeight)
            .pressScale(interactionSource, enabled)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null, // decorative
                modifier = Modifier.size(if (isGiant) 24.dp else 20.dp)
            )
            Spacer(modifier = Modifier.width(DesignSpacing.sm))
        }
        Text(
            text = text,
            style = if (isGiant) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun TextActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isDestructive: Boolean = false,
    leadingIcon: ImageVector? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val colors = if (isDestructive) {
        ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
    } else {
        ButtonDefaults.textButtonColors()
    }

    TextButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = transportButtonShape(LocalTransportArchSpec.current),
        colors = colors,
        contentPadding = PaddingValues(horizontal = DesignSpacing.md, vertical = DesignSpacing.sm),
        modifier = modifier
            .heightIn(min = DesignTouch.minTarget)
            .pressScale(interactionSource, enabled)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null, // decorative
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(DesignSpacing.xs))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun DestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    isGiant: Boolean = false,
    leadingIcon: ImageVector? = null
) {
    PrimaryButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        isLoading = isLoading,
        isGiant = isGiant,
        leadingIcon = leadingIcon,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError
        )
    )
}
