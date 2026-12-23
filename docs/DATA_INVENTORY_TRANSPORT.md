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
- **DataStore (`bus_trip_budget`):** `SharedWriteBudget.kt:20-22` — दैनिक पिंग काउंट, **1** `PersistedActiveTrip`, **1** `PendingEndWrite`।
- **DataStore (`boarding_marks_cache`):** `ChildBusStatusRepository.kt:40-42` — पेंडिंग बोर्डिंग ops और दिन की कैश की गई सूची।
- **DataStore (`bus_trip_history_cache`):** `BusTripRepository.kt:40-42` — पेंडिंग ट्रिप सारांश और अधिकतम 30 ट्रिप कैश।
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
2. **Coarse-only, Location Denied, और `POST_NOTIFICATIONS` Denied:** क्रैश नहीं होता। सभी स्थितियाँ `TripConsentScreen.kt:115-138,211-228` में `TripGateStep.PERMISSION_DENIED` पर जाती हैं और **Open App Settings / Retry / Back** दिखाती हैं। *(सुझाव: भविष्य में Coarse-only और Notification-denied के लिए अलग स्पष्ट संदेश दिखाया जा सकता है।)*
3. **Location Request अंतराल व बैटरी सुझाव (`LocationSource.kt:131-138`):**
   - `HIGH_ACCURACY`: `intervalMs = 15_000L` (15 सेकंड), `minUpdateIntervalMillis = 10_000L`, `maxUpdateDelayMillis = 15_000L`
   - `BALANCED`: `intervalMs = 30_000L` (30 सेकंड), `minUpdateIntervalMillis = 10_000L`, `maxUpdateDelayMillis = 30_000L`
   - **महत्वपूर्ण अवलोकन:** `setMinUpdateDistanceMillis(...)` **सेट नहीं है**, जबकि `PingPolicy` वैसे भी 20s hard floor और 60s (`ping_near_seconds`) / 120s (`ping_far_seconds` / PAID) अंतराल लागू करता है। **सुझाव (कोड नहीं बदला गया):** बैटरी बचाने के लिए भविष्य में `setMinUpdateDistanceMillis(15f)` या अंतराल को 30–60s तक बढ़ाने पर विचार करें।
4. **Force-stop / Reboot और "अटकी हुई ट्रिप" जोखिम:**
   - `BusTripForegroundService` `START_NOT_STICKY` है (`BusTripForegroundService.kt:100,127`) — रीबूट के बाद सेवा अपने-आप चालू नहीं होती।
   - ऐप खुलने पर `TripRecoveryCard` दिखता है। यदि ट्रिप `trip_max_minutes` (डिफ़ॉल्ट 240 मिनट) से अधिक चल चुकी है, तो Resume पर वह अपने-आप `recoverEndLocked` से समाप्त हो जाती है (`TripStateMachine.kt:425-465`)।
   - **असली गड़बड़ी / जोखिम (`TripStateMachine.kt:1079-1086`):** यदि `repo.endTrip(...)` को `OFFLINE`/`TIMEOUT` के अलावा कोई अन्य त्रुटि (जैसे `PERMISSION_DENIED`) मिले और वह `BusLiveWriteResult.Failure` लौटाए, तब भी स्थानीय राज्य `IDLE` पर चला जाता है और `budget.savePersistedActiveTrip(null)` साफ हो जाता है — जिससे Firestore का `busLive/{busKey}` दस्तावेज़ 10-मिनट stale नियम पूरा होने तक `"RUNNING"` दिख सकता है।
5. **ऑफ़लाइन Queue की सीमा (क्या अनंत बढ़ सकती है?):**
   - `BusLiveRepository` (GPS पिंग): **सुरक्षित** — कभी ऑफ़लाइन queue नहीं करता (`OfflineSkipped`, `BusLiveRepository.kt:222-224`)।
   - `SharedWriteBudget` (`bus_trip_budget`): **सीमित** — केवल **1** `PersistedActiveTrip` और **1** `PendingEndWrite`।
   - **`ChildBusStatusRepository` (`pending_ops_json`, `ChildBusStatusRepository.kt:523-524`):** एक ही दिन व बच्चे के लिए `docId` से coalesce होता है, **पर अलग-अलग दिनों के लिए कोई अधिकतम सीमा (cap) या eviction नहीं है**। हफ़्तों ऑफ़लाइन रहने या स्थायी `PERMISSION_DENIED` पर सूची बढ़ती रहती है।
   - **`BusTripRepository` (`pending_trips_json`, `BusTripRepository.kt:348-349`):** **`cached_trips_json` 30 पर सीमित है (`.take(30)`), लेकिन `pending_trips_json` पर कोई सीमा या eviction नहीं है!** लंबे समय तक ऑफ़लाइन/permission-denied रहने पर यह अनंत बढ़ सकती है।

---

## 6. Bus Contract तुलना — कोड बनाम `DRIVER_DATA_CONTRACT_V1.md` व `BUS_CONTRACT_V1_1_ADOPTION.md` (केवल जाँच, कोई बदलाव नहीं)

| क्षेत्र | `bus_contract_v11_enabled = false` | `bus_contract_v11_enabled = true` | स्थिति |
|---|---|---|---|
| `busLive` START / PING / END | 10 legacy keys on END; `lat`/`lng`/`accuracyM`/`speedKmh`/`headingDeg`/`nextStopOrder`/`atStop` `FieldValue.delete()`; `statusCode`/`statusNoteCode` अनुपस्थित (`BusLiveRepository.kt:355-437`) | START/PING में `statusCode` व वैध `statusNoteCode`; END में `statusCode="ENDED"` और `statusNoteCode` delete (**11 keys कुल**) | **मेल खाता है** (`BUS_CONTRACT_V1_1_ADOPTION.md` से) |
| `childBusStatus` docId | `{childKey}_{yyyyMMdd}` | `{childKey}_{yyyyMMdd}_M` या `_E` (`BoardingStateMachine`) | **मेल खाता है** (v1.1 adoption से); V1 doc अभी पुराना docId ही बताता है |
| `childBusStatus` UPDATE keys | ठीक 7 keys (`status`, `boardedAtMs`, `boardedStopOrder`, `droppedAtMs`, `droppedStopOrder`, `updatedAtMs`, `serverTime`) (`ChildBusStatusRepository.kt:850-861`) | ठीक 7 keys (अपरिवर्तनीय फ़ील्ड्स कभी नहीं लिखे जाते) | **मेल खाता है** |
| `childKeys` व `busTrips` count cap | `60` (`BusContractCaps.maxStudentsPerBus(false)`) | `120` (`BusContractCaps.maxStudentsPerBus(true)`) (`BusTripRepository.kt:552`) | **मेल खाता है** (`BUS_CONTRACT_V1_1_ADOPTION.md` से); V1 doc में केवल 60 लिखा है |
| `busTrips` fields | `schemaVersion`, `orgId`, `busKey`, `tripId`, `driverUid`, `shift`, `date`, `startedAtMs`, `endedAtMs`, `endedBy`, `distanceKm`, `pingsSent`, `stopsReached[]` (cap 40), `boardedCount`, `droppedCount`, `absentCount`, `expireAtMs`, optional `expireAt`, `serverTime` | वही (counts 0..120) | **मेल खाता है** |
| `OrgJoinRepository` invite collection path | `organisations/{orgId}/inviteCodes/{INV}` (`OrgJoinRepository.kt:77-79`) | वही | **असमानता (Doc):** `DRIVER_DATA_CONTRACT_V1.md:87` में `invites/{CODE}` लिखा है, जबकि असल कोड `inviteCodes/{INV}` लिखता/पढ़ता है |
| `OrgJoinLogic.buildMemberSetFields` | legacy teacher fields (`teacherProfileCompleted`, `teacherPhotoBase64`, `requestedSubjects`, `requestedClasses`, `assignedClassSubjects`) (`OrgJoinLogic.kt:295-299`) | वही | **अतिरिक्त फ़ील्ड्स (legacy Main schema compat):** V1 transport contract में वर्णित नहीं |
| `busSummaries` read-only plan fields | `planTier`/`planValidUntilMs`/`planGraceUntilMs` आदि read-only; कभी नहीं लिखे जाते | वही | **मेल खाता है** |

> कोई भी Firestore फ़ील्ड या नियम इस task में नहीं बदला गया है।
