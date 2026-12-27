package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.domain.TransportServiceMode
import com.example.domain.TransportServiceModePlanner
import com.example.ui.design.UiPreferencesStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TransportServiceModeTest {

    @Test
    fun `UiPreferencesStore persists school vs coaching shuttle mode`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(TransportServiceMode.SCHOOL_SHUTTLE, UiPreferencesStore.getTransportServiceMode(ctx))

        UiPreferencesStore.setTransportServiceMode(ctx, TransportServiceMode.COACHING_BATCH_SHUTTLE)
        assertEquals(TransportServiceMode.COACHING_BATCH_SHUTTLE, UiPreferencesStore.getTransportServiceMode(ctx))
    }

    @Test
    fun `slot planner builds batch slots for coaching mode and pickup-drop shifts for school mode`() {
        val schoolSlots = TransportServiceModePlanner.buildSlotSummaries(TransportServiceMode.SCHOOL_SHUTTLE, 2, 24)
        val coachingSlots = TransportServiceModePlanner.buildSlotSummaries(TransportServiceMode.COACHING_BATCH_SHUTTLE, 2, 24)
        assertEquals(2, schoolSlots.size)
        assertEquals(3, coachingSlots.size)
    }

    @Test
    fun `route game and assistant support 13 regional languages and offline scoring`() {
        val questions = com.example.domain.DriverRouteGameAndCommunityEngine.safetyQuestions
        val answers = questions.associate { it.id to it.correctIndex }
        val (correct, total) = com.example.domain.DriverRouteGameAndCommunityEngine.scoreChallenge(answers)
        assertEquals(total, correct)
        assertEquals(13, com.example.domain.DriverRouteGameAndCommunityEngine.regionalLanguages.size)

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        UiPreferencesStore.saveRouteGameBestScore(ctx, correct)
        assertEquals(correct, UiPreferencesStore.getRouteGameBestScore(ctx))

        val reply = com.example.domain.DriverRouteGameAndCommunityEngine.answerRouteAssistant(
            "coaching batch slots?", TransportServiceMode.COACHING_BATCH_SHUTTLE, 3, 42
        )
        assert(reply.contains("42"))
    }

    @Test
    fun `academy shuttle mode pattern lock pretrip checklist and analytics work cleanly`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(TransportServiceMode.ACADEMY_SHUTTLE, TransportServiceMode.fromWire("academy"))
        val academySlots = TransportServiceModePlanner.buildSlotSummaries(TransportServiceMode.ACADEMY_SHUTTLE, 2, 30)
        assertEquals(3, academySlots.size)

        UiPreferencesStore.setSchoolDefaultUiPattern(ctx, com.example.ui.design.TransportUiPattern.CLEAN_PAPER)
        assertEquals(com.example.ui.design.TransportUiPattern.CLEAN_PAPER, UiPreferencesStore.getUiPattern(ctx))
        UiPreferencesStore.setUiPatternOverride(ctx, com.example.ui.design.TransportUiPattern.ROYAL_CAMPUS)
        UiPreferencesStore.setSchoolDefaultUiPattern(ctx, com.example.ui.design.TransportUiPattern.AURORA_GLASS)
        assertEquals(com.example.ui.design.TransportUiPattern.ROYAL_CAMPUS, UiPreferencesStore.getUiPattern(ctx))
        UiPreferencesStore.clearUiPatternOverride(ctx)
        assertEquals(com.example.ui.design.TransportUiPattern.AURORA_GLASS, UiPreferencesStore.getUiPattern(ctx))

        UiPreferencesStore.savePreTripChecklist(
            context = ctx,
            busKey = "bus_7",
            state = com.example.ui.design.PreTripChecklistState(
                brakesOk = true,
                kitOk = true,
                doorsOk = false,
                helplineOk = true,
                startOdometerKm = "42100"
            )
        )
        val restored = UiPreferencesStore.getPreTripChecklist(ctx, "bus_7")
        assertTrue(restored.brakesOk)
        assertEquals("42100", restored.startOdometerKm)

        val entries = listOf(
            UiPreferencesStore.DriverVehicleLogEntry("l1", "2026-12-27 07:00", "FUEL", "42100", "12.0", "Morning diesel"),
            UiPreferencesStore.DriverVehicleLogEntry("l2", "2026-12-27 14:00", "ODO", "42148", "", "Drop complete")
        )
        val summary = com.example.domain.VehicleLogAnalytics.summarize(entries)
        assertEquals(48, summary.kmSpan)
        assertEquals(12.0, summary.totalFuelLitresOrRupees, 0.01)
        assertEquals(4.0, summary.estimatedKmPerUnit ?: 0.0, 0.01)
        val handover = com.example.domain.VehicleLogAnalytics.buildShiftHandoverReport("Bus 07", TransportServiceMode.SCHOOL_SHUTTLE, entries, "42100")
        assertTrue(handover.contains("42100"))
        assertTrue(handover.contains("48 km"))
    }
}
