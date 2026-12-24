package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.BusLiveRepository
import com.example.data.BusLiveStore
import com.example.data.DriverPreferences
import com.example.data.InMemoryTripBudgetStore
import com.example.data.LogScrubber
import com.example.data.MaskedErrorDiagnosticsStore
import com.example.data.MaskedErrorEntry
import com.example.data.OperationType
import com.example.data.PersistedActiveTrip
import com.example.data.SharedWriteBudget
import com.example.data.SupportReportBuilder
import com.example.data.SupportReportInput
import com.example.data.TripLifecyclePhase
import com.example.data.TripStateMachine
import com.example.data.TripSyncChip
import com.example.data.handleFirestoreError
import com.example.domain.BoardingStateMachine
import com.example.domain.DesiredLocationAccuracy
import com.example.domain.IstDate
import com.example.domain.LocationSample
import com.example.domain.PingPolicyConfig
import com.example.domain.TimeProvider
import com.example.location.LocationSource
import com.example.model.BusRoute
import com.example.model.BusStatus
import com.example.model.BusStop
import com.example.model.BusSummary
import com.example.model.RouteShift
import com.example.model.TripMode
import com.example.ui.components.classifyBannerFeedback
import com.example.ui.design.FeedbackKind
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

private class ReliabilityFakeLiveStore : BusLiveStore {
    val starts = mutableListOf<Map<String, Any>>()
    val pings = mutableListOf<Map<String, Any>>()
    val ends = mutableListOf<Map<String, Any>>()

    override suspend fun getLiveDoc(orgId: String, busKey: String): Map<String, Any?>? = null
    override suspend fun setStartDoc(orgId: String, busKey: String, fields: Map<String, Any>) { starts += fields }
    override suspend fun updatePingDoc(orgId: String, busKey: String, fields: Map<String, Any>) { pings += fields }
    override suspend fun updateEndDoc(orgId: String, busKey: String, fields: Map<String, Any>) { ends += fields }
}

private class ManualEmitLocationSource : LocationSource {
    val flow = MutableSharedFlow<LocationSample>(replay = 0, extraBufferCapacity = 16)
    override fun observeLocations(desiredAccuracy: Flow<DesiredLocationAccuracy>): Flow<LocationSample> = flow
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAndReliabilityTest {

    private lateinit var context: Context

    private val stops = listOf(
        BusStop(order = 1, stopName = "Stop A", lat = 28.6279, lng = 77.3649),
        BusStop(order = 2, stopName = "Stop B", lat = 28.6422, lng = 77.3595)
    )

    private val bus = BusSummary(
        schemaVersion = 1,
        orgId = "org_1",
        busKey = "bus_07",
        busName = "Bus 07",
        driverUids = listOf("uid_driver"),
        status = BusStatus.ACTIVE,
        routes = listOf(BusRoute("Morning", RouteShift.MORNING, stops))
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        MaskedErrorDiagnosticsStore.clear(context)
        MaskedErrorDiagnosticsStore.resetMemoryForTest()
    }

    @After
    fun tearDown() {
        MaskedErrorDiagnosticsStore.clear(context)
        MaskedErrorDiagnosticsStore.resetMemoryForTest()
    }

    private fun locateMainJavaRoot(): File {
        val candidates = listOf(File("src/main/java"), File("app/src/main/java"))
        return candidates.firstOrNull { it.exists() && it.isDirectory }
            ?: error("Could not locate src/main/java from ${File(".").absolutePath}")
    }

    @Test
    fun `LogScrubber strips PII secrets paths coordinates and caps length`() {
        val emailScrubbed = LogScrubber.scrub("Failed for driver.ramesh@example.com during sync")
        assertFalse(emailScrubbed.contains("driver.ramesh@example.com"))
        assertTrue(emailScrubbed.contains("[EMAIL_REDACTED]"))
        assertTrue(emailScrubbed.contains("during sync"))

        val tokenScrubbed = LogScrubber.scrub(
            "auth Bearer abc123DEF_456-xyz and jwt eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3In0.sig"
        )
        assertFalse(tokenScrubbed.contains("abc123DEF_456-xyz"))
        assertFalse(tokenScrubbed.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertTrue(tokenScrubbed.contains("[TOKEN_REDACTED]"))

        val keyScrubbed = LogScrubber.scrub(
            "keys AIzaSyAbCdEfGhIjKlMnOpQrStUvWxYz ya29.a0AfH6SMExampleToken123"
        )
        assertFalse(keyScrubbed.contains("AIzaSy"))
        assertFalse(keyScrubbed.contains("ya29."))
        assertTrue(keyScrubbed.contains("[KEY_REDACTED]"))

        val kvScrubbed = LogScrubber.scrub(
            "uid=abc999 userId:u1 driverUid=d2 childKey=c3 busKey=b4 orgId=o5 tripId=t6 phone=9876543210 email=driver@example.com"
        )
        for (secret in listOf("abc999", "u1", "d2", "c3", "b4", "o5", "t6", "9876543210", "driver@example.com")) {
            assertFalse("Expected $secret to be scrubbed in $kvScrubbed", kvScrubbed.contains(secret))
        }

        val coordScrubbed = LogScrubber.scrub("lat=28.6279 lng:77.3649 pos 28.6422, 77.3595")
        assertFalse(coordScrubbed.contains("28.6279"))
        assertFalse(coordScrubbed.contains("77.3649"))
        assertFalse(coordScrubbed.contains("28.6422"))
        assertTrue(coordScrubbed.contains("[COORDS_REDACTED]"))

        val pathScrubbed = LogScrubber.scrub(
            "Denied at /organisations/org_secret_99/childBusStatus/child_1_20261216"
        )
        assertFalse(pathScrubbed.contains("org_secret_99"))
        assertFalse(pathScrubbed.contains("child_1_20261216"))
        assertTrue(pathScrubbed.contains("organisations/{orgId}/childBusStatus"))

        val uidScrubbed = LogScrubber.scrub("actor AbCdEfGhIjKlMnOpQrSt12345678 phone +91 98765 43210")
        assertFalse(uidScrubbed.contains("AbCdEfGhIjKlMnOpQrSt12345678"))
        assertFalse(uidScrubbed.contains("98765"))
        assertTrue(uidScrubbed.contains("[ID_REDACTED]"))
        assertTrue(uidScrubbed.contains("[PHONE_REDACTED]"))

        val longText = "x".repeat(500)
        assertEquals(240, LogScrubber.scrub(longText).length)

        val normal = LogScrubber.scrub("Network request timed out while fetching route")
        assertEquals("Network request timed out while fetching route", normal)
    }

    @Test
    fun `MaskedErrorDiagnosticsStore keeps 20 FIFO entries persists via cached context and clears`() {
        MaskedErrorDiagnosticsStore.initialize(context)
        for (i in 1..25) {
            MaskedErrorDiagnosticsStore.record(
                context = null,
                errorCode = "ERR_CODE_$i",
                operation = "write",
                pathPattern = "organisations/secret_org_$i/childBusStatus/child_${i}_20261216",
                timestampMs = 1_700_000_000_000L + i * 1_000L
            )
        }

        val inMemory = MaskedErrorDiagnosticsStore.snapshot()
        assertEquals(MaskedErrorDiagnosticsStore.MAX_ENTRIES, inMemory.size)
        assertEquals("ERR_CODE_6", inMemory.first().errorCode)
        assertEquals("ERR_CODE_25", inMemory.last().errorCode)
        assertFalse(inMemory.last().pathPattern.contains("secret_org_25"))
        assertFalse(inMemory.last().pathPattern.contains("child_25_20261216"))

        // Simulate fresh process restart: wipe in-memory cache and reload from SharedPreferences.
        MaskedErrorDiagnosticsStore.resetMemoryForTest()
        assertTrue(MaskedErrorDiagnosticsStore.snapshot().isEmpty())
        MaskedErrorDiagnosticsStore.initialize(context)
        val reloaded = MaskedErrorDiagnosticsStore.snapshot()
        assertEquals(20, reloaded.size)
        assertEquals("ERR_CODE_6", reloaded.first().errorCode)
        assertEquals("ERR_CODE_25", reloaded.last().errorCode)

        // Clear wipes both memory and persisted SharedPreferences entry.
        MaskedErrorDiagnosticsStore.clear()
        assertTrue(MaskedErrorDiagnosticsStore.snapshot().isEmpty())
        val prefs = context.getSharedPreferences(DriverPreferences.PREFS_NAME, Context.MODE_PRIVATE)
        assertNull(prefs.getString(MaskedErrorDiagnosticsStore.KEY_MASKED_ERRORS, null))
    }

    @Test
    fun `handleFirestoreError returns sanitized JSON without PII or raw document IDs`() {
        val ex = FirebaseFirestoreException(
            "PERMISSION_DENIED for driver@example.com uid=AbCdEfGhIjKlMnOpQrSt12345678",
            FirebaseFirestoreException.Code.PERMISSION_DENIED
        )
        val json = handleFirestoreError(
            exception = ex,
            operationType = OperationType.WRITE,
            path = "organisations/org_alpha_42/childBusStatus/child_99_20261216",
            context = context
        )
        val parsed = JSONObject(json)
        assertEquals("FIRESTORE_PERMISSION_DENIED", parsed.getString("errorCode"))
        assertEquals("write", parsed.getString("operationType"))
        assertEquals("organisations/{orgId}/childBusStatus", parsed.getString("path"))
        assertFalse(json.contains("driver@example.com"))
        assertFalse(json.contains("AbCdEfGhIjKlMnOpQrSt12345678"))
        assertFalse(json.contains("org_alpha_42"))
        assertFalse(json.contains("child_99_20261216"))
    }

    @Test
    fun `SupportReportBuilder outputs non-PII snapshot with IST timestamp and masked errors`() {
        val report = SupportReportBuilder.build(
            SupportReportInput(
                versionName = "1.4.2",
                versionCode = 14,
                sdkInt = 35,
                manufacturer = "Google",
                model = "Pixel",
                languageCode = "hi",
                isDemoMode = false,
                uidTail = "AbCdEfGhIjKlMnOpQrSt12345678",
                busCount = 2,
                hasSelectedBus = true,
                selectedBusStatus = "ACTIVE",
                tripPhase = "RUNNING",
                tripMode = "GPS",
                tripPingsSent = 5,
                dailyPingsSent = 18,
                pendingBoardingCount = 3,
                failedBoardingCount = 1,
                pendingTripCount = 0,
                appCheckState = "DISABLED",
                remoteConfigStatus = "ACTIVATED",
                hasFineLocation = true,
                hasNotificationPermission = true,
                isIgnoringBatteryOptimizations = false,
                isAccessPaused = false,
                lastAccessErrorCode = "email=leak@example.com +919876543210",
                isNetworkOnline = true,
                maskedErrors = listOf(
                    MaskedErrorEntry(
                        timestampMs = 1_765_859_400_000L, // 2025-12-16 09:00 IST
                        errorCode = "FIRESTORE_UNAVAILABLE",
                        operation = "update",
                        pathPattern = "organisations/{orgId}/busLive"
                    )
                ),
                nowMs = 1_765_860_000_000L // 2025-12-16 09:10 IST
            )
        )

        assertTrue(report.contains("App: 1.4.2 (14)"))
        assertTrue(report.contains("Session: tail-5678"))
        assertTrue(report.contains("boardingPending=3, boardingFailed=1, tripsPending=0"))
        assertTrue(report.contains("FIRESTORE_UNAVAILABLE"))
        assertTrue(report.contains("organisations/{orgId}/busLive"))
        assertTrue(report.contains("2025-12-16"))
        assertFalse(report.contains("AbCdEfGhIjKlMnOpQrSt12345678"))
        assertFalse(report.contains("leak@example.com"))
        assertFalse(report.contains("9876543210"))
    }

    @Test
    fun `BoardingStateMachine docId matches docIdFromIsoDate and is centralized`() {
        val date = IstDate(2026, 12, 16)
        assertEquals("child_42_20261216", BoardingStateMachine.docId("child_42", date))
        assertEquals(
            BoardingStateMachine.docId("child_42", date),
            BoardingStateMachine.docIdFromIsoDate("child_42", "2026-12-16")
        )
        assertEquals(
            "child_42_20261216",
            BoardingStateMachine.docIdFromIsoDate("child_42", "2026-12-16")
        )
        // Fallback path for malformed ISO strings preserves legacy strip-hyphen behavior.
        assertEquals(
            "child_42_bad2026",
            BoardingStateMachine.docIdFromIsoDate("child_42", "bad-2026")
        )

        val inlineDocIdRegex = Regex("""\$\{[^}]*childKey[^}]*\}_\d{8}""")
        val inlineCompactKeyRegex = Regex(
            """\$\{[^}]*(childKey|it\.key)[^}]*\}_\$\{[^}]*(toCompactString|replace\s*\(\s*"-"|date)""",
            RegexOption.IGNORE_CASE
        )
        val violations = mutableListOf<String>()
        locateMainJavaRoot().walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val norm = file.invariantSeparatorsPath
                if (norm.endsWith("/domain/BoardingStateMachine.kt")) return@forEach
                file.readLines().forEachIndexed { idx, line ->
                    val trimmed = line.trim()
                    if (trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEachIndexed
                    if (inlineDocIdRegex.containsMatchIn(line) || inlineCompactKeyRegex.containsMatchIn(line)) {
                        violations += "$norm:${idx + 1}: $trimmed"
                    }
                }
            }
        assertTrue(
            "Found inline childBusStatus docId construction outside BoardingStateMachine.kt:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    @Test
    fun `classifyBannerFeedback categorizes info error and success messages`() {
        assertEquals(
            FeedbackKind.INFO,
            classifyBannerFeedback("Ended offline", "Ended offline", "Auto ended", "Saved offline")
        )
        assertEquals(
            FeedbackKind.INFO,
            classifyBannerFeedback("Auto ended", "Ended offline", "Auto ended", "Saved offline")
        )
        assertEquals(
            FeedbackKind.INFO,
            classifyBannerFeedback("Saved offline", "Ended offline", "Auto ended", "Saved offline")
        )
        assertEquals(
            FeedbackKind.INFO,
            classifyBannerFeedback("Change queued for upload", "a", "b", "c")
        )
        assertEquals(
            FeedbackKind.ERROR,
            classifyBannerFeedback("Permission denied by server", "a", "b", "c")
        )
        assertEquals(
            FeedbackKind.ERROR,
            classifyBannerFeedback("Sync failed, try again", "a", "b", "c")
        )
        assertEquals(
            FeedbackKind.SUCCESS,
            classifyBannerFeedback("Bus linked successfully", "a", "b", "c")
        )
    }

    @Test
    fun `resumeInterruptedTrip restores running GPS trip without re-writing start doc and respects rate limit`() = runTest {
        var now = 5_000_000L
        var platformStarts = 0
        val budgetStore = InMemoryTripBudgetStore()
        budgetStore.saveActiveTrip(
            PersistedActiveTrip(
                orgId = "org_1",
                busKey = "bus_07",
                driverUid = "uid_driver",
                tripId = "TRIP_RESUME_01",
                shift = RouteShift.MORNING,
                startedAtMs = now - 600_000L,
                pingsSent = 3,
                lastPingAtMs = now - 10_000L,
                tripMode = TripMode.GPS
            )
        )
        val store = ReliabilityFakeLiveStore()
        val repo = BusLiveRepository(store, TimeProvider { now }, { true }, { "TS" }, { "DEL" })
        val budget = SharedWriteBudget(budgetStore, TimeProvider { now })
        val sm = TripStateMachine(
            scope = backgroundScope,
            timeProvider = TimeProvider { now },
            budget = budget,
            isOnlineProvider = { true },
            onStartPlatformService = { platformStarts++ }
        )
        val locSource = ManualEmitLocationSource()

        sm.inspectStartupRecovery("uid_driver")
        assertEquals("TRIP_RESUME_01", sm.state.value.unclosedTripRecovery?.tripId)

        val res = sm.resumeInterruptedTrip(
            bus = bus,
            driverUid = "uid_driver",
            stops = stops,
            repository = repo,
            locationSource = locSource,
            config = PingPolicyConfig(pingNearSeconds = 20, pingFarSeconds = 60),
            isDemoMode = false
        )
        assertEquals(Result.success(true), res)
        assertEquals(TripLifecyclePhase.RUNNING, sm.state.value.phase)
        assertEquals("TRIP_RESUME_01", sm.state.value.tripId)
        assertEquals(now - 600_000L, sm.state.value.startedAtMs)
        assertEquals(1, platformStarts)
        assertEquals(0, store.starts.size)
        assertNull(sm.state.value.unclosedTripRecovery)
        runCurrent()

        // 15s since last ping (< 20s floor): must NOT emit ping yet.
        now += 5_000L
        locSource.flow.emit(LocationSample(28.6345, 77.3620, accuracyM = 10.0, speedMps = 6f, timestampMs = now))
        runCurrent()
        assertEquals(0, store.pings.size)

        // 25s since last ping (>= 20s near interval): sends ping update, still no extra start doc.
        now += 10_000L
        locSource.flow.emit(LocationSample(28.6360, 77.3615, accuracyM = 10.0, speedMps = 6f, timestampMs = now))
        runCurrent()
        assertEquals(0, store.starts.size)
        assertEquals(1, store.pings.size)
    }

    @Test
    fun `resumeInterruptedTrip enters ACQUIRING_FIRST_FIX when killed before first fix`() = runTest {
        val now = 6_000_000L
        val budgetStore = InMemoryTripBudgetStore()
        budgetStore.saveActiveTrip(
            PersistedActiveTrip(
                orgId = "org_1",
                busKey = "bus_07",
                driverUid = "uid_driver",
                tripId = "TRIP_NO_FIX",
                shift = RouteShift.MORNING,
                startedAtMs = now - 30_000L,
                pingsSent = 0,
                lastPingAtMs = null,
                tripMode = TripMode.GPS
            )
        )
        val store = ReliabilityFakeLiveStore()
        val repo = BusLiveRepository(store, TimeProvider { now }, { true }, { "TS" }, { "DEL" })
        val sm = TripStateMachine(
            scope = backgroundScope,
            timeProvider = TimeProvider { now },
            budget = SharedWriteBudget(budgetStore, TimeProvider { now }),
            isOnlineProvider = { true }
        )

        val res = sm.resumeInterruptedTrip(
            bus = bus,
            driverUid = "uid_driver",
            stops = stops,
            repository = repo,
            locationSource = ManualEmitLocationSource(),
            config = PingPolicyConfig(),
            isDemoMode = false
        )
        assertEquals(Result.success(true), res)
        assertEquals(TripLifecyclePhase.ACQUIRING_FIRST_FIX, sm.state.value.phase)
        assertEquals(TripSyncChip.GPS_WEAK, sm.state.value.syncChip)
    }

    @Test
    fun `resumeInterruptedTrip restores MANUAL trip without starting platform service or writing busLive`() = runTest {
        val now = 7_000_000L
        var platformStarts = 0
        val budgetStore = InMemoryTripBudgetStore()
        budgetStore.saveActiveTrip(
            PersistedActiveTrip(
                orgId = "org_1",
                busKey = "bus_07",
                driverUid = "uid_driver",
                tripId = "TRIP_MANUAL_01",
                shift = RouteShift.EVENING,
                startedAtMs = now - 120_000L,
                pingsSent = 0,
                lastPingAtMs = null,
                tripMode = TripMode.MANUAL
            )
        )
        val store = ReliabilityFakeLiveStore()
        val repo = BusLiveRepository(store, TimeProvider { now }, { true }, { "TS" }, { "DEL" })
        val sm = TripStateMachine(
            scope = backgroundScope,
            timeProvider = TimeProvider { now },
            budget = SharedWriteBudget(budgetStore, TimeProvider { now }),
            isOnlineProvider = { true },
            onStartPlatformService = { platformStarts++ }
        )

        val res = sm.resumeInterruptedTrip(
            bus = bus,
            driverUid = "uid_driver",
            stops = stops,
            repository = repo,
            locationSource = ManualEmitLocationSource(),
            config = PingPolicyConfig(),
            isDemoMode = false
        )
        assertEquals(Result.success(true), res)
        assertEquals(TripLifecyclePhase.RUNNING, sm.state.value.phase)
        assertEquals(TripMode.MANUAL, sm.state.value.tripMode)
        assertEquals(0, platformStarts)
        assertTrue(store.starts.isEmpty())
        assertTrue(store.pings.isEmpty())
    }

    @Test
    fun `resumeInterruptedTrip auto-ends expired persisted trip cleanly`() = runTest {
        val now = 100_000_000L
        var autoEndedNotified = false
        val budgetStore = InMemoryTripBudgetStore()
        val config = PingPolicyConfig(tripMaxMinutes = 60)
        budgetStore.saveActiveTrip(
            PersistedActiveTrip(
                orgId = "org_1",
                busKey = "bus_07",
                driverUid = "uid_driver",
                tripId = "TRIP_EXPIRED_01",
                shift = RouteShift.MORNING,
                startedAtMs = now - (config.clampedTripMaxMinutes + 5L) * 60_000L,
                pingsSent = 2,
                lastPingAtMs = now - 30 * 60_000L,
                tripMode = TripMode.GPS
            )
        )
        val store = ReliabilityFakeLiveStore()
        val repo = BusLiveRepository(store, TimeProvider { now }, { true }, { "TS" }, { "DEL" })
        val sm = TripStateMachine(
            scope = backgroundScope,
            timeProvider = TimeProvider { now },
            budget = SharedWriteBudget(budgetStore, TimeProvider { now }),
            isOnlineProvider = { true },
            onTripAutoEndedNotice = { if (it) autoEndedNotified = true }
        )

        sm.inspectStartupRecovery("uid_driver")
        val res = sm.resumeInterruptedTrip(
            bus = bus,
            driverUid = "uid_driver",
            stops = stops,
            repository = repo,
            locationSource = ManualEmitLocationSource(),
            config = config,
            isDemoMode = false
        )
        assertEquals(Result.success(false), res)
        assertTrue(autoEndedNotified)
        assertEquals(1, store.ends.size)
        assertNull(sm.state.value.unclosedTripRecovery)
        assertEquals(TripLifecyclePhase.IDLE, sm.state.value.phase)
    }

    @Test
    fun `location collector stops on SecurityException and retries after backoff on transient error`() = runTest {
        var now = 8_000_000L
        val securityAttempts = AtomicInteger(0)
        val securitySource = object : LocationSource {
            override fun observeLocations(desiredAccuracy: Flow<DesiredLocationAccuracy>): Flow<LocationSample> = flow {
                securityAttempts.incrementAndGet()
                throw SecurityException("Location permission revoked")
            }
        }
        val smRevoked = TripStateMachine(
            scope = backgroundScope,
            timeProvider = TimeProvider { now },
            budget = SharedWriteBudget(InMemoryTripBudgetStore(), TimeProvider { now }),
            isOnlineProvider = { true }
        )
        val repo1 = BusLiveRepository(ReliabilityFakeLiveStore(), TimeProvider { now }, { true }, { "TS" }, { "DEL" })
        smRevoked.startTrip(bus, "uid_driver", RouteShift.MORNING, stops, repo1, securitySource, PingPolicyConfig(), false)
        runCurrent()
        advanceTimeBy(60_000L)
        runCurrent()
        assertEquals(1, securityAttempts.get())
        assertEquals("LOCATION_PERMISSION_REVOKED", smRevoked.state.value.lastErrorCode)
        assertEquals(TripSyncChip.GPS_WEAK, smRevoked.state.value.syncChip)

        // Transient error: should retry after 5s backoff and recover on second attempt.
        val transientAttempts = AtomicInteger(0)
        val recoveryFlow = MutableSharedFlow<LocationSample>(replay = 0, extraBufferCapacity = 4)
        val flakySource = object : LocationSource {
            override fun observeLocations(desiredAccuracy: Flow<DesiredLocationAccuracy>): Flow<LocationSample> = flow {
                if (transientAttempts.incrementAndGet() == 1) {
                    throw RuntimeException("Temporary provider failure")
                }
                recoveryFlow.collect { emit(it) }
            }
        }
        val store2 = ReliabilityFakeLiveStore()
        val repo2 = BusLiveRepository(store2, TimeProvider { now }, { true }, { "TS" }, { "DEL" })
        val smFlaky = TripStateMachine(
            scope = backgroundScope,
            timeProvider = TimeProvider { now },
            budget = SharedWriteBudget(InMemoryTripBudgetStore(), TimeProvider { now }),
            isOnlineProvider = { true }
        )
        smFlaky.startTrip(bus, "uid_driver", RouteShift.MORNING, stops, repo2, flakySource, PingPolicyConfig(), false)
        runCurrent()
        assertEquals(1, transientAttempts.get())

        now += 5_000L
        advanceTimeBy(5_100L)
        runCurrent()
        assertEquals(2, transientAttempts.get())

        recoveryFlow.emit(LocationSample(28.6279, 77.3649, accuracyM = 10.0, speedMps = 5f, timestampMs = now))
        runCurrent()
        assertEquals(TripLifecyclePhase.RUNNING, smFlaky.state.value.phase)
        assertEquals(1, store2.starts.size)
    }

    @Test
    fun `clearPersistedTripData wipes persisted active trip and resets state to IDLE`() = runTest {
        val now = 9_000_000L
        val budgetStore = InMemoryTripBudgetStore()
        budgetStore.saveActiveTrip(
            PersistedActiveTrip(
                orgId = "org_1",
                busKey = "bus_07",
                driverUid = "uid_driver",
                tripId = "TRIP_WIPE_01",
                shift = RouteShift.MORNING,
                startedAtMs = now - 10_000L,
                pingsSent = 1,
                lastPingAtMs = now - 5_000L,
                tripMode = TripMode.GPS
            )
        )
        val budget = SharedWriteBudget(budgetStore, TimeProvider { now })
        val sm = TripStateMachine(
            scope = backgroundScope,
            timeProvider = TimeProvider { now },
            budget = budget,
            isOnlineProvider = { true }
        )
        sm.inspectStartupRecovery("uid_driver")
        assertEquals("TRIP_WIPE_01", sm.state.value.unclosedTripRecovery?.tripId)

        sm.clearPersistedTripData()
        assertNull(budget.getPersistedActiveTrip())
        assertNull(sm.state.value.unclosedTripRecovery)
        assertEquals(TripLifecyclePhase.IDLE, sm.state.value.phase)
    }

    @Test
    fun `android util Log is only used inside FirestoreErrorLogger and CrashReporter`() {
        val logRegex = Regex("""(\bandroid\.util\.Log\b|\bLog\.[vdiwe]\s*\()""")
        val violations = mutableListOf<String>()
        locateMainJavaRoot().walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val norm = file.invariantSeparatorsPath
                val allowed = norm.endsWith("/data/FirestoreErrorLogger.kt") ||
                    norm.endsWith("/data/CrashReporter.kt")
                if (allowed) return@forEach
                file.readLines().forEachIndexed { idx, line ->
                    val trimmed = line.trim()
                    if (trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEachIndexed
                    if (logRegex.containsMatchIn(line)) {
                        violations += "$norm:${idx + 1}: $trimmed"
                    }
                }
            }
        assertTrue(
            "Found disallowed android.util.Log usage outside FirestoreErrorLogger.kt / CrashReporter.kt:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }
}
