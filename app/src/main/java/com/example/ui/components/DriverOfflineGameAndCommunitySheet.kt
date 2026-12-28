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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.BusLiveRepository
import com.example.data.TransportChecklistResource
import com.example.data.TransportSuiteCloudSync
import com.example.data.TransportSyncedPolicy
import com.example.data.TransportVideoRoom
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
import com.example.ui.design.TransportUiPattern
import com.example.ui.design.UiPreferencesStore
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriverOfflineGameAndCommunitySheet(
    mode: TransportServiceMode,
    totalBuses: Int,
    totalStudents: Int,
    orgId: String = "",
    routeLabel: String = "All Bus Routes",
    initialTab: Int = 1,
    isDemoMode: Boolean = false,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val coroutineScope = rememberCoroutineScope()
    var policy by remember(orgId) { mutableStateOf(TransportSyncedPolicy()) }
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
    val visibleTabIds = remember(policy) {
        buildList {
            if (policy.allowTransportOfflineGame) add(0)
            add(1)
            if (policy.allowTransportCommunityChat) add(2)
            if (policy.studyToolsEnabled) add(3)
            add(4)
        }
    }
    LaunchedEffect(visibleTabIds) {
        if (activeTab !in visibleTabIds) {
            activeTab = 1
        }
    }
    var checklists by remember(orgId) {
        mutableStateOf(
            listOf(
                TransportChecklistResource(
                    id = "seed_route_1",
                    title = "Pre-Trip 4-Point Safety Verification",
                    routeTag = routeLabel,
                    steps = listOf(
                        "Inspect brakes, tyres & emergency exit",
                        "Verify First-Aid kit & fire extinguisher",
                        "Confirm clean windshield & live GPS signal"
                    ),
                    authorName = "Transport Coordinator"
                )
            )
        )
    }
    var emergencyCirculars by remember(orgId) { mutableStateOf<List<TransportChecklistResource>>(emptyList()) }
    var checkedStepIds by remember { mutableStateOf(UiPreferencesStore.getCheckedChecklistIds(context)) }
    var videoRooms by remember { mutableStateOf<List<TransportVideoRoom>>(emptyList()) }

    // Route Game state
    val questions = DriverRouteGameAndCommunityEngine.safetyQuestions
    var qIndex by remember { mutableIntStateOf(0) }
    val answers = remember { mutableStateMapOf<String, Int>() }
    var gameFinished by remember { mutableStateOf(false) }
    var bestScore by remember { mutableIntStateOf(UiPreferencesStore.getRouteGameBestScore(context)) }

    // Community & AI state
    var dispatchMessages by remember {
        mutableStateOf(
            listOf(
                com.example.data.TransportDispatchMessage(
                    id = "seed_1",
                    channel = "transport",
                    authorName = "Admin Desk",
                    authorRole = "Admin",
                    groupTag = routeLabel,
                    message = "Keep morning boarding logs synced before 8:30 AM."
                ),
                com.example.data.TransportDispatchMessage(
                    id = "seed_2",
                    channel = "transport",
                    authorName = "Coordinator",
                    authorRole = "Staff",
                    groupTag = routeLabel,
                    message = "Coaching batch drop timings updated in shuttle view."
                )
            )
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
    var syncNotice by remember { mutableStateOf<Pair<StatusTone, String>?>(null) }

    LaunchedEffect(orgId, isDemoMode) {
        if (!isDemoMode && orgId.isNotBlank()) {
            var firstErr: String? = null
            TransportSuiteCloudSync.fetchSuitePolicy(orgId).onSuccess { remote ->
                policy = remote
                UiPreferencesStore.setSchoolDefaultUiPattern(context, TransportUiPattern.fromWire(remote.uiPattern))
            }.onFailure { if (firstErr == null) firstErr = it.message }
            TransportSuiteCloudSync.fetchDriverChecklists(orgId).onSuccess { remoteLists ->
                val circulars = remoteLists.filter {
                    it.kind.equals("CIRCULAR", ignoreCase = true) ||
                        it.kind.equals("STUDY_CARD", ignoreCase = true)
                }
                emergencyCirculars = circulars
                val onlyChecklists = remoteLists.filterNot {
                    it.kind.equals("CIRCULAR", ignoreCase = true) ||
                        it.kind.equals("STUDY_CARD", ignoreCase = true)
                }
                if (onlyChecklists.isNotEmpty()) checklists = onlyChecklists
            }.onFailure { if (firstErr == null) firstErr = it.message }
            TransportSuiteCloudSync.fetchDispatchMessages(orgId).onSuccess { remoteMsgs ->
                dispatchMessages = remoteMsgs
            }.onFailure { if (firstErr == null) firstErr = it.message }
            TransportSuiteCloudSync.fetchActiveVideoRooms(orgId).onSuccess { remoteRooms ->
                videoRooms = remoteRooms
            }.onFailure { if (firstErr == null) firstErr = it.message }
            if (firstErr != null) {
                syncNotice = StatusTone.WARNING to if (strings.isHindi) {
                    "क्लाउड सिंक अधूरा — स्थानीय डेटा दिख रहा है।"
                } else {
                    "Cloud sync unavailable — showing cached/offline items."
                }
            }
        }
    }

    AppBottomSheet(
        title = if (policy.allowTransportOfflineGame) {
            if (strings.isHindi) "वाहन गेम, चेकलिस्ट व डिस्पैच हब" else "Driver Game, Checklist, Dispatch & AI"
        } else {
            if (strings.isHindi) "प्री-ट्रिप चेकलिस्ट व रूट हब" else "Pre-Trip Checklist, Dispatch & AI"
        },
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            if (policy.announcementBanner.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = policy.announcementBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            syncNotice?.let { (tone, text) ->
                StatusChip(text = text, tone = tone)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
            ) {
                visibleTabIds.forEach { idx ->
                    val label = when (idx) {
                        0 -> if (strings.isHindi) "रूट गेम" else "Route Game"
                        1 -> if (strings.isHindi) "चेकलिस्ट" else "Checklist"
                        2 -> if (strings.isHindi) "डिस्पैच चैट" else "Dispatch Chat"
                        3 -> if (strings.isHindi) "AI व वीडियो" else "AI & Video"
                        else -> if (strings.isHindi) "भाषाएँ" else "Languages"
                    }
                    FilterChip(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        label = { Text(label) },
                        leadingIcon = {
                            Icon(
                                imageVector = when (idx) {
                                    0 -> Icons.Rounded.DirectionsBus
                                    1 -> Icons.Rounded.FactCheck
                                    2 -> Icons.Rounded.Forum
                                    3 -> Icons.Rounded.AutoAwesome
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
                    if (!policy.allowTransportOfflineGame) {
                        StatusChip(
                            text = if (strings.isHindi) "चालक ऐप में गेम बंद है।" else "Games are disabled in the Driver app.",
                            tone = StatusTone.INFO
                        )
                    } else {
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
                            text = if (strings.isHindi) "फिर से खेलें" else "Play Again",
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
                                Text(
                                    text = opt,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        if (sel != null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary) // decorative
                                Text(text = q.tip, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        PrimaryButton(
                            text = if (qIndex == questions.lastIndex) {
                                if (strings.isHindi) "चुनौती समाप्त करें" else "Finish Challenge"
                            } else {
                                if (strings.isHindi) "अगला प्रश्न" else "Next Question"
                            },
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
                }

                1 -> {
                    if (!policy.studyToolsEnabled) {
                        StatusChip(
                            text = "Pre-trip checklists paused by School Owner.",
                            tone = StatusTone.WARNING
                        )
                    } else {
                        checklists.take(4).forEach { cl ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(DesignSpacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                                ) {
                                    Text(
                                        text = "${cl.title} · ${cl.routeTag}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    cl.steps.forEachIndexed { sIdx, stepText ->
                                        val stepKey = "${cl.id}_$sIdx"
                                        val checked = stepKey in checkedStepIds
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .clickable {
                                                    UiPreferencesStore.toggleChecklistItem(context, stepKey)
                                                    checkedStepIds = UiPreferencesStore.getCheckedChecklistIds(context)
                                                },
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(
                                                checked = checked,
                                                onCheckedChange = {
                                                    UiPreferencesStore.toggleChecklistItem(context, stepKey)
                                                    checkedStepIds = UiPreferencesStore.getCheckedChecklistIds(context)
                                                }
                                            )
                                            Text(
                                                text = stepText,
                                                style = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    if (!policy.allowTransportCommunityChat) {
                        StatusChip(
                            text = "Dispatch chat restricted by School Owner.",
                            tone = StatusTone.WARNING
                        )
                    } else {
                        if (emergencyCirculars.isNotEmpty()) {
                            emergencyCirculars.take(2).forEach { circ ->
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(DesignSpacing.sm),
                                        verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                                    ) {
                                        StatusChip(text = "School Circular · ${circ.routeTag}", tone = StatusTone.WARNING)
                                        Text(text = circ.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                        Text(text = circ.body.ifBlank { circ.steps.joinToString("; ") }, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                        ) {
                            val quickChips = if (strings.isHindi) {
                                listOf("बस रवाना हुई", "ट्रैफिक देरी 10 मि.", "कैंपस पहुँची")
                            } else {
                                listOf("Bus Departed", "Traffic Delay 10m", "Reached Campus")
                            }
                            quickChips.forEach { quick ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        val msgId = "d_${System.currentTimeMillis()}"
                                        val localMsg = com.example.data.TransportDispatchMessage(
                                            id = msgId,
                                            channel = "transport",
                                            authorName = "Driver",
                                            authorRole = "Driver",
                                            groupTag = routeLabel,
                                            message = quick,
                                            createdAtMs = System.currentTimeMillis()
                                        )
                                        if (!isDemoMode && orgId.isNotBlank()) {
                                            coroutineScope.launch {
                                                BusLiveRepository.publishDispatchMessage(orgId, routeLabel, "Driver", quick)
                                                    .onSuccess {
                                                        dispatchMessages = listOf(localMsg) + dispatchMessages
                                                        syncNotice = StatusTone.SUCCESS to if (strings.isHindi) "अपडेट स्कूल डेस्क को भेजा गया।" else "Dispatch alert sent!"
                                                    }
                                                    .onFailure {
                                                        syncNotice = StatusTone.ERROR to if (strings.isHindi) "संदेश भेजने में त्रुटि (ऑफ़लाइन)।" else "Failed to send update (offline)."
                                                    }
                                            }
                                        } else {
                                            dispatchMessages = listOf(localMsg) + dispatchMessages
                                            syncNotice = StatusTone.INFO to if (strings.isHindi) {
                                                "डेमो मोड — स्थानीय प्रीव्यू, स्कूल को नहीं भेजा गया।"
                                            } else {
                                                "Demo Mode — local preview only, not sent to school."
                                            }
                                        }
                                    },
                                    label = { Text(quick) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                        dispatchMessages.take(6).forEach { msg ->
                            val isOfficeReply = msg.authorRole.equals("Owner", ignoreCase = true) ||
                                msg.authorRole.equals("Admin", ignoreCase = true) ||
                                msg.authorRole.equals("Staff", ignoreCase = true)
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (isOfficeReply) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(DesignSpacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
                                ) {
                                    if (isOfficeReply) {
                                        StatusChip(
                                            text = if (strings.isHindi) {
                                                "कार्यालय उत्तर (${msg.authorRole})"
                                            } else {
                                                "Office Dispatch Reply (${msg.authorRole})"
                                            },
                                            tone = StatusTone.SUCCESS
                                        )
                                    }
                                    Text(
                                        text = "${msg.authorName} (${msg.groupTag}): ${msg.message}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                        FormField(
                            value = msgDraft,
                            onValueChange = { msgDraft = it.take(180) },
                            label = if (strings.isHindi) "स्कूल / अभिभावक डिस्पैच को संदेश लिखें" else "Send message to Campus / Parent Dispatch",
                            singleLine = false
                        )
                        PrimaryButton(
                            text = if (strings.isHindi) "लाइव अपडेट भेजें" else "Send Live Update",
                            leadingIcon = Icons.AutoMirrored.Rounded.Send,
                            onClick = {
                                if (msgDraft.isNotBlank()) {
                                    val body = msgDraft.trim()
                                    val localMsg = com.example.data.TransportDispatchMessage(
                                        id = "d_${System.currentTimeMillis()}",
                                        channel = "transport",
                                        authorName = "Driver",
                                        authorRole = "Driver",
                                        groupTag = routeLabel,
                                        message = body,
                                        createdAtMs = System.currentTimeMillis()
                                    )
                                    if (!isDemoMode && orgId.isNotBlank()) {
                                        coroutineScope.launch {
                                            BusLiveRepository.publishDispatchMessage(orgId, routeLabel, "Driver", body)
                                                .onSuccess {
                                                    dispatchMessages = listOf(localMsg) + dispatchMessages
                                                    msgDraft = ""
                                                    syncNotice = StatusTone.SUCCESS to if (strings.isHindi) "लाइव अपडेट भेजा गया।" else "Live update sent!"
                                                }
                                                .onFailure {
                                                    syncNotice = StatusTone.ERROR to if (strings.isHindi) "भेजा नहीं जा सका (ऑफ़लाइन)।" else "Failed to send update (offline)."
                                                }
                                        }
                                    } else {
                                        dispatchMessages = listOf(localMsg) + dispatchMessages
                                        msgDraft = ""
                                        syncNotice = StatusTone.INFO to if (strings.isHindi) {
                                            "डेमो मोड — स्थानीय प्रीव्यू, स्कूल को नहीं भेजा गया।"
                                        } else {
                                            "Demo Mode — local preview only, not sent to school."
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                3 -> {
                    FormField(
                        value = aiQuery,
                        onValueChange = { aiQuery = it.take(140) },
                        label = if (strings.isHindi) "रूट AI से पूछें (ब्रेकडाउन, शिफ्ट, सुरक्षा)" else "Ask Route AI (offline queue, batch shuttle, safety)",
                        singleLine = false
                    )
                    PrimaryButton(
                        text = if (strings.isHindi) "रूट AI से पूछें" else "Ask Route AI",
                        leadingIcon = Icons.Rounded.AutoAwesome,
                        onClick = {
                            aiReply = DriverRouteGameAndCommunityEngine.answerRouteAssistant(
                                aiQuery, mode, totalBuses, totalStudents
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = aiReply,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    if (videoRooms.isNotEmpty()) {
                        videoRooms.take(4).forEach { room ->
                            val isAudio = TransportSuiteCloudSync.isAudioRoomTopic(room.topic)
                            val modeTag = TransportSuiteCloudSync.roomModeLabel(room.topic, strings.isHindi)
                            SecondaryButton(
                                text = "$modeTag · ${room.topic}",
                                leadingIcon = if (isAudio) Icons.Rounded.PhoneInTalk else Icons.Rounded.VideoCall,
                                onClick = {
                                    val uriString = TransportSuiteCloudSync.resolveLaunchUriString(room.topic, room.joinUrl)
                                    if (uriString.isNotBlank()) {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uriString)))
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        SecondaryButton(
                            text = if (strings.isHindi) "ट्रांसपोर्ट डिस्पैच वीडियो डेस्क से जुड़ें" else "Join Transport Dispatch Video Desk",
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
                }

                else -> {
                    Text(
                        text = if (strings.isHindi) "क्षेत्रीय भाषा चुनें (13 भारतीय भाषाएँ समर्थित):" else "Select regional preference (13 Indian languages supported):",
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
