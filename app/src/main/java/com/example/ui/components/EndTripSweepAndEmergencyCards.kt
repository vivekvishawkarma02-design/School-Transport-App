package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.DelayReasonPreset
import com.example.domain.PostTripSweepState
import com.example.domain.SafetyReadinessSnapshot
import com.example.domain.StopEtaAndSafetyEngine
import com.example.ui.LocalAppStrings
import com.example.ui.design.DesignSpacing
import com.example.ui.design.InfoCard
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PostTripChildSweepCard(
    sweepState: PostTripSweepState,
    onSweepChange: (PostTripSweepState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    InfoCard(modifier = modifier.appTestTag("post_trip_child_sweep_card")) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
            ) {
                Icon(
                    imageVector = if (sweepState.isComplete) Icons.Rounded.CheckCircle else Icons.Rounded.Security,
                    contentDescription = null, // decorative
                    tint = if (sweepState.isComplete) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
                Text(
                    text = if (strings.isHindi) "पोस्ट-ट्रिप चाइल्ड सेफ्टी स्वीप" else "Post-Trip Child Safety Sweep",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StatusChip(
                text = if (sweepState.isComplete) {
                    if (strings.isHindi) "सत्यापित 4/4" else "Verified 4/4"
                } else {
                    "${sweepState.completedCount}/4"
                },
                tone = if (sweepState.isComplete) StatusTone.SUCCESS else StatusTone.WARNING,
            )
        }
        Text(
            text = if (strings.isHindi) {
                "ट्रिप बंद करने के बाद हर पंक्ति जांचें ताकि कोई बच्चा बस में न रह जाए।"
            } else {
                "Walk rear-to-front after the last stop to confirm no child or bag is left inside."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val checks = listOf(
            Triple(
                if (strings.isHindi) "पिछली सभी सीटें जाँची गईं" else "Back & rear seats checked clear",
                sweepState.backSeatsClear,
            ) { checked: Boolean -> sweepState.copy(backSeatsClear = checked) },
            Triple(
                if (strings.isHindi) "सीटों के नीचे खाली है" else "Under-seat rows checked clear",
                sweepState.underSeatsClear,
            ) { checked: Boolean -> sweepState.copy(underSeatsClear = checked) },
            Triple(
                if (strings.isHindi) "कोई सोता बच्चा नहीं है" else "Sleeping-child check complete",
                sweepState.sleepingChildChecked,
            ) { checked: Boolean -> sweepState.copy(sleepingChildChecked = checked) },
            Triple(
                if (strings.isHindi) "दरवाज़े व खिड़कियाँ बंद हैं" else "Doors & windows secured",
                sweepState.doorsWindowsSecured,
            ) { checked: Boolean -> sweepState.copy(doorsWindowsSecured = checked) },
        )
        checks.forEach { (label, checked, updater) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable {
                        val updated = updater(!checked)
                        onSweepChange(
                            updated.copy(verifiedAtMs = if (updated.isComplete) System.currentTimeMillis() else 0L)
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { next ->
                        val updated = updater(next)
                        onSweepChange(
                            updated.copy(verifiedAtMs = if (updated.isComplete) System.currentTimeMillis() else 0L)
                        )
                    },
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickDelayBroadcastCard(
    stopsRemaining: Int,
    distanceKm: Double?,
    isBusy: Boolean,
    onSendPreset: (DelayReasonPreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val etaMin = remember(stopsRemaining, distanceKm) {
        StopEtaAndSafetyEngine.estimateRemainingMinutes(stopsRemaining, distanceKm)
    }
    var lastSentPreset by remember { mutableStateOf<DelayReasonPreset?>(null) }

    InfoCard(modifier = modifier.appTestTag("running_quick_delay_card")) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null, // decorative
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = if (strings.isHindi) "त्वरित देरी सूचना व ETA" else "Quick Delay Broadcast & ETA",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            StatusChip(
                text = StopEtaAndSafetyEngine.formatEtaChip(etaMin, strings.isHindi),
                tone = StatusTone.INFO,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
        ) {
            DelayReasonPreset.entries.forEach { preset ->
                FilterChip(
                    selected = lastSentPreset == preset,
                    enabled = !isBusy,
                    onClick = {
                        lastSentPreset = preset
                        onSendPreset(preset)
                    },
                    label = {
                        Text(
                            text = if (strings.isHindi) preset.labelHi else preset.labelEn,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmergencyHelplinesPocketCard(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    InfoCard(modifier = modifier.appTestTag("emergency_helplines_pocket_card")) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
        ) {
            Icon(
                imageVector = Icons.Rounded.Call,
                contentDescription = null, // decorative
                tint = MaterialTheme.colorScheme.error,
            )
            Text(
                text = if (strings.isHindi) "आपातकालीन हेल्पलाइन (ऑफ़लाइन)" else "Emergency Helplines (Offline)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = if (strings.isHindi) {
                "पहले वाहन सुरक्षित स्थान पर रोकें, हैज़र्ड लाइट जलाएँ, और ज़रूरत होने पर सीधे कॉल करें।"
            } else {
                "Pull over safely, switch on hazard lights, keep children seated, and dial emergency help if needed."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
        ) {
            StopEtaAndSafetyEngine.emergencyHelplines.forEach { line ->
                FilterChip(
                    selected = false,
                    onClick = {
                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse(line.dialUri))
                        runCatching { context.startActivity(intent) }
                    },
                    leadingIcon = {
                        Icon(imageVector = Icons.Rounded.Call, contentDescription = null /* decorative */)
                    },
                    label = {
                        Text(
                            text = if (strings.isHindi) line.labelHi else "${line.labelEn} (${line.number})",
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriverSafetyReadinessCard(
    snapshot: SafetyReadinessSnapshot,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val safePct = snapshot.scorePct.coerceIn(0, 100)
    InfoCard(modifier = modifier.appTestTag("driver_safety_readiness_card")) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null, // decorative
                    tint = if (snapshot.isAllReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                )
                Text(
                    text = if (strings.isHindi) "वाहन व ट्रिप सुरक्षा तैयारी" else "Safety & Trip Readiness",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StatusChip(
                text = "$safePct%",
                tone = if (snapshot.isAllReady) StatusTone.SUCCESS else if (safePct >= 60) StatusTone.INFO else StatusTone.WARNING,
            )
        }
        LinearProgressIndicator(
            progress = { safePct / 100f },
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
        ) {
            StatusChip(
                text = when {
                    snapshot.checksTotal == 0 -> if (strings.isHindi) "कागज़ात जोड़ना शेष" else "Checks Unset"
                    strings.isHindi -> "कागज़ात: ${snapshot.checksReady}/${snapshot.checksTotal}"
                    else -> "Checks: ${snapshot.checksReady}/${snapshot.checksTotal}"
                },
                tone = when {
                    snapshot.checksTotal == 0 -> StatusTone.NEUTRAL
                    snapshot.checksReady == snapshot.checksTotal -> StatusTone.SUCCESS
                    else -> StatusTone.WARNING
                },
            )
            StatusChip(
                text = if (snapshot.hasAssignedRoute) {
                    if (strings.isHindi) "${snapshot.stopsCount} स्टॉप सक्रिय" else "${snapshot.stopsCount} stops active"
                } else {
                    if (strings.isHindi) "रूट लंबित" else "No route assigned"
                },
                tone = if (snapshot.hasAssignedRoute) StatusTone.INFO else StatusTone.WARNING,
            )
            StatusChip(
                text = if (snapshot.sweepComplete) {
                    if (strings.isHindi) "स्वीप पूर्ण (4/4)" else "Sweep Done (4/4)"
                } else {
                    if (strings.isHindi) "स्वीप लंबित" else "Sweep Pending"
                },
                tone = if (snapshot.sweepComplete) StatusTone.SUCCESS else StatusTone.NEUTRAL,
            )
        }
    }
}
