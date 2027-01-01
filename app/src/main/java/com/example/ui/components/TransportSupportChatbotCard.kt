package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.SupportAgent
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.design.DesignSpacing
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.components.appTestTag
import com.example.ui.i18n.TransportLangCatalogRegistry
import com.example.ui.theme.LocalTransportArchPalette
import com.example.ui.theme.LocalTransportArchSpec
import com.example.ui.theme.transportShapeFor

data class TransportSupportFaqItem(
    val id: String,
    val keywords: List<String>,
    val questionByLang: Map<String, String>,
    val answerByLang: Map<String, String>
)

data class TransportSupportChatMsg(
    val id: Int,
    val isUser: Boolean,
    val text: String
)

object TransportSupportChatbotEngine {

    private fun pick(map: Map<String, String>, langCode: String, isHindi: Boolean): String {
        val clean = langCode.trim().lowercase().ifBlank { "en" }
        if (clean == "en" && isHindi) return map["hi"] ?: map["en"].orEmpty()
        return map[clean] ?: map["en"].orEmpty()
    }

    val faqs: List<TransportSupportFaqItem> = listOf(
        TransportSupportFaqItem(
            id = "gps_manual",
            keywords = listOf("gps", "manual", "trip", "start", "bus", "ट्रिप", "बस", "मैनुअल", "যাত্রা", "பயணம்", "ట్రిప్", "ಟ್ರಿಪ್", "ട്രിപ്പ്", "ਟ੍ਰਿਪ", "ଯାତ୍ରା", "যাত্ৰা", "ٹرپ"),
            questionByLang = mapOf(
                "en" to "Manual trip vs Live GPS?",
                "hi" to "मैनुअल ट्रिप या लाइव GPS?",
                "mr" to "मॅन्युअल ट्रिप किंवा थेट GPS?",
                "gu" to "મેન્યુઅલ ટ્રીપ કે લાઇવ GPS?",
                "bn" to "ম্যানুয়াল ট্রিপ না লাইভ GPS?",
                "ta" to "கைமுறை பயணம் அல்லது நேரடி GPS?",
                "te" to "మాన్యువల్ ట్రిప్ లేదా లైవ్ GPS?",
                "kn" to "ಮ್ಯಾನುಯಲ್ ಟ್ರಿಪ್ ಅಥವಾ ಲೈವ್ GPS?",
                "ml" to "മാനുവൽ ട്രിപ്പ് അല്ലെങ്കിൽ ലൈവ് GPS?",
                "pa" to "ਮੈਨੁਅਲ ਟ੍ਰਿਪ ਜਾਂ ਲਾਈਵ GPS?",
                "or" to "ମାନୁଆଲ୍ ଟ୍ରିପ୍ ନା ଲାଇଭ୍ GPS?",
                "as" to "মেনুৱেল ট্ৰিপ নে লাইভ GPS?",
                "ur" to "مینوئل ٹرپ یا لائیو GPS؟"
            ),
            answerByLang = mapOf(
                "en" to "When Live GPS is enabled by the school, grant location permission to share live location. Otherwise, start a Manual trip and mark stops offline.",
                "hi" to "स्कूल द्वारा लाइव GPS चालू होने पर लोकेशन अनुमति दें। वरना मैनुअल ट्रिप शुरू करें और बिना नेटवर्क भी स्टॉप मार्क करें।",
                "mr" to "शाळेने थेट GPS सुरू केल्यास लोकेशन परवानगी द्या, नाहीतर मॅन्युअल ट्रिप चालवा.",
                "gu" to "શાળાએ લાઇવ GPS ચાલુ કર્યું હોય તો લોકેશન મંજૂરી આપો, નહીંતર મેન્યુઅલ ટ્રીપ ચલાવો.",
                "bn" to "লাইভ GPS চালু থাকলে লোকেশন অনুমতি দিন, নইলে ম্যানুয়াল ট্রিপ চালান।",
                "ta" to "நேரடி GPS இயக்கப்பட்டால் இருப்பிட அனுமதி அளிக்கவும்; இல்லாவிட்டால் கைமுறை பயணத்தைத் தொடங்கவும்.",
                "te" to "లైవ్ GPS ఉంటే లొకేషన్ అనుమతి ఇవ్వండి; లేదంటే మాన్యువల్ ట్రిప్ నడపండి.",
                "kn" to "ಲೈವ್ GPS ಇದ್ದರೆ ಲೊಕೇಶನ್ ಅನುಮತಿ ನೀಡಿ; ಇಲ್ಲದಿದ್ದರೆ ಮ್ಯಾನುಯಲ್ ಟ್ರಿಪ್ ನಡೆಸಿ.",
                "ml" to "ലൈവ് GPS ഉണ്ടെങ്കിൽ ലൊക്കേഷൻ അനുമതി നൽകുക; ഇല്ലെങ്കിൽ മാനുവൽ ട്രിപ്പ് തുടങ്ങുക.",
                "pa" to "ਲਾਈਵ GPS ਹੋਣ 'ਤੇ ਲੋਕੇਸ਼ਨ ਇਜਾਜ਼ਤ ਦਿਓ, ਨਹੀਂ ਤਾਂ ਮੈਨੁਅਲ ਟ੍ਰਿਪ ਚਲਾਓ।",
                "or" to "ଲାଇଭ୍ GPS ଥିଲେ ଲୋକେସନ୍ ଅନୁମତି ଦିଅନ୍ତୁ, ନଚେତ୍ ମାନୁଆଲ୍ ଟ୍ରିପ୍ ଚଲାନ୍ତୁ।",
                "as" to "লাইভ GPS থাকিলে লকেচন অনুমতি দিয়ক, নহ'লে মেনুৱেল ট্ৰিপ চলাওক।",
                "ur" to "لائیو GPS آن ہونے پر لوکیشن کی اجازت دیں، ورنہ مینوئل ٹرپ شروع کریں۔"
            )
        ),
        TransportSupportFaqItem(
            id = "boarding",
            keywords = listOf("board", "student", "absent", "child", "drop", "बोर्डिंग", "छात्र", "बच्चे", "অনুপস্থিত", "மாணவர்", "విద్యార్థి", "ವಿದ್ಯಾರ್ಥಿ", "വിദ്യാർത്ഥി", "ਵਿਦਿਆਰਥੀ", "ଛାତ୍ର", "ছাত্ৰ", "طالب"),
            questionByLang = mapOf(
                "en" to "How to mark student boarding?",
                "hi" to "छात्र की बोर्डिंग कैसे दर्ज करें?",
                "mr" to "विद्यार्थ्याची बोर्डिंग कशी नोंदवायची?",
                "gu" to "વિદ્યાર્થીની બોર્ડિંગ કેવી રીતે નોંધવી?",
                "bn" to "ছাত্রের বোর্ডিং কীভাবে নথিভুক্ত করব?",
                "ta" to "மாணவர் ஏறியதை எவ்வாறு குறிப்பது?",
                "te" to "విద్యార్థి బోర్డింగ్ ఎలా నమోదు చేయాలి?",
                "kn" to "ವಿದ್ಯಾರ್ಥಿ ಬೋರ್ಡಿಂಗ್ ಹೇಗೆ ದಾಖಲಿಸಬೇಕು?",
                "ml" to "വിദ്യാർത്ഥി ബോർഡിംഗ് എങ്ങനെ അടയാളപ്പെടുത്താം?",
                "pa" to "ਵਿਦਿਆਰਥੀ ਬੋਰਡਿੰਗ ਕਿਵੇਂ ਦਰਜ ਕਰੀਏ?",
                "or" to "ଛାତ୍ର ବୋର୍ଡିଂ କିପରି ନথিଭୁକ୍ତ କରିବେ?",
                "as" to "ছাত্ৰৰ বৰ্ডিং কেনেকৈ চিহ্নিত কৰিব?",
                "ur" to "طالب علم کی بورڈنگ کیسے درج کریں؟"
            ),
            answerByLang = mapOf(
                "en" to "Tap Trip → active stop, then tap Boarded, Dropped, or Absent next to each child. Updates queue safely offline and sync when back online.",
                "hi" to "ट्रिप → सक्रिय स्टॉप खोलें और बच्चे के सामने चढ़े, उतरे या अनुपस्थित दबाएँ। ऑफ़लाइन में भी अपडेट सुरक्षित रहता है।",
                "mr" to "ट्रिप → स्टॉप उघडा आणि प्रत्येक विद्यार्थ्यासमोर स्थिती निवडा.",
                "gu" to "ટ્રીપ → સ્ટોપ ખોલીને દરેક વિદ્યાર્થીની સ્થિતિ પસંદ કરો.",
                "bn" to "ট্রিপ → স্টপ খুলে প্রতিটি শিক্ষার্থীর অবস্থা চিহ্নিত করুন।",
                "ta" to "பயணம் → நிறுத்தம் திறந்து மாணவர் நிலையைக் குறிக்கவும்.",
                "te" to "ట్రిప్ → స్టాప్ తెరిచి విద్యార్థి స్థితిని నమోదు చేయండి.",
                "kn" to "ಟ್ರಿಪ್ → ಸ್ಟಾಪ್ ತೆರೆದು ವಿದ್ಯಾರ್ಥಿ ಸ್ಥಿತಿ ಗುರುತಿಸಿ.",
                "ml" to "ട്രിപ്പ് → സ്റ്റോപ്പ് തുറന്ന് വിദ്യാർത്ഥിയുടെ നില അടയാളപ്പെടുത്തുക.",
                "pa" to "ਟ੍ਰਿਪ → ਸਟਾਪ ਖੋਲ੍ਹ ਕੇ ਵਿਦਿਆਰਥੀ ਦੀ ਸਥਿਤੀ ਚੁਣੋ।",
                "or" to "ଟ୍ରିପ୍ → ଷ୍ଟପ୍ ଖୋଲି ଛାତ୍ରଙ୍କ ସ୍ଥିତି ଚିହ୍ନଟ କରନ୍ତୁ।",
                "as" to "ট্ৰিপ → ষ্টপ খুলি ছাত্ৰৰ অৱস্থা চিহ্নিত কৰক।",
                "ur" to "ٹرپ → اسٹاپ کھول کر ہر بچے کی حالت درج کریں۔"
            )
        ),
        TransportSupportFaqItem(
            id = "battery_theme",
            keywords = listOf("battery", "theme", "language", "dark", "light", "बैटरी", "थीम", "भाषा", "ব্যাটারি", "பேட்டரி", "బ్యాటరీ", "ಬ್ಯಾಟರಿ", "ബാറ്ററി", "ਬੈਟਰੀ", "ବ୍ୟାଟେରୀ", "বেটাৰী", "بیٹری"),
            questionByLang = mapOf(
                "en" to "Battery tip, 5 themes & 13 languages?",
                "hi" to "बैटरी, 5 थीम व 13 भाषाएँ?",
                "mr" to "बॅटरी, 5 थीम आणि 13 भाषा?",
                "gu" to "બેટરી, 5 થીમ અને 13 ભાષા?",
                "bn" to "ব্যাটারি, ৫ থিম ও ১৩ ভাষা?",
                "ta" to "பேட்டரி, 5 தீம் & 13 மொழி?",
                "te" to "బ్యాటరీ, 5 థీమ్ & 13 భాషలు?",
                "kn" to "ಬ್ಯಾಟರಿ, 5 ಥೀಮ್ & 13 ಭಾಷೆ?",
                "ml" to "ബാറ്ററി, 5 തീം & 13 ഭാഷ?",
                "pa" to "ਬੈਟਰੀ, 5 ਥੀਮ ਤੇ 13 ਭਾਸ਼ਾਵਾਂ?",
                "or" to "ବ୍ୟାଟେରୀ, 5 ଥିମ୍ ଓ 13 ଭାଷା?",
                "as" to "বেটাৰী, ৫ থীম আৰু ১৩ ভাষা?",
                "ur" to "بیٹری، 5 تھیمز اور 13 زبانیں؟"
            ),
            answerByLang = mapOf(
                "en" to "Set Battery Optimization to Unrestricted for uninterrupted GPS tracking. Switch any of the 13 Indian languages (incl. Urdu RTL) and 5 flagship UI themes right in Settings.",
                "hi" to "लगातार GPS ट्रैकिंग के लिए बैटरी सेटिंग को अनरेस्ट्रिक्टेड रखें। यहीं सेटिंग्स से 13 भारतीय भाषाएँ (उर्दू RTL सहित) और 5 अलग UI थीम बदलें।",
                "mr" to "अखंड GPS साठी बॅटरी अनरेस्ट्रिक्टेड ठेवा. सेटिंग्समधून 13 भाषा (उर्दू RTL सह) व 5 थीम बदला.",
                "gu" to "સતત GPS માટે બેટરી અનરેસ્ટ્રિક્ટેડ રાખો. સેટિંગ્સમાંથી 13 ભાષા (ઉર્દૂ RTL સાથે) અને 5 થીમ બદલો.",
                "bn" to "নিরবচ্ছিন্ন GPS-এর জন্য ব্যাটারি আনরেস্ট্রিক্টেড রাখুন। সেটিংস থেকে ১৩ ভাষা (উর্দু RTL সহ) ও ৫ থিম বদলান।",
                "ta" to "தடையற்ற GPS-க்கு பேட்டரி கட்டுப்பாட்டை நீக்கவும். அமைப்புகளில் 13 மொழிகளும் (உருது RTL உட்பட) 5 தீம்களும் உள்ளன.",
                "te" to "నిరంతర GPS కోసం బ్యాటరీ ఆప్టిమైజేషన్ ఆఫ్ చేయండి. సెట్టింగ్స్‌లో 13 భాషలు (ఉర్దూ RTL తో) & 5 థీమ్‌లు మార్చండి.",
                "kn" to "ನಿರಂತರ GPS ಗಾಗಿ ಬ್ಯಾಟರಿ ಆಪ್ಟಿಮೈಸೇಶನ್ ಆಫ್ ಮಾಡಿ. ಸೆಟ್ಟಿಂಗ್ಸ್‌ನಲ್ಲಿ 13 ಭಾಷೆಗಳು (ಉರ್ದು RTL ಸಹಿತ) ಮತ್ತು 5 ಥೀಮ್‌ಗಳಿವೆ.",
                "ml" to "തടസ്സമില്ലാത്ത GPS-നായി ബാറ്ററി അനിയന്ത്രിതമായി വയ്ക്കുക. 13 ഭാഷകളും (ഉർദു RTL ഉൾപ്പെടെ) 5 തീമുകളും ഇവിടെയുണ്ട്.",
                "pa" to "ਲਗਾਤਾਰ GPS ਲਈ ਬੈਟਰੀ ਅਨਰਿਸਟ੍ਰਿਕਟਡ ਰੱਖੋ। ਸੈਟਿੰਗਾਂ ਤੋਂ 13 ਭਾਸ਼ਾਵਾਂ (ਉਰਦੂ RTL ਸਮੇਤ) ਤੇ 5 ਥੀਮ ਬਦਲੋ।",
                "or" to "ନିରନ୍ତର GPS ପାଇଁ ବ୍ୟାଟେରୀ ଅନରେଷ୍ଟ୍ରିକ୍ଟେଡ୍ ରଖନ୍ତୁ। ସେଟିଙ୍ଗସ୍‌ରୁ 13 ଭାଷା (ଉର୍ଦ୍ଦୁ RTL ସହିତ) ଓ 5 ଥିମ୍ ବଦଳାନ୍ତୁ।",
                "as" to "অবিৰত GPS-ৰ বাবে বেটাৰী আনৰেষ্ট্ৰিক্টেড ৰাখক। ছেটিংছৰ পৰা ১৩ ভাষা (উৰ্দু RTL সহ) আৰু ৫ থীম সলাওক।",
                "ur" to "مسلسل GPS کے لیے بیٹری کو غیر محدود رکھیں۔ سیٹنگز میں 13 زبانیں (اردو RTL کے ساتھ) اور 5 تھیمز دستیاب ہیں۔"
            )
        )
    )

    private val titleMap = mapOf(
        "en" to "Instant Help Assistant (Offline)",
        "hi" to "त्वरित सहायता चैटबॉट (ऑफ़लाइन)",
        "mr" to "त्वरित मदत चॅटबॉट (ऑफलाइन)",
        "gu" to "ઝડપી સહાય ચેટબોટ (ઓફલાઇન)",
        "bn" to "তাৎক্ষণিক সহায়তা চ্যাটবট (অফলাইন)",
        "ta" to "உடனடி உதவி சாட்பாட் (ஆஃப்லைன்)",
        "te" to "తక్షణ సహాయ చాట్‌బాట్ (ఆఫ్‌లైన్)",
        "kn" to "ತ್ವರಿತ ಸಹಾಯ ಚಾಟ್‌ಬಾಟ್ (ಆಫ್‌ಲೈನ್)",
        "ml" to "തൽക്ഷണ സഹായ ചാറ്റ്‌ബോട്ട് (ഓഫ്‌ലൈൻ)",
        "pa" to "ਤੁਰੰਤ ਸਹਾਇਤਾ ਚੈਟਬੌਟ (ਆਫ਼ਲਾਈਨ)",
        "or" to "ତୁରନ୍ତ ସହାୟତା ଚାଟବଟ୍ (ଅଫଲାଇନ୍)",
        "as" to "তাৎক্ষণিক সহায় চেটবট (অফলাইন)",
        "ur" to "فوری مدد چیٹ بوٹ (آف لائن)"
    )

    private val greetMap = mapOf(
        "en" to "Hi! Tap a quick question or type gps, boarding, battery, or theme.",
        "hi" to "नमस्ते! सवाल चुनें या GPS, बोर्डिंग, बैटरी, या थीम लिखें।",
        "mr" to "नमस्कार! प्रश्न निवडा किंवा GPS, बोर्डिंग, बॅटरी लिहा.",
        "gu" to "નમસ્તે! પ્રશ્ન પસંદ કરો અથવા GPS, બોર્ડિંગ, બેટરી લખો.",
        "bn" to "নমস্কার! প্রশ্ন বাছুন বা GPS, বোর্ডিং, ব্যাটারি লিখুন।",
        "ta" to "வணக்கம்! கேள்வியைத் தட்டவும் அல்லது GPS, பேட்டரி என்று எழுதுங்கள்.",
        "te" to "నమస్కారం! ప్రశ్న ఎంచుకోండి లేదా GPS, బోర్డింగ్, బ్యాటరీ రాయండి.",
        "kn" to "ನಮಸ್ಕಾರ! ಪ್ರಶ್ನೆ ಆರಿಸಿ ಅಥವಾ GPS, ಬೋರ್ಡಿಂಗ್, ಬ್ಯಾಟರಿ ಬರೆಯಿರಿ.",
        "ml" to "നമസ്കാരം! ചോദ്യം തിരഞ്ഞെടുക്കുക അല്ലെങ്കിൽ GPS, ബാറ്ററി എഴുതുക.",
        "pa" to "ਸਤ ਸ੍ਰੀ ਅਕਾਲ! ਸਵਾਲ ਚੁਣੋ ਜਾਂ GPS, ਬੋਰਡਿੰਗ, ਬੈਟਰੀ ਲਿਖੋ।",
        "or" to "ନମସ୍କାର! ପ୍ରଶ୍ନ ବାଛନ୍ତୁ ବା GPS, ବୋର୍ଡିଂ, ବ୍ୟାଟେରୀ ଲେଖନ୍ତୁ।",
        "as" to "নমস্কাৰ! প্ৰশ্ন বাছক বা GPS, বৰ্ডিং, বেটাৰী লিখক।",
        "ur" to "آداب! سوال منتخب کریں یا GPS، بورڈنگ، بیٹری لکھیں۔"
    )

    private val placeholderMap = mapOf(
        "en" to "Ask a question…",
        "hi" to "सवाल लिखें…",
        "mr" to "प्रश्न लिहा…",
        "gu" to "પ્રશ્ન લખો…",
        "bn" to "প্রশ্ন লিখুন…",
        "ta" to "கேள்வி கேளுங்கள்…",
        "te" to "ప్రశ్న అడగండి…",
        "kn" to "ಪ್ರಶ್ನೆ ಕೇಳಿ…",
        "ml" to "ചോദ്യം ചോദിക്കുക…",
        "pa" to "ਸਵਾਲ ਲਿਖੋ…",
        "or" to "ପ୍ରଶ୍ନ ଲେଖନ୍ତୁ…",
        "as" to "প্ৰশ্ন লিখক…",
        "ur" to "سوال لکھیں…"
    )

    fun title(langCode: String, isHindi: Boolean): String = pick(titleMap, langCode, isHindi)
    fun greeting(langCode: String, isHindi: Boolean): String = pick(greetMap, langCode, isHindi)
    fun placeholder(langCode: String, isHindi: Boolean): String = pick(placeholderMap, langCode, isHindi)
    fun question(item: TransportSupportFaqItem, langCode: String, isHindi: Boolean): String = pick(item.questionByLang, langCode, isHindi)
    fun answer(item: TransportSupportFaqItem, langCode: String, isHindi: Boolean): String = pick(item.answerByLang, langCode, isHindi)

    fun reply(query: String, langCode: String, isHindi: Boolean): String {
        val q = query.trim().lowercase()
        if (q.isBlank()) return greeting(langCode, isHindi)
        val match = faqs.firstOrNull { faq -> faq.keywords.any { kw -> q.contains(kw.lowercase()) } }
        return if (match != null) answer(match, langCode, isHindi) else greeting(langCode, isHindi)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransportSupportChatbotCard(
    isHindi: Boolean,
    modifier: Modifier = Modifier,
    langCode: String = TransportLangCatalogRegistry.activeLanguageCode.value
) {
    val arch = LocalTransportArchSpec.current
    val palette = LocalTransportArchPalette.current
    var input by remember { mutableStateOf("") }
    var messages by remember(langCode, isHindi) {
        mutableStateOf(listOf(TransportSupportChatMsg(0, false, TransportSupportChatbotEngine.greeting(langCode, isHindi))))
    }

    fun appendPair(q: String, a: String) {
        val next = (messages.lastOrNull()?.id ?: 0) + 1
        messages = (messages + TransportSupportChatMsg(next, true, q) + TransportSupportChatMsg(next + 1, false, a)).takeLast(6)
    }

    InfoCard(modifier = modifier.appTestTag("transport_support_chatbot_card")) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
        ) {
            Icon(Icons.Rounded.SupportAgent, contentDescription = null, tint = palette.primary) // decorative
            Text(
                text = TransportSupportChatbotEngine.title(langCode, isHindi),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
        ) {
            TransportSupportChatbotEngine.faqs.forEach { faq ->
                val q = TransportSupportChatbotEngine.question(faq, langCode, isHindi)
                FilterChip(
                    selected = false,
                    onClick = { appendPair(q, TransportSupportChatbotEngine.answer(faq, langCode, isHindi)) },
                    label = { Text(q, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .appTestTag("transport_faq_chip_${faq.id}")
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(DesignSpacing.xs)) {
            messages.forEach { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        shape = transportShapeFor(arch, arch.cornerSmallDp),
                        color = if (msg.isUser) palette.primaryContainer else palette.surfaceVariant,
                        border = BorderStroke(1.dp, palette.border.copy(alpha = 0.5f)),
                        modifier = Modifier.widthIn(max = 280.dp)
                    ) {
                        Text(
                            text = msg.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (msg.isUser) palette.onPrimaryContainer else palette.textPrimary,
                            modifier = Modifier.padding(DesignSpacing.xs)
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.xs)
        ) {
            FormField(
                value = input,
                onValueChange = { input = it },
                label = TransportSupportChatbotEngine.placeholder(langCode, isHindi),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .appTestTag("transport_faq_input")
            )
            val sendShape = transportShapeFor(arch, arch.cornerButtonDp)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(sendShape)
                    .background(palette.primary, sendShape),
                contentAlignment = Alignment.Center
            ) {
                IconButton(
                    onClick = {
                        val trimmed = input.trim()
                        if (trimmed.isNotEmpty()) {
                            appendPair(trimmed, TransportSupportChatbotEngine.reply(trimmed, langCode, isHindi))
                            input = ""
                        }
                    },
                    modifier = Modifier.appTestTag("transport_faq_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = TransportSupportChatbotEngine.title(langCode, isHindi),
                        tint = palette.onPrimary
                    )
                }
            }
        }
    }
}
