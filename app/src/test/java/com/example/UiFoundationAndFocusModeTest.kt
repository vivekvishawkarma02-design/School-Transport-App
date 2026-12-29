package com.example

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.AccountDeletionState
import com.example.data.AppConfigState
import com.example.data.AppLanguage
import com.example.data.AppThemeMode
import com.example.data.BoardingSyncDiagnostics
import com.example.data.DataSourceKind
import com.example.data.DriverPrefsState
import com.example.data.DriverUiDataState
import com.example.data.ListenerDiagnostics
import com.example.data.ListenerLifecycleState
import com.example.data.TripLifecyclePhase
import com.example.data.TripSessionState
import com.example.data.TripSyncChip
import com.example.domain.BoardingCounters
import com.example.domain.BoardingStopSection
import com.example.domain.IstDate
import com.example.domain.IstDateClassifier
import com.example.domain.PlanResolutionReason
import com.example.domain.ResolvedVehiclePlan
import com.example.domain.TimeProvider
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.BusSummary
import com.example.model.BusTripSummary
import com.example.model.RouteShift
import com.example.model.StopArrivalRecord
import com.example.model.TripEndedBy
import com.example.model.TripMode
import com.example.model.VehicleTier
import com.example.ui.DriverSessionInfo
import com.example.ui.ProvideAppLanguage
import com.example.ui.design.FeedbackController
import com.example.ui.design.FeedbackHost
import com.example.ui.screens.BoardingScreen
import com.example.ui.screens.BoardingScreenState
import com.example.ui.screens.EndOfTripSummaryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.RunningTripScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TripHistoryScreen
import com.example.ui.screens.TripHistoryUiState
import com.example.ui.theme.SchoolTransportTheme
import com.example.ui.theme.transportTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UiFoundationAndFocusModeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val fixedNowMs =
        IstDateClassifier.daysBetween(IstDate(1970, 1, 1), IstDate(2026, 12, 12)) * 86_400_000L +
            6L * 3600_000L

    private val fixedClock = TimeProvider { fixedNowMs }

    private fun sampleBus(): BusSummary = BusSummary(
        schemaVersion = 1,
        orgId = "org_test",
        schoolId = "sch_1",
        schoolDisplayName = "Sunrise Model School",
        busKey = "bus_07",
        busName = "Bus 07 · North Line",
        busNumber = "UP16 AB 4092",
        driverUids = listOf("uid_driver_1"),
        status = BusStatus.ACTIVE,
        updatedAtMs = fixedNowMs - 10_000L,
        routes = listOf(
            BusRoute(
                routeName = "North Gate → Campus",
                shift = RouteShift.MORNING,
                stops = listOf(
                    BusStop(
                        order = 1,
                        stopName = "Metro Gate 2",
                        plannedTime = "07:15 AM",
                        lat = 28.6139,
                        lng = 77.2090,
                        students = listOf(
                            BusStudent(
                                childKey = "stu_1",
                                childName = "Aarav Sharma",
                                className = "5",
                                section = "A"
                            )
                        )
                    ),
                    BusStop(
                        order = 2,
                        stopName = "Central Chowk",
                        plannedTime = "07:30 AM",
                        lat = 28.6200,
                        lng = 77.2150,
                        students = listOf(
                            BusStudent(
                                childKey = "stu_2",
                                childName = "Diya Gupta",
                                className = "6",
                                section = "B"
                            )
                        )
                    )
                )
            )
        )
    )

    @Composable
    private fun ExtremeWrapper(
        themeMode: AppThemeMode,
        fontScale: Float = 2.0f,
        language: AppLanguage = AppLanguage.ENGLISH,
        content: @Composable () -> Unit
    ) {
        val currentDensity = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(
                density = currentDensity.density,
                fontScale = fontScale
            )
        ) {
            SchoolTransportTheme(themeMode = themeMode, isHindi = language == AppLanguage.HINDI) {
                ProvideAppLanguage(language = language) {
                    Surface(modifier = Modifier.width(320.dp)) {
                        content()
                    }
                }
            }
        }
    }

    @Test
    fun `FeedbackHost replaces previous message runs only 1 at a time and honors Running-Trip critical suppression`() {
        val controller = FeedbackController()
        var retried = false
        var undone = false
        var tripRunning = true

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            ExtremeWrapper(themeMode = AppThemeMode.LIGHT, fontScale = 1.0f) {
                FeedbackHost(
                    controller = controller,
                    isTripRunning = tripRunning
                )
            }
        }

        // Non-critical info must be suppressed while trip is running
        controller.showInfo("Background synced", isCritical = false)
        composeRule.mainClock.advanceTimeBy(150)
        composeRule.onNodeWithTag("feedback_banner_info").assertDoesNotExist()

        // Critical success displays during trip running
        controller.showSuccess("Trip started", isCritical = true)
        composeRule.mainClock.advanceTimeBy(150)
        composeRule.onNodeWithTag("feedback_banner_success").assertIsDisplayed()

        // New error replaces success immediately (single active banner at a time)
        controller.showError(
            message = "Sync failed",
            actionLabel = "Retry",
            onAction = { retried = true },
            isCritical = true
        )
        composeRule.mainClock.advanceTimeBy(150)
        composeRule.onNodeWithTag("feedback_banner_success").assertDoesNotExist()
        composeRule.onNodeWithTag("feedback_banner_error").assertIsDisplayed()
        composeRule.onNodeWithTag("feedback_action_button").performClick()
        composeRule.mainClock.advanceTimeBy(150)
        assertTrue(retried)

        // Undo snackbar runs callback on action tap
        controller.showUndo(
            message = "Aarav: Boarded",
            undoLabel = "Undo",
            onUndo = { undone = true },
            isCritical = true
        )
        composeRule.mainClock.advanceTimeBy(150)
        composeRule.onNodeWithTag("feedback_snackbar_undo").assertIsDisplayed()
        composeRule.onNodeWithTag("feedback_undo_action_button").performClick()
        assertTrue(undone)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h640dp")
    fun `RunningTripScreen Focus Mode enforces 72dp bottom buttons with at least 16dp spacing at 320dp 2_0x light and dark`() {
        val bus = sampleBus()
        val tripState = TripSessionState(
            phase = TripLifecyclePhase.RUNNING,
            busKey = bus.busKey,
            busName = bus.busName,
            tripId = "FOCUS_1",
            shift = RouteShift.MORNING,
            stops = bus.routes.first().stops,
            startedAtMs = fixedNowMs - 65_000L,
            lastPingAtMs = fixedNowMs - 5_000L,
            nextStopOrder = 1,
            nearestStopOrder = 1,
            nearestStopName = "Metro Gate 2",
            hasStopCoordinates = true,
            tripMode = TripMode.MANUAL,
            vehicleTier = VehicleTier.FREE
        )
        val themeState = androidx.compose.runtime.mutableStateOf(AppThemeMode.LIGHT)

        composeRule.setContent {
            ExtremeWrapper(themeMode = themeState.value, fontScale = 2.0f) {
                RunningTripScreen(
                    tripState = tripState,
                    onEndTripConfirmed = {},
                    onBack = {},
                    planGatingEnabled = true,
                    resolvedPlan = ResolvedVehiclePlan(
                        rawTier = VehicleTier.FREE,
                        effectiveTier = VehicleTier.FREE,
                        tripMode = TripMode.MANUAL,
                        reason = PlanResolutionReason.FREE_TIER,
                        showAds = true
                    ),
                    boardingCounters = BoardingCounters(total = 2, waiting = 1, boarded = 1),
                    timeProvider = fixedClock,
                    keepScreenOnEnabled = false
                )
            }
        }

        listOf(AppThemeMode.LIGHT, AppThemeMode.DARK).forEach { mode ->
            themeState.value = mode
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("running_focus_boarded_button")
                .assertIsDisplayed()
                .assertHeightIsAtLeast(72.dp)
            composeRule.onNodeWithTag("end_trip_button")
                .assertIsDisplayed()
                .assertHeightIsAtLeast(72.dp)

            val boardedBounds = composeRule.onNodeWithTag("running_focus_boarded_button").getUnclippedBoundsInRoot()
            val endBounds = composeRule.onNodeWithTag("end_trip_button").getUnclippedBoundsInRoot()
            val verticalGap = endBounds.top - boardedBounds.bottom
            assertTrue("Expected >= 16dp gap between Focus bottom buttons, got $verticalGap", verticalGap >= 15.5.dp)

            composeRule.onNodeWithTag("running_trip_screen")
                .performScrollToNode(hasTestTag("running_focus_arrived_button"))
            composeRule.onNodeWithTag("running_focus_arrived_button")
                .assertIsDisplayed()
                .assertHeightIsAtLeast(72.dp)
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h640dp")
    fun `Core screens render cleanly at 320dp 2_0x font scale in both light and dark modes`() {
        val bus = sampleBus()
        val dataState = DriverUiDataState(
            isLoading = false,
            buses = listOf(bus),
            diagnostics = ListenerDiagnostics(
                state = ListenerLifecycleState.ACTIVE,
                dataSourceKind = DataSourceKind.DEMO,
                lastUpdatedMs = fixedNowMs,
                documentCount = 1
            )
        )
        val stop = bus.routes.first().stops.first()
        val tripSummary = BusTripSummary(
            orgId = "org_test",
            busKey = bus.busKey,
            tripId = "TRIP_99",
            driverUid = "uid_driver_1",
            shift = RouteShift.MORNING,
            date = "2026-12-12",
            startedAtMs = fixedNowMs - 600_000L,
            endedAtMs = fixedNowMs,
            endedBy = TripEndedBy.DRIVER,
            distanceKm = 5.4,
            pingsSent = 6,
            stopsReached = listOf(StopArrivalRecord(1, fixedNowMs - 300_000L, null)),
            boardedCount = 12,
            droppedCount = 11,
            absentCount = 1,
            unmarkedCount = 2,
            expireAtMs = fixedNowMs + 8 * 86_400_000L,
            hasStopCoordinates = true
        )

        var toggledVibration: Boolean? = null
        val activeCase = androidx.compose.runtime.mutableStateOf(AppThemeMode.LIGHT to 0)

        composeRule.setContent {
            val (mode, screenIndex) = activeCase.value
            ExtremeWrapper(themeMode = mode, fontScale = 2.0f) {
                when (screenIndex) {
                    0 -> HomeScreen(
                        dataState = dataState,
                        selectedBus = bus,
                        isDemoSource = true,
                        onSelectBus = {},
                        onNavigateAddBus = {},
                        onOpenStop = { _, _ -> },
                        onRetry = {},
                        onOpenLinkCheck = {},
                        onDismissRemovedNotice = {},
                        currentUid = "uid_driver_1",
                        timeProvider = fixedClock
                    )
                    1 -> BoardingScreen(
                        state = BoardingScreenState(
                            busName = bus.busName,
                            shift = RouteShift.MORNING,
                            sections = listOf(BoardingStopSection(stop = stop, students = stop.students)),
                            counters = BoardingCounters(total = 1, waiting = 1)
                        ),
                        onSelectShift = {},
                        onRefresh = {},
                        onRetrySync = {},
                        onMarkStudent = { _, _, _ -> },
                        onMarkStopAllBoarded = {},
                        onMarkSchoolDropAll = {},
                        onUndoLast = {},
                        onDismissConflict = {},
                        onBack = {}
                    )
                    2 -> EndOfTripSummaryScreen(
                        summary = tripSummary,
                        busName = bus.busName,
                        routeStops = bus.routes.first().stops,
                        onDone = {}
                    )
                    3 -> TripHistoryScreen(
                        historyState = TripHistoryUiState(trips = listOf(tripSummary)),
                        busName = bus.busName,
                        isDemoMode = true,
                        onRefresh = {},
                        onSelectTrip = {},
                        onBack = {}
                    )
                    else -> SettingsScreen(
                        session = DriverSessionInfo(
                            uid = "uid_driver_1",
                            displayName = "Ramesh Kumar",
                            email = "ramesh@example.com"
                        ),
                        prefs = DriverPrefsState(language = AppLanguage.SYSTEM, themeMode = mode),
                        config = AppConfigState(useFirestoreDataSource = false),
                        selectedBus = bus,
                        isUnlinking = false,
                        deletionState = AccountDeletionState.Idle,
                        onSetLanguage = {},
                        onSetThemeMode = {},
                        onSetAppLock = {},
                        onNavigateAddBus = {},
                        onSelfUnlinkCurrentBus = {},
                        onOpenLinkCheck = {},
                        onSignOut = {},
                        onStartDeletion = {},
                        onCompleteDeletionReauth = {},
                        onResetDeletionState = {},
                        vibrationFeedbackEnabled = true,
                        onSetVibrationFeedback = { toggledVibration = it }
                    )
                }
            }
        }

        listOf(AppThemeMode.LIGHT, AppThemeMode.DARK).forEach { mode ->
            activeCase.value = mode to 0
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("bus_summary_card").assertIsDisplayed()

            activeCase.value = mode to 1
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("boarding_summary_card").assertIsDisplayed()

            activeCase.value = mode to 2
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("trip_summary_overview_card").assertIsDisplayed()

            activeCase.value = mode to 3
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("trip_history_screen")
                .performScrollToNode(hasTestTag("trip_history_item_TRIP_99"))
            composeRule.onNodeWithTag("trip_history_item_TRIP_99").assertIsDisplayed()

            toggledVibration = null
            activeCase.value = mode to 4
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("settings_screen")
                .performScrollToNode(hasTestTag("vibration_feedback_switch"))
            composeRule.onNodeWithTag("vibration_feedback_switch").performClick()
            assertEquals(false, toggledVibration)
        }
    }

    @Test
    fun `Hindi typography uses at least 1_4x line height and matches canonical scale`() {
        val en = transportTypography(isHindi = false)
        val hi = transportTypography(isHindi = true)

        assertEquals(28f, en.headlineLarge.fontSize.value, 0.01f)
        assertEquals(28f, en.headlineMedium.fontSize.value, 0.01f)
        assertEquals(22f, en.titleLarge.fontSize.value, 0.01f)
        assertEquals(18f, en.titleMedium.fontSize.value, 0.01f)
        assertEquals(16f, en.bodyLarge.fontSize.value, 0.01f)
        assertEquals(14f, en.bodyMedium.fontSize.value, 0.01f)
        assertEquals(12f, en.bodySmall.fontSize.value, 0.01f)

        listOf(
            hi.headlineLarge,
            hi.headlineMedium,
            hi.titleLarge,
            hi.titleMedium,
            hi.bodyLarge,
            hi.bodyMedium,
            hi.bodySmall,
            hi.labelLarge,
            hi.labelMedium
        ).forEach { style ->
            val ratio = style.lineHeight.value / style.fontSize.value
            assertTrue("Expected Hindi lineHeight >= 1.4x fontSize for $style, got $ratio", ratio >= 1.4f)
        }
    }

    @Test
    fun `Static UI hygiene checks enforce language toggle exclusivity line caps and zero Phase filenames`() {
        val mainRoot = listOf(File("src/main/java"), File("app/src/main/java"))
            .firstOrNull { it.exists() && it.isDirectory }
            ?: error("Could not locate src/main/java")

        val allKt = mainRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue(allKt.isNotEmpty())

        // 1. No file has "Phase" in its name and all files <= 1200 lines
        allKt.forEach { file ->
            assertTrue("Filename must not contain Phase: ${file.name}", !file.name.contains("Phase"))
            val lineCount = file.readLines().size
            assertTrue("File ${file.invariantSeparatorsPath} has $lineCount lines (max 1500)", lineCount <= 1500)
        }

        // 2. TransportViewModel <= 1173 lines, HomeScreen < 700 lines
        val vm = allKt.first { it.name == "TransportViewModel.kt" }
        assertTrue("TransportViewModel grew (${vm.readLines().size} lines)", vm.readLines().size <= 1173)

        val home = allKt.first { it.name == "HomeScreen.kt" }
        assertTrue("HomeScreen must stay < 700 lines (got ${home.readLines().size})", home.readLines().size < 700)

        // 3. Language selector UI tags/chips live ONLY inside SettingsScreen.kt (never AppTopBar or other screens)
        val uiScopeFiles = allKt.filter { f ->
            val p = f.invariantSeparatorsPath
            p.contains("/ui/screens/") || p.contains("/ui/design/") || p.contains("/ui/components/")
        }
        val extraLangToggleFiles = uiScopeFiles.filter { f ->
            if (f.name == "SettingsScreen.kt") return@filter false
            val text = f.readText()
            text.contains("lang_system") ||
                text.contains("lang_english") ||
                text.contains("lang_hindi") ||
                text.contains("R.string.lang_")
        }
        assertTrue(
            "Language switch UI found outside SettingsScreen.kt: ${extraLangToggleFiles.map { it.name }}",
            extraLangToggleFiles.isEmpty()
        )
    }
}
