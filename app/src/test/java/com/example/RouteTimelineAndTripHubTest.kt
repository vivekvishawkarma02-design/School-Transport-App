package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.AppLanguage
import com.example.data.AppThemeMode
import com.example.model.BusStop
import com.example.model.BusTripSummary
import com.example.model.RouteShift
import com.example.model.TripEndedBy
import com.example.ui.ProvideAppLanguage
import com.example.ui.components.DriverFleetStatsBarCard
import com.example.ui.components.RouteMapCanvasCard
import com.example.ui.theme.SchoolTransportTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RouteTimelineAndTripHubTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun routeMapCanvasAndFleetKpisRenderCleanlyAt320dpAnd1_5xHindi() {
        val stops = listOf(
            BusStop(order = 1, stopName = "मुख्य द्वार", plannedTime = "07:30", lat = 28.610, lng = 77.200),
            BusStop(order = 2, stopName = "गांधी चौक", plannedTime = "07:42", lat = 28.618, lng = 77.212),
            BusStop(order = 3, stopName = "सेंट्रल स्कूल", plannedTime = "07:55", lat = 28.625, lng = 77.225),
        )
        val trips = listOf(
            BusTripSummary(
                orgId = "org_1",
                busKey = "bus_1",
                tripId = "tr_1",
                driverUid = "drv_1",
                shift = RouteShift.MORNING,
                date = "2026-12-27",
                startedAtMs = 1000L,
                endedAtMs = 5000L,
                endedBy = TripEndedBy.DRIVER,
                distanceKm = 14.2,
                pingsSent = 18,
                stopsReached = emptyList(),
                boardedCount = 24,
                droppedCount = 24,
                absentCount = 0,
                expireAtMs = 9999999L,
            ),
        )

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.5f)) {
                SchoolTransportTheme(themeMode = AppThemeMode.LIGHT) {
                    ProvideAppLanguage(language = AppLanguage.HINDI) {
                        Box(modifier = Modifier.width(320.dp)) {
                            androidx.compose.foundation.layout.Column {
                                RouteMapCanvasCard(
                                    stops = stops,
                                    isHindi = true,
                                    nextOrActiveOrder = 2,
                                    reachedOrders = setOf(1),
                                )
                                DriverFleetStatsBarCard(trips = trips, isHindi = true)
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("route_map_canvas_card").assertIsDisplayed()
        composeRule.onNodeWithTag("trip_history_kpi_grid").assertIsDisplayed()
        val mapBounds = composeRule.onNodeWithTag("route_map_canvas_card").getUnclippedBoundsInRoot()
        val kpiBounds = composeRule.onNodeWithTag("trip_history_kpi_grid").getUnclippedBoundsInRoot()
        assertTrue("Route map must stay inside 320dp: $mapBounds", mapBounds.right <= 320.dp)
        assertTrue("KPI grid must stay inside 320dp: $kpiBounds", kpiBounds.right <= 320.dp)
    }
}
