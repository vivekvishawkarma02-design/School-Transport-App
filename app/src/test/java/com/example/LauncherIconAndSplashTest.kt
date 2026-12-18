package com.example

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.util.TypedValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppLanguage
import com.example.data.AppThemeMode
import com.example.ui.ProvideAppLanguage
import com.example.ui.components.LogoLoadingCard
import com.example.ui.theme.LocalMotionPolicy
import com.example.ui.theme.SchoolTransportTheme
import com.example.ui.theme.TransportMotionPolicy
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.w3c.dom.Element

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LauncherIconAndSplashTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun appDir(): File = listOf(File(".").canonicalFile, File("app").canonicalFile)
        .first { File(it, "src/main").isDirectory }

    private fun resolveColor(context: Context, resId: Int): Int =
        ContextCompat.getColor(context, resId)

    private fun relativeLuminance(argb: Int): Double {
        fun channel(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(Color.red(argb)) +
            0.7152 * channel(Color.green(argb)) +
            0.0722 * channel(Color.blue(argb))
    }

    private fun contrastRatio(colorA: Int, colorB: Int): Double {
        val la = relativeLuminance(colorA)
        val lb = relativeLuminance(colorB)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    @Test
    fun `E1 vector drawables adaptive icons with monochrome layer and v31 splash theme load`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_bus_glyph))
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground))
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_monochrome))
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_background))

        val square = ContextCompat.getDrawable(context, R.mipmap.ic_launcher)
        assertTrue("Expected AdaptiveIconDrawable for ic_launcher", square is AdaptiveIconDrawable)
        val squareAdaptive = square as AdaptiveIconDrawable
        assertNotNull(squareAdaptive.background)
        assertNotNull(squareAdaptive.foreground)
        assertNotNull("Expected monochrome layer on API 33+", squareAdaptive.monochrome)

        val round = ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round)
        assertTrue("Expected AdaptiveIconDrawable for ic_launcher_round", round is AdaptiveIconDrawable)
        val roundAdaptive = round as AdaptiveIconDrawable
        assertNotNull(roundAdaptive.background)
        assertNotNull(roundAdaptive.foreground)
        assertNotNull("Expected monochrome layer on API 33+", roundAdaptive.monochrome)

        val theme = context.resources.newTheme()
        theme.applyStyle(R.style.Theme_SchoolTransport, true)
        val bgValue = TypedValue()
        assertTrue(theme.resolveAttribute(android.R.attr.windowSplashScreenBackground, bgValue, true))
        assertEquals(resolveColor(context, R.color.ic_icon_background), bgValue.data)
        val iconValue = TypedValue()
        assertTrue(theme.resolveAttribute(android.R.attr.windowSplashScreenAnimatedIcon, iconValue, true))
        assertEquals(R.drawable.ic_bus_glyph, iconValue.resourceId)
    }

    /**
     * Parses `android:pathData` strings restricted strictly to absolute `M/L/H/V/C/Z` commands
     * (no arcs or relative commands). By the convex-hull property of cubic Bezier curves, verifying
     * every endpoint and control point lies in `[21, 87]` guarantees all rendered pixels stay inside
     * the 66x66 adaptive-icon safe zone of the 108x108 viewport (no approximation error for arcs).
     */
    @Test
    fun `E2 icon XMLs have no gradients or raster refs and stay strictly inside safe zone`() {
        val drawableDir = File(appDir(), "src/main/res/drawable")
        val iconFiles = listOf(
            "ic_bus_glyph.xml",
            "ic_launcher_foreground.xml",
            "ic_launcher_monochrome.xml",
            "ic_launcher_background.xml"
        )
        val dbf = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val androidNs = "http://schemas.android.com/apk/res/android"
        val tokenRegex = Regex("""[A-Za-z]|[-+]?\d*\.?\d+""")
        val allowedCommands = setOf("M", "L", "H", "V", "C", "Z")
        val arity = mapOf("M" to 2, "L" to 2, "H" to 1, "V" to 1, "C" to 6, "Z" to 0)

        for (name in iconFiles) {
            val file = File(drawableDir, name)
            assertTrue("Missing $name", file.isFile)
            val rawWithoutComments = file.readText().replace(Regex("""<!--[\s\S]*?-->"""), "")
            assertFalse("$name must not contain <gradient", rawWithoutComments.contains("<gradient", ignoreCase = true))
            assertFalse("$name must not use android:fillType", rawWithoutComments.contains("fillType"))
            assertFalse("$name must not reference .jpg", rawWithoutComments.contains(".jpg", ignoreCase = true))
            assertFalse("$name must not reference .png", rawWithoutComments.contains(".png", ignoreCase = true))
            assertFalse("$name must not reference .webp", rawWithoutComments.contains(".webp", ignoreCase = true))
            val parsed = dbf.newDocumentBuilder().parse(file)
            assertEquals(0, parsed.getElementsByTagName("gradient").length)
        }

        for (vectorName in listOf("ic_bus_glyph.xml", "ic_launcher_monochrome.xml")) {
            val doc = dbf.newDocumentBuilder().parse(File(drawableDir, vectorName))
            val root = doc.documentElement
            assertEquals("vector", root.tagName)
            assertEquals("108dp", root.getAttributeNS(androidNs, "width"))
            assertEquals("108dp", root.getAttributeNS(androidNs, "height"))
            assertEquals("108", root.getAttributeNS(androidNs, "viewportWidth"))
            assertEquals("108", root.getAttributeNS(androidNs, "viewportHeight"))

            val paths = root.getElementsByTagName("path")
            assertTrue("$vectorName must define at least one <path>", paths.length > 0)
            for (pIdx in 0 until paths.length) {
                val el = paths.item(pIdx) as Element
                if (vectorName == "ic_launcher_monochrome.xml") {
                    assertEquals("@color/black", el.getAttributeNS(androidNs, "fillColor"))
                }
                val pathData = el.getAttributeNS(androidNs, "pathData")
                val tokens = tokenRegex.findAll(pathData).map { it.value }.toList()
                assertTrue("$vectorName path $pIdx is empty", tokens.isNotEmpty())
                var i = 0
                while (i < tokens.size) {
                    val cmd = tokens[i]
                    assertTrue(
                        "$vectorName path $pIdx uses unsupported command '$cmd'",
                        cmd in allowedCommands
                    )
                    i++
                    val needed = arity.getValue(cmd)
                    assertTrue(
                        "$vectorName path $pIdx truncated arguments for '$cmd'",
                        i + needed <= tokens.size
                    )
                    repeat(needed) {
                        val value = tokens[i].toDouble()
                        assertTrue(
                            "$vectorName path $pIdx coordinate $value outside safe zone [21, 87]",
                            value in 21.0..87.0
                        )
                        i++
                    }
                }
            }
        }

        // Verify monochrome body path has CW outer contour and CCW interior cutouts for nonZero fill.
        val monoDoc = dbf.newDocumentBuilder().parse(File(drawableDir, "ic_launcher_monochrome.xml"))
        val bodyPath = (monoDoc.documentElement.getElementsByTagName("path").item(0) as Element)
            .getAttributeNS(androidNs, "pathData")
        val subpaths = bodyPath.split("Z").map { it.trim() }.filter { it.isNotEmpty() }.map { "$it Z" }
        assertEquals(6, subpaths.size)
        assertTrue("Outer monochrome body must be CW (area > 0)", signedArea(subpaths[0]) > 0.0)
        for (cutIdx in 1 until subpaths.size) {
            assertTrue(
                "Monochrome cutout $cutIdx must be CCW (area < 0)",
                signedArea(subpaths[cutIdx]) < 0.0
            )
        }
    }

    private fun signedArea(subpath: String): Double {
        val tokens = Regex("""[A-Za-z]|[-+]?\d*\.?\d+""").findAll(subpath).map { it.value }.toList()
        val pts = mutableListOf<Pair<Double, Double>>()
        var cx = 0.0
        var cy = 0.0
        var sx = 0.0
        var sy = 0.0
        var i = 0
        while (i < tokens.size) {
            when (val cmd = tokens[i++]) {
                "M" -> {
                    cx = tokens[i++].toDouble()
                    cy = tokens[i++].toDouble()
                    sx = cx
                    sy = cy
                    pts += cx to cy
                }
                "L" -> {
                    cx = tokens[i++].toDouble()
                    cy = tokens[i++].toDouble()
                    pts += cx to cy
                }
                "H" -> {
                    cx = tokens[i++].toDouble()
                    pts += cx to cy
                }
                "V" -> {
                    cy = tokens[i++].toDouble()
                    pts += cx to cy
                }
                "C" -> {
                    val x0 = cx
                    val y0 = cy
                    val x1 = tokens[i++].toDouble()
                    val y1 = tokens[i++].toDouble()
                    val x2 = tokens[i++].toDouble()
                    val y2 = tokens[i++].toDouble()
                    val x3 = tokens[i++].toDouble()
                    val y3 = tokens[i++].toDouble()
                    for (step in 1..8) {
                        val t = step / 8.0
                        val mt = 1.0 - t
                        val x = mt.pow(3) * x0 + 3 * mt.pow(2) * t * x1 + 3 * mt * t.pow(2) * x2 + t.pow(3) * x3
                        val y = mt.pow(3) * y0 + 3 * mt.pow(2) * t * y1 + 3 * mt * t.pow(2) * y2 + t.pow(3) * y3
                        pts += x to y
                    }
                    cx = x3
                    cy = y3
                }
                "Z" -> pts += sx to sy
                else -> error("Unexpected command $cmd")
            }
        }
        var sum = 0.0
        for (idx in 0 until pts.lastIndex) {
            sum += pts[idx].first * pts[idx + 1].second - pts[idx + 1].first * pts[idx].second
        }
        return sum / 2.0
    }

    @Test
    fun `E3 LogoLoadingCard renders vector glyph at 64dp with localized content description`() {
        val label = "आपके रूट लोड हो रहे हैं…"
        composeRule.setContent {
            SchoolTransportTheme(themeMode = AppThemeMode.LIGHT, isHindi = true) {
                CompositionLocalProvider(
                    LocalMotionPolicy provides TransportMotionPolicy(reduceMotion = true)
                ) {
                    ProvideAppLanguage(language = AppLanguage.HINDI) {
                        LogoLoadingCard(message = label)
                    }
                }
            }
        }

        composeRule.onNodeWithTag("logo_loading_card").assertIsDisplayed()
        composeRule.onNodeWithTag("logo_loading_image", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertWidthIsEqualTo(64.dp)
            .assertHeightIsEqualTo(64.dp)
            .assertContentDescriptionEquals(label)
    }

    @Test
    fun `E4 removed JPG icon is absent from app_src_main and manifest icon attributes stay intact`() {
        val mainDir = File(appDir(), "src/main")
        val removedName = "ic_bus_foreground_art_" + "1797093786642"
        val removedFile = File(mainDir, "res/drawable/$removedName.jpg")
        assertFalse("Removed JPG must be deleted", removedFile.exists())

        mainDir.walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }
            .forEach { file ->
                assertFalse(
                    "${file.name} still references removed JPG",
                    file.readText().contains(removedName)
                )
            }

        val manifest = File(mainDir, "AndroidManifest.xml").readText()
        assertTrue(manifest.contains("""android:icon="@mipmap/ic_launcher""""))
        assertTrue(manifest.contains("""android:roundIcon="@mipmap/ic_launcher_round""""))
        assertEquals(8, manifest.lines().count { it.contains("<uses-permission") })

        val sampledHelper = File(mainDir, "java/com/example/ui/design/SampledDrawableImage.kt")
        assertTrue(sampledHelper.isFile)
        assertTrue(sampledHelper.readText().contains("fun rememberSampledDrawablePainter"))
    }

    @Test
    fun `E5 icon colour pairs pass at least 3 to 1 WCAG contrast`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bg = resolveColor(context, R.color.ic_icon_background)
        val body = resolveColor(context, R.color.ic_bus_body)
        val window = resolveColor(context, R.color.ic_bus_window)
        val detail = resolveColor(context, R.color.ic_bus_detail)
        val headlight = resolveColor(context, R.color.ic_bus_headlight)

        val pairs = listOf(
            "body vs background" to contrastRatio(body, bg),
            "detail vs background" to contrastRatio(detail, bg),
            "window vs background" to contrastRatio(window, bg),
            "detail vs body" to contrastRatio(detail, body),
            "window vs body" to contrastRatio(window, body),
            "headlight vs detail" to contrastRatio(headlight, detail)
        )
        for ((label, ratio) in pairs) {
            assertTrue("$label contrast $ratio must be >= 3.0", ratio >= 3.0)
        }
    }
}
