package com.example.data

import com.example.domain.IstDateClassifier

data class SupportReportInput(
    val versionName: String,
    val versionCode: Int,
    val sdkInt: Int,
    val manufacturer: String,
    val model: String,
    val languageCode: String,
    val isDemoMode: Boolean,
    val uidTail: String,
    val busCount: Int,
    val hasSelectedBus: Boolean,
    val selectedBusStatus: String,
    val tripPhase: String,
    val tripMode: String,
    val tripPingsSent: Int,
    val dailyPingsSent: Int,
    val pendingBoardingCount: Int,
    val failedBoardingCount: Int,
    val pendingTripCount: Int,
    val trimmedOfflineCount: Int = 0,
    val appCheckState: String,
    val remoteConfigStatus: String,
    val hasFineLocation: Boolean,
    val hasNotificationPermission: Boolean,
    val isIgnoringBatteryOptimizations: Boolean,
    val isAccessPaused: Boolean,
    val lastAccessErrorCode: String?,
    val isNetworkOnline: Boolean,
    val maskedErrors: List<MaskedErrorEntry>,
    val nowMs: Long
)

/**
 * Builds a concise, strictly non-PII diagnostic snapshot for Settings -> Help ("Report a problem").
 * Never includes full UIDs, emails, phone numbers, orgId/busKey/childKey, student names, or GPS coords.
 */
object SupportReportBuilder {

    fun build(input: SupportReportInput): String {
        val safeUidTail = input.uidTail.filter { it.isLetterOrDigit() }.takeLast(4).ifBlank { "none" }
        val generatedDate = IstDateClassifier.epochMsToIstDate(input.nowMs).toIsoString()
        val generatedTime = IstDateClassifier.formatIstTime(input.nowMs)
        val rawLines = mutableListOf<String>()

        rawLines += "School Transport Diagnostic Report"
        rawLines += "Generated: $generatedDate $generatedTime"
        rawLines += "App: ${input.versionName} (${input.versionCode})"
        rawLines += "Device: ${input.manufacturer} ${input.model} / Android API ${input.sdkInt}"
        rawLines += "Language: ${input.languageCode.ifBlank { "system" }}"
        rawLines += "Mode: ${if (input.isDemoMode) "DEMO" else "LIVE"}"
        rawLines += "Session: tail-$safeUidTail"
        rawLines += "Network: ${if (input.isNetworkOnline) "ONLINE" else "OFFLINE"}"
        rawLines += "Buses: ${input.busCount} (selected=${input.hasSelectedBus}, status=${input.selectedBusStatus})"
        rawLines += "Trip: phase=${input.tripPhase}, mode=${input.tripMode}, tripPings=${input.tripPingsSent}, dayPings=${input.dailyPingsSent}"
        rawLines += "Queues: boardingPending=${input.pendingBoardingCount}, boardingFailed=${input.failedBoardingCount}, tripsPending=${input.pendingTripCount}, trimmed=${input.trimmedOfflineCount}"
        rawLines += "Config: appCheck=${input.appCheckState}, remoteConfig=${input.remoteConfigStatus}"
        rawLines += "Permissions: fineLocation=${input.hasFineLocation}, notifications=${input.hasNotificationPermission}, batteryUnrestricted=${input.isIgnoringBatteryOptimizations}"
        val accessCode = input.lastAccessErrorCode?.takeIf { it.isNotBlank() } ?: "none"
        rawLines += "Access: paused=${input.isAccessPaused}, lastCode=$accessCode"

        val recentErrors = input.maskedErrors.takeLast(MaskedErrorDiagnosticsStore.MAX_ENTRIES)
        rawLines += "Recent masked errors (${recentErrors.size}):"
        if (recentErrors.isEmpty()) {
            rawLines += "- none"
        } else {
            for (entry in recentErrors.reversed()) {
                val tsLabel = formatTimestamp(entry.timestampMs)
                rawLines += "- [$tsLabel] ${entry.operation} | ${entry.pathPattern} | ${entry.errorCode}"
            }
        }

        return rawLines.joinToString("\n") { line -> LogScrubber.scrub(line) }
    }

    private fun formatTimestamp(epochMs: Long): String {
        if (epochMs <= 0L) return "unknown-time"
        val dateIso = IstDateClassifier.epochMsToIstDate(epochMs).toIsoString()
        val timeIst = IstDateClassifier.formatIstTime(epochMs)
        return "$dateIso $timeIst"
    }
}
