package com.example.ui.components

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.example.R
import com.example.domain.DriverCheckDisplay
import com.example.domain.DriverCheckType
import com.example.domain.DriverChecksClassifier
import com.example.domain.ExpirySeverity
import com.example.domain.VehicleCheckDisplay
import com.example.domain.VehicleCheckType
import com.example.domain.VehicleExpiryClassifier
import com.example.model.BusSummary
import com.example.model.DriverChecks
import com.example.model.VehicleChecks
import com.example.ui.LocalAppStrings
import com.example.ui.design.InfoCard
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone

data class ComplianceOverviewCounts(
    val totalDocs: Int = 8,
    val validCount: Int = 0,
    val expiringSoonCount: Int = 0,
    val expiredCount: Int = 0,
    val unsetCount: Int = 8
)

object ComplianceVaultHelper {

    fun summarize(
        vehicleChecks: VehicleChecks?,
        driverChecks: DriverChecks?,
        nowMs: Long
    ): ComplianceOverviewCounts {
        val vList = VehicleExpiryClassifier.classifyAll(vehicleChecks, nowMs)
        val dList = DriverChecksClassifier.classifyAll(driverChecks, nowMs)
        val severities = vList.map { it.severity } + dList.map { it.severity }
        val configured = severities.size
        return ComplianceOverviewCounts(
            totalDocs = 8,
            validCount = severities.count { it == ExpirySeverity.VALID },
            expiringSoonCount = severities.count { it == ExpirySeverity.EXPIRING_SOON },
            expiredCount = severities.count { it == ExpirySeverity.EXPIRED },
            unsetCount = (8 - configured).coerceAtLeast(0)
        )
    }

    fun buildShareComplianceReport(
        busLabel: String,
        vehicleChecks: VehicleChecks?,
        driverChecks: DriverChecks?,
        nowMs: Long
    ): String {
        val vMap = VehicleExpiryClassifier.classifyAll(vehicleChecks, nowMs).associateBy { it.type }
        val dMap = DriverChecksClassifier.classifyAll(driverChecks, nowMs).associateBy { it.type }
        val counts = summarize(vehicleChecks, driverChecks, nowMs)
        return buildString {
            appendLine("=== FLEET & DRIVER COMPLIANCE REPORT ===")
            appendLine("Vehicle: ${busLabel.ifBlank { "School Bus" }}")
            appendLine(
                "Summary: ${counts.validCount} valid | ${counts.expiringSoonCount} expiring <=30d | ${counts.expiredCount} expired | ${counts.unsetCount} not set"
            )
            appendLine("-- Vehicle Documents --")
            VehicleCheckType.entries.forEach { t ->
                val item = vMap[t]
                appendLine("  ${t.name}: ${item?.formattedDate ?: "Not Set"} (${item?.severity?.name ?: "UNSET"})")
            }
            appendLine("-- Driver Documents --")
            DriverCheckType.entries.forEach { t ->
                val item = dMap[t]
                appendLine("  ${t.name}: ${item?.formattedDate ?: "Not Set"} (${item?.severity?.name ?: "UNSET"})")
            }
        }.trim()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComplianceVaultCard(
    bus: BusSummary,
    nowMs: Long,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val busLabel = bus.busName.ifBlank { bus.busNumber.ifBlank { bus.busKey } }
    val vChecks = VehicleExpiryClassifier.classifyAll(bus.vehicleChecks, nowMs).associateBy { it.type }
    val dChecks = DriverChecksClassifier.classifyAll(bus.driverChecks, nowMs).associateBy { it.type }
    val counts = ComplianceVaultHelper.summarize(bus.vehicleChecks, bus.driverChecks, nowMs)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(com.example.ui.design.DesignSpacing.md)
    ) {
        InfoCard(modifier = Modifier.appTestTag("vehicle_checks_card")) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(com.example.ui.design.DesignSpacing.xs)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(com.example.ui.design.DesignSpacing.xs)
                ) {
                    Icon(
                        imageVector = if (counts.expiredCount > 0) Icons.Rounded.WarningAmber else Icons.Rounded.VerifiedUser,
                        contentDescription = null, // decorative
                        tint = if (counts.expiredCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = strings.str(R.string.compliance_vault_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                StatusChip(
                    text = "${counts.validCount}/${counts.totalDocs} OK",
                    tone = when {
                        counts.expiredCount > 0 -> StatusTone.DANGER
                        counts.expiringSoonCount > 0 -> StatusTone.WARNING
                        counts.validCount > 0 -> StatusTone.SUCCESS
                        else -> StatusTone.NEUTRAL
                    }
                )
            }

            VehicleCheckType.entries.forEach { type ->
                val item: VehicleCheckDisplay? = vChecks[type]
                ComplianceDocRow(
                    label = when (type) {
                        VehicleCheckType.INSURANCE -> strings.str(R.string.check_insurance)
                        VehicleCheckType.FITNESS -> strings.str(R.string.check_fitness)
                        VehicleCheckType.PUC -> strings.str(R.string.check_puc)
                        VehicleCheckType.PERMIT -> strings.str(R.string.check_permit)
                    },
                    formattedDate = item?.formattedDate,
                    severity = item?.severity,
                    daysDelta = item?.daysDelta
                )
            }
        }

        InfoCard(modifier = Modifier.appTestTag("driver_checks_card")) {
            Text(
                text = strings.str(R.string.driver_checks_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            DriverCheckType.entries.forEach { type ->
                val item: DriverCheckDisplay? = dChecks[type]
                ComplianceDocRow(
                    label = when (type) {
                        DriverCheckType.LICENSE -> strings.str(R.string.driver_check_license)
                        DriverCheckType.MEDICAL -> strings.str(R.string.driver_check_medical)
                        DriverCheckType.POLICE_VERIFICATION -> strings.str(R.string.driver_check_police)
                        DriverCheckType.TRAINING -> strings.str(R.string.driver_check_training)
                    },
                    formattedDate = item?.formattedDate,
                    severity = item?.severity,
                    daysDelta = item?.daysDelta
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = com.example.ui.design.DesignSpacing.xs))
            SecondaryButton(
                text = strings.str(R.string.compliance_share_report),
                leadingIcon = Icons.Rounded.Share,
                onClick = {
                    val report = ComplianceVaultHelper.buildShareComplianceReport(
                        busLabel = busLabel,
                        vehicleChecks = bus.vehicleChecks,
                        driverChecks = bus.driverChecks,
                        nowMs = nowMs
                    )
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "$busLabel Compliance Vault")
                        putExtra(Intent.EXTRA_TEXT, report)
                    }
                    runCatching { context.startActivity(Intent.createChooser(intent, strings.str(R.string.compliance_share_report))) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .appTestTag("compliance_share_button")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComplianceDocRow(
    label: String,
    formattedDate: String?,
    severity: ExpirySeverity?,
    daysDelta: Int?
) {
    val strings = LocalAppStrings.current
    val statusText = when {
        severity == null || daysDelta == null -> strings.str(R.string.compliance_not_set)
        severity == ExpirySeverity.EXPIRED -> strings.str(R.string.compliance_expired_days_fmt, kotlin.math.abs(daysDelta))
        severity == ExpirySeverity.EXPIRING_SOON -> strings.str(R.string.compliance_expiring_days_fmt, daysDelta)
        else -> strings.str(R.string.compliance_valid_days_fmt, daysDelta)
    }
    val tone = when (severity) {
        ExpirySeverity.EXPIRED -> StatusTone.DANGER
        ExpirySeverity.EXPIRING_SOON -> StatusTone.WARNING
        ExpirySeverity.VALID -> StatusTone.SUCCESS
        null -> StatusTone.NEUTRAL
    }
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = com.example.ui.design.DesignSpacing.xxs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(com.example.ui.design.DesignSpacing.xs)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!formattedDate.isNullOrBlank()) {
                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        StatusChip(text = statusText, tone = tone)
    }
}
