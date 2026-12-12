# School Transport Write Budget & Cost Control Notes (T2)

This document explains how **School Transport** (`com.vivek.schooltransport`) keeps Firestore write volume and battery/data usage strictly bounded during live trips.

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
  - `1` start + `~35–55` pings + `1` end = **`~37–57` writes/trip** -> **`~75–115` estimated writes/bus/day**.
- **Scenario B — Long 90-minute trip with dense stops (mostly 60s intervals):**
  - `1` start + `~80–90` pings + `1` end = **`~82–92` writes/trip** -> **`~165–185` estimated writes/bus/day**.
- **Worst-case bounded ceiling (even if driver forgets to stop until `trip_max_minutes = 240` or Remote Config sets `20s` near interval):**
  - Strictly capped at **`<= 600` pings/trip** and **`<= 1,500` pings/bus/day**.

*(All figures above are workload estimates; actual counts depend on trip length, GPS movement, and Remote Config values.)*

---

## 4. Future 7-Day Trip History Extension Point (NOT Implemented in T2)

T2 intentionally writes **only** to `organisations/{orgId}/busLive/{busKey}` (1 overwritten document per bus).  
If 7-day history is added in a future task (`T3+`):
- Append summarised snapshots (not every ping) under a dedicated subcollection or daily bucket from `BusLiveRepository.kt` only after M-series rules support it.
- Keep `NoExtraFirestoreWritesTest` strict until that task explicitly adds the history method.
