package com.example

import android.Manifest
import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppLanguage
import com.example.data.AppThemeMode
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusSummary
import com.example.model.RouteShift
import com.example.model.TripMode
import com.example.ui.ProvideAppLanguage
import com.example.ui.screens.TripConsentFlowScreen
import com.example.ui.theme.SchoolTransportTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TripConsentPermissionsT15UiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val bus = BusSummary(
        schemaVersion = 1,
        orgId = "org_t15",
        busKey = "bus_t15",
        busName = "Bus 15",
        driverUids = listOf("uid_t15"),
        status = BusStatus.ACTIVE,
        routes = listOf(
            BusRoute(
                routeName = "Morning",
                shift = RouteShift.MORNING,
                stops = listOf(BusStop(order = 1, stopName = "Stop A", lat = 28.62, lng = 77.36))
            )
        )
    )

    private fun tapAgreeButton() {
        composeRule.onNodeWithTag("trip_consent_screen")
            .performScrollToNode(hasTestTag("trip_consent_agree_button"))
        composeRule.onNodeWithTag("trip_consent_agree_button").performClick()
    }

    @Test
    fun locationDeniedShowsLocationRationaleWithoutCrash() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS
        )
        var started = false
        composeRule.setContent {
            SchoolTransportTheme(themeMode = AppThemeMode.LIGHT) {
                ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                    TripConsentFlowScreen(
                        bus = bus,
                        shift = RouteShift.MORNING,
                        locationNoticeUrl = "",
                        isDemoMode = false,
                        tripMode = TripMode.GPS,
                        onAllReadyStartTrip = { started = true },
                        onBack = {}
                    )
                }
            }
        }
        tapAgreeButton()
        composeRule.onNodeWithTag("trip_permission_rationale_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("grant_permission_button").assertIsDisplayed()
        assertFalse(started)
    }

    @Test
    fun coarseOnlyLocationStillRoutesToLocationRationaleWithoutCrash() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS
        )
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

        var started = false
        composeRule.setContent {
            SchoolTransportTheme(themeMode = AppThemeMode.LIGHT) {
                ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                    TripConsentFlowScreen(
                        bus = bus,
                        shift = RouteShift.MORNING,
                        locationNoticeUrl = "",
                        isDemoMode = false,
                        tripMode = TripMode.GPS,
                        onAllReadyStartTrip = { started = true },
                        onBack = {}
                    )
                }
            }
        }
        tapAgreeButton()
        composeRule.onNodeWithTag("trip_permission_rationale_screen").assertIsDisplayed()
        assertFalse(started)
    }

    @Test
    fun notificationsDeniedWithFineLocationShowsNotificationRationaleWithoutCrash() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        var started = false
        composeRule.setContent {
            SchoolTransportTheme(themeMode = AppThemeMode.LIGHT) {
                ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                    TripConsentFlowScreen(
                        bus = bus,
                        shift = RouteShift.MORNING,
                        locationNoticeUrl = "",
                        isDemoMode = false,
                        tripMode = TripMode.GPS,
                        onAllReadyStartTrip = { started = true },
                        onBack = {}
                    )
                }
            }
        }
        tapAgreeButton()
        composeRule.onNodeWithTag("trip_permission_rationale_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("grant_permission_button").assertIsDisplayed()
        assertFalse(started)
    }

    @Test
    fun manualModeStartsWithoutLocationOrNotificationPermissions() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS
        )
        var started = false
        composeRule.setContent {
            SchoolTransportTheme(themeMode = AppThemeMode.LIGHT) {
                ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                    TripConsentFlowScreen(
                        bus = bus,
                        shift = RouteShift.MORNING,
                        locationNoticeUrl = "",
                        isDemoMode = false,
                        tripMode = TripMode.MANUAL,
                        onAllReadyStartTrip = { started = true },
                        onBack = {}
                    )
                }
            }
        }
        tapAgreeButton()
        assertTrue(started)
    }
}
