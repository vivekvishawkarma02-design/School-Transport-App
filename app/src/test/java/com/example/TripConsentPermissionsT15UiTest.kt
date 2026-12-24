package com.example

import android.Manifest
import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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

    @Test
    fun coarseOnlyLocationShowsCoarseSpecificRationaleCopy() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS
        )
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

        composeRule.setContent {
            SchoolTransportTheme(themeMode = AppThemeMode.LIGHT) {
                ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                    TripConsentFlowScreen(
                        bus = bus,
                        shift = RouteShift.MORNING,
                        locationNoticeUrl = "",
                        isDemoMode = false,
                        tripMode = TripMode.GPS,
                        onAllReadyStartTrip = {},
                        onBack = {}
                    )
                }
            }
        }
        tapAgreeButton()
        composeRule.onNodeWithTag("trip_permission_rationale_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_permission_rationale_coarse").assertIsDisplayed()
        composeRule.onNodeWithText("Turn On Precise Location").assertIsDisplayed()
    }

    @Test
    fun launcherDenialRoutesToDistinctAllDeniedCoarseDeniedAndNotificationDeniedStates() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS
        )
        var nextResultMap: Map<String, Boolean> = emptyMap()
        var nextBoolResult = false
        val fakeRegistryOwner = object : androidx.activity.result.ActivityResultRegistryOwner {
            override val activityResultRegistry = object : androidx.activity.result.ActivityResultRegistry() {
                @Suppress("UNCHECKED_CAST")
                override fun <I, O> onLaunch(
                    requestCode: Int,
                    contract: androidx.activity.result.contract.ActivityResultContract<I, O>,
                    input: I,
                    options: androidx.core.app.ActivityOptionsCompat?
                ) {
                    when (contract) {
                        is androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions ->
                            dispatchResult(requestCode, nextResultMap)
                        is androidx.activity.result.contract.ActivityResultContracts.RequestPermission ->
                            dispatchResult(requestCode, nextBoolResult)
                    }
                }
            }
        }

        // Case 1: Both fine & coarse denied -> LOCATION_ALL_DENIED
        nextResultMap = mapOf(
            Manifest.permission.ACCESS_FINE_LOCATION to false,
            Manifest.permission.ACCESS_COARSE_LOCATION to false
        )
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.activity.compose.LocalActivityResultRegistryOwner provides fakeRegistryOwner
            ) {
                SchoolTransportTheme(themeMode = AppThemeMode.LIGHT) {
                    ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                        TripConsentFlowScreen(
                            bus = bus,
                            shift = RouteShift.MORNING,
                            locationNoticeUrl = "",
                            isDemoMode = false,
                            tripMode = TripMode.GPS,
                            onAllReadyStartTrip = {},
                            onBack = {}
                        )
                    }
                }
            }
        }
        tapAgreeButton()
        composeRule.onNodeWithTag("grant_permission_button").performClick()
        composeRule.onNodeWithTag("trip_permission_denied_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("perm_denied_reason_location_all").assertIsDisplayed()
        composeRule.onNodeWithText("Location Permission Is Off").assertIsDisplayed()
        composeRule.onNodeWithTag("open_app_settings_button").assertIsDisplayed()
        composeRule.onNodeWithTag("perm_denied_retry_button").assertIsDisplayed()
        composeRule.onNodeWithTag("perm_denied_back_button").assertIsDisplayed()

        // Case 2: Grant coarse, deny fine -> LOCATION_COARSE_ONLY
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        nextResultMap = mapOf(
            Manifest.permission.ACCESS_FINE_LOCATION to false,
            Manifest.permission.ACCESS_COARSE_LOCATION to true
        )
        composeRule.onNodeWithTag("perm_denied_retry_button").performClick()
        composeRule.onNodeWithTag("trip_permission_rationale_coarse").assertIsDisplayed()
        composeRule.onNodeWithTag("grant_permission_button").performClick()
        composeRule.onNodeWithTag("perm_denied_reason_location_coarse").assertIsDisplayed()
        composeRule.onNodeWithText("Precise Location Is Turned Off").assertIsDisplayed()

        // Case 3: Grant fine, deny notification -> NOTIFICATION_DENIED
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        nextBoolResult = false
        composeRule.onNodeWithTag("perm_denied_retry_button").performClick()
        composeRule.onNodeWithTag("trip_permission_rationale_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("grant_permission_button").performClick()
        composeRule.onNodeWithTag("perm_denied_reason_notification").assertIsDisplayed()
        composeRule.onNodeWithText("Notification Permission Is Off").assertIsDisplayed()
    }
}
