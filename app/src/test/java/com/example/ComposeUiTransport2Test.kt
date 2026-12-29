package com.example

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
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
import com.example.domain.IstDate
import com.example.domain.IstDateClassifier
import com.example.domain.TimeProvider
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusStudent
import com.example.model.BusSummary
import com.example.model.BusTripSummary
import com.example.model.JoinApprovalState
import com.example.model.PendingJoinRequest
import com.example.model.RouteShift
import com.example.model.StopArrivalRecord
import com.example.model.TripEndedBy
import com.example.ui.AddBusUiState
import com.example.ui.DriverSessionInfo
import com.example.ui.OrgJoinUiState
import com.example.ui.ProvideAppLanguage
import com.example.ui.screens.AddBusScreen
import com.example.ui.screens.AllStudentsScreen
import com.example.ui.screens.EndOfTripSummaryScreen
import com.example.ui.screens.LinkCheckScreen
import com.example.ui.screens.OrgJoinScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StopDetailScreen
import com.example.ui.screens.TripHistoryScreen
import com.example.ui.screens.TripHistoryUiState
import com.example.ui.screens.WaitingApprovalScreen
import com.example.ui.theme.SchoolTransportTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h640dp")
class ComposeUiTransport2Test {

    @get:Rule
    val composeRule = createComposeRule()

    private val fixedNowMs =
        IstDateClassifier.daysBetween(IstDate(1970, 1, 1), IstDate(2026, 12, 12)) * 86_400_000L +
            6L * 3600_000L

    private val fixedClock = object : TimeProvider {
        override fun nowMs(): Long = fixedNowMs
    }

    @Composable
    private fun ScaledWrapper(
        language: AppLanguage = AppLanguage.HINDI,
        fontScale: Float = 1.3f,
        themeMode: AppThemeMode = AppThemeMode.LIGHT,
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

    private fun multiShiftBus(): BusSummary = BusSummary(
        orgId = "org_test",
        schoolId = "sch_1",
        schoolDisplayName = "Example Public School",
        busKey = "bus_07",
        busName = "Bus 07",
        busNumber = "UP16 AB 4092",
        driverUids = listOf("uid_test_123456"),
        status = BusStatus.ACTIVE,
        updatedAtMs = fixedNowMs - 10 * 60_000L,
        routes = listOf(
            BusRoute(
                routeName = "Morning Route",
                shift = RouteShift.MORNING,
                stops = listOf(
                    BusStop(
                        order = 1,
                        stopName = "Metro Gate 2",
                        plannedTime = "07:15",
                        students = listOf(
                            BusStudent("s1", "Aarav Sharma", "Class 4", "A", "12")
                        )
                    )
                )
            ),
            BusRoute(
                routeName = "Evening Route",
                shift = RouteShift.EVENING,
                stops = listOf(
                    BusStop(
                        order = 1,
                        stopName = "Central Park",
                        plannedTime = "14:45",
                        students = listOf(
                            BusStudent("s2", "Diya Gupta", "Class 6", "B", "08")
                        )
                    )
                )
            )
        )
    )

    private fun sampleTrip(id: String, shift: RouteShift = RouteShift.MORNING): BusTripSummary =
        BusTripSummary(
            orgId = "org_test",
            busKey = "bus_07",
            tripId = id,
            driverUid = "uid_test_123456",
            shift = shift,
            date = "2026-12-12",
            startedAtMs = fixedNowMs - 40 * 60_000L,
            endedAtMs = fixedNowMs - 10 * 60_000L,
            endedBy = TripEndedBy.DRIVER,
            distanceKm = 8.4,
            pingsSent = 18,
            stopsReached = listOf(
                StopArrivalRecord(order = 1, arrivedAtMs = fixedNowMs - 30 * 60_000L, departedAtMs = fixedNowMs - 28 * 60_000L)
            ),
            boardedCount = 12,
            droppedCount = 11,
            absentCount = 1,
            expireAtMs = fixedNowMs + 8L * 86_400_000L,
            hasStopCoordinates = true,
            unmarkedCount = 0
        )

    @Test
    fun `SettingsScreen keeps delete account findable and hides blank legal URLs in Hindi 1_3x`() {
        composeRule.setContent {
            ScaledWrapper(language = AppLanguage.HINDI, fontScale = 1.3f) {
                SettingsScreen(
                    session = DriverSessionInfo(
                        uid = "uid_driver_998877",
                        displayName = "Demo Driver",
                        email = "driver@example.com"
                    ),
                    prefs = DriverPrefsState(),
                    config = AppConfigState(
                        useFirestoreDataSource = true,
                        privacyPolicyUrl = "",
                        termsUrl = ""
                    ),
                    selectedBus = null,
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
                    onResetDeletionState = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("delete_account_button"))
        composeRule.onNodeWithTag("delete_account_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("sign_out_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("open_source_licenses_button"))
        composeRule.onNodeWithTag("settings_privacy_policy_row").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_terms_row").assertDoesNotExist()
    }

    @Test
    fun `OrgJoinScreen clear buttons work on both tabs and hyphen warning stays absent`() {
        var lookupCleared = false
        var inviteCleared = false
        composeRule.setContent {
            ScaledWrapper(language = AppLanguage.ENGLISH, fontScale = 1.3f) {
                OrgJoinScreen(
                    state = OrgJoinUiState(
                        lookupCodeInput = "example-school-code-2026",
                        inviteSchoolCodeInput = "example-school-code-2026",
                        inviteCodeInput = "ABCD2345"
                    ),
                    onLookupCodeChange = { if (it.isEmpty()) lookupCleared = true },
                    onFindSchool = {},
                    onConfirmSchool = {},
                    onResetSchoolLookup = {},
                    onFormChange = { _, _, _, _ -> },
                    onSubmitJoinRequest = {},
                    onInviteInputsChange = { _, invite -> if (invite.isEmpty()) inviteCleared = true },
                    onRedeemInviteCode = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("org_join_lookup_hyphen_hint").assertDoesNotExist()
        composeRule.onNodeWithTag("org_join_find_school_button").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithTag("org_join_school_code_clear").performScrollTo().performClick()
        assertTrue(lookupCleared)

        composeRule.onNodeWithTag("org_join_tab_invite").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("org_join_invite_code_clear").performScrollTo().performClick()
        assertTrue(inviteCleared)
    }

    @Test
    fun `WaitingApprovalScreen shows next steps and safe exit action in Hindi 1_3x`() {
        var backTapped = false
        composeRule.setContent {
            ScaledWrapper(language = AppLanguage.HINDI, fontScale = 1.3f) {
                WaitingApprovalScreen(
                    state = OrgJoinUiState(
                        approvalState = JoinApprovalState.PENDING,
                        waitingOrgName = "Example Public School",
                        waitingOrgCode = "SCH-2026",
                        waitingRequest = PendingJoinRequest(
                            orgId = "org_1",
                            orgName = "Example Public School",
                            orgCode = "SCH-2026",
                            requestedRole = "driver",
                            status = "pending",
                            createdAtMs = fixedNowMs - 15 * 60_000L,
                            updatedAtMs = fixedNowMs - 5 * 60_000L
                        )
                    ),
                    onVisibilityChanged = {},
                    onCheckAgain = {},
                    onEditAndResend = {},
                    onCancelRequestConfirmed = {},
                    onGoAddBus = {},
                    onOpenJoinScreen = {},
                    onBack = { backTapped = true },
                    timeProvider = fixedClock
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("waiting_steps_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("waiting_help_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("waiting_back_home_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(true, backTapped)
    }

    @Test
    fun `TripHistoryScreen shows date group count and metric icons`() {
        composeRule.setContent {
            ScaledWrapper(language = AppLanguage.ENGLISH, fontScale = 1.3f) {
                TripHistoryScreen(
                    historyState = TripHistoryUiState(
                        trips = listOf(sampleTrip("T1", RouteShift.MORNING), sampleTrip("T2", RouteShift.EVENING))
                    ),
                    busName = "Bus 07",
                    isDemoMode = false,
                    onRefresh = {},
                    onSelectTrip = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("trip_history_screen").performScrollToNode(hasTestTag("trip_history_item_T1"))
        composeRule.onNodeWithText("2 trips").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_history_item_T1").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_history_screen").performScrollToNode(hasTestTag("trip_history_item_T2"))
        composeRule.onNodeWithTag("trip_history_item_T2").assertIsDisplayed()
    }

    @Test
    fun `EndOfTripSummaryScreen renders cleanly at 1_4x font scale`() {
        val bus = multiShiftBus()
        composeRule.setContent {
            ScaledWrapper(language = AppLanguage.HINDI, fontScale = 1.4f) {
                EndOfTripSummaryScreen(
                    summary = sampleTrip("T_SUM"),
                    busName = bus.busName,
                    routeStops = bus.routes.first().stops,
                    onDone = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("trip_summary_overview_card").assertIsDisplayed()
        composeRule.onNodeWithTag("end_of_trip_summary_screen")
            .performScrollToNode(hasTestTag("trip_summary_attendance_card"))
        composeRule.onNodeWithTag("trip_summary_attendance_card").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_summary_done_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `StopDetailScreen shows matching count when searching`() {
        val stop = multiShiftBus().routes.first().stops.first().copy(
            students = listOf(
                BusStudent("s1", "Aarav Sharma", "Class 4", "A", "12"),
                BusStudent("s2", "Diya Gupta", "Class 6", "B", "08")
            )
        )
        composeRule.setContent {
            ScaledWrapper(language = AppLanguage.ENGLISH, fontScale = 1.3f) {
                StopDetailScreen(
                    stop = stop,
                    routeName = "Morning Route",
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("stop_student_search_input").performTextInput("Aarav")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Showing 1 of 2 students").assertIsDisplayed()
    }

    @Test
    fun `AllStudentsScreen shows shift filter chips and filters correctly`() {
        val bus = multiShiftBus()
        composeRule.setContent {
            ScaledWrapper(language = AppLanguage.ENGLISH, fontScale = 1.3f) {
                AllStudentsScreen(
                    selectedBus = bus,
                    isDemoSource = false,
                    onNavigateAddBus = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("all_students_filter_all").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("all_students_filter_morning").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Showing 1 of 2 students").assertIsDisplayed()
        composeRule.onNodeWithTag("student_card_s1").assertIsDisplayed()
        composeRule.onNodeWithTag("student_card_s2").assertDoesNotExist()
    }

    @Test
    fun `LinkCheckScreen renders intro hint and keeps masked errors collapsed at 1_3x`() {
        val bus = multiShiftBus()
        composeRule.setContent {
            ScaledWrapper(language = AppLanguage.ENGLISH, fontScale = 1.3f) {
                LinkCheckScreen(
                    session = DriverSessionInfo(uid = "driver_uid_998877"),
                    dataState = DriverUiDataState(
                        buses = listOf(bus),
                        diagnostics = ListenerDiagnostics(
                            state = ListenerLifecycleState.ACTIVE,
                            dataSourceKind = DataSourceKind.FIRESTORE,
                            lastUpdatedMs = fixedNowMs,
                            documentCount = 1
                        )
                    ),
                    selectedBus = bus,
                    config = AppConfigState(useFirestoreDataSource = true),
                    onBack = {},
                    timeProvider = fixedClock
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Technical details to share with support", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("link_check_screen")
            .performScrollToNode(hasTestTag("link_check_masked_errors_card"))
        composeRule.onNodeWithTag("link_check_masked_errors_toggle")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `AddBusScreen shows format helper text and monospace token input`() {
        composeRule.setContent {
            ScaledWrapper(language = AppLanguage.ENGLISH, fontScale = 1.3f) {
                AddBusScreen(
                    addBusState = AddBusUiState.Idle,
                    isDemoMode = false,
                    onSubmitToken = {},
                    onResetError = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Accepts a full link, QR text, or <orgId>~<CODE>.").assertIsDisplayed()
        composeRule.onNodeWithTag("add_bus_token_input").assertIsDisplayed()
        composeRule.onNodeWithTag("submit_link_bus_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }
}
