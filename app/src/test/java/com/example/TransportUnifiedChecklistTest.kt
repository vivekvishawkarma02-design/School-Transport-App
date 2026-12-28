package com.example

import com.example.data.TransportChecklistResource
import com.example.domain.PostTripSweepState
import com.example.domain.UnifiedChecklistAggregator
import com.example.domain.UnifiedChecklistSource
import com.example.ui.design.PreTripChecklistState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransportUnifiedChecklistTest {

    @Test
    fun `unified checklist merges pre-trip local, main route checklist, and post-trip sweep accurately`() {
        val preTrip = PreTripChecklistState(brakesOk = true, kitOk = true, doorsOk = false, helplineOk = false)
        val remote = listOf(
            TransportChecklistResource(
                id = "rc_1",
                kind = "ROUTE_CHECKLIST",
                title = "Route A Morning",
                routeTag = "Route A",
                steps = listOf("Verify roster tablet", "Check fog lights"),
                authorName = "Owner"
            )
        )
        val postTrip = PostTripSweepState(
            backSeatsClear = true,
            underSeatsClear = true,
            sleepingChildChecked = true,
            doorsWindowsSecured = true
        )

        val preOnly = UnifiedChecklistAggregator.build(
            preTrip = preTrip,
            remoteChecklists = remote,
            checkedRemoteIds = setOf("rc_1_0"),
            includePostTrip = false
        )
        assertEquals(6, preOnly.totalCount)
        assertEquals(3, preOnly.doneCount)
        assertEquals(0.5f, preOnly.progressRatio, 0.01f)
        assertFalse(preOnly.isComplete)
        assertEquals(4, preOnly.itemsBySource(UnifiedChecklistSource.PRE_TRIP_LOCAL).size)
        assertEquals(2, preOnly.itemsBySource(UnifiedChecklistSource.MAIN_ROUTE_CHECKLIST).size)
        assertEquals(0, preOnly.itemsBySource(UnifiedChecklistSource.POST_TRIP_SWEEP).size)

        val withSweep = UnifiedChecklistAggregator.build(
            preTrip = PreTripChecklistState(brakesOk = true, kitOk = true, doorsOk = true, helplineOk = true),
            remoteChecklists = remote,
            checkedRemoteIds = setOf("rc_1_0", "rc_1_1"),
            postTripSweep = postTrip,
            includePostTrip = true
        )
        assertEquals(10, withSweep.totalCount)
        assertEquals(10, withSweep.doneCount)
        assertTrue(withSweep.isComplete)
    }
}
