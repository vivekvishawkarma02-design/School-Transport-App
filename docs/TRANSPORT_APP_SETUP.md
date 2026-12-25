# School Transport App Setup Guide (Owner Steps — Hinglish)

Yeh guide owner (`[OWNER-EMAIL]`) ke liye step-by-step checklist hai taaki **School Transport** (`com.vivek.schooltransport`) existing Firebase project aur named Firestore database ke saath cleanly kaam kare.

> **Important:** Koi naya Firebase project mat banana. Yahi project aur database use karna hai jo baaki do apps use kar rahe hain.

---

## 1. Existing Firebase Project Check Karein
- **Firebase Project ID:** `gen-lang-client-0165558103`
- **Named Firestore Database ID:** `ai-studio-android-cpirepor-c096c7ab-e70c-4a6e-a857-45480b7c6954`
- **Android Package Name (`applicationId`):** `com.vivek.schooltransport`

---

## 2. Firebase Console Mein Android App Register Karein
1. [Firebase Console](https://console.firebase.google.com/) open karein aur project **`gen-lang-client-0165558103`** select karein.
2. **Project Settings (gear icon) -> General -> Your apps -> Add app -> Android** par click karein.
3. **Android package name:** `com.vivek.schooltransport` daalein.
4. **App nickname:** `School Transport` daalein.
5. **Debug SHA-1** add karein:
   - Is AI Studio / repo ke default debug keystore ka SHA-1:
     `2C:58:95:E5:9A:C2:80:B0:1B:55:4D:8E:76:50:91:60:06:B8:7F:7D`
   - Iske alawa apna local machine debug SHA-1 bhi add kar sakte hain (`./gradlew signingReport` ya `keytool -list -v`).
6. **Register app** par click karein aur `google-services.json` download karein.
7. **SHA-256 aur Play Console SHA-1/SHA-256 bhi add karein:**
   - Debug SHA-256: `4B:F9:85:6A:01:02:3A:B5:4D:2E:51:4C:40:1F:FC:2D:B3:53:91:2E:47:31:03:8A:E0:0F:B8:04:E9:53:5F:8E`
   - Apne **Upload Keystore** ka SHA-1 aur SHA-256 (`keytool -list -v -keystore my-upload-key.jks -alias upload`).
   - **Google Play Console -> App integrity -> Play App Signing** se Play App Signing certificate ka **SHA-1** aur **SHA-256** copy karke Firebase Android App settings mein **Add fingerprint** se add karein (warna Play Store se download karne par Google Sign-In fail ho jayega!).
8. Sab fingerprints add karne ke baad **fresh `google-services.json` dobara download** karein.

---

## 3. Authentication (Google Sign-In) Verify Karein
1. Firebase Console -> **Authentication -> Sign-in method** mein jaayein.
2. Confirm karein ki **Google** provider **Enabled** hai (already baaki apps ke liye enabled hoga).
3. Wahin **Web SDK configuration** expand karke **Web client ID** copy karein (format: `xxxx.apps.googleusercontent.com`).
4. Ye value `google-services.json` ke `oauth_client` (`client_type: 3`) mein bhi hoti hai — GitHub secret **`GOOGLE_WEB_CLIENT_ID`** mein yahi Web Client ID daalna hai.

---

## 4. GitHub Repository Secrets Set Karein
GitHub repo -> **Settings -> Secrets and variables -> Actions -> New repository secret**:

| Secret Name | Kya Daalna Hai |
|---|---|
| `GOOGLE_SERVICES_JSON` | Fresh downloaded `google-services.json` ka pura JSON content (ya base64) |
| `GOOGLE_WEB_CLIENT_ID` | Firebase Auth Google provider ka Web Client ID (`...apps.googleusercontent.com`) |
| `DEBUG_KEYSTORE_BASE64` *(optional, CI debug)* | GitHub Actions debug APK ki sthayi signing ke liye `debug.keystore.base64` file ki content (sirf debug ke liye) |
| `UPLOAD_KEYSTORE_BASE64` | Upload keystore `.jks` file ka base64 (`base64 -w 0 upload-keystore.jks`) |
| `STORE_PASSWORD` | Upload keystore ka store password |
| `KEY_PASSWORD` | Upload key ka password |
| `KEY_ALIAS` *(optional)* | Agar alias `"upload"` se alag hai toh daalein; warna default `"upload"` use hoga |
| `ADMOB_APP_ID_TRANSPORT` *(optional)* | AdMob Android App ID (`ca-app-pub-...~...`) release APK/AAB ke liye; blank rehne par ads OFF rehte hain |
| `ADMOB_BANNER_TRANSPORT` *(optional)* | Banner Ad Unit ID (`ca-app-pub-.../...`) for FREE/OVER_LIMIT vehicles |
| `ADMOB_INTERSTITIAL_TRANSPORT` *(optional)* | Interstitial Ad Unit ID (`ca-app-pub-.../...`) trip summary ke baad ke liye |
| `ADMOB_APPOPEN_TRANSPORT` *(optional)* | App Open Ad Unit ID (`ca-app-pub-.../...`) startup cadence ke liye |
| `ADMOB_REWARDED_TRANSPORT` *(optional)* | Rewarded Ad Unit ID (`ca-app-pub-.../...`) optional FREE/OVER_LIMIT trip start gate ke liye |

### Debug APK Signing Secret (`DEBUG_KEYSTORE_BASE64`)
- GitHub repo -> **Settings → Secrets and variables → Actions → New repository secret** mein naam `DEBUG_KEYSTORE_BASE64` rakhein aur apni maujooda `debug.keystore.base64` file ki poori content paste karke save karein.
- `build-apk.yml` is secret ko `env:` se padhta hai, `::add-mask::` (raw aur whitespace-cleaned dono) lagata hai (`set -x` disabled rehta hai taaki secret log mein kabhi print na ho), temporary `debug.keystore` banata hai, `keytool` se verify karta hai, aur job khatam hone par (`if: always()`) decoded file delete kar deta hai. Teeno modes (`existing`, `decoded`, `default`) mein `Debug signing mode: ...` log mein saफ़ print hota hai. `apksigner` fingerprint step par `continue-on-error: true` laga hai taaki agar `apksigner` missing/fail ho tab bhi APK artifact upload na ruke.
- Fork se aane wale `pull_request` par GitHub secrets provide nahi karta — yeh expected behaviour hai. Us sthiti mein workflow `default` signing fallback par chalta hai aur warning notice print karta hai (key sthayi nahi hoti, update-install aur Firebase SHA match nahi karte).
- **Warning:** Yeh sirf **debug** key hai; ise **release signing** ke liye kabhi use mat karein. Release AAB ke liye alag `UPLOAD_KEYSTORE_BASE64` secret (`release-aab.yml`) use hota hai. Koi keystore, base64, password, ya secret repo/docs mein commit na karein.

> Agar `release-aab.yml` run karte waqt koi required secret missing hoga toh workflow turant clear error dekar fail ho jayega.

---

## 5. Firebase Remote Config Keys Setup Karein
Firebase Console -> **Engage -> Remote Config** mein ye parameters add/verify karein:

| Parameter Key | Default / Recommended Value | Purpose |
|---|---|---|
| `use_firestore_data_source` | Release default `true`, Debug default `false` | `true` par real named Firestore DB use hota hai; explicit Remote Config `false` (kill switch) par app **Demo data** dikhata hai. Fetch fail/timeout par last activated remote value (ya agar koi remote value nahi hai to `BuildConfig` default) use hota hai |
| `app_check_enabled` | `false` | Default OFF; Play Integrity App Check rollout ke time `true` karein |
| `privacy_policy_url` | `""` *(optional `https://...`)* | About & Legal screen (`SettingsScreen`) par Privacy Policy link (khaali / non-HTTPS hone par row apne-aap **hidden** rehti hai — koi dead `"Link not set yet"` row nahi dikhti; hosted page bante hi Gradle `-PPRIVACY_POLICY_URL` ya Remote Config `privacy_policy_url` bharein) |
| `terms_url` | `""` *(optional `https://...`)* | About & Legal screen (`SettingsScreen`) par Terms of Use link (khaali / non-HTTPS hone par row apne-aap **hidden** rehti hai; hosted page bante hi Gradle `-PTERMS_URL` ya Remote Config `terms_url` bharein) |
| `support_email` | `""` *(optional email)* | Support contact email (`-PSUPPORT_EMAIL` Gradle property ya Remote Config `support_email`) |
| `location_notice_url` | `""` *(optional `https://...`)* | Trip consent screen par School transport location notice link (`-PLOCATION_NOTICE_URL` ya Remote Config `location_notice_url`) |
| `ping_near_seconds` | `60` *(clamped `20..300`)* | Stop ke paas (`near_radius_m` ke andar) ping interval (seconds) |
| `ping_far_seconds` | `120` *(clamped `60..600`)* | Stop se door (ya bina coordinates ke fallback) ping interval |
| `near_radius_m` | `1000` *(clamped `200..3000`)* | High-accuracy GPS & near-interval switch radius (meters) |
| `trip_max_minutes` | `240` *(clamped `30..720`)* | Bhoola hua trip auto-end karne ki limit (minutes) |
| `join_requested_role` | `"OTHER"` *(M13 `"single"` mode value)* | `joinRequests/{uid}.requestedRole` value sent when `join_role_mode = "single"` |
| `join_role_mode` | `"single"` *(later `"by_choice"` after M13 deploys)* | `"single"` sends `join_requested_role`; `"by_choice"` sends `"DRIVER"` / `"HELPER"` / `"OTHER"` from driver's choice |
| `write_expire_at_timestamp` | `false` *(later `true` for Firestore TTL)* | Writes Firestore `Timestamp` field `expireAt` alongside `expireAtMs` on `childBusStatus` CREATE and `busTrips` CREATE |
| `plan_gating_enabled` | `false` *(default OFF; `true` when M14 ready)* | Enables `PAID` / `FREE` / `OVER_LIMIT` gating & ads rules (`false` = today's GPS behavior, zero ads) |
| `ads_enabled_transport` | `true` | Global ads kill-switch inside `FREE` / `OVER_LIMIT` when `plan_gating_enabled = true` |
| `transport_banner_refresh_sec` | `60` *(clamped `30..300`)* | Anchored banner refresh cadence (seconds) |
| `transport_startup_interval_min` | `30` *(clamped `10..240`)* | Minimum gap (minutes) between startup App Open ads |
| `transport_interstitial_min_gap_min` | `5` *(clamped `1..60`)* | Minimum gap (minutes) between post-summary interstitial ads |
| `free_trip_ad_credits_required` | `4` *(clamped `0..6`)* | Rewarded ad credits required before starting a free trip (`0` = no gate) |
| `rewarded_gate_fail_open` | `true` | Fail-open after 3 failures or 60s wait so driver is never stuck |
| `bus_contract_v11_enabled` | `false` *(flip `true` ONLY after "Deploy Firebase rules-only" succeeds)* | Bus Contract v1.1 (shift-aware `_M`/`_E` IDs, helper co-marking, 120-student cap, `busLive` status codes) |

Publish changes par click karna na bhulein.

---

## 6. Phone Par Kya Test Karna Hai (T1 — Read-Only Check)
1. **Demo Mode Check (`use_firestore_data_source = false`):**
   - App open karein -> **Preview Demo Bus** ya Google Sign-In tap karein.
   - Top par **"Demo data"** badge dikhna chahiye.
   - Home par Bus 07, Vehicle Documents (Valid / Expiring soon / Expired), Morning/Evening shifts aur Stops dikhne chahiye.
   - Stop par tap karke students list + search check karein (confirm karein koi phone number ya call button nahi hai).
2. **Live Firestore Check (`use_firestore_data_source = true`):**
   - **Sign in with Google** tap karein -> account choose karein.
   - Main app (M10) se generate kiya hua WhatsApp message paste karein (`<orgId>~<CODE>`).
   - Confirm karein bare code (bina `orgId~` ke) paste karne par clear error message aata hai.
   - Valid code se link karne ke baad **Home -> Stop Detail -> Students** verify karein.
   - **Settings -> Link check** kholkar UID tail, bus count, payload bytes, IST timestamp, App Check aur Remote Config state verify karein.
   - **Self-unlink** aur **Delete my account** (test account par) test karein.
   - Airplane mode ON karke offline cached data aur "Offline · Saved data" chip verify karein.

---

## 7. Phone Par T2 Trip & Live Location Kaise Test Karein
1. **Driver Phone Battery Optimization Tip (OEM Phones — Xiaomi / Vivo / Oppo / Realme / Samsung):**
   - Settings -> Link check -> **Trip Diagnostics** mein **Battery optimization** row check karein.
   - Agar trip lambi chalti hai aur screen lock par updates rukte hain, toh phone ki Settings -> Apps -> **School Transport** -> Battery -> **Unrestricted / No restrictions** set karne ki salah driver ko dein (Play policy compliant: app khud aggressive popup nahi dikhata).
2. **Demo Mode Mein Trip Test:**
   - Home bus card par shift select karein (Morning/Evening) -> **Start trip** tap karein.
   - **Before Starting Trip** notice screen padhkar **I agree — Start trip** tap karein.
   - Location ("While using the app") aur Android 13+ Notification permission dein.
   - **Trip running** screen par elapsed timer, simulated Noida stops ke saath movement aur **Sending ✓** chip dikhna chahiye.
   - Notification shade neeche kholkar **"Trip running — Stop"** button tap karke confirm karein trip turant band hoti hai.
3. **Live Firestore & Console Verification (`organisations/{orgId}/busLive/{busKey}`):**
   - Trip start karne par Firebase Console (named database `ai-studio-android-cpirepor-...`) -> `organisations -> {orgId} -> busLive -> {busKey}` mein `status: "RUNNING"`, `lat`, `lng`, `tripId`, `serverTime` dikhna chahiye.
   - Airplane mode ON karein: **Waiting for network** chip dikhega aur koi offline ping queue nahi hoga; **End trip** offline tap karne par app local end queue save karke wapas online aane par automatically `status: "ENDED"` bhej dega.
   - Online **End trip** tap karne par `busLive/{busKey}` par `status: "ENDED"` ho jaayega aur `lat`, `lng`, `accuracyM`, `speedKmh`, `headingDeg`, `nextStopOrder`, `atStop` delete ho jaayenge.

---

## 8. Phone Par T3 (Boarding / Drop, 7-Day History, Driver Docs) aur Firestore TTL Check
1. **Demo Mode Check (`use_firestore_data_source = false`):**
   - Home card par **Driver Documents** (License, Medical, Police, Training expiry dates), **Boarding & Drop**, aur **Trip History (7d)** buttons dikhne chahiye (sirf linked driver ko).
   - **Boarding & Drop** open karein -> ek student par tap karke **Board -> Drop** aur dusre student ke **Edit** icon se **Absent** mark karein; **Undo** banner se 2 minute ke andar undo test karein.
   - Bulk **"Mark all waiting at stop boarded"** aur **"Reached school: drop all boarded"** confirmations test karein.
   - Trip start karke **End trip** tap karein -> agar kuch bacche Waiting/Boarded hain toh unmarked prompt aayega; **End trip anyway** tap karne par **Trip Summary** screen khulni chahiye aur summary **Trip History (7d)** mein dikhni chahiye.
2. **Live Firestore Verification (`M12` Rules Required):**
   - Boarding mark karne par `organisations/{orgId}/childBusStatus/{childKey}_{yyyyMMdd}` document `expireAtMs` (date + 8 days) ke saath dikhna chahiye.
   - Trip end karne par `organisations/{orgId}/busTrips/{busKey}_{tripId}` document `distanceKm`, `stopsReached`, counts aur `expireAtMs` (endedAtMs + 8 days) ke saath dikhna chahiye (bina kisi raw GPS points array ke).
   - Offline mark karke Airplane mode band karne par **All synced ✓** banner/pill auto-flush hona chahiye aur **Settings -> Link check -> Boarding & History** card mein counts update dikhne chahiye.
3. **Firestore TTL Policies Enable Karein (8-Day Auto-Cleanup):**
   - Firestore TTL **Timestamp type field (`expireAt`)** par kaam karta hai (`expireAtMs` Long par nahi). Pehle Remote Config mein `write_expire_at_timestamp = true` publish karein (T6 / M13 ready).
   - Google Cloud Console -> **Firestore -> Databases -> `ai-studio-android-cpirepor-c096c7ab-e70c-4a6e-a857-45480b7c6954` -> Time-to-live (TTL)** par jaakar two policies add/verify karein:
     1. Collection group: **`childBusStatus`**, Timestamp field: **`expireAt`**
     2. Collection group: **`busTrips`**, Timestamp field: **`expireAt`**
   - **Note (~24h Deletion Lag):** Firestore TTL guaranteed immediate delete nahi karta; expiry timestamp ke baad deletion mein usually ~24 ghante tak lag sakta hai (client `date` query waise bhi 7 din hi dikhati hai).

---

## 9. T5: Join Organisation Setup & Testing Steps (School & Driver)
1. **Remote Config Flag (`join_requested_role`):**
   - Abhi default **`"OTHER"`** rakhein kyunki current main-app Firestore rules `"OTHER"` accept karte hain (`"DRIVER"` / `"HELPER"` M13 rules deploy hone ke baad Remote Config se switch kar sakte hain, bina app update ke).
   - Driver ka chuna hua exact role (`Driver`, `Helper / Conductor`, `Transport in-charge`) hamesha `message` field mein clear text ke saath jaata hai.
2. **Demo Mode Par Test (`use_firestore_data_source = false`):**
   - Google Sign-In ya Demo Mode se fresh session open karne par **Join Your School** screen khulti hai.
   - **Request Join Tab:** School code **`DEMO01`** daal kar **Find School** tap karein -> **"Demo Public School"** confirm karein -> Name/Phone/Role bhar kar **Send Join Request** tap karein -> **School Approval** screen khulegi -> **5 second ruk kar "Check again"** tap karein -> automatically Approved & Active ho jaayega aur **Add Bus** open hoga (`demo_school_01~DEMO2345`).
   - **Invite Code Tab:** School code **`DEMO01`** + Invite code **`DEMOINV1`** daalein -> turant Active member bankar **Add Bus** screen par jaayenge.
3. **Live Main App Mein School Owner Kya Karega:**
   - **Option A (Join Request Approve):** Main **School Report Card** app mein **Organisation -> Members -> Pending Join Requests** kholein -> driver ka naam, phone aur message (`Role requested: Driver`) dekhkar **Approve** (ya reason ke saath **Reject**) karein.
   - **Option B (Invite Code):** Main app mein **Members -> Invite Codes -> Generate Invite** karein aur school code + invite code driver ko WhatsApp par bhejein.
   - **Bus Link Gate:** Jab tak driver ka kam se kam ek active school membership nahi hai, **Add Bus** band rehta hai aur Home par **"Join your school first"** dikhta hai.
   - **Settings -> My Schools:** Driver apne joined schools dekh sakta hai (`"To leave a school, ask your school administrator."`), aur **Delete my account** pending join requests ko cleanup kar deta hai (`members/{uid}` school hi remove karta hai).

---

## 10. T6: M13 Rollout Cutover & Membership Loss Checks

1. **M13 Deploy Hone Se Pehle (Safe Default State):**
   - Remote Config defaults **`write_expire_at_timestamp = false`** aur **`join_role_mode = "single"`** par chhod dein.
   - Purane aur naye app builds current Firestore rules ke saath bina error ke chalte rahenge (`joinRequests/{uid}.requestedRole = "OTHER"`, `expireAt` Timestamp field nahi likha jaata).

2. **Main App M13 Rules Deploy Hone Ke Baad Owner Cutover Steps:**
   - Pehle main app **M13** ke updated Firestore rules aur `childBusStatus` / `busTrips` TTL policies deploy karein.
   - Firebase Console -> **Engage -> Remote Config** mein ye do values update karke **Publish changes** karein (kisi Play Store app update ki zaroorat nahi):
     1. **`write_expire_at_timestamp`** -> **`true`** *(client `childBusStatus` CREATE aur `busTrips` CREATE / re-send par `expireAt` Firestore `Timestamp` likhna shuru kar dega; `expireAtMs` se exact millisecond match hoga; Firestore TTL lag ~24 ghante hota hai)*.
     2. **`join_role_mode`** -> **`"by_choice"`** *(driver ki choice `Driver` -> `"DRIVER"`, `Helper / Conductor` -> `"HELPER"`, `Transport in-charge` -> `"OTHER"` seedha `joinRequests/{uid}.requestedRole` mein bhejega)*.

3. **Demo Mode Mein Membership Removal Test (`use_firestore_data_source = false`):**
   - **Settings** screen par **"Simulate membership removed (Demo)"** switch ON karein.
   - Koi active trip chalayein ya **Boarding & Drop** / **Add Bus** par write attempt karein -> turant local trip pause/stop hoga, pending boarding marks aur trip summary DataStore mein safe rahenge, aur **Home** / **Trip Running** ke top par full-width banner (`"Your school access is not active..."`) aur **"Check again"** button dikhega.
   - Switch wapas OFF karke **"Check again"** tap karein -> pending marks aur trip summary automatically order mein upload ho jaayenge aur **Settings -> Link check -> Access** card clear ho jaayega.

---

## 11. T7: Plan Gating & Ads Testing Guide (Hinglish)

1. **Default Safe Behaviour (`plan_gating_enabled = false`):**
   - Naya update lagane par jab tak Remote Config mein `plan_gating_enabled = true` nahi karte, har bus pehle jaisa hi chalega (live GPS ON, koi ad nahi, koi AdMob SDK initialize nahi).
2. **Demo Mode Mein Sab Tiers Check Karein (`Settings -> Simulate plan gating (Demo)` ON karein):**
   - **Bus 07 (`PAID`):** Home par **"GPS"** chip dikhegi, zero ads dikhenge, aur trip har **2 minute (120s)** par GPS bhejega.
   - **Bus 08 (`FREE`):** Home par **"Manual stops"** chip + static line (`"To remove ads or enable GPS, talk to your school."`) + Demo ad slot dikhega. **Start trip** dabane par **Quick ad before trip** dialog khulega (4 Demo rewarded ads dekhein ya **"Simulate rewarded ad failure (Demo)"** ON karke 3 failures ke baad fail-open message `"Ad not available — you can start the trip now."` dekh kar trip shuru karein). Running screen par GPS ke bina **"Reached [stop name]"** aur **Undo** test karein.
   - **Bus 09 (`OVER_LIMIT`):** **"Not in plan"** + **"Manual stops"** chip aur shaant sandesh (`"This vehicle is not covered by your school's plan. Ask your school office."`) dikhega.
   - **Bus 10 (`PAID` Expired):** **"Plan expired"** + **"Manual stops"** chip aur `"Your school's plan has expired."` dikhega.
3. **Production AdMob & M14 Cutover:**
   - GitHub Secrets mein 5 `ADMOB_*_TRANSPORT` keys add karein, M14 main app update se `busSummaries` par `planTier` publish hone dein, phir Firebase Remote Config mein `plan_gating_enabled = true` Publish karein. Details ke liye `docs/TRANSPORT_PLAN_BEHAVIOUR.md` dekhein.

---

## 12. T8: Reliability, Privacy & Diagnostics Testing Guide (Hinglish)

1. **Force-Stop / Phone Restart Ke Baad Trip Resume Check:**
   - Koi active trip shuru karein (Demo ya Live GPS/Manual mode).
   - Android Settings -> Apps -> **School Transport** -> **Force stop** karein (ya phone restart karein), phir app dobara kholein.
   - Home screen par **Interrupted trip** card dikhna chahiye jisme shift, shuru hone ka IST samay, aur mode (GPS/Manual) likha hoga:
     - **Resume trip** tap karein: trip usi `tripId` ke saath wapas chalu ho jaayega (GPS trip mein naya `START` doc nahi banega, sirf location updates aur foreground service resume hogi; agar permission hat gayi ho toh pehle consent screen khulegi).
     - **End now** tap karein: trip cleanly end ho jaayega aur recovery card hat jaayega.
     - Agar trip `trip_max_minutes` se zyada purana ho chuka hai toh **Resume trip** tap karte hi woh automatically end ho jaayega.
2. **Offline Banners & Auto-Sync Check:**
   - Airplane mode ON karke **Home**, **Boarding & Drop**, **All Students**, **Trip History**, aur **Running Trip** (manual mode) par offline banner aur **Retry** button check karein.
   - Airplane mode band karte hi queued boarding marks / pending end-of-trip summary bina manual restart ke automatically sync hone chahiye.
3. **Privacy Controls (`Settings`):**
   - **Screen protection** toggle ON karke screenshot lene ya Recent Apps preview dekhne ki koshish karein (`FLAG_SECURE` screen ko block karega). Default OFF rehta hai.
   - **Crash reports** toggle OFF karke confirm karein Crashlytics opt-out save hota hai (default ON; release builds mein hi Crashlytics send hota hai).
4. **Diagnostics & Report a Problem:**
   - **Settings -> Link check** mein **Recent Masked Errors** card dekhein (max 20 entries, bina kisi email, phone, UID, coordinate, ya raw doc ID ke).
   - **Settings -> Report a problem** (ya **Link check** ke button) se **Copy** ya **Share** report test karein aur confirm karein ki report mein sirf version, device API, counts, aur masked error codes hain.
5. **Battery Optimization Guidance:**
   - Home par dikhne wale one-time battery tip card (ya **Settings -> Battery optimization**) se Android battery settings khulni chahiye (bina kisi `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` popup ke). Dismiss karne ke baad card dobara nahi aata.
6. **Full Audit & Play Submission Checklist:**
   - Release submission se pehle `docs/SECURITY_AND_PLAY_READINESS.md`, `docs/PLAY_STORE_LISTING_TRANSPORT.md` (canonical Play listing + Data Safety + 8 permissions draft; `docs/PLAY_STORE_LISTING.md` se synced) aur `docs/TRANSPORT_R8_REVIEW.md` review karein.
7. **Kotlin Import Integrity Check:** `node scripts/check-kotlin-imports.mjs` run karke verify karein ki sabhi `com.example.*` imports valid declarations se resolve hote hain (0 unresolved).

---

## 13. T9: Bus Contract v1.1 Rollout (`bus_contract_v11_enabled`)

1. **Default Safe State (`bus_contract_v11_enabled = false`):**
   - Jab tak flag `false` hai (ya invalid/missing value hai), app poori tarah purane legacy contract par chalta hai (`{childKey}_{yyyyMMdd}` IDs, 60-student cap, aur 10-key `busLive` `ENDED` doc).
2. **Exact Rollout Order (Follow Strictly):**
   - **Step 1:** Main repo mein **"Deploy Firebase rules-only"** run karke confirm karein ki woh successfully complete ho gaya hai (`firestore.rules` is repo mein nahi hai). **Isse pehle flag `true` mat karein.**
   - **Step 2:** Firebase Console -> **Engage -> Remote Config** mein **`bus_contract_v11_enabled`** ko **`true`** set karke **Publish changes** karein (bina app update ke).
   - **Step 3:** Ek test bus par verify karein:
     - **Settings -> Link check** mein `bus_contract_v11_enabled = true` dikhna chahiye.
     - Morning aur Evening shift mark karne par alag `_M` aur `_E` `childBusStatus` docs banne chahiye; linked helper/driver dusre driver ki chalti trip ke dauran bhi mark/undo kar sake.
     - GPS bus ki chalti trip par **Trip status** selector (Normal / Delayed / Breakdown / Arrived + reason chips) dikhna chahiye (Manual/FREE bus par nahi), aur **End trip** ke baad `busLive` doc mein 11 keys (`statusCode: "ENDED"`) honi chahiye bina kisi location ya `statusNoteCode` field ke.
3. **Full Details:** `docs/BUS_CONTRACT_V1_1_ADOPTION.md` dekhein.

---

## 14. QA Packs, Store Specs, Accessibility & Release Size

- **Real-bus QA checklist (Hinglish, 3 stages + rollback):** `docs/QA_REAL_BUS_TEST.md`
- **Demo Mode scope (what it shows vs does not test):** `docs/QA_DEMO_MODE.md`
- **Play Store listing, Data Safety & permissions (Transport):** `docs/PLAY_STORE_LISTING_TRANSPORT.md`
- **Play Store graphics spec & screenshot guide:** `docs/STORE_GRAPHICS_SPEC.md`
- **Pre-submission release checklist:** `docs/RELEASE_CHECKLIST_TRANSPORT.md`
- **Accessibility checklist:** Release se pehle TalkBack, touch target, contrast, reduced motion aur Hindi font-scale checks ke liye `docs/ACCESSIBILITY_CHECKLIST.md` dekhein.

### डेटा स्रोत (T13) & App Check Rollout Order
- **Release default असली डेटा:** `app/build.gradle.kts` में `USE_FIRESTORE_DATA_SOURCE` अब `buildTypes` के हिसाब से है — `release = true` (असली Firestore) और `debug = false` (Demo data)।
- **Remote Config की भूमिका:** यदि Remote Config fetch fail या timeout हो जाए, तो ऐप पहले SDK की आखिरी सक्रिय **remote** value (`VALUE_SOURCE_REMOTE`) देखता है; यदि कोई remote value नहीं है, तो `BuildConfig.USE_FIRESTORE_DATA_SOURCE` पर लौटता है। `release` में Remote Config से साफ-साफ `use_firestore_data_source = false` भेजने पर मौजूदा kill-switch व्यवहार चलता है। यदि `release` में Firebase config (`google-services.json`) नहीं है, तो ऐप crash नहीं होता और चुपचाप Demo data पर नहीं जाता — Auth screen और Org Join screen पर साफ संदेश (`"ऐप का सेटअप अधूरा है, कृपया स्कूल से संपर्क करें"`) दिखाता है।
- **Demo Mode रास्ता:** `AuthScreen` पर Google Sign-In के नीचे हल्का secondary **Demo** बटन हमेशा उपलब्ध है (`demo_mode_button`), ताकि Play reviewers और testers release build में भी Demo देख सकें। Demo मोड में हर स्क्रीन के ऊपर `"डेमो डेटा"` / `"Demo data"` badge दिखता है और Demo session असली Firestore से पूरी तरह अलग रहता है।
- **App Check (Play Integrity) Rollout Order:** Firebase Console में Firestore/Auth App Check **enforcement तब तक ON न करें** जब तक तीनों ऐप्स (Main, Parent, Transport) के Play Store builds में App Check सक्रिय और सत्यापित न हो जाए।

### School Code Lookup Format (T12 / T14)
- **Length:** **4 se 30 akshar, ank ya hyphen (`-`)** (Main `firestore.rules` regex `^[a-z0-9][a-z0-9\-]{2,28}[a-z0-9]$` se match; invite code limit `6..32` alag aur unchanged hai).
- **Case handling:** Driver kisi bhi case (lowercase/uppercase/mixed) mein code daal sakta hai; UI mein **UPPERCASE** dikhta hai, jabki Firestore `orgCodes/{docId}` lookup aur diagnostic path hamesha **lowercase** (`Locale.US`) doc id par hota hai (`SchoolCodeNormalizer.orgCodeDocId`).
- **Hyphenated legacy codes & fallback:** Transport ab hyphen (`-`, Unicode dashes, Hindi digits, double dashes) ko Main ke niyam ke mutabik preserve karke pehle `orgCodes/{hyphenPreservedDocId}` par padhta hai; keval doc na milne par hi (agar alag ho toh) separator-stripped `orgCodes/{strippedDocId}` par fallback lookup karta hai.
- **Wrong-code cooldown (T14):** 5 lagatar galat code (school/invite) par `60s`, 6th par `5 min`, 7th+ par `30 min` cap (monotonic `SystemClock.elapsedRealtime()` + reboot-safe + DataStore persistence; success par reset)। **Yeh sirf galti se galat type hone se bachav hai; asli security Firestore rules mein hai।**

### Release size
Current `app/src/main/res/drawable/` assets (**51,607 bytes** total, down from **553,696 bytes** after **T12** converted `img_driver_bus_hero_1797093787000.jpg` (546,625 B) to lossy WebP (44,536 B, full `1376 × 768`); previously down from **871,638 bytes** in **T11**):

| File | On-disk size | Status |
|---|---|---|
| `img_driver_bus_hero_1797093787000.webp` | 44,536 bytes (~43.5 KB), `1376 × 768` | OK (WebP q82, `AuthScreen` only; runtime decode sampled via `rememberSampledDrawablePainter`) |
| `ic_bus_glyph.xml` | 3,917 bytes | OK (original 108dp flat vector, safe zone `21..87`) |
| `ic_launcher_monochrome.xml` | 2,667 bytes | OK (Android 13+ themed icon silhouette) |
| `ic_launcher_foreground.xml` | 286 bytes | OK (references `@drawable/ic_bus_glyph`) |
| `ic_launcher_background.xml` | 201 bytes | OK (flat `@color/ic_icon_background`) |

### Known state gaps
Unified screen states (`ScreenStateModel.kt` / `ScreenStateMappers.kt`) are mapped strictly from state the ViewModel already exposes (no new Firestore reads, listeners, or network calls). Remaining gaps where no separate source exists today:

1. **All Students (`AllStudentsScreen`):** No standalone student-roster query or loading flag exists because students are embedded in `BusSummary.routes[].stops[]`. Loading and error states reuse the shared `dataState` bus sync.
2. **Home Buses selector (`HomeScreen` / `HomeCards`):** Buses are rendered inline on Home via `dataState.buses` rather than a separate repository call; `mapHomeAndBusesState` is shared directly.
3. **Trip History (`TripHistoryScreen`) — error & approval source:** `TransportViewModel.refreshTripHistory()` does not populate `TripHistoryUiState.errorMessage`, and no separate `WaitingApproval` flag is stored for Trip History. Permission-denied and error states therefore read the already-populated `tripHistoryDiagnostics` and `accessState` (and `WaitingApproval` is not separately shown on Trip History).
4. **Trip History when `selectedBus == null`:** There is no dedicated "no bus linked" state separate from `EmptyReason.NO_TRIPS`; when no bus is linked, Trip History displays the empty trips state (`अभी कोई ट्रिप पूरी नहीं हुई`).
5. **Link Check (`LinkCheckScreen`):** `LinkCheckScreen` does not receive a dedicated `isNetworkOnline` flag or `onRetry` callback; offline status reflects `dataState.diagnostics.isFromCache` only, without an inline retry action.
6. **Home cached buses on a later error:** When `dataState.buses` is non-empty and a subsequent sync error occurs, `mapHomeAndBusesState` keeps showing the cached buses (with `Offline(cached = true)` when offline/from cache) instead of replacing the screen with a full-screen error state.

---

## 15. Crashlytics कैसे काम करता है और डीबग APK खुलते ही crash हो तो क्या करें

### Crashlytics कैसे काम करता है (T18 — स्थायी हल)
1. **Plugin कब लगता है:**
   - रूट `build.gradle.kts` में `alias(libs.plugins.firebase.crashlytics) apply false` और `gradle/libs.versions.toml` में `firebaseCrashlyticsPlugin = "3.0.8"` (`[OWNER TO CONFIRM]` Parent के सटीक वर्ज़न से मिलान करें)।
   - `app/build.gradle.kts` में `if (file("google-services.json").exists()) { apply(plugin = "com.google.firebase.crashlytics") }` — यानी Crashlytics Gradle plugin **सिर्फ़ तभी** लगता है जब `app/google-services.json` मौजूद हो। (`google-services` plugin मौजूदा `MissingGoogleServicesStrategy.WARN` + `googleServices.missing.passthrough=true` कॉन्फ़िगरेशन के साथ वैसा ही रहता है।)
   - जब `google-services.json` मौजूद होता है, तो plugin अपने-आप `com.google.firebase.crashlytics.mapping_file_id` resource बनाता है (debug में 32-शून्य प्लेसहोल्डर, release में यूनिक hex ID) और release में `uploadCrashlyticsMappingFileRelease` टास्क उपलब्ध कराता है ताकि R8/ProGuard stack traces deobfuscate हो सकें।
   - इसलिए T16 का अस्थायी patch (`app/src/main/res/values/crashlytics.xml` में `com.google.firebase.crashlytics.RequireBuildId=false`) हटा दिया गया है।
2. **बिना `google-services.json` वाले build में क्या होता है:**
   - जब `app/google-services.json` नहीं होता (लोकल/AI Studio/CI बिना Firebase secret), Crashlytics plugin नहीं लगता।
   - `app/build.gradle.kts` का `defaultConfig` उस स्थिति में `resValue("string", "com.crashlytics.android.build_id", "00000000-0000-0000-0000-000000000000")` जोड़ता है, जिसे `CommonUtils.getMappingFileId()` fallback के रूप में पढ़ता है और `CrashlyticsCore` `IllegalStateException` नहीं फेंकता।
3. **CI में क्या देखना है:**
   - `GOOGLE_SERVICES_JSON` सेट होने पर CI build log में `:app:processDebugGoogleServices` और `:app:injectCrashlyticsMappingFileIdDebug` (debug) या `:app:injectCrashlyticsMappingFileIdRelease` (release) के `OK` / executed होने की पुष्टि करें।
   - Release (`release-aab.yml`) में R8 `mapping.txt` और `uploadCrashlyticsMappingFileRelease` के सफल होने (या बिना नेटवर्क के Play Console पर `mapping.txt` अपलोड करने) की जाँच करें।
   - सुनिश्चित करें कि `releaseRuntimeClasspath` में `firebase-appcheck-debug` नहीं है और debug crash capture कोड (`app/src/debug/`) release में नहीं है।

### अगर कभी फिर खुलते ही crash हो तो क्या करें
1. **फ़ोन पर क्रैश कारण देखें और शेयर करें (Debug APK में ही):**
   - debug build में स्थानीय क्रैश लॉग सेवर लगा है (`app/src/debug/` में; release APK/AAB में इसका कोई कोड नहीं जाता)।
   - अगर debug APK किसी कारण से बंद (crash) होता है, तो **ऐप को एक बार फिर से खोलें** — स्क्रीन पर **"पिछली बार ऐप बंद हुआ था" / "Last time the app crashed"** बॉक्स दिखेगा।
   - इसमें केवल समय, ऐप वर्ज़न, Android वर्ज़न, exception और stack trace होता है (कोई email, UID, या school code नहीं)।
   - **"शेयर करें" / "Share"** बटन दबाकर WhatsApp/Email/Copy से पूरा लॉग भेजें, फिर **"हटाएँ" / "Delete"** दबाकर फ़ाइल साफ़ करें।
2. **अगर `FirebaseInitProvider` में (Activity खुलने से पहले) crash हो:**
   - स्थानीय क्रैश स्क्रीन नहीं खुल पाती — उस स्थिति में `adb logcat -d -s AndroidRuntime:E FirebaseCrashlytics:E` भेजें।
   - सबसे पहले जाँचें कि build में `app/google-services.json` के साथ `:app:injectCrashlyticsMappingFileIdDebug` चला था या नहीं; त्वरित अलगाव (isolation) के लिए बिना `GOOGLE_SERVICES_JSON` के debug APK चलाकर तुलना करें।

---

## 16. CI और tests (T19)
- **क्रम:** `.github/workflows/build-apk.yml` में `Run unit tests` अब debug APK बनाने और `school-transport-debug-apk` artifact upload होने **के बाद** चलता है। `continue-on-error` का उपयोग नहीं किया गया है — इसलिए अगर कोई unit test फ़ेल हो, तो **APK फिर भी artifact में डाउनलोड के लिए मिलता है**, और पूरा workflow आख़िर में **लाल (failed)** दिखता है। `Clean temporary build files` (`if: always()`) सबसे अंत में चलता है।
- **फ़ेल test का कारण कहाँ दिखेगा:**
  - Actions run log में **`Show failing unit tests`** step (`if: always()`) हर फ़ेल/error test का नाम, संदेश और stack trace का पहला हिस्सा (≤ 2,500 अक्षर प्रति test) सीधे log और **`::error::`** annotation में दिखाता है।
  - पूरा HTML और XML report **`unit-test-reports`** artifact (`app/build/reports/tests/testDebugUnitTest/` और `app/build/test-results/testDebugUnitTest/`) के रूप में अपलोड होता है।
- **Sandbox और CI के फ़र्क़:**
  - CI में असली `GOOGLE_SERVICES_JSON` (जिससे Crashlytics Gradle plugin सक्रिय होता है और `default_web_client_id` बनता है), `GOOGLE_WEB_CLIENT_ID` secret और **JDK 21** सेट रहते हैं।
  - लोकल/AI Studio sandbox में `app/google-services.json` और `GOOGLE_WEB_CLIENT_ID` आमतौर पर खाली होते हैं — इसीलिए कुछ tests (जैसे `CredentialManager` को छूने वाला startup auto sign-in) सिर्फ़ CI वातावरण में अलग व्यवहार दिखा सकते हैं।
- **रिलीज़ नियम:** जब तक Actions पूरी तरह हरा (tests सहित पास) न हो, उसे release न मानें।





