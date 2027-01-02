package com.example.ui.screens

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.data.TripLifecyclePhase
import com.example.data.TripSessionState
import com.example.model.BusSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

internal enum class PreTripCommand { CHECKLIST, FIRST_STOP }

// The future recognizer owns capture only while collected. No microphone in this build.
internal fun interface PreTripVoiceSource {
    fun commands(): Flow<PreTripCommand>
}

internal object SilentPreTripSource : PreTripVoiceSource {
    override fun commands(): Flow<PreTripCommand> = emptyFlow()
}

internal fun TripSessionState.acceptsPreTripVoice(): Boolean =
    phase == TripLifecyclePhase.IDLE && unclosedTripRecovery == null && pendingOfflineEnd == null

@Composable
internal fun PreTripVoiceBinding(
    trip: TripSessionState,
    bus: BusSummary,
    source: PreTripVoiceSource = SilentPreTripSource,
    onChecklist: () -> Unit
) {
    if (!trip.acceptsPreTripVoice()) return
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val latestBus = rememberUpdatedState(bus)
    val open = rememberUpdatedState(onChecklist)
    LaunchedEffect(owner, bus.orgId, bus.busKey, source) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            source.commands().collect { command ->
                when (command) {
                    PreTripCommand.CHECKLIST -> open.value()
                    PreTripCommand.FIRST_STOP -> {
                        val stop = latestBus.value.routes.firstOrNull()?.stops?.minByOrNull { it.order }
                        if (stop != null && stop.stopName.isNotBlank()) {
                            Toast.makeText(context, stop.stopName, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }
}
