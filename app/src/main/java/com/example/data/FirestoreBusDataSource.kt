package com.example.data

import com.example.domain.BusSummaryMapper
import com.example.domain.TimeProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

class FirestoreBusDataSource(
    private val db: FirebaseFirestore,
    private val timeProvider: TimeProvider,
    private val trustedClockGateway: TrustedClockGateway? = null,
    private val contractV11EnabledProvider: () -> Boolean = { false }
) : BusDataSource {

    override val kind: DataSourceKind = DataSourceKind.FIRESTORE

    override fun observeDriverBuses(uid: String): Flow<BusSyncEvent> {
        require(uid.isNotBlank()) { "Authenticated UID is required to observe buses" }
        val query = db.collectionGroup(COLLECTION_BUS_SUMMARIES)
            .whereArrayContains(FIELD_DRIVER_UIDS, uid)

        return query.snapshots()
            .map { querySnapshot ->
                val warnings = mutableListOf<String>()
                var totalBytes = 0
                val buses = querySnapshot.documents.mapNotNull { doc ->
                    val orgIdFromPath = doc.reference.parent.parent?.id.orEmpty()
                    val dataMap = doc.data
                    totalBytes += estimateMapBytes(dataMap)
                    val mapped = BusSummaryMapper.map(
                        documentId = doc.id,
                        raw = dataMap,
                        fallbackOrgId = orgIdFromPath,
                        contractV11Enabled = contractV11EnabledProvider()
                    )
                    warnings += mapped.warnings.map { w -> "${mapped.bus.busKey}: $w" }
                    // Enforce strict driver membership client-side as well
                    if (uid in mapped.bus.driverUids) mapped.bus else null
                }.sortedBy { it.busName.ifBlank { it.busNumber } }

                val nowMs = timeProvider.nowMs()
                val latestServerDocTs = buses.maxOfOrNull { bus ->
                    maxOf(
                        bus.vehiclePlan.planUpdatedAtMs ?: 0L,
                        bus.publishedAtMs ?: 0L,
                        bus.updatedAtMs ?: 0L
                    )
                }?.takeIf { it > 0L }
                trustedClockGateway?.let { gateway ->
                    gateway.recordServerReadObservation(
                        isFromCache = querySnapshot.metadata.isFromCache,
                        serverDocTimestampMs = latestServerDocTs,
                        deviceWallNowMs = nowMs
                    )
                    gateway.cacheVehiclePlans(buses)
                }

                BusSyncEvent(
                    buses = buses,
                    isFromCache = querySnapshot.metadata.isFromCache,
                    approxPayloadBytes = totalBytes,
                    parseWarnings = warnings,
                    receivedAtMs = nowMs
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) {
                    throw error
                }
                val root = firestoreError ?: error
                handleFirestoreError(root, OperationType.LIST, "collectionGroup/$COLLECTION_BUS_SUMMARIES")
                throw root
            }
    }

    private fun estimateMapBytes(value: Any?): Int = when (value) {
        null -> 4
        is String -> value.length * 2 + 8
        is Number, is Boolean -> 8
        is Map<*, *> -> value.entries.sumOf { (k, v) ->
            (k?.toString()?.length ?: 0) + estimateMapBytes(v) + 8
        }
        is List<*> -> value.sumOf { estimateMapBytes(it) + 4 }
        else -> 16
    }

    companion object {
        const val COLLECTION_BUS_SUMMARIES = "busSummaries"
        const val FIELD_DRIVER_UIDS = "driverUids"
    }
}
