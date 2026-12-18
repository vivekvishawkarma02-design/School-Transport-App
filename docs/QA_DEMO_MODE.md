# Demo Mode Guide — Kya Dikhata Hai vs Kya Test NAHI Karta (Hinglish)

Jab Firebase Remote Config mein **`use_firestore_data_source = false`** hota hai (ya sign-in screen par **Preview Demo Bus** chuna jaata hai), toh **School Transport** (`com.vivek.schooltransport`) built-in **Demo Mode** mein chalta hai.

> **Sabse Zaroori Baat:** **Demo Mode PASS = Real Release PASS NAHI hai.** Demo Mode sirf screen layout, Hindi/English wording, aur basic offline-local flows dikhane ke liye hai. Real driver ya bus par jaane se pehle **`docs/QA_REAL_BUS_TEST.md`** ke teeno stages zaroor pass karo.

---

## Demo Mode Kaise Pehchanein

- Screen ke upar **"Demo data"** badge dikhta hai.
- **Settings -> Link check** mein data source `DEMO` aur `use_firestore_data_source = false` dikhta hai.
- Demo Mode mein kiya gaya koi bhi badlaav **sirf usi phone ke local/in-memory state** mein rehta hai — kisi real school, parent, ya Firebase database ko kuch nahi jaata.

---

## Built-In Demo Codes aur Sample Buses

| Item | Demo Value | Kahan Use Hota Hai |
|---|---|---|
| School code | `DEMO01` | **Join Your School** (Request Join aur Invite Code tabs) |
| Invite code | `DEMOINV1` | **Join Your School -> Invite Code** tab (instant demo approval) |
| Bus link token | `demo_school_01~DEMO2345` | **Add Bus** screen |
| Approval delay (Request Join) | ~5 seconds | **School Approval** screen par 5s baad **Check again** tap karne par auto-approve |

### 4 Built-In Sample Buses
1. **`Bus 07 · Sunrise Express`** — `PAID` sample (**Live GPS** mode chip, zero ads, simulated movement).
2. **`Bus 08 · Horizon Shuttle`** — `FREE` sample (**Manual trip** mode chip, demo ad slot aur optional rewarded-ad start gate jab plan gating simulation ON ho).
3. **`Bus 09 · Valley Cruiser`** — `OVER_LIMIT` sample (**Manual trip** mode chip + school-plan notice).
4. **`Bus 10 · Meadow Van`** — `PAID` expired sample (**Manual trip** mode chip + expiry notice).

### Settings Mein Demo-Only Simulation Switches
*(Sirf Demo Mode mein dikhte hain; real Firestore mode mein nahi.)*
1. **Simulate membership removed (Demo)** — access pause banner, trip pause, aur **Check again** restore flow dekhne ke liye.
2. **Simulate plan gating (Demo)** — Live GPS vs Manual trip modes, Buses 07–10 ka farq, aur demo ads preview karne ke liye.
3. **Simulate rewarded ad failure (Demo)** — 3 failures ke baad fail-open behaviour dekhne ke liye (taaki driver kabhi stuck na ho).

---

## Comparison: Demo Mode Kya Dikhata Hai vs Kya Test NAHI Karta

| Area | Demo Mode Mein Dikhta Hai (UI Preview) | Real-Bus Test Chahiye (`QA_REAL_BUS_TEST.md`) |
|---|---|---|
| **Screens, Hindi/English & Font Size** | Haan — saari screens, empty/error states, dark/light theme, Hindi toggle, aur large text layout check kar sakte ho. | Phir bhi real driver data (lambe naam, stops) ke saath ek baar dekhna chahiye. |
| **Google Sign-In & SHA-1/SHA-256** | **NAHI** — demo preview bina Firebase Auth / Play App Signing ke khulta hai. | Real Google account + signed build + registered SHA-1/SHA-256 zaroori. |
| **Firestore Reads / Writes** | **NAHI** — named database (`ai-studio-android-cpirepor-...`) ko ek bhi call nahi jaati. | Stage 1 & 2 mein live Firestore Console verification zaroori. |
| **Firestore Security Rules (`firestore.rules`)** | **NAHI** — rules bilkul check nahi hoti; demo mein approval 5s mein fake ho jaata hai. | Main repo se rules deploy karke Stage 1 & 2 pass karna zaroori. |
| **Bus Contract v1.1 (`_M`/`_E`, 7-key update, 11-key `ENDED`)** | **NAHI** — live `childBusStatus` doc IDs, immutable fields, aur `FieldValue.delete()` cleanup Firestore par verify nahi hote. | Stage 2 (Steps 12–16) mein Firestore Console par zaroor verify karo. |
| **Cross-Device Sync (Driver + Helper + Parent)** | **NAHI** — sirf ek phone par local data dikhta hai. | Stage 2 Step 14 (2 phones) aur Steps 15–16 (Parent app) zaroori. |
| **Real GPS, Screen Lock & OEM Battery Kill** | **NAHI** — location movement simulated hai; real GPS lock, drift, aur OEM background kill test nahi hota. | Stage 3 (Steps 17–22) mein bahar/gaadi mein lock screen ke saath test karo. |
| **Real Offline Queue -> Server Flush** | **NAHI** — sirf local UI indicator dikhta hai; actual network reconnect flush server par test nahi hota. | Stage 1 Step 7, Step 9, aur Stage 3 Step 22 zaroori. |
| **Real Remote Config Fetch & Rollback** | **NAHI** — `use_firestore_data_source = false` hai toh live flag flip impact nahi dikhta. | Stage 1 Step 1 aur Stage 2 Step 12 zaroori. |
| **Real AdMob Ads & App Check (Play Integrity)** | **NAHI** — sirf placeholder demo ad UI dikhta hai; real AdMob IDs aur App Check attestations test nahi hote. | Production AdMob IDs / App Check enable karne par signed build se test karo. |
| **Firestore 8-Day TTL Cleanup** | **NAHI** — demo mein koi server document nahi banta. | Google Cloud Console TTL policy + `write_expire_at_timestamp` check zaroori. |

---

## Demo Mode Kab Use Karein

- Naya school owner ya driver ko **pehli baar app samjhane** ke liye (bina kisi real bacche ka data dikhaye).
- UI updates ke baad **Hindi/English labels, buttons, empty/error states, aur boarding flow** jaldi dekhne ke liye.
- Play Store screenshots ya basic demo walkthrough ke liye.

**Har real release ya Remote Config flag flip se pehle:** `use_firestore_data_source = true` karke **`docs/QA_REAL_BUS_TEST.md`** follow karo.
