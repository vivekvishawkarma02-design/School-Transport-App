package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import com.example.ui.DriverSessionInfo
import com.example.ui.LocalAppStrings
import com.example.ui.components.appTestTag
import com.example.ui.design.AppTopBar
import com.example.ui.design.DesignSpacing
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.i18n.transportUiFmt
import com.example.ui.i18n.transportUiStr
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DriverUserProfileScreen(
    session: DriverSessionInfo,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isHindi = LocalAppStrings.current.isHindi
    val uid = session.uid.ifBlank { "local" }
    val initial = remember(uid, session) {
        val p = DriverSuiteExtraPrefs.loadProfile(context, uid)
        p.copy(displayName = p.displayName.ifBlank { session.displayName })
    }

    var displayName by remember(initial) { mutableStateOf(initial.displayName) }
    var phone by remember(initial) { mutableStateOf(initial.phone) }
    var address by remember(initial) { mutableStateOf(initial.address) }
    var bio by remember(initial) { mutableStateOf(initial.bio) }
    var photoBase64 by remember(initial) { mutableStateOf(initial.photoBase64) }
    var saved by remember { mutableStateOf(false) }

    val draft = DriverUserProfileData(uid, displayName, phone, address, bio, photoBase64)
    val bmp = remember(photoBase64) { DriverSuiteExtraPrefs.decodePhoto(photoBase64) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val enc = withContext(Dispatchers.IO) { DriverSuiteExtraPrefs.encodePhotoUri(context, uri) }
                if (enc != null) { photoBase64 = enc; saved = false }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize().appTestTag("driver_user_profile_screen")) {
        AppTopBar(title = transportUiStr(isHindi, "मेरी प्रोफ़ाइल", "My Profile"), subtitle = transportUiStr(isHindi, "फ़ोटो, नाम, फ़ोन और पता", "Photo, name, phone & address"), onBack = onBack)
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = DesignSpacing.screenMargin, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoCard {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (bmp != null) {
                        Image(bitmap = bmp.asImageBitmap(), contentDescription = transportUiStr(isHindi, "प्रोफ़ाइल फ़ोटो", "Profile photo"), contentScale = ContentScale.Crop, modifier = Modifier.size(90.dp).clip(CircleShape))
                    } else {
                        Box(Modifier.size(90.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                            Text(displayName.ifBlank { "D" }.take(2).uppercase(Locale.ROOT), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton(text = transportUiStr(isHindi, "फ़ोटो बदलें", "Change Photo"), leadingIcon = Icons.Rounded.PhotoCamera, onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
                        if (photoBase64.isNotBlank()) {
                            SecondaryButton(text = transportUiStr(isHindi, "हटाएँ", "Remove"), leadingIcon = Icons.Rounded.DeleteOutline, onClick = { photoBase64 = ""; saved = false })
                        }
                    }
                    Text(transportUiFmt(isHindi, "पूर्णता: {0}%", "Completeness: {0}%", draft.completenessPercent), style = MaterialTheme.typography.labelMedium)
                    LinearProgressIndicator(progress = { draft.completenessPercent / 100f }, modifier = Modifier.fillMaxWidth())
                }
            }
            InfoCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FormField(value = displayName, onValueChange = { displayName = it.take(80); saved = false }, label = transportUiStr(isHindi, "पूरा नाम", "Full Name"))
                    FormField(value = phone, onValueChange = { phone = it.take(20); saved = false }, label = transportUiStr(isHindi, "मोबाइल नंबर", "Phone Number"))
                    FormField(value = address, onValueChange = { address = it.take(240); saved = false }, label = transportUiStr(isHindi, "पूरा पता", "Full Address"), singleLine = false)
                    FormField(value = bio, onValueChange = { bio = it.take(160); saved = false }, label = transportUiStr(isHindi, "परिचय / लाइसेंस नोट", "About / License Note"), singleLine = false)
                }
            }
            if (session.email.isNotBlank()) {
                InfoCard { Text(transportUiFmt(isHindi, "ईमेल: {0}", "Email: {0}", session.email), style = MaterialTheme.typography.bodySmall) }
            }
            if (saved) {
                Text(transportUiStr(isHindi, "प्रोफ़ाइल सुरक्षित सहेजी गई!", "Profile saved securely on this device!"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            PrimaryButton(
                text = transportUiStr(isHindi, "प्रोफ़ाइल सहेजें", "Save Profile"),
                leadingIcon = Icons.Rounded.Save,
                enabled = displayName.trim().length >= 2,
                onClick = { DriverSuiteExtraPrefs.saveProfile(context, uid, draft.copy(updatedAtMs = System.currentTimeMillis())); saved = true },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
