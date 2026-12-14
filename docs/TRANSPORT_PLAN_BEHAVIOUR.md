# Vehicle Plan Behaviour & Ad Gating (Task T7)

This document specifies how **School Transport** (`com.vivek.schooltransport`) reads per-vehicle plan metadata from `organisations/{orgId}/busSummaries/{busKey}` and applies GPS vs. manual stop ticking and AdMob/UMP ads strictly on-device behind Remote Config **`plan_gating_enabled`** (default **`false`**).

---

## 1. Master Feature Flag
- **`plan_gating_enabled`** (Boolean, default **`false`**; malformed/unknown values safely clamp to `false`).
- When `false`: the app behaves identically to T1–T6 (live GPS for every bus, existing `PingPolicy` intervals, zero AdMob SDK initialization, zero ad UI).
- In Demo Mode (`use_firestore_data_source = false`), testers can toggle **Simulate plan gating (Demo)** in **Settings** to preview all four vehicle tiers (`PAID`, `FREE`, `OVER_LIMIT`, expired `PAID`) and Demo ad slots.

---

## 2. Per-Vehicle Rules (`VehiclePlanResolver`)
| Plan Tier | Live GPS | Ping Interval | Trip Mode | Ads | Required Copy |
|---|---|---|---|---|---|
| **`PAID`** *(active or inside grace)* | Yes | **120 seconds (2 min)** near & far (existing accuracy, speed-jump, stationary, and write budget rules apply) | `GPS` | **None (0 SDK init, 0 requests)** | `"GPS"` badge |
| **`FREE`** *(or missing `planTier`, expired `PAID`, or >10m clock rollback)* | **No** (`LocationSource` & Foreground Service never started; zero `busLive` reads/writes; zero location permission prompt) | N/A | `MANUAL` (`Reached [stop]`, 2-min Undo) | Shown (subject to `ads_enabled_transport` & UMP consent) | `"Manual stops"` badge + static `"To remove ads or enable GPS, talk to your school."` |
| **`OVER_LIMIT`** | **No** | N/A | `MANUAL` | Shown (subject to `ads_enabled_transport` & UMP consent) | `"Not in plan"` badge + `"This vehicle is not covered by your school's plan. Ask your school office."` + static `"To remove ads or enable GPS, talk to your school."` |

- **No prices, no links, no purchase UI:** The driver app is strictly B2B companion software; schools manage subscriptions only in the main app.
- **Mid-Trip Lock:** Mode (`GPS` vs `MANUAL`) is locked when a trip starts and never switches mid-trip even if a summary updates or the device comes back online.

---

## 3. Plan Expiry & Clock Tamper Protection
1. **Grace Consistency Guard:** On read, `effectiveGraceUntilMs = max(planValidUntilMs, planGraceUntilMs)`.
2. **Expiry:** While `evalNowMs <= effectiveGraceUntilMs`, a `PAID` vehicle remains `PAID` (`PAID_ACTIVE` before `validUntil`, `PAID_IN_GRACE` during grace). Once expired, `VehiclePlanResolver` marks `reason = PLAN_EXPIRED`, shows `"Plan expired"` (`"Your school's plan has expired."`), and switches to `FREE`.
3. **Monotonic Trusted Clock (`TrustedClockStore.kt`):**
   - Stores the monotonic floor `lastTrustedServerMs` in DataStore updated from `serverTime` / `publishedAtMs` / fresh non-cache Firestore snapshot timestamps.
   - If the device wall clock moves backwards by **`> 10 minutes`** (`600_000 ms`) relative to `lastTrustedServerMs`, a `PAID` plan downgrades to `FREE` (`CLOCK_TAMPER_SUSPECTED`) until a fresh non-cache server read confirms time and resets verification.

---

## 4. Ad Formats, Protected Surfaces & Fail-Open (`com.example.ads`)
- **Child-Safe Ads:** `RequestConfiguration` sets `TAG_FOR_CHILD_DIRECTED_TREATMENT_FALSE` and `MAX_AD_CONTENT_RATING_G`.
- **UMP Consent (`ConsentManager.kt`):** Initialized ONLY when `plan_gating_enabled = true`, `ads_enabled_transport = true`, and selected vehicle is non-PAID. Exposed in **Settings -> Ad privacy options** whenever required.
- **Protected Zero-Ad Surfaces:** Ads NEVER render or trigger on Auth, Org Join, Waiting Approval, Add Bus, Trip Consent, Running Trip, Boarding (during active trip), Account Deletion dialog, or whenever `isTripRunning == true`.
- **Formats & Remote Config Caps:**
  - **Banner** (`transport_banner_refresh_sec`, default `60s`, clamped `30..300s`): Anchored `56.dp` slot on safe idle screens only.
  - **App Open** (`transport_startup_interval_min`, default `30 min`, clamped `10..240`): Preloaded & shown on foreground return only when safe & capped.
  - **Post-Summary Interstitial** (`transport_interstitial_min_gap_min`, default `5 min`, clamped `1..60`): Shown when tapping **Done** on `EndOfTripSummaryScreen` if eligible.
  - **Rewarded Pre-Trip Gate** (`free_trip_ad_credits_required`, default `4`, clamped `0..6`; `rewarded_gate_fail_open`, default `true`): Credits saved in tamper-tolerant DataStore (`transport_rewarded_credits` with per-device 16-byte salt + SHA-256 checksum + 60-minute TTL).
  - **Mandatory Fail-Open:** After **3 consecutive load/show failures**, **60 seconds elapsed** since first failure, missing release Ad Unit secret, or blocked UMP consent, the trip gate immediately lets the driver start with `"Ad not available — you can start the trip now."`.
