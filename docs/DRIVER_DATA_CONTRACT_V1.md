# Driver Data Contract V1

This document specifies the exact Firestore data contract consumed by **School Transport** (`com.vivek.schooltransport`). Every field may be missing, `null`, or malformed — the client mapper (`BusSummaryMapper`) is tolerant and never throws.

## 1. Bus Summary Document
**Path:** `organisations/{orgId}/busSummaries/{busKey}`  
**Query:** `collectionGroup("busSummaries").whereArrayContains("driverUids", uid)` (single shared foreground listener; active only while app is in foreground).

### Fields
- `schemaVersion`: `Int` (`1`)
- `orgId`: `String`
- `schoolId`: `String`
- `schoolDisplayName`: `String`
- `busKey`: `String`
- `busName`: `String`
- `busNumber`: `String`
- `driverUids`: `List<String>` (cap `<= 2`)
- `status`: `"ACTIVE" | "INACTIVE"`
- `updatedAtMs`: `Long` (epoch milliseconds)
- `publishedAtMs`: `Long` (epoch milliseconds)
- `summaryHash`: `String?`
- `truncated`: `Boolean`
- `lastLinkCode`: `String?`
- `routes`: `List<Route>` (cap `<= 2` routes per bus)
  - `routeName`: `String`
  - `shift`: `"MORNING" | "EVENING" | "BOTH"`
  - `stops`: `List<Stop>` (cap `<= 40` stops per bus)
    - `order`: `Int`
    - `stopName`: `String`
    - `plannedTime`: `String?` (`"HH:mm"`)
    - `lat`: `Double?` (optional, `-90.0..90.0`)
    - `lng`: `Double?` (optional, `-180.0..180.0`; if absent on all stops, driver app uses time-only ping interval fallback)
    - `students`: `List<Student>` (cap `<= 60` students per stop; total bus cap `<= 60` when `bus_contract_v11_enabled = false`, raised to `<= 120` when `true` — see `docs/BUS_CONTRACT_V1_1_ADOPTION.md`)
      - `childKey`: `String`
      - `childName`: `String`
      - `className`: `String`
      - `section`: `String`
      - `rollNo`: `String?`
      - `photoUrl`: `String?` (`https://` only; non-HTTPS rejected to initials avatar)
      - `guardianCount`: `Int?`
- `childKeys`: `List<String>?` (flat allow-list of `childKey`s on this bus, cap `<= 60` legacy / `<= 120` when `bus_contract_v11_enabled = true`; client filters boarding & status reads to this list, falling back to route student keys on legacy M10 summaries without `childKeys`)
- `vehicleChecks`: `Object?` (ISO `YYYY-MM-DD` dates in IST; missing/invalid dates hidden in UI)
  - `insuranceExpiry`: `String?`
  - `fitnessExpiry`: `String?`
  - `pucExpiry`: `String?`
  - `permitExpiry`: `String?`
- `driverChecks`: `Object?` (ISO `YYYY-MM-DD` dates in IST; missing/invalid dates hidden in UI)
  - `licenseExpiry`: `String?`
  - `medicalExpiry`: `String?`
  - `policeVerificationExpiry`: `String?`
  - `trainingExpiry`: `String?`
- **T7 / M14 Optional Plan Metadata (Read-only, never written by Driver App):**
  - May appear at top-level or nested under `plan: { ... }`; missing/malformed fields default safely (`FREE` when `plan_gating_enabled = true`).
  - `planTier` / `tier`: `"PAID" | "FREE" | "OVER_LIMIT"`
  - `planSource` / `source`: `String?`
  - `planValidUntilMs` / `validUntilMs`: `Long? | Timestamp?` (epoch ms)
  - `planGraceUntilMs` / `graceUntilMs`: `Long? | Timestamp?` (epoch ms; client uses `max(validUntilMs, graceUntilMs)`)
  - `maxVehicles`, `activePaidVehicles`, `vehicleRank`: `Int?`
  - `planUpdatedAtMs` / `updatedAtMs`: `Long? | Timestamp?`

### Privacy Exclusions
- No phone numbers, home addresses, document numbers, fee records, or exam marks exist in the summary.
- The driver app never reads, stores, or asks for them.

---

## 2. Driver Link Code Document
**Path:** `organisations/{orgId}/driverLinkCodes/{CODE}`  
**Access:** Single document `get()` only (`list` is denied).

### Shared Token Format
- Token format: `"<orgId>~<CODE>"`
- `CODE`: `6–8` uppercase characters from Crockford alphabet `ABCDEFGHJKLMNPQRSTUVWXYZ23456789` (excludes `I`, `O`, `0`, `1`).
- Bare codes without `<orgId>~` cannot be redeemed.

### Code Document Fields
- `usesLeft`: `Int/Long`
- `expiresAtMs`: `Long` (7-day TTL)
- `busKey`: `String`
- Optional: `orgId`, `revoked` (`Boolean`), `status` (`"REVOKED"`)

---

## 3. Allowed Client Firestore Writes (Exhaustive)
Exactly five repository files in `app/src/main/java` perform Firestore writes (verified by `NoExtraFirestoreWritesTest`):
1. **`data/OrgJoinRepository.kt` (`T5`/`T6`):**
   - Joins an existing school (`orgCodes/{codeLower}`, `users/{uid}`, `organisations/{orgId}/joinRequests/{uid}`, `organisations/{orgId}/inviteCodes/{INV}`, `organisations/{orgId}/members/{uid}`) via Operations A–F documented in `docs/ORG_JOIN_FLOW.md`.
   - When redeeming `organisations/{orgId}/inviteCodes/{INV}`, `OrgJoinLogic.buildMemberSetFields` writes the core member fields plus 5 legacy Main-schema teacher compatibility fields (`teacherProfileCompleted`, `teacherPhotoBase64`, `requestedSubjects`, `requestedClasses`, `assignedClassSubjects`) alongside `role`, `permissions`, `allSchools`, `schools`, and `inviteCodeUsed`.
   - Active membership is required by client UI before linking a bus (`T1` `AddBusScreen`). Server-side enforcement on bus/link/live/boarding/trip docs belongs to main-app task **M13**. On `PERMISSION_DENIED` (`E-ACCESS-01`), the driver app stops any active trip locally without retry spam, performs at most one single-`get()` of `members/{uid}`, pauses local pending queues without dropping them, and auto-resumes uploads once active membership returns.
   - Join Request `requestedRole` supports Remote Config `join_role_mode`: `"single"` (default; sends `join_requested_role` = `"OTHER"`) or `"by_choice"` (`"DRIVER"` / `"HELPER"` / `"OTHER"` after M13 rules deploy). Human role label stays in `message`.
2. **`data/DriverLinkRepository.kt`:**
   - **Redeem Link Code:** Single `get()` of `organisations/{orgId}/driverLinkCodes/{CODE}`, followed by **one atomic `WriteBatch`** of two updates:
     - `driverLinkCodes/{CODE}`: `usesLeft` decremented by `FieldValue.increment(-1)`
     - `busSummaries/{busKey}`: `driverUids` updated with `FieldValue.arrayUnion(uid)`, `lastLinkCode`, and `updatedAtMs`
   - **Self-Unlink:** Single update on `organisations/{orgId}/busSummaries/{busKey}`:
     - `driverUids` updated with `FieldValue.arrayRemove(uid)` and `updatedAtMs`
3. **`data/BusLiveRepository.kt`:**
   - Writes ONLY to `organisations/{orgId}/busLive/{busKey}` (see Section 4).
4. **`data/ChildBusStatusRepository.kt`:**
   - Writes ONLY to `organisations/{orgId}/childBusStatus/{childKey}_{yyyyMMdd}` (see Section 5).
5. **`data/BusTripRepository.kt`:**
   - Writes ONLY to `organisations/{orgId}/busTrips/{busKey}_{tripId}` (see Section 6).

---

## 4. Live Bus Location Document (`T2` — `busLive`)
**Path:** `organisations/{orgId}/busLive/{busKey}` — **ONE document per bus**, overwritten in place (never a new document per ping).  
**Driver Eligibility:** Driver `uid` MUST be in `busSummaries/{busKey}.driverUids`.  
**Single-`get()` Conflict Check:** Before starting a trip, the driver app reads `busLive/{busKey}` once (no extra real-time listener).

### Write Shapes
1. **Trip Start (`set()` full document):**
   - `schemaVersion`: `1`
   - `orgId`: `String`
   - `busKey`: `String`
   - `driverUid`: `String` (`== request.auth.uid`)
   - `tripId`: `String` (random 12-char uppercase Crockford ID per trip)
   - `shift`: `"MORNING" | "EVENING" | "BOTH"`
   - `status`: `"RUNNING"`
   - `lat`: `Double` (`-90.0..90.0`)
   - `lng`: `Double` (`-180.0..180.0`)
   - `accuracyM`: `Int` (`0..1000`)
   - `speedKmh`: `Int?` (`0..150`, optional)
   - `headingDeg`: `Int?` (`0..359`, optional)
   - `nextStopOrder`: `Int?` (optional)
   - `atStop`: `Boolean?` (optional)
   - `startedAtMs`: `Long`
   - `updatedAtMs`: `Long` (client epoch ms)
   - `serverTime`: `FieldValue.serverTimestamp()`

2. **Location Ping (`update()` ONLY mutable telemetry fields):**
   - `lat`, `lng`, `accuracyM`, optional `speedKmh`, optional `headingDeg`, optional `nextStopOrder`, optional `atStop`, `updatedAtMs`, `serverTime`.

3. **Trip End (`update()` — Explicit Stale-Coordinate Cleanup Choice):**
   - `status`: `"ENDED"`
   - `updatedAtMs`: `Long`
   - `serverTime`: `FieldValue.serverTimestamp()`
   - **Removed via `FieldValue.delete()`:** `lat`, `lng`, `accuracyM`, `speedKmh`, `headingDeg`, `nextStopOrder`, `atStop` (and `statusNoteCode` when `bus_contract_v11_enabled = true`; `statusCode = "ENDED"` is written — see `docs/BUS_CONTRACT_V1_1_ADOPTION.md`).  
     *(Chosen over keeping stale coordinates so no outdated bus location remains on Firestore after a trip finishes.)*
   - **Transient vs Permanent Error Handling:** Network/offline/timeout errors queue a single `PendingEndWrite` for automatic flush when online. Permanent server errors (`PERMISSION_DENIED`, `NO_ACTIVE_DRIVER_MEMBERSHIP`, `UNAUTHENTICATED`, `BUS_NOT_FOUND`, etc.) still finish the local session (`IDLE`, stopping foreground location service and saving the local summary) while keeping a 1-slot `PendingEndWrite(isPermanentFailure = true)` that surfaces a user-facing Retry control capped at 3 manual attempts (never auto-loops).

### 10-Minute Stale-Trip Rule (Parent & Main App Readers)
- Readers (`Parent App`, `Main App`, and driver-conflict checks) MUST treat any `busLive/{busKey}` document where `status == "RUNNING"` **and** `(nowMs - updatedAtMs) > 10 * 60_000` (10 minutes) as **stale / not actively running** (e.g., if driver phone crashed or lost signal permanently), hiding live map pins until a fresh trip update arrives.

---

## 5. Student Boarding & Drop Document (`T3` — `childBusStatus`)
**Rules owner:** Main App task **M12** (written/enforced by M12 rules; consumed by T3 driver app).  
**Path:** `organisations/{orgId}/childBusStatus/{docId}` — `{childKey}_{yyyyMMdd}` when `bus_contract_v11_enabled = false`, or `{childKey}_{yyyyMMdd}_M` / `{childKey}_{yyyyMMdd}_E` when `bus_contract_v11_enabled = true` (IST calendar date in `Asia/Kolkata`; see `docs/BUS_CONTRACT_V1_1_ADOPTION.md`).  
**Read Query:** Single one-shot `get()` (`Source.SERVER` with default fallback) `.whereEqualTo("busKey", busKey).whereEqualTo("date", yyyyMmDdIso).get()` on Boarding open / Refresh (no snapshot listener).  
**Allow-list Enforcement:** Client enforces `childKey ∈ busSummaries.allowedChildKeys()` (`busSummaries.childKeys` if present, capped at `<= 60` legacy or `<= 120` when `bus_contract_v11_enabled = true`).

### Write Shapes
1. **First Mark of the Day (`set()` — CREATE):**
   - `schemaVersion`: `1`
   - `orgId`: `String`
   - `childKey`: `String`
   - `busKey`: `String`
   - `date`: `String` (`"yyyy-MM-dd"` in IST)
   - `shift`: `"MORNING" | "EVENING"`
   - `tripId`: `String`
   - `driverUid`: `String` (`== request.auth.uid`)
   - `status`: `"BOARDED" | "ABSENT" | "NOT_BOARDED"`
   - Optional: `boardedAtMs` (`Long`), `boardedStopOrder` (`Int`), `droppedAtMs` (`Long`), `droppedStopOrder` (`Int`)
   - `updatedAtMs`: `Long`
   - `serverTime`: `FieldValue.serverTimestamp()`
   - `expireAtMs`: `Long` (end of IST day for `date + 8 days`, for Firestore TTL)
   - `expireAt`: `Timestamp` *(optional, **behind Remote Config `write_expire_at_timestamp`**, default `false`)* — built from the **exact same epoch millis** as `expireAtMs`.

2. **Subsequent Updates (`update()` — 7 Mutable Fields ONLY):**
   - Touches ONLY: `status`, `boardedAtMs`, `boardedStopOrder`, `droppedAtMs`, `droppedStopOrder`, `updatedAtMs`, `serverTime`.
   - `expireAt` is **write-once on CREATE** and is NEVER added to the 7-key `update()` payload.
   - Cleared optional fields (e.g., during Undo from `DROPPED -> BOARDED` or correcting `BOARDED -> ABSENT`) emit `FieldValue.delete()` so only those 7 keys appear in the update payload.

### State Transitions & 2-Minute Undo
- Initial virtual state: `Waiting` (no document yet).
- Primary 1-tap progression: `Waiting -> BOARDED -> DROPPED` (both Morning and Evening shifts track boarding first, then drop).
- Alternate marks from sheet: `ABSENT`, `NOT_BOARDED`.
- Corrections allowed directly: `ABSENT <-> BOARDED`, `NOT_BOARDED <-> BOARDED`, `WAITING -> BOARDED | ABSENT | NOT_BOARDED`, `BOARDED -> DROPPED`.
- Invalid without Undo: `DROPPED -> ABSENT` or `DROPPED -> NOT_BOARDED` directly.
- **2-Minute Undo:** Driver can undo the latest single or bulk action within `120,000 ms`:
  - `DROPPED -> BOARDED` clears drop fields (preserves prior boarding time/stop).
  - Unsent local CREATE still queued offline cancels cleanly; already-synced CREATE `BOARDED -> NOT_BOARDED` preserves the doc while clearing boarding fields.
- **Offline Queue & Conflict Handling:** Edits are persisted immediately to DataStore (`boarding_marks_cache`) and coalesced per `docId`. The local pending queue is strictly bounded (`<= 500` ops, `<= 1 MB` UTF-8); when full, oldest non-protected entries are trimmed while protecting the active (or newest) trip's marks, recording non-PII `CrashReporter.recordNonFatal` telemetry and `trimmedCount`. Server refresh uses Last-Write-Wins by `updatedAtMs`; if a co-driver modified a child more recently, a dismissible conflict banner notifies the driver.

---

## 6. 7-Day Trip History Summary Document (`T3` — `busTrips`)
**Rules owner:** Main App task **M12**.  
**Path:** `organisations/{orgId}/busTrips/{busKey}_{tripId}` — written **ONCE** via idempotent `set()` when a trip ends (`DRIVER`, `AUTO_MAX_TIME`, or `RECOVERY`). **No raw GPS points or breadcrumb arrays are stored.**  
**Read Query:** Single 7-day `get()` `.whereEqualTo("busKey", busKey).whereGreaterThanOrEqualTo("date", todayMinus6DaysIso).orderBy("date", DESCENDING).limit(30).get()`, cached locally in DataStore (`bus_trip_history_cache`, pending upload queue bounded at `<= 200` summaries / `<= 1 MB` UTF-8 with active-trip protection) for offline viewing.

### Fields
- `schemaVersion`: `1`
- `orgId`: `String`
- `busKey`: `String`
- `tripId`: `String`
- `driverUid`: `String` (`== request.auth.uid`)
- `shift`: `"MORNING" | "EVENING"`
- `date`: `String` (`"yyyy-MM-dd"` in IST from `startedAtMs`)
- `startedAtMs`: `Long`
- `endedAtMs`: `Long`
- `endedBy`: `"DRIVER" | "AUTO_MAX_TIME" | "RECOVERY"`
- `distanceKm`: `Double` (clamped `0.0..500.0`, 1 decimal place)
- `pingsSent`: `Int`
- `stopsReached`: `List<Object>` (cap `<= 40`):
  - `order`: `Int`
  - `arrivedAtMs`: `Long`
  - `departedAtMs`: `Long?` (optional)
- `boardedCount`: `Int`
- `droppedCount`: `Int`
- `absentCount`: `Int`
- `expireAtMs`: `Long` (`endedAtMs + 8 days` in ms, for Firestore TTL)
- `expireAt`: `Timestamp` *(optional, **behind Remote Config `write_expire_at_timestamp`**, default `false`)* — built from the **exact same epoch millis** as `expireAtMs`. Pending queue items capture this mode at creation time so idempotent re-sends keep identical fields except `serverTime`.
- `serverTime`: `FieldValue.serverTimestamp()`

