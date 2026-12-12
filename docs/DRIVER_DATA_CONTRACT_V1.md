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
Only `data/DriverLinkRepository.kt` performs Firestore writes, strictly limited to:
1. **Redeem Link Code:** Single `get()` of `organisations/{orgId}/driverLinkCodes/{CODE}`, followed by **one atomic `WriteBatch`** of two updates:
   - `driverLinkCodes/{CODE}`: `usesLeft` decremented by `FieldValue.increment(-1)`
   - `busSummaries/{busKey}`: `driverUids` updated with `FieldValue.arrayUnion(uid)`, `lastLinkCode`, and `updatedAtMs`
2. **Self-Unlink:** Single update on `organisations/{orgId}/busSummaries/{busKey}`:
   - `driverUids` updated with `FieldValue.arrayRemove(uid)` and `updatedAtMs`
