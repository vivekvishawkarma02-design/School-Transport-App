package com.example.domain

import com.example.data.TransportChecklistResource
import com.example.ui.design.PreTripChecklistState

/**
 * Single unified checklist source-model aggregating all legacy Transport checklists:
 * 1) Local Pre-Trip safety checks (`PreTripChecklistState`)
 * 2) Remote route checklists from Main (`TransportChecklistResource` / `ROUTE_CHECKLIST`)
 * 3) Post-trip "No Child Left Behind" sweep (`PostTripSweepState`)
 *
 * Preserves all existing SharedPreferences keys & UI testTags with zero data migration needed.
 */
enum class UnifiedChecklistSource {
    PRE_TRIP_LOCAL,
    MAIN_ROUTE_CHECKLIST,
    POST_TRIP_SWEEP
}

data class UnifiedChecklistItem(
    val id: String,
    val source: UnifiedChecklistSource,
    val title: String,
    val routeTag: String,
    val isDone: Boolean
)

data class UnifiedChecklistSnapshot(
    val items: List<UnifiedChecklistItem>
) {
    val totalCount: Int get() = items.size
    val doneCount: Int get() = items.count { it.isDone }
    val progressRatio: Float
        get() = if (totalCount > 0) (doneCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) else 0f
    val isComplete: Boolean get() = totalCount > 0 && doneCount >= totalCount

    fun itemsBySource(source: UnifiedChecklistSource): List<UnifiedChecklistItem> =
        items.filter { it.source == source }
}

object UnifiedChecklistAggregator {

    fun build(
        preTrip: PreTripChecklistState = PreTripChecklistState(),
        remoteChecklists: List<TransportChecklistResource> = emptyList(),
        checkedRemoteIds: Set<String> = emptySet(),
        postTripSweep: PostTripSweepState = PostTripSweepState(),
        includePostTrip: Boolean = false
    ): UnifiedChecklistSnapshot = buildList {
        add(UnifiedChecklistItem("pretrip_brakes", UnifiedChecklistSource.PRE_TRIP_LOCAL, "Brakes, tyres & emergency exit", "Pre-Trip", preTrip.brakesOk))
        add(UnifiedChecklistItem("pretrip_kit", UnifiedChecklistSource.PRE_TRIP_LOCAL, "First-Aid kit & fire extinguisher", "Pre-Trip", preTrip.kitOk))
        add(UnifiedChecklistItem("pretrip_doors", UnifiedChecklistSource.PRE_TRIP_LOCAL, "Doors, mirrors & reverse horn", "Pre-Trip", preTrip.doorsOk))
        add(UnifiedChecklistItem("pretrip_helpline", UnifiedChecklistSource.PRE_TRIP_LOCAL, "Emergency helplines & GPS signal", "Pre-Trip", preTrip.helplineOk))

        remoteChecklists.forEach { cl ->
            cl.steps.forEachIndexed { idx, step ->
                val stepKey = "${cl.id}_$idx"
                add(
                    UnifiedChecklistItem(
                        id = stepKey,
                        source = UnifiedChecklistSource.MAIN_ROUTE_CHECKLIST,
                        title = step,
                        routeTag = cl.routeTag.ifBlank { "All Routes" },
                        isDone = stepKey in checkedRemoteIds
                    )
                )
            }
        }

        if (includePostTrip) {
            add(UnifiedChecklistItem("sweep_back", UnifiedChecklistSource.POST_TRIP_SWEEP, "Back seats clear", "Post-Trip", postTripSweep.backSeatsClear))
            add(UnifiedChecklistItem("sweep_under", UnifiedChecklistSource.POST_TRIP_SWEEP, "Under seats clear", "Post-Trip", postTripSweep.underSeatsClear))
            add(UnifiedChecklistItem("sweep_child", UnifiedChecklistSource.POST_TRIP_SWEEP, "No sleeping child left behind", "Post-Trip", postTripSweep.sleepingChildChecked))
            add(UnifiedChecklistItem("sweep_doors", UnifiedChecklistSource.POST_TRIP_SWEEP, "Doors & windows secured", "Post-Trip", postTripSweep.doorsWindowsSecured))
        }
    }.let { UnifiedChecklistSnapshot(it) }
}
