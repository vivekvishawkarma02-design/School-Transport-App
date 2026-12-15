# School Transport (Driver App — Chapter 1)

Read-only Android driver companion app (`com.vivek.schooltransport`) built with Kotlin, Jetpack Compose, Material 3, Firebase Auth (Google Sign-In via Jetpack Credential Manager), Cloud Firestore (named enterprise database), Firebase Remote Config, Crashlytics, and optional Firebase App Check.

## Scope (Chapter 1 — Read-Only)
- Google Sign-In via Jetpack Credential Manager
- Link to a bus using a school-issued `<orgId>~<CODE>` token (with WhatsApp message extraction)
- View today's bus summary, vehicle document expiry dates (IST), routes by shift, ordered stops, and assigned students
- Search students at a stop or across the entire bus (no phone numbers, no call buttons)
- Self-unlink from a bus and full Play-compliant Delete Account flow
- Demo Mode (`use_firestore_data_source = false` default) when live Firestore sync is disabled
- **Explicitly excluded in Chapter 1:** No GPS, no live location tracking, no boarding marks, no background services, no ads.

## Firebase Project & Database
- **Firebase Project ID:** `gen-lang-client-0165558103`
- **Firestore Database ID:** `ai-studio-android-cpirepor-c096c7ab-e70c-4a6e-a857-45480b7c6954`
- Firestore security rules and indexes live in the main school app repository (none are stored in this repository).

## Docs
- `docs/DRIVER_DATA_CONTRACT_V1.md` — Exact Firestore read/write contract
- `docs/TRANSPORT_APP_SETUP.md` — Owner setup guide in plain Hinglish
- `docs/TRANSPORT_R8_REVIEW.md` — R8 / ProGuard keep-rule review
- `docs/PLAY_STORE_LISTING.md` — Play Store listing & Data Safety skeleton
- `docs/UI_DESIGN_SYSTEM.md` — Design system tokens, bilingual typography, 5-tab navigation & Running-Trip Focus Mode (`UI-T1`)

## Local Verification
```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```
