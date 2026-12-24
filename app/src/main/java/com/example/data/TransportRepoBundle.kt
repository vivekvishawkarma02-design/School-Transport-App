package com.example.data

import android.content.Context
import com.example.domain.TimeProvider

/**
 * Wires the Transport repositories cleanly with Remote Config TTL flags and
 * M13 membership access-denial hooks.
 */
class TransportRepoBundle(
    appContext: Context,
    timeProvider: TimeProvider,
    demoDataSource: DemoBusDataSource,
    writeExpireAtTimestampProvider: () -> Boolean,
    isUploadPausedProvider: () -> Boolean,
    onWritePermissionDenied: (orgId: String, collectionPath: String) -> Unit,
    contractV11EnabledProvider: () -> Boolean = { false },
    activeTripIdProvider: () -> String? = { null }
) {
    val trustedClockGateway: TrustedClockGateway = DataStoreTrustedClockGateway(appContext)

    val firestoreDataSource: FirestoreBusDataSource? by lazy {
        FirebaseRuntime.firestoreOrNull(appContext)?.let { db ->
            FirestoreBusDataSource(db, timeProvider, trustedClockGateway, contractV11EnabledProvider)
        }
    }

    val linkRepository = DriverLinkRepository(
        dbProvider = { FirebaseRuntime.firestoreOrNull(appContext) },
        timeProvider = timeProvider,
        isOnlineProvider = { FirebaseRuntime.isNetworkConnected(appContext) },
        onWritePermissionDenied = onWritePermissionDenied
    )

    val firestoreLiveRepository = BusLiveRepository(
        store = FirestoreBusLiveStore { FirebaseRuntime.firestoreOrNull(appContext) },
        timeProvider = timeProvider,
        isOnlineProvider = { FirebaseRuntime.isNetworkConnected(appContext) },
        onWritePermissionDenied = onWritePermissionDenied,
        contractV11EnabledProvider = contractV11EnabledProvider
    )

    val demoLiveRepository = BusLiveRepository(
        store = demoDataSource.demoLiveStore,
        timeProvider = timeProvider,
        isOnlineProvider = { true },
        onWritePermissionDenied = onWritePermissionDenied,
        contractV11EnabledProvider = contractV11EnabledProvider
    )

    val firestoreBoardingRepository = ChildBusStatusRepository(
        store = FirestoreChildBusStatusStore { FirebaseRuntime.firestoreOrNull(appContext) },
        queueStore = DataStorePendingMarkQueueStore(appContext),
        timeProvider = timeProvider,
        isOnlineProvider = { FirebaseRuntime.isNetworkConnected(appContext) },
        writeExpireAtTimestampProvider = writeExpireAtTimestampProvider,
        isUploadPausedProvider = isUploadPausedProvider,
        onWritePermissionDenied = onWritePermissionDenied,
        activeTripIdProvider = activeTripIdProvider
    )

    val demoBoardingRepository = ChildBusStatusRepository(
        store = demoDataSource.demoChildBusStatusStore,
        queueStore = InMemoryPendingMarkQueueStore(),
        timeProvider = timeProvider,
        isOnlineProvider = { true },
        writeExpireAtTimestampProvider = writeExpireAtTimestampProvider,
        isUploadPausedProvider = isUploadPausedProvider,
        onWritePermissionDenied = onWritePermissionDenied,
        activeTripIdProvider = activeTripIdProvider
    )

    val firestoreTripRepository = BusTripRepository(
        store = FirestoreBusTripStore { FirebaseRuntime.firestoreOrNull(appContext) },
        localStore = DataStoreTripHistoryLocalStore(appContext),
        timeProvider = timeProvider,
        isOnlineProvider = { FirebaseRuntime.isNetworkConnected(appContext) },
        writeExpireAtTimestampProvider = writeExpireAtTimestampProvider,
        isUploadPausedProvider = isUploadPausedProvider,
        onWritePermissionDenied = onWritePermissionDenied,
        contractV11EnabledProvider = contractV11EnabledProvider,
        activeTripIdProvider = activeTripIdProvider
    )

    val demoTripRepository = BusTripRepository(
        store = demoDataSource.demoBusTripStore,
        localStore = InMemoryTripHistoryLocalStore(),
        timeProvider = timeProvider,
        isOnlineProvider = { true },
        writeExpireAtTimestampProvider = writeExpireAtTimestampProvider,
        isUploadPausedProvider = isUploadPausedProvider,
        onWritePermissionDenied = onWritePermissionDenied,
        contractV11EnabledProvider = contractV11EnabledProvider,
        activeTripIdProvider = activeTripIdProvider
    )
}
