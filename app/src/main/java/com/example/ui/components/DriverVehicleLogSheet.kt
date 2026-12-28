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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BusLiveRepository
import com.example.domain.IstDateClassifier
import com.example.domain.VehicleLogAnalytics
import com.example.ui.LocalAppStrings
import java.util.Locale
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
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriverVehicleLogSheet(
    onDismiss: () -> Unit,
    busLabel: String = "",
    orgId: String = "",
    startOdometerKm: String = ""
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val coroutineScope = rememberCoroutineScope()
    var entries by remember { mutableStateOf(UiPreferencesStore.loadVehicleLogEntries(context)) }
    var category by remember { mutableStateOf("FUEL") }
    var filterCat by remember { mutableStateOf("ALL") }
    var odometerText by remember { mutableStateOf(startOdometerKm) }
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var dispatchSyncedStatus by remember { mutableStateOf<String?>(null) }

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
                Triple("INCIDENT", R.string.vehicle_log_cat_incident, Icons.Rounded.WarningAmber),
                Triple("MAINTENANCE", R.string.vehicle_log_cat_incident, Icons.Rounded.Speed),
                Triple("TOLL", R.string.vehicle_log_cat_fuel, Icons.Rounded.LocalGasStation)
            ).forEach { (code, labelRes, icon) ->
                val chipText = when (code) {
                    "MAINTENANCE" -> if (strings.isHindi) "मरम्मत" else "Maintenance"
                    "TOLL" -> if (strings.isHindi) "टोल / पार्किंग" else "Toll"
                    else -> strings.str(labelRes)
                }
                FilterChip(
                    selected = category == code,
                    onClick = { category = code },
                    label = {
                        Text(
                            text = chipText,
                            maxLines = 2,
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

        if (LocalDensity.current.fontScale >= 1.3f) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
            ) {
                FormField(
                    value = odometerText,
                    onValueChange = { odometerText = it.filter(Char::isDigit).take(7) },
                    label = strings.str(R.string.vehicle_log_odometer_label),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("driver_log_odo_input")
                )
                FormField(
                    value = amountText,
                    onValueChange = { amountText = it.take(24) },
                    label = strings.str(R.string.vehicle_log_amount_label),
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("driver_log_amount_input")
                )
            }
        } else {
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
        }

        FormField(
            value = noteText,
            onValueChange = { noteText = it.take(120) },
            label = strings.str(R.string.vehicle_log_note_label),
            modifier = Modifier
                .fillMaxWidth()
                .appTestTag("driver_log_note_input")
        )

        if (LocalDensity.current.fontScale >= 1.3f) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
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
                        .fillMaxWidth()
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("driver_log_share_button")
                    )
                }
            }
        } else {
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
            val analytics = remember(entries) { VehicleLogAnalytics.summarize(entries) }
            InfoCard(modifier = Modifier.appTestTag("driver_log_analytics_card")) {
                Text(
                    text = strings.str(R.string.vehicle_log_analytics_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                ) {
                    StatusChip(
                        text = "Fuel Total: ${String.format(Locale.US, "%.1f", analytics.totalFuelLitresOrRupees)}",
                        tone = StatusTone.INFO
                    )
                    if (analytics.kmSpan > 0) {
                        StatusChip(
                            text = "Span: ${analytics.kmSpan} km",
                            tone = StatusTone.SUCCESS
                        )
                    }
                    analytics.estimatedKmPerUnit?.let { eff ->
                        StatusChip(
                            text = "Avg: ${String.format(Locale.US, "%.2f", eff)} km/u",
                            tone = StatusTone.SUCCESS
                        )
                    }
                    if (analytics.maintenanceTotal > 0.0) {
                        StatusChip(
                            text = "Maint: ₹${String.format(Locale.US, "%.0f", analytics.maintenanceTotal)}",
                            tone = StatusTone.WARNING
                        )
                    }
                    if (analytics.tollTotal > 0.0) {
                        StatusChip(
                            text = "Toll: ₹${String.format(Locale.US, "%.0f", analytics.tollTotal)}",
                            tone = StatusTone.NEUTRAL
                        )
                    }
                }
                SecondaryButton(
                    text = if (strings.isHindi) "खर्च सारांश शेयर करें" else "Share Expense Summary",
                    leadingIcon = Icons.Rounded.Share,
                    onClick = {
                        val report = VehicleLogAnalytics.buildExpenseReport(busLabel, entries)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "$busLabel Vehicle Expense Summary")
                            putExtra(Intent.EXTRA_TEXT, report)
                        }
                        runCatching { context.startActivity(Intent.createChooser(intent, null)) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("driver_log_expense_report_button")
                )
                SecondaryButton(
                    text = strings.str(R.string.vehicle_log_shift_handover),
                    leadingIcon = Icons.Rounded.Share,
                    onClick = {
                        val handoverText = VehicleLogAnalytics.buildShiftHandoverReport(
                            busLabel = busLabel,
                            mode = UiPreferencesStore.getTransportServiceMode(context),
                            entries = entries,
                            startOdometerKm = startOdometerKm
                        )
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "$busLabel Shift Handover")
                            putExtra(Intent.EXTRA_TEXT, handoverText)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(intent, strings.str(R.string.vehicle_log_shift_handover)))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("driver_log_shift_handover_button")
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            if (orgId.isNotBlank() && entries.isNotEmpty()) {
                val latest = entries.first()
                SecondaryButton(
                    text = if (strings.isHindi) "नवीनतम लॉग स्कूल डेस्क को भेजें" else "Send Latest Log to School Dispatch",
                    onClick = {
                        val summaryMsg = listOfNotNull(
                            "[${latest.category}]",
                            latest.odometerKm.takeIf { it.isNotBlank() }?.let { "Odo ${it}km" },
                            latest.fuelOrAmount.takeIf { it.isNotBlank() },
                            latest.note.takeIf { it.isNotBlank() }
                        ).joinToString(" · ")
                        coroutineScope.launch {
                            BusLiveRepository.publishDispatchMessage(
                                orgId = orgId,
                                routeTag = busLabel.ifBlank { "Bus" },
                                driverName = "Driver",
                                message = summaryMsg
                            ).onSuccess {
                                dispatchSyncedStatus = if (strings.isHindi) "स्कूल डेस्क को भेजा गया।" else "Sent to School Dispatch!"
                            }
                        }
                    },
                    leadingIcon = Icons.AutoMirrored.Rounded.Send,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            dispatchSyncedStatus?.let { msg ->
                StatusChip(text = msg, tone = StatusTone.SUCCESS)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
            ) {
                listOf("ALL", "FUEL", "ODO", "MAINTENANCE", "TOLL", "INCIDENT").forEach { tabCat ->
                    FilterChip(
                        selected = filterCat == tabCat,
                        onClick = { filterCat = tabCat },
                        label = { Text(tabCat) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            val visibleEntries = if (filterCat == "ALL") entries else entries.filter { it.category == filterCat }
            Column(verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)) {
                visibleEntries.take(8).forEachIndexed { idx, rec ->
                    InfoCard(modifier = Modifier.appTestTag("driver_log_list_item_$idx")) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            StatusChip(
                                text = rec.category,
                                tone = if (rec.category == "INCIDENT") StatusTone.WARNING else StatusTone.INFO,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            ) {
                                Text(
                                    text = rec.timestampIso,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                IconButton(
                                    onClick = {
                                        UiPreferencesStore.removeVehicleLogEntry(context, rec.id)
                                        entries = UiPreferencesStore.loadVehicleLogEntries(context)
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = strings.str(R.string.action_close)
                                    )
                                }
                            }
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
