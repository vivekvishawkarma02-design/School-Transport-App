# Data Inventory, Location/Battery Audit & Contract Comparison — School Transport (`com.vivek.schooltransport`)

यह दस्तावेज़ केवल **वास्तविक कोड** (`app/src/main/java/`) में जाँचे गए Firestore पढ़/लिख, लोकल स्टोरेज, खाता हटाने (Delete my account), AdMob/UMP, लोकेशन/बैटरी और Bus Contract तुलना पर आधारित है। जहाँ नियम/नीति इस repo में नहीं हैं (जैसे Main repo के `firestore.rules` या Play Console घोषणा), वहाँ स्पष्ट रूप से `[OWNER TO CONFIRM]` लिखा गया है।

---

## 1. Firestore Collections & Fields (पढ़ना / लिखना)

`NoExtraFirestoreWritesTest` द्वारा केवल **5 writer फ़ाइलें** अनुमति-प्राप्त हैं: `OrgJoinRepository.kt`, `DriverLinkRepository.kt`, `BusLiveRepository.kt`, `ChildBusStatusRepository.kt`, `BusTripRepository.kt`।

| Collection / Path | Read / Write | फ़ाइल (`file:line`) | मुख्य फ़ील्ड्स | व्यक्तिगत डेटा (PII) | Retention / TTL / Deletion | कौन देख सकता है |
|---|---|---|---|---|---|---|
| `orgCodes/{codeLower}` | Read (`get` only) | `OrgJoinRepository.kt:66-67,81-85,288-293` | `orgId`, `name`/`orgName`, `ownerUid`, `createdAt` | स्कूल का नाम व `ownerUid` | स्कूल के जीवनकाल तक; Transport कभी नहीं लिखता/हटाता | `[OWNER TO CONFIRM — firestore.rules Main repo में हैं]` |
| `users/{uid}` | Read (`get` + 1 listener), Write (`set` if missing, `update`) | `OrgJoinRepository.kt:63-64,87-100,132-138,151-157,178-187,224-226,232-248`; `OrgJoinLogic.kt:181-194,234-266,307-327` | `uid`, `name`, `email`, `memberships[]` (`orgId`, `orgName`, `orgCode`, `role`, `status`), `pendingRequests[]` (`orgId`, `orgName`, `orgCode`, `requestedRole`, `status`, `phone`, `message`, `rejectionReason`), `createdAt`, `updatedAt` | **हाँ:** नाम, ईमेल, फ़ोन (अनुरोध में), संदेश, Firebase UID | **खाता हटाने पर:** केवल `pendingRequests` खाली करने की best-effort कोशिश होती है; **`users/{uid}` doc स्वयं नहीं हटता** (`OrgJoinRepository.kt:161-193,655-673`) | `[OWNER TO CONFIRM — firestore.rules Main repo में हैं]` |
| `organisations/{orgId}/joinRequests/{uid}` | Read (`get` + 1 listener), Write (`set` / `update` / `delete`) | `OrgJoinRepository.kt:69-71,102-106,127-131,150,169-177,250-267`; `OrgJoinLogic.kt:196-232` | `uid`, `name`, `email`, `phone`, `message`, `requestedRole`, `status`, `rejectionReason`, `reviewedByUid`, `createdAt`, `updatedAt` | **हाँ:** नाम, ईमेल, फ़ोन, संदेश, UID | Cancel या **Delete my account** पर `delete()` की best-effort कोशिश (`OrgJoinRepository.kt:169-177`) | `[OWNER TO CONFIRM — firestore.rules Main repo में हैं]` |
| `organisations/{orgId}/inviteCodes/{INV}` | Read + Update (1 transaction) | `OrgJoinRepository.kt:77-79,195-230,571-634` | Read: `usedByUid`, `expiresAt`, `presetRole`, `allSchools`, `schools`, `permissions`; Write: `usedByUid`, `usedAt` | `usedByUid` (Firebase UID) | स्कूल द्वारा प्रबंधित | `[OWNER TO CONFIRM — firestore.rules Main repo में हैं]` |
| `organisations/{orgId}/members/{uid}` | Read (`get`), Write (`set` केवल invite transaction में) | `OrgJoinRepository.kt:73-75,108-112,220-222`; `OrgJoinLogic.kt:268-305` | `uid`, `name`, `email`, `mobile`, `role`, `status`, `allSchools`, `schools`, `permissions`, `inviteCodeUsed`, `lastActiveAt`, `createdAt`, `updatedAt` (+ legacy teacher fields: `teacherProfileCompleted`, `teacherPhotoBase64`, `requestedSubjects`, `requestedClasses`, `assignedClassSubjects`) | **हाँ:** नाम, ईमेल, UID, role/permissions | **Delete my account इसे नहीं हटाता** — केवल स्कूल एडमिन हटा सकता है (`OrgJoinRepository.kt:653`) | `[OWNER TO CONFIRM — firestore.rules Main repo में हैं]` |
| `collectionGroup("busSummaries")` / `organisations/{orgId}/busSummaries/{busKey}` | Read (1 shared foreground listener), Write (`update` in link/unlink) | `FirestoreBusDataSource.kt:24-27`; `DriverLinkRepository.kt:124-142,177-190` | Read: `schemaVersion`, `orgId`, `schoolId`, `schoolDisplayName`, `busKey`, `busName`, `busNumber`, `driverUids[]`, `childKeys[]`, `status`, `updatedAtMs`, `publishedAtMs`, `summaryHash`, `truncated`, `childKeysTruncated`, `lastLinkCode`, `routes[]` (`stops[]`, `students[]`: `childKey`, `childName`, `className`, `section`, `rollNo`, `photoUrl`, `guardianCount`), `vehicleChecks`, `driverChecks`, optional `plan` metadata। Write: `driverUids` (`arrayUnion`/`arrayRemove`), `lastLinkCode` (link पर), `updatedAtMs` | **हाँ (बच्चों की सूची):** छात्र का नाम, कक्षा/रोल नं., फ़ोटो URL (फ़ोन, घर का पता, फीस, अंक **नहीं होते**) | Delete my account पर `driverUids` से `arrayRemove(uid)` होता है (`AccountDeletionStateMachine.kt`); `busSummaries` दस्तावेज़ स्कूल का है | `[OWNER TO CONFIRM — firestore.rules Main repo में हैं]` |
| `organisations/{orgId}/driverLinkCodes/{CODE}` | Read (`get` only), Write (`update` batch) | `DriverLinkRepository.kt:69-142` | Read: `orgId`, `revoked`/`status`, `expiresAtMs`, `usesLeft`, `busKey`; Write: `usesLeft` (`increment(-1)`) | कोई व्यक्तिगत डेटा नहीं | 7-दिन की समाप्ति (`expiresAtMs`) | `[OWNER TO CONFIRM — firestore.rules Main repo में हैं]` |
| `organisations/{orgId}/busLive/{busKey}` | Read (`get`), Write (`set` start, `update` ping/end) | `BusLiveRepository.kt:85-123,355-437` | Start/Ping: `schemaVersion`, `orgId`, `busKey`, `driverUid`, `tripId`, `shift`, `status` (`RUNNING`/`ENDED`), `lat`, `lng`, `accuracyM`, `speedKmh?`, `headingDeg?`, `nextStopOrder?`, `atStop?`, `startedAtMs`, `updatedAtMs`, `serverTime`; (v1.1 ON पर `statusCode`, `statusNoteCode?`)। End: `status="ENDED"`, `updatedAtMs`, `serverTime` + **`FieldValue.delete()`** on `lat`, `lng`, `accuracyM`, `speedKmh`, `headingDeg`, `nextStopOrder`, `atStop` (और v1.1 ON पर `statusCode="ENDED"`, `statusNoteCode` delete) | **हाँ (सक्रिय ट्रिप के दौरान):** सटीक व मोटी लाइव GPS लोकेशन (`lat`, `lng`), गति, दिशा, `driverUid` | ट्रिप समाप्त होते ही `lat`/`lng` व अन्य लोकेशन फ़ील्ड **हटा दिए जाते हैं** (`BusLiveRepository.kt:425-431`)। कोई raw GPS breadcrumb इतिहास नहीं बनता। अगर फ़ोन अचानक बंद हो तो readers के लिए 10-मिनट stale नियम है। | `[OWNER TO CONFIRM — firestore.rules Main repo में हैं]` |
| `organisations/{orgId}/childBusStatus/{docId}` (`{childKey}_{yyyyMMdd}` या v1.1 में `_M`/`_E`) | Read (`get` query), Write (`set` CREATE / `update` 7 keys) | `ChildBusStatusRepository.kt:78-115,822-861` | CREATE: `schemaVersion`, `orgId`, `childKey`, `busKey`, `date`, `shift`, `tripId`, `driverUid`, `status`, `boardedAtMs?`, `boardedStopOrder?`, `droppedAtMs?`, `droppedStopOrder?`, `updatedAtMs`, `serverTime`, `expireAtMs`, optional `expireAt` (`Timestamp`, flag `write_expire_at_timestamp` default `false`)। UPDATE (केवल 7 keys): `status`, `boardedAtMs`, `boardedStopOrder`, `droppedAtMs`, `droppedStopOrder`, `updatedAtMs`, `serverTime` | **हाँ (बच्चों का समय/उपस्थिति):** `childKey` के साथ बोर्डिंग/ड्रॉप स्थिति व समय, `driverUid` | `expireAtMs` = तारीख + 8 दिन (Firestore TTL `expireAt` केवल flag ON होने पर; **TTL नीति Firestore में सक्रिय है या नहीं: `[OWNER TO CONFIRM]`**)। Delete my account पर नहीं हटाए जाते। | `[OWNER TO CONFIRM — firestore.rules Main repo में हैं]` |
| `organisations/{orgId}/busTrips/{busKey}_{tripId}` | Read (`get` 7-day, limit 30), Write (`set` once) | `BusTripRepository.kt:64-98,530-562` | `schemaVersion`, `orgId`, `busKey`, `tripId`, `driverUid`, `shift`, `date`, `startedAtMs`, `endedAtMs`, `endedBy`, `distanceKm`, `pingsSent`, `stopsReached[]` (cap 40; `order`, `arrivedAtMs`, `departedAtMs?`), `boardedCount`, `droppedCount`, `absentCount`, `expireAtMs`, optional `expireAt`, `serverTime` | `driverUid`, ट्रिप समय व कुल दूरी/गिनती (**कोई raw GPS पॉइंट्स नहीं**) | `expireAtMs` = `endedAtMs` + 8 दिन (`expireAt` TTL flag default `false`)। Delete my account पर नहीं हटाए जाते। | `[OWNER TO CONFIRM — firestore.rules Main repo में हैं]` |

### लोकल स्टोरेज (केवल डिवाइस पर; `allowBackup="false"`)
- **DataStore (`bus_trip_budget`):** `SharedWriteBudget.kt:20-24` — दैनिक पिंग काउंट, **1** `PersistedActiveTrip`, **1** `PendingEndWrite` (`isPermanentFailure`, `retryAttempts <= 3`).
- **DataStore (`boarding_marks_cache`):** `ChildBusStatusRepository.kt` — पेंडिंग बोर्डिंग ops (**सीमा: 500 entries / 1 MB UTF-8**, सक्रिय ट्रिप सुरक्षित, `trimmed_count` सहित) और दिन की कैश की गई सूची।
- **DataStore (`bus_trip_history_cache`):** `BusTripRepository.kt` — पेंडिंग ट्रिप सारांश (**सीमा: 200 entries / 1 MB UTF-8**, सक्रिय ट्रिप सुरक्षित, `trimmed_count` सहित) और अधिकतम 30 ट्रिप कैश।
- **SharedPreferences (`school_transport_driver_prefs`, `MODE_PRIVATE`):** `DriverPreferences.kt:31,94` — भाषा, थीम, चुनी हुई बस, app lock, vibration, Crashlytics opt-in, FLAG_SECURE।
- **Masked error ring buffer:** `MaskedErrorDiagnosticsStore` — अधिकतम 20 scrubbed त्रुटि कोड (कोई PII नहीं)।
- **Crashlytics (`CrashReporter.kt:21-70`):** डिफ़ॉल्ट opt-in (Settings में बंद किया जा सकता है; Debug में हमेशा बंद)। केवल scrubbed त्रुटि कोड व संग्रह पैटर्न लॉग होता है; `setUserId` या raw coordinates नहीं।

---

## 2. "Delete my account" का वास्तविक व्यवहार (`AccountDeletionStateMachine.kt` & `OrgJoinRepository.kt:655-673`)

### जो वास्तव में हटता / साफ होता है
1. सक्रिय ट्रिप हो तो उसे बंद करने की कोशिश (`activeTripEnder.endActiveTripIfRunning()`), ताकि `busLive` में लोकेशन न छूटे।
2. लिंक की गई हर बस के `busSummaries/{busKey}.driverUids` से `FieldValue.arrayRemove(uid)`।
3. `users/{uid}.pendingRequests` से जुड़ी `organisations/{orgId}/joinRequests/{uid}` दस्तावेज़ों को हटाने की **best-effort** कोशिश और `users/{uid}.pendingRequests = []` सेट करना।
4. Firebase Auth उपयोगकर्ता (`user.delete()` — आवश्यक होने पर re-auth डायलॉग)।
5. डिवाइस का सारा लोकल डेटा साफ (`localDataWiper.wipeAll()` — DataStores, prefs, masked diagnostics, ads/plan state, Google credential state)।

### जो सर्वर पर **बचा रह जाता है** (पूरी ईमानदारी से)
- **`organisations/{orgId}/members/{uid}`:** ऐप इसे नहीं हटाता (`OrgJoinRepository.kt:653`); केवल स्कूल एडमिन हटा सकता है।
- **`users/{uid}` दस्तावेज़ स्वयं:** केवल `pendingRequests` खाली किया जाता है; `name`, `email`, `uid`, `memberships[]` दस्तावेज़ सर्वर पर बने रह सकते हैं।
- **`busTrips/{busKey}_{tripId}`:** पहले की ट्रिप का सारांश (`driverUid` सहित) 8-दिन TTL (`expireAtMs`) तक बना रहता है।
- **`childBusStatus/{docId}`:** पहले लगाए गए बोर्डिंग मार्क्स (`driverUid` सहित) 8-दिन TTL तक बने रहते हैं।
- **`busLive/{busKey}`:** `ENDED` स्थिति का मेटाडेटा (`driverUid`, `tripId`, `updatedAtMs`) अगली ट्रिप तक रहता है (पर **`lat`/`lng` लोकेशन फ़ील्ड हटा दिए जाते हैं**)।
- **`organisations/{orgId}/inviteCodes/{INV}`:** यदि invite code इस्तेमाल हुआ था, तो `usedByUid` बना रहता है।
- **`driverLinkCodes/{CODE}`:** `usesLeft` घटा हुआ रहता है (कोई UID नहीं होता)।

---

## 3. AdMob, `AD_ID` और UMP Consent (सत्यापित तथ्य)

- **Manifest (`AndroidManifest.xml:12,25-30`):**
  - `com.google.android.gms.permission.AD_ID` घोषित है।
  - `com.google.android.gms.ads.APPLICATION_ID` = `${ADMOB_APPLICATION_ID}` (release में खाली होने पर विज्ञापन निष्क्रिय)।
  - `com.google.android.gms.ads.DELAY_APP_MEASUREMENT_INIT` = `"true"`।
- **SDK कब शुरू होता है (`PlanAndAdsCoordinator.kt:180-196`, `AdManager.kt:57-85`, `TransportAdsPolicy.kt:78-89`):**
  - **`plan_gating_enabled == false` (डिफ़ॉल्ट)**, `ads_enabled_transport == false`, `vehicleTier == PAID`, या UMP consent न मिलने पर **न तो UMP और न ही `MobileAds.initialize` कॉल होता है**।
  - ट्रिप सक्रिय होने पर कभी विज्ञापन या preload नहीं होता (`AdManager.kt:95`, `TransportAdsPolicy.kt:57,134`, `PlanAndAdsCoordinator.kt:459`)।
- **Content Rating / Audience (`AdManager.kt:69-72`, `ConsentManager.kt:77-79`):**
  - `RequestConfiguration`: `TAG_FOR_CHILD_DIRECTED_TREATMENT_FALSE`, `MAX_AD_CONTENT_RATING_G`।
  - `ConsentRequestParameters`: `setTagForUnderAgeOfConsent(false)`।
  - यह ड्राइवर/स्टाफ़ के लिए ऐप है, बच्चों के लिए नहीं।

---

## 4. Play Console Data Safety — कच्चा ड्राफ़्ट

*(Play Console के अंतिम विकल्प Owner को स्वयं पुष्टि करने होंगे: `[OWNER TO CONFIRM — Play Console / Play नीति पन्ने पर देखें]`)*

| डेटा श्रेणी | कोड के आधार पर एकत्र/साझा? | उद्देश्य | वैकल्पिक या आवश्यक? |
|---|---|---|---|
| **Location — Approximate & Precise** | **हाँ** (केवल सक्रिय GPS ट्रिप के दौरान; ट्रिप बंद होते ही `busLive` से हटाया जाता है) | App functionality (स्कूल/अभिभावक को लाइव बस दिखाना)। विज्ञापनों के लिए **नहीं**। | GPS ट्रिप के लिए आवश्यक; Manual mode ट्रिप में एकत्र नहीं। |
| **Personal info — Name, Email, User ID (UID), Phone (join request)** | **हाँ** (Google Sign-In + स्कूल जॉइन अनुरोध के दौरान) | Account management, App functionality | आवश्यक (Demo mode के बिना साइन-इन आवश्यक)। फ़ोन नंबर join request में वैकल्पिक/अनुरोधित। |
| **App info & performance — Crash logs / Diagnostics** | **हाँ** (Firebase Crashlytics — केवल scrubbed त्रुटि कोड व संग्रह पैटर्न, release में) | Analytics / Stability (क्रैश व बग सुधार) | **वैकल्पिक** — Settings में "Crash reports" बंद किया जा सकता है (`SettingsScreen.kt:310-325`)। |
| **Device or other IDs — Advertising ID (`AD_ID`)** | **केवल जब विज्ञापन चालू हों** (`plan_gating_enabled = true`, `ads_enabled_transport = true`, `FREE`/`OVER_LIMIT` वाहन, UMP consent प्राप्त, और release में `ADMOB_APP_ID_TRANSPORT` भरा हो) | Advertising / Marketing (AdMob) | `[OWNER TO CONFIRM — Play Console / Play नीति पन्ने पर देखें]` |
| **बच्चों के नाम/कक्षा/रोल नं./बोर्डिंग स्थिति** | स्कूल द्वारा `busSummaries` से दिखाए जाते हैं; ड्राइवर बोर्डिंग स्थिति (`childBusStatus`) लिखता है | App functionality | स्कूल-प्रबंधित। `[OWNER TO CONFIRM — Play Console / Play नीति पन्ने पर देखें]` |
| **Encryption in transit** | **हाँ** (`usesCleartextTraffic="false"`, `networkSecurityConfig`, Firebase HTTPS) | सुरक्षा | — |
| **Account deletion mechanism** | इन-ऐप: **Settings → Account → Delete my account** (वेब URL यदि Play माँगे: `[OWNER TO CONFIRM — Play Console / Play नीति पन्ने पर देखें]`) | Play नीति अनुपालन | — |

---

## 5. लोकेशन, बैटरी और ऑफ़लाइन Queue ऑडिट (भाग 3)

1. **ट्रिप समाप्त/रद्द होने के बाद लोकेशन लेखन नहीं:** `TripStateMachine.endTrip` (`TripStateMachine.kt:988-997`) पहले `locationJob` रद्द करता है और `onStopPlatformService()` बुलाता है, फिर `BusLiveRepository.endTrip` (`BusLiveRepository.kt:281-283`) तुरंत `activeTripGeneration++` और `activeTripId = null` करता है। इसके बाद कोई भी इन-फ़्लाइट पिंग `StaleDiscarded` होकर खारिज हो जाता है। *(Regression test: `LocationBatteryAndEdgeCasesT15Test`)*
2. **Coarse-only, Location Denied, और `POST_NOTIFICATIONS` Denied (`T17` अद्यतन):** क्रैश नहीं होता। `TripConsentScreen.kt` अब 3 स्पष्ट, अलग UI स्थितियाँ (`PermissionDeniedReason`: `LOCATION_ALL_DENIED`, `LOCATION_COARSE_ONLY`, `NOTIFICATION_DENIED`) और coarse-only के लिए अलग "Use precise location" मार्गदर्शन दिखाता है, जिनमें **Open App Settings / Retry / Back** बटन हैं।
3. **Location Request अंतराल व बैटरी सुझाव (`LocationSource.kt:131-138`):**
   - `HIGH_ACCURACY`: `intervalMs = 15_000L` (15 सेकंड), `minUpdateIntervalMillis = 10_000L`, `maxUpdateDelayMillis = 15_000L`
   - `BALANCED`: `intervalMs = 30_000L` (30 सेकंड), `minUpdateIntervalMillis = 10_000L`, `maxUpdateDelayMillis = 30_000L`
   - **महत्वपूर्ण अवलोकन:** `setMinUpdateDistanceMillis(...)` सेट नहीं है (`LocationSource.kt` अपरिवर्तित), जबकि `PingPolicy` 20s hard floor और 60s (`ping_near_seconds`) / 120s (`ping_far_seconds` / PAID) अंतराल लागू करता है। बैटरी ऑप्टिमाइज़ेशन (Doze / OEM killer) के लिए ऐप `BatteryOptimizationGuideCard` और Settings में विकल्प देता है (`RELEASE_CHECKLIST_TRANSPORT.md` व `QA_REAL_BUS_TEST.md` देखें)।
4. **Force-stop / Reboot और स्थायी `endTrip` त्रुटि का समाधान (`T17`):**
   - `BusTripForegroundService` `START_NOT_STICKY` है (`BusTripForegroundService.kt:100,127`) — रीबूट के बाद सेवा अपने-आप चालू नहीं होती।
   - ऐप खुलने पर `TripRecoveryCard` दिखता है। यदि ट्रिप `trip_max_minutes` (डिफ़ॉल्ट 240 मिनट) से अधिक चल चुकी है, तो Resume पर वह अपने-आप `recoverEndLocked` से समाप्त हो जाती है (`TripStateMachine.kt:425-465`)।
   - **`endTrip` वर्गीकरण (`BusLiveRepository` & `TripStateMachine`):**
     - अस्थायी नेटवर्क त्रुटि (`OFFLINE`, `TIMEOUT`, `UNAVAILABLE`): ट्रिप स्थानीय रूप से समाप्त (`IDLE`), सेवा बंद, और 1-slot `PendingEndWrite(isPermanentFailure = false)` ऑनलाइन होने पर auto-flush के लिए सहेजा जाता है।
     - स्थायी त्रुटि (`PERMISSION_DENIED`, `NO_ACTIVE_DRIVER_MEMBERSHIP`, `UNAUTHENTICATED`, `BUS_NOT_FOUND`, invalid argument आदि): ट्रिप फिर भी **स्थानीय रूप से समाप्त (`IDLE`)** होती है, लोकेशन/सेवा तुरंत बंद होती है, सारांश दिखाया जाता है, और 1-slot `PendingEndWrite(isPermanentFailure = true)` के साथ सरल गैर-तकनीकी संदेश व **Retry (अधिकतम 3 प्रयास backoff सहित)** दिखता है; 3 प्रयास पूरे होने पर Retry रुक जाता है और अनंत लूप नहीं बनता। Demo guest कभी Firestore को नहीं छूता।
5. **ऑफ़लाइन Queue की सीमा (`T17` में सीमित व सुरक्षित):**
   - `BusLiveRepository` (GPS पिंग): कभी ऑफ़लाइन queue नहीं करता (`OfflineSkipped`)।
   - `SharedWriteBudget` (`bus_trip_budget`): **1** `PersistedActiveTrip` और **1** `PendingEndWrite`।
   - **`ChildBusStatusRepository` (`pending_ops_json`):** `docId` के आधार पर coalesce होता है, और अधिकतम **`500` entries / `1 MB` UTF-8** सीमा लागू है। सीमा पार होने पर सक्रिय (या सबसे नई) ट्रिप के मार्क्स बचाकर सबसे पुराने entries हटाए जाते हैं, `trimmedCount` सहेजकर UI (`Home` / `Link check` / Support Report) में दिखाया जाता है और non-PII `CrashReporter.recordNonFatal` लॉग होता है।
   - **`BusTripRepository` (`pending_trips_json`):** अधिकतम **`200` entries / `1 MB` UTF-8** सीमा लागू है (और `cached_trips_json` 30 पर सीमित)। सक्रिय (या सबसे नई) ट्रिप को बचाकर पुराने entries हटाए जाते हैं, `trimmedCount` व non-PII non-fatal लॉग रिकॉर्ड होता है।

---

## 6. Bus Contract तुलना — कोड बनाम `DRIVER_DATA_CONTRACT_V1.md` व `BUS_CONTRACT_V1_1_ADOPTION.md` (केवल जाँच, कोई बदलाव नहीं)

| क्षेत्र | `bus_contract_v11_enabled = false` | `bus_contract_v11_enabled = true` | स्थिति |
|---|---|---|---|
| `busLive` START / PING / END | 10 legacy keys on END; `lat`/`lng`/`accuracyM`/`speedKmh`/`headingDeg`/`nextStopOrder`/`atStop` `FieldValue.delete()`; `statusCode`/`statusNoteCode` अनुपस्थित (`BusLiveRepository.kt:355-437`) | START/PING में `statusCode` व वैध `statusNoteCode`; END में `statusCode="ENDED"` और `statusNoteCode` delete (**11 keys कुल**) | **मेल खाता है** (`BUS_CONTRACT_V1_1_ADOPTION.md` से) |
| `childBusStatus` docId | `{childKey}_{yyyyMMdd}` | `{childKey}_{yyyyMMdd}_M` या `_E` (`BoardingStateMachine`) | **मेल खाता है** (`DRIVER_DATA_CONTRACT_V1.md` व `BUS_CONTRACT_V1_1_ADOPTION.md` दोनों अद्यतित) |
| `childBusStatus` UPDATE keys | ठीक 7 keys (`status`, `boardedAtMs`, `boardedStopOrder`, `droppedAtMs`, `droppedStopOrder`, `updatedAtMs`, `serverTime`) (`ChildBusStatusRepository.kt:850-861`) | ठीक 7 keys (अपरिवर्तनीय फ़ील्ड्स कभी नहीं लिखे जाते) | **मेल खाता है** |
| `childKeys` व `busTrips` count cap | `60` (`BusContractCaps.maxStudentsPerBus(false)`) | `120` (`BusContractCaps.maxStudentsPerBus(true)`) (`BusTripRepository.kt:552`) | **मेल खाता है** (V1 व v1.1 दोनों docs में स्पष्ट) |
| `busTrips` fields | `schemaVersion`, `orgId`, `busKey`, `tripId`, `driverUid`, `shift`, `date`, `startedAtMs`, `endedAtMs`, `endedBy`, `distanceKm`, `pingsSent`, `stopsReached[]` (cap 40), `boardedCount`, `droppedCount`, `absentCount`, `expireAtMs`, optional `expireAt`, `serverTime` | वही (counts 0..120) | **मेल खाता है** |
| `OrgJoinRepository` invite collection path | `organisations/{orgId}/inviteCodes/{INV}` (`OrgJoinRepository.kt:77-79`) | वही | **मेल खाता है** (`DRIVER_DATA_CONTRACT_V1.md` में `inviteCodes/{INV}` ठीक किया गया) |
| `OrgJoinLogic.buildMemberSetFields` | legacy teacher fields (`teacherProfileCompleted`, `teacherPhotoBase64`, `requestedSubjects`, `requestedClasses`, `assignedClassSubjects`) (`OrgJoinLogic.kt:295-299`) | वही | **मेल खाता है** (`DRIVER_DATA_CONTRACT_V1.md` में legacy compat फ़ील्ड्स दर्ज) |
| `busSummaries` read-only plan fields | `planTier`/`planValidUntilMs`/`planGraceUntilMs` आदि read-only; कभी नहीं लिखे जाते | वही | **मेल खाता है** |

> कोई भी Firestore फ़ील्ड या नियम इस task में नहीं बदला गया है।
