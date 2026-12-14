package com.example

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.ads.RewardedGateEvaluation
import com.example.ads.RewardedGateOutcome
import com.example.data.AppConfigState
import com.example.data.AppLanguage
import com.example.data.AppThemeMode
import com.example.data.DataSourceKind
import com.example.data.DriverUiDataState
import com.example.data.ListenerDiagnostics
import com.example.data.ListenerLifecycleState
import com.example.data.TripLifecyclePhase
import com.example.data.TripSessionState
import com.example.domain.IstDate
import com.example.domain.IstDateClassifier
import com.example.domain.PlanResolutionReason
import com.example.domain.ResolvedVehiclePlan
import com.example.domain.TimeProvider
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusSummary
import com.example.model.BusTripSummary
import com.example.model.RouteShift
import com.example.model.StopArrivalRecord
import com.example.model.TripEndedBy
import com.example.model.TripMode
import com.example.model.VehicleTier
import com.example.ui.DriverSessionInfo
import com.example.ui.PlanAndAdsUiState
import com.example.ui.ProvideAppLanguage
import com.example.ui.RewardedGateDialogState
import com.example.ui.components.RewardedTripGateDialog
import com.example.ui.screens.EndOfTripSummaryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LinkCheckScreen
import com.example.ui.screens.RunningTripScreen
import com.example.ui.screens.TripConsentFlowScreen
import com.example.ui.theme.SchoolTransportTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ComposeT7ScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val fixedNowMs =
        IstDateClassifier.daysBetween(IstDate(1970, 1, 1), IstDate(2026, 12, 12)) * 86_400_000L +
            6L * 3600_000L

    private val fixedClock = TimeProvider { fixedNowMs }

    private fun sampleBus(busKey: String = "bus_08"): BusSummary = BusSummary(
        schemaVersion = 1,
        orgId = "org_test",
        schoolId = "sch_1",
        schoolDisplayName = "Greenfield Public School",
        busKey = busKey,
        busName = "Bus 08 · River View",
        busNumber = "UP16 CD 5120",
        driverUids = listOf("uid_driver"),
        status = BusStatus.ACTIVE,
        updatedAtMs = fixedNowMs - 10_000L,
        routes = listOf(
            BusRoute(
                routeName = "River View → School",
                shift = RouteShift.MORNING,
                stops = listOf(
                    BusStop(order = 1, stopName = "River Bank"),
                    BusStop(order = 2, stopName = "City Chowk")
                )
            )
        )
    )

    @Composable
    private fun CompactDark130Wrapper(content: @Composable () -> Unit) {
        val currentDensity = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(
                density = currentDensity.density,
                fontScale = 1.3f
            )
        ) {
            SchoolTransportTheme(themeMode = AppThemeMode.DARK) {
                ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                    Surface(modifier = Modifier.width(320.dp)) {
                        content()
                    }
                }
            }
        }
    }

    @Test
    fun `HomeScreen OVER_LIMIT displays manual chip calm notice upgrade hint and zero prices or links`() {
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
        val overLimitPlan = ResolvedVehiclePlan(
            rawTier = VehicleTier.OVER_LIMIT,
            effectiveTier = VehicleTier.OVER_LIMIT,
            tripMode = TripMode.MANUAL,
            reason = PlanResolutionReason.OVER_LIMIT,
            showAds = true,
            isOverLimitNoticeVisible = true,
            isUpgradeHintVisible = true
        )

        composeRule.setContent {
            CompactDark130Wrapper {
                HomeScreen(
                    dataState = dataState,
                    selectedBus = bus,
                    isDemoSource = true,
                    onSelectBus = {},
                    onNavigateAddBus = {},
                    onOpenStop = { _, _ -> },
                    onRetry = {},
                    onOpenLinkCheck = {},
                    onDismissRemovedNotice = {},
                    currentUid = "uid_driver",
                    resolvedPlan = overLimitPlan,
                    planGatingEnabled = true,
                    timeProvider = fixedClock
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("plan_chip_over_limit").assertIsDisplayed()
        composeRule.onNodeWithTag("plan_chip_manual").assertIsDisplayed()
        composeRule.onNodeWithTag("home_screen").performScrollToNode(hasTestTag("vehicle_plan_notices_card"))
        composeRule.onNodeWithText("This vehicle is not covered by your school's plan. Ask your school office.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("To remove ads or enable GPS, talk to your school.")
            .assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("₹", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Subscribe", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `HomeScreen hides plan notices when planGatingEnabled is false`() {
        val bus = sampleBus()
        val dataState = DriverUiDataState(isLoading = false, buses = listOf(bus))
        val gatedOffPlan = ResolvedVehiclePlan(
            rawTier = VehicleTier.OVER_LIMIT,
            effectiveTier = VehicleTier.PAID,
            tripMode = TripMode.GPS,
            reason = PlanResolutionReason.GATING_DISABLED,
            showAds = false
        )

        composeRule.setContent {
            CompactDark130Wrapper {
                HomeScreen(
                    dataState = dataState,
                    selectedBus = bus,
                    isDemoSource = false,
                    onSelectBus = {},
                    onNavigateAddBus = {},
                    onOpenStop = { _, _ -> },
                    onRetry = {},
                    onOpenLinkCheck = {},
                    onDismissRemovedNotice = {},
                    currentUid = "uid_driver",
                    resolvedPlan = gatedOffPlan,
                    planGatingEnabled = false,
                    timeProvider = fixedClock
                )
            }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodes(hasTestTag("vehicle_plan_notices_card")).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodes(hasText("To remove ads", substring = true)).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `TripConsentFlowScreen in MANUAL mode starts directly without location permission step`() {
        var started = false
        composeRule.setContent {
            CompactDark130Wrapper {
                TripConsentFlowScreen(
                    bus = sampleBus(),
                    shift = RouteShift.MORNING,
                    locationNoticeUrl = "",
                    isDemoMode = false,
                    onAllReadyStartTrip = { started = true },
                    onBack = {},
                    tripMode = TripMode.MANUAL
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("trip_consent_screen").performScrollToNode(hasTestTag("trip_consent_agree_button"))
        composeRule.onNodeWithTag("trip_consent_agree_button").performClick()
        composeRule.waitForIdle()
        assertTrue(started)
    }

    @Test
    fun `RunningTripScreen MANUAL mode renders reached stop buttons undo card and zero GPS status`() {
        var markedOrder: Int? = null
        var undone = false
        val bus = sampleBus()
        val tripState = TripSessionState(
            phase = TripLifecyclePhase.RUNNING,
            busKey = bus.busKey,
            busName = bus.busName,
            tripId = "TRIP123",
            stops = bus.routes.first().stops,
            startedAtMs = fixedNowMs - 120_000L,
            tripMode = TripMode.MANUAL,
            vehicleTier = VehicleTier.FREE,
            manualStopOrdersReached = setOf(1),
            manualStopUndoOrder = 1,
            manualStopUndoExpiresAtMs = fixedNowMs + 60_000L
        )

        composeRule.setContent {
            CompactDark130Wrapper {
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
                    onMarkManualStopReached = { markedOrder = it },
                    onUndoManualStop = { undone = true },
                    timeProvider = fixedClock,
                    keepScreenOnEnabled = false
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("manual_trip_instruction").assertIsDisplayed()
        composeRule.onNodeWithTag("running_trip_screen").performScrollToNode(hasTestTag("manual_stop_undo_button"))
        composeRule.onNodeWithTag("manual_stop_undo_button").performClick()
        assertTrue(undone)

        composeRule.onNodeWithTag("running_trip_screen").performScrollToNode(hasTestTag("manual_reached_stop_2"))
        composeRule.onNodeWithTag("manual_reached_stop_2").performClick()
        assertTrue(markedOrder == 2)
        assertTrue(composeRule.onAllNodesWithText("ca-app-pub", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `EndOfTripSummaryScreen renders manual stops even when hasStopCoordinates is false`() {
        val summary = BusTripSummary(
            orgId = "org_test",
            busKey = "bus_08",
            tripId = "TRIP123",
            driverUid = "uid_driver",
            shift = RouteShift.MORNING,
            date = "2026-12-12",
            startedAtMs = fixedNowMs - 600_000L,
            endedAtMs = fixedNowMs,
            endedBy = TripEndedBy.DRIVER,
            distanceKm = 0.0,
            pingsSent = 0,
            stopsReached = listOf(
                StopArrivalRecord(order = 1, arrivedAtMs = fixedNowMs - 300_000L, departedAtMs = fixedNowMs - 180_000L),
                StopArrivalRecord(order = 2, arrivedAtMs = fixedNowMs - 180_000L, departedAtMs = null)
            ),
            boardedCount = 2,
            droppedCount = 1,
            absentCount = 0,
            expireAtMs = fixedNowMs + 8L * 86_400_000L,
            hasStopCoordinates = false
        )

        composeRule.setContent {
            CompactDark130Wrapper {
                EndOfTripSummaryScreen(
                    summary = summary,
                    busName = "Bus 08 · River View",
                    routeStops = sampleBus().routes.first().stops,
                    onDone = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("end_of_trip_summary_screen").performScrollToNode(hasTestTag("trip_summary_stops_card"))
        composeRule.onNodeWithText("#1 · River Bank").assertIsDisplayed()
        composeRule.onNodeWithText("#2 · City Chowk").assertIsDisplayed()
    }

    @Test
    fun `RewardedTripGateDialog renders fail-open state cleanly at 320dp 1_3x dark mode`() {
        var continued = false
        val dialogState = RewardedGateDialogState(
            bus = sampleBus(),
            shift = RouteShift.MORNING,
            resolvedPlan = ResolvedVehiclePlan(
                rawTier = VehicleTier.FREE,
                effectiveTier = VehicleTier.FREE,
                tripMode = TripMode.MANUAL,
                reason = PlanResolutionReason.FREE_TIER,
                showAds = true
            ),
            evaluation = RewardedGateEvaluation(
                outcome = RewardedGateOutcome.FAIL_OPEN_ALLOWED,
                creditsEarned = 1,
                creditsRequired = 4,
                consecutiveFailures = 3,
                failOpenReason = "FAIL_OPEN_3_FAILURES"
            )
        )

        composeRule.setContent {
            CompactDark130Wrapper {
                RewardedTripGateDialog(
                    state = dialogState,
                    onWatchAd = {},
                    onContinueFailOpen = { continued = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rewarded_gate_fail_open_message").assertIsDisplayed()
        composeRule.onNodeWithTag("rewarded_gate_continue_button").performClick()
        assertTrue(continued)
    }

    @Test
    fun `LinkCheckScreen renders Plan and Ads diagnostics without exposing raw ad unit IDs`() {
        val bus = sampleBus()
        val planUi = PlanAndAdsUiState(
            resolvedPlan = ResolvedVehiclePlan(
                rawTier = VehicleTier.FREE,
                effectiveTier = VehicleTier.FREE,
                tripMode = TripMode.MANUAL,
                reason = PlanResolutionReason.FREE_TIER,
                showAds = true
            ),
            effectiveConfig = AppConfigState(planGatingEnabled = true, adsEnabledTransport = true)
        )

        composeRule.setContent {
            CompactDark130Wrapper {
                LinkCheckScreen(
                    session = DriverSessionInfo(uid = "uid_123456", displayName = "Ramesh"),
                    dataState = DriverUiDataState(isLoading = false, buses = listOf(bus)),
                    selectedBus = bus,
                    config = AppConfigState(planGatingEnabled = true),
                    onBack = {},
                    planAndAdsState = planUi,
                    timeProvider = fixedClock
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("link_check_screen").performScrollToNode(hasTestTag("link_check_plan_ads_card"))
        composeRule.onNodeWithText("Plan & Ads").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("ca-app-pub", substring = true).fetchSemanticsNodes().isEmpty())
    }
}
