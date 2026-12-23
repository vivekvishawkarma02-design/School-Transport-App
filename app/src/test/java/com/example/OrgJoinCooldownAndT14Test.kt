package com.example

import com.example.data.DataSourcePolicy
import com.example.domain.OrgJoinCooldownPolicy
import com.example.domain.OrgJoinCooldownState
import com.example.domain.OrgJoinErrorCode
import com.example.domain.OrgJoinPayloadBuilder
import com.example.domain.SchoolCodeErrorReason
import com.example.domain.SchoolCodeNormalizer
import com.example.domain.SchoolCodeResult
import com.example.model.TransportJoinRoleChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrgJoinCooldownAndT14Test {

    @Test
    fun `8-char new codes and 28-char legacy codes normalize cleanly and lowercase doc id`() {
        // New 8-char alphanumeric codes (mixed/lower/upper)
        val newLower = SchoolCodeNormalizer.normalizeSchoolCode("ab23cd45") as SchoolCodeResult.Valid
        assertEquals("AB23CD45", newLower.code)
        assertEquals("ab23cd45", SchoolCodeNormalizer.orgCodeDocId(newLower.code))

        val newUpper = SchoolCodeNormalizer.normalizeSchoolCode("XK9M4P7Q") as SchoolCodeResult.Valid
        assertEquals("XK9M4P7Q", newUpper.code)
        assertEquals("xk9m4p7q", SchoolCodeNormalizer.orgCodeDocId(newUpper.code))

        // Legacy 28-char code (synthetic test value, no real email/org)
        val legacy28Raw = "examplelegacyorgcode2026test"
        assertEquals(28, legacy28Raw.length)
        val legacy28 = SchoolCodeNormalizer.normalizeSchoolCode(legacy28Raw) as SchoolCodeResult.Valid
        assertEquals(28, legacy28.code.length)
        assertEquals(legacy28Raw, SchoolCodeNormalizer.orgCodeDocId(legacy28.code))

        // Max length 30 valid; 31 rejected
        val max30 = SchoolCodeNormalizer.normalizeSchoolCode("A".repeat(30)) as SchoolCodeResult.Valid
        assertEquals(30, max30.code.length)
        assertEquals(
            SchoolCodeResult.Invalid(SchoolCodeErrorReason.TOO_LONG),
            SchoolCodeNormalizer.normalizeSchoolCode("A".repeat(31))
        )
    }

    @Test
    fun `containsHyphen detects ASCII and unicode dashes for clear user warning`() {
        assertTrue(SchoolCodeNormalizer.containsHyphen("SCH-2026"))
        assertTrue(SchoolCodeNormalizer.containsHyphen("AB23–CD45")) // en-dash
        assertTrue(SchoolCodeNormalizer.containsHyphen("AB23—CD45")) // em-dash
        assertFalse(SchoolCodeNormalizer.containsHyphen("AB23CD45"))
        assertFalse(SchoolCodeNormalizer.containsHyphen("AB23 CD45"))
        assertFalse(SchoolCodeNormalizer.containsHyphen(null))
    }

    @Test
    fun `role resolution never downgrades DRIVER or HELPER to OTHER in by_choice mode`() {
        assertEquals(
            "DRIVER",
            OrgJoinPayloadBuilder.resolveRoleForSubmission(
                remoteConfigRole = "OTHER",
                joinRoleMode = "by_choice",
                choice = TransportJoinRoleChoice.DRIVER
            )
        )
        assertEquals(
            "HELPER",
            OrgJoinPayloadBuilder.resolveRoleForSubmission(
                remoteConfigRole = "OTHER",
                joinRoleMode = "by_choice",
                choice = TransportJoinRoleChoice.HELPER_CONDUCTOR
            )
        )
        assertEquals(
            "OTHER",
            OrgJoinPayloadBuilder.resolveRoleForSubmission(
                remoteConfigRole = "DRIVER",
                joinRoleMode = "by_choice",
                choice = TransportJoinRoleChoice.TRANSPORT_IN_CHARGE
            )
        )
        // Single mode (default pre-M13 rules) respects remoteConfigRole
        assertEquals(
            "OTHER",
            OrgJoinPayloadBuilder.resolveRoleForSubmission(
                remoteConfigRole = "OTHER",
                joinRoleMode = "single",
                choice = TransportJoinRoleChoice.DRIVER
            )
        )
        assertEquals(
            "DRIVER",
            OrgJoinPayloadBuilder.resolveRoleForSubmission(
                remoteConfigRole = "DRIVER",
                joinRoleMode = "single",
                choice = TransportJoinRoleChoice.DRIVER
            )
        )
    }

    @Test
    fun `cooldown triggers after 5 wrong attempts and escalates 60s then 5m then 30m cap`() {
        var state = OrgJoinCooldownState()
        val t0 = 10_000L

        // Attempts 1..4 do not trigger cooldown
        for (attempt in 1..4) {
            state = OrgJoinCooldownPolicy.recordWrongAttempt(state, t0 + attempt * 100L)
            assertEquals(attempt, state.consecutiveFailures)
            assertFalse(OrgJoinCooldownPolicy.evaluate(state, t0 + attempt * 100L).isActive)
        }

        // Attempt 5 -> 60s cooldown
        state = OrgJoinCooldownPolicy.recordWrongAttempt(state, t0 + 1_000L)
        assertEquals(5, state.consecutiveFailures)
        assertEquals(60_000L, state.cooldownDurationMs)
        val check5 = OrgJoinCooldownPolicy.evaluate(state, t0 + 1_000L)
        assertTrue(check5.isActive)
        assertEquals(60, check5.remainingSeconds)

        // Halfway through 60s -> 30s remaining
        val half5 = OrgJoinCooldownPolicy.evaluate(state, t0 + 31_000L)
        assertTrue(half5.isActive)
        assertEquals(30, half5.remainingSeconds)

        // After 60s expires -> inactive, but consecutiveFailures stays 5 for escalation
        val expired5 = OrgJoinCooldownPolicy.evaluate(state, t0 + 61_000L)
        assertFalse(expired5.isActive)
        assertEquals(0, expired5.remainingSeconds)
        assertEquals(5, expired5.normalizedState.consecutiveFailures)

        // Attempt 6 -> 5 min (300s)
        state = OrgJoinCooldownPolicy.recordWrongAttempt(expired5.normalizedState, t0 + 62_000L)
        assertEquals(300_000L, state.cooldownDurationMs)
        assertEquals(300, OrgJoinCooldownPolicy.evaluate(state, t0 + 62_000L).remainingSeconds)

        // Attempt 7 -> 30 min (1800s cap)
        state = OrgJoinCooldownPolicy.recordWrongAttempt(state, t0 + 400_000L)
        assertEquals(1_800_000L, state.cooldownDurationMs)
        assertEquals(1_800, OrgJoinCooldownPolicy.evaluate(state, t0 + 400_000L).remainingSeconds)

        // Attempt 8..10 stay capped at 30 min
        state = OrgJoinCooldownPolicy.recordWrongAttempt(state, t0 + 2_500_000L)
        assertEquals(1_800_000L, state.cooldownDurationMs)

        // Success resets everything
        val cleared = OrgJoinCooldownPolicy.reset()
        assertEquals(0, cleared.consecutiveFailures)
        assertFalse(OrgJoinCooldownPolicy.evaluate(cleared, t0 + 2_500_500L).isActive)
    }

    @Test
    fun `cooldown handles device reboot or elapsedRealtime rollback safely`() {
        var state = OrgJoinCooldownState()
        val beforeReboot = 500_000L
        repeat(5) { idx ->
            state = OrgJoinCooldownPolicy.recordWrongAttempt(state, beforeReboot + idx * 100L)
        }
        assertEquals(60_000L, state.cooldownDurationMs)

        // Simulate device reboot: elapsedRealtime resets to 2_000ms (< cooldownStartedElapsedMs)
        val afterReboot = OrgJoinCooldownPolicy.evaluate(state, nowElapsedMs = 2_000L)
        assertTrue(afterReboot.isActive)
        assertEquals(60_000L, afterReboot.remainingMs)
        assertEquals(2_000L, afterReboot.normalizedState.cooldownStartedElapsedMs)

        // 60s after reboot anchor, cooldown clears cleanly
        val doneAfterReboot = OrgJoinCooldownPolicy.evaluate(afterReboot.normalizedState, nowElapsedMs = 62_000L)
        assertFalse(doneAfterReboot.isActive)
        assertEquals(0, doneAfterReboot.remainingSeconds)
    }

    @Test
    fun `cooldown ignores non-wrong-code errors and formats bilingual durations`() {
        assertTrue(OrgJoinCooldownPolicy.isWrongCodeError(OrgJoinErrorCode.ORG_NOT_FOUND))
        assertTrue(OrgJoinCooldownPolicy.isWrongCodeError(OrgJoinErrorCode.INVITE_NOT_FOUND))
        assertTrue(OrgJoinCooldownPolicy.isWrongCodeError(OrgJoinErrorCode.INVALID_ORG_CODE))
        assertFalse(OrgJoinCooldownPolicy.isWrongCodeError(OrgJoinErrorCode.OFFLINE))
        assertFalse(OrgJoinCooldownPolicy.isWrongCodeError(OrgJoinErrorCode.TIMEOUT))
        assertFalse(OrgJoinCooldownPolicy.isWrongCodeError(OrgJoinErrorCode.SETUP_INCOMPLETE))
        assertFalse(OrgJoinCooldownPolicy.isWrongCodeError(OrgJoinErrorCode.PERMISSION_DENIED))

        assertEquals("45 s", OrgJoinCooldownPolicy.formatDurationForDisplay(45, isHindi = false))
        assertEquals("45 सेकंड", OrgJoinCooldownPolicy.formatDurationForDisplay(45, isHindi = true))
        assertEquals("5 min", OrgJoinCooldownPolicy.formatDurationForDisplay(300, isHindi = false))
        assertEquals("5 मिनट", OrgJoinCooldownPolicy.formatDurationForDisplay(300, isHindi = true))
        assertEquals("1 min 15 s", OrgJoinCooldownPolicy.formatDurationForDisplay(75, isHindi = false))
    }

    @Test
    fun `demo guest session never accesses real firestore`() {
        assertFalse(DataSourcePolicy.shouldUseFirestoreForSession(useFirestoreDataSource = true, isDemoGuest = true))
        assertFalse(DataSourcePolicy.shouldUseFirestoreForSession(useFirestoreDataSource = false, isDemoGuest = true))
        assertFalse(DataSourcePolicy.shouldUseFirestoreForSession(useFirestoreDataSource = false, isDemoGuest = false))
        assertTrue(DataSourcePolicy.shouldUseFirestoreForSession(useFirestoreDataSource = true, isDemoGuest = false))
    }
}
