package com.example

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.AppConfigState
import com.example.data.AppLanguage
import com.example.data.AppThemeMode
import com.example.data.BoardingSyncDiagnostics
import com.example.data.BudgetSnapshot
import com.example.data.DataSourceKind
import com.example.data.DriverUiDataState
import com.example.data.ListenerDiagnostics
import com.example.data.ListenerLifecycleState
import com.example.data.PersistedActiveTrip
import com.example.data.TripHistoryDiagnostics
import com.example.data.TripLifecyclePhase
import com.example.data.TripSessionState
import com.example.data.TripSyncChip
import com.example.domain.BoardingConflictNotice
import com.example.domain.BoardingCounters
import com.example.domain.BoardingStopSection
import com.example.domain.BoardingUndoToken
import com.example.domain.DriverChecksClassifier
import com.example.domain.IstDate
import com.example.domain.IstDateClassifier
import com.example.domain.PingPolicyCounters
import com.example.domain.TimeProvider
import com.example.domain.UndoSnapshot
import com.example.model.BoardingStatus
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.BusSummary
import com.example.model.BusTripSummary
import com.example.model.DriverChecks
import com.example.model.RouteShift
import com.example.model.StopArrivalRecord
import com.example.model.TripEndedBy
import com.example.model.VehicleChecks
import com.example.ui.AddBusUiState
import com.example.ui.DriverSessionInfo
import com.example.ui.ProvideAppLanguage
import com.example.ui.components.DriverChecksCard
import com.example.ui.screens.AddBusScreen
import com.example.ui.screens.BoardingScreen
import com.example.ui.screens.BoardingScreenState
import com.example.ui.screens.EndOfTripSummaryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LinkCheckScreen
import com.example.ui.screens.RunningTripScreen
import com.example.ui.screens.StopDetailScreen
import com.example.ui.screens.TripConsentContent
import com.example.ui.screens.TripHistoryDetailScreen
import com.example.ui.screens.TripHistoryScreen
import com.example.ui.screens.TripHistoryUiState
import com.example.ui.screens.TripPermissionDeniedContent
import com.example.ui.theme.SchoolTransportTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ComposeScreensTest {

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
        schoolDisplayName = "Greenfield Public School",
        busKey = "bus_07",
        busName = "Bus 07 · Sunrise Express",
        busNumber = "UP16 AB 4092",
        driverUids = listOf("uid_test_123456"),
        status = BusStatus.ACTIVE,
        updatedAtMs = fixedNowMs - 15 * 60_000L,
        vehicleChecks = VehicleChecks(
            insuranceExpiry = "2027-06-01",
            fitnessExpiry = "2026-12-25",
            pucExpiry = "2026-12-01"
        ),
        routes = listOf(
            BusRoute(
                routeName = "Sector 62 → School",
                shift = RouteShift.MORNING,
                stops = listOf(
                    BusStop(
                        order = 1,
                        stopName = "Metro Gate 2",
                        plannedTime = "07:15",
                        lat = 28.6279,
                        lng = 77.3649,
                        students = listOf(
                            BusStudent("s1", "Aarav Sharma", "Class 4", "A", "12"),
                            BusStudent("s2", "Diya Gupta", "Class 6", "B", "08")
                        )
                    )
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
    fun `HomeScreen renders bus checks start trip recovery and stops at 320dp 1_3x dark mode`() {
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
        val recoveryState = TripSessionState(
            unclosedTripRecovery = PersistedActiveTrip(
                orgId = "org_test",
                busKey = "bus_07",
                driverUid = "uid_test_123456",
                tripId = "REC123",
                shift = RouteShift.MORNING,
                startedAtMs = fixedNowMs - 60_000L,
                pingsSent = 1,
                lastPingAtMs = fixedNowMs - 30_000L
            )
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
                    currentUid = "uid_test_123456",
                    tripState = recoveryState,
                    timeProvider = fixedClock
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("trip_recovery_card").assertIsDisplayed()
        composeRule.onNodeWithTag("recover_end_trip_button").assertIsDisplayed()
        composeRule.onNodeWithTag("home_screen").performScrollToNode(hasTestTag("bus_summary_card"))
        composeRule.onNodeWithTag("bus_summary_card").assertIsDisplayed()
        composeRule.onNodeWithText("Bus 07 · Sunrise Express").assertIsDisplayed()
        composeRule.onNodeWithTag("start_trip_button").assertIsDisplayed()
        composeRule.onNodeWithTag("home_screen").performScrollToNode(hasTestTag("routes_card"))
        composeRule.onNodeWithTag("stop_row_1").assertIsDisplayed()
    }

    @Test
    fun `StopDetailScreen filters students by search query at 320dp 1_3x dark mode`() {
        val stop = sampleBus().routes.first().stops.first()

        composeRule.setContent {
            CompactDark130Wrapper {
                StopDetailScreen(
                    stop = stop,
                    routeName = "Sector 62 → School",
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Aarav Sharma").assertIsDisplayed()
        composeRule.onNodeWithText("Diya Gupta").assertIsDisplayed()

        composeRule.onNodeWithTag("stop_student_search_input").performTextInput("Diya")
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Diya Gupta").assertIsDisplayed()
        composeRule.onNodeWithText("Aarav Sharma").assertDoesNotExist()
    }

    @Test
    fun `AddBusScreen shows bare code warning and extracts WhatsApp token at 320dp 1_3x dark mode`() {
        var submitted = ""
        composeRule.setContent {
            CompactDark130Wrapper {
                AddBusScreen(
                    addBusState = AddBusUiState.Idle,
                    isDemoMode = false,
                    onSubmitToken = { submitted = it },
                    onResetError = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("add_bus_token_input").performTextInput("ABCD2345")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bare_code_warning").assertIsDisplayed()

        composeRule.onNodeWithTag("add_bus_token_input").performTextInput(" school01~ABCD2345")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("parsed_token_preview").assertIsDisplayed()
        composeRule.onNodeWithTag("submit_link_bus_button").performClick()
        assertTrue(submitted.contains("school01~ABCD2345"))
    }

    @Test
    fun `LinkCheckScreen displays diagnostics and parse warnings at 320dp 1_3x dark mode`() {
        val bus = sampleBus()
        val dataState = DriverUiDataState(
            buses = listOf(bus),
            diagnostics = ListenerDiagnostics(
                state = ListenerLifecycleState.ERROR,
                dataSourceKind = DataSourceKind.FIRESTORE,
                lastUpdatedMs = fixedNowMs,
                isFromCache = false,
                documentCount = 1,
                approxPayloadBytes = 1024,
                errorCode = "FIRESTORE_PERMISSION_DENIED",
                errorMessage = "Missing permissions",
                parseWarnings = listOf("bus_07: Invalid PUC date ignored")
            )
        )

        composeRule.setContent {
            CompactDark130Wrapper {
                LinkCheckScreen(
                    session = DriverSessionInfo(uid = "driver_uid_998877"),
                    dataState = dataState,
                    selectedBus = bus,
                    config = AppConfigState(useFirestoreDataSource = true, appCheckEnabled = false),
                    onBack = {},
                    tripState = TripSessionState(
                        phase = TripLifecyclePhase.RUNNING,
                        tripId = "LIVE9988",
                        counters = PingPolicyCounters(pingsSent = 7),
                        budgetSnapshot = BudgetSnapshot(tripPingsSent = 7, busDailyPingsSent = 14)
                    ),
                    isIgnoringBatteryOptimizations = true,
                    timeProvider = fixedClock
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("link_check_screen").assertIsDisplayed()
        composeRule.onNodeWithText("998877").assertIsDisplayed()
        composeRule.onNodeWithTag("link_check_screen").performScrollToNode(hasTestTag("link_check_trip_card"))
        composeRule.onNodeWithTag("link_check_trip_card").assertIsDisplayed()
        composeRule.onNodeWithText("LIVE9988").assertIsDisplayed()
        composeRule.onNodeWithTag("link_check_screen").performScrollToNode(hasTestTag("link_check_boarding_history_card"))
        composeRule.onNodeWithTag("link_check_boarding_history_card").assertIsDisplayed()
        composeRule.onNodeWithTag("link_check_screen").performScrollToNode(hasTestTag("link_check_error_card"))
        composeRule.onNodeWithText("FIRESTORE_PERMISSION_DENIED").assertIsDisplayed()
        composeRule.onNodeWithTag("link_check_screen").performScrollToNode(hasTestTag("link_check_warnings_card"))
        composeRule.onNodeWithTag("link_check_warnings_card").assertIsDisplayed()
    }

    @Test
    fun `TripConsentContent renders disclosure and agree button at 320dp 1_3x dark mode`() {
        var agreed = false
        composeRule.setContent {
            CompactDark130Wrapper {
                TripConsentContent(
                    busLabel = "Bus 07 · Sunrise Express",
                    shift = RouteShift.MORNING,
                    locationNoticeUrl = "",
                    onOpenNoticeUrl = {},
                    onAgreeClick = { agreed = true },
                    onCancel = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("trip_consent_screen").assertIsDisplayed()
        composeRule.onNodeWithText("What is shared").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_consent_screen").performScrollToNode(hasTestTag("trip_consent_agree_button"))
        composeRule.onNodeWithTag("trip_consent_agree_button").performClick()
        assertTrue(agreed)
    }

    @Test
    fun `TripPermissionDeniedContent renders recovery actions at 320dp 1_3x dark mode`() {
        composeRule.setContent {
            CompactDark130Wrapper {
                TripPermissionDeniedContent(
                    onOpenAppSettings = {},
                    onRetryCheck = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("trip_permission_denied_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("open_app_settings_button").assertIsDisplayed()
        composeRule.onNodeWithTag("perm_denied_retry_button").assertIsDisplayed()
    }

    @Test
    fun `RunningTripScreen shows status nearest stop and End confirmation dialog at 320dp 1_3x dark mode`() {
        var confirmedEnd = false
        val stops = sampleBus().routes.first().stops
        val activeState = TripSessionState(
            phase = TripLifecyclePhase.RUNNING,
            busKey = "bus_07",
            busName = "Bus 07 · Sunrise Express",
            tripId = "TRIP12345678",
            shift = RouteShift.MORNING,
            stops = stops,
            startedAtMs = fixedNowMs - 125_000L,
            lastPingAtMs = fixedNowMs - 10_000L,
            nextStopOrder = 1,
            nearestStopOrder = 1,
            nearestStopName = "Metro Gate 2",
            hasStopCoordinates = true,
            syncChip = TripSyncChip.SENDING_OK
        )

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompactDark130Wrapper {
                RunningTripScreen(
                    tripState = activeState,
                    onEndTripConfirmed = { confirmedEnd = true },
                    onBack = {},
                    timeProvider = fixedClock,
                    keepScreenOnEnabled = false
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onNodeWithTag("running_status_card").assertIsDisplayed()
        composeRule.onNodeWithText("Sending ✓").assertIsDisplayed()
        composeRule.onNodeWithTag("end_trip_button").performClick()
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onNodeWithText("End this trip?").assertIsDisplayed()
        composeRule.onNodeWithTag("dialog_confirm_button").performClick()
        assertTrue(confirmedEnd)
    }

    @Test
    fun `BoardingScreen displays counters conflict undo banner and triggers one-tap mark at 320dp 1_3x dark mode`() {
        val bus = sampleBus()
        val stop = bus.routes.first().stops.first()
        var markedChild = ""
        var undoClicked = false
        val state = BoardingScreenState(
            busName = bus.busName,
            shift = RouteShift.MORNING,
            showShiftToggle = false,
            sections = listOf(BoardingStopSection(stop = stop, students = stop.students)),
            counters = BoardingCounters(total = 2, waiting = 2),
            syncDiagnostics = BoardingSyncDiagnostics(pendingCount = 0),
            activeUndo = BoardingUndoToken(
                createdAtMs = fixedNowMs,
                expiresAtMs = fixedNowMs + 120_000L,
                labelEn = "Aarav Sharma marked Boarded",
                labelHi = "Aarav Sharma: बस में चढ़ा",
                entries = listOf(
                    UndoSnapshot("s1", BoardingStatus.WAITING, null, null, null, null, false, true)
                )
            ),
            conflictNotice = BoardingConflictNotice("Diya Gupta", "889900", BoardingStatus.DROPPED)
        )

        composeRule.setContent {
            CompactDark130Wrapper {
                BoardingScreen(
                    state = state,
                    onSelectShift = {},
                    onRefresh = {},
                    onRetrySync = {},
                    onMarkStudent = { student, _, _ -> markedChild = student.childKey },
                    onMarkStopAllBoarded = {},
                    onMarkSchoolDropAll = {},
                    onUndoLast = { undoClicked = true },
                    onDismissConflict = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("boarding_counters_text").assertIsDisplayed()
        composeRule.onNodeWithTag("boarding_undo_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("boarding_undo_button").performClick()
        assertTrue(undoClicked)

        composeRule.onNodeWithTag("boarding_screen").performScrollToNode(hasTestTag("boarding_conflict_card"))
        composeRule.onNodeWithTag("boarding_conflict_card").assertIsDisplayed()
        composeRule.onNodeWithTag("boarding_screen").performScrollToNode(hasTestTag("boarding_primary_btn_s1"))
        composeRule.onNodeWithTag("boarding_primary_btn_s1").performClick()
        org.junit.Assert.assertEquals("s1", markedChild)
    }

    @Test
    fun `EndOfTripSummaryScreen renders duration km attendance and stops timeline at 320dp 1_3x dark mode`() {
        var doneClicked = false
        val bus = sampleBus()
        val stops = bus.routes.first().stops
        val summary = BusTripSummary(
            orgId = "org_test",
            busKey = "bus_07",
            tripId = "TRIP_SUM_1",
            driverUid = "uid_test_123456",
            shift = RouteShift.MORNING,
            date = "2026-12-12",
            startedAtMs = fixedNowMs - 1_200_000L,
            endedAtMs = fixedNowMs,
            endedBy = TripEndedBy.DRIVER,
            distanceKm = 6.4,
            pingsSent = 12,
            stopsReached = listOf(StopArrivalRecord(1, fixedNowMs - 900_000L, fixedNowMs - 840_000L)),
            boardedCount = 15,
            droppedCount = 14,
            absentCount = 2,
            expireAtMs = fixedNowMs + 8 * 86_400_000L,
            isPendingUpload = true,
            hasStopCoordinates = true
        )

        composeRule.setContent {
            CompactDark130Wrapper {
                EndOfTripSummaryScreen(
                    summary = summary,
                    busName = bus.busName,
                    routeStops = stops,
                    onDone = { doneClicked = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("trip_summary_overview_card").assertIsDisplayed()
        composeRule.onNodeWithText("6.4 km").assertIsDisplayed()
        composeRule.onNodeWithTag("end_of_trip_summary_screen").performScrollToNode(hasTestTag("trip_summary_attendance_card"))
        composeRule.onNodeWithTag("trip_summary_attendance_card").assertIsDisplayed()
        composeRule.onNodeWithTag("end_of_trip_summary_screen").performScrollToNode(hasTestTag("trip_summary_stops_card"))
        composeRule.onNodeWithText("Metro Gate 2", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("trip_summary_done_button").performClick()
        assertTrue(doneClicked)
    }

    @Test
    fun `TripHistoryScreen and TripHistoryDetailScreen render 7-day items and offline notice at 320dp 1_3x dark mode`() {
        val bus = sampleBus()
        val stops = bus.routes.first().stops
        val trip = BusTripSummary(
            orgId = "org_test",
            busKey = "bus_07",
            tripId = "HIST1",
            driverUid = "uid_test_123456",
            shift = RouteShift.MORNING,
            date = "2026-12-12",
            startedAtMs = fixedNowMs - 1_500_000L,
            endedAtMs = fixedNowMs,
            endedBy = TripEndedBy.DRIVER,
            distanceKm = 9.2,
            pingsSent = 18,
            stopsReached = listOf(StopArrivalRecord(1, fixedNowMs - 1_200_000L, null)),
            boardedCount = 20,
            droppedCount = 20,
            absentCount = 0,
            expireAtMs = fixedNowMs + 8 * 86_400_000L,
            hasStopCoordinates = true
        )
        var selected: BusTripSummary? = null

        composeRule.setContent {
            CompactDark130Wrapper {
                TripHistoryScreen(
                    historyState = TripHistoryUiState(trips = listOf(trip), isOfflineCachedFallback = true),
                    busName = bus.busName,
                    isDemoMode = true,
                    onRefresh = {},
                    onSelectTrip = { selected = it },
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("trip_history_offline_card").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_history_item_HIST1").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_history_item_HIST1").performClick()
        org.junit.Assert.assertEquals("HIST1", selected?.tripId)
    }

    @Test
    fun `DriverChecksCard renders cleanly at 320dp 1_3x dark mode`() {
        val checks = DriverChecksClassifier.classifyAll(
            DriverChecks(
                licenseExpiry = "2028-01-01",
                medicalExpiry = "2026-12-18",
                policeVerificationExpiry = "2026-12-01"
            ),
            fixedNowMs
        )
        composeRule.setContent {
            CompactDark130Wrapper {
                DriverChecksCard(checks = checks)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("driver_checks_card").assertIsDisplayed()
        composeRule.onNodeWithText("Driving Licence").assertIsDisplayed()
        composeRule.onNodeWithText("Medical Certificate").assertIsDisplayed()
    }

    @Test
    fun `TripHistoryDetailScreen renders stops and attendance cleanly at 320dp 1_3x dark mode`() {
        val bus = sampleBus()
        val stops = bus.routes.first().stops
        val trip = BusTripSummary(
            orgId = "org_test",
            busKey = "bus_07",
            tripId = "DETAIL1",
            driverUid = "uid_test_123456",
            shift = RouteShift.MORNING,
            date = "2026-12-12",
            startedAtMs = fixedNowMs - 1_500_000L,
            endedAtMs = fixedNowMs,
            endedBy = TripEndedBy.DRIVER,
            distanceKm = 9.2,
            pingsSent = 18,
            stopsReached = listOf(StopArrivalRecord(1, fixedNowMs - 1_200_000L, fixedNowMs - 1_140_000L)),
            boardedCount = 20,
            droppedCount = 20,
            absentCount = 0,
            expireAtMs = fixedNowMs + 8 * 86_400_000L,
            hasStopCoordinates = true
        )
        var backClicked = false

        composeRule.setContent {
            CompactDark130Wrapper {
                TripHistoryDetailScreen(
                    trip = trip,
                    busName = bus.busName,
                    routeStops = stops,
                    onBack = { backClicked = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("trip_history_detail_screen").assertIsDisplayed()
        composeRule.onNodeWithText("9.2 km").assertIsDisplayed()
        composeRule.onNodeWithText("Metro Gate 2", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("trip_history_detail_back_button").performClick()
        assertTrue(backClicked)
    }

    private fun assertTrue(condition: Boolean) {
        org.junit.Assert.assertTrue(condition)
    }
}
