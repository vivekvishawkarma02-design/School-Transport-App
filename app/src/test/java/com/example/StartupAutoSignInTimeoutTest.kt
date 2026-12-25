package com.example

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Virtual-time regression tests for startup silent auto-sign-in timeout handling in MainActivity.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StartupAutoSignInTimeoutTest {

    @Test
    fun `never-returning auto sign-in times out after 4000ms virtual time and clears checking flag`() = runTest {
        val neverComplete = CompletableDeferred<Boolean>()
        var isCheckingAutoSignIn = true

        val result = runStartupAutoSignInWithTimeout(
            attemptSignIn = { neverComplete.await() },
            onFinished = { isCheckingAutoSignIn = false }
        )

        assertNull(result)
        assertEquals(STARTUP_AUTO_SIGN_IN_TIMEOUT_MS, currentTime)
        assertTrue(!isCheckingAutoSignIn)
    }

    @Test
    fun `fast-returning auto sign-in completes immediately without waiting full timeout`() = runTest {
        var isCheckingAutoSignIn = true

        val result = runStartupAutoSignInWithTimeout(
            attemptSignIn = {
                delay(250L)
                true
            },
            onFinished = { isCheckingAutoSignIn = false }
        )

        assertEquals(true, result)
        assertEquals(250L, currentTime)
        assertTrue(!isCheckingAutoSignIn)
    }

    @Test
    fun `skipped auto sign-in clears checking flag immediately at 0ms`() = runTest {
        var isCheckingAutoSignIn = true
        var invoked = false

        val result = runStartupAutoSignInWithTimeout(
            shouldAttemptSignIn = false,
            attemptSignIn = {
                invoked = true
                true
            },
            onFinished = { isCheckingAutoSignIn = false }
        )

        assertNull(result)
        assertEquals(0L, currentTime)
        assertTrue(!invoked)
        assertTrue(!isCheckingAutoSignIn)
    }
}
