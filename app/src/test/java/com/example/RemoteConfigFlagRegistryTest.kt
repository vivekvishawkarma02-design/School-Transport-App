package com.example

import com.example.data.AppConfigState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RemoteConfigFlagRegistryTest {

    private fun resolveRepoFile(relativePath: String): File {
        val candidates = listOf(
            File(relativePath),
            File("..", relativePath)
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate $relativePath from working dir ${File(".").absolutePath}")
    }

    @Test
    fun `sensitive rollout flags default to false and join defaults stay safe`() {
        val state = AppConfigState()
        assertFalse("plan_gating_enabled must default to false", state.planGatingEnabled)
        assertTrue("bus_contract_v11_enabled defaults to true (matching deployed rules)", state.busContractV11Enabled)
        assertFalse("write_expire_at_timestamp must default to false", state.writeExpireAtTimestamp)
        assertFalse("app_check_enabled must default to false", state.appCheckEnabled)

        assertFalse(AppConfigState.DEFAULT_PLAN_GATING_ENABLED)
        assertTrue(AppConfigState.DEFAULT_BUS_CONTRACT_V11_ENABLED)
        assertFalse(AppConfigState.DEFAULT_WRITE_EXPIRE_AT_TIMESTAMP)
        assertEquals("OTHER", state.effectiveJoinRequestedRole)
        assertEquals("single", state.effectiveJoinRoleMode)
    }

    @Test
    fun `all Remote Config keys in AppConfigManager match REMOTE_CONFIG_FLAGS_TRANSPORT doc`() {
        val appConfigFile = resolveRepoFile("app/src/main/java/com/example/data/AppConfigManager.kt")
        val docFile = resolveRepoFile("docs/REMOTE_CONFIG_FLAGS_TRANSPORT.md")

        val appConfigText = appConfigFile.readText()
        val docText = docFile.readText()

        val keyConstRegex = Regex("""const\s+val\s+(KEY_[A-Z0-9_]+)\s*=\s*"([a-z0-9_]+)"""")
        val codeConstToKey = keyConstRegex.findAll(appConfigText)
            .associate { it.groupValues[1] to it.groupValues[2] }
        assertTrue("Expected KEY_* Remote Config constants in AppConfigManager.kt", codeConstToKey.isNotEmpty())

        val setDefaultsRegex = Regex("""(KEY_[A-Z0-9_]+)\s+to\s+""")
        val defaultConstNames = setDefaultsRegex.findAll(appConfigText)
            .map { it.groupValues[1] }
            .toSet()
        val missingFromDefaults = codeConstToKey.keys - defaultConstNames
        assertEquals(
            "Every KEY_* constant must appear in setDefaultsAsync(defaults)",
            emptySet<String>(),
            missingFromDefaults
        )

        val codeKeys = codeConstToKey.values.toSet()
        val docTableRowRegex = Regex("""^\|\s*`([a-z0-9_]+)`\s*\|""", RegexOption.MULTILINE)
        val docKeys = docTableRowRegex.findAll(docText)
            .map { it.groupValues[1] }
            .toSet()

        val undocumentedInDoc = codeKeys - docKeys
        val extraInDoc = docKeys - codeKeys
        assertEquals(
            "Remote Config keys in AppConfigManager.kt missing from docs/REMOTE_CONFIG_FLAGS_TRANSPORT.md",
            emptySet<String>(),
            undocumentedInDoc
        )
        assertEquals(
            "Docs table contains keys not defined in AppConfigManager.kt",
            emptySet<String>(),
            extraInDoc
        )
        assertEquals(21, codeKeys.size)
    }

    @Test
    fun `remote config registry doc does not hardcode real email or policy url`() {
        val docText = resolveRepoFile("docs/REMOTE_CONFIG_FLAGS_TRANSPORT.md").readText()
        assertFalse(docText.contains("https://"))
        assertFalse(docText.contains("http://"))
        assertFalse(docText.contains("@gmail.com"))
    }
}
