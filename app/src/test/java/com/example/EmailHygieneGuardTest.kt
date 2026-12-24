package com.example

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * T17 Guard Test:
 * Ensures no personal email address (e.g. Gmail/personal domains or unapproved literals)
 * exists anywhere in docs/, app/src/, .github/, or README*.
 */
class EmailHygieneGuardTest {

    private val emailRegex = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val mailtoRegex = Regex("mailto:\\s*[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+", RegexOption.IGNORE_CASE)

    /**
     * Explicit, minimal allowlist of synthetic placeholder emails used in tests or demo mode.
     */
    private fun isAllowedSyntheticEmail(email: String): Boolean {
        val lower = email.lowercase()
        if (lower.endsWith("@example.com") || lower.endsWith("@example.org")) return true
        // Demo guest account placeholder in TransportViewModel.kt (local in-memory session only)
        if (lower == "demo@schooltransport.app") return true
        return false
    }

    private fun resolveProjectRoot(): File {
        val cwd = File(".").canonicalFile
        return when {
            File(cwd, "docs").isDirectory && File(cwd, "app/src").isDirectory -> cwd
            cwd.parentFile != null && File(cwd.parentFile, "docs").isDirectory -> cwd.parentFile
            else -> cwd
        }
    }

    @Test
    fun `repository contains zero personal emails or unapproved email literals`() {
        val root = resolveProjectRoot()
        val scanRoots = buildList {
            add(File(root, "docs"))
            add(File(root, "app/src"))
            add(File(root, ".github"))
            root.listFiles { f -> f.isFile && f.name.startsWith("README", ignoreCase = true) }?.forEach { add(it) }
        }

        val violations = mutableListOf<String>()

        fun scanFile(file: File) {
            if (!file.isFile) return
            val ext = file.extension.lowercase()
            if (ext in setOf("png", "webp", "jpg", "jpeg", "jar", "keystore", "jks", "ttf", "otf")) return
            if (file.name == "EmailHygieneGuardTest.kt") return
            if (file.name == "EmailHygieneGuardTest.kt") return

            val lines = file.readLines()
            lines.forEachIndexed { idx, line ->
                val relPath = file.relativeTo(root).path
                emailRegex.findAll(line).forEach { m ->
                    val found = m.value
                    if (!isAllowedSyntheticEmail(found)) {
                        violations += "$relPath:${idx + 1} -> unapproved email domain/literal"
                    }
                }
                if (mailtoRegex.containsMatchIn(line) &&
                    emailRegex.findAll(line).none { isAllowedSyntheticEmail(it.value) }
                ) {
                    violations += "$relPath:${idx + 1} -> unapproved mailto link"
                }
                if (line.contains("GMAILCOM", ignoreCase = true)) {
                    violations += "$relPath:${idx + 1} -> stripped gmail handle literal"
                }
            }
        }

        scanRoots.forEach { entry ->
            if (entry.isFile) {
                scanFile(entry)
            } else if (entry.isDirectory) {
                entry.walkTopDown()
                    .filter { it.isFile }
                    .forEach { scanFile(it) }
            }
        }

        assertTrue(
            "Found unexpected email literals in repository:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }
}
