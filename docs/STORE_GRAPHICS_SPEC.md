# Google Play Store Graphics Spec — School Transport (`com.vivek.schooltransport`)

Yeh document Google Play Console par upload hone wale sabhi visual assets ka exact spec deta hai. Saare assets **universal** honge — kisi ek school ka naam, logo, ya brand colour hard-code nahi karna hai.

---

## 1. Exact Play Console Asset Requirements

| Asset | Required? | Format | Exact Dimensions / Ratio | Size Limit | Notes |
|---|---|---|---|---|---|
| **App icon** | Yes | 32-bit PNG (with alpha supported) | **512 × 512 px** | **<= 1024 KB** | Flat full-bleed square export karo (`#4E7194` background + centered `ic_bus_glyph`); Play Console rounded mask aur shadow khud lagata hai. Koi drop-shadow ya text mat jodo. |
| **Feature graphic** | Yes | JPG or 24-bit PNG (no alpha) | **1024 × 500 px** | <= 15 MB | Flat tonal background (`#4E7194` ya `#F4F6FB`), no gradients, universal school-bus glyph + clean app title. Kinaron se kam se kam 64 px safe margin rakho taaki crop na ho. |
| **Phone screenshots** | Yes | JPG or 24-bit PNG (no alpha) | **Min 2, max 8**; **16:9 or 9:16**; each side **320–3840 px** (recommended **1080 × 1920 px**, portrait 9:16) | <= 8 MB each | Kam se kam 2 zaroori hain; neeche 6 recommended captures diye hain. Hindi aur English alag store-listing locales mein upload kar sakte ho. |
| **7-inch tablet screenshots** | Optional | JPG or 24-bit PNG (no alpha) | Max 8; **16:9 or 9:16**; each side **320–3840 px** (e.g., 1200 × 2133 px or 1920 × 1080 px) | <= 8 MB each | Sirf tab upload karo jab tablet listing optimize karni ho (Home + Boarding enough). |
| **10-inch tablet screenshots** | Optional | JPG or 24-bit PNG (no alpha) | Max 8; **16:9 or 9:16**; each side **1080–7680 px** (e.g., 1600 × 2844 px or 2560 × 1440 px) | <= 8 MB each | Same two screens (`Home` aur `Boarding & Drop`) wide layout mein capture karo. |

---

## 2. Recommended Phone Screenshots (6 Captures)

> **Caption rule:** Har Hindi aur English caption **<= 7 words** ka hai, single-language (ek image par kabhi Hindi/English mix mat karna), aur universal.

| # | Screen to Capture | Demo-Mode Data to Use | English Caption (<= 7 words) | Hindi Caption (<= 7 words) | Do NOT Show |
|---|---|---|---|---|---|
| **1** | **Home (`HomeScreen`)** | `use_firestore_data_source = false`, select **`Bus 07 · Sunrise Express`** (Morning route, stops visible, Live GPS trip mode chip) | `Your daily route at a glance` *(6 words)* | `आज का पूरा रूट एक नज़र में` *(7 words)* | Real school name, real driver name/email, real bus registration, plan/subscription badge, personal notifications |
| **2** | **Start Trip / Consent (`TripConsentFlowScreen`)** | Tap **Start trip** on **`Bus 07 · Sunrise Express`** (Morning) showing the clear "Before Starting Trip" location disclosure | `Clear location notice before every trip` *(6 words)* | `हर ट्रिप से पहले स्पष्ट लोकेशन जानकारी` *(7 words)* | Real school URLs, live GPS coordinates, real link tokens, email addresses |
| **3** | **Running Trip (`RunningTripScreen`)** | Active demo trip on **`Bus 07 · Sunrise Express`** (elapsed timer, next stop, **End trip** button visible) | `Share live location only during trips` *(6 words)* | `लाइव लोकेशन केवल चलती ट्रिप में` *(6 words)* | Real street addresses, exact private coordinates, real child names, personal phone status-bar alerts |
| **4** | **Boarding & Drop (`BoardingScreen`)** | **`Bus 07 · Sunrise Express`** (Morning): 1–2 demo students marked **Boarded**, 1 **Waiting**, counters visible at top | `One-tap student boarding and drop` *(5 words)* | `एक टैप में बोर्डिंग और ड्रॉप` *(6 words)* | Real child names, real student photos, real parent phone numbers, UID tails, live org IDs |
| **5** | **All Students (`AllStudentsScreen`)** | **`Bus 07 · Sunrise Express`** (demo roster visible with search bar) | `Find every stop student in seconds` *(6 words)* | `हर स्टॉप के छात्र तुरंत खोजें` *(6 words)* | Real child names, roll numbers from real schools, parent phone numbers, home addresses |
| **6** | **Trip History (`TripHistoryScreen`)** | End 1 demo trip first so the completed **`Bus 07 · Sunrise Express`** summary card appears in History | `Review the last seven days easily` *(6 words)* | `पिछले सात दिनों का इतिहास देखें` *(6 words)* | Real school names, real driver UIDs, real trip IDs/dates from production |

*(Optional 7"/10" tablet captures: #1 **Home** and #4 **Boarding & Drop** using the exact same Demo-Mode data, captions, and "Do NOT show" exclusions above.)*

---

## 3. Phone Par Screenshot Kaise Lein (Hinglish Guide)

1. **Demo Mode pakka karo:** App kholne par top par **"Demo data"** badge dikhna chahiye (Sign-in screen par **Preview Demo Bus** tap karo; `use_firestore_data_source = false` rakho). Real Firestore account se kabhi store screenshot mat lena.
2. **Screen protection OFF rakho:** **Settings -> Screen protection** ko temporarily **OFF** rakho, warna `FLAG_SECURE` screenshot ko black/block kar dega.
3. **Bhasa (Language) set karo:**
   - English listing ke liye: **Settings -> Language -> English** chuno aur saare 6 screenshots lo.
   - Hindi listing ke liye: **Settings -> Language -> हिन्दी** chuno aur wahi 6 screenshots dobara lo.
4. **Status bar saaf rakho:** Airplane mode ya Do Not Disturb ON karo taaki koi WhatsApp/SMS/call notification ya personal email upar na aaye. Battery > 80% rakho aur time clean ho (optional: Android **Developer options -> System UI Demo Mode** use karo).
5. **Screenshot capture karo:** Har screen par table ke hisaab se Demo data setup karo (`DEMO01` / `DEMOINV1` / `demo_school_01~DEMO2345` agar join flow dikhana ho; warna `Bus 07 · Sunrise Express`). **Power + Volume Down** dabao.
6. **9:16 ratio aur framing check karo:** Agar phone tall screen (20:9) ka hai, toh Canva / Figma / GIMP mein ek **1080 × 1920 px** canvas banao, flat tonal background (`#F4F6FB` ya `#4E7194`, bina gradient) par screenshot center karo, aur upar table wala single-language caption (<= 7 words) likho.
7. **Upload se pehle final privacy check:** Har image zoom karke dekho — koi real bacche ka naam, real phone number, real school naam, email, UID, ya GPS coordinate nahi hona chahiye.

---

## 4. `ic_bus_glyph.xml` Se `512 × 512` PNG Icon Kaise Banayein

> **Note:** Is task mein koi raster PNG generate nahi kiya gaya hai. Neeche diye kisi bhi ek free tool se owner `app/src/main/res/drawable/ic_bus_glyph.xml` + `#4E7194` (`ic_icon_background`) se exact `512 × 512` 32-bit PNG export kar sakta hai:

### Option A — Android Studio (Sabse Aasaan)
1. Project Android Studio mein kholo.
2. `app/src/main/res` par right-click karo -> **New -> Image Asset**.
3. **Icon Type:** `Launcher Icons (Adaptive and Legacy)`.
4. **Foreground Layer:** Asset Type `Image`, Path `app/src/main/res/drawable/ic_bus_glyph.xml`, Scaling Trim `No`, Resize `100%` (kyunki safe zone `21..87` vector mein already baked hai).
5. **Background Layer:** Asset Type `Color`, value `#4E7194`.
6. **Next -> Finish** dabao — Android Studio **`app/src/main/ic_launcher-playstore.png`** (exact `512 × 512` 32-bit PNG) generate kar dega. *(Note: agar repo ke legacy `mipmap-*` PNGs update nahi karne hain toh sirf `ic_launcher-playstore.png` copy karke alag rakho aur baaki mipmap changes discard/revert kar do.)*

### Option B — Figma / Inkscape (Vector se Direct Export)
1. `app/src/main/res/drawable/ic_bus_glyph.xml` ko online/CLI **VectorDrawable-to-SVG** converter (jaise `vd-tool` ya `shapeshifter.design`) se `108 × 108` SVG mein convert karo (colours `app/src/main/res/values/colors.xml` se replace karo: body `#F8CD4B`, window `#16202C`, detail `#111720`, headlight `#FFFDF2`).
2. `108 × 108` SVG ke peeche ek full solid rectangle `<rect width="108" height="108" fill="#4E7194"/>` jodo.
3. **Inkscape CLI** se export karo:
   ```bash
   inkscape icon-512.svg --export-type=png --export-filename=playstore-icon-512.png --export-width=512 --export-height=512
   ```
   *(Ya Figma mein `512 × 512` frame `#4E7194` banakar SVG paste karo aur PNG `1x` export karo.)*
4. Verify karo: exact `512 × 512 px`, 32-bit PNG, file size `<= 1024 KB` (flat vector se aam taur par ~10–30 KB banta hai), aur square corners (Play Console khud round karega).
