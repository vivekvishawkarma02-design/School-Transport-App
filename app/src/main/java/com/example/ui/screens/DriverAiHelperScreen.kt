package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.DriverRouteGameAndCommunityEngine
import com.example.domain.TransportServiceMode
import com.example.ui.DriverSessionInfo
import com.example.ui.LocalAppStrings
import com.example.ui.components.appTestTag
import com.example.ui.design.AppTopBar
import com.example.ui.design.DesignRadius
import com.example.ui.design.DesignSpacing
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.SecondaryButton
import com.example.ui.i18n.transportUiFmt
import com.example.ui.i18n.transportUiStr
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriverAiHelperScreen(
    session: DriverSessionInfo,
    mode: TransportServiceMode,
    totalBuses: Int,
    totalStudents: Int,
    onBack: () -> Unit,
    onOpenMessenger: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isHindi = LocalAppStrings.current.isHindi
    val uid = session.uid.ifBlank { "local" }
    var messages by remember(uid) { mutableStateOf(DriverSuiteExtraPrefs.loadAiHistory(context, uid)) }
    var prompt by remember { mutableStateOf("") }

    fun submit(raw: String) {
        val clean = raw.trim()
        if (clean.isBlank()) return
        val now = System.currentTimeMillis()
        val u = DriverAiChatMessage(UUID.randomUUID().toString().take(8), true, clean, now)
        val q = clean.lowercase(Locale.ROOT)
        val r = when {
            listOf("offline", "sync", "queue", "ऑफ़लाइन", "ऑफलाइन", "सिंक", "অফলাইন", "সিঙ্ক", "ઓફલાઇન", "ஆஃப்லைன்", "ఆఫ్‌లైన్", "ಆಫ್‌ಲೈನ್", "ഓഫ്‌ലൈൻ", "ਆਫ਼ਲਾਈਨ", "ଅଫଲାଇନ୍", "آف لائن").any { q.contains(it) } ->
                transportUiStr(
                    isHindi,
                    "ऑफ़लाइन होने पर भी स्टॉप बोर्डिंग/ड्रॉप सुरक्षित रूप से सेव रहते हैं। इंटरनेट लौटते ही कतार अपने-आप सिंक हो जाती है।",
                    "Stop boarding & drop events save safely offline in the queue and auto-sync once internet returns."
                )
            listOf("bus", "student", "count", "बस", "छात्र", "বাস", "ছাত্র", "બસ", "பேருந்து", "బస్సు", "ಬಸ್", "ബസ്", "ਬੱਸ", "ବସ୍", "বাছ", "بس").any { q.contains(it) } ->
                transportUiFmt(
                    isHindi,
                    "सक्रिय मोड: {0}। कुल {1} बसें और {2} छात्र जुड़े हैं।",
                    "Active mode: {0}. {1} buses and {2} students assigned.",
                    transportUiStr(isHindi, mode.labelHi, mode.labelEn),
                    totalBuses,
                    totalStudents
                )
            listOf("batch", "coaching", "slot", "कोचिंग", "बैच", "কোচিং", "ব্যাচ", "કોચિંગ", "பயிற்சி", "కోచింగ్", "ಕೋಚಿಂಗ್", "കോച്ചിംഗ്", "ਕੋਚਿੰਗ", "କୋଚିଂ", "کوچنگ").any { q.contains(it) } ->
                transportUiStr(
                    isHindi,
                    "कोचिंग बैच शटल स्लॉट होम स्क्रीन के मोड कार्ड से अपने-आप सिंक होते हैं।",
                    "Coaching batch shuttle slots auto-sync from your school's Transport Service Mode card on Home."
                )
            listOf("check", "trip", "pre", "safety", "जाँच", "चेक", "সুরক্ষা", "যাচাই", "તપાસ", "சோதனை", "తనిఖీ", "ಪರಿಶೀಲನೆ", "പരിശോധന", "ਜਾਂਚ", "ଯାଞ୍ଚ", "পৰীক্ষা", "چیک").any { q.contains(it) } ->
                transportUiStr(
                    isHindi,
                    "यात्रा से पहले ब्रेक, टायर, फ़र्स्ट-एड बॉक्स, आपातकालीन द्वार और GPS सक्रियता अवश्य जाँचें।",
                    "Before every trip verify brakes, tyres, first-aid box, clear emergency gate, and active GPS tracking."
                )
            else ->
                transportUiFmt(
                    isHindi,
                    "रूट सारांश ({0}): {1} बसें, {2} छात्र। ऑफ़लाइन सिंक, प्री-ट्रिप जाँच या बैच स्लॉट के बारे में पूछें (केवल गाड़ी रोककर)।",
                    "Route summary ({0}): {1} buses, {2} students. Ask about offline sync, pre-trip checks, or batch slots (use when parked).",
                    transportUiStr(isHindi, mode.labelHi, mode.labelEn),
                    totalBuses,
                    totalStudents
                )
        }
        val a = DriverAiChatMessage(UUID.randomUUID().toString().take(8), false, r, now + 1)
        val next = (messages + u + a).takeLast(50)
        messages = next
        DriverSuiteExtraPrefs.saveAiHistory(context, uid, next)
        prompt = ""
    }

    val ideas = listOf(
        transportUiStr(isHindi, "ऑफ़लाइन सिंक नियम", "Offline sync queue"),
        transportUiStr(isHindi, "बस व छात्र संख्या", "Bus & student count"),
        transportUiStr(isHindi, "कोचिंग बैच शटल", "Coaching batch slots"),
        transportUiStr(isHindi, "प्री-ट्रिप जाँच", "Pre-trip checks")
    )

    Column(modifier = modifier.fillMaxSize().imePadding().appTestTag("driver_ai_helper_screen")) {
        AppTopBar(
            title = transportUiStr(isHindi, "रूट AI सहायक", "Route AI Helper"),
            subtitle = transportUiStr(isHindi, "ऑन-डिवाइस सहायता (गाड़ी रोककर उपयोग करें)", "On-device assistant (use when parked)"),
            onBack = onBack
        )
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = DesignSpacing.screenMargin), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
            if (messages.isEmpty()) {
                item {
                    InfoCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                                }
                                Text(transportUiStr(isHindi, "मैं आपकी क्या मदद करूँ?", "How can I assist today?"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ideas.forEach { idea ->
                                    FilterChip(selected = false, onClick = { submit(idea) }, label = { Text(idea) }, leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp)) })
                                }
                            }
                            SecondaryButton(text = transportUiStr(isHindi, "मैसेंजर खोलें", "Open Messenger"), onClick = onOpenMessenger)
                        }
                    }
                }
            } else {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        SecondaryButton(text = transportUiStr(isHindi, "नई चैट", "New Chat"), leadingIcon = Icons.Rounded.DeleteOutline, onClick = {
                            messages = emptyList(); DriverSuiteExtraPrefs.saveAiHistory(context, uid, emptyList())
                        })
                    }
                }
                items(messages, key = { it.id }) { m ->
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (m.isUser) Alignment.End else Alignment.Start) {
                        Surface(color = if (m.isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(DesignRadius.card), modifier = Modifier.widthIn(max = 300.dp)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(m.text, style = MaterialTheme.typography.bodyMedium)
                                if (!m.isUser) {
                                    FilterChip(selected = false, onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("AI Reply", m.text))
                                    }, label = { Text(transportUiStr(isHindi, "कॉपी", "Copy")) }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, Modifier.size(14.dp)) })
                                }
                            }
                        }
                    }
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FormField(value = prompt, onValueChange = { prompt = it.take(300) }, label = transportUiStr(isHindi, "रूट या सुरक्षा प्रश्न पूछें…", "Ask about routes or safety…"), singleLine = false, modifier = Modifier.weight(1f))
                IconButton(onClick = { submit(prompt) }) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = transportUiStr(isHindi, "पूछें", "Send"), tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
