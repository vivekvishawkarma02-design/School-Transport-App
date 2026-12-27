package com.example

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppLanguage
import com.example.data.AppThemeMode
import com.example.model.TransportJoinRoleChoice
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TransportSessionCacheCleanupTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var context: Context
    private val createdStores = mutableListOf<ViewModelStore>()

    private fun newOrgJoinViewModel(): OrgJoinViewModel {
        val store = ViewModelStore().also { createdStores += it }
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = OrgJoinViewModel(context) as T
        }
        return ViewModelProvider(store, factory)[OrgJoinViewModel::class.java]
    }

    private fun newTransportViewModel(): TransportViewModel {
        val store = ViewModelStore().also { createdStores += it }
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = TransportViewModel(context) as T
        }
        return ViewModelProvider(store, factory)[TransportViewModel::class.java]
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        createdStores.forEach { it.clear() }
        createdStores.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun `OrgJoinViewModel selectOrganisation triggers org switch cleanup hook only when org changes`() = runTest {
        val orgVm = newOrgJoinViewModel()
        var switchCount = 0
        orgVm.onOrgSwitchedHook = { switchCount += 1 }

        orgVm.syncEnvironment(
            uid = "driver_uid_a",
            displayName = "Driver A",
            email = "driver.a@example.com",
            useFirestoreDataSource = false,
            remoteJoinRequestedRole = "OTHER",
            foreground = false
        )
        advanceUntilIdle()

        // First org selection sets initial org without spurious switch cleanup
        orgVm.selectOrganisation("org_alpha")
        advanceUntilIdle()
        assertEquals("org_alpha", orgVm.uiState.value.selectedOrgId)
        assertEquals(0, switchCount)

        // Re-selecting the same org must not trigger switch cleanup
        orgVm.selectOrganisation("org_alpha")
        advanceUntilIdle()
        assertEquals(0, switchCount)

        // Switching to a different org MUST trigger cleanup hook
        orgVm.selectOrganisation("org_beta")
        advanceUntilIdle()
        assertEquals("org_beta", orgVm.uiState.value.selectedOrgId)
        assertEquals(1, switchCount)

        // Switching back triggers cleanup again
        orgVm.selectOrganisation("org_alpha")
        advanceUntilIdle()
        assertEquals("org_alpha", orgVm.uiState.value.selectedOrgId)
        assertEquals(2, switchCount)
    }

    @Test
    fun `TransportViewModel clearCachesOnOrgSwitch clears org-scoped caches while keeping session and device prefs`() = runTest {
        val vm = newTransportViewModel()
        vm.updateFirebaseSession("driver_uid_a", "Driver A", "driver.a@example.com")
        vm.setLanguage(AppLanguage.HINDI)
        vm.setThemeMode(AppThemeMode.DARK)
        vm.selectBus("bus_07")
        advanceUntilIdle()

        assertEquals("bus_07", vm.prefsState.value.selectedBusKey)

        vm.clearCachesOnOrgSwitch()
        advanceUntilIdle()

        assertNull(vm.prefsState.value.selectedBusKey)
        assertTrue(vm.dataState.value.buses.isEmpty())
        assertTrue(vm.historyState.value.trips.isEmpty())
        assertNull(vm.selectedHistoryTrip.value)
        assertNull(vm.endSummaryToDisplay.value)
        assertNull(vm.otherDriverRunningTrip.value)
        // Device preferences & active auth session must stay intact
        assertEquals("driver_uid_a", vm.session.value.uid)
        assertEquals(AppLanguage.HINDI, vm.prefsState.value.language)
        assertEquals(AppThemeMode.DARK, vm.prefsState.value.themeMode)
    }

    @Test
    fun `TransportViewModel updateFirebaseSession resets caches on UID switch without clearing same UID`() = runTest {
        val vm = newTransportViewModel()
        vm.updateFirebaseSession("driver_uid_a", "Driver A", "driver.a@example.com")
        vm.selectBus("bus_07")
        advanceUntilIdle()

        // Same UID update keeps selected bus intact
        vm.updateFirebaseSession("driver_uid_a", "Driver A Updated", "driver.a@example.com")
        advanceUntilIdle()
        assertEquals("bus_07", vm.prefsState.value.selectedBusKey)
        assertEquals("driver_uid_a", vm.session.value.uid)

        // Switching to a different UID must reset org/session caches
        vm.updateFirebaseSession("driver_uid_b", "Driver B", "driver.b@example.com")
        advanceUntilIdle()
        assertEquals("driver_uid_b", vm.session.value.uid)
        assertNull(vm.prefsState.value.selectedBusKey)
        assertTrue(vm.dataState.value.buses.isEmpty())
        assertTrue(vm.historyState.value.trips.isEmpty())
        assertNull(vm.selectedHistoryTrip.value)
        assertNull(vm.endSummaryToDisplay.value)
        assertNull(vm.otherDriverRunningTrip.value)
        assertTrue(vm.boardingScreenState.value.records.isEmpty())
    }

    @Test
    fun `OrgJoinViewModel cleanupPendingRequestsForAccountDeletion runs safely in demo mode`() = runTest {
        val orgVm = newOrgJoinViewModel()
        orgVm.syncEnvironment(
            uid = "driver_del_01",
            displayName = "Delete Driver",
            email = "delete.driver@example.com",
            useFirestoreDataSource = false,
            remoteJoinRequestedRole = "OTHER",
            foreground = false
        )
        advanceUntilIdle()
        orgVm.selectOrganisation("org_alpha")
        advanceUntilIdle()

        orgVm.cleanupPendingRequestsForAccountDeletion("driver_del_01")
        advanceUntilIdle()
        // Completes best-effort without throwing
        assertEquals("driver_del_01", orgVm.uiState.value.uid)
    }

    @Test
    fun `OrgJoinViewModel does not leak previous UID fullNameInput after UID switch`() = runTest {
        val orgVm = newOrgJoinViewModel()
        orgVm.syncEnvironment(
            uid = "driver_uid_a",
            displayName = "Driver Alpha",
            email = "alpha@example.com",
            useFirestoreDataSource = false,
            remoteJoinRequestedRole = "OTHER",
            foreground = false
        )
        advanceUntilIdle()
        orgVm.onJoinFormChanged(
            fullName = "Private Name A",
            phone = "9000000001",
            roleChoice = TransportJoinRoleChoice.DRIVER,
            freeMessage = "Morning route"
        )
        assertEquals("Private Name A", orgVm.uiState.value.fullNameInput)

        orgVm.syncEnvironment(
            uid = "driver_uid_b",
            displayName = "Driver Beta",
            email = "beta@example.com",
            useFirestoreDataSource = false,
            remoteJoinRequestedRole = "OTHER",
            foreground = false
        )
        advanceUntilIdle()
        assertEquals("Driver Beta", orgVm.uiState.value.fullNameInput)
        assertEquals("", orgVm.uiState.value.phoneInput)
    }

    @Test
    fun `FirebaseRuntime clearFirestorePersistence returns false safely when Firebase is unconfigured`() = runTest {
        val cleared = com.example.data.FirebaseRuntime.clearFirestorePersistence(context, timeoutMs = 1_000L)
        assertEquals(false, cleared)
    }
}
