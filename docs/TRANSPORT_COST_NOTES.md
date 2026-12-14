# School Transport Write Budget & Cost Control Notes (T2 + T3)

This document explains how **School Transport** (`com.vivek.schooltransport`) keeps Firestore write volume, storage retention, and battery/data usage strictly bounded across live trips, student boarding marks, and 7-day trip history.

---

## 1. Ping Policy Filters (`domain/PingPolicy.kt`)

Every incoming `LocationSample` passes through pure-Kotlin rules before touching Firestore:

| Filter / Rule | Default | Remote Config Clamp Range | Effect |
|---|---|---|---|
| **Hard minimum floor** | `20s` | Fixed safety floor | Never sends more than 1 ping per 20 seconds, even if Remote Config is misconfigured. |
| **Near-stop interval (`ping_near_seconds`)** | `60s` | `20..300s` | Used when bus is within `near_radius_m` of a stop with coordinates. |
| **Far interval (`ping_far_seconds`)** | `120s` | `60..600s` | Used between stops, or as time-only fallback when school stops lack coordinates. |
| **Near-stop radius (`near_radius_m`)** | `1000m` | `200..3000m` | Controls switching between `BALANCED_POWER_ACCURACY` and `HIGH_ACCURACY` (only near stops). |
| **Max trip duration (`trip_max_minutes`)** | `240 min` (4h) | `30..720 min` | Auto-ends forgotten trips cleanly and emits `ENDED`. |
| **Accuracy filter** | `<= 100m` | `5 min` fallback | Samples with accuracy > `100m` are dropped unless no acceptable fix arrived in the past 5 minutes. |
| **Speed-jump guard** | `<= 120 km/h` | Fixed | Samples jumping faster than `120 km/h` from the previous valid fix are discarded as GPS spikes. |
| **Stationary suppression** | `< 30m` & `< 2 km/h` for `>= 3` samples | Fixed | Emits **one** stationary (`atStop`) ping, then skips subsequent stationary samples until bus moves. |
| **Offline ping drop** | Offline = skip | Fixed | Pings when offline are **dropped, never queued** in Firestore offline cache (so parents never receive stale bursts on reconnect). |

---

## 2. Hard Daily & Per-Trip Write Caps (`data/SharedWriteBudget.kt`)

Tracked atomically per bus per **IST calendar day** in DataStore (`bus_trip_budget`):

- **Per-trip cap:** `600` ping writes max (`MAX_PINGS_PER_TRIP = 600`).
- **Per-bus per-IST-day cap:** `1,500` ping writes max (`MAX_PINGS_PER_BUS_PER_DAY = 1500`).
- **Behavior when cap hit:** Pings stop cleanly; driver sees `"Daily safety cap reached"` chip (`BUDGET_REACHED`) and can still tap **End trip** normally.
- **Exception:** `startTrip` and `endTrip` transitions remain allowed so a trip can always be closed cleanly.

---

## 3. Estimated Firestore Writes per Bus per Day *(Estimates)*

Assuming a typical school bus runs **2 trips/day** (Morning + Evening):

- **Scenario A — Typical 60-minute trip (balanced near/far intervals ~60–120s, ~10 min stationary/traffic waits):**
  - Live location (`busLive`): `1` start + `~35–55` pings + `1` end = **`~37–57` writes/trip** -> **`~75–115` estimated writes/bus/day**.
- **Scenario B — Long 90-minute trip with dense stops (mostly 60s intervals):**
  - Live location (`busLive`): `1` start + `~80–90` pings + `1` end = **`~82–92` writes/trip** -> **`~165–185` estimated writes/bus/day**.
- **Worst-case bounded ceiling (even if driver forgets to stop until `trip_max_minutes = 240` or Remote Config sets `20s` near interval):**
  - Strictly capped at **`<= 600` pings/trip** and **`<= 1,500` pings/bus/day**.

*(All figures above are workload estimates; actual counts depend on trip length, GPS movement, and Remote Config values.)*

---

## 4. T3 Boarding/Drop & 7-Day Trip Summary Cost Control

1. **Student Boarding & Drop (`organisations/{orgId}/childBusStatus/{childKey}_{yyyyMMdd}`):**
   - `1` CREATE on first mark of the day + `0–1` UPDATE on drop/correction (`~1–2` writes per student/day).
   - Rapid offline edits or Undo on a queued child mark are coalesced by `docId` in DataStore (`ChildBusStatusRepository.kt`) before upload.
   - Estimated daily writes for `35–60` students: **`~70–120` estimated writes/bus/day**.
2. **Trip History Summary (`organisations/{orgId}/busTrips/{busKey}_{tripId}`):**
   - Exactly `1` idempotent CREATE per finished trip (`~2` writes/bus/day for 2 trips; zero raw GPS coordinate arrays stored).
   - Reads use a single 7-day one-shot query (`limit 30`) on screen open/refresh, backed by local DataStore cache offline (no snapshot listener).
3. **Combined T2 + T3 Daily Total *(Estimated)*:**
   - Typical bus with ~35–40 students across 2 trips/day: **`~145–240` estimated writes/bus/day** (`~75–115` live pings + `~70–120` boarding/drop + `~2` trip summaries).
   - Larger 60-student bus on dense routes: **`~285–310` estimated writes/bus/day**.
4. **8-Day TTL Cleanup (`expireAtMs`):**
   - Every `childBusStatus` (`date + 8 days`) and `busTrips` (`endedAtMs + 8 days`) document includes `expireAtMs` so Firestore TTL can automatically expire old daily status and weekly summary docs without custom cron jobs.

---

## 5. T7 Plan-Gating Cost Impact (`plan_gating_enabled = true`)

- **`PAID` Vehicles:** `PingPolicyConfig.forResolvedPlan(...)` enforces **`120s` (2-minute) ping interval** for both near and far pings (stationary suppression + accuracy + daily caps stay active), reducing live-tracking writes during steady routes (`~1` start + `~30` pings + `1` end = **`~32` `busLive` writes per 60-minute trip** -> **`~64` writes/bus/day** across 2 trips).
- **`FREE` & `OVER_LIMIT` Vehicles:** **`0` `busLive` writes** and **`0` pre-trip `busLive` conflict reads** (`TripMode.MANUAL`), saving 100% of live GPS location writes while retaining boarding/drop marks and manual-stop `busTrips` summaries.


