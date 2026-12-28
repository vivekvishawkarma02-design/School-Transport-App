package com.example

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkError
import com.example.ui.theme.DarkErrorContainer
import com.example.ui.theme.DarkOnBackground
import com.example.ui.theme.DarkOnError
import com.example.ui.theme.DarkOnErrorContainer
import com.example.ui.theme.DarkOnPrimary
import com.example.ui.theme.DarkOnPrimaryContainer
import com.example.ui.theme.DarkOnSecondary
import com.example.ui.theme.DarkOnSecondaryContainer
import com.example.ui.theme.DarkOnSurface
import com.example.ui.theme.DarkOnSurfaceVariant
import com.example.ui.theme.DarkOnTertiary
import com.example.ui.theme.DarkOnTertiaryContainer
import com.example.ui.theme.DarkPrimary
import com.example.ui.theme.DarkPrimaryContainer
import com.example.ui.theme.DarkSecondary
import com.example.ui.theme.DarkSecondaryContainer
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceVariant
import com.example.ui.theme.DarkTertiary
import com.example.ui.theme.DarkTertiaryContainer
import com.example.ui.theme.InfoContainerDark
import com.example.ui.theme.InfoContainerLight
import com.example.ui.theme.InfoDark
import com.example.ui.theme.InfoLight
import com.example.ui.theme.LightBackground
import com.example.ui.theme.LightError
import com.example.ui.theme.LightErrorContainer
import com.example.ui.theme.LightOnBackground
import com.example.ui.theme.LightOnError
import com.example.ui.theme.LightOnErrorContainer
import com.example.ui.theme.LightOnPrimary
import com.example.ui.theme.LightOnPrimaryContainer
import com.example.ui.theme.LightOnSecondary
import com.example.ui.theme.LightOnSecondaryContainer
import com.example.ui.theme.LightOnSurface
import com.example.ui.theme.LightOnSurfaceVariant
import com.example.ui.theme.LightOnTertiary
import com.example.ui.theme.LightOnTertiaryContainer
import com.example.ui.theme.LightPrimary
import com.example.ui.theme.LightPrimaryContainer
import com.example.ui.theme.LightSecondary
import com.example.ui.theme.LightSecondaryContainer
import com.example.ui.theme.LightSurface
import com.example.ui.theme.LightSurfaceVariant
import com.example.ui.theme.LightTertiary
import com.example.ui.theme.LightTertiaryContainer
import com.example.ui.theme.OnInfoContainerDark
import com.example.ui.theme.OnInfoContainerLight
import com.example.ui.theme.OnInfoDark
import com.example.ui.theme.OnInfoLight
import com.example.ui.theme.OnSuccessContainerDark
import com.example.ui.theme.OnSuccessContainerLight
import com.example.ui.theme.OnSuccessDark
import com.example.ui.theme.OnSuccessLight
import com.example.ui.theme.OnWarningContainerDark
import com.example.ui.theme.OnWarningContainerLight
import com.example.ui.theme.OnWarningDark
import com.example.ui.theme.OnWarningLight
import com.example.ui.theme.SuccessContainerDark
import com.example.ui.theme.SuccessContainerLight
import com.example.ui.theme.SuccessDark
import com.example.ui.theme.SuccessLight
import com.example.ui.theme.WarningContainerDark
import com.example.ui.theme.WarningContainerLight
import com.example.ui.theme.WarningDark
import com.example.ui.theme.WarningLight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class UiPolishAndAccessibilityTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File(".").canonicalFile, File("app").canonicalFile)
        return candidates.firstOrNull { File(it, "src/main").isDirectory }
            ?: error("Could not locate app/src/main directory from ${File(".").canonicalPath}")
    }

    private fun parseStringResources(xmlFile: File): LinkedHashMap<String, String> {
        val factory = DocumentBuilderFactory.newInstance()
        val doc = factory.newDocumentBuilder().parse(xmlFile)
        val nodes = doc.getElementsByTagName("string")
        val map = LinkedHashMap<String, String>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as? Element ?: continue
            if (el.getAttribute("translatable").equals("false", ignoreCase = true)) continue
            val name = el.getAttribute("name")
            if (name.isNotBlank()) {
                map[name] = el.textContent ?: ""
            }
        }
        return map
    }

    @Test
    fun `source scan enforces zero gradients zero AlertDialog zero Phase files and decorative annotations`() {
        val appDir = resolveAppDir()
        val repoDir = appDir.parentFile ?: appDir
        val mainDir = File(appDir, "src/main")

        val brushHits = mutableListOf<String>()
        val alertDialogHits = mutableListOf<String>()
        val unlabeledNullCdHits = mutableListOf<String>()
        val nullCdRegex = Regex("""contentDescription\s*=\s*null""")

        mainDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val rel = file.relativeTo(repoDir).invariantSeparatorsPath
                file.readLines().forEachIndexed { idx, line ->
                    val lineNo = idx + 1
                    if (line.contains("Brush.")) {
                        brushHits += "$rel:$lineNo: ${line.trim()}"
                    }
                    if (line.contains("AlertDialog(")) {
                        alertDialogHits += "$rel:$lineNo: ${line.trim()}"
                    }
                    if (nullCdRegex.containsMatchIn(line) && !line.contains("decorative", ignoreCase = true)) {
                        unlabeledNullCdHits += "$rel:$lineNo: ${line.trim()}"
                    }
                }
            }

        assertTrue("Expected 0 Brush. references in app/src/main, found:\n${brushHits.joinToString("\n")}", brushHits.isEmpty())
        assertTrue("Expected 0 AlertDialog( calls in app/src/main, found:\n${alertDialogHits.joinToString("\n")}", alertDialogHits.isEmpty())
        assertTrue(
            "Every remaining contentDescription = null must be marked decorative:\n${unlabeledNullCdHits.joinToString("\n")}",
            unlabeledNullCdHits.isEmpty()
        )

        val scanRoots = listOf(File(appDir, "src"), File(repoDir, "docs"), File(repoDir, "scripts"))
            .filter { it.exists() }
        val phaseFiles = scanRoots.flatMap { root ->
            root.walkTopDown()
                .filter { it.isFile && it.name.contains("Phase", ignoreCase = true) }
                .map { it.relativeTo(repoDir).invariantSeparatorsPath }
                .toList()
        }
        assertTrue("Expected 0 *Phase* files, found: $phaseFiles", phaseFiles.isEmpty())
    }

    @Test
    fun `strings xml enforce en-hi parity trip mode wording and zero visible FREE or PAID labels`() {
        val appDir = resolveAppDir()
        val enStrings = parseStringResources(File(appDir, "src/main/res/values/strings.xml"))
        val hiStrings = parseStringResources(File(appDir, "src/main/res/values-hi/strings.xml"))

        assertTrue("English strings.xml should not be empty", enStrings.isNotEmpty())

        val missingInHi = enStrings.keys - hiStrings.keys
        val extraInHi = hiStrings.keys - enStrings.keys
        assertTrue("Missing keys in values-hi/strings.xml: $missingInHi", missingInHi.isEmpty())
        assertTrue("Extra keys in values-hi/strings.xml: $extraInHi", extraInHi.isEmpty())

        // Exact trip-mode wording for plan_badge_* chips
        assertEquals("Live GPS", enStrings["plan_badge_gps"])
        assertEquals("Manual trip", enStrings["plan_badge_manual"])
        assertEquals(
            "Over the vehicle limit — some buses run in manual mode",
            enStrings["plan_badge_over_limit"]
        )
        assertEquals("Live GPS period ended", enStrings["plan_badge_expired"])

        assertEquals("लाइव GPS", hiStrings["plan_badge_gps"])
        assertEquals("मैनुअल ट्रिप", hiStrings["plan_badge_manual"])
        assertEquals(
            "बसों की सीमा पार — कुछ बसें मैनुअल मोड में हैं",
            hiStrings["plan_badge_over_limit"]
        )
        assertEquals("लाइव GPS की अवधि समाप्त", hiStrings["plan_badge_expired"])

        val forbidden = Regex("""\b(FREE|PAID)\b|मुफ़्त|मुफ्त|प्लान खरीद""")
        val forbiddenHits = mutableListOf<String>()
        enStrings.forEach { (k, v) ->
            if (forbidden.containsMatchIn(v)) forbiddenHits += "en/$k=$v"
        }
        hiStrings.forEach { (k, v) ->
            if (forbidden.containsMatchIn(v)) forbiddenHits += "hi/$k=$v"
        }
        assertTrue(
            "Found forbidden FREE/PAID/upgrade labels in strings.xml:\n${forbiddenHits.joinToString("\n")}",
            forbiddenHits.isEmpty()
        )
    }

    @Test
    fun `status chip tones and core tonal container color pairs meet WCAG AA 4_5 to 1 contrast`() {
        val pairs = listOf(
            // StatusChip 5 tones — Light
            "Light StatusChip SUCCESS" to (OnSuccessContainerLight to SuccessContainerLight),
            "Light StatusChip WARNING" to (OnWarningContainerLight to WarningContainerLight),
            "Light StatusChip ERROR" to (LightOnErrorContainer to LightErrorContainer),
            "Light StatusChip INFO" to (OnInfoContainerLight to InfoContainerLight),
            "Light StatusChip NEUTRAL" to (LightOnSurfaceVariant to LightSurfaceVariant),
            // StatusChip 5 tones — Dark
            "Dark StatusChip SUCCESS" to (OnSuccessContainerDark to SuccessContainerDark),
            "Dark StatusChip WARNING" to (OnWarningContainerDark to WarningContainerDark),
            "Dark StatusChip ERROR" to (DarkOnErrorContainer to DarkErrorContainer),
            "Dark StatusChip INFO" to (OnInfoContainerDark to InfoContainerDark),
            "Dark StatusChip NEUTRAL" to (DarkOnSurfaceVariant to DarkSurfaceVariant),
            // Solid semantic colors — Light & Dark
            "Light Success" to (OnSuccessLight to SuccessLight),
            "Light Warning" to (OnWarningLight to WarningLight),
            "Light Info" to (OnInfoLight to InfoLight),
            "Light Error" to (LightOnError to LightError),
            "Dark Success" to (OnSuccessDark to SuccessDark),
            "Dark Warning" to (OnWarningDark to WarningDark),
            "Dark Info" to (OnInfoDark to InfoDark),
            "Dark Error" to (DarkOnError to DarkError),
            // Core Material surfaces & tonal containers — Light
            "Light Primary" to (LightOnPrimary to LightPrimary),
            "Light PrimaryContainer" to (LightOnPrimaryContainer to LightPrimaryContainer),
            "Light Secondary" to (LightOnSecondary to LightSecondary),
            "Light SecondaryContainer" to (LightOnSecondaryContainer to LightSecondaryContainer),
            "Light Tertiary" to (LightOnTertiary to LightTertiary),
            "Light TertiaryContainer" to (LightOnTertiaryContainer to LightTertiaryContainer),
            "Light Background" to (LightOnBackground to LightBackground),
            "Light Surface" to (LightOnSurface to LightSurface),
            "Light Surface/OnSurfaceVariant" to (LightOnSurfaceVariant to LightSurface),
            // Core Material surfaces & tonal containers — Dark
            "Dark Primary" to (DarkOnPrimary to DarkPrimary),
            "Dark PrimaryContainer" to (DarkOnPrimaryContainer to DarkPrimaryContainer),
            "Dark Secondary" to (DarkOnSecondary to DarkSecondary),
            "Dark SecondaryContainer" to (DarkOnSecondaryContainer to DarkSecondaryContainer),
            "Dark Tertiary" to (DarkOnTertiary to DarkTertiary),
            "Dark TertiaryContainer" to (DarkOnTertiaryContainer to DarkTertiaryContainer),
            "Dark Background" to (DarkOnBackground to DarkBackground),
            "Dark Surface" to (DarkOnSurface to DarkSurface),
            "Dark Surface/OnSurfaceVariant" to (DarkOnSurfaceVariant to DarkSurface)
        )

        val failures = mutableListOf<String>()
        pairs.forEach { (label, pair) ->
            val (fg, bg) = pair
            val ratio = contrastRatio(fg, bg)
            if (ratio < 4.5) {
                failures += "$label: ${"%.2f".format(ratio)}:1 (< 4.5:1)"
            }
        }
        assertTrue("WCAG AA contrast failures:\n${failures.joinToString("\n")}", failures.isEmpty())
    }

    @Test
    fun `top bars feedback banners and dialogs union system bars with displayCutout`() {
        val appDir = resolveAppDir()
        val requiredFiles = listOf(
            "src/main/java/com/example/ui/design/AppBarsAndScaffolds.kt",
            "src/main/java/com/example/ui/design/FeedbackHost.kt",
            "src/main/java/com/example/ui/design/DialogsAndSheets.kt",
            "src/main/java/com/example/ui/components/TransportComponents.kt"
        )
        requiredFiles.forEach { rel ->
            val text = File(appDir, rel).readText()
            assertTrue("$rel must union displayCutout for notch/battery clearance", text.contains("displayCutout"))
        }
    }

    private fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        fun linearize(channel: Float): Double {
            val c = channel.toDouble().coerceIn(0.0, 1.0)
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linearize(color.red) +
            0.7152 * linearize(color.green) +
            0.0722 * linearize(color.blue)
    }
}
