package com.example

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityStartupReproTest {

    @Before
    fun setUp() {
        resetFirebaseApps()
        ShadowLooper.idleMainLooper()
    }

    @After
    fun tearDown() {
        runCatching { ShadowLooper.idleMainLooper() }
        resetFirebaseApps()
    }

    private fun resetFirebaseApps() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        runCatching {
            FirebaseApp.getApps(ctx).toList().forEach { app ->
                runCatching { app.delete() }
            }
        }
        runCatching { FirebaseApp.clearInstancesForTest() }
    }

    private fun launchAndPumpMainActivity(label: String) {
        val uncaught = CopyOnWriteArrayList<Throwable>()
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            uncaught.add(throwable)
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.moveToState(Lifecycle.State.RESUMED)
                ShadowLooper.idleMainLooper()
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(
                    java.time.Duration.ofMillis(500)
                )
            }
            ShadowLooper.idleMainLooper()
        } catch (t: Throwable) {
            val out = ByteArrayOutputStream()
            t.printStackTrace(PrintStream(out))
            fail("[$label] Crashed on MainActivity launch: ${t::class.java.name}: ${t.message}\n$out")
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(prevHandler)
        }
        if (uncaught.isNotEmpty()) {
            val first = uncaught.first()
            val out = ByteArrayOutputStream()
            first.printStackTrace(PrintStream(out))
            fail("[$label] Uncaught exception during MainActivity launch: ${first::class.java.name}: ${first.message}\n$out")
        }
    }

    @Test
    fun `Part1A launch MainActivity on API 36 without FirebaseApp`() {
        resetFirebaseApps()
        launchAndPumpMainActivity("NoFirebaseApp")
    }

    @Test
    fun `Part1B launch MainActivity on API 36 with fake FirebaseOptions`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        resetFirebaseApps()
        val options = FirebaseOptions.Builder()
            .setProjectId("fake-test-project")
            .setApplicationId("1:123456789012:android:abcdef1234567890")
            .setApiKey("AIzaSyFakeTestKeyForRobolectric000000000")
            .build()
        FirebaseApp.initializeApp(ctx, options)
        launchAndPumpMainActivity("FakeFirebaseOptions")
    }
}

