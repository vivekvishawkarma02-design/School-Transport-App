package com.example

import com.example.data.DataSourceDecision
import com.example.data.DataSourcePolicy
import com.example.data.RemoteFlagSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DataSourcePolicyTest {

    @Test
    fun `release with remote true uses Firestore`() {
        val decision = DataSourcePolicy.resolve(
            buildConfigDefault = true,
            isFirebaseConfigured = true,
            remoteValue = true,
            remoteSource = RemoteFlagSource.REMOTE
        )
        assertEquals(DataSourceDecision.UseFirestore, decision)
    }

    @Test
    fun `release with explicit remote false honors kill switch`() {
        val decision = DataSourcePolicy.resolve(
            buildConfigDefault = true,
            isFirebaseConfigured = true,
            remoteValue = false,
            remoteSource = RemoteFlagSource.REMOTE
        )
        assertEquals(DataSourceDecision.UseDemo, decision)
    }

    @Test
    fun `release fetch failed with prior activated remote value keeps that remote value`() {
        val keepFalse = DataSourcePolicy.resolve(
            buildConfigDefault = true,
            isFirebaseConfigured = true,
            remoteValue = false,
            remoteSource = RemoteFlagSource.REMOTE
        )
        val keepTrue = DataSourcePolicy.resolve(
            buildConfigDefault = true,
            isFirebaseConfigured = true,
            remoteValue = true,
            remoteSource = RemoteFlagSource.REMOTE
        )
        assertEquals(DataSourceDecision.UseDemo, keepFalse)
        assertEquals(DataSourceDecision.UseFirestore, keepTrue)
    }

    @Test
    fun `release fetch failed with no prior remote value falls back to BuildConfig default Firestore`() {
        assertEquals(
            DataSourceDecision.UseFirestore,
            DataSourcePolicy.resolve(
                buildConfigDefault = true,
                isFirebaseConfigured = true,
                remoteValue = null,
                remoteSource = RemoteFlagSource.NONE
            )
        )
        assertEquals(
            DataSourceDecision.UseFirestore,
            DataSourcePolicy.resolve(
                buildConfigDefault = true,
                isFirebaseConfigured = true,
                remoteValue = false,
                remoteSource = RemoteFlagSource.DEFAULT
            )
        )
        assertEquals(
            DataSourceDecision.UseFirestore,
            DataSourcePolicy.resolve(
                buildConfigDefault = true,
                isFirebaseConfigured = true,
                remoteValue = false,
                remoteSource = RemoteFlagSource.STATIC
            )
        )
        assertEquals(
            DataSourceDecision.UseFirestore,
            DataSourcePolicy.resolve(
                buildConfigDefault = true,
                isFirebaseConfigured = true,
                remoteValue = null,
                remoteSource = RemoteFlagSource.REMOTE
            )
        )
    }

    @Test
    fun `release with Firebase not configured returns SetupIncomplete instead of Demo`() {
        val decision = DataSourcePolicy.resolve(
            buildConfigDefault = true,
            isFirebaseConfigured = false,
            remoteValue = null,
            remoteSource = RemoteFlagSource.NONE
        )
        assertEquals(DataSourceDecision.SetupIncomplete, decision)
    }

    @Test
    fun `debug preserves existing demo default behavior`() {
        assertEquals(
            DataSourceDecision.UseDemo,
            DataSourcePolicy.resolve(
                buildConfigDefault = false,
                isFirebaseConfigured = false,
                remoteValue = null,
                remoteSource = RemoteFlagSource.NONE
            )
        )
        assertEquals(
            DataSourceDecision.UseDemo,
            DataSourcePolicy.resolve(
                buildConfigDefault = false,
                isFirebaseConfigured = true,
                remoteValue = null,
                remoteSource = RemoteFlagSource.DEFAULT
            )
        )
        assertEquals(
            DataSourceDecision.UseFirestore,
            DataSourcePolicy.resolve(
                buildConfigDefault = false,
                isFirebaseConfigured = true,
                remoteValue = true,
                remoteSource = RemoteFlagSource.REMOTE
            )
        )
    }

    @Test
    fun `real and demo sessions never mix`() {
        // Real signed-in driver in release build -> always Firestore, never Demo
        assertFalse(DataSourcePolicy.isDemoSessionActive(useFirestoreDataSource = true, isDemoGuest = false))
        assertTrue(DataSourcePolicy.shouldUseFirestoreForSession(useFirestoreDataSource = true, isDemoGuest = false))

        // Reviewer tapping subtle Demo button in release build -> always Demo, never Firestore
        assertTrue(DataSourcePolicy.isDemoSessionActive(useFirestoreDataSource = true, isDemoGuest = true))
        assertFalse(DataSourcePolicy.shouldUseFirestoreForSession(useFirestoreDataSource = true, isDemoGuest = true))

        // Debug default or explicit kill switch -> Demo
        assertTrue(DataSourcePolicy.isDemoSessionActive(useFirestoreDataSource = false, isDemoGuest = false))
        assertFalse(DataSourcePolicy.shouldUseFirestoreForSession(useFirestoreDataSource = false, isDemoGuest = false))
        assertTrue(DataSourcePolicy.isDemoSessionActive(useFirestoreDataSource = false, isDemoGuest = true))
        assertFalse(DataSourcePolicy.shouldUseFirestoreForSession(useFirestoreDataSource = false, isDemoGuest = true))
    }

    @Test
    fun `debug BuildConfig default remains false`() {
        // Unit tests run in debug variant where USE_FIRESTORE_DATA_SOURCE is false
        assertFalse(BuildConfig.USE_FIRESTORE_DATA_SOURCE)
    }
}
