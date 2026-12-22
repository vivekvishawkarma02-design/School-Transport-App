# Organisation Join Flow (`T5` — School Transport)

This document describes how a signed-in driver or transport helper joins a school (organisation) using the **School Report Card** main app's existing Join-Organisation contract on named Firestore database `ai-studio-android-cpirepor-c096c7ab-e70c-4a6e-a857-45480b7c6954`, before linking a bus (`<orgId>~<CODE>`).

---

## 1. End-to-End Flow Diagram

```text
[Google Sign-In]
       |
       v
Read users/{uid} once + load DataStore selected_org_{uid}
       |
       +--> Active membership exists?
       |        |-- YES --> [Home / Add Bus]
       |        |              (If >1 active school, user picks school; token org must match)
       |        |
       |        +-- NO ---> Pending/Rejected/Approved request exists in users/{uid}?
       |                       |-- YES --> Resume [WaitingApprovalScreen]
       |                       +-- NO  --> Open [OrgJoinScreen]
       |                                     |-- Tab 1: Request Join
       |                                     |     1) Enter School Code -> single get orgCodes/{CODE}
       |                                     |     2) Confirm "Yes, this is my school"
       |                                     |     3) Fill Name, Phone, Role, Note -> WriteBatch
       |                                     |     4) Open [WaitingApprovalScreen]
       |                                     |           - Check again / Edit & Resend / Cancel
       |                                     |           - Once active -> [AddBusScreen]
       |                                     |
       |                                     +-- Tab 2: Have an Invite Code?
       |                                           1) Enter School Code + Invite Code
       |                                           2) Lookup orgCodes/{CODE} (if needed)
       |                                           3) Firestore Transaction on invites/{INVITE}
       |                                           4) Immediately ACTIVE -> [AddBusScreen]
```

---

## 2. Exact Firestore Operations (A–F)

All operations run against the named Firestore database via `OrgJoinRepository.kt`. No `LIST` queries are ever issued on `orgCodes`, `joinRequests`, or `invites`.

| Op | Purpose | Paths Touched | Operation Type & Exact Fields |
|---|---|---|---|
| **A** | School code lookup | `orgCodes/{code}` (lowercase doc id) | Single `get()` (`CODE` normalized: NFKC, Hindi digits `०–९ -> 0–9`, strip spaces/hyphens/underscores, uppercase, `[A-Z0-9]` len `4..30`, then lowercased via `SchoolCodeNormalizer.orgCodeDocId` strictly for the Firestore doc id and diagnostic path; displayed UPPERCASE in UI). Reads `{ orgId, name, ownerUid, createdAt }`. Missing -> `"School code not found"`. Note: hyphenated org codes cannot be found because `-` is stripped (Main-side constraint). |
| **B** | Submit / Resend join request | `users/{uid}`, `organisations/{orgId}/joinRequests/{uid}` | 1) Ensure `users/{uid}` exists (`get()`; if missing, create `{ uid, name, email, memberships: [], pendingRequests: [], createdAt, updatedAt: serverTimestamp }`, never overwriting existing doc).<br>2) Check `joinRequests/{uid}` (`get()`).<br>3) **One `WriteBatch`**:<br>• If `joinRequests/{uid}` exists -> `update` **only** `{ name (<=120), phone (<=40), message (<=400), requestedRole (Remote Config), status: "pending", updatedAt: serverTimestamp }`.<br>• If missing -> `set` `{ uid, orgId, orgName, name (<=120), email (<=160), phone (<=40), message (<=400), requestedRole (Remote Config), status: "pending", createdAt: serverTimestamp, updatedAt: serverTimestamp }`.<br>• `users/{uid}` -> `update` `{ pendingRequests: [<replace this org entry + existing other orgs>], updatedAt: serverTimestamp }`. |
| **C** | Waiting for approval | `users/{uid}`, `organisations/{orgId}/joinRequests/{uid}`, `organisations/{orgId}/members/{uid}` | Single-doc snapshot listeners active **ONLY** while `WaitingApprovalScreen` is visible and app is foregrounded (no duplicate listeners on rotation). Manual **"Check again"** / pull-to-refresh runs one-shot `get()` checks including fallback check on `members/{uid}`. |
| **D** | Redeem invite code | `orgCodes/{SCHOOL_CODE}`, `organisations/{orgId}/invites/{INVITE_CODE}`, `organisations/{orgId}/members/{uid}`, `users/{uid}` | Invite code normalized (`[A-Z0-9]` len `6..32`). Single Firestore `runTransaction`:<br>1) Read `invites/{INVITE}` (`active == true`, `!used && usedBy.isEmpty()`, `!expired`).<br>2) Ensure `users/{uid}` exists / read current `memberships`.<br>3) `set` `members/{uid}` `{ uid, orgId, name, email, role: invite.presetRole, permissions: <invite.permissions map copied as-is>, status: "active", joinedAt: serverTimestamp, joinedVia: "invite", inviteCode, teacherProfileCompleted: (presetRole != "TEACHER") }`.<br>4) `update` `invites/{INVITE}` `{ used: true, active: false, usedBy: uid, usedAt: serverTimestamp }`.<br>5) `update` `users/{uid}` `{ memberships: <upserted active entry>, updatedAt: serverTimestamp }`. |
| **E** | Cancel pending request | `organisations/{orgId}/joinRequests/{uid}`, `users/{uid}` | **One `WriteBatch`**: `delete` `joinRequests/{uid}` + `update` `users/{uid}` removing only this `orgId` from `pendingRequests` + `updatedAt: serverTimestamp`. |
| **F** | Account deletion cleanup | `organisations/{orgId}/joinRequests/{uid}`, `users/{uid}` | Best-effort inside `AccountDeletionStateMachine` (step `CleaningJoinRequests`) before `user.delete()`: cancels any pending/rejected join requests via Op E. **Never deletes `organisations/{orgId}/members/{uid}`** (only the school deletes member records — `"To leave, ask your school"`). |

---

## 3. Remote Config Flag `join_requested_role`

- **Key:** `join_requested_role` (default: `"OTHER"`).
- **Allowed values:** `"OTHER"`, `"DRIVER"`, `"HELPER"` (any unknown/empty Remote Config value safely falls back to `"OTHER"`).
- **Why `"OTHER"` by default:** Current main-app Firestore rules validate `joinRequests.requestedRole` and `members.role` against existing roles (`OTHER` is accepted immediately). Once main-app task **M13** updates Firestore rules to permit `"DRIVER"` and `"HELPER"`, you can switch Remote Config `join_requested_role` to `"DRIVER"` without shipping an app update.
- Meanwhile, the driver's specific UI choice (`Driver` / `Helper / Conductor` / `Transport in-charge`) is always embedded clearly in `message` (`"Role requested: Driver | Phone: ..."`), so the school administrator sees the exact transport role in the pending requests queue either way.

---

## 4. Error Messages Table

| Error Code | Condition | English Message Shown |
|---|---|---|
| `INVALID_SCHOOL_CODE` | Blank, wrong length (`<4` or `>30`), or non-alphanumeric after cleanup | School code should be 4 to 30 letters or numbers. |
| `ORG_NOT_FOUND` | `orgCodes/{code}` (lowercase doc id) does not exist | School code not found. Check the code with your school administrator. |
| `INVALID_INVITE_CODE` | Blank or invalid length (`<6` or `>32`) after normalization | Invalid invite code. Check the 6–32 character code from your school. |
| `INVITE_NOT_FOUND` | `invites/{INVITE}` does not exist | Invite code not found for this school. |
| `INVITE_ALREADY_USED` | `used == true` or `active == false` or `usedBy` non-empty | This invite code has already been used. Ask your school for a new one. |
| `INVITE_EXPIRED` | `expiresAt < nowMs` | This invite code has expired. Ask your school for a new code. |
| `PERMISSION_DENIED` | Firestore rules rejected the read/write/transaction | Permission denied by school rules. Ask your school or try again later. |
| `OFFLINE` | Device offline or Firestore unavailable | You are offline. Connect to the internet and try again. |
| `TIMEOUT` | Network operation timed out | Connection timed out. Please try again. |
| `MEMBERSHIP_REQUIRED` | Driver tries to link a bus with zero active memberships | Join your school first before adding a bus. |
| `WRONG_ORG_FOR_BUS` | Bus link token `<orgId>~<CODE>` does not match selected joined school | This bus code belongs to another school. Switch your active school or use the matching bus code. |

---

## 5. What the School Sees & Does in the Main App

1. **Request Join path:**
   - The school administrator opens **School Report Card** -> **Organisation / Members -> Pending Join Requests**.
   - They see the driver's Google **Name**, **Email**, **Phone**, and **Message** (which starts with `"Role requested: Driver"` / `"Helper/Conductor"` / `"Transport in-charge"`).
   - They tap **Approve** (assigning the role, e.g., `OTHER` or `DRIVER` post-M13) or **Reject** (with an optional reason).
   - As soon as approved, the driver app's **Waiting Approval** screen detects the active membership and lets the driver tap **Add Bus**.
2. **Invite Code path:**
   - The school administrator generates a single-use invite code in **Members -> Invite Codes** and shares `<SCHOOL_CODE>` + `<INVITE_CODE>` with the driver.
   - The driver opens **Have an Invite Code?**, enters both codes, and becomes an active member immediately without waiting for approval.
3. **Leaving a school / M13 Rules Gate:**
   - Drivers cannot self-delete `organisations/{orgId}/members/{uid}`. Settings -> **My Schools** displays `"To leave a school, ask your school administrator."`
   - **Client gate vs server rules gate:** This app enforces the join-before-bus gate in the client UI and `OrgJoinViewModel`/`AddBusScreen`. Server-side enforcement on `driverLinkCodes` / `busSummaries` requiring active org membership is handled separately in main-app task **M13**.
