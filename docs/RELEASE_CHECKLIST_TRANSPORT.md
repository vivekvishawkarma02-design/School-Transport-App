# Pre-Submission Release Checklist — School Transport (`com.vivek.schooltransport`)

Yeh checklist owner ke liye Google Play Console par har release upload karne se pehle verify karne ke liye hai. Koi bhi secret value ya signing fingerprint is file mein **mat likhna**.

---

## 1. Versioning (Gradle Properties)
- [ ] `versionCode` aur `versionName` `app/build.gradle.kts` mein Gradle properties (`-PversionCode`, `-PversionName`) se pass kiye ja rahe hain (default `1` / `1.0.0`).
- [ ] Naya `versionCode` pichhle Play Console release (Internal / Closed / Production kisi bhi track) ke `versionCode` se **strictly bada** integer hai.
- [ ] `versionName` release notes aur tag (jaise `v1.0.0`) se match karta hai.
- [ ] GitHub Actions workflow **`.github/workflows/release-aab.yml`** (`workflow_dispatch` inputs `version_code`, `version_name`, ya `v*` tag push) se build run kiya gaya hai.

## 2. Signing & GitHub Actions Secrets (Names Only — Never Values)
Repo **Settings -> Secrets and variables -> Actions** mein confirm karo:

**Required secrets:**
- [ ] `UPLOAD_KEYSTORE_BASE64` — release upload keystore `.jks` (base64 encoded)
- [ ] `STORE_PASSWORD` — upload keystore password
- [ ] `KEY_PASSWORD` — upload key password
- [ ] `GOOGLE_SERVICES_JSON` — fresh Firebase `google-services.json` for `com.vivek.schooltransport`
- [ ] `GOOGLE_WEB_CLIENT_ID` — Firebase Auth Google provider Web client ID

**Optional secrets (add when applicable):**
- [ ] `KEY_ALIAS` — sirf tab jab upload key alias `upload` se alag ho
- [ ] `ADMOB_APP_ID_TRANSPORT` — AdMob Android App ID
- [ ] `ADMOB_BANNER_TRANSPORT` — banner ad unit ID
- [ ] `ADMOB_INTERSTITIAL_TRANSPORT` — post-summary interstitial ad unit ID
- [ ] `ADMOB_APPOPEN_TRANSPORT` — startup app-open ad unit ID
- [ ] `ADMOB_REWARDED_TRANSPORT` — optional free-trip rewarded ad unit ID

## 3. Firebase App Registration & Fingerprints (Owner Action)
- [ ] `com.vivek.schooltransport` existing shared Firebase project mein register hai (naya project nahi banana hai; named Firestore database wahi shared database hai).
- [ ] **Owner action (SHA-1 & SHA-256):** Firebase Console -> **Project Settings -> General -> Your apps -> School Transport** mein teeno certificate sources ke **SHA-1** aur **SHA-256** fingerprints add kiye hue hain *(fingerprints is file mein intentionally nahi likhe gaye hain)*:
  - [ ] Local / AI Studio debug keystore
  - [ ] Release upload keystore
  - [ ] Google Play Console -> **App integrity -> Play App Signing** key *(iske bina Play Store install par Google Sign-In fail hoga)*
- [ ] Sab fingerprints add karne ke baad fresh `google-services.json` download karke `GOOGLE_SERVICES_JSON` secret update kiya gaya hai.
- [ ] Firebase Console -> **Authentication -> Sign-in method -> Google** enabled hai.

## 4. Remote Config Defaults at Launch
Firebase Console -> **Engage -> Remote Config** (and verify published values):
- [ ] **`plan_gating_enabled = false`** (initial launch par safe default OFF — zero ads, AdMob SDK init nahi).
- [ ] **`bus_contract_v11_enabled = false`** (initial launch par safe default OFF — legacy contract; isko `true` sirf Main repo ka **"Deploy Firebase rules-only"** workflow pass hone ke baad karo, dekho `docs/BUS_CONTRACT_V1_1_ADOPTION.md`).
- [ ] `use_firestore_data_source`: QA/production cutover ke waqt `true` publish karo (jab tak `false` hai app Demo Mode mein chalega).
- [ ] `app_check_enabled`: Play Integrity rollout ready hone tak `false` rakho.
- [ ] `privacy_policy_url`, `terms_url`, `support_email`, `location_notice_url` (optional HTTPS links) verified hain. *(नोट: जब तक valid `https://` `privacy_policy_url` और `terms_url` Remote Config या Gradle properties `-PPRIVACY_POLICY_URL` / `-PTERMS_URL` से नहीं भरे जाते, **Settings -> Legal & About** में ये दोनों rows छिपी रहती हैं; URL भरते ही अपने-आप clickable दिखने लगेंगी।)*
- [ ] Real-bus QA (`docs/QA_REAL_BUS_TEST.md`) ke applicable stages pass ho chuke hain.

## 5. AdMob Units (Owner Action)
- [ ] Jab tak `plan_gating_enabled = false` hai, `ADMOB_*_TRANSPORT` secrets blank rehne par app mein koi real ad load nahi hota.
- [ ] `plan_gating_enabled = true` karne se **pehle**: AdMob console mein 5 transport ad units banao, unhe GitHub secrets (`ADMOB_*_TRANSPORT`) mein save karo, fresh AAB build karo, aur `app-ads.txt` + Google UMP consent settings verify karo.
- [ ] Confirm `MAX_AD_CONTENT_RATING_G` child-safe config aur `DELAY_APP_MEASUREMENT_INIT=true` untouched hain.

## 6. Legal, Data Safety & Foreground Service Declarations
> **Note:** Canonical signed-off declaration sheets aur privacy/legal copy **Main repo ke `docs/legal/` folder** mein rakhe hain. Transport Play Store listing + Data Safety + permissions draft `docs/PLAY_STORE_LISTING_TRANSPORT.md` (aur `docs/PLAY_STORE_LISTING.md` व `docs/SECURITY_AND_PLAY_READINESS.md`) mein hai.

- [ ] **Privacy Policy URL** live HTTPS link Play Console -> **App content -> Privacy policy** mein added hai (Main repo `docs/legal/` se match karta hua).
- [ ] **Data Safety form** Play Console mein submit/verified hai (Main repo `docs/legal/` Data Safety sheet + `docs/PLAY_STORE_LISTING_TRANSPORT.md` / `docs/DATA_INVENTORY_TRANSPORT.md` ke anusaar — name, email, optional join-form phone, UID, boarding status, trip summary, active-trip precise location, Crashlytics crash logs/diagnostics/installation ID, aur conditional `AD_ID`).
- [ ] **Foreground service declaration (`location`)** complete hai (Main repo `docs/legal/` Foreground-service declaration sheet + `docs/PLAY_STORE_LISTING_TRANSPORT.md`):
  - [ ] Confirm `ACCESS_BACKGROUND_LOCATION` declare **nahi** kiya gaya hai.
  - [ ] Short demo video (~45–60s) attached hai jo prominent disclosure (`Before Starting Trip`), user-started trip, persistent notification (`Trip running — Stop`), aur stop-on-tap dikhata hai.
- [ ] **Ads declaration:** `Contains ads = Yes` set hai (AdMob SDK present; `AD_ID` permission declared).
- [ ] **Government / News / Financial / Health / Content rating / Target audience** questionnaires completed hain.

## 7. Account Deletion URL
- [ ] Play Console -> **App content -> Data safety -> Delete account URL** mein valid, publicly accessible **HTTPS web URL** enter kiya gaya hai (bina login ke open hone wala page jo in-app deletion steps aur alternate request process bataye, Main repo `docs/legal/` se synced).
- [ ] In-app **Settings -> Account -> Delete my account** flow end-to-end verified hai (online check -> running trip end -> bus unlink -> pending join requests best-effort cleanup -> Firebase Auth delete with re-auth fallback -> local data/preferences wipe).

## 8. Store Listing & Graphics
- [ ] `docs/PLAY_STORE_LISTING_TRANSPORT.md` ke metadata (title `School Transport`, short/full descriptions English & Hindi) uploaded hain.
- [ ] `docs/STORE_GRAPHICS_SPEC.md` ke anusaar sabhi graphics uploaded hain:
  - [ ] `512 × 512 px` 32-bit PNG app icon (`<= 1024 KB`, flat vector se exported)
  - [ ] `1024 × 500 px` feature graphic
  - [ ] Minimum 2 (recommended 6) phone screenshots (`9:16` / `16:9`, 320–3840 px, **Demo Mode only**, zero real PII)
  - [ ] Optional 7" / 10" tablet screenshots

## 9. Build Output, Target API & 64-Bit / AAB
- [ ] **`targetSdk = 36`**, **`compileSdk = 36`**, **`minSdk = 24`** (meets current Google Play target API requirement).
- [ ] Signed **Android App Bundle (`.aab`)** upload kiya gaya hai (`release-aab.yml` artifact `app-release.aab`, APK nahi).
- [ ] **R8 / ProGuard mapping file (`mapping.txt`)** usi release ke sath **App bundle explorer -> Downloads -> ReTrace mapping file** mein upload ki gayi hai (aur Crashlytics deobfuscation checked).
- [ ] **64-bit compliance:** App Kotlin/JVM-based hai (koi custom 32-bit-only native `.so` code nahi); Play Console upload screen par zero 64-bit ABI warnings confirm karo.
- [ ] `isMinifyEnabled = true`, `isShrinkResources = true`, `ALLOW_TEST_TAGS = false`, aur `android:allowBackup = false` release build mein verified hain.

## 10. Pre-Launch Report & Testing Tracks
- [ ] Pehle **Internal testing** track par upload karo aur **Play Console -> Testing -> Pre-launch report** complete hone do.
- [ ] Pre-launch report mein **Crashes / ANRs**, **Accessibility**, **Security / Vulnerabilities**, aur **Device screenshots** review karke koi blocking issue fix karo.
- [ ] **Closed testing** (agar new personal Play account requirement applicable ho) complete karo.

## 11. Staged Rollout Plan
Production release sidha 100% par mat bhejo; har step par kam se kam 24–48 ghante Crashlytics crash-free users, Play Vitals ANR rate, aur driver feedback monitor karo:
- [ ] **Step 1:** `10%` staged rollout (1–2 test schools / early drivers)
- [ ] **Step 2:** `25%` (jab crash-free users `>= 99.5%` aur koi permission/location/boarding regression na ho)
- [ ] **Step 3:** `50%`
- [ ] **Step 4:** `100%`
- [ ] Agar koi gambhir issue dikhe: Play Console mein **Halt rollout** dabao, aur contract/flag issues ke liye `docs/QA_REAL_BUS_TEST.md` ka emergency rollback follow karo (`bus_contract_v11_enabled = false` / `plan_gating_enabled = false`).

---

## 12. T12 के बाद की स्थिति

### क्या बदला (Code, Assets & Docs)
- **स्कूल-code lookup (Step 0.5):** `SchoolCodeNormalizer.MAX_ORG_CODE_LEN` `16 → 30` (invite code सीमा `6..32` अपरिवर्तित), `orgCodeDocId(normalized)` lowercase (`Locale.US`) helper जोड़ा, `OrgJoinRepository` में `orgCodeRef`, `store.getOrgCodeDoc` और `handleFirestoreError` path को lowercase doc id पर बदला (UI में UPPERCASE ही दिखता है), `DemoOrgJoinStore.getOrgCodeDoc` को case-insensitive बनाया, `OrgJoinErrorMapper` के EN/HI संदेश `4–16 → 4–30` किए, तथा `OrgJoinLogicTest`, `OrgJoinMapperFuzzTest` और `OrgJoinRepositoryTest` अपडेट किए।
- **`!!` cleanup:** `app/src/main` के सभी 7 `!!` वाले स्थान (`OrgJoinStore`, `TripSummaryBuilder` ×3, `PingPolicy` ×2, `LocationSource`) बिना व्यवहार बदले safe `let`/Elvis/`mapNotNull` से बदले गए (`!!` गिनती: **7 → 0**), और `TripSummaryBuilderTest` में 2 characterization tests जोड़े गए।
- **Asset size:** `AuthScreen` का `img_driver_bus_hero_1797093787000.jpg` (`546,625 B`) को full `1376 × 768` WebP (`44,536 B`, q82) से बदला गया (`rememberSampledDrawablePainter` बरकरार)। `app/src/main/res/drawable/` कुल आकार `553,696 B → 51,607 B`; अब `app/src/main/res/` में `100 KB` से बड़ी **कोई फाइल नहीं** है।
- **Read-only audit verified:** Release build (`isMinifyEnabled=true`, `isShrinkResources=true`, `ALLOW_TEST_TAGS=false`, `isDebuggable` AGP default `false`), Manifest (8 permissions, केवल `.MainActivity` exported, `allowBackup=false`, `usesCleartextTraffic=false`, `BusTripForegroundService` `foregroundServiceType="location"`), notification channel (`Live Bus Trip` / `लाइव बस ट्रिप`), `FLAG_SECURE` opt-in (`Settings -> Language & Preferences -> Screen protection`, default `false`), और दोनों `Log.*` calls (`FirestoreErrorLogger`, `CrashReporter`) `BuildConfig.DEBUG` के पीछे व `LogScrubber` से scrubbed। **External audit claim (read-only):** `firebase-appcheck-debug` `implementation` dependency के रूप में release build में शामिल है (पर runtime पर `BuildConfig.DEBUG` से guarded), और `AuthScreen` पर Demo Mode entry button तब दिखता है जब `use_firestore_data_source = false` हो (Settings में कोई manual toggle नहीं है)।
- **Docs alignment:** `docs/SECURITY_AND_PLAY_READINESS.md`, `docs/PLAY_STORE_LISTING.md`, `docs/ORG_JOIN_FLOW.md`, `docs/TRANSPORT_APP_SETUP.md` और इस checklist को असली code से मिलाया गया। सभी 4 Remote Config defaults (`bus_contract_v11_enabled=false`, `plan_gating_enabled=false`, `write_expire_at_timestamp=false`, `join_role_mode="single"`) और `docs/QA_REAL_BUS_TEST.md` अपरिवर्तित हैं।

- **T13 (डेटा स्रोत और AppCheck दायरा):** `USE_FIRESTORE_DATA_SOURCE` को `buildTypes` में बाँटा गया (`release=true`, `debug=false`); Remote Config fail/timeout पर `VALUE_SOURCE_REMOTE` की जाँच कर `BuildConfig` default पर सुरक्षित fallback (`DataSourcePolicy`); Firebase missing होने पर release में crash/demo की जगह setup-incomplete संदेश; `AuthScreen` पर हल्का Demo बटन हमेशा उपलब्ध व हर demo स्क्रीन के ऊपर `"Demo data"` / `"डेमो डेटा"` badge (असली व डेमो session अलग); तथा `firebase-appcheck-debug` को `debugImplementation` तक सीमित किया गया (`src/debug` vs `src/release` provider choice)।
- **T14 (CI, Join Flow, Cooldown & Release R8):**
  - **CI (`build-apk.yml`):** `DEBUG_KEYSTORE_BASE64` को `::add-mask::` (raw व cleaned) से सुरक्षित किया गया (`set -x` नहीं है); तीनों branches (`existing`/`decoded`/`default`) में `"Debug signing mode: ..."` साफ़ print होता है; और `apksigner` fingerprint step पर `continue-on-error: true` जोड़ा गया ताकि `apksigner` विफल होने पर भी APK artifact upload न रुके।
  - **Join flow & Cooldown:** नए 8-अक्षर और पुराने 28-अक्षर कोड (max 30, lowercase `orgCodeDocId`), hyphen (`-`) कोड पर स्पष्ट EN/HI चेतावनी, `SETUP_INCOMPLETE` / `ORG_NOT_FOUND` / `OFFLINE` के अलग संदेश, तथा 5 गलत प्रयासों के बाद client-side cooldown (`60s → 5 min → 30 min` cap, `SystemClock.elapsedRealtime()` monotonic clock + reboot-safe handling, DataStore persistence, success पर reset)। **नोट:** यह cooldown सिर्फ़ गलती से गलत टाइप होने से बचाव है; असली सुरक्षा Firestore rules से ही होती है।
  - **Release (R8) जाँच:** `/tmp` की अस्थायी keystore (जाँच के बाद deleted) से `:app:assembleRelease` **PASS** हुआ — `app-release.apk` (`7.1 MB` / `7,405,289 bytes`), `mapping.txt` (`96 MB` / `100,454,287 bytes`), **0 R8 warnings**। `app/proguard-rules.pro` समीक्षा में Firestore models, Crashlytics (`SourceFile,LineNumberTable`), और AdMob/UMP rules ठीक पाए गए। (सफ़ाई: पुराने snapshot के कारण `TransportViewModel.kt`, `SettingsScreen.kt`, `values/strings.xml`, `values-hi/strings.xml` और `docs/TRANSPORT_APP_SETUP.md` में आए duplicate T13 entries भी साफ़ किए गए।)
  - **CHANGELOG:** इस repo में कोई `CHANGELOG.md` फाइल मौजूद नहीं है (नई फाइल नहीं बनाई गई)।

### मालिक को अब भी क्या करना है
- [ ] Firebase Console में `com.vivek.schooltransport` app register (existing shared project) और fresh `google-services.json` -> GitHub secret `GOOGLE_SERVICES_JSON` में अपडेट करना।
- [ ] तीनों sources (debug, release upload, Play App Signing) के **SHA-1 और SHA-256** fingerprints Firebase Console में दर्ज करना।
- [ ] GitHub Actions secrets (`UPLOAD_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, `GOOGLE_WEB_CLIENT_ID`, `DEBUG_KEYSTORE_BASE64`) verify करना और signed AAB (`release-aab.yml`) बनाना।
- [ ] `plan_gating_enabled = true` करने से पहले AdMob console में 5 transport ad units बनाकर `ADMOB_*_TRANSPORT` secrets सेट करना और `app-ads.txt` + UMP consent verify करना।
- [ ] **Play Integrity App Check Rollout Order:** Console में Firestore/Auth App Check enforcement **तब तक ON न करें** जब तक तीनों ऐप्स (Main, Parent, Transport) के Play Store builds में Play Integrity App Check सक्रिय और सत्यापित न हो जाए।
- [ ] Play Console Data Safety, Foreground Service video, Privacy Policy URL, Account Deletion HTTPS URL और store graphics (`512×512` PNG आदि) upload करना।
- [ ] **असली फ़ोन पर T14 व QA जाँचें:**
  - [ ] Join flow: नए 8-अक्षर (lower/upper) और पुराने 28-अक्षर school code से lookup व join; hyphen (`-`) वाले कोड पर चेतावनी देखें।
  - [ ] Join cooldown: 5 बार गलत कोड डालकर `60s` countdown, app restart के बाद persistence, और TalkBack घोषणा जाँचें।
  - [ ] Demo → असली Sign-In: `AuthScreen` से Demo में जाकर वापस असली Google Sign-In करें और confirm करें कि Demo state और `"Demo data"` badge साफ़ हट जाते हैं।
  - [ ] Kill switch (`use_firestore_data_source = false` Remote Config में) और missing `google-services.json` (setup-incomplete संदेश, बिना crash या चुपचाप Demo में जाए) जाँचें।
  - [ ] असली फ़ोन और असली बस पर `docs/QA_REAL_BUS_TEST.md` के सभी चरण (GPS/manual trip, notification Stop, offline queue, battery settings, TalkBack, Hindi font scale, `Delete my account` end-to-end) चलाना।

- **T17 (ईमेल सफ़ाई, ऑफ़लाइन कतार सीमा, `endTrip` स्थायी त्रुटि सुधार और कॉन्ट्रैक्ट doc अद्यतन):**
  - **Email hygiene & Guard:** निजी ईमेल/हैंडल repo (`docs/`, `app/src/`, `.github/`, `README*`) से पूरी तरह हटाकर `[OWNER-EMAIL]` / `@example.com` किया गया और `EmailHygieneGuardTest` जोड़ा गया।
  - **Bounded offline queues:** `BusTripRepository` (`200` / `1 MB` UTF-8) और `ChildBusStatusRepository` (`500` / `1 MB` UTF-8) में सक्रिय/नवीनतम ट्रिप सुरक्षा, persisted `trimmedCount`, non-PII Crashlytics लॉग और UI/SupportReport में दृश्यता जोड़ी गई।
  - **`endTrip` permanent vs transient handling:** स्थायी त्रुटियों पर ट्रिप स्थानीय रूप से समाप्त (`IDLE`), सेवा/लोकेशन बंद, 1-slot `PendingEndWrite(isPermanentFailure=true)` के साथ गैर-तकनीकी EN/HI नोटिस और अधिकतम 3 प्रयासों वाला Retry बटन (`EndOfTripSummaryScreen` व `HomeScreen`); Demo guest में शून्य Firestore लेखन।
  - **3 अलग permission-denied UI अवस्थाएँ (`TripConsentScreen`):** `LOCATION_ALL_DENIED`, `LOCATION_COARSE_ONLY`, `NOTIFICATION_DENIED` + coarse-only मार्गदर्शन।
  - **बैटरी व कॉन्ट्रैक्ट docs:** `DRIVER_DATA_CONTRACT_V1.md` (`inviteCodes/{INV}`, legacy teacher compat फ़ील्ड्स, v1.1 `_M`/`_E` व 120-छात्र सीमा) और `DATA_INVENTORY_TRANSPORT.md` अद्यतित। (नोट: `LocationSource.kt` की `15s`/`30s` आवृत्ति व Remote Config defaults अपरिवर्तित हैं।)

- **T18 (Crashlytics स्थायी हल):**
  - `com.google.firebase.crashlytics` plugin (`3.0.8`, `[OWNER TO CONFIRM]` Parent संस्करण से मिलान) `google-services.json` मौजूद होने पर ही लगता है; न होने पर `com.crashlytics.android.build_id` का deterministic placeholder `resValue` बनता है।
  - अस्थायी `app/src/main/res/values/crashlytics.xml` (`RequireBuildId = false`) हटाया गया।
  - [ ] **असली फ़ोन जाँच:** release build पर Crashlytics में पहली crash रिपोर्ट **deobfuscate** होकर आती है (असली Kotlin/Java class/method/line दिखें, `a.b.c()` obfuscated नाम नहीं) और Android 16 पर नया CI debug APK बिना crash खुलता है।

- **T19 (CI क्रम और unit tests):**
  - [ ] **Actions पूरी तरह हरा तभी release माना जाए** (`build-apk.yml` में debug APK अब tests से पहले बन/अपलोड हो जाता है ताकि जाँच न रुके, लेकिन कोई भी test लाल होने पर workflow लाल रहता है; फ़ेल test की जाँच **`Show failing unit tests`** step और **`unit-test-reports`** artifact में देखें)।
