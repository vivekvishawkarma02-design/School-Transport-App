package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.domain.TransportServiceMode
import com.example.domain.TransportServiceModePlanner
import com.example.ui.design.UiPreferencesStore
import org.junit.Assert.assertEquals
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
}
