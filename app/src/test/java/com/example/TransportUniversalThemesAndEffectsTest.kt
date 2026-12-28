package com.example

import com.example.domain.DriverRouteGameAndCommunityEngine
import com.example.domain.TransportFeedbackEffectsCatalog
import com.example.ui.design.TransportUiPattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransportUniversalThemesAndEffectsTest {

    @Test
    fun `transport exposes 10 unified themes 13 regional languages and 520 feedback effects`() {
        assertEquals(10, TransportUiPattern.entries.size)
        assertEquals(10, TransportUiPattern.entries.map { it.wireValue }.toSet().size)
        assertEquals(13, DriverRouteGameAndCommunityEngine.regionalLanguages.size)
        assertTrue(DriverRouteGameAndCommunityEngine.regionalLanguages.any { it.code == "en" })
        assertTrue(DriverRouteGameAndCommunityEngine.regionalLanguages.any { it.code == "hi" })
        assertEquals(520, TransportFeedbackEffectsCatalog.allEffects.size)
        assertEquals(520, TransportFeedbackEffectsCatalog.allEffects.map { it.id }.toSet().size)
    }
}
