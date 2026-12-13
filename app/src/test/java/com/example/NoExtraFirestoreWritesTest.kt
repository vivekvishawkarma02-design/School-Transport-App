package com.example

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NoExtraFirestoreWritesTest {

    private val forbiddenCallRegex =
        Regex("""\.(set|update|delete|add|batch|runTransaction)\s*\(""")

    private fun locateMainJavaRoot(): File {
        val candidates = listOf(
            File("src/main/java"),
            File("app/src/main/java")
        )
        return candidates.firstOrNull { it.exists() && it.isDirectory }
            ?: error("Could not locate src/main/java directory from ${File(".").absolutePath}")
    }

    @Test
    fun `only whitelisted T1-T3 repositories contain Firestore write operations`() {
        val mainRoot = locateMainJavaRoot()
        val ktFiles = mainRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .toList()
        assertTrue("Expected Kotlin source files in $mainRoot", ktFiles.isNotEmpty())

        val violations = mutableListOf<String>()
        for (file in ktFiles) {
            val normalizedPath = file.invariantSeparatorsPath
            val isAllowedWriter = normalizedPath.endsWith("/data/DriverLinkRepository.kt") ||
                normalizedPath.endsWith("/data/BusLiveRepository.kt") ||
                normalizedPath.endsWith("/data/ChildBusStatusRepository.kt") ||
                normalizedPath.endsWith("/data/BusTripRepository.kt") ||
                normalizedPath.endsWith("/data/OrgJoinRepository.kt")
            if (isAllowedWriter) continue

            file.readLines().forEachIndexed { idx, line ->
                val trimmed = line.trim()
                if (trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEachIndexed
                if (forbiddenCallRegex.containsMatchIn(line)) {
                    val isFirebaseAuthUserDelete =
                        normalizedPath.endsWith("/data/AccountDeletionStateMachine.kt") &&
                            trimmed == "user.delete().await()"
                    if (!isFirebaseAuthUserDelete) {
                        violations += "$normalizedPath:${idx + 1}: $trimmed"
                    }
                }
            }
        }

        assertTrue(
            "Found disallowed write/mutation calls outside DriverLinkRepository.kt, BusLiveRepository.kt, ChildBusStatusRepository.kt, BusTripRepository.kt, or OrgJoinRepository.kt:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }
}
