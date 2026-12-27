package com.example.ui.components

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.IstDateClassifier
import com.example.ui.LocalAppStrings
import com.example.ui.design.AppBottomSheet
import com.example.ui.design.DesignSpacing
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.UiPreferencesStore
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriverVehicleLogSheet(
    onDismiss: () -> Unit,
    busLabel: String = ""
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    var entries by remember { mutableStateOf(UiPreferencesStore.loadVehicleLogEntries(context)) }
    var category by remember { mutableStateOf("FUEL") }
    var odometerText by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    AppBottomSheet(
        onDismissRequest = onDismiss,
        title = strings.str(R.string.vehicle_log_title),
        subtitle = strings.str(R.string.vehicle_log_subtitle),
        modifier = Modifier.appTestTag("driver_vehicle_log_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
        ) {
            listOf(
                Triple("FUEL", R.string.vehicle_log_cat_fuel, Icons.Rounded.LocalGasStation),
                Triple("ODO", R.string.vehicle_log_cat_odo, Icons.Rounded.Speed),
                Triple("INCIDENT", R.string.vehicle_log_cat_incident, Icons.Rounded.WarningAmber)
            ).forEach { (code, labelRes, icon) ->
                FilterChip(
                    selected = category == code,
                    onClick = { category = code },
                    label = {
                        Text(
                            text = strings.str(labelRes),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(imageVector = icon, contentDescription = null /* decorative */)
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            FormField(
                value = odometerText,
                onValueChange = { odometerText = it.filter(Char::isDigit).take(7) },
                label = strings.str(R.string.vehicle_log_odometer_label),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .weight(1f)
                    .appTestTag("driver_log_odo_input")
            )
            FormField(
                value = amountText,
                onValueChange = { amountText = it.take(24) },
                label = strings.str(R.string.vehicle_log_amount_label),
                modifier = Modifier
                    .weight(1f)
                    .appTestTag("driver_log_amount_input")
            )
        }

        FormField(
            value = noteText,
            onValueChange = { noteText = it.take(120) },
            label = strings.str(R.string.vehicle_log_note_label),
            modifier = Modifier
                .fillMaxWidth()
                .appTestTag("driver_log_note_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            PrimaryButton(
                text = strings.str(R.string.vehicle_log_save),
                onClick = {
                    val now = System.currentTimeMillis()
                    val stamp = "${IstDateClassifier.todayIst(now).toIsoString()} ${IstDateClassifier.formatIstTime(now)}"
                    val rec = UiPreferencesStore.DriverVehicleLogEntry(
                        id = UUID.randomUUID().toString().take(8),
                        timestampIso = stamp,
                        category = category,
                        odometerKm = odometerText,
                        fuelOrAmount = amountText,
                        note = noteText
                    )
                    UiPreferencesStore.addVehicleLogEntry(context, rec)
                    entries = UiPreferencesStore.loadVehicleLogEntries(context)
                    odometerText = ""
                    amountText = ""
                    noteText = ""
                },
                enabled = odometerText.isNotBlank() || amountText.isNotBlank() || noteText.isNotBlank(),
                leadingIcon = Icons.Rounded.Save,
                modifier = Modifier
                    .weight(1f)
                    .appTestTag("driver_log_save_button")
            )
            if (entries.isNotEmpty()) {
                SecondaryButton(
                    text = strings.str(R.string.vehicle_log_share),
                    onClick = {
                        val report = buildString {
                            if (busLabel.isNotBlank()) appendLine(busLabel)
                            entries.take(10).forEach { e ->
                                append("- [${e.category}] ${e.timestampIso}")
                                if (e.odometerKm.isNotBlank()) append(" | Odo: ${e.odometerKm} km")
                                if (e.fuelOrAmount.isNotBlank()) append(" | ${e.fuelOrAmount}")
                                if (e.note.isNotBlank()) append(" | ${e.note}")
                                appendLine()
                            }
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, report)
                        }
                        runCatching { context.startActivity(Intent.createChooser(intent, strings.str(R.string.vehicle_log_share))) }
                    },
                    leadingIcon = Icons.Rounded.Share,
                    modifier = Modifier.appTestTag("driver_log_share_button")
                )
            }
        }

        if (entries.isEmpty()) {
            Text(
                text = strings.str(R.string.vehicle_log_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = DesignSpacing.xs)
            )
        } else {
            val fuelCount = entries.count { it.category == "FUEL" }
            val incidentCount = entries.count { it.category == "INCIDENT" }
            val latestOdo = entries.firstOrNull { it.odometerKm.isNotBlank() }?.odometerKm
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
            ) {
                StatusChip(
                    text = if (strings.isHindi) "कुल लॉग: ${entries.size}" else "Total Logs: ${entries.size}",
                    tone = StatusTone.INFO
                )
                StatusChip(
                    text = if (strings.isHindi) "ईंधन: $fuelCount" else "Fuel: $fuelCount",
                    tone = StatusTone.SUCCESS
                )
                if (incidentCount > 0) {
                    StatusChip(
                        text = if (strings.isHindi) "घटनाएँ: $incidentCount" else "Incidents: $incidentCount",
                        tone = StatusTone.WARNING
                    )
                }
                if (!latestOdo.isNullOrBlank()) {
                    StatusChip(
                        text = "Odo: $latestOdo km",
                        tone = StatusTone.NEUTRAL
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            Column(verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)) {
                entries.take(5).forEachIndexed { idx, rec ->
                    InfoCard(modifier = Modifier.appTestTag("driver_log_list_item_$idx")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusChip(
                                text = rec.category,
                                tone = if (rec.category == "INCIDENT") StatusTone.WARNING else StatusTone.INFO
                            )
                            Text(
                                text = rec.timestampIso,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val detail = listOfNotNull(
                            rec.odometerKm.takeIf { it.isNotBlank() }?.let { "Odo: $it km" },
                            rec.fuelOrAmount.takeIf { it.isNotBlank() },
                            rec.note.takeIf { it.isNotBlank() }
                        ).joinToString(" • ")
                        if (detail.isNotBlank()) {
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
        }
    }
}
