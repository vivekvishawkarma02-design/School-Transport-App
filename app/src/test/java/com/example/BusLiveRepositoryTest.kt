package com.example

import com.example.data.BusLivePingPayload
import com.example.data.BusLiveRepository
import com.example.data.BusLiveStartPayload
import com.example.data.BusLiveStore
import com.example.data.BusLiveWriteResult
import com.example.domain.LinkErrorCode
import com.example.domain.TimeProvider
import com.example.model.BusLiveSnapshot
import com.example.model.BusStatus
import com.example.model.BusSummary
import com.example.model.LiveTripStatus
import com.example.model.RouteShift
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeBusLiveStore : BusLiveStore {
    val startWrites = mutableListOf<Map<String, Any>>()
    val pingWrites = mutableListOf<Map<String, Any>>()
    val endWrites = mutableListOf<Map<String, Any>>()
    var currentDoc: MutableMap<String, Any?>? = null
    var failWith: Exception? = null

    override suspend fun getLiveDoc(orgId: String, busKey: String): Map<String, Any?>? =
        currentDoc?.toMap()

    override suspend fun setStartDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
        failWith?.let { throw it }
        startWrites += fields
        currentDoc = fields.toMutableMap()
    }

    override suspend fun updatePingDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
        failWith?.let { throw it }
        pingWrites += fields
        val doc = currentDoc ?: mutableMapOf()
        doc.putAll(fields)
        currentDoc = doc
    }

    override suspend fun updateEndDoc(orgId: String, busKey: String, fields: Map<String, Any>) {
        failWith?.let { throw it }
        endWrites += fields
        val doc = currentDoc ?: mutableMapOf()
        for ((k, v) in fields) {
            if (v == "DELETE_SENTINEL") doc.remove(k) else doc[k] = v
        }
        currentDoc = doc
    }
}

class BusLiveRepositoryTest {

    private val linkedBus = BusSummary(
        schemaVersion = 1,
        orgId = "org_test",
        busKey = "bus_07",
        busName = "Bus 07",
        driverUids = listOf("uid_driver_a"),
        status = BusStatus.ACTIVE
    )

    @Test
    fun `start ping and end write exact contract fields and delete stale coords on end`() = runTest {
        val store = FakeBusLiveStore()
        var now = 1_000_000L
        var online = true
        val repo = BusLiveRepository(
            store = store,
            timeProvider = TimeProvider { now },
            isOnlineProvider = { online },
            serverTimestampToken = { "SERVER_TS" },
            deleteFieldToken = { "DELETE_SENTINEL" }
        )

        val startRes = repo.startTrip(
            linkedBus,
            BusLiveStartPayload(
                orgId = "org_test",
                busKey = "bus_07",
                driverUid = "uid_driver_a",
                tripId = "ABCD1234EFGH",
                shift = RouteShift.MORNING,
                lat = 28.6279,
                lng = 77.3649,
                accuracyM = 12,
                speedKmh = 35,
                headingDeg = 90,
                nextStopOrder = 1,
                atStop = false,
                startedAtMs = now,
                updatedAtMs = now
            )
        )
        assertTrue(startRes is BusLiveWriteResult.Success)
        val startFields = store.startWrites.single()
        assertEquals(
            setOf(
                "schemaVersion", "orgId", "busKey", "driverUid", "tripId", "shift", "status",
                "lat", "lng", "accuracyM", "speedKmh", "headingDeg", "nextStopOrder", "atStop",
                "startedAtMs", "updatedAtMs", "serverTime"
            ),
            startFields.keys
        )
        assertEquals("RUNNING", startFields["status"])

        val gen = repo.currentGeneration()
        now += 60_000L
        val pingRes = repo.sendPing(
            linkedBus,
            BusLivePingPayload(
                orgId = "org_test",
                busKey = "bus_07",
                driverUid = "uid_driver_a",
                tripId = "ABCD1234EFGH",
                lat = 28.6400,
                lng = 77.3600,
                accuracyM = 10,
                speedKmh = 40,
                headingDeg = 180,
                nextStopOrder = 2,
                atStop = false,
                updatedAtMs = now
            ),
            expectedGeneration = gen
        )
        assertTrue(pingRes is BusLiveWriteResult.Success)
        val pingFields = store.pingWrites.single()
        assertEquals(
            setOf("lat", "lng", "accuracyM", "speedKmh", "headingDeg", "nextStopOrder", "atStop", "updatedAtMs", "serverTime"),
            pingFields.keys
        )

        now += 30_000L
        val endRes = repo.endTrip(
            orgId = "org_test",
            busKey = "bus_07",
            driverUid = "uid_driver_a",
            busDriverUids = linkedBus.driverUids,
            tripId = "ABCD1234EFGH"
        )
        assertTrue(endRes is BusLiveWriteResult.Success)
        val endFields = store.endWrites.single()
        assertEquals("ENDED", endFields["status"])
        assertEquals("DELETE_SENTINEL", endFields["lat"])
        assertEquals("DELETE_SENTINEL", endFields["lng"])
        assertEquals("DELETE_SENTINEL", endFields["accuracyM"])
        assertEquals("DELETE_SENTINEL", endFields["speedKmh"])
        assertEquals("DELETE_SENTINEL", endFields["headingDeg"])
        assertEquals("DELETE_SENTINEL", endFields["nextStopOrder"])
        assertEquals("DELETE_SENTINEL", endFields["atStop"])
        assertEquals(setOf("status", "updatedAtMs", "serverTime", "lat", "lng", "accuracyM", "speedKmh", "headingDeg", "nextStopOrder", "atStop"), endFields.keys)

        // Late ping with old generation is discarded
        val stalePing = repo.sendPing(
            linkedBus,
            BusLivePingPayload(
                orgId = "org_test",
                busKey = "bus_07",
                driverUid = "uid_driver_a",
                tripId = "ABCD1234EFGH",
                lat = 28.641,
                lng = 77.361,
                accuracyM = 10,
                updatedAtMs = now + 5_000L
            ),
            expectedGeneration = gen
        )
        assertTrue(stalePing is BusLiveWriteResult.StaleDiscarded)
        assertEquals(1, store.pingWrites.size)
    }

    @Test
    fun `rejects non-linked driver and skips offline pings while queueing offline end`() = runTest {
        val store = FakeBusLiveStore()
        var online = false
        val repo = BusLiveRepository(
            store = store,
            timeProvider = TimeProvider { 5_000_000L },
            isOnlineProvider = { online },
            serverTimestampToken = { "SERVER_TS" },
            deleteFieldToken = { "DELETE_SENTINEL" }
        )

        // Unlinked driver rejected
        val unlinkedRes = repo.startTrip(
            linkedBus,
            BusLiveStartPayload(
                orgId = "org_test",
                busKey = "bus_07",
                driverUid = "uid_intruder",
                tripId = "ABCD1234EFGH",
                shift = RouteShift.MORNING,
                lat = 28.62,
                lng = 77.36,
                accuracyM = 10,
                startedAtMs = 5_000_000L,
                updatedAtMs = 5_000_000L
            )
        )
        assertTrue(unlinkedRes is BusLiveWriteResult.Failure)
        assertEquals(LinkErrorCode.PERMISSION_DENIED, (unlinkedRes as BusLiveWriteResult.Failure).failure.code)

        // Offline ping never hits store
        val offlinePing = repo.sendPing(
            linkedBus,
            BusLivePingPayload(
                orgId = "org_test",
                busKey = "bus_07",
                driverUid = "uid_driver_a",
                tripId = "ABCD1234EFGH",
                lat = 28.62,
                lng = 77.36,
                accuracyM = 10,
                updatedAtMs = 5_000_000L
            )
        )
        assertTrue(offlinePing is BusLiveWriteResult.OfflineSkipped)
        assertTrue(store.pingWrites.isEmpty())

        // Offline end queues PendingEndWrite, then flushes once online
        val queuedEnd = repo.endTrip("org_test", "bus_07", "uid_driver_a", linkedBus.driverUids, "ABCD1234EFGH")
        assertTrue(queuedEnd is BusLiveWriteResult.QueuedOfflineEnd)
        assertTrue(store.endWrites.isEmpty())

        online = true
        val flushed = repo.flushPendingEndWrite((queuedEnd as BusLiveWriteResult.QueuedOfflineEnd).pending, linkedBus.driverUids)
        assertTrue(flushed is BusLiveWriteResult.Success)
        assertEquals(1, store.endWrites.size)
    }

    @Test
    fun `10-minute stale trip rule ignores stale RUNNING docs`() {
        val now = 10_000_000L
        val fresh = BusLiveSnapshot(
            busKey = "bus_07",
            driverUid = "other",
            status = LiveTripStatus.RUNNING,
            updatedAtMs = now - 5 * 60_000L
        )
        val stale = BusLiveSnapshot(
            busKey = "bus_07",
            driverUid = "other",
            status = LiveTripStatus.RUNNING,
            updatedAtMs = now - 11 * 60_000L
        )
        assertTrue(fresh.isActivelyRunning(now))
        assertFalse(stale.isActivelyRunning(now))
    }
}
