package com.example.domain

import android.os.SystemClock
import kotlin.math.ceil
import com.example.ui.i18n.transportUiFmt

/**
 * Provides monotonic uptime milliseconds since boot (immune to wall-clock changes).
 */
fun interface ElapsedRealtimeProvider {
    fun elapsedRealtimeMs(): Long
}

object SystemElapsedRealtimeProvider : ElapsedRealtimeProvider {
    override fun elapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()
}

/**
 * Pure-Kotlin state for client-side wrong-code cooldown.
 *
 * This is strictly accidental-typo protection in the UI; real authorization and
 * rate-limit security are enforced by Firestore security rules.
 */
data class OrgJoinCooldownState(
    val consecutiveFailures: Int = 0,
    val cooldownDurationMs: Long = 0L,
    val cooldownStartedElapsedMs: Long = 0L,
    val lastRecordedElapsedMs: Long = 0L
) {
    val hasActiveWindow: Boolean
        get() = cooldownDurationMs > 0L
}

data class CooldownCheckResult(
    val isActive: Boolean,
    val remainingMs: Long,
    val remainingSeconds: Int,
    val normalizedState: OrgJoinCooldownState
)

object OrgJoinCooldownPolicy {
    const val FIRST_THRESHOLD_ATTEMPTS = 5
    const val COOLDOWN_STEP_1_MS = 60_000L          // 60 seconds (at 5 wrong attempts)
    const val COOLDOWN_STEP_2_MS = 5 * 60_000L      // 5 minutes  (at 6 wrong attempts)
    const val COOLDOWN_MAX_MS = 30 * 60_000L        // 30 minutes (at 7+ wrong attempts, cap)

    private val WRONG_CODE_ERRORS = setOf(
        OrgJoinErrorCode.ORG_NOT_FOUND,
        OrgJoinErrorCode.INVALID_ORG_CODE,
        OrgJoinErrorCode.INVITE_NOT_FOUND,
        OrgJoinErrorCode.INVALID_INVITE_CODE,
        OrgJoinErrorCode.INVITE_ALREADY_USED,
        OrgJoinErrorCode.INVITE_EXPIRED
    )

    fun isWrongCodeError(code: OrgJoinErrorCode): Boolean = code in WRONG_CODE_ERRORS

    fun cooldownDurationForFailures(consecutiveFailures: Int): Long = when {
        consecutiveFailures < FIRST_THRESHOLD_ATTEMPTS -> 0L
        consecutiveFailures == FIRST_THRESHOLD_ATTEMPTS -> COOLDOWN_STEP_1_MS
        consecutiveFailures == FIRST_THRESHOLD_ATTEMPTS + 1 -> COOLDOWN_STEP_2_MS
        else -> COOLDOWN_MAX_MS
    }

    /**
     * Evaluates remaining cooldown time using monotonic [nowElapsedMs].
     *
     * Handles device reboot / monotonic rollback safely: when [nowElapsedMs] is less than
     * [state.cooldownStartedElapsedMs] or [state.lastRecordedElapsedMs], the elapsed clock
     * reset after a reboot. We re-anchor the remaining window to [nowElapsedMs] so it
     * neither goes negative nor freezes indefinitely, and still resists reboot bypass.
     */
    fun evaluate(state: OrgJoinCooldownState, nowElapsedMs: Long): CooldownCheckResult {
        val safeNow = nowElapsedMs.coerceAtLeast(0L)
        if (!state.hasActiveWindow) {
            return CooldownCheckResult(
                isActive = false,
                remainingMs = 0L,
                remainingSeconds = 0,
                normalizedState = state.copy(lastRecordedElapsedMs = safeNow)
            )
        }

        val clockResetDetected =
            safeNow < state.cooldownStartedElapsedMs || safeNow < state.lastRecordedElapsedMs
        if (clockResetDetected) {
            val capped = state.cooldownDurationMs.coerceIn(0L, COOLDOWN_MAX_MS)
            val reanchored = state.copy(
                cooldownDurationMs = capped,
                cooldownStartedElapsedMs = safeNow,
                lastRecordedElapsedMs = safeNow
            )
            return CooldownCheckResult(
                isActive = capped > 0L,
                remainingMs = capped,
                remainingSeconds = msToSecondsCeil(capped),
                normalizedState = reanchored
            )
        }

        val elapsed = (safeNow - state.cooldownStartedElapsedMs).coerceAtLeast(0L)
        val remaining = (state.cooldownDurationMs - elapsed).coerceAtLeast(0L)
        return if (remaining > 0L) {
            CooldownCheckResult(
                isActive = true,
                remainingMs = remaining,
                remainingSeconds = msToSecondsCeil(remaining),
                normalizedState = state.copy(lastRecordedElapsedMs = safeNow)
            )
        } else {
            // Window finished; keep consecutiveFailures so the next wrong attempt escalates.
            CooldownCheckResult(
                isActive = false,
                remainingMs = 0L,
                remainingSeconds = 0,
                normalizedState = state.copy(
                    cooldownDurationMs = 0L,
                    cooldownStartedElapsedMs = 0L,
                    lastRecordedElapsedMs = safeNow
                )
            )
        }
    }

    fun recordWrongAttempt(state: OrgJoinCooldownState, nowElapsedMs: Long): OrgJoinCooldownState {
        val safeNow = nowElapsedMs.coerceAtLeast(0L)
        val nextCount = state.consecutiveFailures.coerceAtLeast(0) + 1
        val nextDuration = cooldownDurationForFailures(nextCount)
        return if (nextDuration > 0L) {
            OrgJoinCooldownState(
                consecutiveFailures = nextCount,
                cooldownDurationMs = nextDuration,
                cooldownStartedElapsedMs = safeNow,
                lastRecordedElapsedMs = safeNow
            )
        } else {
            OrgJoinCooldownState(
                consecutiveFailures = nextCount,
                cooldownDurationMs = 0L,
                cooldownStartedElapsedMs = 0L,
                lastRecordedElapsedMs = safeNow
            )
        }
    }

    fun reset(): OrgJoinCooldownState = OrgJoinCooldownState()

    fun formatDurationForDisplay(remainingSeconds: Int, isHindi: Boolean): String {
        val safeSec = remainingSeconds.coerceAtLeast(0)
        return if (safeSec < 60) {
            transportUiFmt(isHindi, "{0} सेकंड", "{0} s", safeSec)
        } else {
            val mins = safeSec / 60
            val secs = safeSec % 60
            if (secs == 0) {
                transportUiFmt(isHindi, "{0} मिनट", "{0} min", mins)
            } else {
                transportUiFmt(isHindi, "{0} मिनट {1} सेकंड", "{0} min {1} s", mins, secs)
            }
        }
    }

    private fun msToSecondsCeil(ms: Long): Int {
        if (ms <= 0L) return 0
        return ceil(ms / 1000.0).toInt().coerceAtLeast(1)
    }
}
