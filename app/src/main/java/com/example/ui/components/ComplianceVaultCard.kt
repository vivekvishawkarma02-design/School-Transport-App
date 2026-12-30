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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.ui.i18n.transportUiFmt
import com.example.ui.i18n.transportUiStr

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
                        counts.expiredCount > 0 -> StatusTone.ERROR
                        counts.expiringSoonCount > 0 -> StatusTone.WARNING
                        counts.validCount > 0 -> StatusTone.SUCCESS
                        else -> StatusTone.NEUTRAL
                    }
                )
            }
            val complianceProgress = if (counts.totalDocs > 0) {
                (counts.validCount.toFloat() / counts.totalDocs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            LinearProgressIndicator(
                progress = { complianceProgress },
                modifier = Modifier.fillMaxWidth()
            )
            if (counts.expiredCount > 0 || counts.expiringSoonCount > 0) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (counts.expiredCount > 0) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = transportUiFmt(strings.isHindi, "{0} दस्तावेज़ समाप्त · {1} शीघ्र नवीनीकरण योग्य", "{0} expired · {1} expiring soon — notify office", counts.expiredCount, counts.expiringSoonCount),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (counts.expiredCount > 0) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.padding(com.example.ui.design.DesignSpacing.xs)
                    )
                }
            }

            VehicleCheckType.entries.forEach { type ->
                val item: VehicleCheckDisplay? = vChecks[type]
                ComplianceDocRow(
                    label = when (type) {
                        VehicleCheckType.INSURANCE -> strings.str(R.string.doc_insurance)
                        VehicleCheckType.FITNESS -> strings.str(R.string.doc_fitness)
                        VehicleCheckType.PUC -> strings.str(R.string.doc_puc)
                        VehicleCheckType.PERMIT -> strings.str(R.string.doc_permit)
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
                        DriverCheckType.LICENSE -> strings.str(R.string.doc_driver_license)
                        DriverCheckType.MEDICAL -> strings.str(R.string.doc_driver_medical)
                        DriverCheckType.POLICE_VERIFICATION -> strings.str(R.string.doc_driver_police)
                        DriverCheckType.TRAINING -> strings.str(R.string.doc_driver_training)
                    },
                    formattedDate = item?.formattedDate,
                    severity = item?.severity,
                    daysDelta = item?.daysDelta
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = com.example.ui.design.DesignSpacing.xs))
            var shareError by remember { mutableStateOf(false) }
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
                    shareError = runCatching {
                        context.startActivity(Intent.createChooser(intent, strings.str(R.string.compliance_share_report)))
                    }.isFailure
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .appTestTag("compliance_share_button")
            )
            if (shareError) {
                StatusChip(
                    text = transportUiStr(strings.isHindi, "शेयर करने के लिए कोई ऐप उपलब्ध नहीं है।", "No app available to share report."),
                    tone = StatusTone.ERROR
                )
            }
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
        ExpirySeverity.EXPIRED -> StatusTone.ERROR
        ExpirySeverity.EXPIRING_SOON -> StatusTone.WARNING
        ExpirySeverity.VALID -> StatusTone.SUCCESS
        null -> StatusTone.NEUTRAL
    }
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = com.example.ui.design.DesignSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(com.example.ui.design.DesignSpacing.xs)
    ) {
        Column {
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
