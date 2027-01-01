package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BusLiveRepository
import com.example.data.DriverPreferences
import com.example.data.TransportDispatchMessage
import com.example.data.TransportSuiteCloudSync
import com.example.data.TransportVideoRoom
import com.example.ui.DriverSessionInfo
import com.example.ui.LocalAppStrings
import com.example.ui.components.appTestTag
import com.example.ui.design.AppDialog
import com.example.ui.design.AppTopBar
import com.example.ui.design.DesignRadius
import com.example.ui.design.DesignSpacing
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.i18n.transportUiFmt
import com.example.ui.i18n.transportUiStr
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private val DRIVER_QUICK_EMOJIS = listOf("👍", "🙏", "✅", "🚌", "⏰", "⚠️", "❤️", "😊")

data class DriverUserProfileData(
    val uid: String = "",
    val displayName: String = "",
    val phone: String = "",
    val address: String = "",
    val bio: String = "",
    val photoBase64: String = "",
    val updatedAtMs: Long = 0L
) {
    val completenessPercent: Int
        get() {
            var count = 0
            if (displayName.isNotBlank()) count++
            if (phone.isNotBlank()) count++
            if (address.isNotBlank()) count++
            if (bio.isNotBlank()) count++
            if (photoBase64.isNotBlank()) count++
            return (count * 100) / 5
        }
}

data class DriverAiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampMs: Long = 0L
)

private data class DriverConvItem(
    val id: String,
    val isChannel: Boolean,
    val title: String,
    val description: String,
    val groupTag: String,
    val isCustom: Boolean = false
)

object DriverSuiteExtraPrefs {
    private fun sp(context: Context) = context.applicationContext.getSharedPreferences(DriverPreferences.PREFS_NAME, Context.MODE_PRIVATE)

    fun loadProfile(context: Context, uid: String): DriverUserProfileData {
        val raw = sp(context).getString("drv_profile_${uid.ifBlank { "local" }}", null) ?: return DriverUserProfileData(uid = uid)
        return runCatching {
            val o = JSONObject(raw)
            DriverUserProfileData(
                uid = uid,
                displayName = o.optString("displayName", ""),
                phone = o.optString("phone", ""),
                address = o.optString("address", ""),
                bio = o.optString("bio", ""),
                photoBase64 = o.optString("photoBase64", ""),
                updatedAtMs = o.optLong("updatedAtMs", 0L)
            )
        }.getOrDefault(DriverUserProfileData(uid = uid))
    }

    fun saveProfile(context: Context, uid: String, profile: DriverUserProfileData) {
        val o = JSONObject().apply {
            put("displayName", profile.displayName.trim().take(80))
            put("phone", profile.phone.trim().take(24))
            put("address", profile.address.trim().take(240))
            put("bio", profile.bio.trim().take(160))
            put("photoBase64", profile.photoBase64)
            put("updatedAtMs", if (profile.updatedAtMs > 0L) profile.updatedAtMs else System.currentTimeMillis())
        }
        sp(context).edit().putString("drv_profile_${uid.ifBlank { "local" }}", o.toString()).apply()
    }

    fun loadCustomConvs(context: Context, orgId: String): List<Triple<String, Boolean, Pair<String, String>>> {
        val raw = sp(context).getString("drv_convs_${orgId.ifBlank { "default" }}", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(Triple(o.optString("id"), o.optBoolean("isChannel", false), o.optString("title") to o.optString("desc")))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveCustomConvs(context: Context, orgId: String, items: List<Triple<String, Boolean, Pair<String, String>>>) {
        val arr = JSONArray()
        items.take(25).forEach { (id, isCh, meta) ->
            arr.put(JSONObject().apply { put("id", id); put("isChannel", isCh); put("title", meta.first); put("desc", meta.second) })
        }
        sp(context).edit().putString("drv_convs_${orgId.ifBlank { "default" }}", arr.toString()).apply()
    }

    fun loadPinnedIds(context: Context, orgId: String): Set<String> =
        sp(context).getStringSet("drv_pinned_${orgId.ifBlank { "default" }}", emptySet())?.toSet().orEmpty()

    fun savePinnedIds(context: Context, orgId: String, ids: Set<String>) {
        sp(context).edit().putStringSet("drv_pinned_${orgId.ifBlank { "default" }}", ids).apply()
    }

    fun loadAiHistory(context: Context, uid: String): List<DriverAiChatMessage> {
        val raw = sp(context).getString("drv_ai_hist_${uid.ifBlank { "local" }}", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val t = o.optString("text").trim()
                    if (t.isNotBlank()) add(DriverAiChatMessage(o.optString("id"), o.optBoolean("isUser"), t, o.optLong("ts")))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveAiHistory(context: Context, uid: String, list: List<DriverAiChatMessage>) {
        val arr = JSONArray()
        list.takeLast(50).forEach { m ->
            arr.put(JSONObject().apply { put("id", m.id); put("isUser", m.isUser); put("text", m.text.take(2000)); put("ts", m.timestampMs) })
        }
        sp(context).edit().putString("drv_ai_hist_${uid.ifBlank { "local" }}", arr.toString()).apply()
    }

    fun decodePhoto(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    fun encodePhotoUri(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { s ->
            val raw = BitmapFactory.decodeStream(s) ?: return@use null
            val scaled = Bitmap.createScaledBitmap(raw, 256, 256, true)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }
    }.getOrNull()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriverMessengerScreen(
    session: DriverSessionInfo,
    orgId: String,
    routeLabel: String,
    isOnline: Boolean,
    isDemoMode: Boolean,
    onBack: () -> Unit,
    onOpenUserProfile: () -> Unit,
    onOpenAiHelper: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isHindi = LocalAppStrings.current.isHindi
    val uid = session.uid.ifBlank { "local" }
    val savedProfile = remember(uid) { DriverSuiteExtraPrefs.loadProfile(context, uid) }
    val actorName = savedProfile.displayName.ifBlank { session.displayName.ifBlank { "Driver" } }
    val avatarBmp = remember(savedProfile.photoBase64) { DriverSuiteExtraPrefs.decodePhoto(savedProfile.photoBase64) }

    var messages by remember(orgId) { mutableStateOf<List<TransportDispatchMessage>>(emptyList()) }
    var videoRooms by remember(orgId) { mutableStateOf<List<TransportVideoRoom>>(emptyList()) }
    var customConvs by remember(orgId) { mutableStateOf(DriverSuiteExtraPrefs.loadCustomConvs(context, orgId)) }
    var pinnedIds by remember(orgId) { mutableStateOf(DriverSuiteExtraPrefs.loadPinnedIds(context, orgId)) }
    var isSyncing by remember { mutableStateOf(false) }
    var syncNonce by remember { mutableIntStateOf(0) }
    var notice by remember { mutableStateOf<String?>(null) }

    var mainTab by remember { mutableIntStateOf(0) } // 0=Chats, 1=Calls, 2=Profile
    var filterMode by remember { mutableIntStateOf(0) } // 0=All, 1=Groups, 2=Channels
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var activeConv by remember { mutableStateOf<DriverConvItem?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var joinMicMuted by remember { mutableStateOf(true) }
    var joinVideoMuted by remember { mutableStateOf(false) }

    LaunchedEffect(orgId, isOnline, isDemoMode, syncNonce) {
        if (!isDemoMode && orgId.isNotBlank() && isOnline) {
            isSyncing = true
            TransportSuiteCloudSync.fetchDispatchMessages(orgId, context).onSuccess { messages = it }
            TransportSuiteCloudSync.fetchActiveVideoRooms(orgId, context).onSuccess { videoRooms = it }
            isSyncing = false
        }
    }

    val builtIn = remember(isHindi, routeLabel) {
        listOf(
            DriverConvItem("dispatch", false, transportUiStr(isHindi, "डिस्पैच व कार्यालय", "Dispatch & Office"), transportUiStr(isHindi, "रूट अलर्ट और कंट्रोल डेस्क संवाद", "Route alerts & office desk updates"), routeLabel),
            DriverConvItem("campus", true, transportUiStr(isHindi, "कैंपस प्रसारण", "Campus Broadcasts"), transportUiStr(isHindi, "स्कूल प्रशासन की सूचनाएँ", "Official school announcements"), "General")
        )
    }
    val allConvs = remember(customConvs, builtIn) {
        customConvs.map { (id, isCh, meta) ->
            DriverConvItem(id, isCh, meta.first, meta.second, (if (isCh) "CHN:" else "GRP:") + id.take(8), true)
        } + builtIn
    }

    fun msgsFor(conv: DriverConvItem): List<TransportDispatchMessage> =
        messages.filter { m ->
            when {
                conv.isCustom -> m.groupTag.equals(conv.groupTag, ignoreCase = true)
                conv.id == "campus" -> m.channel == "campus"
                else -> m.channel == "transport" && !m.groupTag.startsWith("GRP:") && !m.groupTag.startsWith("CHN:")
            }
        }.sortedByDescending { it.createdAtMs }

    val openConv = activeConv
    if (openConv != null) {
        DriverThreadView(
            conv = openConv,
            messages = msgsFor(openConv),
            pinnedIds = pinnedIds,
            actorName = actorName,
            isHindi = isHindi,
            onBack = { activeConv = null },
            onTogglePin = { m ->
                val next = if (m.id in pinnedIds) pinnedIds - m.id else pinnedIds + m.id
                pinnedIds = next
                DriverSuiteExtraPrefs.savePinnedIds(context, orgId, next)
            },
            onSend = { body ->
                val local = TransportDispatchMessage(
                    id = UUID.randomUUID().toString().take(8),
                    channel = if (openConv.id == "campus") "campus" else "transport",
                    authorName = actorName,
                    authorRole = "Driver",
                    groupTag = openConv.groupTag,
                    message = body.take(500),
                    createdAtMs = System.currentTimeMillis()
                )
                messages = listOf(local) + messages
                if (!isDemoMode && orgId.isNotBlank()) {
                    scope.launch {
                        BusLiveRepository.publishDispatchMessage(
                            orgId = orgId,
                            routeTag = openConv.groupTag,
                            driverName = actorName,
                            message = local.message,
                            context = context
                        ).onFailure {
                            notice = transportUiStr(isHindi, "ऑफ़लाइन — स्थानीय रूप से दिखाया जा रहा है।", "Offline — shown locally.")
                        }
                    }
                }
            },
            modifier = modifier
        )
        return
    }

    Scaffold(
        modifier = modifier.fillMaxSize().appTestTag("driver_messenger_screen"),
        topBar = {
            AppTopBar(
                title = transportUiStr(isHindi, "ड्राइवर मैसेंजर", "Driver Messenger"),
                subtitle = transportUiFmt(isHindi, "{0} लाइव कॉल/रूम", "{0} live rooms", videoRooms.size),
                onBack = onBack,
                actions = {
                    IconButton(onClick = { searchOpen = !searchOpen }) {
                        Icon(if (searchOpen) Icons.Rounded.Close else Icons.Rounded.Search, contentDescription = transportUiStr(isHindi, "खोजें", "Search"))
                    }
                    IconButton(onClick = { if (isOnline && !isSyncing) syncNonce += 1 }, enabled = isOnline && !isSyncing) {
                        Icon(Icons.Rounded.Sync, contentDescription = transportUiStr(isHindi, "रिफ़्रेश", "Refresh"))
                    }
                }
            )
        },
        floatingActionButton = {
            if (mainTab == 0) {
                FloatingActionButton(onClick = { showCreateDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = transportUiStr(isHindi, "नया ग्रुप या चैनल", "New Group or Channel"))
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = DesignSpacing.screenMargin),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.sm)
        ) {
            if (isSyncing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            notice?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
            if (searchOpen) {
                FormField(value = searchQuery, onValueChange = { searchQuery = it.take(40) }, label = transportUiStr(isHindi, "चैट या संदेश खोजें", "Search chats or messages"))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = mainTab == 0, onClick = { mainTab = 0 }, label = { Text(transportUiStr(isHindi, "चैट व चैनल", "Chats")) }, leadingIcon = { Icon(Icons.Rounded.Forum, null, Modifier.size(16.dp)) })
                FilterChip(selected = mainTab == 1, onClick = { mainTab = 1 }, label = { Text(transportUiFmt(isHindi, "कॉल ({0})", "Calls ({0})", videoRooms.size)) }, leadingIcon = { Icon(Icons.Rounded.VideoCall, null, Modifier.size(16.dp)) })
                FilterChip(selected = mainTab == 2, onClick = { mainTab = 2 }, label = { Text(transportUiStr(isHindi, "प्रोफ़ाइल", "Profile")) }, leadingIcon = { Icon(Icons.Rounded.Person, null, Modifier.size(16.dp)) })
            }

            when (mainTab) {
                0 -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = filterMode == 0, onClick = { filterMode = 0 }, label = { Text(transportUiStr(isHindi, "सभी", "All")) })
                        FilterChip(selected = filterMode == 1, onClick = { filterMode = 1 }, label = { Text(transportUiStr(isHindi, "ग्रुप", "Groups")) })
                        FilterChip(selected = filterMode == 2, onClick = { filterMode = 2 }, label = { Text(transportUiStr(isHindi, "चैनल", "Channels")) })
                    }
                    val q = searchQuery.trim()
                    val shown = allConvs.filter { c ->
                        val okKind = when (filterMode) { 1 -> !c.isChannel; 2 -> c.isChannel; else -> true }
                        okKind && (q.isBlank() || c.title.contains(q, ignoreCase = true) || msgsFor(c).any { it.message.contains(q, ignoreCase = true) })
                    }
                    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                        items(shown, key = { it.id }) { conv ->
                            val latest = msgsFor(conv).firstOrNull()
                            InfoCard(onClick = { activeConv = conv }, modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                                        Text(conv.title.take(2).uppercase(Locale.ROOT), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(conv.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                            latest?.let { Text(formatDrvTime(it.createdAtMs), style = MaterialTheme.typography.labelSmall) }
                                        }
                                        Text(latest?.let { "${it.authorName}: ${it.message}" } ?: conv.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        StatusChip(text = if (conv.isChannel) transportUiStr(isHindi, "चैनल", "Channel") else transportUiStr(isHindi, "ग्रुप", "Group"), tone = if (conv.isChannel) StatusTone.INFO else StatusTone.NEUTRAL)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 32.dp)) {
                        item {
                            InfoCard {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(transportUiStr(isHindi, "प्री-जॉइन कॉल विकल्प", "Pre-Join Call Settings"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(transportUiStr(isHindi, "माइक बंद रखकर जुड़ें", "Join muted"), style = MaterialTheme.typography.bodySmall)
                                        Switch(checked = joinMicMuted, onCheckedChange = { joinMicMuted = it })
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(transportUiStr(isHindi, "कैमरा बंद रखकर जुड़ें", "Join camera off"), style = MaterialTheme.typography.bodySmall)
                                        Switch(checked = joinVideoMuted, onCheckedChange = { joinVideoMuted = it })
                                    }
                                }
                            }
                        }
                        items(videoRooms, key = { it.id }) { room ->
                            InfoCard {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(room.topic, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(transportUiFmt(isHindi, "कोड: {0}", "Code: {0}", room.roomCode), style = MaterialTheme.typography.labelSmall)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        PrimaryButton(
                                            text = transportUiStr(isHindi, "जुड़ें", "Join"),
                                            leadingIcon = Icons.Rounded.VideoCall,
                                            onClick = {
                                                val base = TransportSuiteCloudSync.resolveLaunchUriString(room.topic, room.joinUrl)
                                                if (base.isNotBlank()) {
                                                    val flags = buildList {
                                                        if (joinMicMuted) add("config.startWithAudioMuted=true")
                                                        if (joinVideoMuted) add("config.startWithVideoMuted=true")
                                                    }
                                                    val url = if (flags.isNotEmpty() && !base.contains("#")) "$base#${flags.joinToString("&")}" else base
                                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                                }
                                            }
                                        )
                                        SecondaryButton(
                                            text = transportUiStr(isHindi, "कॉपी", "Copy"),
                                            leadingIcon = Icons.Rounded.ContentCopy,
                                            onClick = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText("Call Link", room.joinUrl))
                                                notice = transportUiStr(isHindi, "लिंक कॉपी हुआ।", "Invite link copied.")
                                            }
                                        )
                                        SecondaryButton(
                                            text = transportUiStr(isHindi, "शेयर", "Share"),
                                            leadingIcon = Icons.Rounded.Share,
                                            onClick = {
                                                val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "${room.topic}\n${room.joinUrl}") }
                                                runCatching { context.startActivity(Intent.createChooser(i, null)) }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    InfoCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (avatarBmp != null) {
                                    Image(bitmap = avatarBmp.asImageBitmap(), contentDescription = transportUiStr(isHindi, "प्रोफ़ाइल फ़ोटो", "Profile photo"), contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp).clip(CircleShape))
                                } else {
                                    Box(Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                                        Text(actorName.take(2).uppercase(Locale.ROOT), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(actorName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(savedProfile.bio.ifBlank { transportUiStr(isHindi, "फ़ोटो, फ़ोन और पता जोड़ें", "Add photo, phone & address") }, style = MaterialTheme.typography.bodySmall)
                                    Text(transportUiFmt(isHindi, "पूर्णता: {0}%", "Complete: {0}%", savedProfile.completenessPercent), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            PrimaryButton(text = transportUiStr(isHindi, "मेरी प्रोफ़ाइल संपादित करें", "Edit My Profile"), onClick = onOpenUserProfile, modifier = Modifier.fillMaxWidth())
                            SecondaryButton(text = transportUiStr(isHindi, "AI सहायक खोलें", "Open AI Helper"), onClick = onOpenAiHelper, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var isChannel by remember { mutableStateOf(false) }
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AppDialog(onDismissRequest = { showCreateDialog = false }) {
            Text(
                text = transportUiStr(isHindi, "नया ग्रुप या चैनल", "New Group or Channel"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !isChannel, onClick = { isChannel = false }, label = { Text(transportUiStr(isHindi, "ग्रुप", "Group")) }, leadingIcon = { Icon(Icons.Rounded.Groups, null, Modifier.size(16.dp)) })
                    FilterChip(selected = isChannel, onClick = { isChannel = true }, label = { Text(transportUiStr(isHindi, "चैनल", "Channel")) }, leadingIcon = { Icon(Icons.Rounded.Forum, null, Modifier.size(16.dp)) })
                }
                FormField(value = title, onValueChange = { title = it.take(40) }, label = transportUiStr(isHindi, "नाम", "Name"))
                FormField(value = desc, onValueChange = { desc = it.take(120) }, label = transportUiStr(isHindi, "विवरण", "Description"))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showCreateDialog = false }) { Text(transportUiStr(isHindi, "रद्द", "Cancel")) }
                TextButton(enabled = title.trim().length >= 2, onClick = {
                    val id = UUID.randomUUID().toString().take(8)
                    val entry = Triple("dconv_$id", isChannel, title.trim() to desc.trim())
                    val next = listOf(entry) + customConvs
                    customConvs = next
                    DriverSuiteExtraPrefs.saveCustomConvs(context, orgId, next)
                    showCreateDialog = false
                    activeConv = DriverConvItem(entry.first, isChannel, title.trim(), desc.trim(), (if (isChannel) "CHN:" else "GRP:") + entry.first.take(8), true)
                }) { Text(transportUiStr(isHindi, "बनाएँ", "Create")) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DriverThreadView(
    conv: DriverConvItem,
    messages: List<TransportDispatchMessage>,
    pinnedIds: Set<String>,
    actorName: String,
    isHindi: Boolean,
    onBack: () -> Unit,
    onTogglePin: (TransportDispatchMessage) -> Unit,
    onSend: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var draft by remember { mutableStateOf("") }
    var showEmoji by remember { mutableStateOf(false) }
    var replyTo by remember { mutableStateOf<String?>(null) }

    Column(modifier = modifier.fillMaxSize().imePadding()) {
        AppTopBar(title = conv.title, subtitle = conv.description, onBack = onBack)
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp), reverseLayout = true, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(messages, key = { it.id }) { m ->
                val isMine = m.authorName.equals(actorName, ignoreCase = true)
                val pinned = m.id in pinnedIds
                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (isMine) Alignment.End else Alignment.Start) {
                    Surface(color = if (isMine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(DesignRadius.button), modifier = Modifier.widthIn(max = 290.dp)) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${m.authorName} · ${m.authorRole}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(m.message, style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(formatDrvTime(m.createdAtMs), style = MaterialTheme.typography.labelSmall)
                                TextButton(onClick = { replyTo = "@${m.authorName}: ${m.message.take(36)}" }) { Text(transportUiStr(isHindi, "जवाब", "Reply")) }
                                IconButton(onClick = { onTogglePin(m) }) { Icon(Icons.Rounded.Star, contentDescription = transportUiStr(isHindi, "पिन", "Pin"), tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                    }
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                replyTo?.let { r ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(r, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        IconButton(onClick = { replyTo = null }) { Icon(Icons.Rounded.Close, contentDescription = transportUiStr(isHindi, "बंद", "Close")) }
                    }
                }
                if (showEmoji) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DRIVER_QUICK_EMOJIS.forEach { e -> FilterChip(selected = false, onClick = { draft = (draft + e).take(500) }, label = { Text(e) }) }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = showEmoji, onClick = { showEmoji = !showEmoji }, label = { Text("😊") })
                    FormField(value = draft, onValueChange = { draft = it.take(500) }, label = transportUiStr(isHindi, "संदेश लिखें…", "Type message…"), singleLine = false, modifier = Modifier.weight(1f))
                    IconButton(onClick = {
                        if (draft.isNotBlank()) {
                            onSend(replyTo?.let { "[$it]\n" }.orEmpty() + draft.trim())
                            draft = ""; replyTo = null; showEmoji = false
                        }
                    }) { Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = transportUiStr(isHindi, "भेजें", "Send"), tint = MaterialTheme.colorScheme.primary) }
                }
            }
        }
    }
}

private fun formatDrvTime(tsMs: Long): String {
    if (tsMs <= 0L) return ""
    return runCatching { android.text.format.DateFormat.format("HH:mm", tsMs).toString() }.getOrDefault("")
}
