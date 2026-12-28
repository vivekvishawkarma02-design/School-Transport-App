# School Transport — Remote Config Flag Registry

All Firebase Remote Config flags read by **School Transport** (`com.vivek.schooltransport`) are centralized in `app/src/main/java/com/example/data/AppConfigManager.kt`.

- **Fetch interval:** `3600s` (1 hour) in release builds, `60s` in debug builds, with an `8_000 ms` `fetchAndActivate` timeout (`AppConfigManager.kt:264-297`).
- **Cached values on startup:** Immediately after `setDefaultsAsync`, `applyRemoteConfigValues(rc, FETCHING)` applies any previously fetched SDK-persisted values before the network fetch completes (`AppConfigManager.kt:293`).
- **Privacy & URL defaults:** URL/contact flags (`privacy_policy_url`, `terms_url`, `location_notice_url`, `support_email`) intentionally default to empty (`""`) in code/repo so no private email or domain is hardcoded in the public repository; configure them via Firebase Remote Config or build-time Secrets.

---

## 1. Registered Remote Config Keys (`AppConfigManager.kt`)

| Key | Type | Default (In-App) | Code Reader | Controls & Constraints |
|---|---|---|---|---|
| `use_firestore_data_source` | `Boolean` | `BuildConfig.USE_FIRESTORE_DATA_SOURCE` (`release = true`, `debug = false`) | `AppConfigManager.kt:324-350,493` & `DataSourcePolicy.kt:41-58` | Master data-source switch & kill-switch between real Firestore (`UseFirestore`) and Demo (`UseDemo`). See Section 2 below. |
| `app_check_enabled` | `Boolean` | `false` | `AppConfigManager.kt:351,417-421,494` | Installs Firebase App Check (`PlayIntegrity` in release, `Debug` in debug) when `true`. Keep `false` until all 3 apps (Main, Parent, Transport) support Play Integrity. |
| `privacy_policy_url` | `String` | `""` (`BuildConfig.PRIVACY_POLICY_URL`) | `AppConfigManager.kt:352,495` | HTTPS Privacy Policy link shown in `Settings -> Legal & About` and `AuthScreen`. Blank falls back cleanly to in-app summary / disabled external link. |
| `terms_url` | `String` | `""` (`BuildConfig.TERMS_URL`) | `AppConfigManager.kt:353,496` | HTTPS Terms link shown in `Settings -> Legal & About`. Blank hides external link fallback safely. |
| `support_email` | `String` | `""` (`BuildConfig.SUPPORT_EMAIL`) | `AppConfigManager.kt:354,497` | Support contact address used by Help/About support actions; empty default prevents leaking private addresses in the public repo. |
| `location_notice_url` | `String` | `""` (`BuildConfig.LOCATION_NOTICE_URL`) | `AppConfigManager.kt:355,498` | Optional external HTTPS location disclosure URL linked from `TripConsentScreen` / `Settings`. |
| `ping_near_seconds` | `Long` | `60` | `AppConfigManager.kt:356,499` | Live GPS ping interval (seconds) when bus is within `near_radius_m` of an active stop. Clamped `20..300`; hard minimum 20s in `PingPolicy`. |
| `ping_far_seconds` | `Long` | `120` | `AppConfigManager.kt:357,500` | Live GPS ping interval (seconds) when bus is outside `near_radius_m` (or has no stop coords). Clamped `60..600`. |
| `near_radius_m` | `Long` | `1000` | `AppConfigManager.kt:358,501` | Proximity radius in meters deciding `ping_near_seconds` vs `ping_far_seconds`. Clamped `200..3000`. |
| `trip_max_minutes` | `Long` | `240` | `AppConfigManager.kt:359,502` | Maximum active trip duration cap before auto-end safety guard triggers. Clamped `30..720` (default 4 hours). |
| `join_requested_role` | `String` | `"OTHER"` | `AppConfigManager.kt:360-362,503` & `OrgJoinPayloadBuilder` | Role written to `joinRequests/{uid}.requestedRole` when `join_role_mode = "single"`. Allowed: `"OTHER"`, `"DRIVER"`, `"HELPER"` (unknown falls back to `"OTHER"`). |
| `join_role_mode` | `String` | `"single"` | `AppConfigManager.kt:363-369,504` & `OrgJoinPayloadBuilder` | `"single"` uses `join_requested_role`; `"by_choice"` maps driver UI choice (`DRIVER`/`HELPER`/`OTHER`). |
| `write_expire_at_timestamp` | `Boolean` | `false` | `AppConfigManager.kt:370-375,505` | When `true`, writes Firestore TTL `expireAt` timestamp fields on eligible documents. Keep `false` until Firestore TTL policy is enabled on Main project. |
| `plan_gating_enabled` | `Boolean` | `false` | `AppConfigManager.kt:376-380,506` | Master feature flag for PAID vs FREE vehicle plan gating (`120s` fixed pings on PAID; banner/startup/rewarded ads on FREE when AdMob IDs exist). |
| `ads_enabled_transport` | `Boolean` | `true` | `AppConfigManager.kt:381-385,507` | Sub-switch controlling transport ads **only while `plan_gating_enabled = true`**. Has zero effect when `plan_gating_enabled = false`. |
| `transport_banner_refresh_sec` | `Long` | `60` | `AppConfigManager.kt:386-390,508` | Banner ad refresh interval (seconds) when ads are active. Clamped `30..300`. |
| `transport_startup_interval_min` | `Long` | `30` | `AppConfigManager.kt:391-395,509` | Minimum minutes between app-open / startup ads when ads are active. Clamped `10..240`. |
| `transport_interstitial_min_gap_min` | `Long` | `5` | `AppConfigManager.kt:396-400,510` | Minimum minutes between interstitial ads (post end-of-trip) when ads are active. Clamped `1..60`. |
| `free_trip_ad_credits_required` | `Long` | `4` | `AppConfigManager.kt:401-405,511` | Number of rewarded ad credits for FREE-plan unlock when `plan_gating_enabled = true`. Clamped `0..6`. |
| `rewarded_gate_fail_open` | `Boolean` | `true` | `AppConfigManager.kt:406-410,512` | If rewarded ad fails to load/fill (`true`), lets driver start trip without blocking operations. |
| `bus_contract_v11_enabled` | `Boolean` | `false` | `AppConfigManager.kt:411-415,513` | Enables Bus Contract v1.1 (`_M`/`_E` shift-isolated boarding docs, `ENDED` status codes, live status buttons `Normal`/`Delayed`/`Breakdown`/`Arrived`; default `false` in T-A until Main rules & Stage 1 QA are verified). |

> **External note (Parent app):** `bus_live_enabled_parent` is **not** read by School Transport; it lives in the Parent app and only affects Stage 2 QA when testing the Parent live map alongside `bus_contract_v11_enabled`.

---

## 2. `use_firestore_data_source` Kill-Switch & Offline Behavior

Implemented in `DataSourcePolicy.resolve` (`DataSourcePolicy.kt:41-58`) and `AppConfigManager.applyRemoteConfigValues` (`AppConfigManager.kt:324-350`):

1. **Firebase missing (`!isFirebaseConfigured`, e.g., release built without `google-services.json`):**
   - Release (`BuildConfig.USE_FIRESTORE_DATA_SOURCE == true`) resolves to `DataSourceDecision.SetupIncomplete` (`isSetupIncomplete = true`). The app neither crashes nor silently falls back to demo data.
   - Debug (`BuildConfig.USE_FIRESTORE_DATA_SOURCE == false`) resolves to `DataSourceDecision.UseDemo`.
2. **Offline / timeout (`8_000 ms`) / `FETCH_FAILED` / startup `DEFAULT_ONLY`:**
   - Before network fetch completes (`FETCHING`) and after failure/timeout (`FETCH_FAILED`), `AppConfigManager` checks `rc.getValue("use_firestore_data_source").source`.
   - **Persisted remote value honored (`VALUE_SOURCE_REMOTE`):** If Firebase Remote Config SDK previously fetched and activated a remote value (persisted locally across restarts), `DataSourcePolicy.resolve` honors it offline (`true` -> `UseFirestore`, `false` -> `UseDemo`).
   - **No remote value yet (`DEFAULT`, `STATIC`, `NONE`):** Falls back safely to `BuildConfig.USE_FIRESTORE_DATA_SOURCE` (`release = true`, `debug = false`).
3. **Emergency Kill-Switch:**
   - Publishing `use_firestore_data_source = false` in Firebase Console immediately routes all newly launched/fetched sessions to `DataSourceDecision.UseDemo` without an app update.

---

## 3. Safe Rollout Order

1. **Baseline (Stage 1 QA & Initial Production):** Keep `bus_contract_v11_enabled = false` (matches in-app default as of T-A), `plan_gating_enabled = false`, `write_expire_at_timestamp = false`, `app_check_enabled = false`, and `use_firestore_data_source = true`.
2. **Bus Contract v1.1 (`bus_contract_v11_enabled`):** Enable only after Stage 1 passes completely (`docs/QA_REAL_BUS_TEST.md`) and Main Firebase rules (`_M`/`_E` boarding paths and live status fields) are deployed.
3. **Firestore TTL (`write_expire_at_timestamp`):** Enable only after Main Firebase project TTL rules/policies are active on `expireAt`.
4. **Plan Gating & Ads (`plan_gating_enabled`):** Configure all 5 `ADMOB_*_TRANSPORT` ad unit secrets in CI/release builds, verify `app-ads.txt` and UMP consent, then turn on `plan_gating_enabled = true` (use `ads_enabled_transport = false` for fast ad-only rollback).
5. **App Check Enforcement (`app_check_enabled`):** Enable client telemetry (`app_check_enabled = true`) across **Main, Parent, and Transport** Play Store builds first and confirm valid tokens before turning on Firebase Console Firestore/Auth App Check **enforcement**.
