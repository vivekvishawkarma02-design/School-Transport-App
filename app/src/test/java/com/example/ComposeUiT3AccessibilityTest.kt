package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.AccountDeletionState
import com.example.data.AppConfigState
import com.example.data.AppLanguage
import com.example.data.AppThemeMode
import com.example.data.DataSourceKind
import com.example.data.DriverPrefsState
import com.example.data.DriverUiDataState
import com.example.data.ListenerDiagnostics
import com.example.data.ListenerLifecycleState
import com.example.data.PersistedActiveTrip
import com.example.domain.BoardingCounters
import com.example.domain.BoardingStopSection
import com.example.domain.IstDate
import com.example.domain.IstDateClassifier
import com.example.domain.TimeProvider
import com.example.model.BusLiveStatusCode
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.BusSummary
import com.example.model.RouteShift
import com.example.model.TripMode
import com.example.ui.DriverSessionInfo
import com.example.ui.ProvideAppLanguage
import com.example.ui.components.RoutesSection
import com.example.ui.components.TripLiveStatusSelector
import com.example.ui.components.TripRecoveryCard
import com.example.ui.design.MainNavTab
import com.example.ui.design.OfflineBanner
import com.example.ui.design.Skeleton
import com.example.ui.design.SkeletonAnimatedKey
import com.example.ui.design.TransportFiveTabBottomBar
import com.example.ui.screens.BoardingScreen
import com.example.ui.screens.BoardingScreenState
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LocalMotionPolicy
import com.example.ui.theme.SchoolTransportTheme
import com.example.ui.theme.TransportMotionPolicy
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ComposeUiT3AccessibilityTest {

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
        schoolDisplayName = "Demo Public School",
        busKey = "bus_07",
        busName = "Bus 07",
        busNumber = "UP16 AB 4092",
        driverUids = listOf("uid_driver_1"),
        status = BusStatus.ACTIVE,
        updatedAtMs = fixedNowMs - 10_000L,
        routes = listOf(
            BusRoute(
                routeName = "North Line",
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
                    )
                )
            )
        )
    )

    private fun sampleDataState(bus: BusSummary): DriverUiDataState = DriverUiDataState(
        isLoading = false,
        buses = listOf(bus),
        diagnostics = ListenerDiagnostics(
            state = ListenerLifecycleState.ACTIVE,
            dataSourceKind = DataSourceKind.DEMO,
            lastUpdatedMs = fixedNowMs,
            documentCount = 1
        )
    )

    private fun sampleBoardingState(bus: BusSummary): BoardingScreenState {
        val stop = bus.routes.first().stops.first()
        return BoardingScreenState(
            busName = bus.busName,
            shift = RouteShift.MORNING,
            sections = listOf(BoardingStopSection(stop = stop, students = stop.students)),
            counters = BoardingCounters(total = 1, waiting = 1)
        )
    }

    @Composable
    private fun HindiCompactWrapper(
        fontScale: Float = 1.5f,
        motionPolicy: TransportMotionPolicy = TransportMotionPolicy(reduceMotion = true),
        content: @Composable () -> Unit
    ) {
        val currentDensity = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density = currentDensity.density, fontScale = fontScale)
        ) {
            SchoolTransportTheme(themeMode = AppThemeMode.LIGHT, isHindi = true) {
                CompositionLocalProvider(LocalMotionPolicy provides motionPolicy) {
                    ProvideAppLanguage(language = AppLanguage.HINDI) {
                        Surface(modifier = Modifier.width(320.dp)) {
                            content()
                        }
                    }
                }
            }
        }
    }

    private fun hasNonBlankStateDescription(): SemanticsMatcher =
        SemanticsMatcher("has non-blank StateDescription") { node ->
            node.config.getOrNull(SemanticsProperties.StateDescription)?.isNotBlank() == true
        }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h640dp")
    fun `Hindi at 1_5x font scale and 320dp displays core actions with at least 48dp touch height`() {
        val bus = sampleBus()
        val dataState = sampleDataState(bus)
        val boardingState = sampleBoardingState(bus)
        val recovery = PersistedActiveTrip(
            orgId = bus.orgId,
            busKey = bus.busKey,
            driverUid = "uid_driver_1",
            tripId = "TRIP_REC_1",
            shift = RouteShift.MORNING,
            startedAtMs = fixedNowMs - 120_000L,
            pingsSent = 3,
            lastPingAtMs = fixedNowMs - 20_000L,
            tripMode = TripMode.GPS
        )
        val activeScreen = mutableStateOf(0)

        composeRule.setContent {
            HindiCompactWrapper(fontScale = 1.5f) {
                when (activeScreen.value) {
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
                        state = boardingState,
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
                    2 -> TripRecoveryCard(
                        recovery = recovery,
                        onRecoverInterruptedTrip = {},
                        onResumeInterruptedTrip = {},
                        busName = bus.busName
                    )
                    else -> SettingsScreen(
                        session = DriverSessionInfo(
                            uid = "uid_driver_1",
                            displayName = "Ramesh Kumar",
                            email = "ramesh@example.com"
                        ),
                        prefs = DriverPrefsState(language = AppLanguage.HINDI, themeMode = AppThemeMode.LIGHT),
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
                        onSetVibrationFeedback = {}
                    )
                }
            }
        }

        // Home
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_screen").performScrollToNode(hasTestTag("start_trip_button"))
        composeRule.onNodeWithTag("start_trip_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)

        // Boarding
        activeScreen.value = 1
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("boarding_screen").performScrollToNode(hasTestTag("boarding_primary_btn_stu_1"))
        composeRule.onNodeWithTag("boarding_primary_btn_stu_1")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)

        // Trip recovery card
        activeScreen.value = 2
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("resume_trip_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("recover_end_trip_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)

        // Settings
        activeScreen.value = 3
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("vibration_feedback_switch"))
        composeRule.onNodeWithTag("vibration_feedback_switch")
            .assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h780dp")
    fun `TalkBack roles state descriptions and polite live regions are exposed on key controls`() {
        val bus = sampleBus()
        val boardingState = sampleBoardingState(bus)
        val activeCase = mutableStateOf(0)

        composeRule.setContent {
            HindiCompactWrapper(fontScale = 1.0f) {
                when (activeCase.value) {
                    0 -> Column {
                        TransportFiveTabBottomBar(
                            selectedTab = MainNavTab.HOME,
                            isTripActive = false,
                            onSelectTab = {}
                        )
                        OfflineBanner(
                            isVisible = true,
                            modifier = Modifier.testTag("test_offline_banner")
                        )
                    }
                    1 -> SettingsScreen(
                        session = DriverSessionInfo(
                            uid = "uid_driver_1",
                            displayName = "Ramesh Kumar",
                            email = "ramesh@example.com"
                        ),
                        prefs = DriverPrefsState(language = AppLanguage.HINDI, themeMode = AppThemeMode.LIGHT),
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
                        onSetVibrationFeedback = {}
                    )
                    2 -> BoardingScreen(
                        state = boardingState,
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
                    else -> Column {
                        RoutesSection(
                            routes = bus.routes,
                            onOpenStop = { _, _ -> }
                        )
                        TripLiveStatusSelector(
                            selectedStatus = BusLiveStatusCode.RUNNING,
                            selectedNote = null,
                            onSelectStatus = { _, _ -> }
                        )
                    }
                }
            }
        }

        // Bottom bar tab + OfflineBanner live region
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_home")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assert(hasNonBlankStateDescription())
        composeRule.onNodeWithTag("test_offline_banner")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))

        // Settings switch
        activeCase.value = 1
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("vibration_feedback_switch"))
        composeRule.onNodeWithTag("vibration_feedback_switch")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assert(hasNonBlankStateDescription())

        // Boarding status pill
        activeCase.value = 2
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("boarding_screen").performScrollToNode(hasTestTag("boarding_status_pill_stu_1"))
        composeRule.onNodeWithTag("boarding_status_pill_stu_1", useUnmergedTree = true)
            .assert(hasNonBlankStateDescription())

        // Routes shift tab + TripLiveStatusSelector
        activeCase.value = 3
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("shift_tab_0")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assert(hasNonBlankStateDescription())
        composeRule.onNodeWithTag("trip_live_status_announcement")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        composeRule.onNodeWithTag("trip_status_btn_running")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assert(hasNonBlankStateDescription())
    }

    @Test
    fun `Skeleton stays static when reduced motion is enabled`() {
        composeRule.setContent {
            HindiCompactWrapper(
                fontScale = 1.0f,
                motionPolicy = TransportMotionPolicy(reduceMotion = true, isLowRamDevice = false)
            ) {
                Skeleton(height = 16.dp, modifier = Modifier.testTag("test_skeleton"))
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("test_skeleton")
            .assert(SemanticsMatcher.expectValue(SkeletonAnimatedKey, false))
    }

    @Test
    fun `Skeleton animates when reduced motion is off and device is not low RAM`() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            HindiCompactWrapper(
                fontScale = 1.0f,
                motionPolicy = TransportMotionPolicy(reduceMotion = false, isLowRamDevice = false)
            ) {
                Skeleton(height = 16.dp, modifier = Modifier.testTag("test_skeleton"))
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithTag("test_skeleton")
            .assert(SemanticsMatcher.expectValue(SkeletonAnimatedKey, true))
    }
}
