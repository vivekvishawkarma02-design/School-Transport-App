# Accessibility Checklist — School Transport

This checklist covers TalkBack, touch targets, color contrast, motion, and font-scaling standards for the School Transport driver app (`com.vivek.schooltransport`).

## 1. TalkBack & Content Descriptions
- Every meaningful icon (warnings, errors, info notices, offline state, GPS/location/notification prompts, battery tip, app lock, blocked state, sync status indicators) has a localized single-language `contentDescription` from `res/values/strings.xml` and `res/values-hi/strings.xml`.
- Purely decorative icons placed adjacent to visible text use `contentDescription = null // decorative` (or `/* decorative */`).
- Boarding row sync symbols (`⏳`, `!`) announce localized upload status (`cd_sync_pending`, `cd_sync_failed`).
- Student/driver `Avatar` photos use the person's name as `contentDescription`.

## 2. Touch Targets & Interactive Roles
- All tappable controls (buttons, icon buttons, filter chips, tabs, list rows, expanders, clickable links) are at least **48 dp** tall/wide (`DesignTouch.minTarget`).
- Running-trip primary and status buttons are at least **72 dp** tall with **16 dp** spacing (`DesignTouch.runningTripButtonHeight`, `DesignTouch.runningTripButtonSpacing`).
- Explicit semantic `Role` is applied where not inferred (`Role.Button` on clickable cards/rows/links, `Role.Tab` on bottom navigation and shift tabs, `Role.Switch` on settings toggles, `Role.RadioButton` on live trip status tiles).
- Dynamic controls expose localized `stateDescription`:
  - Switches: On / Off (`a11y_state_on`, `a11y_state_off`).
  - Tabs, filter chips, and status tiles: Selected / Not selected (`a11y_state_selected`, `a11y_state_not_selected`), plus active-trip badge (`a11y_trip_active_badge`) on bottom nav.
  - Expandable sections (`ErrorState` "More info", `LinkCheckScreen` masked errors): Expanded / Collapsed (`a11y_state_expanded`, `a11y_state_collapsed`).
  - Boarding status pills: current localized status label.

## 3. Reading Order, Headings & Grouping
- `ScreenScaffold` and `AppTopBar` define traversal groups so screen titles (`traversalIndex = -2f`) are read first, followed by primary actions (`traversalIndex = -1f`, e.g. Start/View trip on Home, floating action bar / manual Arrived button on Running Trip, Drop all or first student action on Boarding).
- Screen titles, section headers (`SectionHeader`), card headings, dialog titles, and bottom-sheet titles set `semantics { heading() }` for TalkBack heading navigation.
- Single-item summary cards (`StatCard`, `StatusChip`, `StatusPill`, `StopRowItem`, `StudentReadOnlyCard`, `RunningStopRow`, trip history cards, vehicle/driver check rows, pending school request rows) merge descendants so TalkBack reads them as one coherent unit without swallowing independent action buttons.

## 4. Live Regions
- `OfflineBanner`, `TopSuccessBanner`, boarding undo banner, and the `TripLiveStatusSelector` current-status line use `LiveRegionMode.Polite`.
- `FeedbackHost` uses `LiveRegionMode.Polite` for `INFO` / `SUCCESS` / `UNDO` and `LiveRegionMode.Assertive` for `ERROR`.

## 5. Color Contrast & Flat Tonal Surfaces
- All `StatusChip` tones (`SUCCESS`, `WARNING`, `ERROR`, `INFO`, `NEUTRAL`) and foreground/background pairs across light and dark themes meet **WCAG 2.1 AA >= 4.5:1** contrast (verified by automated unit test).
- Screens, cards, and placeholders use flat tonal Material 3 colors (zero gradients / `Brush.*`).
- Trip-recovery and expired-plan banners use solid tonal containers (`errorContainer` / `onErrorContainer`) for outdoor legibility.

## 6. Motion & Reduced Motion
- `Skeleton` loading placeholders use a flat tonal alpha pulse (`0.55 <-> 0.85`, `1200 ms`, reversed).
- When system animations are off (`LocalMotionPolicy.current.reduceMotion`) or shimmer is disabled, `Skeleton` renders a static flat placeholder (`SkeletonAnimatedKey == false`), and `LogoLoadingCard` / `AnimatedVisibility` / press-scale animations stop.

## 7. Font Scaling & Narrow Screens
- Tested on narrow `320 dp` viewports in Hindi at `1.3x` and `1.5x` (and Running Trip up to `2.0x`).
- Filter chip rows use `FlowRow` and allow 2-line labels with ellipsis instead of clipping.
- Header rows, stat pairs, quick-action buttons, boarding student action buttons, `DiagRow`, and Settings legal rows stack vertically at larger font scales (`>= 1.3f` / `>= 1.4f` / `>= 1.5f`).
- Dialog bodies (`ConfirmDialog`, unmarked-students dialog, open-source licenses dialog) scroll vertically so action buttons stay reachable.

## 8. Language & Universal Copy
- Every label is single-language (resolved from Settings or phone locale — never mixed "Hindi / English" in one label), with full key parity between `values/strings.xml` and `values-hi/strings.xml`.
- Language selection exists only in Settings.
- Error, empty, and offline states are calm, blame-free, and hide raw diagnostic codes behind the expandable "More info" section in `ErrorState`, with a direct "Report a problem" entry.

## 9. Manual Pre-Release Verification
1. Enable TalkBack on a physical device and step through **Home**, **Running Trip**, **Boarding**, **Settings**, and **Link Check**; verify title-first focus, heading jumps, and live-region announcements when toggling airplane mode or live trip status.
2. Set device language to Hindi and font size to Largest (`1.5x`–`2.0x`); verify no clipped buttons or overlapping rows on Home, Boarding, Settings, and the Interrupted Trip recovery card.
3. Enable Android **Remove animations** and confirm loading skeletons render statically without pulsing.
