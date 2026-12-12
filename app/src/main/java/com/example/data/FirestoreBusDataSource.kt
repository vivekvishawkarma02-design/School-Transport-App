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
    private val timeProvider: TimeProvider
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
                        fallbackOrgId = orgIdFromPath
                    )
                    warnings += mapped.warnings.map { w -> "${mapped.bus.busKey}: $w" }
                    // Enforce strict driver membership client-side as well
                    if (uid in mapped.bus.driverUids) mapped.bus else null
                }.sortedBy { it.busName.ifBlank { it.busNumber } }

                BusSyncEvent(
                    buses = buses,
                    isFromCache = querySnapshot.metadata.isFromCache,
                    approxPayloadBytes = totalBytes,
                    parseWarnings = warnings,
                    receivedAtMs = timeProvider.nowMs()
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
