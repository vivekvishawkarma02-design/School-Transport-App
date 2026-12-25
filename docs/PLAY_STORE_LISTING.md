# Google Play Store Listing Skeleton (`com.vivek.schooltransport`)

> **Canonical Transport Listing Doc:** इस ऐप के लिए पूर्ण Play Store Listing, Data Safety (100% `DATA_INVENTORY_TRANSPORT.md` से संरेखित), सभी 8 Manifest Permissions (`PLAY_PERMISSIONS_TRANSPORT.md` से संरेखित) और CA/वकील समीक्षा नोट्स **`docs/PLAY_STORE_LISTING_TRANSPORT.md`** में देखें। यह फ़ाइल उसी से सुसंगत मूल रूपरेखा रखती है।
> **Notice:** Legal & Compliance Review — **Have a lawyer / CA approve** (`[OWNER TO CONFIRM — CA/वकील की समीक्षा]`) the privacy disclosures, Data Safety declarations, and school data processing terms before publishing to Google Play Console.

---

## 1. Store Metadata
- **App Title (<= 30 chars):** `School Transport` (16 chars)
- **Category:** Education / Maps & Navigation / Productivity (recommend **Productivity** or **Education**)
- **Content Rating:** Everyone / 3+ (G-rated child-safe ads via `MAX_AD_CONTENT_RATING_G`, no user-generated public content, no social chat)
- **Ads:** Contains Ads = **YES** (Google Mobile Ads / AdMob + Google UMP consent, displayed only when Remote Config `plan_gating_enabled = true` on `FREE` / `OVER_LIMIT` school vehicles; zero ads on `PAID` school vehicles)
- **In-App Purchases:** **NO** (zero payment flows, pricing, or external purchase links)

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
• Check vehicle & driver document expiry dates (Insurance, Fitness, PUC, Permit, License, Medical, Police, Training) in IST dates.
• Share live bus location on covered GPS school vehicles strictly while a driver-started trip is running, or mark stops manually (`Reached [stop]`) on manual/free plan vehicles — with one-tap Stop anytime.
• Mark student boarding, drop, or absence with one tap (including offline queuing, bulk stop/school actions, and 2-minute undo).
• View an automatic End-of-Trip Summary and 7-day Trip History (duration, distance km, stop arrival times, and attendance totals).
• Works cleanly offline for saved routes, boarding queues, and cached trip history when mobile network is weak.
• Built with privacy first: no parent phone numbers, no home addresses, and no background tracking between trips.

### Full Description (Hindi)
School Transport अधिकृत स्कूल बस ड्राइवरों के लिए एक सरल और सुरक्षित ऐप है।

मुख्य विशेषताएं:
• अपने Google खाते से सुरक्षित साइन इन करें और स्कूल द्वारा दिए गए लिंक कोड से अपनी बस जोड़ें।
• आज के सुबह और शाम के रूट, क्रमबद्ध स्टॉप, तय समय और छात्रों की संख्या देखें।
• प्रत्येक स्टॉप या पूरी बस के छात्रों को नाम, कक्षा या रोल नंबर से खोजें।
• वाहन और ड्राइवर दस्तावेज़ (Insurance, Fitness, PUC, Permit, License, Medical, Police, Training) की वैधता जांचें।
• GPS प्लान वाले स्कूल वाहनों पर केवल सक्रिय ट्रिप के दौरान लाइव लोकेशन साझा करें, या मैनुअल प्लान वाहनों पर एक टैप में स्टॉप चिह्नित करें।
• एक टैप में छात्रों की बोर्डिंग, ड्रॉप या अनुपस्थिति दर्ज करें (ऑफ़लाइन सेव और 2 मिनट अनडू सहित)।
• ट्रिप खत्म होने पर सारांश और पिछले 7 दिनों का ट्रिप इतिहास देखें।
• कमज़ोर नेटवर्क में भी पहले से सहेजे गए रूट और इतिहास ऑफ़लाइन देखें।
• गोपनीयता सर्वोपरि: ऐप में अभिभावकों के फ़ोन नंबर, घर का पता या ट्रिप के बाहर बैकग्राउंड ट्रैकिंग नहीं हैं।

---

## 2. Data Safety Table (Derived Strictly from Actual Code)

> **Have lawyer / CA approve before Play Console submission.**  
> **Confirm all answers in Google Play Console before publishing.**

| Data Category | Collected? | Shared? | Purpose & Code Basis |
|---|---|---|---|
| **Personal Info — Name & Email** | Yes (via Google Sign-In) | Yes (shared with school when driver submits a join request or redeems an invite) | Displayed on driver Profile screen, used for Firebase Auth (`GoogleAuthHelper.kt`), and written to `users/{uid}` and `organisations/{orgId}/joinRequests/{uid}` or `members/{uid}` (`OrgJoinRepository.kt`). App functionality & account management. |
| **Personal Info — Phone Number (User-Entered)** | **Yes (optional/entered by driver on Join form)** | **Yes (shared with the school administrator the driver asks to join)** | Entered voluntarily by the driver on `OrgJoinScreen` and stored in `organisations/{orgId}/joinRequests/{uid}.phone` (and embedded in `message`) so the school administrator can verify the driver before approving membership (`OrgJoinRepository.kt`). Not collected from device contacts/SIM. |
| **Personal Info — User ID (Firebase UID)** | Yes | Yes (with joined school) | Stored in `users/{uid}`, `organisations/{orgId}/joinRequests/{uid}`, `members/{uid}`, `busSummaries/{busKey}.driverUids`, `busLive`, `childBusStatus`, and `busTrips`. |
| **Student Roster & Driver Checks Displayed (Read-only)** | Accessed (read-only) | No | Read from school-published `busSummaries` (child name, class, section, optional rollNo, optional https photoUrl, driver document expiry dates). Never includes parent phones/addresses. |
| **Student Boarding & Drop Status (`childBusStatus`)** | **Yes** | **Yes (shared with school & that child's authorized guardians via M12 rules)** | Driver-marked boarding/drop/absent/not-boarded status, timestamps, and stop order, queued locally offline until synced (`ChildBusStatusRepository.kt`, 8-day TTL `expireAtMs`). App functionality. |
| **Trip Summary History (`busTrips`)** | **Yes** | **Yes (shared with school admins via M12 rules)** | One trip summary doc written per finished trip: start/end time, distance km, stop arrival timestamps, and aggregate attendance counts (`BusTripRepository.kt`, 8-day TTL `expireAtMs`). No raw GPS point trail stored. App functionality. |
| **Location — Precise Location** | **Yes (only on GPS-enabled trips during user-started trip)** | **Yes (only while GPS trip is running: shared via `busLive/{busKey}` with school admins & parents of students on that bus)** | User-initiated trip sharing via `BusTripForegroundService` (`foregroundServiceType="location"`) + `FusedLocationProviderClient`. Never collected on `FREE`/`OVER_LIMIT` manual vehicles or between trips; no `ACCESS_BACKGROUND_LOCATION`. |
| **Device or Other IDs — Advertising ID (`AD_ID`) & Ad Interactions** | **Yes (via Google Mobile Ads / UMP SDK on eligible `FREE`/`OVER_LIMIT` sessions when `plan_gating_enabled = true`)** | **Yes (processed by Google AdMob / UMP SDK for ad delivery & consent)** | Configured via `com.google.android.gms.permission.AD_ID`, `DELAY_APP_MEASUREMENT_INIT=true`, and child-safe `RequestConfiguration` (`AdManager.kt`, `ConsentManager.kt`). Never initialized for `PAID` vehicles or when `plan_gating_enabled = false`. |
| **Device Contacts / SMS / Call Logs** | **No** | **No** | App never accesses device contacts, SMS, call logs, or local media files. |
| **App Activity & Diagnostics — Crash Logs** | Yes (Release builds; optional — driver can opt out in Settings) | No | Firebase Crashlytics (`AppConfigManager.kt`, `CrashReporter.kt`) logs non-PII crash diagnostics and non-PII flags only when `Crash reports` is enabled (toggle in `Settings -> Language & Preferences`). All error messages and paths pass through `LogScrubber` to strip emails, phone numbers, UIDs, tokens, coordinates, and document IDs. A local 20-entry ring buffer (`MaskedErrorDiagnosticsStore`) keeps only masked error codes/timestamps/path patterns for user-initiated `Report a problem` sharing and is cleared on sign-out and account deletion. *Note:* Crashlytics also collects automatic crash traces, device info and an installation identifier — declare Crash logs, Diagnostics and Device or other IDs in the Play form. |
| **App Info & Performance — Remote Config / App Check** | Yes | No | Firebase Remote Config & optional App Check (`AppConfigManager.kt`). |
| **Device Lock / Biometric** | Processed locally only | No | Optional `BiometricPrompt` (`ReliabilityEffects.kt`) verified on-device via Android OS; never leaves device. |

### Security Practices Declarations
- **Data encrypted in transit:** Yes (HTTPS enforced via `usesCleartextTraffic="false"` and `network_security_config.xml`).
- **Users can request account deletion:** Yes — In-app **Settings -> Account -> Delete my account** flow checks connectivity, ends any running trip, unlinks all assigned buses, performs best-effort cleanup of pending school join requests (`joinRequests/{uid}` and `users/{uid}.pendingRequests`), deletes the Firebase Auth account (with Google re-auth fallback), and wipes all local data/preferences (`AccountDeletionStateMachine.kt`). Active school membership records (`members/{uid}`) remain managed by the school administrator (`"To leave, ask your school"`).
- **Sign-out & deletion local wipe:** Signing out or deleting an account clears saved preferences, session caches, persisted trip/write-budget DataStore state (`TripStateMachine.clearPersistedTripData()`), and the 20-entry local masked error buffer (`MaskedErrorDiagnosticsStore.clear()`).
- **Optional screen protection (`FLAG_SECURE`):** Drivers can toggle **Screen protection** in **Settings -> Language & Preferences** (default OFF) to block screenshots and recents-screen previews of student lists and trip screens.
- **Battery optimization guidance (policy compliant):** A one-time dismissible tip on Home and a Settings row open the standard Android battery optimization settings screen (`ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`); the app never declares `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.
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

