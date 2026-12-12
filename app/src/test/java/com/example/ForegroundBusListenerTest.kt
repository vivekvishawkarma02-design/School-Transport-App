package com.example

import com.example.data.BusDataSource
import com.example.data.BusSyncEvent
import com.example.data.DataSourceKind
import com.example.data.ForegroundBusListenerController
import com.example.data.ListenerLifecycleState
import com.example.domain.LinkErrorCode
import com.example.domain.TimeProvider
import com.example.model.BusStatus
import com.example.model.BusSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ForegroundBusListenerTest {

    private class FakeBusDataSource : BusDataSource {
        override val kind: DataSourceKind = DataSourceKind.FIRESTORE
        var activeSubscriptions = 0
        var totalSubscriptionCount = 0
        val upstream = MutableSharedFlow<BusSyncEvent>(replay = 0)

        override fun observeDriverBuses(uid: String): Flow<BusSyncEvent> =
            upstream
                .onStart {
                    activeSubscriptions++
                    totalSubscriptionCount++
                }
                .onCompletion {
                    activeSubscriptions--
                }
    }

    private fun sampleBus(busKey: String, name: String, uid: String): BusSummary = BusSummary(
        orgId = "org1",
        busKey = busKey,
        busName = name,
        busNumber = "UP16 1111",
        driverUids = listOf(uid),
        status = BusStatus.ACTIVE,
        updatedAtMs = 1_765_500_000_000L
    )

    @Test
    fun `attaches only in foreground prevents duplicates and pauses on background`() = runTest {
        val fake = FakeBusDataSource()
        val controller = ForegroundBusListenerController(
            scope = backgroundScope,
            timeProvider = TimeProvider { 1_765_500_000_000L },
            timeoutMs = 12_000L
        )

        // Signed in while background -> no active listener
        controller.configure(uid = "uid_1", dataSource = fake, foreground = false)
        runCurrent()
        assertEquals(0, fake.activeSubscriptions)
        assertEquals(ListenerLifecycleState.PAUSED_BACKGROUND, controller.state.value.diagnostics.state)

        // Foreground -> single listener attached
        controller.configure(uid = "uid_1", dataSource = fake, foreground = true)
        runCurrent()
        assertEquals(1, fake.activeSubscriptions)
        assertEquals(1, fake.totalSubscriptionCount)

        // Repeated configure (e.g. rotation) does not create duplicate listeners
        controller.configure(uid = "uid_1", dataSource = fake, foreground = true)
        runCurrent()
        assertEquals(1, fake.activeSubscriptions)
        assertEquals(1, fake.totalSubscriptionCount)

        // Emit a bus
        fake.upstream.emit(
            BusSyncEvent(
                buses = listOf(sampleBus("b1", "Bus One", "uid_1")),
                isFromCache = false,
                approxPayloadBytes = 256,
                parseWarnings = emptyList(),
                receivedAtMs = 1_765_500_000_000L
            )
        )
        runCurrent()
        assertEquals(1, controller.state.value.buses.size)
        assertEquals(ListenerLifecycleState.ACTIVE, controller.state.value.diagnostics.state)

        // Background -> listener detached, cached bus stays visible in state
        controller.configure(uid = "uid_1", dataSource = fake, foreground = false)
        runCurrent()
        assertEquals(0, fake.activeSubscriptions)
        assertEquals(ListenerLifecycleState.PAUSED_BACKGROUND, controller.state.value.diagnostics.state)
        assertEquals(1, controller.state.value.buses.size)

        // Sign out -> state completely cleared
        controller.configure(uid = null, dataSource = fake, foreground = true)
        runCurrent()
        assertEquals(0, fake.activeSubscriptions)
        assertTrue(controller.state.value.buses.isEmpty())
        assertEquals(ListenerLifecycleState.STOPPED, controller.state.value.diagnostics.state)
    }

    @Test
    fun `detects external bus removal vs local self unlink`() = runTest {
        val fake = FakeBusDataSource()
        val controller = ForegroundBusListenerController(
            scope = backgroundScope,
            timeProvider = TimeProvider { 1_765_500_000_000L }
        )

        controller.configure(uid = "uid_1", dataSource = fake, foreground = true)
        runCurrent()

        fake.upstream.emit(
            BusSyncEvent(
                buses = listOf(sampleBus("b1", "Bus One", "uid_1")),
                isFromCache = false,
                approxPayloadBytes = 200,
                parseWarnings = emptyList(),
                receivedAtMs = 1_765_500_000_000L
            )
        )
        runCurrent()

        // Bus removed externally
        fake.upstream.emit(
            BusSyncEvent(
                buses = emptyList(),
                isFromCache = false,
                approxPayloadBytes = 0,
                parseWarnings = emptyList(),
                receivedAtMs = 1_765_500_005_000L
            )
        )
        runCurrent()
        assertEquals("Bus One", controller.state.value.removedBusNoticeName)
        controller.dismissRemovedBusNotice()
        assertNull(controller.state.value.removedBusNoticeName)
    }

    @Test
    fun `triggers timeout failure after 12s when no snapshot arrives`() = runTest {
        val fake = FakeBusDataSource()
        val controller = ForegroundBusListenerController(
            scope = backgroundScope,
            timeProvider = TimeProvider { 1_765_500_000_000L },
            timeoutMs = 12_000L
        )

        controller.configure(uid = "uid_1", dataSource = fake, foreground = true)
        runCurrent()
        advanceTimeBy(12_001L)
        runCurrent()

        val failure = controller.state.value.failure
        assertNotNull(failure)
        assertEquals(LinkErrorCode.TIMEOUT, failure?.code)
        assertEquals(ListenerLifecycleState.ERROR, controller.state.value.diagnostics.state)
    }
}
