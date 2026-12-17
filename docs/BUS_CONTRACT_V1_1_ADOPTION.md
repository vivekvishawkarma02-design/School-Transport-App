# Bus Contract v1.1 Adoption (Task T9)

This document summarizes how **School Transport** (`com.vivek.schooltransport`) adopts **Bus Contract v1.1** (source of truth: main repo `docs/BUS_CONTRACT_V1_1.md`). `firestore.rules` lives in the main repository and was **not** modified here.

## Feature Flag

- **Remote Config key:** `bus_contract_v11_enabled`
- **Default:** `false` (missing, blank, or invalid values parse to `false`).
- **Diagnostics:** Displayed on **Settings -> Link check -> Flags & Protection** and recorded as Crashlytics custom key `bus_contract_v11_enabled`.
- **Flag OFF guarantees:**
  - `childBusStatus` document IDs stay `{childKey}_{yyyyMMdd}`.
  - Roster and `busTrips` count caps stay `60`.
  - Co-driver marking block remains active when another driver runs the trip.
  - `busLive` `START`, `PING`, and `ENDED` payloads omit `statusCode` and `statusNoteCode` (resulting `ENDED` document has the exact 10 legacy keys).

## Summary of Changes

### Part A — Shift-Aware `childBusStatus` IDs, Queue & Shift Filtering
- **Centralized builders (`BoardingStateMachine`):**
  - `docIdForShift(childKey, date, shift)` builds `{childKey}_{yyyyMMdd}_M` (`MORNING`) or `{childKey}_{yyyyMMdd}_E` (`EVENING`).
  - `resolveDocId` / `resolveDocIdFromIsoDate` is the single selector choosing shift-aware vs legacy IDs based on `bus_contract_v11_enabled`.
  - `shift` is normalized and derived from the doc-ID suffix whenever present (`_M` -> `MORNING`, `_E` -> `EVENING`), preventing shift/ID mismatches.
- **Offline queue & undo safety (`ChildBusStatusRepository`, `BoardingStateMachine`):**
  - Pending operations persist and flush with their stored `op.docId` verbatim across flag flips (an offline legacy op still flushes to `{childKey}_{yyyyMMdd}` after the flag turns ON).
  - Undo cancellation matches the exact stored `docId` when populated (and falls back only for legacy records without a stored `docId`).
  - Local DataStore cache preserves `docId` and retains other shifts' cached records when updating the active shift.
- **Client-side shift filtering:**
  - The Firestore query (`busKey` + `date`) is unchanged.
  - When v1.1 is ON, reads filter to the active shift and deduplicate with **suffixed `_M`/`_E` winning over unsuffixed legacy docs**. Morning records never leak into Evening and vice-versa.

### Part B — Helper Co-Marking & Access Handling
- **Co-marking enabled when v1.1 is ON:** `isBlockedByOtherDriver` becomes `false` so any active linked `DRIVER` or `HELPER` on the same `ACTIVE` bus can mark or undo even while another driver runs the trip or when `existing.driverUid != currentUid`.
- **Strict 7-key UPDATE payload:** `ChildBusStatusRepository.buildUpdateFields` writes **only** `status`, `boardedAtMs`, `boardedStopOrder`, `droppedAtMs`, `droppedStopOrder`, `updatedAtMs`, and `serverTime`. Immutable fields (`driverUid`, `shift`, `tripId`, `childKey`, `busKey`, `date`, `expireAt*`, `orgId`, `schemaVersion`) are never overwritten.
- **Neutral conflict notice:** `BoardingScreen` displays `"%1$s updated by driver or helper to %2$s."` (and Hindi equivalent) — no names and no UID tail.
- **Permission denied guard:** `PERMISSION_DENIED` / `NO_ACTIVE_DRIVER_MEMBERSHIP` pauses queued ops on the same `(orgId, busKey)` with `nextRetryAtMs = Long.MAX_VALUE` (stopping automatic retry loops while keeping manual Retry / access-restore functional) and shows a friendly error card on `BoardingScreen`.

### Part C — 120-Student Capacity
- **Bus cap raised `60 -> 120` when v1.1 is ON:** `BusContractCaps.maxStudentsPerBus(true) == 120` (`false == 60`). Per-stop cap `stops[].students` remains `60` (`MAX_STUDENTS_PER_STOP`) with parse warnings when clamped.
- **Truncation notice:** `BusSummary.childKeysTruncated` is set when v1.1 is ON and either `childKeysTruncated == true` or the `childKeys` list exceeded `120`. `RosterTruncatedInfoRow` displays a calm informational line in **All Students** and **Boarding & Drop** (`"Some students are not shown in the list — contact your school."` / Hindi).
- **Live config flip reload:** If `bus_contract_v11_enabled` flips while live Firestore buses are loaded in the foreground, `TransportViewModel` re-subscribes `ForegroundBusListenerController` so cached 60-capped summaries remap cleanly at 120.
- **`busTrips` counter clamping:** `TripSummaryBuilder` and `BusTripMapper` clamp `boardedCount`, `droppedCount`, and `absentCount` to `0..120`; `BusTripRepository.buildTripCreateFields` clamps writes to `0..120` (v1.1 ON) or `0..60` (v1.1 OFF).

### Part D — Optional `busLive` Status Codes (GPS Trips Only)
- **Models (`BusLiveStatusModels.kt`):**
  - `BusLiveStatusCode`: `RUNNING`, `DELAYED`, `BREAKDOWN`, `ARRIVED`, `ENDED` (active trips sanitize `ENDED` / unknown to `RUNNING`).
  - `BusLiveStatusNoteCode`: `TRAFFIC`, `TYRE`, `ENGINE`, `OTHER` (`DELAYED` -> `TRAFFIC`, `OTHER`; `BREAKDOWN` -> `TYRE`, `ENGINE`, `OTHER`; `RUNNING` / `ARRIVED` -> `null`).
- **One-handed UI (`TripLiveStatusSelector.kt`):**
  - Shown on `RunningTripScreen` **only** when `bus_contract_v11_enabled == true`, `tripMode == GPS`, `phase == RUNNING`, and access is active (never shown on manual-mode / `FREE` / `OVER_LIMIT` buses).
  - Four flat tonal tiles (`>= 72.dp` tall, `16.dp` spacing, no gradients, no decorative animations) plus structured `FilterChip` reason chips (`>= 48.dp`, no free-text field).
  - Updating status updates state and rides the **next normal ping**; it does **not** bypass `PingPolicy`'s 20-second hard rate limit.
- **Payload & `ENDED` cleanup (`BusLiveRepository`):**
  - `START` / `PING` (v1.1 ON) include `statusCode`; `statusNoteCode` is included when valid, omitted on `START` when absent, and removed via `FieldValue.delete()` on `PING` when cleared (e.g., returning to `RUNNING` or `ARRIVED`, or switching to an incompatible status).
  - `END` (v1.1 ON) writes `status = "ENDED"`, `statusCode = "ENDED"`, `updatedAtMs`, `serverTime`, and `FieldValue.delete()` on all 8 forbidden keys (`lat`, `lng`, `accuracyM`, `speedKmh`, `headingDeg`, `nextStopOrder`, `atStop`, `statusNoteCode`), leaving **11 keys** (the 10 legacy keys + `statusCode`).
  - Shared across `endTrip` (including `AUTO_MAX_DURATION`), `recoverEndLocked`, and `flushPendingEndWrite`.
- **Crash/restart recovery (`SharedWriteBudget`, `TripStateMachine`):**
  - Persists `statusCode` and `statusNoteCode` inside `PersistedActiveTrip` and restores sanitized values on `resumeInterruptedTrip` (unknown -> `RUNNING`, incompatible note -> `null`).

### Part E — Tests
- `app/src/test/java/com/example/BusContractV11Test.kt` covers E1–E7 (shift-aware doc IDs, flag-OFF identity, 7-key helper update, 120-student / 121-clamp / 60-per-stop-clamp, `busLive` transitions & `ENDED` payload, offline legacy op preservation across flag flip, source scan forbidding duplicate inline doc-id builders), plus flag parsing, shift filtering, suffixed-wins deduplication, permission-denied non-looping, `buildBoardingScreenState`, and `TripStateMachine` live status update & resume restoration.
- `app/src/test/java/com/example/BusContractV11UiTest.kt` verifies `BoardingScreen` (neutral conflict notice with no UID, truncation banner, permission-denied card), `AllStudentsScreen` (truncation banner), and `RunningTripScreen` (selector visibility for v1.1 GPS vs flag OFF / manual mode, reason chip switching).

## Rollout Order

1. **Deploy Firebase rules-only** in the main School Report Card repository and verify the workflow succeeds on the shared named Firestore database.
2. **Flip `bus_contract_v11_enabled = true`** in Firebase Console -> **Engage -> Remote Config** and publish changes. (Do **not** enable before Step 1 completes.)
3. **Test on one bus** (confirm `bus_contract_v11_enabled = true` on **Link check**, verify `_M` / `_E` boarding docs and helper co-marking, check a GPS trip status update and 11-key `ENDED` document in Firestore, and verify a manual-mode bus still sends zero `busLive` writes).

## Rollback

Setting `bus_contract_v11_enabled = false` in Remote Config immediately restores legacy writes without an app update. Any already-queued offline `_M`/`_E` or legacy operations continue flushing with their stored `op.docId`.
