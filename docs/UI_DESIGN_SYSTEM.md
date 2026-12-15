# UI Design System & Running-Trip Focus Mode (`UI-T1`)

This document describes the visual foundation, shared components, bilingual typography rules, navigation structure, feedback host, and Running-Trip Focus Mode implemented in `School Transport` (`com.vivek.schooltransport`).

---

## 1. Design Tokens (`app/src/main/java/com/example/ui/design/DesignTokens.kt`)

### Spacing (`DesignSpacing`)
- `xs = 4.dp`, `sm = 8.dp`, `md = 12.dp`, `lg = 16.dp`, `xl = 24.dp`, `xxl = 32.dp`, `xxxl = 48.dp`
- `screenMargin = 16.dp` horizontal screen inset, content constrained to `DesignTouch.maxContentWidth = 600.dp` for tablets/foldables.

### Corner Radii (`DesignRadius`)
- Cards: `16.dp`
- Buttons & inputs: `14.dp`
- Chips & pills: `999.dp` (full capsule)
- Dialogs & bottom sheets: `28.dp`
- Floating bottom bars: `20.dp`

### Elevations (`DesignElevation`)
- `level0 = 0.dp`, `level1 = 1.dp`, `level3 = 3.dp`, `level6 = 6.dp`

### Touch Targets (`DesignTouch`)
- Minimum touch target across all interactive controls: `48.dp`
- Running-Trip Focus Mode giant action buttons (`isGiant = true`): `72.dp` height, spaced by `16.dp`

### Motion (`DesignMotion` & `LocalMotionPolicy`)
- `MICRO_MS = 120` (button press `0.97f` scale)
- `STANDARD_MS = 250`, `SCREEN_TRANSITION_MS = 300`, `SUCCESS_CHECK_MS = 400`, `SHIMMER_MS = 1200`
- Respects Android `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` (`LocalMotionPolicy.current.reduceMotion`) across screen transitions, press scales, shimmer skeletons, and hero completion check animations.
- Zero continuous pulse or shimmer animations during active Running-Trip Focus Mode.

---

## 2. Color & Typography (`app/src/main/java/com/example/ui/theme/`)

- **Color (`Color.kt` & `Theme.kt`):** Clean Material 3 daylight/dark color schemes paired with high-contrast semantic tokens in `LocalTransportColors` (`Success`, `Warning`, `Info`, plus high-contrast dark surfaces for sunlight & cab readability). Dynamic color stays opt-in/compatible; semantic tokens preserve WCAG AA legibility.
- **Typography (`Type.kt` & `AppStrings.kt`):**
  - Scale: `28.sp` Title (`headlineLarge`), `22.sp` Bus/Screen Name (`headlineMedium`), `18.sp` Section Subtitle (`titleMedium`), `16.sp` Body (`bodyLarge`), `14.sp` Supporting (`bodyMedium`), `12.sp` Caption (`bodySmall`).
  - **Hindi / Devanagari (`isHindi = true`):** `transportTypography(isHindi = true)` automatically applies `lineHeight >= 1.4x` fontSize across every text style to prevent Devanagari matra/vowel clipping.
  - **Language Toggle Exclusivity:** Default is `AppLanguage.SYSTEM`. Language chips (`lang_system`, `lang_english`, `lang_hindi`) live **only** inside `SettingsScreen.kt` (never in `AppTopBar` or other screens).

---

## 3. Shared Component Library (`app/src/main/java/com/example/ui/design/`)

- **Bars & Scaffolds (`AppBarsAndScaffolds.kt`):** `AppTopBar` (title, optional subtitle, optional back button, Demo chip only — no language toggle or plan badge), `ScreenScaffold`, `FloatingActionBar`.
- **Buttons (`DesignButtons.kt`):** `PrimaryButton`, `SecondaryButton`, `TextActionButton`, `DestructiveButton` (all enforcing `>= 48.dp` touch targets, `72.dp` when `isGiant = true`, loading spinner lock, and press-scale micro-interaction).
- **Dialogs & Sheets (`DialogsAndSheets.kt`):** `AppDialog`, `ConfirmDialog` (destructive variant requires explicit warning sentence + `"End trip"`-style verb label), `AppBottomSheet`.
- **Cards & States (`DesignCardsAndLists.kt`):** `InfoCard`, `StatCard`, `StatusChip` (pill max 1–2 short words), `SectionHeader`, `ListItemRow`, `Avatar` (initials fallback), `FormField` (inline error helper), `EmptyState`, `ErrorState` (plain calm summary + expandable `"More info"` diagnostic code), `Skeleton` (loading shimmer honoring `reduceMotion`), `OfflineBanner`.

---

## 4. 5-Tab Navigation & Running-Trip Focus Mode (`TransportNavigation.kt`, `MainActivity.kt`, `RunningTripScreen.kt`)

- **5 Main Tabs (`TransportFiveTabBottomBar`):**
  1. **Home** (`AppRoutes.HOME`): Vehicle overview, compliance dates, live sync status, and quick links.
  2. **Trip** (`AppRoutes.TRIP_HUB`): Shift selection and trip launch (switches directly to active Running-Trip Focus Mode when running).
  3. **Children** (`AppRoutes.STUDENTS`): Assigned students directory (and quick link to Boarding).
  4. **History** (`AppRoutes.TRIP_HISTORY`): 7-day trip history grouped by IST date.
  5. **Settings** (`AppRoutes.SETTINGS`): Grouped into 6 sections (`Driver Profile`, `App Preferences` with Language/Theme/Vibration/App Lock, `Organisation & Vehicle`, `Sync & Diagnostics`, `Policies & Licences`, and `Account Actions`).
- **Running-Trip Focus Mode (`RunningTripScreen`):**
  - Hides the 5-tab bottom bar and all ad banners (`TransportAdsPolicy` remains untouched).
  - Status & elapsed duration card + high-contrast **Next Stop** hero card (`stopName`, planned time, child count, waiting/boarded progress).
  - Bottom `FloatingActionBar` holds two **`72.dp`** giant buttons spaced **`16.dp`** apart (`Boarded` / `End trip`), automatically stacking vertically on narrow/large-font configurations (`maxWidth < 300.dp || fontScale >= 1.65f`).
  - On `FREE` / `OVER_LIMIT` manual vehicles, displays an extra giant `72.dp` **`Arrived at stop`** button on the Next Stop hero card.

---

## 5. Single-Channel Feedback & Optional Haptics (`FeedbackHost.kt`, `UiPreferencesStore.kt`, `DriverPreferences.kt`)

- `FeedbackController` + `FeedbackHost` mounted once at the root in `MainActivity.kt` ensures at most **one** banner or undo snackbar is displayed at any instant (new messages immediately replace previous ones).
- During Running-Trip Focus Mode (`isTripRunning = true`), non-critical routine info messages (`isCritical = false`) are suppressed; critical confirmations/errors/undos render with elevated `titleMedium` typography.
- **Vibration Feedback Preference:** Stored in `DriverPreferences` (`vibration_feedback_enabled`, default `true`), toggled in `SettingsScreen`, and dispatched strictly via Jetpack Compose `LocalHapticFeedback` (zero `android.permission.VIBRATE` manifest permission needed).
