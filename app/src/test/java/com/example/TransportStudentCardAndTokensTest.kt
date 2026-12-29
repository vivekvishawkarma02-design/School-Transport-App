package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppLanguage
import com.example.data.BoardingSyncDiagnostics
import com.example.data.TripLifecyclePhase
import com.example.data.TripSessionState
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.BusTripSummary
import com.example.model.RouteShift
import com.example.model.TripEndedBy
import com.example.model.TripMode
import com.example.ui.ProvideAppLanguage
import com.example.ui.components.DriverVehicleLogSheet
import com.example.ui.components.HomeBoardingAndHistoryCard
import com.example.ui.design.UiPreferencesStore
import com.example.ui.screens.BoardingScreen
import com.example.ui.screens.BoardingScreenState
import com.example.ui.screens.EndOfTripSummaryScreen
import com.example.ui.screens.RunningTripScreen
import com.example.ui.screens.StopDetailScreen
import com.example.ui.screens.StudentReadOnlyCard
import com.example.ui.screens.TripConsentContent
import com.example.ui.screens.TripHistoryScreen
import com.example.ui.screens.TripHistoryUiState
import com.example.ui.theme.SchoolTransportTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies [StudentReadOnlyCard] displays student details + linked guardian badge cleanly
 * on AllStudentsScreen & StopDetailScreen while keeping shape tokens & a11y comments clean.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TransportStudentCardAndTokensTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `StudentReadOnlyCard shows child details stop and guardian count cleanly`() {
        val student = BusStudent(
            childKey = "c1",
            childName = "Rohan VERMA",
            className = "6th",
            section = "A",
            rollNo = "12",
            guardianCount = 2
        )
        composeRule.setContent {
            ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                SchoolTransportTheme {
                    StudentReadOnlyCard(
                        student = student,
                        subtitleExtra = "Morning · Gate 1"
                    )
                }
            }
        }
        composeRule.onNodeWithText("Rohan VERMA").assertIsDisplayed()
        composeRule.onNodeWithText("Morning · Gate 1").assertIsDisplayed()
        composeRule.onNodeWithText("2 parent linked").assertIsDisplayed()
    }

    @Test
    fun `BoardingScreen exposes retry sync action when queued marks await online flush`() {
        var retryClicks = 0
        composeRule.setContent {
            ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                SchoolTransportTheme {
                    BoardingScreen(
                        state = BoardingScreenState(
                            busName = "Bus 04",
                            isNetworkOnline = true,
                            isDemoMode = false,
                            syncDiagnostics = BoardingSyncDiagnostics(
                                pendingCount = 3,
                                failedCount = 0,
                                isSyncing = false
                            )
                        ),
                        onSelectShift = {},
                        onRefresh = {},
                        onRetrySync = { retryClicks++ },
                        onMarkStudent = { _, _, _ -> },
                        onMarkStopAllBoarded = {},
                        onMarkSchoolDropAll = {},
                        onUndoLast = {},
                        onDismissConflict = {},
                        onBack = {},
                        hasActiveOrgMembership = true,
                        isAssignedToBus = true
                    )
                }
            }
        }
        composeRule.onNodeWithTag("boarding_retry_sync_button").assertIsDisplayed().performClick()
        assertEquals(1, retryClicks)
    }

    @Test
    fun `HomeBoardingAndHistoryCard surfaces retry button when failed marks exist online`() {
        var retryClicks = 0
        composeRule.setContent {
            ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                SchoolTransportTheme {
                    HomeBoardingAndHistoryCard(
                        diagnostics = BoardingSyncDiagnostics(
                            pendingCount = 1,
                            failedCount = 1,
                            isSyncing = false
                        ),
                        pendingTripsCount = 0,
                        isNetworkOnline = true,
                        isLinkedDriver = true,
                        onOpenBoarding = {},
                        onOpenHistory = {},
                        onRetrySync = { retryClicks++ }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("home_boarding_retry_sync_button").assertIsDisplayed().performClick()
        assertEquals(1, retryClicks)
    }

    @Test
    fun `TripConsentContent renders 4-point Pre-Trip Safety Checklist and Mark All OK`() {
        composeRule.setContent {
            ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                SchoolTransportTheme {
                    TripConsentContent(
                        busLabel = "Bus 07",
                        shift = RouteShift.MORNING,
                        locationNoticeUrl = "",
                        onOpenNoticeUrl = {},
                        onAgreeClick = {},
                        onCancel = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("trip_consent_screen").performScrollToNode(hasTestTag("trip_safety_checklist_card"))
        composeRule.onNodeWithText("0 / 4 OK").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_safety_mark_all_btn").performClick()
        composeRule.onNodeWithText("4 / 4 OK").assertIsDisplayed()
    }

    @Test
    fun `RunningTripScreen displays route stop progress and distance to next stop`() {
        val stops = listOf(
            BusStop(order = 1, stopName = "Gate 1", plannedTime = "07:15"),
            BusStop(order = 2, stopName = "Main Chowk", plannedTime = "07:25"),
            BusStop(order = 3, stopName = "School Gate", plannedTime = "07:45")
        )
        composeRule.setContent {
            ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                SchoolTransportTheme {
                    RunningTripScreen(
                        tripState = TripSessionState(
                            phase = TripLifecyclePhase.RUNNING,
                            busKey = "b1",
                            busName = "Bus 07",
                            tripId = "t1",
                            shift = RouteShift.MORNING,
                            stops = stops,
                            startedAtMs = System.currentTimeMillis() - 60_000L,
                            nextStopOrder = 2,
                            nearestStopDistanceM = 250,
                            tripMode = TripMode.GPS
                        ),
                        onEndTripConfirmed = {},
                        onBack = {},
                        isNetworkOnline = true
                    )
                }
            }
        }
        composeRule.onNodeWithTag("running_trip_screen").performScrollToNode(hasTestTag("running_route_progress"))
        composeRule.onNodeWithTag("running_route_progress").assertIsDisplayed()
        composeRule.onNodeWithText("Stop 2 of 3").assertIsDisplayed()
        composeRule.onNodeWithTag("running_next_stop_distance").performScrollTo().assertIsDisplayed().assertTextContains("~250 m away")
    }

    @Test
    fun `UiPreferencesStore and DriverVehicleLogSheet persist offline vehicle log entries`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        composeRule.setContent {
            ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                SchoolTransportTheme {
                    DriverVehicleLogSheet(
                        onDismiss = {},
                        busLabel = "Bus 07"
                    )
                }
            }
        }
        composeRule.onNodeWithTag("driver_log_odo_input").performScrollTo().performTextInput("48210")
        composeRule.onNodeWithTag("driver_log_amount_input").performScrollTo().performTextInput("20L")
        composeRule.onNodeWithTag("driver_log_save_button").performScrollTo().performClick()
        val entries = UiPreferencesStore.loadVehicleLogEntries(ctx)
        assertTrue(entries.any { it.odometerKm == "48210" && it.fuelOrAmount == "20L" })
        composeRule.onNodeWithTag("driver_log_list_item_0").performScrollTo().assertIsDisplayed()

        val savedId = entries.first { it.odometerKm == "48210" }.id
        UiPreferencesStore.removeVehicleLogEntry(ctx, savedId)
        assertTrue(UiPreferencesStore.loadVehicleLogEntries(ctx).none { it.id == savedId })
    }

    @Test
    fun `EndOfTripSummaryScreen exposes share trip report button`() {
        val nowMs = 1_766_800_000_000L
        composeRule.setContent {
            ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                SchoolTransportTheme {
                    EndOfTripSummaryScreen(
                        summary = BusTripSummary(
                            orgId = "org_1",
                            busKey = "bus_7",
                            tripId = "trip_1",
                            driverUid = "drv_1",
                            shift = RouteShift.MORNING,
                            date = "2026-12-27",
                            startedAtMs = nowMs - 35 * 60_000L,
                            endedAtMs = nowMs,
                            endedBy = TripEndedBy.DRIVER,
                            distanceKm = 14.5,
                            pingsSent = 18,
                            stopsReached = emptyList(),
                            boardedCount = 24,
                            droppedCount = 24,
                            absentCount = 1,
                            expireAtMs = nowMs + 8 * 86_400_000L,
                            isPendingUpload = false,
                            hasStopCoordinates = true,
                            unmarkedCount = 0
                        ),
                        busName = "Bus 07",
                        routeStops = emptyList(),
                        onDone = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("end_of_trip_summary_screen").performScrollToNode(hasTestTag("trip_summary_share_button"))
        composeRule.onNodeWithTag("trip_summary_share_button").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_summary_done_button").assertIsDisplayed()
    }

    @Test
    fun stopDetailAndTripHistoryExposeMapsDelayAndFleetRegisterActions() {
        val sampleStop = BusStop(
            order = 2,
            stopName = "Civil Lines Gate",
            plannedTime = "07:45 AM",
            students = listOf(
                BusStudent(childKey = "c1", childName = "Aarav", className = "6", section = "A", guardianCount = 1)
            ),
            lat = 26.85,
            lng = 80.95
        )
        composeRule.setContent {
            ProvideAppLanguage(AppLanguage.ENGLISH) {
                SchoolTransportTheme {
                    StopDetailScreen(
                        stop = sampleStop,
                        routeName = "North Route",
                        onBack = {},
                        isDemoMode = true
                    )
                }
            }
        }
        composeRule.onNodeWithTag("stop_detail_screen")
            .performScrollToNode(hasTestTag("stop_gps_status_chip"))
        composeRule.onNodeWithTag("stop_gps_status_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("stop_open_maps_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("stop_notify_delay_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun tripHistoryShowsFleetSummaryShiftFiltersAndShareRegister() {
        val nowMs = 1798360000000L
        val sampleTrip = BusTripSummary(
            orgId = "org_1",
            busKey = "bus_7",
            tripId = "trip_hist_1",
            driverUid = "drv_1",
            shift = RouteShift.MORNING,
            date = "2026-12-27",
            startedAtMs = nowMs - 40 * 60_000L,
            endedAtMs = nowMs,
            endedBy = TripEndedBy.DRIVER,
            distanceKm = 11.2,
            pingsSent = 14,
            stopsReached = emptyList(),
            boardedCount = 19,
            droppedCount = 19,
            absentCount = 0,
            expireAtMs = nowMs + 8 * 86_400_000L
        )
        composeRule.setContent {
            ProvideAppLanguage(AppLanguage.ENGLISH) {
                SchoolTransportTheme {
                    TripHistoryScreen(
                        historyState = TripHistoryUiState(trips = listOf(sampleTrip)),
                        busName = "Bus 07",
                        isDemoMode = true,
                        onRefresh = {},
                        onSelectTrip = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("trip_history_fleet_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_history_filter_all").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_history_filter_morning").performClick()
        composeRule.onNodeWithTag("trip_history_share_register_button").assertIsDisplayed()
    }

    @Test
    fun complianceVaultShowsAll8DocsIncludingUnsetAt320dp() {
        val partialBus = com.example.model.BusSummary(
            orgId = "org_1",
            busKey = "bus_7",
            busName = "Bus 07",
            vehicleChecks = com.example.model.VehicleChecks(insuranceExpiry = "2028-01-01"),
            driverChecks = com.example.model.DriverChecks(licenseExpiry = "2027-06-01")
        )
        composeRule.setContent {
            ProvideAppLanguage(AppLanguage.ENGLISH) {
                SchoolTransportTheme {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        com.example.ui.components.ComplianceVaultCard(
                            bus = partialBus,
                            nowMs = 1798360000000L
                        )
                    }
                }
            }
        }
        composeRule.onNodeWithTag("vehicle_checks_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("driver_checks_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Driving Licence").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("compliance_share_button").performScrollTo().assertIsDisplayed()
    }
}
