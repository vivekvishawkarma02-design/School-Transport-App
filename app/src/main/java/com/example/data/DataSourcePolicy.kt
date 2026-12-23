package com.example.data

/**
 * Resolution result for whether the app should connect to Firestore, use Demo data,
 * or show a setup-incomplete state because Firebase is missing in a real build.
 */
sealed interface DataSourceDecision {
    data object UseFirestore : DataSourceDecision
    data object UseDemo : DataSourceDecision
    data object SetupIncomplete : DataSourceDecision
}

/**
 * Origin of the `use_firestore_data_source` Remote Config flag value.
 */
enum class RemoteFlagSource {
    NONE,
    DEFAULT,
    STATIC,
    REMOTE
}

/**
 * Pure-Kotlin policy governing release defaults, Remote Config fallback behavior,
 * Firebase-not-configured handling, and strict separation between real and demo sessions.
 */
object DataSourcePolicy {

    /**
     * Resolves the app's configured data source:
     * 1. When Firebase is NOT configured:
     *    - If [buildConfigDefault] is true (release): [DataSourceDecision.SetupIncomplete]
     *      so the app neither crashes nor silently falls back to fake/demo data.
     *    - If [buildConfigDefault] is false (debug): [DataSourceDecision.UseDemo].
     * 2. When Remote Config has an activated remote value ([RemoteFlagSource.REMOTE] and
     *    non-null [remoteValue]): honor it (preserving explicit remote `false` kill switch
     *    as well as remote `true`).
     * 3. Otherwise (fetch failed, timed out, or default-only with no prior remote value):
     *    fall back to [buildConfigDefault] (release -> Firestore, debug -> Demo).
     */
    fun resolve(
        buildConfigDefault: Boolean,
        isFirebaseConfigured: Boolean,
        remoteValue: Boolean?,
        remoteSource: RemoteFlagSource
    ): DataSourceDecision {
        if (!isFirebaseConfigured) {
            return if (buildConfigDefault) {
                DataSourceDecision.SetupIncomplete
            } else {
                DataSourceDecision.UseDemo
            }
        }
        if (remoteSource == RemoteFlagSource.REMOTE && remoteValue != null) {
            return if (remoteValue) DataSourceDecision.UseFirestore else DataSourceDecision.UseDemo
        }
        return if (buildConfigDefault) DataSourceDecision.UseFirestore else DataSourceDecision.UseDemo
    }

    /**
     * True when the current session should run on Demo data:
     * - User explicitly tapped into the secondary Demo guest mode ([isDemoGuest] = true), OR
     * - App config resolved to demo mode ([useFirestoreDataSource] = false, e.g. debug default
     *   or explicit Remote Config kill switch).
     */
    fun isDemoSessionActive(
        useFirestoreDataSource: Boolean,
        isDemoGuest: Boolean
    ): Boolean = isDemoGuest || !useFirestoreDataSource

    /**
     * True when the current session must read/write real Firestore data.
     * A real signed-in driver (`isDemoGuest = false`) when [useFirestoreDataSource] is true
     * will never receive demo data.
     */
    fun shouldUseFirestoreForSession(
        useFirestoreDataSource: Boolean,
        isDemoGuest: Boolean
    ): Boolean = useFirestoreDataSource && !isDemoGuest
}
