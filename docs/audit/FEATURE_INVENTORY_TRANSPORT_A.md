# Feature Inventory & T-A Consolidation — School Transport (`com.vivek.schooltransport`)

**Branch:** `feat/transport-a-consolidate` (branched from `origin/main` @ `9945382`)  
**Repo visibility:** PUBLIC (zero emails, org codes, SHA fingerprints, or secrets stored in repo)  
**Manifest permissions:** Exactly **8** (`INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `POST_NOTIFICATIONS`, `AD_ID`); only `MainActivity` is exported (`BusTripForegroundService` has `exported="false"`).

---

## 1. Part 1 — Security & Safe-Driving Checklist

| # | Requirement | Status | Evidence / Notes |
|---|---|---|---|
| 1 | `DEFAULT_BUS_CONTRACT_V11_ENABLED = false` | Done | `AppConfigManager.kt:103`; updated `BusContractV11Test.kt`, `RemoteConfigFlagRegistryTest.kt`, `docs/REMOTE_CONFIG_FLAGS_TRANSPORT.md`. |
| 2 | No driver games in UI (owner rule: "चालक ऐप में खेल कभी नहीं") | Done (UI gated behind `false` default) | `TransportSyncedPolicy.allowTransportOfflineGame = false` (default & missing-field fallback). `TransportServiceModeCard` no longer exposes a Game entry button (never opens tab `0`). `DriverOfflineGameAndCommunitySheet` hides tab `0` unless remote policy explicitly enables it and redirects tab `0 -> 1`. **Note:** Underlying `DriverRouteGameAndCommunityEngine` & tab-0 composable code are retained behind the `false` flag and can be deleted later with owner approval. |
| 3 | Community/dispatch chat default `false`, never during active trip | Done | `TransportSyncedPolicy.allowTransportCommunityChat = false`; `HomeLiveDispatchBriefCard`, `TransportServiceModeCard`, and `DriverOfflineGameAndCommunitySheet` hide Dispatch Chat when `false`. `RunningTripScreen` has zero typing fields, zero chat, zero game. |
| 4 | Zero parent phone number / call UI in Transport | Verified (existing) | Static grep clean; existing guard tests preserved. |
| 5 | Manifest permissions = 8; no extra exported components | Verified | `app/src/main/AndroidManifest.xml` — 8 permissions; `MainActivity` exported=`true`, `BusTripForegroundService` exported=`false`. |
| 6 | Zero `!!` in `app/src/main/` (`OrgJoinViewModel` included) | Verified | `prevOrgId!!` was already removed prior to T-A (`f35f75e`). |

---

## 2. Checklists Consolidation Table (Part 2.1)

| Checklist Component | Source / Storage | Shown When | Status in T-A |
|---|---|---|---|
| `PreTripChecklistState` (`UiPreferencesStore`) | Local `SharedPreferences` (`transport_pretrip_<date>_<busKey>`) | Pre-trip (`Start Trip` / `EndOfTripSummary` odo handoff) | Kept; cleared on org switch & sign-out (`clearOrgTransientData`). |
| `TransportChecklistResource` / `ROUTE_CHECKLIST` (from Main) | Firestore `organisations/{orgId}/studyResources` (read-only) | `HomeScreen` brief & `DriverOfflineGameAndCommunitySheet` tab `1` | Blocked in Demo Mode (`!isDemoMode`); rendered inside unified Checklist tab `1` (`transport_open_hub_button` wrapper tag preserved for safe Checklists entry). |
| `HomeLiveDispatchBriefCard` (`HomeDriverExtras.kt`) | Reads `TransportChecklistResource` + `UiPreferencesStore.getCheckedChecklistIds` | `HomeScreen` (never on `RunningTripScreen`) | Dispatch button gated behind `syncedPolicy.allowTransportCommunityChat`. |
| `DriverSafetyReadinessCard` (`EndTripSweepAndEmergencyCards.kt`) | `StopEtaAndSafetyEngine.computeSafetyReadiness` | `HomeScreen` AND `TripHubScreen` | **Fixed T-A parity:** `TripHubScreen` (`TransportNavigation.kt`) now classifies **both** `vehicleChecks` AND `driverChecks` (matching `HomeScreen.kt:425-445`). |
| `PostTripSweepState` (`UiPreferencesStore`) | Local `SharedPreferences` (`transport_posttrip_sweep_<date>_<busKey>`) | `EndOfTripSummaryScreen` & readiness score | Kept; cleared on org switch & sign-out (`clearOrgTransientData`). |

> **Follow-up consolidation (non-breaking):** Full merger of `PreTripChecklistState`, `ROUTE_CHECKLIST`, and `PostTripSweepState` into a single unified domain repository/screen is intentionally documented here rather than performing a high-risk schema rewrite without local Gradle verification.

---

## 3. Additional T-A Fixes

- **Vehicle Log CSV Export (`VehicleLogAnalytics.kt:184`):** Added UTF-8 BOM (`\uFEFF`) + CSV formula-injection neutralization (prefixes `' ` when value starts with `=`, `+`, `-`, `@`, `\t`, or `\r`) + quote escaping. Updated `Round8VehicleLogAndSafetyTest.kt` and added `TransportRoundTASecurityAndCsvTest.kt`.
- **Demo Mode Cloud Isolation:** Guarded `HomeScreen.kt`, `DriverOfflineGameAndCommunitySheet.kt`, and `DriverVehicleLogSheet.kt` with `!isDemoMode` so non-blank `"demo_school_01"` never reads Firestore or calls `BusLiveRepository.publishDispatchMessage`.
- **Pre-Sign-In Hub Removed (`AuthScreen.kt` -> `TransportServiceModeCard.kt`):** Hub button and sheet now only render when `showSlotGrouping == true` (signed-in `HomeScreen`).
- **Org Switch & Sign-Out Cleanup (`UiPreferencesStore.clearOrgTransientData`):** Called from `TransportViewModel.clearCachesOnOrgSwitch()` and `clearAllLocalStoresAndAuth()`. Clears vehicle daily logs, checked checklist IDs, school default UI pattern, route game best score, and `transport_pretrip_*` / `transport_posttrip_sweep_*` keys (does **not** call `clearFirestorePersistence` during org switch).
- **Existing `AlertDialog` & `Brush.`:** 0 `AlertDialog(`, 0 `!!` in `app/src/main/`.

---

## 4. Additions Needed for Real-Bus QA (`docs/QA_REAL_BUS_TEST.md`)

1. Verify `bus_contract_v11_enabled = false` in baseline Stage 1 build (no `_M`/`_E` mismatch against older Main rules).
2. Confirm pre-sign-in `AuthScreen` shows only operating mode selector (zero hub/game buttons).
3. Confirm signed-in `HomeScreen` shows **Checklists** (no Game tab, no Dispatch Chat tab while remote policy defaults are `false`).
4. Enter Demo Mode (`demo_school_01`), submit a vehicle log and checklist action — verify `DEMO` chip visible and **zero** Firestore network requests/writes in Logcat/Firebase Console.
5. Switch orgs or sign out — confirm previous org's vehicle logs, pre-trip checks, and post-trip sweep checkboxes reset cleanly.
6. Export Vehicle Log CSV containing `=SUM(A1)` / `+10` — confirm Excel/Sheets opens UTF-8 Devanagari cleanly without executing formulas.
