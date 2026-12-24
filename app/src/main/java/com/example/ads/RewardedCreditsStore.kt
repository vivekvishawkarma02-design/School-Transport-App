package com.example.ads

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.TimeProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest
import java.security.SecureRandom

private val Context.rewardedCreditsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "transport_rewarded_credits"
)

data class RewardedCreditsSnapshot(
    val credits: Int = 0,
    val expiresAtMs: Long? = null,
    val wasTamperReset: Boolean = false
) {
    fun isExpired(nowMs: Long): Boolean = expiresAtMs != null && nowMs > expiresAtMs
}

interface RewardedCreditsGateway {
    val state: StateFlow<RewardedCreditsSnapshot>
    suspend fun loadCredits(nowMs: Long): RewardedCreditsSnapshot
    suspend fun grantEarnedCredit(nowMs: Long): RewardedCreditsSnapshot
    suspend fun consumeCreditsForTripStart(nowMs: Long): RewardedCreditsSnapshot
    suspend fun resetAll()
}

class InMemoryRewardedCreditsGateway : RewardedCreditsGateway {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(RewardedCreditsSnapshot())
    override val state: StateFlow<RewardedCreditsSnapshot> = _state.asStateFlow()

    override suspend fun loadCredits(nowMs: Long): RewardedCreditsSnapshot = mutex.withLock {
        val current = _state.value
        val normalized = if (current.isExpired(nowMs)) RewardedCreditsSnapshot() else current
        _state.value = normalized
        normalized
    }

    override suspend fun grantEarnedCredit(nowMs: Long): RewardedCreditsSnapshot = mutex.withLock {
        val current = _state.value
        val activeCount = if (current.isExpired(nowMs)) 0 else current.credits
        val updated = RewardedCreditsSnapshot(
            credits = (activeCount + 1).coerceAtMost(MAX_STORED_CREDITS),
            expiresAtMs = nowMs + CREDIT_TTL_MS,
            wasTamperReset = false
        )
        _state.value = updated
        updated
    }

    override suspend fun consumeCreditsForTripStart(nowMs: Long): RewardedCreditsSnapshot = mutex.withLock {
        val updated = RewardedCreditsSnapshot(credits = 0, expiresAtMs = null, wasTamperReset = false)
        _state.value = updated
        updated
    }

    override suspend fun resetAll() = mutex.withLock {
        _state.value = RewardedCreditsSnapshot()
    }

    companion object {
        const val CREDIT_TTL_MS = 60L * 60L * 1000L
        const val MAX_STORED_CREDITS = 6
    }
}

/**
 * Tamper-tolerant DataStore persistence for earned rewarded credits.
 * Stores credits, expiry (60-minute TTL), a per-device random salt, and a salted SHA-256 checksum.
 * Any integrity mismatch resets credits safely to 0.
 */
class DataStoreRewardedCreditsGateway internal constructor(
    private val store: DataStore<Preferences>,
    private val timeProvider: TimeProvider
) : RewardedCreditsGateway {
    constructor(
        context: Context,
        timeProvider: TimeProvider
    ) : this(context.applicationContext.rewardedCreditsDataStore, timeProvider)
    private val mutex = Mutex()
    private val _state = MutableStateFlow(RewardedCreditsSnapshot())
    override val state: StateFlow<RewardedCreditsSnapshot> = _state.asStateFlow()

    override suspend fun loadCredits(nowMs: Long): RewardedCreditsSnapshot = mutex.withLock {
        val prefs = store.data.first()
        val snap = validateAndResolve(prefs, nowMs)
        if (snap.wasTamperReset || (snap.credits == 0 && (prefs[KEY_CREDITS] ?: 0) > 0)) {
            persistSnapshotLocked(credits = 0, expiresAtMs = 0L, salt = prefs[KEY_DEVICE_SALT] ?: generateSalt())
        }
        _state.value = snap
        snap
    }

    override suspend fun grantEarnedCredit(nowMs: Long): RewardedCreditsSnapshot = mutex.withLock {
        val prefs = store.data.first()
        val current = validateAndResolve(prefs, nowMs)
        val salt = prefs[KEY_DEVICE_SALT]?.takeIf { it.isNotBlank() } ?: generateSalt()
        val nextCredits = (current.credits + 1).coerceIn(1, MAX_STORED_CREDITS)
        val nextExpires = nowMs + CREDIT_TTL_MS
        persistSnapshotLocked(nextCredits, nextExpires, salt)
        val snap = RewardedCreditsSnapshot(credits = nextCredits, expiresAtMs = nextExpires, wasTamperReset = false)
        _state.value = snap
        snap
    }

    override suspend fun consumeCreditsForTripStart(nowMs: Long): RewardedCreditsSnapshot = mutex.withLock {
        val prefs = store.data.first()
        val salt = prefs[KEY_DEVICE_SALT]?.takeIf { it.isNotBlank() } ?: generateSalt()
        persistSnapshotLocked(credits = 0, expiresAtMs = 0L, salt = salt)
        val snap = RewardedCreditsSnapshot(credits = 0, expiresAtMs = null, wasTamperReset = false)
        _state.value = snap
        snap
    }

    override suspend fun resetAll() = mutex.withLock {
        store.edit { prefs -> prefs.clear() }
        _state.value = RewardedCreditsSnapshot()
    }

    suspend fun verifyRawForTest(): RewardedCreditsSnapshot = loadCredits(timeProvider.nowMs())

    private suspend fun persistSnapshotLocked(credits: Int, expiresAtMs: Long, salt: String) {
        val checksum = computeChecksum(salt, credits, expiresAtMs)
        store.edit { prefs ->
            prefs[KEY_DEVICE_SALT] = salt
            prefs[KEY_CREDITS] = credits
            prefs[KEY_EXPIRES_AT_MS] = expiresAtMs
            prefs[KEY_CHECKSUM] = checksum
        }
    }

    private fun validateAndResolve(prefs: Preferences, nowMs: Long): RewardedCreditsSnapshot {
        val rawCredits = prefs[KEY_CREDITS] ?: 0
        val expiresAtMs = prefs[KEY_EXPIRES_AT_MS] ?: 0L
        val salt = prefs[KEY_DEVICE_SALT].orEmpty()
        val storedChecksum = prefs[KEY_CHECKSUM].orEmpty()

        if (rawCredits <= 0) {
            return RewardedCreditsSnapshot(credits = 0, expiresAtMs = null, wasTamperReset = false)
        }
        if (salt.isBlank() || storedChecksum.isBlank()) {
            return RewardedCreditsSnapshot(credits = 0, expiresAtMs = null, wasTamperReset = true)
        }
        val expected = computeChecksum(salt, rawCredits, expiresAtMs)
        if (!MessageDigest.isEqual(storedChecksum.toByteArray(), expected.toByteArray())) {
            return RewardedCreditsSnapshot(credits = 0, expiresAtMs = null, wasTamperReset = true)
        }
        if (expiresAtMs <= 0L || nowMs > expiresAtMs || expiresAtMs - nowMs > MAX_ALLOWED_FUTURE_TTL_MS) {
            return RewardedCreditsSnapshot(credits = 0, expiresAtMs = null, wasTamperReset = false)
        }
        return RewardedCreditsSnapshot(
            credits = rawCredits.coerceIn(0, MAX_STORED_CREDITS),
            expiresAtMs = expiresAtMs,
            wasTamperReset = false
        )
    }

    companion object {
        const val CREDIT_TTL_MS = 60L * 60L * 1000L
        const val MAX_ALLOWED_FUTURE_TTL_MS = 65L * 60L * 1000L
        const val MAX_STORED_CREDITS = 6

        internal val KEY_DEVICE_SALT = stringPreferencesKey("device_salt")
        internal val KEY_CREDITS = intPreferencesKey("credits_count")
        internal val KEY_EXPIRES_AT_MS = longPreferencesKey("credits_expires_at_ms")
        internal val KEY_CHECKSUM = stringPreferencesKey("credits_checksum")

        internal fun computeChecksum(salt: String, credits: Int, expiresAtMs: Long): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val bytes = digest.digest("$salt|$credits|$expiresAtMs".toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }

        private fun generateSalt(): String {
            val buf = ByteArray(16)
            SecureRandom().nextBytes(buf)
            return buf.joinToString("") { "%02x".format(it) }
        }
    }
}
