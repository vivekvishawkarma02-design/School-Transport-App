# Security Audit & Play Release Readiness (Task T8)

## Scope & Contract Preservation
- **No Firestore rules changes:** `firestore.rules` is owned by the main School Report Card app and was not modified. Bus Contract v1.1 adoption (Task T9) is gated behind Remote Config `bus_contract_v11_enabled` (default `false`); with `false`, legacy document IDs and field shapes remain byte-identical.
- **No new Gradle dependencies or manifest permissions:** Uses existing Crashlytics, Material 3, Compose, Credential Manager, Biometric, Play Services Location, and AdMob/UMP dependencies. The 8 allowlisted permissions in `AndroidManifest.xml` are unchanged.
- **Plan & ads logic unchanged:** `VehiclePlan`, `TransportAdsPolicy`, `PlanAndAdsCoordinator`, and `TrustedClockStore` were reviewed and left untouched (read-only plan facts, no pricing/payment UI, no ads on `PAID` buses or during active trips).

## 1. `childBusStatus` Document-ID Centralization & Contract v1.1 (Task T9)
- **Single-source builder & selector:** `BoardingStateMachine` owns both legacy (`docId` / `docIdFromIsoDate` -> `{childKey}_{yyyyMMdd}`) and v1.1 shift-aware (`docIdForShift` -> `{childKey}_{yyyyMMdd}_M` or `_E`) builders behind `resolveDocId` / `resolveDocIdFromIsoDate`. `shift` is normalized and derived from the doc-id suffix whenever present so shift/ID mismatches cannot be constructed.
- **Queue preservation & shift scoping:** Pending offline operations keep their stored `op.docId` verbatim across Remote Config flag flips, and undo cancellation matches the stored ID via `matchesDocId` (exact match when populated). Server/cache reads filter by active shift when v1.1 is enabled, with suffixed `_M`/`_E` documents winning over unsuffixed legacy documents.
- **Helper co-marking & privacy:** Under v1.1, any active linked driver or helper may mark/undo while another driver runs the trip (`isBlockedByOtherDriver = false`). Updates write **only** the 7 mutable keys (`status`, `boardedAtMs`, `boardedStopOrder`, `droppedAtMs`, `droppedStopOrder`, `updatedAtMs`, `serverTime`). Conflict notices render a neutral role label (*driver or helper* / *ड्राइवर या हेल्पर*) with **no name and no UID tail**. `PERMISSION_DENIED` / `NO_ACTIVE_DRIVER_MEMBERSHIP` pauses queued operations on the same bus (`nextRetryAtMs = Long.MAX_VALUE`) with a friendly error card and no automatic retry loop.
- **Verified by:** `SecurityAndReliabilityTest`, `BusContractV11Test` (including E7 source scan ensuring no duplicate inline `{childKey}_{date}` builder outside `BoardingStateMachine`), and `BusContractV11UiTest`.

## 2. Trip Reliability Findings & Fixes
- **Process death / reboot during an active trip:** Previously, `TripRecoveryCard` only offered **End now**. Added `TripStateMachine.resumeInterruptedTrip(...)`, `PingPolicy.restoreResumedState(...)`, and `TransportViewModel.resumeInterruptedTrip(...)` (without growing `TransportViewModel.kt`). `TripRecoveryCard` now displays bus/shift/start-time/mode details with **Resume trip** (primary) and **End now** (destructive).
  - **Expired trips:** If `(nowMs - startedAtMs).coerceAtLeast(0L) >= clampedTripMaxMinutes * 60_000L`, resume cleanly auto-ends via the shared `recoverEndLocked` path and triggers the auto-ended notice (never re-enters `lifecycleMutex`).
  - **Mode lock & ping continuity:** Preserves `persisted.tripMode` (`GPS` vs `MANUAL`). For `GPS`, restores `pingsSent` and `lastPingAtMs` so the 20-second hard rate-limit floor is preserved, attaches `repository.markExternalTripSession(tripId)`, restores `RUNNING` (never sends a second `setStartDoc` when pings already went out) or `ACQUIRING_FIRST_FIX` (when killed before first fix), and never re-consumes rewarded ad credits.
  - **Permission / GPS check on resume:** `canResumeTripImmediately` resumes immediately in Demo/Manual mode or when `ACCESS_FINE_LOCATION` + device GPS are ready; otherwise routes through `TripConsentFlowScreen` with `resume=true`.
- **Clock skew / rollback:** Clamped elapsed trip duration with `.coerceAtLeast(0L)` in `startAutoEndWatchdog` and `resumeInterruptedTrip`.
- **GPS stream errors & permission revocation:**
  - `PlayServicesLocationSource` now guards `removeLocationUpdates` in `try/catch`, attaches `addOnFailureListener` on `getCurrentLocation` and `requestLocationUpdates`, and logs `LOCATION_PERMISSION_REVOKED` / `LOCATION_REQUEST_FAILED` via `CrashReporter.recordNonFatal` (no coordinates) before calling `close(e)`.
  - `TripStateMachine.startLocationCollector` retries transient errors with capped exponential backoff (`5s -> 10s -> 20s -> 30s`, max 8 consecutive errors, resetting on any valid sample) and stops immediately on `SecurityException` (setting `GPS_WEAK` + `LOCATION_PERMISSION_REVOKED` with no spin loop).
- **Foreground service errors:** `BusTripForegroundService` now reports `startForeground` / `startForegroundService` exceptions via `CrashReporter.recordNonFatal` (`FGS_START_FAILED`) instead of silently swallowing them.
- **Live connectivity & offline feedback:**
  - Added `NetworkConnectivityMonitor` (`ConnectivityManager.registerDefaultNetworkCallback`, minSdk 24+) and `NetworkConnectivityEffect`. Dropping offline immediately refreshes offline banners; returning online triggers pending end/boarding/trip flushes (and `retrySync` if previously errored) with a calm info banner when queued items exist.
  - Added optional **Retry** action to `OfflineBanner` (wired in Home, Boarding, Trip History, and All Students). Added `OfflineBanner` to `AllStudentsScreen` and manual-mode `RunningTripScreen`.
  - Routed `MainActivity` banner messages through `classifyBannerFeedback` (`INFO` for offline/queued/auto-ended, `ERROR` for failures, `SUCCESS` for normal confirmations) and removed the duplicate Undo snackbar stacked over `BoardingScreen`'s built-in `boarding_undo_banner`.
- **Battery optimization guidance (Play-compliant):** Added a dismissible, one-time `BatteryOptimizationGuideCard` on `HomeScreen` (live GPS buses only, outside running trips) and a status row in `Settings -> Help & Diagnostics` that opens `Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` (falling back to app details). Does **not** declare `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.

## 3. Security & Privacy Audit
| Check | Status | Implementation |
|---|---|---|
| PII log scrubbing | Pass | `LogScrubber.scrub` redacts emails, Bearer/JWT tokens, `AIza`/`ya29` keys, `uid`/`driverUid`/`childKey`/`busKey`/`orgId`/`tripId`/`phone`/`email` kv pairs, lat/lng pairs, Firestore `organisations/{orgId}/{col}` paths, 24–36 char UIDs, and phone numbers (capped at 240 chars). |
| Release `Log.*` audit | Pass | Only `FirestoreErrorLogger` and `CrashReporter` call `android.util.Log`, both gated by `BuildConfig.DEBUG` and scrubbed. R8 `-assumenosideeffects` strips `Log.v/d/i` in release builds. |
| Crashlytics opt-out | Pass | `Settings -> Language & Preferences -> Crash reports` toggle (default `true`, off in debug builds). `CrashReporter.recordNonFatal` uses scrubbed `crashlytics.log` + custom keys (no raw `recordException` PII, no `setUserId`). |
| Diagnostics ring buffer | Pass | `MaskedErrorDiagnosticsStore` keeps at most 20 scrubbed entries (FIFO) in `MODE_PRIVATE` SharedPreferences; initialized early in `AppConfigManager.initializeAsync()` before Remote Config null check so context-less repository errors persist; cleared on sign-out and account deletion. |
| Diagnostics screen scrubbing | Pass | `LinkCheckScreen` scrubs `tripState.lastErrorMessage`, `diag.errorMessage`, and parse warnings via `LogScrubber.scrub` and renders the Recent Masked Errors card + Report a problem dialog. |
| Report a problem | Pass | `SupportReportBuilder` builds a non-PII diagnostic report (app version, API/device, mode, 4-char UID tail, counters, permission states, IST-formatted masked errors) with every line passed through `LogScrubber.scrub`. Supports Copy and `mailto:`/Share intent. |
| Screen protection (`FLAG_SECURE`) | Pass | Optional toggle in `Settings -> Language & Preferences -> Screen protection` (default `false`). Managed by `WindowSecurityEffect` independently of `RunningTripScreen`'s `FLAG_KEEP_SCREEN_ON`. |
| Backup & cleartext | Pass | `AndroidManifest.xml` sets `allowBackup="false"`, `usesCleartextTraffic="false"`, `networkSecurityConfig="@xml/network_security_config"` (`cleartextTrafficPermitted="false"`). Both `backup_rules.xml` and `data_extraction_rules.xml` exclude all 5 domains (`root`, `file`, `database`, `sharedpref`, `external`). |
| Component exports | Pass | Only `MainActivity` is `exported="true"`. `BusTripForegroundService` is `exported="false"` with `foregroundServiceType="location"`. |
| Sign-out & account deletion wipe | Pass | Clears listener state, boarding/trip DataStores, `SharedWriteBudget` + persisted active trip (`TripStateMachine.clearPersistedTripData()`), `DriverPreferences`, `MaskedErrorDiagnosticsStore`, org-join cache, plan/ads state, and Google auth session. |
| App Check | Pass | Play Integrity wired behind Remote Config `app_check_enabled` (default `false` until main-app rollout). |
| Release build hardening | Pass | `isMinifyEnabled = true`, `isShrinkResources = true`, `isCrunchPngs = false`, `ALLOW_TEST_TAGS = false`, `isDebuggable` not explicitly set (AGP release default `false`), `dependenciesInfo { includeInApk = false; includeInBundle = true }`. |

## 4. Permission Inventory & Play Policy Notes
- `INTERNET`, `ACCESS_NETWORK_STATE` — Firebase Auth, Firestore, Remote Config, Crashlytics, AdMob/UMP.
- `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` — Foreground-only live GPS during active `PAID` (or pre-gating) trips after prominent in-app disclosure (`TripConsentFlowScreen`).
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION` — Ongoing notification with **Stop** action while live GPS trip is active (`BusTripForegroundService`). No `ACCESS_BACKGROUND_LOCATION`.
- `POST_NOTIFICATIONS` — Optional Android 13+ permission for the ongoing trip notification.
- `com.google.android.gms.permission.AD_ID` — Declared for AdMob SDK; `DELAY_APP_MEASUREMENT_INIT="true"` and UMP consent are configured before ad requests.
- **Forbidden permissions confirmed absent:** `ACCESS_BACKGROUND_LOCATION`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `READ_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `CAMERA`, `READ_CONTACTS`, `READ_SMS`.

## 5. Play Console Submission Checklist
1. Confirm GitHub Actions secrets in `.github/workflows/release-aab.yml` (keystore + passwords/alias + `google-services.json`) are populated and run the workflow to produce signed `app-release.aab` and `mapping.txt`.
2. Upload `mapping.txt` to Play Console -> **App bundle explorer -> Deobfuscation file** (or enable Crashlytics mapping upload).
3. Set HTTPS URLs for `privacy_policy_url`, `terms_url`, `location_notice_url`, and `support_email` via Remote Config / Gradle properties before public rollout.
4. Complete the **App content -> Data safety** form reflecting: Google Sign-In identity (auth/account), approximate & precise location (foreground-only during active trips, not used for ads), optional crash logs (anonymized error codes, opt-out available in Settings), and AdMob advertising ID / diagnostics (on `FREE`/`OVER_LIMIT` when ads enabled).
5. Provide the **Foreground service permissions** video showing: prominent location disclosure -> grant -> Start Trip -> persistent notification with Stop action -> End Trip removing notification.
6. Confirm **Account deletion** link/instructions match the in-app **Settings -> Account -> Delete my account** flow (checks online -> ends trip -> unlinks buses -> best-effort cleans pending join requests -> deletes Firebase Auth user with re-auth fallback -> wipes local data).
7. Keep `use_firestore_data_source`, `app_check_enabled`, `plan_gating_enabled`, `ads_enabled_transport`, `write_expire_at_timestamp`, and `bus_contract_v11_enabled` aligned with main-app backend rollout sequence (M12 -> M13 -> M14 -> Bus Contract v1.1 after "Deploy Firebase rules-only" succeeds; see `docs/BUS_CONTRACT_V1_1_ADOPTION.md`).
