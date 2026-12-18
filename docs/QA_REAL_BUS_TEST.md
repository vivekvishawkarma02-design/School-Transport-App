# Real-Bus QA Checklist (School Transport — Hinglish)

Yeh checklist owner (`vivekvishwakarma0050@gmail.com`) aur real-bus tester ke liye phone-friendly guide hai. Har step **line se** karo, aur har stage pass hone par hi agle stage par jaao.

> **Demo Mode warning:** Demo Mode se sirf UI check hota hai, Firestore ya real rules nahi. Release se pehle yeh real-bus checklist zaroori hai. Details ke liye `docs/QA_DEMO_MODE.md` dekho.

---

## Test Se Pehle Ki Taiyari (2 Minute)

- **Firebase Project ID:** `gen-lang-client-0165558103`
- **Named Firestore Database ID:** `ai-studio-android-cpirepor-c096c7ab-e70c-4a6e-a857-45480b7c6954`
- **App Package:** `com.vivek.schooltransport`
- **Chahiye:**
  - 1 Driver phone (test Google account)
  - 1 Helper phone (Stage 2 Step 14 ke liye — alag test Google account, same ACTIVE bus par linked)
  - Main **School Report Card** app (school admin account, approval aur bus link code ke liye)
  - 1 Parent phone (Stage 2 Step 15–16 ke liye — live status dekhne ko)
  - Firebase Console open (laptop ya browser mein)
- **Language check:** App ko **Hindi** aur **English** (Settings se) dono mein ek baar check kar lo; labels hamesha single-language hone chahiye.

---

## STOP IMMEDIATELY AND FLIP FLAG BACK (Emergency Rollback Box)

Agar **Stage 2** (`bus_contract_v11_enabled = true`) ke dauran inme se **koi bhi** cheez dikhe, toh **turant test rok do**:
- Boarding mark/undo par `PERMISSION_DENIED` ya continuous retry loop aaye.
- `childBusStatus` mein Morning aur Evening ek-dusre ka record overwrite karein, ya `_M`/`_E` ke alawa koi galat suffix bane.
- Helper ke update se `driverUid`, `shift`, `tripId`, ya `orgId` badal jaaye.
- **End trip** ke baad `busLive/{busKey}` mein `lat`, `lng`, ya `statusNoteCode` abhi bhi dikh raha ho.
- Manual-mode (`FREE` / `OVER_LIMIT` / expired) bus par GPS status selector dikhe ya `busLive` write ho jaaye.
- App crash ho jaaye ya driver trip end na kar paaye.

**Turant Rollback Kaise Karein (bina app update ke):**
1. Firebase Console -> Project **`gen-lang-client-0165558103`** -> **Engage -> Remote Config** kholo.
2. **`bus_contract_v11_enabled`** ko **`false`** set karo.
3. **Publish changes** dabao (confirm hone do).
4. Driver app close karke dobara kholo -> **Settings -> Link check** mein confirm karo **`bus_contract_v11_enabled = false`** dikh raha hai.
   *(Note: Pehle se offline queue mein pade `_M`/`_E` ya legacy records apne saved `docId` ke saath hi safely flush honge.)*
5. Phir neeche "Agar galat ho toh yeh bhejein" wala data ikattha karke bhejo.

---

## Stage 1 — Flag OFF (`bus_contract_v11_enabled = false`)

Pehle legacy contract par poora driver flow verify karo.

### Step 1: Flag aur Database Check
- **Action:** Firebase Console -> **Engage -> Remote Config** mein confirm karo `use_firestore_data_source = true` aur `bus_contract_v11_enabled = false` hai. Named database **`ai-studio-android-cpirepor-c096c7ab-e70c-4a6e-a857-45480b7c6954`** select karo. Driver app kholo.
- **Expected result:** App sign-in screen par aata hai (ya signed-in hone par Home par). Top par **"Demo data"** badge **nahi** dikhna chahiye. Sign-in ke baad **Settings -> Link check** mein `bus_contract_v11_enabled = false` dikhna chahiye.
- **Agar galat ho toh yeh bhejein:** **Settings -> Link check** ka screenshot aur Remote Config parameters ka screenshot.

### Step 2: Google Sign-In
- **Action:** **Sign in with Google** tap karo aur test driver Google account choose karo.
- **Expected result:** Bina crash/error ke sign-in complete hota hai. Fresh account ho toh **Join Your School** ya unjoined Home card dikhta hai.
- **Agar galat ho toh yeh bhejein:** Screen par dikha exact error message ka screenshot, phone Android version, aur **Settings -> Link check** (ya sign-in fail ho toh build type: debug/release aur SHA-1 match status).

### Step 3: School Join Request (ya Invite Code)
- **Action:** **Join Your School** kholo -> test school code daal kar school find karo -> naam/phone/role bharo -> **Send Join Request** tap karo. *(Alternate: Invite code tab se school code + invite code redeem karo.)*
- **Expected result:** Request submit hoti hai aur **School Approval** (waiting) screen dikhti hai. Jab tak approval nahi hota, **Add Bus** band/gated rehta hai.
- **Agar galat ho toh yeh bhejein:** Waiting screen ka screenshot, **Settings -> Report a problem** text, aur time (IST) jab request bheji thi.

### Step 4: Approval aur Bus Link
- **Action:** Main app mein school admin se driver request **Approve** karo. Driver app mein **Check again** tap karo. Phir **Add Bus** kholkar:
  1. Pehle **bina `orgId~`** ke sirf code paste karo.
  2. Phir Main app se mila poora **`<orgId>~<CODE>`** paste karke submit karo.
- **Expected result:** Bare code par clear error aata hai. Poora `<orgId>~<CODE>` paste karne par bus link ho jaati hai, aur Home par bus card, stops, aur students list dikhne lagti hai.
- **Agar galat ho toh yeh bhejein:** Error message ka screenshot (token mask karke), **Settings -> Link check** ka screenshot, aur `organisations/{orgId}/busSummaries` mein bus document ka status (`ACTIVE` hai ya nahi).

### Step 5: Trip Start (Flag OFF)
- **Action:** Home/Trip tab par shift (Morning ya Evening) select karo -> **Start trip** tap karo -> notice padhkar **I agree — Start trip** tap karo -> permissions allow karo. Firebase Console mein `organisations/{orgId}/busLive/{busKey}` dekho.
- **Expected result:** **Trip running** screen khulti hai, timer chalta hai, aur persistent foreground notification dikhta hai. GPS bus par `busLive/{busKey}` mein `status: "RUNNING"`, `lat`, `lng`, `tripId`, `serverTime` dikhta hai — **`statusCode` aur `statusNoteCode` nahi hone chahiye**.
- **Agar galat ho toh yeh bhejein:** Running screen ka screenshot, `busLive/{busKey}` fields ka screenshot (coordinates blur kar sakte ho), aur `Report a problem` text.

### Step 6: Boarding Mark aur Undo (Legacy Doc ID)
- **Action:** **Boarding & Drop** kholo. Ek student ko **Board** mark karo, phir **Drop** mark karo. Dusre student ko **Absent** mark karo, aur 2 minute ke andar **Undo** tap karo. Firebase Console mein `organisations/{orgId}/childBusStatus` dekho.
- **Expected result:** Counts turant update hote hain; Undo se dusra student wapas **Waiting** ho jaata hai. Firestore mein document ID **`{childKey}_{yyyyMMdd}`** honi chahiye (**koi `_M` ya `_E` suffix nahi**).
- **Agar galat ho toh yeh bhejein:** Boarding screen ka screenshot aur `childBusStatus` ke document IDs + field names ka screenshot.

### Step 7: Offline Mark aur Reconnect
- **Action:** Phone mein **Airplane mode ON** karo. **Boarding & Drop** mein 1 student ko **Board** mark karo. 10 second ruko, phir **Airplane mode OFF** karo (internet wapas aane do).
- **Expected result:** Offline par calm offline banner aur pending/queued sync status dikhta hai; mark gayab nahi hota. Online aate hi bina app restart kiye mark automatically Firestore mein sync ho jaata hai aur **All synced** dikhta hai.
- **Agar galat ho toh yeh bhejein:** Offline aur online (reconnect ke 30s baad) **Settings -> Link check** ke **Boarding & History** card ke screenshots + `Report a problem` text.

### Step 8: Trip End (Legacy 10-Key `ENDED` Doc)
- **Action:** **Trip running** screen par **End trip** tap karo. Agar kuch bacche Waiting/Boarded hain toh warning prompt dekho -> confirm karke end karo. Firebase Console mein `busLive/{busKey}` aur `busTrips/{busKey}_{tripId}` dekho.
- **Expected result:** Unmarked prompt dikhta hai (agar students bache hain). Confirm ke baad **Trip Summary** screen khulti hai. `busLive/{busKey}` mein `status: "ENDED"` aur sirf **10 legacy keys** honi chahiye — `lat`, `lng`, `accuracyM`, `speedKmh`, `headingDeg`, `nextStopOrder`, `atStop`, `statusCode`, `statusNoteCode` **bilkul nahi**. `busTrips/{busKey}_{tripId}` document counts aur `expireAtMs` ke saath ban jaata hai.
- **Agar galat ho toh yeh bhejein:** `busLive/{busKey}` ke sabhi keys ki list/screenshot, `busTrips` doc ka screenshot, aur `Report a problem` text.

### Step 9: Trip History (Online + Offline Cache)
- **Action:** **History** tab kholo -> abhi khatam hui trip dekho aur detail open karo. Phir **Airplane mode ON** karke **History** screen refresh karo (aur **Retry** button check karo). Airplane mode band karo.
- **Expected result:** Online par abhi ki trip sahi date/counts ke saath dikhti hai. Offline par purani cached list bani rehti hai aur upar **Offline banner + Retry** dikhta hai (blank crash nahi).
- **Agar galat ho toh yeh bhejein:** Online aur offline History screen ke screenshots + `Report a problem` text.

### Step 10: Resume After Force-Stop / Kill
- **Action:** Ek nayi trip start karo (uska `tripId` **Link check** ya `busLive` se note kar lo). Phone Settings -> Apps -> **School Transport** -> **Force stop** karo (ya phone restart karo). App dobara kholo.
  1. Pehli baar **Resume / जारी रखें** tap karo.
  2. Dobara **Force stop** karke reopen karo aur is baar **End now / खत्म करें** tap karo.
- **Expected result:** Reopen par interrupted-trip choice dikhti hai (bus/shift/time info ke saath). **Resume** par **wahi purana `tripId`** continue hota hai aur foreground service/timer wapas chalu ho jaata hai. **End now** par trip cleanly end hoti hai aur prompt dobara nahi aata.
- **Agar galat ho toh yeh bhejein:** Kill se pehle aur resume ke baad ka `tripId`, recovery dialog ka screenshot, aur phone brand/model (jaise Xiaomi/Vivo/Samsung/Realme).

### Step 11: Report a Problem (Privacy Check)
- **Action:** **Settings -> Report a problem** tap karo -> **Copy** (ya **Share**) dabao aur kisi private note mein paste karke dhyan se padho.
- **Expected result:** Sirf app version, Android API level, bus/trip counts, flags, aur masked short error codes hone chahiye. **Koi bhi email, phone number, full UID, GPS coordinates, ya raw student/doc ID nahi hona chahiye.**
- **Agar galat ho toh yeh bhejein:** Agar koi personal detail dikhe toh use mask karke sirf field name batao (raw personal data mat bhejna).

---

## Stage 2 — Flag ON (`bus_contract_v11_enabled = true`)

> **Prerequisite:** Stage 1 poora PASS hona chahiye **aur** Main repo ka **"Deploy Firebase rules-only"** workflow successfully green hona chahiye. **Rules deploy hone se pehle flag ON mat karna.**

### Step 12: Rules Verify aur Flag Flip
- **Action:** Main repo mein confirm karo **"Deploy Firebase rules-only"** green complete ho gaya hai. Phir Firebase Console -> **Engage -> Remote Config** mein **`bus_contract_v11_enabled = true`** set karke **Publish changes** dabao. Driver app (aur Helper phone) restart karo -> **Settings -> Link check** kholo.
- **Expected result:** Dono phones par **Flags & Protection** mein **`bus_contract_v11_enabled = true`** dikhna chahiye.
- **Agar galat ho toh yeh bhejein:** **Link check** ka screenshot, Remote Config publish time (IST), aur Main repo rules workflow run ka screenshot/status.

### Step 13: Same Child — Morning (`_M`) aur Evening (`_E`) Alag Records
- **Action:** **Boarding & Drop** mein **Morning** shift chuno aur 1 student (say Child A) ko **Board** mark karo. Phir **Evening** shift par switch karo -> check karo Child A abhi **Waiting** hai -> use **Board** mark karo. Firebase Console mein `organisations/{orgId}/childBusStatus` dekho.
- **Expected result:** Morning aur Evening ki list ek-dusre mein mix nahi hoti. Firestore mein Child A ke **do alag documents** hone chahiye:
  - **`{childKey}_{yyyyMMdd}_M`** (`shift: "MORNING"`)
  - **`{childKey}_{yyyyMMdd}_E`** (`shift: "EVENING"`)
- **Agar galat ho toh yeh bhejein:** Firestore mein `childBusStatus` ke dono doc IDs + `shift` field ka screenshot, aur Boarding screen ka screenshot.

### Step 14: Helper Co-Marking (Driver Ka Banaya Record)
- **Action:**
  1. Driver phone se trip **RUNNING** rakho aur Child A ko **Board** mark karo. Firebase Console mein `childBusStatus/{childKey}_{yyyyMMdd}_M` (ya `_E`) par original `driverUid`, `shift`, `tripId`, `childKey`, `busKey`, `date`, `orgId`, `schemaVersion`, `expireAt*` note/screenshot kar lo.
  2. Ab **Helper phone** (same ACTIVE bus par linked active `HELPER`) se **Boarding & Drop** kholo aur Child A ko **Drop** mark karo.
  3. Driver phone par bhi check karo.
- **Expected result:**
  - Helper bina `PERMISSION_DENIED` ke update kar sakta hai (trip driver ki chal rahi ho tab bhi).
  - Driver phone par neutral conflict/update notice dikhta hai (**bina kisi naam ya UID tail ke**, jaise `"updated by driver or helper"`).
  - Firestore doc mein **sirf 7 mutable keys** update hui hongi (`status`, `boardedAtMs`, `boardedStopOrder`, `droppedAtMs`, `droppedStopOrder`, `updatedAtMs`, `serverTime`). Original **`driverUid`, `shift`, `tripId`, `childKey`, `busKey`, `date`, `orgId`, `schemaVersion`, `expireAt*` bilkul unchanged** rehne chahiye.
- **Agar galat ho toh yeh bhejein:** Update se pehle aur baad ke Firestore doc ke screenshots (field-by-field), dono phones ka `Report a problem` text, aur conflict banner ka screenshot.

### Step 15: Live Status Selector (`DELAYED` / `BREAKDOWN` / `ARRIVED`) aur Manual Bus Check
- **Action:**
  1. GPS bus ki chalti trip par **Trip status** selector mein **`DELAYED`** + ek reason chip (`TRAFFIC` ya `OTHER`) tap karo. **Kam se kam 25–30 second** ruko (20s hard ping rate limit hai; status agle normal ping par jaata hai).
  2. `busLive/{busKey}` aur **Parent app** check karo.
  3. Phir **`BREAKDOWN`** (`TYRE`/`ENGINE`/`OTHER`), phir **`ARRIVED`**, aur wapas **`RUNNING`** test karo.
  4. *(Agar `plan_gating_enabled = true` aur Manual/FREE bus available hai)*: ek **Manual trip** bus par trip start karo aur check karo selector dikhta hai ya nahi.
- **Expected result:**
  - GPS bus par `busLive/{busKey}` mein `statusCode` aur valid `statusNoteCode` update hote hain (bina 20s rate limit tode).
  - `ARRIVED` ya `RUNNING` par wapas aane par `statusNoteCode` document se **delete** ho jaata hai.
  - **Parent app** mein status **tabhi** dikhega jab Parent app ka v1.1 flag bhi **ON** ho (flag OFF par Parent app purane jaisa bina crash ke chalna chahiye).
  - **Manual-mode bus par status selector bilkul nahi dikhna chahiye** aur koi `busLive` write nahi hona chahiye.
- **Agar galat ho toh yeh bhejein:** `busLive/{busKey}` screenshots (har status change ke 30s baad), Driver + Parent screens ke screenshots, aur Parent app ka v1.1 flag status.

### Step 16: `ENDED` Payload — 11 Keys, 8 Forbidden Keys Deleted
- **Action:** Step 15 wali GPS trip ko (ek `DELAYED` + `TRAFFIC` status select karke ping jaane ke baad) **End trip** karo. Firebase Console mein `organisations/{orgId}/busLive/{busKey}` aur Parent app check karo.
- **Expected result:**
  - `busLive/{busKey}` mein **exact 11 keys** (10 legacy keys + `statusCode: "ENDED"`) hone chahiye, `status: "ENDED"`.
  - Yeh **8 forbidden keys bilkul nahi** honi chahiye: `lat`, `lng`, `accuracyM`, `speedKmh`, `headingDeg`, `nextStopOrder`, `atStop`, `statusNoteCode`.
  - Parent app par live bus location band ho jaani chahiye.
- **Agar galat ho toh yeh bhejein:** **Turant Rollback Box follow karo** agar koi forbidden key bachi ho! `busLive/{busKey}` ke poore document ka screenshot aur `Report a problem` text bhejo.

---

## Stage 3 — Battery, Permissions & Edge Cases

Yeh tests verify karte hain ki real-world phone conditions mein app crash ya stuck na ho.

### Step 17: Location Permission Deny
- **Action:** App Settings se Location permission hatao (ya fresh install). GPS bus par **Start trip** -> consent -> system prompt par **Don't allow / Deny** tap karo. (Ek baar dobara deny karke "Don't ask again" bhi check karo.)
- **Expected result:** App crash nahi hota. Clear guidance milti hai ki GPS trip ke liye location zaroori hai, aur retry / phone Settings kholne ka rasta milta hai. Permission allow karte hi trip start ho jaati hai.
- **Agar galat ho toh yeh bhejein:** Screen ka screenshot, Android version, aur exact button jo tap kiya tha.

### Step 18: "Only While Using the App" + Screen Lock
- **Action:** Location permission **While using the app** par rakho. GPS trip start karo -> home button dabao / dusra app kholo -> screen **3–5 minute** ke liye lock karo (thoda chalte/gaadi mein).
- **Expected result:** Notification shade mein persistent **"Trip running — Stop"** notification bana rehta hai, aur `busLive/{busKey}` mein `serverTime` normal interval (`ping_near_seconds` / `ping_far_seconds`) par update hota rehta hai. Notification ke **Stop** button se trip turant band hoti hai.
- **Agar galat ho toh yeh bhejein:** Phone model/OEM, Android version, **Link check -> Trip Diagnostics** (pings sent count & last ping time), aur battery optimization setting.

### Step 19: Notification Permission Denied (Android 13+)
- **Action:** Android 13+ phone par Notifications **OFF** / **Deny** karo. Trip start karne ki koshish karo.
- **Expected result:** App crash nahi hota; clear message/prompt aata hai aur Notifications wapas ON karne par persistent trip notification dikhta hai.
- **Agar galat ho toh yeh bhejein:** Android version, screenshot, aur `Report a problem` text.

### Step 20: Battery Optimisation Tip
- **Action:** Fresh/first launch par Home ka one-time battery tip card (ya **Settings -> Battery optimization**) tap karo. Dismiss bhi check karo. Phir **Settings -> Link check** mein **Battery optimization** row dekho.
- **Expected result:** Seedha Android phone ki battery settings khulti hai (koi aggressive Play-restricted background-exemption popup nahi aata). Dismiss karne ke baad Home card dobara nahi aata. **Link check** mein current status sahi dikhta hai.
- **Agar galat ho toh yeh bhejein:** Phone OEM/Android version aur agar settings screen nahi khuli toh screenshot.

### Step 21: GPS / Phone Location Toggle OFF
- **Action:** Quick Settings se phone ka **Location (GPS) toggle OFF** karo — pehle trip start se pehle, aur phir ek chalti trip ke beech mein. Phir wapas **ON** karo.
- **Expected result:** App crash nahi hota; clear warning/waiting state dikhta hai. GPS wapas ON karte hi pings bina trip restart kiye continue ho jaate hain.
- **Agar galat ho toh yeh bhejein:** Warning screen ka screenshot aur GPS ON karne ke 2 minute baad **Link check** ka screenshot.

### Step 22: Airplane Mode During Trip + Offline End Trip
- **Action:** GPS trip start karo -> **Airplane mode ON** karo -> 2–3 minute ruko -> phir **offline rehte hue End trip** tap karo -> 15 second baad **Airplane mode OFF** karo.
- **Expected result:** Offline par **Waiting for network** / offline banner dikhta hai aur purane GPS pings ki queue nahi banti. Offline **End trip** local queue mein save hota hai. Internet wapas aate hi automatically `busLive/{busKey}` par `status: "ENDED"` (aur Stage 2 mein `statusCode: "ENDED"`, 11 keys) send ho jaata hai.
- **Agar galat ho toh yeh bhejein:** Reconnect ke 1 minute baad `busLive/{busKey}` ka screenshot aur `Report a problem` text.

### Step 23: Low Storage Sanity Check
- **Action:** Agar kam storage (< 200 MB free) wala test phone ho, toh app open karke Home, Boarding (1 mark), aur Trip History check karo. *(Agar aisa phone nahi hai toh note mein "Not tested — no low-storage device" likh do.)*
- **Expected result:** App crash nahi hota; agar local write fail ho toh calm error/masked short code dikhta hai (koi raw stack trace nahi).
- **Agar galat ho toh yeh bhejein:** Free storage MB, screen ka screenshot, aur `Report a problem` text.

---

## Final Sign-Off Table

| Stage | Tester Name | Date (IST) | Phone Model & Android | Result (PASS / FAIL) | Notes / Blocking Step |
|---|---|---|---|---|---|
| Stage 1 (Flag OFF, Steps 1–11) | | | | | |
| Stage 2 (Flag ON, Steps 12–16) | | | | | |
| Stage 3 (Battery & Permissions, Steps 17–23) | | | | | |

### Support Report Message Template (Fail Hone Par Copy Karein)
```text
Stage & Step #:
Phone / Android:
App version (Settings -> Link check):
bus_contract_v11_enabled (true/false):
Kya kiya:
Kya hua (expected vs actual):
Screenshots attached (no passwords/raw tokens/phone numbers):
Report a problem text:
```
