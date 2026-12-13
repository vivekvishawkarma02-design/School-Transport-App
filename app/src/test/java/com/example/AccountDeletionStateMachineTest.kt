package com.example

import com.example.data.AccountDeletionState
import com.example.data.AccountDeletionStateMachine
import com.example.data.ActiveTripEnder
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

    @Test
    fun `active trip is ended before unlinking buses and deleting auth user`() = runTest {
        val timeline = mutableListOf<String>()
        val sm = AccountDeletionStateMachine(
            busUnlinker = BusUnlinkRunner { _, busKey, _ ->
                timeline += "unlink:$busKey"
                Result.success(Unit)
            },
            authDeletionRunner = object : AuthDeletionRunner {
                override suspend fun deleteCurrentUser(): AuthDeleteResult {
                    timeline += "delete_auth"
                    return AuthDeleteResult.Deleted
                }

                override suspend fun reauthenticateWithGoogleIdToken(idToken: String) = Result.success(Unit)
            },
            localDataWiper = LocalDataWiper { timeline += "wipe" },
            connectivityChecker = ConnectivityChecker { true },
            activeTripEnder = ActiveTripEnder {
                timeline += "end_trip"
                Result.success(Unit)
            }
        )

        sm.startDeletion("uid_1", testBuses())
        assertEquals(
            listOf("end_trip", "unlink:bus1", "unlink:bus2", "delete_auth", "wipe"),
            timeline
        )
        assertEquals(AccountDeletionState.Completed, sm.state.value)
    }

    @Test
    fun `active trip end failure aborts deletion before unlinking or auth delete`() = runTest {
        var unlinked = false
        var deleted = false
        val sm = AccountDeletionStateMachine(
            busUnlinker = BusUnlinkRunner { _, _, _ -> unlinked = true; Result.success(Unit) },
            authDeletionRunner = object : AuthDeletionRunner {
                override suspend fun deleteCurrentUser(): AuthDeleteResult {
                    deleted = true
                    return AuthDeleteResult.Deleted
                }

                override suspend fun reauthenticateWithGoogleIdToken(idToken: String) = Result.success(Unit)
            },
            localDataWiper = LocalDataWiper { },
            connectivityChecker = ConnectivityChecker { true },
            activeTripEnder = ActiveTripEnder { Result.failure(IllegalStateException("Trip end failed")) }
        )

        sm.startDeletion("uid_1", testBuses())
        assertTrue(sm.state.value is AccountDeletionState.Failed)
        assertFalse(unlinked)
        assertFalse(deleted)
    }

    @Test
    fun `pending join request cleanup runs after unlinking buses and before deleting auth user`() = runTest {
        val timeline = mutableListOf<String>()
        val sm = AccountDeletionStateMachine(
            busUnlinker = BusUnlinkRunner { _, busKey, _ ->
                timeline += "unlink:$busKey"
                Result.success(Unit)
            },
            authDeletionRunner = object : AuthDeletionRunner {
                override suspend fun deleteCurrentUser(): AuthDeleteResult {
                    timeline += "delete_auth"
                    return AuthDeleteResult.Deleted
                }

                override suspend fun reauthenticateWithGoogleIdToken(idToken: String) = Result.success(Unit)
            },
            localDataWiper = LocalDataWiper { timeline += "wipe" },
            connectivityChecker = ConnectivityChecker { true },
            pendingJoinCleanupRunner = com.example.data.PendingJoinCleanupRunner { uid ->
                timeline += "clean_join:$uid"
            }
        )

        sm.startDeletion("uid_1", testBuses())
        assertEquals(
            listOf("unlink:bus1", "unlink:bus2", "clean_join:uid_1", "delete_auth", "wipe"),
            timeline
        )
        assertEquals(AccountDeletionState.Completed, sm.state.value)
    }

    @Test
    fun `pending join cleanup exception is best effort and never blocks auth delete`() = runTest {
        var authDeleted = false
        var wiped = false
        val sm = AccountDeletionStateMachine(
            busUnlinker = BusUnlinkRunner { _, _, _ -> Result.success(Unit) },
            authDeletionRunner = object : AuthDeletionRunner {
                override suspend fun deleteCurrentUser(): AuthDeleteResult {
                    authDeleted = true
                    return AuthDeleteResult.Deleted
                }

                override suspend fun reauthenticateWithGoogleIdToken(idToken: String) = Result.success(Unit)
            },
            localDataWiper = LocalDataWiper { wiped = true },
            connectivityChecker = ConnectivityChecker { true },
            pendingJoinCleanupRunner = com.example.data.PendingJoinCleanupRunner {
                throw IllegalStateException("Transient rule failure")
            }
        )

        sm.startDeletion("uid_1", emptyList())
        assertTrue(authDeleted)
        assertTrue(wiped)
        assertEquals(AccountDeletionState.Completed, sm.state.value)
    }
}
