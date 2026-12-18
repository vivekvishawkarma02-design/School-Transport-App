package com.example

import android.content.Context
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.AccountDeletionState
import com.example.data.AppConfigState
import com.example.data.AppLanguage
import com.example.data.AppThemeMode
import com.example.data.BoardingSyncDiagnostics
import com.example.data.DriverAccessState
import com.example.data.DriverPrefsState
import com.example.data.DriverUiDataState
import com.example.data.MaskedErrorDiagnosticsStore
import com.example.data.PersistedActiveTrip
import com.example.data.TripHistoryDiagnostics
import com.example.data.TripSessionState
import com.example.domain.IstDate
import com.example.domain.IstDateClassifier
import com.example.domain.TimeProvider
import com.example.model.RouteShift
import com.example.model.TripMode
import com.example.ui.DriverSessionInfo
import com.example.ui.ProvideAppLanguage
import com.example.ui.components.BatteryOptimizationGuideCard
import com.example.ui.components.GlobalReportProblemDialogHost
import com.example.ui.components.ReportProblemDialog
import com.example.ui.components.TripRecoveryCard
import com.example.ui.design.ConfirmDialog
import com.example.ui.design.FeedbackController
import com.example.ui.design.LocalFeedbackController
import com.example.ui.design.OfflineBanner
import com.example.ui.screens.LinkCheckScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LocalMotionPolicy
import com.example.ui.theme.SchoolTransportTheme
import com.example.ui.theme.TransportMotionPolicy
import com.example.ui.theme.transportTypography
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReliabilityDialogRegistryTest {

    @get:Rule
    val composeRule = createComposeRule()

    private data class DialogRegistryEntry(
        val name: String,
        val buttonTags: List<String>,
        val render: @Composable (FeedbackController) -> Unit
    )

    private val fixedNowMs =
        IstDateClassifier.daysBetween(IstDate(1970, 1, 1), IstDate(2026, 12, 17)) * 86_400_000L +
            8L * 3600_000L

    private val fixedClock = TimeProvider { fixedNowMs }

    private val sampleRecovery = PersistedActiveTrip(
        orgId = "org_1",
        busKey = "bus_07",
        driverUid = "uid_driver_1",
        tripId = "trip_20261217_01",
        shift = RouteShift.MORNING,
        startedAtMs = fixedNowMs - 15 * 60_000L,
        pingsSent = 4,
        lastPingAtMs = fixedNowMs - 2 * 60_000L,
        tripMode = TripMode.GPS
    )

    private val longSyntheticReport = (1..40).joinToString("\n") { line ->
        "diagnostic_line_%02d: ok (counter=%d)".format(line, line * 3)
    }

    private val reliabilityDialogRegistry: List<DialogRegistryEntry> = listOf(
        DialogRegistryEntry(
            name = "TripRecoveryCard",
            buttonTags = listOf("resume_trip_button", "recover_end_trip_button"),
            render = {
                TripRecoveryCard(
                    recovery = sampleRecovery,
                    onRecoverInterruptedTrip = {},
                    onResumeInterruptedTrip = {},
                    busName = "Bus 07"
                )
            }
        ),
        DialogRegistryEntry(
            name = "BatteryOptimizationGuideCard",
            buttonTags = listOf("battery_opt_dismiss_button", "battery_opt_open_button"),
            render = {
                BatteryOptimizationGuideCard(
                    onOpenSettings = {},
                    onDismiss = {}
                )
            }
        ),
        DialogRegistryEntry(
            name = "ReportProblemDialog",
            buttonTags = listOf("report_close_button", "report_copy_button", "report_share_button"),
            render = { feedback ->
                ReportProblemDialog(
                    reportText = longSyntheticReport,
                    supportEmail = "support@example.com",
                    onDismiss = {},
                    onCopied = { feedback.showSuccess("copied", isCritical = false) }
                )
            }
        ),
        DialogRegistryEntry(
            name = "GlobalReportProblemDialogHost",
            buttonTags = listOf("report_close_button", "report_copy_button", "report_share_button"),
            render = {
                GlobalReportProblemDialogHost(
                    visible = true,
                    session = DriverSessionInfo(uid = "uid_driver_1"),
                    config = AppConfigState(useFirestoreDataSource = false, supportEmail = "support@example.com"),
                    busCount = 1,
                    selectedBus = null,
                    tripState = TripSessionState(),
                    boardingDiagnostics = BoardingSyncDiagnostics(),
                    tripHistoryDiagnostics = TripHistoryDiagnostics(),
                    accessState = DriverAccessState(),
                    isNetworkOnline = true,
                    onDismiss = {}
                )
            }
        )
    )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        MaskedErrorDiagnosticsStore.clear(context)
        MaskedErrorDiagnosticsStore.resetMemoryForTest()
    }

    @After
    fun tearDown() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        MaskedErrorDiagnosticsStore.clear(context)
        MaskedErrorDiagnosticsStore.resetMemoryForTest()
    }

    @Composable
    private fun CompactTestWrapper(
        isHindi: Boolean,
        fontScale: Float,
        reduceMotion: Boolean = false,
        feedbackController: FeedbackController = FeedbackController(),
        content: @Composable () -> Unit
    ) {
        val currentDensity = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(
                density = currentDensity.density,
                fontScale = fontScale
            )
        ) {
            SchoolTransportTheme(
                themeMode = AppThemeMode.LIGHT,
                isHindi = isHindi
            ) {
                CompositionLocalProvider(
                    LocalMotionPolicy provides TransportMotionPolicy(reduceMotion = reduceMotion),
                    LocalFeedbackController provides feedbackController
                ) {
                    ProvideAppLanguage(
                        language = if (isHindi) AppLanguage.HINDI else AppLanguage.ENGLISH
                    ) {
                        Surface(modifier = Modifier.width(320.dp)) {
                            content()
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `every public composable in ReliabilityDialogs is registered in dialog registry`() {
        val file = listOf(
            File("src/main/java/com/example/ui/components/ReliabilityDialogs.kt"),
            File("app/src/main/java/com/example/ui/components/ReliabilityDialogs.kt")
        ).firstOrNull { it.isFile }
            ?: error("Could not locate ReliabilityDialogs.kt")

        val source = file.readText()
        val composableRegex = Regex(
            """@Composable\s+(?:@\w+(?:\([^)]*\))?\s+)*(?:(private|internal|public)\s+)?fun\s+([A-Z]\w*)\s*\("""
        )
        val publicComposables = composableRegex.findAll(source)
            .filter { it.groupValues[1] != "private" }
            .map { it.groupValues[2] }
            .toSet()

        val registered = reliabilityDialogRegistry.map { it.name }.toSet()
        assertEquals(
            "ReliabilityDialogs.kt public composables must match reliabilityDialogRegistry",
            publicComposables,
            registered
        )
    }

    @Test
    fun `all registered reliability dialogs and cards render in EN 1x and HI 1_3x with 48dp buttons`() {
        var entryIndex by mutableIntStateOf(0)
        var isHindi by mutableStateOf(false)
        var fontScale by mutableStateOf(1.0f)
        val feedback = FeedbackController()

        composeRule.setContent {
            CompactTestWrapper(
                isHindi = isHindi,
                fontScale = fontScale,
                reduceMotion = isHindi,
                feedbackController = feedback
            ) {
                reliabilityDialogRegistry[entryIndex].render(feedback)
            }
        }

        val configs = listOf(false to 1.0f, true to 1.3f)
        for ((hi, scale) in configs) {
            isHindi = hi
            fontScale = scale
            reliabilityDialogRegistry.forEachIndexed { idx, entry ->
                entryIndex = idx
                composeRule.waitForIdle()
                entry.buttonTags.forEach { tag ->
                    composeRule.onNodeWithTag(tag)
                        .assertExists("Missing $tag for ${entry.name} (hi=$hi, scale=$scale)")
                        .assertHeightIsAtLeast(48.dp)
                }
            }
        }
    }

    @Test
    fun `TripRecoveryCard without resume callback and ConfirmDialog variants render with 48dp buttons`() {
        var mode by mutableIntStateOf(0)
        composeRule.setContent {
            CompactTestWrapper(isHindi = true, fontScale = 1.3f) {
                when (mode) {
                    0 -> TripRecoveryCard(
                        recovery = sampleRecovery.copy(tripMode = TripMode.MANUAL),
                        onRecoverInterruptedTrip = {},
                        onResumeInterruptedTrip = null,
                        busName = "Bus 07"
                    )
                    1 -> ConfirmDialog(
                        title = "End trip?",
                        message = "This will finish the active trip.",
                        confirmText = "End now",
                        cancelText = "Cancel",
                        isDestructive = true,
                        onConfirm = {},
                        onDismiss = {}
                    )
                    else -> ConfirmDialog(
                        title = "Confirm action",
                        message = "Proceed with this change?",
                        confirmText = "Confirm",
                        cancelText = "Cancel",
                        isDestructive = false,
                        onConfirm = {},
                        onDismiss = {}
                    )
                }
            }
        }

        mode = 0
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("resume_trip_button").assertDoesNotExist()
        composeRule.onNodeWithTag("recover_end_trip_button").assertHeightIsAtLeast(48.dp)

        mode = 1
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_confirm_button").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("dialog_cancel_button").assertHeightIsAtLeast(48.dp)

        mode = 2
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_confirm_button").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("dialog_cancel_button").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `LinkCheckScreen masked errors card starts collapsed expands cleanly and has 48dp buttons`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val markerCode = "SYNC_TIMEOUT_TEST"
        MaskedErrorDiagnosticsStore.record(
            context = context,
            errorCode = markerCode,
            operation = "sync",
            pathPattern = "busSummaries/{busKey}",
            timestampMs = fixedNowMs - 60_000L
        )
        val feedback = FeedbackController()

        composeRule.setContent {
            CompactTestWrapper(
                isHindi = true,
                fontScale = 1.3f,
                reduceMotion = true,
                feedbackController = feedback
            ) {
                LinkCheckScreen(
                    session = DriverSessionInfo(
                        uid = "uid_driver_1",
                        displayName = "Driver One",
                        email = "driver@example.com"
                    ),
                    dataState = DriverUiDataState(),
                    selectedBus = null,
                    config = AppConfigState(useFirestoreDataSource = false),
                    onBack = {},
                    timeProvider = fixedClock
                )
            }
        }

        composeRule.onNodeWithTag("link_check_screen")
            .performScrollToNode(hasTestTag("link_check_masked_errors_card"))
        composeRule.waitForIdle()

        composeRule.onNodeWithText(markerCode, substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag("link_check_masked_errors_toggle").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("link_check_copy_errors_button").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("link_check_share_errors_button").assertHeightIsAtLeast(48.dp)

        composeRule.onNodeWithTag("link_check_masked_errors_toggle").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(markerCode, substring = true).assertExists()

        composeRule.onNodeWithTag("link_check_copy_errors_button").performClick()
        composeRule.waitForIdle()
        assertNotNull("Copy should emit a FeedbackHost event", feedback.currentEvent)
    }

    @Test
    fun `OfflineBanner retry action is at least 48dp and clickable at Hindi 1_3x`() {
        var retried = false
        composeRule.setContent {
            CompactTestWrapper(isHindi = true, fontScale = 1.3f) {
                OfflineBanner(
                    isVisible = true,
                    pendingCount = 3,
                    onRetry = { retried = true }
                )
            }
        }

        composeRule.onNodeWithTag("offline_banner_retry_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue("Expected retry callback to fire", retried)
    }

    @Test
    fun `SettingsScreen shows Preferences Help and Diagnostics and Account sections with T8 controls`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        composeRule.setContent {
            CompactTestWrapper(isHindi = false, fontScale = 1.0f) {
                SettingsScreen(
                    session = DriverSessionInfo(
                        uid = "uid_driver_1",
                        displayName = "Driver One",
                        email = "driver@example.com"
                    ),
                    prefs = DriverPrefsState(language = AppLanguage.ENGLISH, themeMode = AppThemeMode.LIGHT),
                    config = AppConfigState(useFirestoreDataSource = false),
                    selectedBus = null,
                    isUnlinking = false,
                    deletionState = AccountDeletionState.Idle,
                    onSetLanguage = {},
                    onSetThemeMode = {},
                    onSetAppLock = {},
                    onNavigateAddBus = {},
                    onSelfUnlinkCurrentBus = {},
                    onOpenLinkCheck = {},
                    onSignOut = {},
                    onStartDeletion = {},
                    onCompleteDeletionReauth = {},
                    onResetDeletionState = {},
                    vibrationFeedbackEnabled = true
                )
            }
        }

        val list = composeRule.onNodeWithTag("settings_screen")
        listOf(
            context.getString(R.string.settings_section_preferences),
            context.getString(R.string.settings_section_help),
            context.getString(R.string.settings_section_account)
        ).forEach { heading ->
            list.performScrollToNode(hasText(heading))
            composeRule.onNodeWithText(heading).assertIsDisplayed()
        }

        listOf(
            "vibration_feedback_switch",
            "crashlytics_switch",
            "flag_secure_switch",
            "battery_optimization_settings_row",
            "report_problem_button",
            "open_link_check_button",
            "sign_out_button",
            "delete_account_button"
        ).forEach { tag ->
            list.performScrollToNode(hasTestTag(tag))
            composeRule.onNodeWithTag(tag).assertExists("Missing Settings control: $tag")
        }
    }

    @Test
    fun `Hindi typography uses at least 1_4x line height across all customized styles`() {
        val hi = transportTypography(isHindi = true)
        listOf(
            hi.displaySmall,
            hi.headlineLarge,
            hi.headlineMedium,
            hi.headlineSmall,
            hi.titleLarge,
            hi.titleMedium,
            hi.titleSmall,
            hi.bodyLarge,
            hi.bodyMedium,
            hi.bodySmall,
            hi.labelLarge,
            hi.labelMedium,
            hi.labelSmall
        ).forEach { style ->
            val ratio = style.lineHeight.value / style.fontSize.value
            assertTrue("Expected Hindi lineHeight >= 1.4x for $style, got $ratio", ratio >= 1.4f)
        }
    }

    @Test
    fun `FeedbackController keeps only one active event at a time without stacking`() {
        val controller = FeedbackController()
        controller.showInfo("first", isCritical = false)
        assertEquals("first", controller.currentEvent?.message)
        controller.showSuccess("second", isCritical = false)
        assertEquals("second", controller.currentEvent?.message)
    }

    @Test
    fun `check-kotlin-imports script reports zero unresolved imports`() {
        val repoRoot = listOf(File("."), File(".."))
            .map { it.canonicalFile }
            .firstOrNull { File(it, "scripts/check-kotlin-imports.mjs").isFile }
            ?: error("Could not locate scripts/check-kotlin-imports.mjs")

        val script = File(repoRoot, "scripts/check-kotlin-imports.mjs")
        val process = ProcessBuilder("node", script.absolutePath)
            .directory(repoRoot)
            .redirectErrorStream(true)
            .start()

        val finished = process.waitFor(30, TimeUnit.SECONDS)
        if (!finished) {
            process.destroyForcibly()
            error("check-kotlin-imports.mjs timed out after 30s")
        }
        val output = process.inputStream.bufferedReader().readText().trim()
        assertEquals("Expected exit 0 from check-kotlin-imports.mjs, output:\n$output", 0, process.exitValue())
        assertTrue(
            "Expected 'files N, imports N, unresolved 0' in output:\n$output",
            Regex("""files \d+, imports \d+, unresolved 0""").containsMatchIn(output)
        )
    }
}
