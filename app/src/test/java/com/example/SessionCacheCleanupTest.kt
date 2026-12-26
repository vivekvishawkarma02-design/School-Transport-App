package com.example

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.ui.OrgJoinViewModel
import com.example.ui.TransportViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SessionCacheCleanupTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `selectOrganisation fires org-switch hook only when switching to a different org`() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val store = ViewModelStore()
        try {
            val orgJoinVm = ViewModelProvider(
                store,
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T = OrgJoinViewModel(ctx) as T
                }
            )[OrgJoinViewModel::class.java]
            val switchedPairs = mutableListOf<Pair<String, String>>()
            orgJoinVm.onOrganisationSwitchedHook = { prev, next -> switchedPairs += prev to next }

            orgJoinVm.selectOrganisation("org_a")
            advanceUntilIdle()
            assertTrue(switchedPairs.isEmpty())

            orgJoinVm.selectOrganisation("org_a")
            advanceUntilIdle()
            assertTrue(switchedPairs.isEmpty())

            orgJoinVm.selectOrganisation("org_b")
            advanceUntilIdle()
            assertEquals(listOf("org_a" to "org_b"), switchedPairs)
        } finally {
            store.clear()
        }
    }

    @Test
    fun `updateFirebaseSession across different UIDs resets previous guest or user session state cleanly`() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val store = ViewModelStore()
        try {
            val vm = ViewModelProvider(
                store,
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T = TransportViewModel(ctx) as T
                }
            )[TransportViewModel::class.java]

            vm.updateFirebaseSession(
                uid = "driver_uid_alpha",
                displayName = "Alpha",
                email = "alpha@example.com"
            )
            advanceUntilIdle()
            assertEquals("driver_uid_alpha", vm.session.value.uid)
            assertFalse(vm.session.value.isDemoGuest)

            vm.updateFirebaseSession(
                uid = "driver_uid_beta",
                displayName = "Beta",
                email = "beta@example.com"
            )
            advanceUntilIdle()
            assertEquals("driver_uid_beta", vm.session.value.uid)
            assertFalse(vm.session.value.isDemoGuest)
            assertTrue(vm.boardingScreenState.value.records.isEmpty())
        } finally {
            store.clear()
        }
    }
}
