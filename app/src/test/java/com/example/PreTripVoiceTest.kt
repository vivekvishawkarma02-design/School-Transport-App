package com.example

import com.example.data.TripLifecyclePhase
import com.example.data.TripSessionState
import com.example.ui.screens.SilentPreTripSource
import com.example.ui.screens.acceptsPreTripVoice
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PreTripVoiceTest {
    @Test fun onlyIdleTripsAcceptCommands() {
        TripLifecyclePhase.entries.forEach { phase ->
            assertEquals(phase == TripLifecyclePhase.IDLE, TripSessionState(phase = phase).acceptsPreTripVoice())
        }
    }

    @Test fun stubProducesNoCommands() = runBlocking {
        assertNull(SilentPreTripSource.commands().firstOrNull())
    }
}
