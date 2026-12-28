package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.TransportSyncedPolicy
import com.example.domain.TransportServiceMode
import com.example.domain.TransportServiceModePlanner
import com.example.ui.LocalAppStrings
import com.example.ui.design.DesignSpacing
import com.example.ui.design.DesignTouch
import com.example.ui.design.InfoCard
import com.example.ui.design.SecondaryButton
import com.example.ui.design.UiPreferencesStore

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransportServiceModeCard(
    totalBuses: Int = 0,
    totalStudents: Int = 0,
    showSlotGrouping: Boolean = true,
    orgId: String = "",
    routeLabel: String = "All Bus Routes",
    isDemoMode: Boolean = false,
    policy: TransportSyncedPolicy = TransportSyncedPolicy(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val mode by UiPreferencesStore.rememberTransportServiceMode(context)
    var showHubSheet by remember { mutableStateOf(false) }
    var hubInitialTab by remember { mutableIntStateOf(1) }
    val slots = remember(mode, totalBuses, totalStudents) {
        TransportServiceModePlanner.buildSlotSummaries(mode, totalBuses, totalStudents)
    }

    InfoCard(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = DesignTouch.maxContentWidth)
            .appTestTag("transport_service_mode_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
            ) {
                Icon(
                    imageVector = when (mode) {
                        TransportServiceMode.COACHING_BATCH_SHUTTLE -> Icons.Rounded.AutoAwesome
                        TransportServiceMode.ACADEMY_SHUTTLE -> Icons.Rounded.DirectionsBus
                        TransportServiceMode.SCHOOL_SHUTTLE -> Icons.Rounded.DirectionsBus
                    },
                    contentDescription = null, // decorative
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (strings.isHindi) "शटल और बैच संचालन मोड" else "Shuttle & Batch Operating Mode",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
            ) {
                TransportServiceMode.entries.forEach { option ->
                    val selected = mode == option
                    FilterChip(
                        selected = selected,
                        onClick = { UiPreferencesStore.setTransportServiceMode(context, option) },
                        label = {
                            Text(
                                text = if (strings.isHindi) option.labelHi else option.labelEn,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Rounded.Check, contentDescription = null) } // decorative
                        } else {
                            null
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .appTestTag("transport_mode_${option.wireValue}")
                    )
                }
            }

            if (showSlotGrouping) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                ) {
                    slots.forEach { slot ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Column(modifier = Modifier.padding(horizontal = DesignSpacing.sm, vertical = 6.dp)) {
                                Text(
                                    text = if (strings.isHindi) slot.slotLabelHi else slot.slotLabelEn,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                ) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            hubInitialTab = 1
                            showHubSheet = true
                        },
                        label = { Text(if (strings.isHindi) "प्री-ट्रिप चेकलिस्ट" else "Checklists") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    if (policy.allowTransportCommunityChat) {
                        FilterChip(
                            selected = false,
                            onClick = {
                                hubInitialTab = 2
                                showHubSheet = true
                            },
                            label = { Text(if (strings.isHindi) "डिस्पैच चैट" else "Dispatch Chat") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    if (policy.studyToolsEnabled) {
                        FilterChip(
                            selected = false,
                            onClick = {
                                hubInitialTab = 3
                                showHubSheet = true
                            },
                            label = { Text(if (strings.isHindi) "AI व वीडियो" else "AI & Video") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                SecondaryButton(
                    text = if (strings.isHindi) "प्री-ट्रिप चेकलिस्ट व रूट हब" else "Pre-Trip Checklist & Route Hub",
                    onClick = {
                        hubInitialTab = 1
                        showHubSheet = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("transport_open_hub_button")
                )
            }
        }
    }

    if (showHubSheet && showSlotGrouping) {
        DriverOfflineGameAndCommunitySheet(
            mode = mode,
            totalBuses = totalBuses,
            totalStudents = totalStudents,
            orgId = orgId,
            routeLabel = routeLabel,
            initialTab = hubInitialTab,
            isDemoMode = isDemoMode,
            onDismiss = { showHubSheet = false }
        )
    }
}
