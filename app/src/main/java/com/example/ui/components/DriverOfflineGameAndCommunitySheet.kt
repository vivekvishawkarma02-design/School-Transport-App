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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.DriverRouteGameAndCommunityEngine
import com.example.domain.TransportServiceMode
import com.example.ui.LocalAppStrings
import com.example.ui.design.AppBottomSheet
import com.example.ui.design.DesignSpacing
import com.example.ui.design.FormField
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.UiPreferencesStore

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriverOfflineGameAndCommunitySheet(
    mode: TransportServiceMode,
    totalBuses: Int,
    totalStudents: Int,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    var activeTab by remember { mutableIntStateOf(0) }

    // Route Game state
    val questions = DriverRouteGameAndCommunityEngine.safetyQuestions
    var qIndex by remember { mutableIntStateOf(0) }
    val answers = remember { mutableStateMapOf<String, Int>() }
    var gameFinished by remember { mutableStateOf(false) }
    var bestScore by remember { mutableIntStateOf(UiPreferencesStore.getRouteGameBestScore(context)) }

    // Community & AI state
    val dispatchMessages = remember {
        mutableStateListOf(
            "Admin Desk: Keep morning boarding logs synced before 8:30 AM.",
            "Coordinator: Coaching batch drop timings updated in shuttle view."
        )
    }
    var msgDraft by remember { mutableStateOf("") }
    var aiQuery by remember { mutableStateOf("") }
    var aiReply by remember {
        mutableStateOf(
            DriverRouteGameAndCommunityEngine.answerRouteAssistant("", mode, totalBuses, totalStudents)
        )
    }
    var selectedLang by remember { mutableStateOf(UiPreferencesStore.getRegionalLangCode(context)) }

    AppBottomSheet(
        title = if (strings.isHindi) "वाहन गेम, कम्युनिटी व भाषा हब" else "Driver Route Game, Dispatch & Languages",
        onDismissRequest = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
            ) {
                listOf("Route Game", "Dispatch Chat", "AI & Video", "Languages").forEachIndexed { idx, label ->
                    FilterChip(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        label = { Text(label) },
                        leadingIcon = {
                            Icon(
                                imageVector = when (idx) {
                                    0 -> Icons.Rounded.DirectionsBus
                                    1 -> Icons.Rounded.Forum
                                    2 -> Icons.Rounded.AutoAwesome
                                    else -> Icons.Rounded.Translate
                                },
                                contentDescription = null // decorative
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            HorizontalDivider()

            when (activeTab) {
                0 -> {
                    StatusChip(
                        text = "Offline Safe · Best Score: $bestScore / ${questions.size}",
                        tone = StatusTone.INFO
                    )
                    if (gameFinished) {
                        val (correct, total) = DriverRouteGameAndCommunityEngine.scoreChallenge(answers)
                        Text(
                            text = "Trip Safety Challenge Score: $correct / $total",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        questions.forEach { q ->
                            Text(
                                text = "• ${q.category}: ${q.tip}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        SecondaryButton(
                            text = "Play Again",
                            leadingIcon = Icons.Rounded.Refresh,
                            onClick = {
                                answers.clear()
                                qIndex = 0
                                gameFinished = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        val q = questions[qIndex]
                        val sel = answers[q.id]
                        Text(
                            text = "Question ${qIndex + 1}/${questions.size} · ${q.category}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = q.question,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        q.options.forEachIndexed { idx, opt ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { answers[q.id] = idx },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = sel == idx, onClick = { answers[q.id] = idx })
                                Text(text = opt, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        if (sel != null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary) // decorative
                                Text(text = q.tip, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        PrimaryButton(
                            text = if (qIndex == questions.lastIndex) "Finish Challenge" else "Next Question",
                            onClick = {
                                if (qIndex == questions.lastIndex) {
                                    gameFinished = true
                                    val (correct, _) = DriverRouteGameAndCommunityEngine.scoreChallenge(answers)
                                    UiPreferencesStore.saveRouteGameBestScore(context, correct)
                                    bestScore = UiPreferencesStore.getRouteGameBestScore(context)
                                } else {
                                    qIndex++
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                1 -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                    ) {
                        listOf("Bus Departed", "Traffic Delay 10m", "Reached Campus").forEach { quick ->
                            FilterChip(
                                selected = false,
                                onClick = { dispatchMessages += "Driver: $quick" },
                                label = { Text(quick) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    dispatchMessages.takeLast(5).forEach { msg ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(DesignSpacing.sm)
                            )
                        }
                    }
                    FormField(
                        value = msgDraft,
                        onValueChange = { msgDraft = it.take(180) },
                        label = "Send message to Campus / Parent Dispatch",
                        singleLine = true
                    )
                    PrimaryButton(
                        text = "Send Update",
                        leadingIcon = Icons.AutoMirrored.Rounded.Send,
                        onClick = {
                            if (msgDraft.isNotBlank()) {
                                dispatchMessages += "Driver: ${msgDraft.trim()}"
                                msgDraft = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                2 -> {
                    FormField(
                        value = aiQuery,
                        onValueChange = { aiQuery = it.take(140) },
                        label = "Ask Route AI (offline queue, batch shuttle, safety)",
                        singleLine = true
                    )
                    PrimaryButton(
                        text = "Ask Route AI",
                        leadingIcon = Icons.Rounded.AutoAwesome,
                        onClick = {
                            aiReply = DriverRouteGameAndCommunityEngine.answerRouteAssistant(
                                aiQuery, mode, totalBuses, totalStudents
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    StatusChip(text = aiReply, tone = StatusTone.INFO)
                    SecondaryButton(
                        text = "Join Transport Dispatch Video Desk",
                        leadingIcon = Icons.Rounded.VideoCall,
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://meet.jit.si/StudySuite_TransportDispatch"))
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                else -> {
                    Text(
                        text = "Select regional preference (13 Indian languages supported):",
                        style = MaterialTheme.typography.bodySmall
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                    ) {
                        DriverRouteGameAndCommunityEngine.regionalLanguages.forEach { lang ->
                            FilterChip(
                                selected = selectedLang == lang.code,
                                onClick = {
                                    selectedLang = lang.code
                                    UiPreferencesStore.setRegionalLangCode(context, lang.code)
                                },
                                label = { Text(lang.nativeLabel) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
