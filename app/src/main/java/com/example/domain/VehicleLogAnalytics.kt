package com.example.domain

import com.example.ui.design.UiPreferencesStore
import java.util.Locale
import com.example.ui.i18n.transportUiStr

data class VehicleLogSummary(
    val totalFuelLitresOrRupees: Double = 0.0,
    val totalFuelLitres: Double = 0.0,
    val totalFuelRupees: Double = 0.0,
    val fuelEntriesCount: Int = 0,
    val minOdometerKm: Int? = null,
    val maxOdometerKm: Int? = null,
    val kmSpan: Int = 0,
    val estimatedKmPerUnit: Double? = null,
    val estimatedKmPerLitre: Double? = null,
    val incidentCount: Int = 0,
    val maintenanceTotal: Double = 0.0,
    val tollTotal: Double = 0.0,
    val totalExpenseAmount: Double = 0.0
)

/**
 * Pure domain aggregator for driver fuel entries (supporting unit suffixes such as "20L" and "₹500"),
 * odometer span, estimated km/L, maintenance/toll expenses, CSV export, and Shift Handover summaries.
 */
object VehicleLogAnalytics {

    private val numberRegex = Regex("""(\d+(?:\.\d+)?)""")
    private val litrePairRegex = Regex("""(\d+(?:\.\d+)?)\s*(?:l|ltr|ltrs|litre|litres|liter|liters)\b""", RegexOption.IGNORE_CASE)
    private val rupeePrefixRegex = Regex("""(?:₹|\brs\.?|\binr)\s*(\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    private val rupeeSuffixRegex = Regex("""(\d+(?:\.\d+)?)\s*(?:₹|\brs\.?|\binr)\b""", RegexOption.IGNORE_CASE)

    data class ParsedAmount(
        val value: Double,
        val isLitres: Boolean,
        val isRupees: Boolean,
        val litres: Double = if (isLitres) value else 0.0,
        val rupees: Double = if (isRupees) value else 0.0,
    )

    fun parseAmount(raw: String, category: String): ParsedAmount {
        val cleaned = raw.trim().replace(",", "")
        if (cleaned.isEmpty()) return ParsedAmount(0.0, isLitres = false, isRupees = false)
        val litreMatch = litrePairRegex.find(cleaned)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
        val rupeeMatch = (rupeePrefixRegex.find(cleaned) ?: rupeeSuffixRegex.find(cleaned))
            ?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
        if (litreMatch != null || rupeeMatch != null) {
            return ParsedAmount(
                value = rupeeMatch ?: litreMatch ?: 0.0,
                isLitres = litreMatch != null,
                isRupees = rupeeMatch != null,
                litres = litreMatch ?: 0.0,
                rupees = rupeeMatch ?: 0.0,
            )
        }
        val match = numberRegex.find(cleaned) ?: return ParsedAmount(0.0, isLitres = false, isRupees = false)
        val num = match.groupValues[1].toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val cat = category.uppercase(Locale.US)
        return when {
            cat == "MAINTENANCE" || cat == "TOLL" -> ParsedAmount(num, isLitres = false, isRupees = true)
            cat == "FUEL" && num <= 200.0 -> ParsedAmount(num, isLitres = true, isRupees = false)
            cat == "FUEL" -> ParsedAmount(num, isLitres = false, isRupees = true)
            else -> ParsedAmount(num, isLitres = false, isRupees = false)
        }
    }

    fun summarize(entries: List<UiPreferencesStore.DriverVehicleLogEntry>): VehicleLogSummary {
        var fuelLitres = 0.0
        var fuelRupees = 0.0
        var fuelAnySum = 0.0
        var fuelCount = 0
        var maintenanceSum = 0.0
        var tollSum = 0.0
        var incidents = 0
        val odos = mutableListOf<Int>()

        for (entry in entries) {
            val parsed = parseAmount(entry.fuelOrAmount, entry.category)
            when (entry.category.uppercase(Locale.US)) {
                "FUEL" -> {
                    if (parsed.litres > 0.0 || parsed.rupees > 0.0 || parsed.value > 0.0) {
                        fuelAnySum += if (parsed.litres > 0.0) parsed.litres else parsed.value
                        fuelCount++
                        fuelLitres += parsed.litres
                        fuelRupees += parsed.rupees
                    }
                }
                "MAINTENANCE" -> maintenanceSum += parsed.value
                "TOLL" -> tollSum += parsed.value
                "INCIDENT" -> incidents++
            }
            val odoNum = parseAmount(entry.odometerKm, "ODO").value.toInt()
            if (odoNum > 0) {
                odos += odoNum
            }
        }

        val minOdo = odos.minOrNull()
        val maxOdo = odos.maxOrNull()
        val span = if (minOdo != null && maxOdo != null && maxOdo >= minOdo) maxOdo - minOdo else 0
        val kmPerUnit = if (span > 0 && fuelAnySum > 0.0) span.toDouble() / fuelAnySum else null
        val kmPerLitre = if (span > 0 && fuelLitres > 0.0) span.toDouble() / fuelLitres else null

        return VehicleLogSummary(
            totalFuelLitresOrRupees = fuelAnySum,
            totalFuelLitres = fuelLitres,
            totalFuelRupees = fuelRupees,
            fuelEntriesCount = fuelCount,
            minOdometerKm = minOdo,
            maxOdometerKm = maxOdo,
            kmSpan = span,
            estimatedKmPerUnit = kmPerUnit,
            estimatedKmPerLitre = kmPerLitre,
            incidentCount = incidents,
            maintenanceTotal = maintenanceSum,
            tollTotal = tollSum,
            totalExpenseAmount = fuelRupees + maintenanceSum + tollSum
        )
    }

    fun buildExpenseReport(
        busLabel: String,
        entries: List<UiPreferencesStore.DriverVehicleLogEntry>,
        isHindi: Boolean = false
    ): String {
        val summary = summarize(entries)
        return buildString {
            appendLine(transportUiStr(isHindi, "=== वाहन खर्च सारांश ===", "=== VEHICLE EXPENSE SUMMARY ==="))
            appendLine("${transportUiStr(isHindi, "वाहन", "Vehicle")}: ${busLabel.ifBlank { "School Shuttle" }}")
            appendLine("${transportUiStr(isHindi, "प्रविष्टियाँ", "Entries")}: ${entries.size} | ${transportUiStr(isHindi, "दूरी अंतर", "Km Span")}: ${summary.kmSpan} km")
            if (summary.totalFuelLitres > 0.0) {
                appendLine("${transportUiStr(isHindi, "ईंधन (लीटर)", "Fuel (Litres)")}: ${String.format(Locale.US, "%.1f L", summary.totalFuelLitres)}")
            }
            if (summary.totalFuelRupees > 0.0) {
                appendLine("${transportUiStr(isHindi, "ईंधन (राशि)", "Fuel (Cost)")}: ₹${String.format(Locale.US, "%.0f", summary.totalFuelRupees)}")
            }
            summary.estimatedKmPerLitre?.let { eff ->
                appendLine("${transportUiStr(isHindi, "माइलेज", "Mileage")}: ${String.format(Locale.US, "%.2f km/L", eff)}")
            }
            appendLine("${transportUiStr(isHindi, "मरम्मत", "Maintenance")}: ₹${String.format(Locale.US, "%.0f", summary.maintenanceTotal)}")
            appendLine("${transportUiStr(isHindi, "टोल / पार्किंग", "Toll/Parking")}: ₹${String.format(Locale.US, "%.0f", summary.tollTotal)}")
            appendLine("${transportUiStr(isHindi, "कुल खर्च राशि", "Combined Rupee Total")}: ₹${String.format(Locale.US, "%.0f", summary.totalExpenseAmount)}")
            if (summary.incidentCount > 0) {
                appendLine("${transportUiStr(isHindi, "दर्ज घटनाएँ", "Incidents Flagged")}: ${summary.incidentCount}")
            }
        }.trim()
    }

    fun buildShiftHandoverReport(
        busLabel: String,
        mode: TransportServiceMode,
        entries: List<UiPreferencesStore.DriverVehicleLogEntry>,
        startOdometerKm: String = "",
        isHindi: Boolean = false
    ): String {
        val summary = summarize(entries)
        return buildString {
            appendLine(transportUiStr(isHindi, "=== शिफ्ट हैंडओवर रिपोर्ट ===", "=== SHIFT HANDOVER REPORT ==="))
            appendLine("${transportUiStr(isHindi, "वाहन", "Vehicle")}: ${busLabel.ifBlank { "School Shuttle" }} (${transportUiStr(isHindi, mode.labelHi, mode.labelEn)})")
            if (startOdometerKm.isNotBlank()) {
                appendLine("${transportUiStr(isHindi, "प्रारंभिक ओडोमीटर", "Pre-Trip Start Odometer")}: ${startOdometerKm.trim()} km")
            }
            if (summary.minOdometerKm != null && summary.maxOdometerKm != null) {
                appendLine("${transportUiStr(isHindi, "ओडोमीटर अंतर", "Odometer Span")}: ${summary.minOdometerKm} -> ${summary.maxOdometerKm} km (${summary.kmSpan} km)")
            }
            if (summary.totalFuelLitres > 0.0) {
                appendLine("${transportUiStr(isHindi, "ईंधन (लीटर)", "Fuel Litres")}: ${String.format(Locale.US, "%.1f L", summary.totalFuelLitres)} (${summary.fuelEntriesCount})")
            }
            if (summary.totalFuelRupees > 0.0) {
                appendLine("${transportUiStr(isHindi, "ईंधन खर्च", "Fuel Cost")}: ₹${String.format(Locale.US, "%.0f", summary.totalFuelRupees)}")
            }
            summary.estimatedKmPerLitre?.let { eff ->
                appendLine("${transportUiStr(isHindi, "अनुमानित माइलेज", "Estimated Mileage")}: ${String.format(Locale.US, "%.2f km/L", eff)}")
            }
            appendLine("${transportUiStr(isHindi, "दर्ज घटनाएँ", "Incidents Flagged")}: ${summary.incidentCount}")
            entries.take(5).forEach { e ->
                val odoPart = e.odometerKm.takeIf { it.isNotBlank() }?.let { " | Odo: ${it}km" }.orEmpty()
                val amtPart = e.fuelOrAmount.takeIf { it.isNotBlank() }?.let { " | $it" }.orEmpty()
                appendLine("- [${e.category}]$odoPart$amtPart ${e.note}".trim())
            }
        }.trim()
    }

    fun buildCsvReport(
        busLabel: String,
        entries: List<UiPreferencesStore.DriverVehicleLogEntry>
    ): String {
        fun esc(raw: String): String {
            val trimmedStart = raw.trimStart()
            val needsNeutralize = (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@', '\t', '\r', '\n')) ||
                (trimmedStart.isNotEmpty() && trimmedStart[0] in charArrayOf('=', '+', '-', '@'))
            val safeFormula = if (needsNeutralize) "'$raw" else raw
            return "\"${safeFormula.replace("\"", "\"\"")}\""
        }
        return buildString {
            append('\uFEFF')
            appendLine("Vehicle,Timestamp,Category,OdometerKm,FuelOrAmount,Note")
            entries.forEach { e ->
                appendLine(
                    listOf(
                        esc(busLabel.ifBlank { "Bus" }),
                        esc(e.timestampIso),
                        esc(e.category),
                        esc(e.odometerKm),
                        esc(e.fuelOrAmount),
                        esc(e.note)
                    ).joinToString(",")
                )
            }
        }.trimEnd('\r', '\n')
    }
}
