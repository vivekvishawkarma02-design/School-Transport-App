package com.example

import com.example.data.BusTripRepository
import com.example.data.BusTripStore
import com.example.data.InMemoryTripHistoryLocalStore
import com.example.domain.IstDate
import com.example.domain.IstDateClassifier
import com.example.domain.TimeProvider
import com.example.model.BusTripSummary
import com.example.model.RouteShift
import com.example.model.StopArrivalRecord
import com.example.model.TripEndedBy
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BusTripRepositoryTest {

    private val baseNowMs =
        IstDateClassifier.daysBetween(IstDate(1970, 1, 1), IstDate(2026, 12, 12)) * 86_400_000L +
            8L * 3600_000L

    private class FakeBusTripStore : BusTripStore {
        val docs = LinkedHashMap<String, Map<String, Any?>>()
        var createCount = 0
        var failWithAlreadyExists = false

        override suspend fun createTripSummary(orgId: String, docId: String, fields: Map<String, Any>) {
            if (failWithAlreadyExists) {
                failWithAlreadyExists = false
                throw FirebaseFirestoreException("Already exists", FirebaseFirestoreException.Code.ALREADY_EXISTS)
            }
            createCount++
            docs[docId] = fields
        }

        override suspend fun fetchRecentTrips(
            orgId: String,
            busKey: String,
            cutoffDateIso: String
        ): List<Pair<String, Map<String, Any?>>> =
            docs.entries
                .filter { it.value["busKey"] == busKey && (it.value["date"] as? String).orEmpty() >= cutoffDateIso }
                .map { it.key to it.value }
    }

    private fun sampleSummary(tripId: String = "TRIP001") = BusTripSummary(
        orgId = "org1",
        busKey = "bus_07",
        tripId = tripId,
        driverUid = "driver_1",
        shift = RouteShift.MORNING,
        date = "2026-12-12",
        startedAtMs = baseNowMs - 1_800_000L,
        endedAtMs = baseNowMs,
        endedBy = TripEndedBy.DRIVER,
        distanceKm = 8.46,
        pingsSent = 18,
        stopsReached = listOf(
            StopArrivalRecord(1, baseNowMs - 1_500_000L, baseNowMs - 1_440_000L)
        ),
        boardedCount = 12,
        droppedCount = 12,
        absentCount = 1,
        expireAtMs = IstDateClassifier.expireAtMsFromEpochPlusDays(baseNowMs, 8),
        isPendingUpload = true,
        hasStopCoordinates = true
    )

    @Test
    fun `offline submitCompletedTrip queues locally and flushes once when online`() = runTest {
        var online = false
        val fakeStore = FakeBusTripStore()
        val localStore = InMemoryTripHistoryLocalStore()
        val repo = BusTripRepository(
            store = fakeStore,
            localStore = localStore,
            timeProvider = TimeProvider { baseNowMs },
            isOnlineProvider = { online },
            serverTimestampToken = { "__SERVER_TS__" }
        )

        val submitted = repo.submitCompletedTrip(sampleSummary("T_OFFLINE_1"))
        assertTrue(submitted.isPendingUpload)
        assertEquals(0, fakeStore.createCount)
        assertEquals(1, repo.diagnostics.value.pendingTripsCount)
        assertEquals(1, repo.loadCachedHistory("bus_07").size)

        // Come back online -> flushes once at bus_07_T_OFFLINE_1
        online = true
        assertTrue(repo.flushPendingTrips())
        assertEquals(1, fakeStore.createCount)
        assertEquals(0, repo.diagnostics.value.pendingTripsCount)
        assertFalse(repo.loadCachedHistory("bus_07").single().isPendingUpload)

        val stored = fakeStore.docs["bus_07_T_OFFLINE_1"]!!
        assertEquals(8.5, stored["distanceKm"])
        assertEquals(IstDateClassifier.expireAtMsFromEpochPlusDays(baseNowMs, 8), stored["expireAtMs"])
        assertFalse(stored.containsKey("points"))
        assertFalse(stored.containsKey("breadcrumbs"))
    }

    @Test
    fun `ALREADY_EXISTS response clears pending queue idempotently and 7-day fetch updates cache`() = runTest {
        val fakeStore = FakeBusTripStore().apply { failWithAlreadyExists = true }
        val localStore = InMemoryTripHistoryLocalStore()
        val repo = BusTripRepository(
            store = fakeStore,
            localStore = localStore,
            timeProvider = TimeProvider { baseNowMs },
            isOnlineProvider = { true },
            serverTimestampToken = { "__SERVER_TS__" }
        )

        val submitted = repo.submitCompletedTrip(sampleSummary("T_DUP_1"))
        assertFalse(submitted.isPendingUpload)
        assertEquals(0, repo.diagnostics.value.pendingTripsCount)

        // Seed another trip directly on server and fetch 7-day history
        val serverSummary = sampleSummary("T_SERVER_2")
        fakeStore.docs[serverSummary.docId] = repo.buildTripCreateFields(serverSummary)
        val fetched = repo.fetch7DayHistory("org1", "bus_07").getOrThrow()
        assertEquals(1, fetched.size)
        assertEquals("T_SERVER_2", fetched.single().tripId)
    }

    @Test
    fun `trip CREATE writes expireAt Timestamp matching expireAtMs when flag true and preserves flag across RC flip`() = runTest {
        var online = false
        var writeTsFlag = true
        val fakeStore = FakeBusTripStore()
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val localStore = com.example.data.DataStoreTripHistoryLocalStore(ctx)
        localStore.clearAll()

        val repo = BusTripRepository(
            store = fakeStore,
            localStore = localStore,
            timeProvider = TimeProvider { baseNowMs },
            isOnlineProvider = { online },
            serverTimestampToken = { "__SERVER_TS__" },
            writeExpireAtTimestampProvider = { writeTsFlag }
        )

        val queued = repo.submitCompletedTrip(sampleSummary("T_EXP_1"))
        assertTrue(queued.isPendingUpload)
        assertTrue(queued.includeExpireAtTimestamp)
        assertEquals(true, localStore.loadPendingTrips().single().includeExpireAtTimestamp)

        // Flip RC flag OFF before reconnect; stored includeExpireAtTimestamp remains true
        writeTsFlag = false
        online = true
        assertTrue(repo.flushPendingTrips())

        val doc = fakeStore.docs["bus_07_T_EXP_1"]!!
        val ts = doc["expireAt"] as com.google.firebase.Timestamp
        assertEquals(doc["expireAtMs"], ts.toDate().time)

        // New trip submitted while flag is FALSE omits expireAt
        repo.submitCompletedTrip(sampleSummary("T_EXP_2"))
        val docOff = fakeStore.docs["bus_07_T_EXP_2"]!!
        assertFalse(docOff.containsKey("expireAt"))
        assertTrue(docOff.containsKey("expireAtMs"))

        // Idempotent re-send produces identical map (same expireAt Timestamp)
        val sampleWithTs = sampleSummary("T_EXP_1").copy(includeExpireAtTimestamp = true)
        assertEquals(repo.buildTripCreateFields(sampleWithTs), repo.buildTripCreateFields(sampleWithTs))
        localStore.clearAll()
    }
}

