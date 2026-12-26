package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ui.OrgJoinViewModel
import com.example.ui.TransportViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SessionCacheCleanupTest {

    @Test
    fun `selectOrganisation fires org-switch hook only when switching to a different org`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val orgJoinVm = OrgJoinViewModel(ctx)
        val switchedPairs = mutableListOf<Pair<String, String>>()
        orgJoinVm.onOrganisationSwitchedHook = { prev, next -> switchedPairs += prev to next }

        orgJoinVm.selectOrganisation("org_a")
        assertTrue(switchedPairs.isEmpty())

        orgJoinVm.selectOrganisation("org_a")
        assertTrue(switchedPairs.isEmpty())

        orgJoinVm.selectOrganisation("org_b")
        assertEquals(listOf("org_a" to "org_b"), switchedPairs)
    }

    @Test
    fun `updateFirebaseSession across different UIDs resets previous guest or user session state cleanly`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val vm = TransportViewModel(ctx)

        vm.updateFirebaseSession(
            uid = "driver_uid_alpha",
            displayName = "Alpha",
            email = "alpha@example.com"
        )
        assertEquals("driver_uid_alpha", vm.session.value.uid)
        assertFalse(vm.session.value.isDemoGuest)

        vm.updateFirebaseSession(
            uid = "driver_uid_beta",
            displayName = "Beta",
            email = "beta@example.com"
        )
        assertEquals("driver_uid_beta", vm.session.value.uid)
        assertFalse(vm.session.value.isDemoGuest)
        assertTrue(vm.boardingScreenState.value.records.isEmpty())
    }
}
