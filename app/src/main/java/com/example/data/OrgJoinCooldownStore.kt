package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.OrgJoinCooldownState
import kotlinx.coroutines.flow.first

private val Context.orgJoinCooldownDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "org_join_cooldown"
)

interface OrgJoinCooldownStore {
    suspend fun load(): OrgJoinCooldownState
    suspend fun save(state: OrgJoinCooldownState)
    suspend fun clear()
}

class InMemoryOrgJoinCooldownStore : OrgJoinCooldownStore {
    private var current = OrgJoinCooldownState()
    override suspend fun load(): OrgJoinCooldownState = current
    override suspend fun save(state: OrgJoinCooldownState) {
        current = state
    }

    override suspend fun clear() {
        current = OrgJoinCooldownState()
    }
}

/**
 * Persists wrong-code cooldown state in Jetpack DataStore so restarting the app
 * does not bypass accidental-typo cooldown. Uses monotonic elapsedRealtime values only.
 */
class DataStoreOrgJoinCooldownStore(context: Context) : OrgJoinCooldownStore {
    private val appContext = context.applicationContext

    private val keyFailures = intPreferencesKey("consecutive_failures")
    private val keyDurationMs = longPreferencesKey("cooldown_duration_ms")
    private val keyStartedElapsedMs = longPreferencesKey("cooldown_started_elapsed_ms")
    private val keyLastElapsedMs = longPreferencesKey("last_recorded_elapsed_ms")

    override suspend fun load(): OrgJoinCooldownState {
        val prefs = appContext.orgJoinCooldownDataStore.data.first()
        return OrgJoinCooldownState(
            consecutiveFailures = (prefs[keyFailures] ?: 0).coerceAtLeast(0),
            cooldownDurationMs = (prefs[keyDurationMs] ?: 0L).coerceAtLeast(0L),
            cooldownStartedElapsedMs = (prefs[keyStartedElapsedMs] ?: 0L).coerceAtLeast(0L),
            lastRecordedElapsedMs = (prefs[keyLastElapsedMs] ?: 0L).coerceAtLeast(0L)
        )
    }

    override suspend fun save(state: OrgJoinCooldownState) {
        appContext.orgJoinCooldownDataStore.edit { prefs ->
            prefs[keyFailures] = state.consecutiveFailures.coerceAtLeast(0)
            prefs[keyDurationMs] = state.cooldownDurationMs.coerceAtLeast(0L)
            prefs[keyStartedElapsedMs] = state.cooldownStartedElapsedMs.coerceAtLeast(0L)
            prefs[keyLastElapsedMs] = state.lastRecordedElapsedMs.coerceAtLeast(0L)
        }
    }

    override suspend fun clear() {
        appContext.orgJoinCooldownDataStore.edit { prefs ->
            prefs.clear()
        }
    }
}
