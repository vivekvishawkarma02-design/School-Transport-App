package com.example.domain

import com.example.ui.design.UiPreferencesStore
import java.util.Locale

data class VehicleLogSummary(
    val totalFuelLitresOrRupees: Double = 0.0,
    val fuelEntriesCount: Int = 0,
    val minOdometerKm: Int? = null,
    val maxOdometerKm: Int? = null,
    val kmSpan: Int = 0,
    val estimatedKmPerUnit: Double? = null,
    val incidentCount: Int = 0,
    val maintenanceTotal: Double = 0.0,
    val tollTotal: Double = 0.0,
    val totalExpenseAmount: Double = 0.0
)

/**
 * Pure domain aggregator for driver fuel entries, odometer span, estimated km/unit,
 * maintenance/toll expenses, and plain-text Shift Handover summaries shared with the school office.
 */
object VehicleLogAnalytics {

    fun summarize(entries: List<UiPreferencesStore.DriverVehicleLogEntry>): VehicleLogSummary {
        var fuelSum = 0.0
        var fuelCount = 0
        var maintenanceSum = 0.0
        var tollSum = 0.0
        var incidents = 0
        val odos = mutableListOf<Int>()

        for (entry in entries) {
            val amount = entry.fuelOrAmount.trim().replace(",", "").toDoubleOrNull()?.takeIf { it > 0.0 } ?: 0.0
            when (entry.category.uppercase(Locale.US)) {
                "FUEL" -> {
                    if (amount > 0.0) {
                        fuelSum += amount
                        fuelCount++
                    }
                }
                "MAINTENANCE" -> maintenanceSum += amount
                "TOLL" -> tollSum += amount
                "INCIDENT" -> incidents++
            }
            val odo = entry.odometerKm.trim().replace(",", "").toDoubleOrNull()?.toInt()
            if (odo != null && odo > 0) {
                odos += odo
            }
        }

        val minOdo = odos.minOrNull()
        val maxOdo = odos.maxOrNull()
        val span = if (minOdo != null && maxOdo != null && maxOdo >= minOdo) maxOdo - minOdo else 0
        val kmPerUnit = if (span > 0 && fuelSum > 0.0) span.toDouble() / fuelSum else null

        return VehicleLogSummary(
            totalFuelLitresOrRupees = fuelSum,
            fuelEntriesCount = fuelCount,
            minOdometerKm = minOdo,
            maxOdometerKm = maxOdo,
            kmSpan = span,
            estimatedKmPerUnit = kmPerUnit,
            incidentCount = incidents,
            maintenanceTotal = maintenanceSum,
            tollTotal = tollSum,
            totalExpenseAmount = fuelSum + maintenanceSum + tollSum
        )
    }

    fun buildExpenseReport(
        busLabel: String,
        entries: List<UiPreferencesStore.DriverVehicleLogEntry>
    ): String {
        val summary = summarize(entries)
        return buildString {
            appendLine("=== VEHICLE EXPENSE SUMMARY ===")
            appendLine("Vehicle: ${busLabel.ifBlank { "School Shuttle" }}")
            appendLine("Entries: ${entries.size} | Km Span: ${summary.kmSpan} km")
            appendLine("Fuel: ${String.format(Locale.US, "%.1f", summary.totalFuelLitresOrRupees)}")
            appendLine("Maintenance: ${String.format(Locale.US, "%.1f", summary.maintenanceTotal)}")
            appendLine("Toll/Parking: ${String.format(Locale.US, "%.1f", summary.tollTotal)}")
            appendLine("Combined Total: ${String.format(Locale.US, "%.1f", summary.totalExpenseAmount)}")
            if (summary.incidentCount > 0) {
                appendLine("Incidents Flagged: ${summary.incidentCount}")
            }
        }.trim()
    }

    fun buildShiftHandoverReport(
        busLabel: String,
        mode: TransportServiceMode,
        entries: List<UiPreferencesStore.DriverVehicleLogEntry>,
        startOdometerKm: String = ""
    ): String {
        val summary = summarize(entries)
        return buildString {
            appendLine("=== SHIFT HANDOVER REPORT ===")
            appendLine("Vehicle: ${busLabel.ifBlank { "School Shuttle" }} (${mode.labelEn})")
            if (startOdometerKm.isNotBlank()) {
                appendLine("Pre-Trip Start Odometer: ${startOdometerKm.trim()} km")
            }
            if (summary.minOdometerKm != null && summary.maxOdometerKm != null) {
                appendLine("Odometer Span: ${summary.minOdometerKm} -> ${summary.maxOdometerKm} km (${summary.kmSpan} km)")
            }
            appendLine(
                "Fuel Logged: ${String.format(Locale.US, "%.1f", summary.totalFuelLitresOrRupees)} (${summary.fuelEntriesCount} entries)"
            )
            summary.estimatedKmPerUnit?.let { eff ->
                appendLine("Avg Run / Fuel Unit: ${String.format(Locale.US, "%.2f", eff)} km/unit")
            }
            appendLine("Incidents Flagged: ${summary.incidentCount}")
            entries.take(5).forEach { e ->
                val odoPart = e.odometerKm.takeIf { it.isNotBlank() }?.let { " | Odo: ${it}km" }.orEmpty()
                val amtPart = e.fuelOrAmount.takeIf { it.isNotBlank() }?.let { " | Qty/Rs: $it" }.orEmpty()
                appendLine("- [${e.category}]$odoPart$amtPart ${e.note}".trim())
            }
        }.trim()
    }
}
