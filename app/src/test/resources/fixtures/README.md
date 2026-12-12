# Bus Summary Test Fixtures

Fixtures used by `BusSummaryMapperTest` to verify strict adherence to `DRIVER_DATA_CONTRACT_V1`:

1. `bus_summary_minimal.json` — Minimal valid document with missing optional fields (`vehicleChecks`, `plannedTime`, `rollNo`, `photoUrl`, `lastLinkCode`).
2. `bus_summary_full_caps.json` — Document at exact contract caps: `2` driverUids, `2` routes, `40` stops total, `60` students total, all `4` `vehicleChecks` dates, valid `https://` photo URLs.
3. `bus_summary_garbage.json` — Hostile/corrupt payload testing resilience: wrong types (`schemaVersion: "abc"`, `status: 999`, `updatedAtMs: -500`), oversized arrays (`4` driverUids, `4` routes, `50` stops, `80` students), invalid dates (`"2026-02-30"`, `"not-a-date"`), invalid `plannedTime` (`"29:99"`), non-HTTPS `photoUrl` (`"http://insecure.example/a.jpg"`, `"javascript:alert(1)"`), negative `guardianCount`, and unexpected PII fields (`"phone"`, `"address"`).
