package com.example

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.data.AppConfigState
import com.example.data.AppLanguage
import com.example.data.AppThemeMode
import com.example.data.DriverUiDataState
import com.example.model.BusStop
import com.example.model.BusTripSummary
import com.example.model.RouteShift
import com.example.model.TripEndedBy
import com.example.ui.DriverSessionInfo
import com.example.ui.ProvideAppLanguage
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.EndOfTripSummaryScreen
import com.example.ui.screens.LinkCheckScreen
import com.example.ui.screens.StopDetailScreen
import com.example.ui.screens.TripHistoryDetailScreen
import com.example.ui.theme.SchoolTransportTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h640dp")
class ComposeT13AuthAndDemoBadgeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `AuthScreen shows subtle Demo button even when useFirestoreDataSource is true`() {
        var demoClicked = false
        composeRule.setContent {
            SchoolTransportTheme(themeMode = AppThemeMode.LIGHT, isHindi = false) {
                ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                    AuthScreen(
                        isCheckingAutoSignIn = false,
                        useFirestoreDataSource = true,
                        isSetupIncomplete = false,
                        onFirebaseSignInSuccess = {},
                        onEnterDemoMode = { demoClicked = true }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("demo_mode_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("demo_mode_button").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("demo_mode_button").performClick()
        assertTrue(demoClicked)
    }

    @Test
    fun `AuthScreen shows setup incomplete error and disables Google sign-in while keeping Demo accessible`() {
        var demoClicked = false
        composeRule.setContent {
            SchoolTransportTheme(themeMode = AppThemeMode.LIGHT, isHindi = true) {
                ProvideAppLanguage(language = AppLanguage.HINDI) {
                    AuthScreen(
                        isCheckingAutoSignIn = false,
                        useFirestoreDataSource = true,
                        isSetupIncomplete = true,
                        onFirebaseSignInSuccess = {},
                        onEnterDemoMode = { demoClicked = true }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("setup_incomplete_error").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("demo_mode_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("demo_mode_button").performClick()
        assertTrue(demoClicked)
    }

    @Test
    fun `StopDetailScreen shows demo_data_badge when isDemoMode is true`() {
        composeRule.setContent {
            SchoolTransportTheme(themeMode = AppThemeMode.LIGHT, isHindi = false) {
                ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                    StopDetailScreen(
                        stop = BusStop(order = 1, stopName = "Main Gate"),
                        routeName = "Morning Route",
                        onBack = {},
                        isDemoMode = true
                    )
                }
            }
        }
        composeRule.onNodeWithTag("demo_data_badge", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `LinkCheckScreen shows demo_data_badge when demo guest in release config`() {
        composeRule.setContent {
            SchoolTransportTheme(themeMode = AppThemeMode.LIGHT, isHindi = false) {
                ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                    LinkCheckScreen(
                        session = DriverSessionInfo(uid = "demo_driver_01", isDemoGuest = true),
                        dataState = DriverUiDataState(),
                        selectedBus = null,
                        config = AppConfigState(useFirestoreDataSource = true),
                        onBack = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("demo_data_badge", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `EndOfTripSummaryScreen shows demo_data_badge when isDemoMode is true`() {
        composeRule.setContent {
            SchoolTransportTheme(themeMode = AppThemeMode.LIGHT, isHindi = false) {
                ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                    EndOfTripSummaryScreen(
                        summary = BusTripSummary(
                            orgId = "demo_org",
                            busKey = "bus1",
                            tripId = "t1",
                            driverUid = "demo_driver_01",
                            shift = RouteShift.MORNING,
                            date = "2026-12-22",
                            startedAtMs = 1_700_000_000_000L,
                            endedAtMs = 1_700_001_800_000L,
                            endedBy = TripEndedBy.DRIVER,
                            distanceKm = 4.2,
                            pingsSent = 10,
                            stopsReached = emptyList(),
                            boardedCount = 3,
                            droppedCount = 3,
                            absentCount = 0,
                            expireAtMs = 1_700_700_000_000L
                        ),
                        busName = "Bus 1",
                        routeStops = emptyList(),
                        onDone = {},
                        isDemoMode = true
                    )
                }
            }
        }
        composeRule.onNodeWithTag("demo_data_badge", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `TripHistoryDetailScreen shows demo_data_badge when isDemoMode is true`() {
        composeRule.setContent {
            SchoolTransportTheme(themeMode = AppThemeMode.LIGHT, isHindi = false) {
                ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                    TripHistoryDetailScreen(
                        trip = BusTripSummary(
                            orgId = "demo_org",
                            busKey = "bus1",
                            tripId = "t1",
                            driverUid = "demo_driver_01",
                            shift = RouteShift.MORNING,
                            date = "2026-12-22",
                            startedAtMs = 1_700_000_000_000L,
                            endedAtMs = 1_700_001_800_000L,
                            endedBy = TripEndedBy.DRIVER,
                            distanceKm = 4.2,
                            pingsSent = 10,
                            stopsReached = emptyList(),
                            boardedCount = 3,
                            droppedCount = 3,
                            absentCount = 0,
                            expireAtMs = 1_700_700_000_000L
                        ),
                        busName = "Bus 1",
                        routeStops = emptyList(),
                        onBack = {},
                        isDemoMode = true
                    )
                }
            }
        }
        composeRule.onNodeWithTag("demo_data_badge", useUnmergedTree = true).assertIsDisplayed()
    }
}
