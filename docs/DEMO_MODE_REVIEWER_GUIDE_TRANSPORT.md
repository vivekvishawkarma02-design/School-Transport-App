# Demo Mode Reviewer Guide — School Transport (`com.vivek.schooltransport`)

Demo Mode lets Play Store reviewers and school admins explore the Transport app without signing in with Google, joining a real organisation, or transmitting live GPS data to Firebase.

---

## 1. How to Enter Demo Mode

1. Open **School Transport**.
2. On the sign-in screen (`AuthScreen`), tap **Continue in Demo Mode** (`continue_demo_mode`).
3. A persistent **`DEMO`** badge appears in the top app bar on `HomeScreen` and `TripHubScreen` (and `Settings`).

---

## 2. Safety & Isolation Guarantees

- **Zero Firebase Reads / Writes for Suite Features:**
  - `HomeScreen` skips `TransportSuiteCloudSync` policy/checklist/dispatch fetches while `showDemo == true`.
  - `DriverOfflineGameAndCommunitySheet` skips all Firestore reads and blocks `BusLiveRepository.publishDispatchMessage` even though the synthetic demo `orgId` (`"demo_school_01"`) is non-blank. Quick/draft dispatch messages stay strictly local with an explicit notice (`"Demo Mode — local preview only, not sent to school."`).
  - `DriverVehicleLogSheet` hides the **Send Latest Log to School Dispatch** button when `isDemoMode == true`.
- **Zero Live GPS / Background Writes:** Demo trips operate strictly against local in-memory/demo repositories (`demoBoardingRepository`, `demoTripRepository`).
- **Safe Defaults:** `bus_contract_v11_enabled`, `allowTransportOfflineGame`, and `allowTransportCommunityChat` all default to `false`. Games are hidden from the UI; no typing fields or chat appear on `RunningTripScreen`.
- **Zero Parent Phone UI:** Demo student cards contain only boarding status/stop information — no parent phone numbers or dialer actions.
- **No Real Org Data:** Sample buses, routes, stops, and students are synthetic and reset on sign-out (`demoDataSource.resetDemo()` + `UiPreferencesStore.clearOrgTransientData`).

---

## 3. Recommended Reviewer Walkthrough

1. Review `HomeScreen`: confirm `DEMO` chip, Shuttle/Batch Mode selector, Safety Readiness Card (vehicle + driver checks), Routes, and Pre-Trip Checklist & Route Hub button (no game entry).
2. Open **Trip Hub** and start a Morning or Evening demo trip; verify `RunningTripScreen` contains only safe trip/boarding controls (no typing fields, chat, or games).
3. Complete the trip to inspect `EndOfTripSummaryScreen`, the post-trip sleeping-child sweep checklist, and **Vehicle Log** (add a fuel/toll entry and test Share / CSV export with UTF-8 BOM).
4. Exit/Sign Out from Settings to wipe all demo transient state.
