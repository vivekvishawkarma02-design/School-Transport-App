package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.DebugCrashStore
import com.example.ui.DebugCrashDialogHost
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DebugCrashCaptureTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private var savedHandler: Thread.UncaughtExceptionHandler? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        savedHandler = Thread.getDefaultUncaughtExceptionHandler()
        DebugCrashStore.clearCrashReport(context)
    }

    @After
    fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(savedHandler)
        DebugCrashStore.clearCrashReport(context)
    }

    private fun appDir(): File = listOf(File(".").canonicalFile, File("app").canonicalFile)
        .first { File(it, "src/main").isDirectory }

    @Test
    fun `debug crash handler writes non-PII internal file and preserves previous handler`() {
        var previousCalled = false
        var previousThrowable: Throwable? = null
        val sentinel = Thread.UncaughtExceptionHandler { _, t ->
            previousCalled = true
            previousThrowable = t
        }
        Thread.setDefaultUncaughtExceptionHandler(sentinel)
        DebugCrashStore.install(context)

        val installed = Thread.getDefaultUncaughtExceptionHandler()
        assertNotNull(installed)

        val boom = IllegalStateException("Test crash with pii@example.org inside")
        installed?.uncaughtException(Thread.currentThread(), boom)

        assertTrue("Previous handler must still be invoked", previousCalled)
        assertEquals(boom, previousThrowable)

        val saved = DebugCrashStore.readCrashReportOrNull(context)
        assertNotNull("Crash file must be written in internal filesDir", saved)
        val report = saved.orEmpty()
        assertTrue(report.contains("Timestamp (UTC):"))
        assertTrue(report.contains("App version:"))
        assertTrue(report.contains("Android:"))
        assertTrue(report.contains("java.lang.IllegalStateException"))
        assertTrue(report.contains("DebugCrashCaptureTest"))
        assertFalse("Email PII must be scrubbed from crash log", report.contains("pii@example.org"))
    }

    @Test
    fun `next launch shows crash dialog with Share and Delete deletes file`() {
        DebugCrashStore.writeCrashReport(
            context = context,
            threadName = "main",
            throwable = RuntimeException("Simulated startup crash")
        )
        assertNotNull(DebugCrashStore.readCrashReportOrNull(context))

        composeRule.setContent {
            MaterialTheme {
                DebugCrashDialogHost()
            }
        }

        composeRule.onNodeWithTag("debug_crash_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Last time the app crashed").assertIsDisplayed()
        composeRule.onNodeWithTag("debug_crash_trace_text").assertIsDisplayed()
        composeRule.onNodeWithTag("debug_crash_share_button").assertIsDisplayed()
        composeRule.onNodeWithTag("debug_crash_delete_button").assertIsDisplayed()

        composeRule.onNodeWithTag("debug_crash_delete_button").performClick()
        composeRule.waitForIdle()

        assertNull("Delete action must remove crash file", DebugCrashStore.readCrashReportOrNull(context))
        composeRule.onNodeWithTag("debug_crash_dialog").assertDoesNotExist()
    }

    @Test
    fun `hindi debug strings resolve and match english debug keys`() {
        val hiCfg = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("hi"))
        }
        val hiCtx = context.createConfigurationContext(hiCfg)
        assertEquals("पिछली बार ऐप बंद हुआ था", hiCtx.getString(R.string.debug_crash_dialog_title))
        assertEquals("शेयर करें", hiCtx.getString(R.string.debug_crash_share))
        assertEquals("हटाएँ", hiCtx.getString(R.string.debug_crash_delete))

        val dbf = DocumentBuilderFactory.newInstance()
        fun keysOf(file: File): Set<String> {
            val nodes = dbf.newDocumentBuilder().parse(file).getElementsByTagName("string")
            return buildSet {
                for (i in 0 until nodes.length) {
                    val name = nodes.item(i).attributes.getNamedItem("name")?.nodeValue
                    if (!name.isNullOrBlank()) add(name)
                }
            }
        }
        val enFile = File(appDir(), "src/debug/res/values/strings.xml")
        val hiFile = File(appDir(), "src/debug/res/values-hi/strings.xml")
        assertEquals(keysOf(enFile), keysOf(hiFile))
    }

    @Test
    fun `MainActivity installs debug crash handler and renders dialog when crash file exists`() {
        DebugCrashStore.writeCrashReport(
            context = context,
            threadName = "main",
            throwable = IllegalStateException("Saved previous crash")
        )
        androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            composeRule.waitForIdle()
            assertTrue(
                "MainActivity must install DebugCrashHandler in debug builds",
                Thread.getDefaultUncaughtExceptionHandler()?.javaClass?.name?.contains("DebugCrashHandler") == true
            )
            composeRule.onNodeWithTag("debug_crash_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("debug_crash_delete_button").performClick()
            composeRule.waitForIdle()
            assertNull(DebugCrashStore.readCrashReportOrNull(context))
        }
    }

    @Test
    fun `release and main source sets contain no debug crash capture logic`() {
        val root = appDir()
        val mainJava = File(root, "src/main/java")
        val releaseJava = File(root, "src/release/java")
        val disallowedTokens = listOf(
            "DebugCrashStore",
            "DebugCrashDialog",
            "setDefaultUncaughtExceptionHandler",
            "debug_last_crash.txt"
        )
        listOf(mainJava, releaseJava).forEach { dir ->
            dir.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .forEach { file ->
                    val text = file.readText()
                    disallowedTokens.forEach { token ->
                        assertFalse(
                            "${file.path} must not contain debug crash capture token $token",
                            text.contains(token)
                        )
                    }
                }
        }
        val releaseBridge = File(releaseJava, "com/example/data/DebugCrashBridgeProvider.kt").readText()
        assertTrue(releaseBridge.contains("override fun installIfDebug(context: Context) = Unit"))
        assertTrue(releaseBridge.contains("override fun CrashRecoveryHost() = Unit"))
    }
}
