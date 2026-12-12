package com.example

import com.example.data.AccountDeletionState
import com.example.data.AccountDeletionStateMachine
import com.example.data.AuthDeleteResult
import com.example.data.AuthDeletionRunner
import com.example.data.BusUnlinkRunner
import com.example.data.ConnectivityChecker
import com.example.data.LocalDataWiper
import com.example.model.BusSummary
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountDeletionStateMachineTest {

    private fun testBuses() = listOf(
        BusSummary(orgId = "org1", busKey = "bus1", busName = "Bus 1"),
        BusSummary(orgId = "org2", busKey = "bus2", busName = "Bus 2")
    )

    @Test
    fun `offline aborts immediately before unlinking or deleting auth`() = runTest {
        var unlinked = 0
        var deleted = false
        var wiped = false

        val sm = AccountDeletionStateMachine(
            busUnlinker = BusUnlinkRunner { _, _, _ -> unlinked++; Result.success(Unit) },
            authDeletionRunner = object : AuthDeletionRunner {
                override suspend fun deleteCurrentUser(): AuthDeleteResult {
                    deleted = true
                    return AuthDeleteResult.Deleted
                }

                override suspend fun reauthenticateWithGoogleIdToken(idToken: String) = Result.success(Unit)
            },
            localDataWiper = LocalDataWiper { wiped = true },
            connectivityChecker = ConnectivityChecker { false }
        )

        sm.startDeletion("uid_1", testBuses())
        val state = sm.state.value as AccountDeletionState.Failed
        assertTrue(state.isOffline)
        assertEquals(0, unlinked)
        assertFalse(deleted)
        assertFalse(wiped)
    }

    @Test
    fun `unlink failure stops before deleting auth user`() = runTest {
        var deleted = false
        val sm = AccountDeletionStateMachine(
            busUnlinker = BusUnlinkRunner { _, busKey, _ ->
                if (busKey == "bus2") Result.failure(IllegalStateException("Network error"))
                else Result.success(Unit)
            },
            authDeletionRunner = object : AuthDeletionRunner {
                override suspend fun deleteCurrentUser(): AuthDeleteResult {
                    deleted = true
                    return AuthDeleteResult.Deleted
                }

                override suspend fun reauthenticateWithGoogleIdToken(idToken: String) = Result.success(Unit)
            },
            localDataWiper = LocalDataWiper { },
            connectivityChecker = ConnectivityChecker { true }
        )

        sm.startDeletion("uid_1", testBuses())
        assertTrue(sm.state.value is AccountDeletionState.Failed)
        assertFalse(deleted)
    }

    @Test
    fun `unlinks all buses then handles recent login reauthentication fallback and wipes local data`() = runTest {
        val unlinkedKeys = mutableListOf<String>()
        var attempts = 0
        var reauthenticated = false
        var wiped = false

        val sm = AccountDeletionStateMachine(
            busUnlinker = BusUnlinkRunner { _, busKey, _ ->
                unlinkedKeys += busKey
                Result.success(Unit)
            },
            authDeletionRunner = object : AuthDeletionRunner {
                override suspend fun deleteCurrentUser(): AuthDeleteResult {
                    attempts++
                    return if (!reauthenticated) AuthDeleteResult.RequiresRecentLogin
                    else AuthDeleteResult.Deleted
                }

                override suspend fun reauthenticateWithGoogleIdToken(idToken: String): Result<Unit> {
                    reauthenticated = idToken == "fresh_google_token"
                    return Result.success(Unit)
                }
            },
            localDataWiper = LocalDataWiper { wiped = true },
            connectivityChecker = ConnectivityChecker { true }
        )

        sm.startDeletion("uid_1", testBuses())
        assertEquals(listOf("bus1", "bus2"), unlinkedKeys)
        assertEquals(AccountDeletionState.NeedsReauthentication, sm.state.value)
        assertFalse(wiped)

        sm.completeReauthenticationAndDelete("fresh_google_token")
        assertEquals(2, attempts)
        assertTrue(wiped)
        assertEquals(AccountDeletionState.Completed, sm.state.value)
    }
}
