package com.example

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.AppConfigState
import com.example.data.AppLanguage
import com.example.data.AppThemeMode
import com.example.data.BoardingSyncDiagnostics
import com.example.data.DriverAccessState
import com.example.data.DriverUiDataState
import com.example.data.MaskedErrorDiagnosticsStore
import com.example.data.TripHistoryDiagnostics
import com.example.domain.LinkErrorCode
import com.example.model.BusStatus
import com.example.model.BusSummary
import com.example.model.BusTripSummary
import com.example.model.JoinApprovalState
import com.example.model.RouteShift
import com.example.model.TripEndedBy
import com.example.ui.DriverSessionInfo
import com.example.ui.OrgJoinUiState
import com.example.ui.ProvideAppLanguage
import com.example.ui.components.LocalReportProblemOpener
import com.example.ui.components.LogoLoadingCard
import com.example.ui.screens.AllStudentsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BoardingScreen
import com.example.ui.screens.BoardingScreenState
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LinkCheckScreen
import com.example.ui.screens.TripHistoryScreen
import com.example.ui.screens.TripHistoryUiState
import com.example.ui.theme.LocalMotionPolicy
import com.example.ui.theme.SchoolTransportTheme
import com.example.ui.theme.TransportMotionPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h640dp")
class ComposeT10ScreenStatesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun resetDiagnosticsStore() {
        MaskedErrorDiagnosticsStore.clear()
        MaskedErrorDiagnosticsStore.resetMemoryForTest()
    }

    @After
    fun clearDiagnosticsStore() {
        MaskedErrorDiagnosticsStore.clear()
        MaskedErrorDiagnosticsStore.resetMemoryForTest()
    }

    private fun hasHeading(): SemanticsMatcher =
        SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    private fun isPoliteLiveRegion(): SemanticsMatcher =
        SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)

    private fun assertMinTouchTarget(tag: String) {
        composeRule.onNodeWithTag(tag)
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
    }

    private fun emptyBus(): BusSummary = BusSummary(
        schemaVersion = 1,
        orgId = "org_1",
        busKey = "bus_07",
        busName = "Bus 07",
        driverUids = listOf("uid_driver"),
        status = BusStatus.ACTIVE,
        routes = emptyList()
    )

    private fun sampleTrip(): BusTripSummary = BusTripSummary(
        orgId = "org_1",
        busKey = "bus_07",
        tripId = "HIST_1",
        driverUid = "uid_driver",
        shift = RouteShift.MORNING,
        date = "2026-12-18",
        startedAtMs = 1_700_000_000_000L,
        endedAtMs = 1_700_001_800_000L,
        endedBy = TripEndedBy.DRIVER,
        distanceKm = 6.2,
        pingsSent = 10,
        stopsReached = emptyList(),
        boardedCount = 8,
        droppedCount = 8,
        absentCount = 0,
        expireAtMs = 1_700_693_000_000L
    )

    @Composable
    private fun HindiCompactWrapper(
        onOpenReport: () -> Unit = {},
        content: @Composable () -> Unit
    ) {
        val baseDensity = LocalDensity.current
        SchoolTransportTheme(themeMode = AppThemeMode.LIGHT, isHindi = true) {
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = 1.5f),
                LocalMotionPolicy provides TransportMotionPolicy(reduceMotion = true),
                LocalReportProblemOpener provides onOpenReport
            ) {
                ProvideAppLanguage(language = AppLanguage.HINDI) {
                    Surface(modifier = Modifier.width(320.dp)) {
                        content()
                    }
                }
            }
        }
    }

    @Test
    fun `AllStudents and TripHistory render all new states cleanly at 320dp Hindi 1_5x`() {
        var step by mutableStateOf(0)
        var reportOpenedCount = 0

        composeRule.setContent {
            HindiCompactWrapper(onOpenReport = { reportOpenedCount++ }) {
                when (step) {
                    0 -> AllStudentsScreen(
                        selectedBus = null,
                        isDemoSource = false,
                        onNavigateAddBus = {},
                        isLoading = true,
                        onRetrySync = {}
                    )
                    1 -> AllStudentsScreen(
                        selectedBus = emptyBus(),
                        isDemoSource = false,
                        onNavigateAddBus = {},
                        onRetrySync = {}
                    )
                    2 -> AllStudentsScreen(
                        selectedBus = emptyBus(),
                        isDemoSource = false,
                        onNavigateAddBus = {},
                        errorCode = LinkErrorCode.PERMISSION_DENIED.diagnosticCode,
                        failureCode = LinkErrorCode.PERMISSION_DENIED,
                        onRetrySync = {}
                    )
                    3 -> TripHistoryScreen(
                        historyState = TripHistoryUiState(),
                        busName = "Bus 07",
                        isDemoMode = false,
                        onRefresh = {},
                        onSelectTrip = {}
                    )
                    4 -> TripHistoryScreen(
                        historyState = TripHistoryUiState(
                            trips = listOf(sampleTrip()),
                            isOfflineCachedFallback = true
                        ),
                        busName = "Bus 07",
                        isDemoMode = false,
                        onRefresh = {},
                        onSelectTrip = {}
                    )
                    else -> TripHistoryScreen(
                        historyState = TripHistoryUiState(),
                        busName = "Bus 07",
                        isDemoMode = false,
                        onRefresh = {},
                        onSelectTrip = {},
                        diagnostics = TripHistoryDiagnostics(
                            lastErrorCode = LinkErrorCode.PERMISSION_DENIED.diagnosticCode,
                            isPausedForAccess = true
                        )
                    )
                }
            }
        }

        // 0: AllStudents Loading
        composeRule.onNodeWithTag("all_students_loading_skeleton").assertIsDisplayed()

        // 1: AllStudents Empty (bus has no students)
        composeRule.runOnIdle { step = 1 }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("all_students_screen")
            .performScrollToNode(hasTestTag("all_students_empty_card"))
        composeRule.onNodeWithTag("all_students_empty_card")
            .assertIsDisplayed()
            .assert(hasAnyDescendant(hasHeading()))
        assertMinTouchTarget("all_students_empty_retry_button")

        // 2: AllStudents PermissionDenied
        composeRule.runOnIdle { step = 2 }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("all_students_permission_error_card")
            .assertIsDisplayed()
            .assert(isPoliteLiveRegion())
            .assert(hasAnyDescendant(hasHeading()))
        assertMinTouchTarget("all_students_permission_report_button")
        composeRule.onNodeWithTag("all_students_permission_report_button").performClick()
        assertEquals(1, reportOpenedCount)

        // 3: TripHistory Empty
        composeRule.runOnIdle { step = 3 }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("trip_history_empty_card")
            .assertIsDisplayed()
            .assert(hasAnyDescendant(hasHeading()))
        assertMinTouchTarget("trip_history_empty_retry_button")

        // 4: TripHistory Offline with cache
        composeRule.runOnIdle { step = 4 }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("trip_history_offline_card")
            .assertIsDisplayed()
            .assert(isPoliteLiveRegion())
        assertMinTouchTarget("offline_banner_retry_button")
        composeRule.onNodeWithTag("trip_history_screen")
            .performScrollToNode(hasTestTag("trip_history_item_HIST_1"))
        composeRule.onNodeWithTag("trip_history_item_HIST_1").assertIsDisplayed()

        // 5: TripHistory PermissionDenied
        composeRule.runOnIdle { step = 5 }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("trip_history_permission_error_card")
            .assertIsDisplayed()
            .assert(isPoliteLiveRegion())
            .assert(hasAnyDescendant(hasHeading()))
        assertMinTouchTarget("trip_history_error_report_button")
        composeRule.onNodeWithTag("trip_history_error_report_button").performClick()
        assertEquals(2, reportOpenedCount)
    }

    @Test
    fun `Boarding LinkCheck and Home render new states cleanly at 320dp Hindi 1_5x`() {
        var step by mutableStateOf(0)

        composeRule.setContent {
            HindiCompactWrapper {
                when (step) {
                    0 -> BoardingScreen(
                        state = BoardingScreenState(busName = "Bus 07"),
                        onSelectShift = {},
                        onRefresh = {},
                        onRetrySync = {},
                        onMarkStudent = { _, _, _ -> },
                        onMarkStopAllBoarded = {},
                        onMarkSchoolDropAll = {},
                        onUndoLast = {},
                        onDismissConflict = {},
                        onBack = {},
                        hasActiveOrgMembership = false,
                        approvalState = JoinApprovalState.PENDING,
                        pendingOrgName = "Demo School",
                        onOpenWaitingStatus = {}
                    )
                    1 -> BoardingScreen(
                        state = BoardingScreenState(
                            busName = "Bus 07",
                            isNetworkOnline = false,
                            isDemoMode = false,
                            syncDiagnostics = BoardingSyncDiagnostics(pendingCount = 2)
                        ),
                        onSelectShift = {},
                        onRefresh = {},
                        onRetrySync = {},
                        onMarkStudent = { _, _, _ -> },
                        onMarkStopAllBoarded = {},
                        onMarkSchoolDropAll = {},
                        onUndoLast = {},
                        onDismissConflict = {},
                        onBack = {},
                        hasActiveOrgMembership = true,
                        approvalState = JoinApprovalState.ACTIVE,
                        isAssignedToBus = false,
                        onOpenWaitingStatus = {}
                    )
                    2 -> LinkCheckScreen(
                        session = DriverSessionInfo(uid = "uid_driver_123456"),
                        dataState = DriverUiDataState(),
                        selectedBus = null,
                        config = AppConfigState(useFirestoreDataSource = false),
                        onBack = {},
                        orgJoinState = OrgJoinUiState(),
                        accessState = DriverAccessState()
                    )
                    3 -> HomeScreen(
                        dataState = DriverUiDataState(),
                        selectedBus = null,
                        isDemoSource = false,
                        onSelectBus = {},
                        onNavigateAddBus = {},
                        onOpenStop = { _, _ -> },
                        onRetry = {},
                        onOpenLinkCheck = {},
                        onDismissRemovedNotice = {},
                        hasActiveOrgMembership = true
                    )
                    else -> HomeScreen(
                        dataState = DriverUiDataState(),
                        selectedBus = null,
                        isDemoSource = false,
                        onSelectBus = {},
                        onNavigateAddBus = {},
                        onOpenStop = { _, _ -> },
                        onRetry = {},
                        onOpenLinkCheck = {},
                        onDismissRemovedNotice = {},
                        hasActiveOrgMembership = false,
                        pendingOrgName = "Demo School"
                    )
                }
            }
        }

        // 0: Boarding WaitingApproval (pending school)
        composeRule.onNodeWithTag("boarding_screen")
            .performScrollToNode(hasTestTag("boarding_waiting_approval_card"))
        composeRule.onNodeWithTag("boarding_waiting_approval_card")
            .assertIsDisplayed()
            .assert(hasAnyDescendant(hasHeading()))
        assertMinTouchTarget("boarding_waiting_action_button")

        // 1: Boarding WaitingApproval (unassigned bus) + offline banner
        composeRule.runOnIdle { step = 1 }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("boarding_screen")
            .performScrollToNode(isPoliteLiveRegion())
        assertTrue(composeRule.onAllNodes(isPoliteLiveRegion()).fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithTag("boarding_screen")
            .performScrollToNode(hasTestTag("boarding_waiting_approval_card"))
        composeRule.onNodeWithTag("boarding_waiting_approval_card").assertIsDisplayed()

        // 2: LinkCheck Empty + existing org-join card still present
        composeRule.runOnIdle { step = 2 }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("link_check_screen")
            .performScrollToNode(hasTestTag("link_check_empty_card"))
        composeRule.onNodeWithTag("link_check_empty_card")
            .assertIsDisplayed()
            .assert(hasAnyDescendant(hasHeading()))
        assertMinTouchTarget("link_check_empty_report_button")
        composeRule.onNodeWithTag("link_check_screen")
            .performScrollToNode(hasTestTag("link_check_org_join_card"))
        composeRule.onNodeWithTag("link_check_org_join_card").assertIsDisplayed()

        // 3: Home Empty (no bus linked)
        composeRule.runOnIdle { step = 3 }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("empty_bus_card")
            .performScrollTo()
            .assertIsDisplayed()
            .assert(hasAnyDescendant(hasHeading()))
        assertMinTouchTarget("empty_add_bus_button")

        // 4: Home WaitingApproval (pending school)
        composeRule.runOnIdle { step = 4 }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_join_school_card")
            .performScrollTo()
            .assertIsDisplayed()
            .assert(hasAnyDescendant(hasHeading()))
        assertMinTouchTarget("home_view_approval_button")
    }

    @Test
    fun `LogoLoadingCard and AuthScreen render with sampled drawable painter`() {
        var showAuth by mutableStateOf(false)
        composeRule.mainClock.autoAdvance = false

        composeRule.setContent {
            HindiCompactWrapper {
                if (!showAuth) {
                    LogoLoadingCard(message = "लोड हो रहा है")
                } else {
                    AuthScreen(
                        isCheckingAutoSignIn = false,
                        useFirestoreDataSource = false,
                        onFirebaseSignInSuccess = {},
                        onEnterDemoMode = {}
                    )
                }
            }
        }

        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithTag("logo_loading_card").assertIsDisplayed()
        composeRule.onNodeWithTag("logo_loading_image", useUnmergedTree = true).assertIsDisplayed()

        composeRule.runOnUiThread { showAuth = true }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_hero_image", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
    }
}
