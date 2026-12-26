package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.ads.RewardedGateEvaluation
import com.example.ads.RewardedGateOutcome
import com.example.data.AppLanguage
import com.example.data.TripLifecyclePhase
import com.example.data.TripSessionState
import com.example.domain.BoardingStateMachine
import com.example.domain.BoardingStopSection
import com.example.domain.MarkTransitionResult
import com.example.domain.PlanResolutionReason
import com.example.domain.ResolvedVehiclePlan
import com.example.domain.TimeProvider
import com.example.domain.VehiclePlanResolver
import com.example.model.BoardingStatus
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.BusSummary
import com.example.model.BusTripSummary
import com.example.model.ChildBusStatusRecord
import com.example.model.RouteShift
import com.example.model.StopArrivalRecord
import com.example.model.TripEndedBy
import com.example.model.TripMode
import com.example.model.VehicleTier
import com.example.ui.LocalAppStrings
import com.example.ui.LocalizedResources
import com.example.ui.RewardedGateDialogState
import com.example.ui.components.RewardedTripGateDialog
import com.example.ui.components.VehiclePlanNoticesCard
import com.example.ui.components.VehiclePlanStatusChips
import com.example.ui.screens.BoardingScreen
import com.example.ui.screens.BoardingScreenState
import com.example.ui.screens.EndOfTripSummaryScreen
import com.example.ui.screens.RunningTripScreen
import com.example.ui.screens.TripConsentContent
import com.example.ui.theme.SchoolTransportTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LaunchSuiteV2Test {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun localizedStrings(language: AppLanguage): LocalizedResources {
        val locale = if (language == AppLanguage.HINDI) Locale.forLanguageTag("hi") else Locale.ENGLISH
        val config = Configuration(context.resources.configuration).apply { setLocale(locale) }
        return LocalizedResources(
            context = context.createConfigurationContext(config),
            isHindi = language == AppLanguage.HINDI
        )
    }

    private fun sampleBus(): BusSummary {
        val stop = BusStop(
            order = 1,
            stopName = "Main Gate Square",
            plannedTime = "07:45",
            students = listOf(
                BusStudent(
                    childKey = "c_dup_1",
                    childName = "Aarav Sharma",
                    className = "5",
                    section = "A",
                    rollNo = "12"
                )
            )
        )
        return BusSummary(
            busKey = "bus_01",
            orgId = "org_test",
            busName = "Bus 01",
            busNumber = "UP-00-1001",
            driverUids = listOf("driver_01"),
            status = BusStatus.ACTIVE,
            routes = listOf(BusRoute(routeName = "Morning Route", shift = RouteShift.MORNING, stops = listOf(stop))),
            childKeys = listOf("c_dup_1")
        )
    }

    @Test
    fun `plan badges and notices obey in-app Hindi locale`() {
        val hi = localizedStrings(AppLanguage.HINDI)
        val expiredPlan = ResolvedVehiclePlan(
            rawTier = VehicleTier.FREE,
            effectiveTier = VehicleTier.FREE,
            tripMode = TripMode.MANUAL,
            reason = PlanResolutionReason.PLAN_EXPIRED,
            showAds = true,
            isUpgradeHintVisible = true,
            isExpiredNoticeVisible = true
        )

        composeRule.setContent {
            SchoolTransportTheme {
                CompositionLocalProvider(LocalAppStrings provides hi) {
                    Column {
                        VehiclePlanStatusChips(resolvedPlan = expiredPlan, planGatingEnabled = true)
                        VehiclePlanNoticesCard(resolvedPlan = expiredPlan, planGatingEnabled = true)
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(hi.str(R.string.plan_badge_manual)).assertIsDisplayed()
        composeRule.onNodeWithText(hi.str(R.string.plan_badge_expired)).assertIsDisplayed()
        composeRule.onNodeWithText(hi.str(R.string.plan_expired_message)).assertIsDisplayed()
    }

    @Test
    fun `rewarded gate dialog displays Hindi strings when LocalAppStrings is Hindi`() {
        val hi = localizedStrings(AppLanguage.HINDI)
        val bus = sampleBus()
        val dialogState = RewardedGateDialogState(
            bus = bus,
            shift = RouteShift.MORNING,
            resolvedPlan = ResolvedVehiclePlan(
                rawTier = VehicleTier.FREE,
                effectiveTier = VehicleTier.FREE,
                tripMode = TripMode.MANUAL,
                reason = PlanResolutionReason.FREE_TIER,
                showAds = true
            ),
            evaluation = RewardedGateEvaluation(
                outcome = RewardedGateOutcome.WATCH_AD_REQUIRED,
                creditsEarned = 0,
                creditsRequired = 2,
                consecutiveFailures = 0
            ),
            isWatchingAd = false
        )

        composeRule.setContent {
            SchoolTransportTheme {
                CompositionLocalProvider(LocalAppStrings provides hi) {
                    RewardedTripGateDialog(
                        state = dialogState,
                        onWatchAd = {},
                        onContinueFailOpen = {},
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(hi.str(R.string.rewarded_gate_title)).assertIsDisplayed()
        composeRule.onNodeWithText(hi.str(R.string.rewarded_gate_watch_button)).assertIsDisplayed()
        composeRule.onNodeWithText(hi.str(R.string.action_cancel)).assertIsDisplayed()
    }

    @Test
    fun `BoardingScreen shows roll number and hides NOT_BOARDED sheet option when student is DROPPED`() {
        val bus = sampleBus()
        val stop = bus.routes.first().stops.first()
        val sections = listOf(BoardingStopSection(stop, stop.students))
        val droppedRecord = ChildBusStatusRecord(
            docId = "c_dup_1_20261225",
            orgId = bus.orgId,
            busKey = bus.busKey,
            childKey = "c_dup_1",
            date = "2026-12-25",
            shift = RouteShift.MORNING,
            tripId = "T1",
            driverUid = "driver_01",
            status = BoardingStatus.DROPPED,
            updatedAtMs = 1_000L,
            serverExists = true
        )
        val records = mapOf("c_dup_1" to droppedRecord)
        val en = localizedStrings(AppLanguage.ENGLISH)

        composeRule.setContent {
            SchoolTransportTheme {
                CompositionLocalProvider(LocalAppStrings provides en) {
                    BoardingScreen(
                        state = BoardingScreenState(
                            busName = bus.busName,
                            shift = RouteShift.MORNING,
                            sections = sections,
                            records = records,
                            counters = BoardingStateMachine.computeCounters(sections, records)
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
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("5-A · Roll 12", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("boarding_student_row_c_dup_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sheet_action_boarded").assertIsDisplayed()
        composeRule.onNodeWithTag("sheet_action_not_boarded").assertDoesNotExist()
    }

    @Test
    fun `EndOfTripSummaryScreen uses localized Hindi stop fallback when stop name is missing`() {
        val hi = localizedStrings(AppLanguage.HINDI)
        val summary = BusTripSummary(
            orgId = "org_test",
            busKey = "bus_01",
            tripId = "T9",
            driverUid = "driver_01",
            shift = RouteShift.MORNING,
            date = "2026-12-25",
            startedAtMs = 1_766_640_000_000L,
            endedAtMs = 1_766_641_200_000L,
            endedBy = TripEndedBy.DRIVER,
            distanceKm = 3.5,
            pingsSent = 10,
            stopsReached = listOf(StopArrivalRecord(order = 4, arrivedAtMs = 1_766_640_300_000L)),
            boardedCount = 12,
            droppedCount = 12,
            absentCount = 0,
            expireAtMs = 1_767_331_200_000L
        )

        composeRule.setContent {
            SchoolTransportTheme {
                CompositionLocalProvider(LocalAppStrings provides hi) {
                    EndOfTripSummaryScreen(
                        summary = summary,
                        busName = "Bus 01",
                        routeStops = emptyList(),
                        onDone = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(hi.str(R.string.trip_history_distance_km, 3.5)).assertIsDisplayed()
        composeRule.onNodeWithTag("end_of_trip_summary_screen")
            .performScrollToNode(hasText("#4 · स्टॉप #4"))
        composeRule.onNodeWithText("#4 · स्टॉप #4").assertIsDisplayed()
    }

    @Test
    fun `RunningTripScreen renders safely at 320dp and 2x fontScale in Hindi`() {
        val bus = sampleBus()
        val stop = bus.routes.first().stops.first()
        val fixedNow = 1_766_640_120_000L

        composeRule.setContent {
            SchoolTransportTheme {
                CompositionLocalProvider(
                    LocalDensity provides Density(density = 1f, fontScale = 2.0f),
                    LocalAppStrings provides localizedStrings(AppLanguage.HINDI)
                ) {
                    Box(modifier = Modifier.width(320.dp)) {
                        RunningTripScreen(
                            tripState = TripSessionState(
                                phase = TripLifecyclePhase.RUNNING,
                                busKey = bus.busKey,
                                orgId = bus.orgId,
                                busName = bus.busName,
                                tripId = "T10",
                                shift = RouteShift.MORNING,
                                stops = listOf(stop),
                                startedAtMs = fixedNow - 120_000L,
                                tripMode = TripMode.MANUAL,
                                vehicleTier = VehicleTier.FREE,
                                manualStopUndoOrder = 1,
                                manualStopUndoExpiresAtMs = fixedNow + 60_000L
                            ),
                            onEndTripConfirmed = {},
                            onBack = {},
                            timeProvider = TimeProvider { fixedNow }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("running_status_card").assertIsDisplayed()
        composeRule.onNodeWithTag("running_trip_screen")
            .performScrollToNode(hasTestTag("running_next_stop_card"))
        composeRule.onNodeWithTag("running_next_stop_card").assertIsDisplayed()
        composeRule.onNodeWithTag("running_trip_screen")
            .performScrollToNode(hasTestTag("manual_stop_undo_card"))
        composeRule.onNodeWithTag("manual_stop_undo_card").assertIsDisplayed()
    }

    @Test
    fun `TripConsentContent renders safely at 320dp and 2x fontScale in Hindi`() {
        composeRule.setContent {
            SchoolTransportTheme {
                CompositionLocalProvider(
                    LocalDensity provides Density(density = 1f, fontScale = 2.0f),
                    LocalAppStrings provides localizedStrings(AppLanguage.HINDI)
                ) {
                    Box(modifier = Modifier.width(320.dp)) {
                        TripConsentContent(
                            busLabel = "Bus 01",
                            shift = RouteShift.MORNING,
                            locationNoticeUrl = "https://example.org/location-notice",
                            onOpenNoticeUrl = {},
                            onAgreeClick = {},
                            onCancel = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("trip_consent_screen").assertIsDisplayed()
    }

    @Test
    fun `applySingleMark rejects DROPPED to NOT_BOARDED and VehiclePlan handles gpsAllowed false with PLAN_EXPIRED`() {
        val bus = sampleBus()
        val dropped = ChildBusStatusRecord(
            docId = "c_dup_1_20261225",
            orgId = bus.orgId,
            busKey = bus.busKey,
            childKey = "c_dup_1",
            date = "2026-12-25",
            shift = RouteShift.MORNING,
            tripId = "T1",
            driverUid = "driver_01",
            status = BoardingStatus.DROPPED,
            updatedAtMs = 1_000L,
            serverExists = true
        )
        val rejected = BoardingStateMachine.applySingleMark(
            bus = bus,
            driverUid = "driver_01",
            tripId = "T1",
            shift = RouteShift.MORNING,
            childKey = "c_dup_1",
            childName = "Aarav Sharma",
            stopOrder = 1,
            targetStatus = BoardingStatus.NOT_BOARDED,
            existingRecord = dropped,
            hasUnsentCreatePending = false,
            isBlockedByOtherDriver = false,
            nowMs = 2_000L
        )
        assertTrue(rejected is MarkTransitionResult.Rejected)
        assertEquals("INVALID_TRANSITION", (rejected as MarkTransitionResult.Rejected).reasonCode)

        val warnings = mutableListOf<String>()
        val parsed = VehiclePlanResolver.parse(
            mapOf(
                "planTier" to "FREE",
                "gpsAllowed" to false,
                "adsRequired" to true,
                "planValidUntilMs" to 0L,
                "planGraceUntilMs" to 0L,
                "planMessageCode" to "PLAN_EXPIRED"
            ),
            warnings
        )
        assertTrue(warnings.isEmpty())
        val resolved = VehiclePlanResolver.resolve(parsed, planGatingEnabled = true, nowMs = 10_000L)
        assertEquals(PlanResolutionReason.PLAN_EXPIRED, resolved.reason)
        assertTrue(resolved.isExpiredNoticeVisible)
    }
}
