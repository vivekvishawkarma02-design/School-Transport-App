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
    - `students`: `List<Student>` (cap `<= 60` students per bus)
      - `childKey`: `String`
      - `childName`: `String`
      - `className`: `String`
      - `section`: `String`
      - `rollNo`: `String?`
      - `photoUrl`: `String?` (`https://` only; non-HTTPS rejected to initials avatar)
      - `guardianCount`: `Int?`
- `vehicleChecks`: `Object?` (ISO `YYYY-MM-DD` dates in IST; missing/invalid dates hidden in UI)
  - `insuranceExpiry`: `String?`
  - `fitnessExpiry`: `String?`
  - `pucExpiry`: `String?`
  - `permitExpiry`: `String?`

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
Only two repository files in `app/src/main` perform Firestore writes:
1. **`data/DriverLinkRepository.kt`:**
   - **Redeem Link Code:** Single `get()` of `organisations/{orgId}/driverLinkCodes/{CODE}`, followed by **one atomic `WriteBatch`** of two updates:
     - `driverLinkCodes/{CODE}`: `usesLeft` decremented by `FieldValue.increment(-1)`
     - `busSummaries/{busKey}`: `driverUids` updated with `FieldValue.arrayUnion(uid)`, `lastLinkCode`, and `updatedAtMs`
   - **Self-Unlink:** Single update on `organisations/{orgId}/busSummaries/{busKey}`:
     - `driverUids` updated with `FieldValue.arrayRemove(uid)` and `updatedAtMs`
2. **`data/BusLiveRepository.kt`:**
   - Writes ONLY to `organisations/{orgId}/busLive/{busKey}` (see Section 4).

---

## 4. Live Bus Location Document (`T2` — `busLive`)
**Path:** `organisations/{orgId}/busLive/{busKey}` — **ONE document per bus**, overwritten in place (never a new document per ping, no history subcollection written in T2).  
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
   - **Removed via `FieldValue.delete()`:** `lat`, `lng`, `accuracyM`, `speedKmh`, `headingDeg`, `nextStopOrder`, `atStop`.  
     *(Chosen over keeping stale coordinates so no outdated bus location remains on Firestore after a trip finishes.)*

### 10-Minute Stale-Trip Rule (Parent & Main App Readers)
- Readers (`Parent App`, `Main App`, and driver-conflict checks) MUST treat any `busLive/{busKey}` document where `status == "RUNNING"` **and** `(nowMs - updatedAtMs) > 10 * 60_000` (10 minutes) as **stale / not actively running** (e.g., if driver phone crashed or lost signal permanently), hiding live map pins until a fresh trip update arrives.

