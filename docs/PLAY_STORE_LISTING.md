# Google Play Store Listing Skeleton (`com.vivek.schooltransport`)

> **Notice:** Legal & Compliance Review — **Have a lawyer / CA approve** the privacy disclosures, Data Safety declarations, and school data processing terms before publishing to Google Play Console.

---

## 1. Store Metadata
- **App Title (<= 30 chars):** `School Transport` (16 chars)
- **Category:** Education / Maps & Navigation / Productivity (recommend **Productivity** or **Education**)
- **Content Rating:** Everyone / 3+ (no user-generated public content, no ads, no social chat)
- **Ads:** Contains Ads = **NO** (no AdMob or ad SDK included)

### Short Description (English, <= 80 chars)
`View your assigned school bus route, stops, and student list safely.`

### Short Description (Hindi, <= 80 chars)
`अपने स्कूल बस रूट, स्टॉप और छात्रों की सूची सुरक्षित रूप से देखें।`

### Full Description (English)
School Transport is a companion app for authorized school bus drivers.

Key features:
• Sign in securely with your Google account and link your bus using the school-issued link code.
• View today's morning and evening routes, ordered stops, planned timings, and student counts.
• Search assigned students by name, class, section, or roll number at each stop or across the bus.
• Check vehicle document status (Insurance, Fitness, PUC, Permit) in IST dates.
• Share live bus location strictly while a driver-started trip is running, with one-tap Stop from inside the app or the persistent notification.
• Works cleanly offline for saved routes when mobile network is weak.
• Built with privacy first: no parent phone numbers, no home addresses, no ads, and no background tracking between trips.

### Full Description (Hindi)
School Transport अधिकृत स्कूल बस ड्राइवरों के लिए एक सरल और सुरक्षित ऐप है।

मुख्य विशेषताएं:
• अपने Google खाते से सुरक्षित साइन इन करें और स्कूल द्वारा दिए गए लिंक कोड से अपनी बस जोड़ें।
• आज के सुबह और शाम के रूट, क्रमबद्ध स्टॉप, तय समय और छात्रों की संख्या देखें।
• प्रत्येक स्टॉप या पूरी बस के छात्रों को नाम, कक्षा या रोल नंबर से खोजें।
• वाहन दस्तावेज़ (Insurance, Fitness, PUC, Permit) की वैधता जांचें।
• केवल सक्रिय ट्रिप के दौरान लाइव बस लोकेशन साझा करें, और ऐप या नोटिफिकेशन से एक टैप में ट्रिप बंद करें।
• कमज़ोर नेटवर्क में भी पहले से सहेजे गए रूट ऑफ़लाइन देखें।
• गोपनीयता सर्वोपरि: ऐप में अभिभावकों के फ़ोन नंबर, घर का पता, विज्ञापन या ट्रिप के बाहर बैकग्राउंड ट्रैकिंग नहीं हैं।

---

## 2. Data Safety Table (Derived Strictly from Actual Code)

> **Have lawyer / CA approve before Play Console submission.**  
> **Confirm all answers in Google Play Console before publishing.**

| Data Category | Collected? | Shared? | Purpose & Code Basis |
|---|---|---|---|
| **Personal Info — Name & Email** | Yes (via Google Sign-In) | No (only Firebase Auth) | Displayed on driver Profile screen and used for Firebase Authentication (`GoogleAuthHelper.kt`). |
| **Personal Info — User ID (Firebase UID)** | Yes | No | Stored in `busSummaries/{busKey}.driverUids` when driver links a bus and in `busLive/{busKey}.driverUid` during an active trip (`DriverLinkRepository.kt`, `BusLiveRepository.kt`). |
| **Student Roster Displayed (Read-only)** | Accessed (read-only) | No | Read from school-published `busSummaries` (child name, class, section, optional rollNo, optional https photoUrl). Never edited or uploaded by driver app. |
| **Location — Precise Location** | **Yes (only during user-started trip)** | **Yes (only while trip is running: shared via `busLive/{busKey}` with school admins & parents of students on that bus)** | User-initiated trip sharing via `BusTripForegroundService` (`foregroundServiceType="location"`) + `FusedLocationProviderClient`. Never collected when no trip is running; no `ACCESS_BACKGROUND_LOCATION`. |
| **Contacts / Phone Numbers / SMS** | **No** | **No** | No phone numbers or addresses are stored or displayed anywhere in the app. |
| **App Activity & Diagnostics — Crash Logs** | Yes (Release builds) | No | Firebase Crashlytics (`AppConfigManager.kt`) logs non-PII crash diagnostics and non-PII flags. |
| **App Info & Performance — Remote Config / App Check** | Yes | No | Firebase Remote Config & optional App Check (`AppConfigManager.kt`). |
| **Device Lock / Biometric** | Processed locally only | No | Optional `BiometricPrompt` (`MainActivity.kt`) verified on-device via Android OS; never leaves device. |

### Security Practices Declarations
- **Data encrypted in transit:** Yes (HTTPS enforced via `usesCleartextTraffic="false"` and `network_security_config.xml`).
- **Users can request account deletion:** Yes — In-app **Delete my account** flow in Settings ends any running trip, unlinks all assigned buses, deletes the Firebase Auth account (with Google re-auth fallback), and wipes all local preferences (`AccountDeletionStateMachine.kt`).
- **Auto Backup disabled:** `android:allowBackup="false"` with explicit exclusions in `backup_rules.xml` and `data_extraction_rules.xml`.

---

## 3. Location Declaration & Prominent Disclosure (`Play Console` Checklist)

> **Have lawyer / CA approve disclosure copy & privacy policy.**  
> **Confirm exact Play Console questionnaire answers during submission.**

### A. In-App Prominent Disclosure (`TripConsentScreen.kt`)
Shown **every time** before requesting location/notification permissions or starting a trip (not hidden in Settings):
- **What is shared:** Only this bus's live GPS location, speed, heading, and next stop while your trip is running. Visible only to the school and parents of students on this bus.
- **What is NOT shared:** No location is shared before you tap Start or after you tap End trip. No background tracking between trips, and no personal contacts, photos, or phone files are collected.
- **How to stop:** Tap `"End trip"` inside the app or tap `"Trip running — Stop"` on the notification bar at any moment.

### B. Play Console Foreground Service Declaration (`location`)
- **Foreground service types declared in Manifest:** `location` (`BusTripForegroundService`, `android:exported="false"`).
- **Is `ACCESS_BACKGROUND_LOCATION` requested?** **NO.** Location runs strictly in a user-initiated Foreground Service with a visible persistent notification (`Trip running — Stop`) while the driver's trip is active.
- **Justification:** Core driver trip-sharing functionality allowing parents and school transport staff to see live bus arrival while the screen locks or switches to maps during an active school route.
- **Impact of denial:** Route viewing and student lists continue to work read-only; starting a live trip is blocked with a calm explanation and Settings link.

### C. Demo Video Script for Play Review (~45–60s)
1. Open **School Transport** -> show Home bus card with **Start trip** button (also works in Demo Mode without sign-in).
2. Tap **Start trip** -> pause 3s on the **Before Starting Trip** prominent disclosure screen (`What is shared`, `What is NOT shared`, `How to stop`).
3. Tap **I agree — Start trip** -> grant **"While using the app"** precise location + notification permission.
4. Show **Trip running** screen + pull down Android shade showing the persistent `"Trip running · ..."` notification with the **"Trip running — Stop"** action button.
5. Lock screen or press Home briefly, then pull down notification -> tap **"Trip running — Stop"** (or tap **End trip** inside the app) and confirm location updates stop immediately.

