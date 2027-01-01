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
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.ui.i18n.transportUiStr
import com.example.ui.i18n.transportUiFmt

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
    val driverDisplayName = com.example.ui.design.LocalDriverDisplayName.current.ifBlank { "Driver" }
    val coroutineScope = rememberCoroutineScope()
    var policy by remember(orgId) { mutableStateOf(TransportSyncedPolicy()) }
    var policyLoaded by remember(orgId) { mutableStateOf(orgId.isBlank() || isDemoMode) }
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(1, 3)) }
    val visibleTabIds = remember(policy) {
        buildList {
            add(1)
            if (policy.allowTransportCommunityChat) add(2)
            if (policy.studyToolsEnabled) add(3)
        }
    }
    LaunchedEffect(visibleTabIds, policyLoaded) {
        if (policyLoaded && activeTab !in visibleTabIds) {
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
                    message = transportUiStr(strings.isHindi, "सुबह 8:30 बजे से पहले बोर्डिंग लॉग सिंक रखें।", "Keep morning boarding logs synced before 8:30 AM.")
                ),
                com.example.data.TransportDispatchMessage(
                    id = "seed_2",
                    channel = "transport",
                    authorName = "Coordinator",
                    authorRole = "Staff",
                    groupTag = routeLabel,
                    message = transportUiStr(strings.isHindi, "शटल व्यू में कोचिंग बैच ड्रॉप समय अपडेट हो गया।", "Coaching batch drop timings updated in shuttle view.")
                )
            )
        )
    }
    var msgDraft by remember { mutableStateOf("") }
    var isSendingDispatch by remember { mutableStateOf(false) }
    var aiQuery by remember { mutableStateOf("") }
    var aiReply by remember {
        mutableStateOf(
            DriverRouteGameAndCommunityEngine.answerRouteAssistant("", mode, totalBuses, totalStudents)
        )
    }
    var syncNotice by remember { mutableStateOf<Pair<StatusTone, String>?>(null) }

    LaunchedEffect(orgId, isDemoMode) {
        if (!isDemoMode && orgId.isNotBlank()) {
            var firstErr: String? = null
            TransportSuiteCloudSync.fetchSuitePolicy(orgId, context).onSuccess { remote ->
                policy = remote
                UiPreferencesStore.setSchoolDefaultUiPattern(context, TransportUiPattern.fromWire(remote.uiPattern))
            }.onFailure { if (firstErr == null) firstErr = it.message }
            policyLoaded = true
            TransportSuiteCloudSync.fetchDriverChecklists(orgId, context).onSuccess { remoteLists ->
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
            TransportSuiteCloudSync.fetchDispatchMessages(orgId, context).onSuccess { remoteMsgs ->
                dispatchMessages = remoteMsgs
            }.onFailure { if (firstErr == null) firstErr = it.message }
            TransportSuiteCloudSync.fetchActiveVideoRooms(orgId, context).onSuccess { remoteRooms ->
                videoRooms = remoteRooms
            }.onFailure { if (firstErr == null) firstErr = it.message }
            if (firstErr != null) {
                syncNotice = StatusTone.WARNING to transportUiStr(strings.isHindi, "क्लाउड सिंक अधूरा — स्थानीय डेटा दिख रहा है।", "Cloud sync unavailable — showing cached/offline items.")
            }
        }
    }

    AppBottomSheet(
        title = transportUiStr(strings.isHindi, "प्री-ट्रिप चेकलिस्ट व रूट हब", "Pre-Trip Checklist, Dispatch & AI"),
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
                        1 -> transportUiStr(strings.isHindi, "चेकलिस्ट", "Checklist")
                        2 -> transportUiStr(strings.isHindi, "डिस्पैच चैट", "Dispatch Chat")
                        3 -> transportUiStr(strings.isHindi, "AI व वीडियो", "AI & Video")
                        else -> transportUiStr(strings.isHindi, "भाषाएँ", "Languages")
                    }
                    FilterChip(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        label = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = {
                            Icon(
                                imageVector = when (idx) {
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
                1 -> {
                    if (!policy.studyToolsEnabled) {
                        StatusChip(
                            text = transportUiStr(strings.isHindi, "स्कूल मालिक द्वारा प्री-ट्रिप चेकलिस्ट रोकी गई हैं।", "Pre-trip checklists paused by School Owner."),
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
                            text = transportUiStr(strings.isHindi, "स्कूल मालिक द्वारा डिस्पैच चैट प्रतिबंधित है।", "Dispatch chat restricted by School Owner."),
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
                                        StatusChip(text = transportUiFmt(strings.isHindi, "स्कूल सूचना · {0}", "School Circular · {0}", circ.routeTag), tone = StatusTone.WARNING)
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
                                            authorName = driverDisplayName,
                                            authorRole = "Driver",
                                            groupTag = routeLabel,
                                            message = quick,
                                            createdAtMs = System.currentTimeMillis()
                                        )
                                        if (!isDemoMode && orgId.isNotBlank()) {
                                            coroutineScope.launch {
                                                BusLiveRepository.publishDispatchMessage(orgId, routeLabel, driverDisplayName, quick, context)
                                                    .onSuccess {
                                                        dispatchMessages = listOf(localMsg) + dispatchMessages
                                                        syncNotice = StatusTone.SUCCESS to transportUiStr(strings.isHindi, "अपडेट स्कूल डेस्क को भेजा गया।", "Dispatch alert sent!")
                                                    }
                                                    .onFailure {
                                                        syncNotice = StatusTone.ERROR to transportUiStr(strings.isHindi, "संदेश भेजने में त्रुटि (ऑफ़लाइन)।", "Failed to send update (offline).")
                                                    }
                                            }
                                        } else {
                                            dispatchMessages = listOf(localMsg) + dispatchMessages
                                            syncNotice = StatusTone.INFO to transportUiStr(strings.isHindi, "डेमो मोड — स्थानीय प्रीव्यू, स्कूल को नहीं भेजा गया।", "Demo Mode — local preview only, not sent to school.")
                                        }
                                    },
                                    label = { Text(quick, maxLines = 2, overflow = TextOverflow.Ellipsis) },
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
                                            text = transportUiFmt(strings.isHindi, "कार्यालय उत्तर ({0})", "Office Dispatch Reply ({0})", msg.authorRole),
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
                            label = transportUiStr(strings.isHindi, "स्कूल / अभिभावक डिस्पैच को संदेश लिखें", "Send message to Campus / Parent Dispatch"),
                            singleLine = false
                        )
                        PrimaryButton(
                            text = transportUiStr(strings.isHindi, "लाइव अपडेट भेजें", "Send Live Update"),
                            leadingIcon = Icons.AutoMirrored.Rounded.Send,
                            enabled = msgDraft.isNotBlank() && !isSendingDispatch,
                            onClick = {
                                if (msgDraft.isNotBlank() && !isSendingDispatch) {
                                    val body = msgDraft.trim()
                                    val localMsg = com.example.data.TransportDispatchMessage(
                                        id = "d_${System.currentTimeMillis()}",
                                        channel = "transport",
                                        authorName = driverDisplayName,
                                        authorRole = "Driver",
                                        groupTag = routeLabel,
                                        message = body,
                                        createdAtMs = System.currentTimeMillis()
                                    )
                                    if (!isDemoMode && orgId.isNotBlank()) {
                                        isSendingDispatch = true
                                        coroutineScope.launch {
                                            try {
                                                BusLiveRepository.publishDispatchMessage(orgId, routeLabel, driverDisplayName, body, context)
                                                    .onSuccess {
                                                        dispatchMessages = listOf(localMsg) + dispatchMessages
                                                        msgDraft = ""
                                                        syncNotice = StatusTone.SUCCESS to transportUiStr(strings.isHindi, "लाइव अपडेट भेजा गया।", "Live update sent!")
                                                    }
                                                    .onFailure {
                                                        syncNotice = StatusTone.ERROR to transportUiStr(strings.isHindi, "भेजा नहीं जा सका (ऑफ़लाइन)।", "Failed to send update (offline).")
                                                    }
                                            } finally {
                                                isSendingDispatch = false
                                            }
                                        }
                                    } else {
                                        dispatchMessages = listOf(localMsg) + dispatchMessages
                                        msgDraft = ""
                                        syncNotice = StatusTone.INFO to transportUiStr(strings.isHindi, "डेमो मोड — स्थानीय प्रीव्यू, स्कूल को नहीं भेजा गया।", "Demo Mode — local preview only, not sent to school.")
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
                        label = transportUiStr(strings.isHindi, "रूट AI से पूछें (ब्रेकडाउन, शिफ्ट, सुरक्षा)", "Ask Route AI (offline queue, batch shuttle, safety)"),
                        singleLine = false
                    )
                    PrimaryButton(
                        text = transportUiStr(strings.isHindi, "रूट AI से पूछें", "Ask Route AI"),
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
                        Text(
                            text = transportUiStr(
                                strings.isHindi,
                                "अभी कोई सक्रिय डिस्पैच वीडियो रूम नहीं है। स्कूल व्यवस्थापक द्वारा रूम बनाए जाने पर वह यहाँ दिखेगा।",
                                "No active dispatch video room yet. Rooms created by your school admin will appear here."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                else -> {
                    Text(
                        text = transportUiStr(strings.isHindi, "भाषा चयन अब Settings में एक ही जगह (13 प्रमुख भारतीय भाषाएँ) उपलब्ध है।", "Language selection is unified in Settings (13 Indian languages)."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
