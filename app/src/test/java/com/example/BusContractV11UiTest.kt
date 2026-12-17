package com.example

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.example.data.AppLanguage
import com.example.data.AppThemeMode
import com.example.data.BoardingSyncDiagnostics
import com.example.data.TripLifecyclePhase
import com.example.data.TripSessionState
import com.example.data.TripSyncChip
import com.example.domain.BoardingConflictNotice
import com.example.domain.BoardingCounters
import com.example.domain.BoardingStopSection
import com.example.domain.IstDate
import com.example.domain.IstDateClassifier
import com.example.domain.LinkErrorCode
import com.example.domain.TimeProvider
import com.example.model.BoardingStatus
import com.example.model.BusLiveStatusCode
import com.example.model.BusLiveStatusNoteCode
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.BusSummary
import com.example.model.RouteShift
import com.example.model.TripMode
import com.example.ui.ProvideAppLanguage
import com.example.ui.screens.AllStudentsScreen
import com.example.ui.screens.BoardingScreen
import com.example.ui.screens.BoardingScreenState
import com.example.ui.screens.RunningTripScreen
import com.example.ui.theme.SchoolTransportTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h800dp")
class BusContractV11UiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val fixedNowMs =
        IstDateClassifier.daysBetween(IstDate(1970, 1, 1), IstDate(2026, 12, 17)) * 86_400_000L +
            8L * 3600_000L

    private val fixedClock = TimeProvider { fixedNowMs }

    private fun sampleBus(): BusSummary = BusSummary(
        schemaVersion = 1,
        orgId = "org_1",
        busKey = "bus_07",
        busName = "Bus 07",
        driverUids = listOf("uid_driver", "uid_helper"),
        status = BusStatus.ACTIVE,
        routes = listOf(
            BusRoute(
                routeName = "Morning Route",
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
    private fun TestWrapper(
        language: AppLanguage = AppLanguage.ENGLISH,
        content: @Composable () -> Unit
    ) {
        SchoolTransportTheme(themeMode = AppThemeMode.DARK) {
            ProvideAppLanguage(language = language) {
                Surface(modifier = Modifier.width(360.dp)) {
                    content()
                }
            }
        }
    }

    @Test
    fun `BoardingScreen shows neutral conflict without UID tail truncation info and permission error card`() {
        val bus = sampleBus()
        val stop = bus.routes.first().stops.first()
        val state = BoardingScreenState(
            busName = bus.busName,
            shift = RouteShift.MORNING,
            sections = listOf(BoardingStopSection(stop = stop, students = stop.students)),
            counters = BoardingCounters(total = 2, waiting = 2),
            syncDiagnostics = BoardingSyncDiagnostics(
                lastErrorCode = LinkErrorCode.NO_ACTIVE_DRIVER_MEMBERSHIP.diagnosticCode
            ),
            conflictNotice = BoardingConflictNotice("Diya Gupta", "889900", BoardingStatus.DROPPED),
            isChildKeysTruncated = true
        )

        composeRule.setContent {
            TestWrapper(AppLanguage.ENGLISH) {
                BoardingScreen(
                    state = state,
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
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("boarding_screen").performScrollToNode(hasTestTag("boarding_truncated_info"))
        composeRule.onNodeWithTag("boarding_truncated_info").assertIsDisplayed()

        composeRule.onNodeWithTag("boarding_screen").performScrollToNode(hasTestTag("boarding_permission_error_card"))
        composeRule.onNodeWithTag("boarding_permission_error_card").assertIsDisplayed()

        composeRule.onNodeWithTag("boarding_screen").performScrollToNode(hasTestTag("boarding_conflict_card"))
        composeRule.onNodeWithTag("boarding_conflict_card").assertIsDisplayed()
        composeRule.onNodeWithText("Diya Gupta updated by driver or helper", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("889900", substring = true).assertDoesNotExist()
    }

    @Test
    fun `BoardingScreen conflict notice in Hindi is neutral and hides UID tail`() {
        val bus = sampleBus()
        val stop = bus.routes.first().stops.first()
        val state = BoardingScreenState(
            busName = bus.busName,
            shift = RouteShift.MORNING,
            sections = listOf(BoardingStopSection(stop = stop, students = stop.students)),
            counters = BoardingCounters(total = 2, waiting = 2),
            conflictNotice = BoardingConflictNotice("Diya Gupta", "889900", BoardingStatus.BOARDED)
        )

        composeRule.setContent {
            TestWrapper(AppLanguage.HINDI) {
                BoardingScreen(
                    state = state,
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
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("boarding_screen").performScrollToNode(hasTestTag("boarding_conflict_card"))
        composeRule.onNodeWithTag("boarding_conflict_card").assertIsDisplayed()
        composeRule.onNodeWithText("Diya Gupta की स्थिति ड्राइवर या हेल्पर ने", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("889900", substring = true).assertDoesNotExist()
    }

    @Test
    fun `AllStudentsScreen toggles truncated roster info row`() {
        val bus = sampleBus()
        var showTruncated by mutableStateOf(true)

        composeRule.setContent {
            TestWrapper {
                AllStudentsScreen(
                    selectedBus = bus,
                    isDemoSource = false,
                    onNavigateAddBus = {},
                    showTruncatedNotice = showTruncated
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("all_students_screen").performScrollToNode(hasTestTag("all_students_truncated_info"))
        composeRule.onNodeWithTag("all_students_truncated_info").assertIsDisplayed()

        showTruncated = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("all_students_truncated_info").assertDoesNotExist()
    }

    @Test
    fun `RunningTripScreen hides live status selector when flag OFF or MANUAL mode`() {
        val stops = sampleBus().routes.first().stops
        var v11Enabled by mutableStateOf(false)
        var mode by mutableStateOf(TripMode.GPS)

        composeRule.setContent {
            TestWrapper {
                RunningTripScreen(
                    tripState = TripSessionState(
                        phase = TripLifecyclePhase.RUNNING,
                        tripMode = mode,
                        busKey = "bus_07",
                        busName = "Bus 07",
                        tripId = "TRIP_HIDE",
                        shift = RouteShift.MORNING,
                        stops = stops,
                        startedAtMs = fixedNowMs - 60_000L,
                        lastPingAtMs = fixedNowMs - 10_000L,
                        syncChip = TripSyncChip.SENDING_OK
                    ),
                    onEndTripConfirmed = {},
                    onBack = {},
                    timeProvider = fixedClock,
                    keepScreenOnEnabled = false,
                    busContractV11Enabled = v11Enabled
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("trip_live_status_selector").assertDoesNotExist()

        v11Enabled = true
        mode = TripMode.MANUAL
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("trip_live_status_selector").assertDoesNotExist()
    }

    @Test
    fun `RunningTripScreen live status selector switches status tiles and reason chips on GPS trip`() {
        val stops = sampleBus().routes.first().stops
        var selectedStatus by mutableStateOf(BusLiveStatusCode.RUNNING)
        var selectedNote by mutableStateOf<BusLiveStatusNoteCode?>(null)

        composeRule.setContent {
            TestWrapper {
                RunningTripScreen(
                    tripState = TripSessionState(
                        phase = TripLifecyclePhase.RUNNING,
                        tripMode = TripMode.GPS,
                        busKey = "bus_07",
                        busName = "Bus 07",
                        tripId = "TRIP_LIVE",
                        shift = RouteShift.MORNING,
                        stops = stops,
                        startedAtMs = fixedNowMs - 60_000L,
                        lastPingAtMs = fixedNowMs - 10_000L,
                        syncChip = TripSyncChip.SENDING_OK,
                        liveStatusCode = selectedStatus,
                        liveStatusNoteCode = selectedNote
                    ),
                    onEndTripConfirmed = {},
                    onBack = {},
                    timeProvider = fixedClock,
                    keepScreenOnEnabled = false,
                    busContractV11Enabled = true,
                    onSelectLiveStatus = { code, note ->
                        selectedStatus = code
                        selectedNote = note
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("running_trip_screen").performScrollToNode(hasTestTag("trip_live_status_selector"))
        composeRule.onNodeWithTag("trip_live_status_selector").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_status_note_traffic").assertDoesNotExist()

        // Tap DELAYED -> TRAFFIC & OTHER shown, TYRE & ENGINE hidden
        composeRule.onNodeWithTag("trip_status_btn_delayed").performClick()
        composeRule.waitForIdle()
        assertEquals(BusLiveStatusCode.DELAYED, selectedStatus)
        composeRule.onNodeWithTag("running_trip_screen").performScrollToNode(hasTestTag("running_open_boarding_button"))
        composeRule.onNodeWithTag("trip_status_note_traffic").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_status_note_other").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_status_note_tyre").assertDoesNotExist()
        composeRule.onNodeWithTag("trip_status_note_engine").assertDoesNotExist()

        // Select TRAFFIC
        composeRule.onNodeWithTag("trip_status_note_traffic").performClick()
        composeRule.waitForIdle()
        assertEquals(BusLiveStatusNoteCode.TRAFFIC, selectedNote)

        // Switch to BREAKDOWN -> TRAFFIC cleared, TYRE/ENGINE/OTHER shown
        composeRule.onNodeWithTag("running_trip_screen").performScrollToNode(hasTestTag("trip_live_status_selector"))
        composeRule.onNodeWithTag("trip_status_btn_breakdown").performClick()
        composeRule.waitForIdle()
        assertEquals(BusLiveStatusCode.BREAKDOWN, selectedStatus)
        assertNull(selectedNote)
        composeRule.onNodeWithTag("running_trip_screen").performScrollToNode(hasTestTag("running_open_boarding_button"))
        composeRule.onNodeWithTag("trip_status_note_tyre").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_status_note_engine").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_status_note_other").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_status_note_traffic").assertDoesNotExist()

        // Switch back to RUNNING -> reason chips hidden and note null
        composeRule.onNodeWithTag("running_trip_screen").performScrollToNode(hasTestTag("trip_live_status_selector"))
        composeRule.onNodeWithTag("trip_status_btn_running").performClick()
        composeRule.waitForIdle()
        assertEquals(BusLiveStatusCode.RUNNING, selectedStatus)
        assertNull(selectedNote)
        composeRule.onNodeWithTag("trip_status_note_tyre").assertDoesNotExist()
        composeRule.onNodeWithTag("trip_status_note_engine").assertDoesNotExist()
        composeRule.onNodeWithTag("trip_status_note_other").assertDoesNotExist()
    }
}
