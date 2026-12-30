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
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import com.example.ui.design.TextActionButton
import com.example.ui.design.UiPreferencesStore
import java.util.UUID
import kotlinx.coroutines.launch
import com.example.ui.i18n.transportUiStr
import com.example.ui.i18n.transportUiFmt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriverVehicleLogSheet(
    onDismiss: () -> Unit,
    busLabel: String = "",
    orgId: String = "",
    startOdometerKm: String = "",
    isDemoMode: Boolean = false
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val driverDisplayName = com.example.ui.design.LocalDriverDisplayName.current.ifBlank { "Driver" }
    val coroutineScope = rememberCoroutineScope()
    var entries by remember { mutableStateOf(UiPreferencesStore.loadVehicleLogEntries(context)) }
    var category by remember { mutableStateOf("FUEL") }
    var filterCat by remember { mutableStateOf("ALL") }
    var odometerText by remember(startOdometerKm) { mutableStateOf(startOdometerKm) }
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var dispatchSyncedStatus by remember { mutableStateOf<Pair<StatusTone, String>?>(null) }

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
                Triple("MAINTENANCE", R.string.vehicle_log_cat_incident, Icons.Rounded.Build),
                Triple("TOLL", R.string.vehicle_log_cat_fuel, Icons.Rounded.DirectionsCar)
            ).forEach { (code, labelRes, icon) ->
                val chipText = when (code) {
                    "MAINTENANCE" -> transportUiStr(strings.isHindi, "मरम्मत", "Maintenance")
                    "TOLL" -> transportUiStr(strings.isHindi, "टोल / पार्किंग", "Toll")
                    else -> strings.str(labelRes)
                }
                val isSel = category == code
                val selText = strings.str(R.string.a11y_state_selected)
                val notSelText = strings.str(R.string.a11y_state_not_selected)
                FilterChip(
                    selected = isSel,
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
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { stateDescription = if (isSel) selText else notSelText }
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

        val saveLogAction: () -> Unit = {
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
            dispatchSyncedStatus = StatusTone.SUCCESS to transportUiStr(strings.isHindi, "वाहन लॉग सहेजा गया।", "Vehicle log saved.")
        }
        val shareLogAction: () -> Unit = {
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
                .onFailure {
                    dispatchSyncedStatus = StatusTone.ERROR to transportUiStr(strings.isHindi, "शेयर करने के लिए कोई ऐप उपलब्ध नहीं है।", "No app available to share report.")
                }
        }
        val canSaveLog = odometerText.isNotBlank() || amountText.isNotBlank() || noteText.isNotBlank()
        if (LocalDensity.current.fontScale >= 1.3f) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
            ) {
                PrimaryButton(
                    text = strings.str(R.string.vehicle_log_save),
                    onClick = saveLogAction,
                    enabled = canSaveLog,
                    leadingIcon = Icons.Rounded.Save,
                    modifier = Modifier
                        .fillMaxWidth()
                        .appTestTag("driver_log_save_button")
                )
                if (entries.isNotEmpty()) {
                    SecondaryButton(
                        text = strings.str(R.string.vehicle_log_share),
                        onClick = shareLogAction,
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
                    onClick = saveLogAction,
                    enabled = canSaveLog,
                    leadingIcon = Icons.Rounded.Save,
                    modifier = Modifier
                        .weight(1f)
                        .appTestTag("driver_log_save_button")
                )
                if (entries.isNotEmpty()) {
                    SecondaryButton(
                        text = strings.str(R.string.vehicle_log_share),
                        onClick = shareLogAction,
                        leadingIcon = Icons.Rounded.Share,
                        modifier = Modifier
                            .weight(1f)
                            .appTestTag("driver_log_share_button")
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
                        text = transportUiFmt(strings.isHindi, "कुल लॉग: {0}", "Total Logs: {0}", entries.size),
                        tone = StatusTone.INFO
                    )
                    StatusChip(
                        text = transportUiFmt(strings.isHindi, "ईंधन लॉग: {0}", "Fuel Logs: {0}", fuelCount),
                        tone = StatusTone.SUCCESS
                    )
                    if (incidentCount > 0) {
                        StatusChip(
                            text = transportUiFmt(strings.isHindi, "घटनाएँ: {0}", "Incidents: {0}", incidentCount),
                            tone = StatusTone.WARNING
                        )
                    }
                    if (!latestOdo.isNullOrBlank()) {
                        StatusChip(
                            text = "Odo: $latestOdo km",
                            tone = StatusTone.NEUTRAL
                        )
                    }
                    if (analytics.totalFuelLitres > 0.0) {
                        StatusChip(
                            text = transportUiFmt(strings.isHindi, "ईंधन: {0} ली", "Fuel: {0} L", String.format(Locale.US, "%.1f", analytics.totalFuelLitres)),
                            tone = StatusTone.INFO
                        )
                    }
                    if (analytics.totalFuelRupees > 0.0) {
                        StatusChip(
                            text = transportUiFmt(strings.isHindi, "ईंधन खर्च: ₹{0}", "Fuel Cost: ₹{0}", String.format(Locale.US, "%.0f", analytics.totalFuelRupees)),
                            tone = StatusTone.INFO
                        )
                    }
                    if (analytics.kmSpan > 0) {
                        StatusChip(
                            text = transportUiFmt(strings.isHindi, "दूरी: {0} किमी", "Span: {0} km", analytics.kmSpan),
                            tone = StatusTone.SUCCESS
                        )
                    }
                    analytics.estimatedKmPerLitre?.let { eff ->
                        StatusChip(
                            text = transportUiFmt(strings.isHindi, "माइलेज: {0} किमी/ली", "Mileage: {0} km/L", String.format(Locale.US, "%.2f", eff)),
                            tone = StatusTone.SUCCESS
                        )
                    }
                    if (analytics.maintenanceTotal > 0.0) {
                        StatusChip(
                            text = transportUiFmt(strings.isHindi, "मरम्मत: ₹{0}", "Maint: ₹{0}", String.format(Locale.US, "%.0f", analytics.maintenanceTotal)),
                            tone = StatusTone.WARNING
                        )
                    }
                    if (analytics.tollTotal > 0.0) {
                        StatusChip(
                            text = transportUiFmt(strings.isHindi, "टोल: ₹{0}", "Toll: ₹{0}", String.format(Locale.US, "%.0f", analytics.tollTotal)),
                            tone = StatusTone.NEUTRAL
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
            ) {
                val selText = strings.str(R.string.a11y_state_selected)
                val notSelText = strings.str(R.string.a11y_state_not_selected)
                listOf("ALL", "FUEL", "ODO", "MAINTENANCE", "TOLL", "INCIDENT").forEach { tabCat ->
                    val label = when (tabCat) {
                        "ALL" -> strings.str(R.string.filter_all)
                        "FUEL" -> strings.str(R.string.vehicle_log_cat_fuel)
                        "ODO" -> strings.str(R.string.vehicle_log_cat_odo)
                        "MAINTENANCE" -> transportUiStr(strings.isHindi, "मरम्मत", "Maintenance")
                        "TOLL" -> transportUiStr(strings.isHindi, "टोल", "Toll")
                        else -> strings.str(R.string.vehicle_log_cat_incident)
                    }
                    val isSel = filterCat == tabCat
                    FilterChip(
                        selected = isSel,
                        onClick = { filterCat = tabCat },
                        label = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { stateDescription = if (isSel) selText else notSelText }
                    )
                }
            }
            val visibleEntries = if (filterCat == "ALL") entries else entries.filter { it.category == filterCat }
            var showAllEntries by remember(filterCat) { mutableStateOf(false) }
            if (visibleEntries.isEmpty()) {
                Text(
                    text = transportUiStr(strings.isHindi, "इस श्रेणी में अभी कोई वाहन लॉग नहीं है।", "No vehicle logs found for this category."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)) {
                val shown = if (showAllEntries) visibleEntries else visibleEntries.take(8)
                shown.forEachIndexed { idx, rec ->
                    val catDisplay = when (rec.category.uppercase(Locale.US)) {
                        "FUEL" -> strings.str(R.string.vehicle_log_cat_fuel)
                        "ODO" -> strings.str(R.string.vehicle_log_cat_odo)
                        "MAINTENANCE" -> transportUiStr(strings.isHindi, "मरम्मत", "Maintenance")
                        "TOLL" -> transportUiStr(strings.isHindi, "टोल", "Toll")
                        "INCIDENT" -> strings.str(R.string.vehicle_log_cat_incident)
                        else -> rec.category
                    }
                    InfoCard(modifier = Modifier.appTestTag("driver_log_list_item_$idx")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = DesignSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                StatusChip(
                                    text = catDisplay,
                                    tone = if (rec.category == "INCIDENT") StatusTone.WARNING else StatusTone.INFO
                                )
                                Text(
                                    text = rec.timestampIso,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                            }
                            IconButton(
                                onClick = {
                                    UiPreferencesStore.removeVehicleLogEntry(context, rec.id)
                                    entries = UiPreferencesStore.loadVehicleLogEntries(context)
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = transportUiStr(strings.isHindi, "लॉग हटाएँ", "Delete entry")
                                )
                            }
                        }
                        val odoPrefix = transportUiStr(strings.isHindi, "ओडो", "Odo")
                        val detail = listOfNotNull(
                            rec.odometerKm.takeIf { it.isNotBlank() }?.let { "$odoPrefix: $it km" },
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
                if (visibleEntries.size > 8) {
                    TextActionButton(
                        text = if (showAllEntries) {
                            transportUiStr(strings.isHindi, "कम दिखाएँ", "Show less")
                        } else {
                            transportUiFmt(strings.isHindi, "सभी {0} लॉग दिखाएँ", "Show all {0} entries", visibleEntries.size)
                        },
                        onClick = { showAllEntries = !showAllEntries },
                        modifier = Modifier.appTestTag("driver_log_show_all_toggle")
                    )
                }
            }
            var showMoreActions by remember { mutableStateOf(false) }
            InfoCard(modifier = Modifier.appTestTag("driver_log_export_tools_card")) {
                TextActionButton(
                    text = if (showMoreActions) {
                        transportUiStr(strings.isHindi, "एक्सपोर्ट व हैंडओवर विकल्प छिपाएँ", "Hide Export & Handover Tools")
                    } else {
                        transportUiStr(strings.isHindi, "एक्सपोर्ट, CSV व शिफ्ट हैंडओवर", "Export, CSV & Shift Handover")
                    },
                    onClick = { showMoreActions = !showMoreActions },
                    modifier = Modifier.appTestTag("driver_log_more_actions_toggle")
                )
                if (showMoreActions) {
                    SecondaryButton(
                        text = transportUiStr(strings.isHindi, "खर्च सारांश शेयर करें", "Share Expense Summary"),
                        leadingIcon = Icons.Rounded.Share,
                        onClick = {
                            val report = VehicleLogAnalytics.buildExpenseReport(busLabel, entries, isHindi = strings.isHindi)
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "$busLabel Vehicle Expense Summary")
                                putExtra(Intent.EXTRA_TEXT, report)
                            }
                            runCatching { context.startActivity(Intent.createChooser(intent, null)) }
                                .onFailure {
                                    dispatchSyncedStatus = StatusTone.ERROR to transportUiStr(strings.isHindi, "शेयर करने के लिए कोई ऐप उपलब्ध नहीं है।", "No app available to share expense summary.")
                                }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("driver_log_expense_report_button")
                    )
                    SecondaryButton(
                        text = transportUiStr(strings.isHindi, "CSV एक्सपोर्ट / शेयर", "Export CSV"),
                        leadingIcon = Icons.Rounded.Share,
                        onClick = {
                            val csv = VehicleLogAnalytics.buildCsvReport(busLabel, entries)
                            val intent = runCatching {
                                val dir = java.io.File(context.cacheDir, "exports").apply { mkdirs() }
                                val safeName = busLabel.replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').ifBlank { "vehicle" }
                                val file = java.io.File(dir, "${safeName}_vehicle_log.csv")
                                file.writeText(csv, Charsets.UTF_8)
                                val uri = androidx.core.content.FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    file
                                )
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/csv"
                                    putExtra(Intent.EXTRA_SUBJECT, "$busLabel Vehicle Log CSV")
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    clipData = android.content.ClipData.newRawUri("Vehicle Log CSV", uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                            }.getOrElse {
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/csv"
                                    putExtra(Intent.EXTRA_SUBJECT, "$busLabel Vehicle Log CSV")
                                    putExtra(Intent.EXTRA_TEXT, csv)
                                }
                            }
                            runCatching { context.startActivity(Intent.createChooser(intent, null)) }
                                .onFailure {
                                    dispatchSyncedStatus = StatusTone.ERROR to transportUiStr(strings.isHindi, "शेयर ऐप उपलब्ध नहीं है।", "No app available to share CSV.")
                                }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("driver_log_csv_button")
                    )
                    SecondaryButton(
                        text = strings.str(R.string.vehicle_log_shift_handover),
                        leadingIcon = Icons.Rounded.Share,
                        onClick = {
                            val handoverText = VehicleLogAnalytics.buildShiftHandoverReport(
                                busLabel = busLabel,
                                mode = UiPreferencesStore.getTransportServiceMode(context),
                                entries = entries,
                                startOdometerKm = startOdometerKm,
                                isHindi = strings.isHindi
                            )
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "$busLabel Shift Handover")
                                putExtra(Intent.EXTRA_TEXT, handoverText)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(intent, strings.str(R.string.vehicle_log_shift_handover)))
                            }.onFailure {
                                dispatchSyncedStatus = StatusTone.ERROR to transportUiStr(strings.isHindi, "शेयर करने के लिए कोई ऐप उपलब्ध नहीं है।", "No app available to share shift handover.")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .appTestTag("driver_log_shift_handover_button")
                    )
                    if (!isDemoMode && orgId.isNotBlank() && entries.isNotEmpty()) {
                        val latest = entries.first()
                        SecondaryButton(
                            text = transportUiStr(strings.isHindi, "नवीनतम लॉग स्कूल डेस्क को भेजें", "Send Latest Log to School Dispatch"),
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
                                        driverName = driverDisplayName,
                                        message = summaryMsg,
                                        context = context
                                    ).onSuccess {
                                        dispatchSyncedStatus = StatusTone.SUCCESS to transportUiStr(strings.isHindi, "स्कूल डेस्क को भेजा गया।", "Sent to School Dispatch!")
                                    }.onFailure { err ->
                                        val reason = err.message ?: transportUiStr(strings.isHindi, "ऑफ़लाइन", "Offline")
                                        dispatchSyncedStatus = StatusTone.ERROR to transportUiFmt(
                                            strings.isHindi,
                                            "भेजा नहीं जा सका: {0}",
                                            "Send failed: {0}",
                                            reason
                                        )
                                    }
                                }
                            },
                            leadingIcon = Icons.AutoMirrored.Rounded.Send,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    dispatchSyncedStatus?.let { (tone, msg) ->
                        StatusChip(text = msg, tone = tone)
                    }
                }
            }
        }
        }
    }
}
