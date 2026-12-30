package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BusLiveStatusCode
import com.example.model.BusLiveStatusNoteCode
import com.example.ui.LocalAppStrings
import com.example.ui.design.DesignRadius
import com.example.ui.design.DesignSpacing
import com.example.ui.design.DesignTouch
import com.example.ui.design.InfoCard
import com.example.ui.design.LocalVibrationEnabled
import com.example.ui.design.performLightHapticIfEnabled
import com.example.ui.theme.LocalTransportArchSpec
import com.example.ui.theme.LocalTransportColors
import com.example.ui.theme.transportShapeFor

/**
 * One-handed GPS trip status selector shown on a RUNNING GPS trip when
 * Bus Contract v1.1 (`bus_contract_v11_enabled`) is enabled.
 * Uses flat tonal surfaces, no gradients, no decorative animations, and
 * structured reason chips only (no free-text input).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TripLiveStatusSelector(
    selectedStatus: BusLiveStatusCode,
    selectedNote: BusLiveStatusNoteCode?,
    onSelectStatus: (BusLiveStatusCode, BusLiveStatusNoteCode?) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current
    val haptics = LocalHapticFeedback.current
    val vibrationEnabled = LocalVibrationEnabled.current

    fun chooseStatus(code: BusLiveStatusCode) {
        haptics.performLightHapticIfEnabled(vibrationEnabled)
        onSelectStatus(code, BusLiveStatusNoteCode.sanitize(code, selectedNote))
    }

    InfoCard(modifier = modifier.appTestTag("trip_live_status_selector")) {
        Text(
            text = strings.str(R.string.trip_status_section_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val singleCol = maxWidth < 280.dp || LocalDensity.current.fontScale >= 1.65f
            if (singleCol) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(DesignTouch.runningTripButtonSpacing)
                ) {
                    TripStatusTile(
                        label = strings.str(R.string.trip_status_running),
                        icon = Icons.Rounded.DirectionsBus,
                        isSelected = selectedStatus == BusLiveStatusCode.RUNNING,
                        selectedContainer = MaterialTheme.colorScheme.primaryContainer,
                        selectedContent = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedBorder = MaterialTheme.colorScheme.primary,
                        onClick = { chooseStatus(BusLiveStatusCode.RUNNING) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("trip_status_btn_running")
                    )
                    TripStatusTile(
                        label = strings.str(R.string.trip_status_delayed),
                        icon = Icons.Rounded.Schedule,
                        isSelected = selectedStatus == BusLiveStatusCode.DELAYED,
                        selectedContainer = transportColors.warningContainer,
                        selectedContent = transportColors.onWarningContainer,
                        selectedBorder = transportColors.warning,
                        onClick = { chooseStatus(BusLiveStatusCode.DELAYED) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("trip_status_btn_delayed")
                    )
                    TripStatusTile(
                        label = strings.str(R.string.trip_status_breakdown),
                        icon = Icons.Rounded.WarningAmber,
                        isSelected = selectedStatus == BusLiveStatusCode.BREAKDOWN,
                        selectedContainer = MaterialTheme.colorScheme.errorContainer,
                        selectedContent = MaterialTheme.colorScheme.onErrorContainer,
                        selectedBorder = MaterialTheme.colorScheme.error,
                        onClick = { chooseStatus(BusLiveStatusCode.BREAKDOWN) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("trip_status_btn_breakdown")
                    )
                    TripStatusTile(
                        label = strings.str(R.string.trip_status_arrived),
                        icon = Icons.Rounded.CheckCircle,
                        isSelected = selectedStatus == BusLiveStatusCode.ARRIVED,
                        selectedContainer = transportColors.successContainer,
                        selectedContent = transportColors.onSuccessContainer,
                        selectedBorder = transportColors.success,
                        onClick = { chooseStatus(BusLiveStatusCode.ARRIVED) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("trip_status_btn_arrived")
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(DesignTouch.runningTripButtonSpacing)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DesignTouch.runningTripButtonSpacing)
                    ) {
                        TripStatusTile(
                            label = strings.str(R.string.trip_status_running),
                            icon = Icons.Rounded.DirectionsBus,
                            isSelected = selectedStatus == BusLiveStatusCode.RUNNING,
                            selectedContainer = MaterialTheme.colorScheme.primaryContainer,
                            selectedContent = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedBorder = MaterialTheme.colorScheme.primary,
                            onClick = { chooseStatus(BusLiveStatusCode.RUNNING) },
                            modifier = Modifier
                                .weight(1f)
                                .appTestTag("trip_status_btn_running")
                        )
                        TripStatusTile(
                            label = strings.str(R.string.trip_status_delayed),
                            icon = Icons.Rounded.Schedule,
                            isSelected = selectedStatus == BusLiveStatusCode.DELAYED,
                            selectedContainer = transportColors.warningContainer,
                            selectedContent = transportColors.onWarningContainer,
                            selectedBorder = transportColors.warning,
                            onClick = { chooseStatus(BusLiveStatusCode.DELAYED) },
                            modifier = Modifier
                                .weight(1f)
                                .appTestTag("trip_status_btn_delayed")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DesignTouch.runningTripButtonSpacing)
                    ) {
                        TripStatusTile(
                            label = strings.str(R.string.trip_status_breakdown),
                            icon = Icons.Rounded.WarningAmber,
                            isSelected = selectedStatus == BusLiveStatusCode.BREAKDOWN,
                            selectedContainer = MaterialTheme.colorScheme.errorContainer,
                            selectedContent = MaterialTheme.colorScheme.onErrorContainer,
                            selectedBorder = MaterialTheme.colorScheme.error,
                            onClick = { chooseStatus(BusLiveStatusCode.BREAKDOWN) },
                            modifier = Modifier
                                .weight(1f)
                                .appTestTag("trip_status_btn_breakdown")
                        )
                        TripStatusTile(
                            label = strings.str(R.string.trip_status_arrived),
                            icon = Icons.Rounded.CheckCircle,
                            isSelected = selectedStatus == BusLiveStatusCode.ARRIVED,
                            selectedContainer = transportColors.successContainer,
                            selectedContent = transportColors.onSuccessContainer,
                            selectedBorder = transportColors.success,
                            onClick = { chooseStatus(BusLiveStatusCode.ARRIVED) },
                            modifier = Modifier
                                .weight(1f)
                                .appTestTag("trip_status_btn_arrived")
                        )
                    }
                }
            }
        }

        val allowedNotes = BusLiveStatusNoteCode.allowedFor(selectedStatus)
        if (allowedNotes.isNotEmpty()) {
            Text(
                text = strings.str(R.string.trip_status_reason_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
            ) {
                allowedNotes.forEach { note ->
                    val (labelRes, tag) = when (note) {
                        BusLiveStatusNoteCode.TRAFFIC -> R.string.trip_status_note_traffic to "trip_status_note_traffic"
                        BusLiveStatusNoteCode.TYRE -> R.string.trip_status_note_tyre to "trip_status_note_tyre"
                        BusLiveStatusNoteCode.ENGINE -> R.string.trip_status_note_engine to "trip_status_note_engine"
                        BusLiveStatusNoteCode.OTHER -> R.string.trip_status_note_other to "trip_status_note_other"
                    }
                    val noteSelected = selectedNote == note
                    val noteStateDesc = strings.str(
                        if (noteSelected) R.string.a11y_state_selected else R.string.a11y_state_not_selected
                    )
                    FilterChip(
                        selected = noteSelected,
                        onClick = {
                            haptics.performLightHapticIfEnabled(vibrationEnabled)
                            val nextNote = if (noteSelected) null else note
                            onSelectStatus(selectedStatus, nextNote)
                        },
                        label = {
                            Text(
                                text = strings.str(labelRes),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = DesignTouch.minTarget)
                            .semantics { stateDescription = noteStateDesc }
                            .appTestTag(tag)
                    )
                }
            }
        }

        val statusLabel = strings.str(
            when (selectedStatus) {
                BusLiveStatusCode.RUNNING -> R.string.trip_status_running
                BusLiveStatusCode.DELAYED -> R.string.trip_status_delayed
                BusLiveStatusCode.BREAKDOWN -> R.string.trip_status_breakdown
                BusLiveStatusCode.ARRIVED -> R.string.trip_status_arrived
                BusLiveStatusCode.ENDED -> R.string.trip_status_running
            }
        )
        val noteLabel = selectedNote?.let { note ->
            strings.str(
                when (note) {
                    BusLiveStatusNoteCode.TRAFFIC -> R.string.trip_status_note_traffic
                    BusLiveStatusNoteCode.TYRE -> R.string.trip_status_note_tyre
                    BusLiveStatusNoteCode.ENGINE -> R.string.trip_status_note_engine
                    BusLiveStatusNoteCode.OTHER -> R.string.trip_status_note_other
                }
            )
        }
        val announcement = if (noteLabel != null) {
            strings.str(R.string.a11y_live_status_current_with_note_fmt, statusLabel, noteLabel)
        } else {
            strings.str(R.string.a11y_live_status_current_fmt, statusLabel)
        }
        Text(
            text = announcement,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .semantics { liveRegion = LiveRegionMode.Polite }
                .appTestTag("trip_live_status_announcement")
        )

        Text(
            text = strings.str(R.string.trip_status_next_ping_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TripStatusTile(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    selectedContainer: Color,
    selectedContent: Color,
    selectedBorder: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (isSelected) {
        selectedContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    }
    val contentColor = if (isSelected) {
        selectedContent
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val borderColor = if (isSelected) {
        selectedBorder
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    }

    val strings = LocalAppStrings.current
    val selectionState = strings.str(
        if (isSelected) R.string.a11y_state_selected else R.string.a11y_state_not_selected
    )

    Surface(
        selected = isSelected,
        onClick = onClick,
        shape = transportShapeFor(LocalTransportArchSpec.current, 12),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor),
        modifier = modifier
            .heightIn(min = DesignTouch.runningTripButtonHeight)
            .semantics(mergeDescendants = true) {
                role = Role.RadioButton
                stateDescription = selectionState
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DesignSpacing.sm, vertical = DesignSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs, Alignment.CenterVertically)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null, // decorative
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Calm informational notice displayed when `busSummaries.childKeysTruncated` is true
 * (or the summary exceeded the 120-student cap) under Bus Contract v1.1.
 */
@Composable
fun RosterTruncatedInfoRow(
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val transportColors = LocalTransportColors.current

    Surface(
        shape = transportShapeFor(LocalTransportArchSpec.current, 12),
        color = transportColors.infoContainer,
        border = BorderStroke(1.dp, transportColors.info.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = DesignTouch.maxContentWidth)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DesignSpacing.md, vertical = DesignSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = strings.str(R.string.cd_info_icon),
                tint = transportColors.onInfoContainer
            )
            Text(
                text = strings.str(R.string.roster_child_keys_truncated_info),
                style = MaterialTheme.typography.bodySmall,
                color = transportColors.onInfoContainer,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
