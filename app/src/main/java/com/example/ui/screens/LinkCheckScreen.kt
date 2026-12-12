package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppConfigState
import com.example.data.DriverUiDataState
import com.example.domain.IstDateClassifier
import com.example.domain.SystemTimeProvider
import com.example.domain.TimeProvider
import com.example.model.BusSummary
import com.example.ui.DriverSessionInfo
import com.example.ui.LocalAppStrings
import com.example.ui.components.TransportBackdrop
import com.example.ui.components.TransportCard
import com.example.ui.components.appTestTag

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkCheckScreen(
    session: DriverSessionInfo,
    dataState: DriverUiDataState,
    selectedBus: BusSummary?,
    config: AppConfigState,
    onBack: () -> Unit,
    timeProvider: TimeProvider = SystemTimeProvider,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val diag = dataState.diagnostics
    val nowMs = timeProvider.nowMs()
    val lastSync = IstDateClassifier.formatLastUpdated(diag.lastUpdatedMs, nowMs)
    val dbId = context.getString(R.string.firestore_database_id)

    TransportBackdrop(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Text(
                            text = strings.str(R.string.link_check_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .appTestTag("link_check_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.str(R.string.action_back)
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .appTestTag("link_check_screen"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    TransportCard {
                        Text(
                            text = "Session & Sync",
                            style = MaterialTheme.typography.titleMedium
                        )
                        DiagRow("Signed-in UID tail", session.uidTail)
                        DiagRow("Data source", diag.dataSourceKind.name)
                        DiagRow("Named Firestore DB", dbId.takeLast(12))
                        DiagRow("Listener state", diag.state.name)
                        DiagRow("Buses found", dataState.buses.size.toString())
                        DiagRow("Selected bus", selectedBus?.busKey ?: "None")
                        DiagRow("Payload approx bytes", "${diag.approxPayloadBytes} B")
                        if (selectedBus != null) {
                            DiagRow(
                                "Selected counts",
                                "${selectedBus.routes.size} routes / ${selectedBus.totalStops} stops / ${selectedBus.totalStudents} students"
                            )
                        }
                        DiagRow("Last updated (IST)", lastSync.formattedTextEn)
                        DiagRow("From offline cache", diag.isFromCache.toString())
                    }
                }

                item {
                    TransportCard {
                        Text(
                            text = "Flags & Protection",
                            style = MaterialTheme.typography.titleMedium
                        )
                        DiagRow("use_firestore_data_source", config.useFirestoreDataSource.toString())
                        DiagRow("app_check_enabled", config.appCheckEnabled.toString())
                        DiagRow("App Check state", config.appCheckState.name)
                        DiagRow("Remote Config status", config.remoteConfigStatus.name)
                    }
                }

                if (!diag.errorCode.isNullOrBlank() || !diag.errorMessage.isNullOrBlank()) {
                    item {
                        TransportCard(modifier = Modifier.appTestTag("link_check_error_card")) {
                            Text(
                                text = "Last Error",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            DiagRow("Error code", diag.errorCode ?: "NONE")
                            Text(
                                text = diag.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                item {
                    TransportCard(modifier = Modifier.appTestTag("link_check_warnings_card")) {
                        Text(
                            text = "Parse Warnings (${diag.parseWarnings.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (diag.parseWarnings.isEmpty()) {
                            Text(
                                text = "No parse warnings",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            diag.parseWarnings.forEachIndexed { idx, warning ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                    )
                                }
                                Text(
                                    text = warning,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
