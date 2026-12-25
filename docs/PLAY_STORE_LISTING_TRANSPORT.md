# Google Play Store Listing — School Transport (`com.vivek.schooltransport`)

यह दस्तावेज़ **School Transport** (`com.vivek.schooltransport`) ऐप की वास्तविक कोडबेस (`AndroidManifest.xml`, `SettingsScreen.kt`, `TripConsentScreen.kt`, `Data Inventory`, व `Play Permissions Audit`) के आधार पर तैयार Play Store Listing, Data Safety और Permissions पैक है।
- **ईमेल/संपर्क नियम:** इस सार्वजनिक दस्तावेज़ में कोई निजी ईमेल नहीं है — केवल **`[OWNER TO CONFIRM: support contact]`** लिखा गया है।
- **कानूनी / कर / Play शुल्क नियम:** किसी भी कानूनी, GST, Play Console शुल्क या नियामक दावे का मनगढ़ंत अनुमान नहीं जोड़ा गया है — हर ऐसे बिंदु पर **`[OWNER TO CONFIRM — CA/वकील की समीक्षा]`** अंकित है।

---

## 1. Store Listing Metadata (English & Hindi)

- **App Name (`<= 30` chars):** `School Transport` (16 अक्षर; `strings.xml` व `metadata.json` से मेल खाता हुआ)
- **Recommended Category:** **Productivity** या **Education** (`[OWNER TO CONFIRM — Play Console]` में अंतिम श्रेणी चुनें)
- **Target Audience & Content Rating:** ड्राइवर और स्कूल ट्रांसपोर्ट स्टाफ़ के लिए (`Everyone / 3+`, बच्चों पर लक्षित ऐप नहीं — `MAX_AD_CONTENT_RATING_G`, `TAG_FOR_CHILD_DIRECTED_TREATMENT_FALSE`; `[OWNER TO CONFIRM — Play Console]`)
- **Ads & In-App Purchases:**
  - **Contains Ads:** **YES** (`com.google.android.gms.permission.AD_ID` + Google Mobile Ads / UMP SDK मौजूद; केवल तब सक्रिय होता है जब `plan_gating_enabled = true`, `ads_enabled_transport = true`, `FREE`/`OVER_LIMIT` वाहन, UMP consent प्राप्त हो और AdMob unit IDs सेट हों)।
  - **In-App Purchases:** **NO** (कोड में कोई भुगतान फ़्लो या खरीदारी नहीं है)।
- **Store Contact:** `[OWNER TO CONFIRM: support contact]`
- **External Legal URLs (`Privacy Policy`, `Terms of Use`, `Delete Account URL`):**
  - **कोड स्थिति:** जब तक `privacy_policy_url` और `terms_url` में मान्य `https://` लिंक नहीं भरे जाते, ऐप में **Settings → Legal & About** स्क्रीन पर ये दोनों पंक्तियाँ अपने-आप **छिपी** रहती हैं (कोई टूटा या अधूरा "Link not set yet" बटन नहीं दिखता)।
  - होस्टेड `https://` पेज तैयार होते ही Remote Config (`privacy_policy_url`, `terms_url`, `location_notice_url`) या Gradle properties (`-PPRIVACY_POLICY_URL`, `-PTERMS_URL`) व Play Console में जोड़ें (`[OWNER TO CONFIRM — CA/वकील की समीक्षा]`)।

### Short Description (English — `<= 80` chars)
`View your assigned school bus route, stops, and student list safely.`
*(लंबाई: 68 अक्षर)*

### Short Description (Hindi — `<= 80` chars)
`अपने स्कूल बस रूट, स्टॉप और छात्रों की सूची सुरक्षित रूप से देखें।`
*(लंबाई: 66 अक्षर)*

### Full Description (English)
School Transport is a dedicated companion app for authorized school bus drivers and helpers.

Key features:
• Sign in securely with Google and join your school via a school code + admin approval or an invite code, then link your assigned bus.
• View today's morning and evening routes, ordered stops, planned timings, and student counts.
• Search assigned students by name, class, section, or roll number at any stop or across the route.
• Review vehicle and driver document expiry dates (Insurance, Fitness, PUC, Permit, Driving Licence, Medical Certificate, Police Verification, Safety Training) in IST.
• Share live bus location on GPS-enabled school vehicles strictly while a driver-started trip is running, or tap stops manually on manual-mode vehicles — with one-tap Stop anytime in-app or from the trip notification.
• Mark student Boarding, Drop, or Absent with one tap (including offline queuing, bulk stop/school actions, and 2-minute undo).
• Check an automatic End-of-Trip Summary and 7-day Trip History (duration, distance, stop arrivals, and attendance counts).
• Works reliably when mobile network drops: saved routes, cached history, and bounded boarding/summary queues sync automatically once online.
• Privacy-conscious by design: no parent phone numbers, no home addresses, and no background location tracking between trips.

### Full Description (Hindi)
School Transport अधिकृत स्कूल बस ड्राइवरों और सहायकों के लिए एक सरल व सुरक्षित ऐप है।

मुख्य विशेषताएँ:
• अपने Google खाते से सुरक्षित साइन इन करें, स्कूल कोड व एडमिन स्वीकृति या निमंत्रण कोड से अपने स्कूल से जुड़ें, और दी गई लिंक कोड से अपनी बस जोड़ें।
• आज के सुबह और शाम के रूट, क्रमबद्ध स्टॉप, तय समय और छात्रों की संख्या देखें।
• प्रत्येक स्टॉप या पूरे रूट पर छात्रों को नाम, कक्षा, सेक्शन या रोल नंबर से खोजें।
• वाहन और ड्राइवर दस्तावेज़ों (Insurance, Fitness, PUC, Permit, Driving Licence, Medical Certificate, Police Verification, Safety Training) की समाप्ति तिथि IST में जाँचें।
• केवल सक्रिय GPS ट्रिप चलने के दौरान ही लाइव बस लोकेशन साझा करें (या मैनुअल मोड में स्टॉप टिक करें) — ऐप के अंदर **End trip** या नोटिफिकेशन पर **Trip running — Stop** दबाकर किसी भी क्षण बंद करें।
• एक टैप में छात्रों की बोर्डिंग, ड्रॉप या अनुपस्थिति दर्ज करें (ऑफ़लाइन कतार, स्टॉप/स्कूल बल्क मार्किंग और 2-मिनट अनडू सहित)।
• ट्रिप समाप्त होने पर **Trip Summary** और पिछले 7 दिनों का **Trip History** (अवधि, दूरी, तय स्टॉप और उपस्थिति संख्या) देखें।
• कमज़ोर नेटवर्क या ऑफ़लाइन स्थिति में भी सहेजे गए रूट और बोर्डिंग/सारांश कतार सुरक्षित रहते हैं और इंटरनेट लौटते ही अपने-आप सिंक हो जाते हैं।
• गोपनीयता-केंद्रित डिज़ाइन: अभिभावकों के फ़ोन नंबर या घर का पता नहीं दिखाया जाता, और ट्रिप के बाहर कोई बैकग्राउंड लोकेशन ट्रैकिंग नहीं होती।

---

## 2. Screenshot List (Demo Mode Only — Zero Real PII)

`docs/STORE_GRAPHICS_SPEC.md` के अनुरूप कम से कम 2 (सुझाव: 6) फ़ोन स्क्रीनशॉट **केवल Demo Mode (`Preview Demo Bus`)** में लें:
1. **Home / Bus Overview:** `Demo data` चिप के साथ Bus 07, वाहन दस्तावेज़ स्थिति और **Start trip** कार्ड।
2. **Prominent Location Disclosure (`Before Starting Trip`):** ट्रिप शुरू होने से पहले दिखने वाला स्पष्ट खुलासा ("What is shared / What is NOT shared / How to stop").
3. **Running Trip (`Trip running`):** सक्रिय ट्रिप स्क्रीन, Elapsed समय, Next stop और नीचे **End trip** नियंत्रण (नोटिफिकेशन के साथ अलग शॉट या कॉलआउट)।
4. **Boarding & Drop (`Boarding & Drop`):** स्टॉप-वार छात्र सूची, काउंटर्स (`Boarded / Dropped / Waiting / Absent`) और 1-टैप मार्क + Undo पट्टी।
5. **Trip Summary & History (`Trip Summary` / `Trip History`):** अवधि, दूरी, तय स्टॉप टाइमलाइन और उपस्थिति कुल।
6. **Hindi UI / Settings & Diagnostics:** हिंदी भाषा में सेटिंग्स / लिंक जांच या ड्राइवर दस्तावेज़ स्क्रीन।

- *ज़रूरी ग्राफ़िक्स:* `512 × 512 px` ऐप आइकन (`ic_bus_glyph` से), `1024 × 500 px` फ़ीचर ग्राफ़िक (`[OWNER TO CONFIRM]`).

---

## 3. Data Safety Draft (`docs/DATA_INVENTORY_TRANSPORT.md` से 100% संरेखित)

> **`[OWNER TO CONFIRM — CA/वकील की समीक्षा]`:** नीचे दी गई तालिका केवल वास्तविक Android कोड व `DATA_INVENTORY_TRANSPORT.md` के तथ्यों पर आधारित कच्चा ड्राफ़्ट है। Play Console में अंतिम उत्तर, कानूनी आधार और डेटा प्रोसेसिंग शर्तें **CA / वकील से अनुमोदित** कराकर ही सबमिट करें।

| Data Type (Play Category) | Collected? | Shared? | Ephemeral / Optional / Retention & Code Evidence | Purpose |
|---|---|---|---|---|
| **Location — Precise & Approximate** | **हाँ** (केवल सक्रिय `TripMode.GPS` ट्रिप के दौरान) | **हाँ** (केवल सक्रिय ट्रिप के दौरान `organisations/{orgId}/busLive/{busKey}` के माध्यम से स्कूल और बस के अभिभावकों के साथ) | `MANUAL` ट्रिप या ट्रिप बंद होने पर एकत्र नहीं; ट्रिप समाप्त होते ही `BusLiveRepository.endTrip` में `lat`/`lng`/`accuracyM`/`speedKmh`/`headingDeg`/`nextStopOrder`/`atStop` को **`FieldValue.delete()`** से हटाया जाता है। कोई raw GPS पॉइंट इतिहास सेव नहीं होता। (`BusLiveRepository.kt`, `TripStateMachine.kt`) | App functionality (लाइव बस आगमन दिखाना; विज्ञापनों के लिए **नहीं**) |
| **Personal info — Name, Email, Firebase UID** | **हाँ** (Google Sign-In पर) | **हाँ** (जॉइन किए गए स्कूल के साथ `users/{uid}`, `joinRequests/{uid}`, `members/{uid}`, `busSummaries`, `busLive`, `childBusStatus`, `busTrips`) | Demo guest मोड को छोड़कर साइन-इन आवश्यक। **Delete my account** में Firebase Auth खाता, लोकल डेटा, `driverUids` व `pendingRequests` साफ़ होते हैं; `members/{uid}` स्कूल एडमिन नियंत्रित करता है और `users/{uid}` का मूल doc सर्वर पर रह सकता है (`DATA_INVENTORY_TRANSPORT.md` §2)। | Account management, App functionality |
| **Personal info — Phone number (Driver-entered)** | **हाँ** (केवल Join फॉर्म में ड्राइवर द्वारा स्वयं दर्ज) | **हाँ** (जिस स्कूल को जॉइन अनुरोध भेजा जाए, उसके एडमिन के साथ `joinRequests/{uid}.phone`) | फ़ोन कॉन्टैक्ट्स या SIM से नहीं पढ़ा जाता। Join अनुरोध रद्द करने या Delete my account पर `joinRequests/{uid}` हटाने का best-effort प्रयास होता है। | Account verification / School onboarding |
| **App info & performance — Crash logs & Diagnostics** | **हाँ** (Release में Firebase Crashlytics; डिफ़ॉल्ट चालू, सेटिंग्स में **Crash reports** बंद किया जा सकता है) | **हाँ** (Google Firebase Crashlytics SDK को क्रैश ट्रेस, डिवाइस व ऐप इंस्टॉलेशन जानकारी; Google Play Data Safety नियमों के अनुसार `[OWNER TO CONFIRM — CA/वकील की समीक्षा]`) | सभी कस्टम त्रुटि लॉग `LogScrubber` से ईमेल/फ़ोन/UID/टोकन/निर्देशांक हटाकर केवल त्रुटि कोड व पथ पैटर्न भेजते हैं। लोकल 20-entry `MaskedErrorDiagnosticsStore` sign-out/delete पर साफ़ होता है। | Analytics / Diagnostics (क्रैश व स्थिरता सुधार) |
| **Device or other IDs — Advertising ID (`AD_ID`) & Ad interactions** | **सशर्त हाँ** (केवल तब जब `plan_gating_enabled = true`, `ads_enabled_transport = true`, `FREE`/`OVER_LIMIT` वाहन, UMP सहमति प्राप्त व `ADMOB_APP_ID_TRANSPORT` सेट हो) | **हाँ** (Google AdMob / UMP SDK द्वारा विज्ञापन व सहमति प्रक्रिया के लिए) | डिफ़ॉल्ट (`plan_gating_enabled = false`) या `PAID` वाहन पर `MobileAds.initialize` व UMP कॉल ही नहीं होते (`PlanAndAdsCoordinator.kt`, `AdManager.kt`). | Advertising / Marketing (AdMob) |
| **School-managed records — Child Boarding Status & Trip Summaries** | **हाँ** (`childBusStatus` व `busTrips`) | **हाँ** (स्कूल व उस बच्चे के अधिकृत अभिभावकों से, `[OWNER TO CONFIRM — firestore.rules Main repo]`) | 8-दिन `expireAtMs` (और flag चालू होने पर Firestore `expireAt` TTL, ~24h deletion lag); raw GPS बिंदुओं की सूची कभी सेव नहीं होती। `busSummaries` केवल पढ़े जाते हैं (अभिभावक फ़ोन/पते शामिल नहीं)। | App functionality (बोर्डिंग स्थिति व 7-दिन सारांश) |
| **Contacts / Photos / Files / SMS / Call Logs** | **नहीं** | **नहीं** | कोड में इनमें से कोई अनुमति या संग्रह नहीं है। | — |

- **Transit Encryption:** हाँ (`android:usesCleartextTraffic="false"`, `network_security_config.xml`, Firebase HTTPS)।
- **Auto Backup:** बंद (`android:allowBackup="false"`).
- **In-App & Web Account Deletion:** इन-ऐप रास्ता **Settings → खाता (`Account`) → मेरा खाता डिलीट करें (`Delete my account`)** मौजूद है; Play Console के लिए सार्वजनिक HTTPS Delete-Account वेब पेज URL भरना होगा (`[OWNER TO CONFIRM — CA/वकील की समीक्षा]` + Main repo `docs/legal/`)।

---

## 4. सभी 8 Manifest Permissions & Foreground Service (`docs/PLAY_PERMISSIONS_TRANSPORT.md` से संरेखित)

`app/src/main/AndroidManifest.xml` में कुल **8 `<uses-permission>`** घोषणाएँ हैं (`ACCESS_BACKGROUND_LOCATION`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, स्टोरेज/मीडिया, कैमरा, SMS या कॉन्टैक्ट्स **अनुपस्थित** हैं):

| # | Manifest Permission | प्रकार | कोड में उपयोग व Play Console औचित्य |
|---|---|---|---|
| 1 | `android.permission.INTERNET` | Install-time | Firebase Auth, Firestore (`busSummaries`, `busLive`, `childBusStatus`, `busTrips`, join/link), Remote Config, Crashlytics और सशर्त AdMob/UMP। |
| 2 | `android.permission.ACCESS_NETWORK_STATE` | Install-time | ऑनलाइन/ऑफ़लाइन स्थिति पहचानना और नेटवर्क लौटते ही पेंडिंग बोर्डिंग/सारांश/End-trip कतार अपने-आप सिंक करना (`NetworkConnectivityMonitor.kt`)। |
| 3 | `android.permission.ACCESS_FINE_LOCATION` | Runtime (Dangerous) | **Prominent Disclosure (`TripConsentFlowScreen`) के बाद** केवल सक्रिय `TripMode.GPS` ट्रिप में स्टॉप-सटीक लाइव बस लोकेशन भेजने के लिए (`LocationSource.kt`)। मना करने पर क्रैश नहीं होता; Manual ट्रिप इसके बिना चल सकती है। |
| 4 | `android.permission.ACCESS_COARSE_LOCATION` | Runtime (Dangerous) | Android 12+ पर `ACCESS_FINE_LOCATION` के साथ आवश्यक। केवल Approximate देने पर ऐप T17 की 3-state जाँच (`LOCATION_COARSE_ONLY`) के तहत सटीक लोकेशन चालू करने का साफ़ मार्गदर्शन देता है। |
| 5 | `android.permission.FOREGROUND_SERVICE` | Install-time | केवल सक्रिय GPS ट्रिप चलने के दौरान स्क्रीन बंद होने या दूसरे ऐप पर जाने पर लाइव ट्रिप नोटिफिकेशन व सेवा चालू रखने हेतु (`BusTripForegroundService.kt`)। |
| 6 | `android.permission.FOREGROUND_SERVICE_LOCATION` | Install-time (API 34+) | `AndroidManifest.xml` में `android:foregroundServiceType="location"` (`android:exported="false"`) सेवा के लिए आवश्यक। |
| 7 | `android.permission.POST_NOTIFICATIONS` | Runtime (Dangerous, API 33+) | Android 13+ पर लाइव ट्रिप चलते समय स्थायी नोटिफिकेशन व **`Trip running — Stop`** बटन दिखाने के लिए ताकि ड्राइवर कभी भी शेयरिंग रोक सके। |
| 8 | `com.google.android.gms.permission.AD_ID` | Install-time (Play Services) | Google Mobile Ads / UMP SDK हेतु (`DELAY_APP_MEASUREMENT_INIT="true"`); डिफ़ॉल्ट `plan_gating_enabled = false` व `PAID` वाहनों पर विज्ञापन SDK शुरू नहीं होता। `[OWNER TO CONFIRM — Play Console]` में Advertising ID फॉर्म भरें। |

### Foreground Service (`location`) घोषणा सार
- **Service:** `.location.BusTripForegroundService` (`android:exported="false"`, `foregroundServiceType="location"`, `START_NOT_STICKY`)।
- **Prominent Disclosure:** हर ट्रिप शुरू करने से पहले `TripConsentScreen.kt` पर *"What is shared / What is NOT shared / How to stop"* दिखाया जाता है।
- **Demo Video (~45–60s):** `Before Starting Trip` खुलासा → **I agree — Start trip** → `While using the app` (Precise) + Notification अनुमति → सक्रिय ट्रिप व नोटिफिकेशन पट्टी → **`Trip running — Stop`** दबाकर तुरंत समाप्ति (`busLive` से निर्देशांक डिलीट)। `[OWNER TO CONFIRM — Play Console]`

---

## 5. Background Location घोषणा (कोड से सत्यापित तथ्य)

- **कोड में सत्यापित स्थिति:**
  1. `app/src/main/AndroidManifest.xml` में **`android.permission.ACCESS_BACKGROUND_LOCATION` घोषित नहीं है** (ऐप कभी "Allow all the time" नहीं माँगता; केवल `"While using the app"` माँगता है)।
  2. लोकेशन संग्रह **केवल** ड्राइवर द्वारा शुरू की गई सक्रिय `TripMode.GPS` ट्रिप के दौरान `foregroundServiceType="location"` वाली foreground service में चलता है, जिसमें लगातार स्थायी नोटिफिकेशन व **Stop** नियंत्रण दिखता है।
  3. ट्रिप समाप्त (`End trip` / नोटिफिकेशन `Stop`) होते ही `TripStateMachine.endTrip` लोकेशन कलेक्टर व सेवा बंद करता है और `BusTripForegroundService` `START_NOT_STICKY` होने से फ़ोन रीबूट या ऐप बंद होने पर अपने-आप दोबारा शुरू नहीं होता। `MANUAL` ट्रिप और ट्रिप के बीच में **कोई** लोकेशन संग्रह नहीं होता।
- **निष्कर्ष:** कोड के अनुसार **कोई background location tracking नहीं है**, इसलिए Play Console के Background Location (all-the-time access) फ़ॉर्म की आवश्यकता कोड की ओर से **नहीं** बनती; इसके स्थान पर केवल **Foreground service (`location`)** घोषणा लागू होती है (`[OWNER TO CONFIRM — Play Console]`)।

---

## 6. कानूनी, नियामक व मालिक की अंतिम पुष्टि (`[OWNER TO CONFIRM]`)

- **गोपनीयता नीति, उपयोग की शर्तें, बाल-संरक्षण व स्कूल डेटा अनुबंध (DPDP / स्कूल नीति अनुपालन):** `[OWNER TO CONFIRM — CA/वकील की समीक्षा]`
- **कर, GST, Play Console पंजीकरण शुल्क व AdMob/व्यवसाय कर अनुपालन:** इस दस्तावेज़ में कोई शुल्क या कर आंकड़ा नहीं माना गया है; वास्तविक व्यवसाय व कर दायित्व के लिए **`[OWNER TO CONFIRM — CA/वकील की समीक्षा]`**।
- **Store Contact / Grievance Officer / Support Contact:** `[OWNER TO CONFIRM: support contact]`
- **Data Safety + `AD_ID` + FGS Demo Video + Delete Account Web URL अंतिम Play Console सबमिशन:** `[OWNER TO CONFIRM — Play Console]` व `[OWNER TO CONFIRM — CA/वकील की समीक्षा]`।
