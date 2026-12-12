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
School Transport is a read-only companion app for authorized school bus drivers.

Key features:
• Sign in securely with your Google account and link your bus using the school-issued link code.
• View today's morning and evening routes, ordered stops, planned timings, and student counts.
• Search assigned students by name, class, section, or roll number at each stop or across the bus.
• Check vehicle document status (Insurance, Fitness, PUC, Permit) in IST dates.
• Works cleanly offline using cached route summaries when mobile network is weak.
• Built with privacy first: no parent phone numbers, no home addresses, no ads, and no background tracking.

### Full Description (Hindi)
School Transport अधिकृत स्कूल बस ड्राइवरों के लिए एक सरल, केवल-देखने वाला ऐप है।

मुख्य विशेषताएं:
• अपने Google खाते से सुरक्षित साइन इन करें और स्कूल द्वारा दिए गए लिंक कोड से अपनी बस जोड़ें।
• आज के सुबह और शाम के रूट, क्रमबद्ध स्टॉप, तय समय और छात्रों की संख्या देखें।
• प्रत्येक स्टॉप या पूरी बस के छात्रों को नाम, कक्षा या रोल नंबर से खोजें।
• वाहन दस्तावेज़ (Insurance, Fitness, PUC, Permit) की वैधता जांचें।
• कमज़ोर नेटवर्क में भी पहले से सहेजे गए रूट ऑफ़लाइन देखें।
• गोपनीयता सर्वोपरि: ऐप में अभिभावकों के फ़ोन नंबर, घर का पता या विज्ञापन नहीं हैं।

---

## 2. Data Safety Table (Derived Strictly from Actual Code)

> **Have lawyer / CA approve before Play Console submission.**

| Data Category | Collected? | Shared? | Purpose & Code Basis |
|---|---|---|---|
| **Personal Info — Name & Email** | Yes (via Google Sign-In) | No (only Firebase Auth) | Displayed on driver Profile screen and used for Firebase Authentication (`GoogleAuthHelper.kt`). |
| **Personal Info — User ID (Firebase UID)** | Yes | No | Stored in `busSummaries/{busKey}.driverUids` when driver links a bus; used in Firestore query & self-unlink (`DriverLinkRepository.kt`). |
| **Student Roster Displayed (Read-only)** | Accessed (read-only) | No | Read from school-published `busSummaries` (child name, class, section, optional rollNo, optional https photoUrl). Never edited or uploaded by driver app. |
| **Location (Precise / Approximate)** | **No** | **No** | No location permissions (`ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` absent from `AndroidManifest.xml`). |
| **Contacts / Phone Numbers / SMS** | **No** | **No** | No phone numbers or addresses are stored or displayed anywhere in the app. |
| **App Activity & Diagnostics — Crash Logs** | Yes (Release builds) | No | Firebase Crashlytics (`AppConfigManager.kt`) logs non-PII crash diagnostics and non-PII flags. |
| **App Info & Performance — Remote Config / App Check** | Yes | No | Firebase Remote Config & optional App Check (`AppConfigManager.kt`). |
| **Device Lock / Biometric** | Processed locally only | No | Optional `BiometricPrompt` (`MainActivity.kt`) verified on-device via Android OS; never leaves device. |

### Security Practices Declarations
- **Data encrypted in transit:** Yes (HTTPS enforced via `usesCleartextTraffic="false"` and `network_security_config.xml`).
- **Users can request account deletion:** Yes — In-app **Delete my account** flow in Settings unlinks all assigned buses, deletes the Firebase Auth account (with Google re-auth fallback), and wipes all local preferences (`AccountDeletionStateMachine.kt`).
- **Auto Backup disabled:** `android:allowBackup="false"` with explicit exclusions in `backup_rules.xml` and `data_extraction_rules.xml`.
