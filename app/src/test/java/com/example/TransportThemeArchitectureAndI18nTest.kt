package com.example

import androidx.compose.ui.graphics.Color
import com.example.ui.design.TransportUiPattern
import com.example.ui.i18n.TransportLangCatalogRegistry
import com.example.ui.i18n.transportUiStr
import com.example.ui.theme.resolvedTransportArchPalette
import com.example.ui.theme.transportArchSpecFor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class TransportThemeArchitectureAndI18nTest {

    private val all13Langs = listOf("en", "hi", "mr", "gu", "bn", "ta", "te", "kn", "ml", "pa", "or", "as", "ur")

    @After
    fun resetLang() {
        TransportLangCatalogRegistry.setActiveCode("en")
    }

    private fun resolveAppDir(): File {
        return listOf(File("."), File("app")).firstOrNull {
            File(it, "src/main/res/values/strings.xml").exists()
        } ?: error("Could not locate app dir from ${File(".").absolutePath}")
    }

    private fun luminance(c: Color): Double {
        fun lin(v: Float): Double {
            val d = v.toDouble().coerceIn(0.0, 1.0)
            return if (d <= 0.04045) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * lin(c.red) + 0.7152 * lin(c.green) + 0.0722 * lin(c.blue)
    }

    private fun contrast(fg: Color, bg: Color): Double {
        val l1 = luminance(fg)
        val l2 = luminance(bg)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    private fun parseTranslatableKeys(xml: File): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml)
        val nodes = doc.getElementsByTagName("string")
        val out = linkedMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as? Element ?: continue
            if (el.getAttribute("translatable").equals("false", ignoreCase = true)) continue
            val name = el.getAttribute("name")
            if (name.isNotBlank()) out[name] = el.textContent ?: ""
        }
        return out
    }

    @Test
    fun allTenTransportArchitectures_areDistinct_independentLightDark_andMeetWcagAA() {
        val specs = TransportUiPattern.entries.map { transportArchSpecFor(it) }
        assertEquals(10, specs.size)
        assertEquals("All 10 nav chromes must be distinct", 10, specs.map { it.navChrome }.toSet().size)
        assertEquals("All 10 card chromes must be distinct", 10, specs.map { it.cardChrome }.toSet().size)

        val failures = mutableListOf<String>()
        specs.forEach { spec ->
            assertNotEquals(
                "Light and Dark surface must differ for ${spec.pattern}",
                spec.light.surface,
                spec.dark.surface
            )
            listOf(false, true).forEach { dark ->
                val p = resolvedTransportArchPalette(spec, dark)
                val mode = if (dark) "DARK" else "LIGHT"
                val pairs = listOf(
                    "onPrimary/primary" to (p.onPrimary to p.primary),
                    "onPrimaryContainer/primaryContainer" to (p.onPrimaryContainer to p.primaryContainer),
                    "onSecondary/secondary" to (p.onSecondary to p.secondary),
                    "textPrimary/background" to (p.textPrimary to p.background),
                    "textPrimary/surface" to (p.textPrimary to p.surface),
                    "textSecondary/surface" to (p.textSecondary to p.surface)
                )
                pairs.forEach { (label, pair) ->
                    val ratio = contrast(pair.first, pair.second)
                    if (ratio < 4.5) {
                        failures += "${spec.pattern} [$mode] $label = ${"%.2f".format(ratio)}:1"
                    }
                }
            }
        }
        assertTrue("Transport WCAG AA failures:\n${failures.joinToString("\n")}", failures.isEmpty())
    }

    @Test
    fun allThirteenLocaleXmls_haveExactKeyAndPlaceholderParity() {
        val appDir = resolveAppDir()
        val baseKeys = parseTranslatableKeys(File(appDir, "src/main/res/values/strings.xml"))
        val phRegex = Regex("%[0-9]+\\$[sd]|%\\.[0-9]+f")
        assertTrue(baseKeys.size >= 525)

        all13Langs.forEach { lc ->
            val file = File(appDir, "src/main/res/values-$lc/strings.xml")
            assertTrue("Missing $file", file.exists())
            val localized = parseTranslatableKeys(file)
            assertEquals("Key parity mismatch for values-$lc", baseKeys.keys, localized.keys)
            baseKeys.forEach { (k, baseVal) ->
                val locVal = localized[k].orEmpty()
                assertEquals(
                    "Placeholder mismatch in values-$lc/$k",
                    phRegex.findAll(baseVal).map { it.value }.sorted().toList(),
                    phRegex.findAll(locVal).map { it.value }.sorted().toList()
                )
            }
        }
    }

    @Test
    fun runtimeTransportCatalog_resolvesAllRegionalLanguages() {
        TransportLangCatalogRegistry.setActiveCode("en")
        assertEquals("Close", transportUiStr(false, "बंद करें", "Close"))
        assertEquals("बंद करें", transportUiStr(true, "बंद करें", "Close"))

        TransportLangCatalogRegistry.setActiveCode("hi")
        assertEquals("बंद करें", transportUiStr(false, "बंद करें", "Close"))

        listOf("mr", "ta", "ur", "as", "gu", "bn", "te", "kn", "ml", "pa", "or").forEach { lc ->
            TransportLangCatalogRegistry.setActiveCode(lc)
            val translated = transportUiStr(false, "बंद करें", "Close")
            assertTrue("Expected non-blank translation for $lc", translated.isNotBlank())
            assertNotEquals("Expected localized text for $lc", "Close", translated)
        }
        assertEquals(5, TransportUiPattern.flagshipPatterns.size)
        all13Langs.forEach { lc ->
            val reply = com.example.ui.components.TransportSupportChatbotEngine.reply("gps", lc, isHindi = lc == "hi")
            assertTrue("Expected Transport chatbot reply for $lc", reply.isNotBlank())
            if (lc != "en") {
                val enReply = com.example.ui.components.TransportSupportChatbotEngine.reply("gps", "en", isHindi = false)
                assertNotEquals("Expected localized Transport chatbot reply for $lc", enReply, reply)
            }
        }
    }
}
