package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class ManifestPermissionAllowListTest {

    private val allowedPermissions = setOf(
        "android.permission.INTERNET",
        "android.permission.ACCESS_NETWORK_STATE",
        "android.permission.USE_BIOMETRIC"
    )

    private fun locateManifest(): File {
        val candidates = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        )
        return candidates.firstOrNull { it.exists() && it.isFile }
            ?: error("Could not locate AndroidManifest.xml from ${File(".").absolutePath}")
    }

    @Test
    fun `manifest declares only allowlisted permissions and hardened security flags`() {
        val manifestFile = locateManifest()
        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder().parse(manifestFile)

        val permissionNodes = doc.getElementsByTagName("uses-permission")
        val activePermissions = mutableSetOf<String>()

        for (i in 0 until permissionNodes.length) {
            val el = permissionNodes.item(i)
            val attrs = el.attributes
            val name = attrs.getNamedItemNS("http://schemas.android.com/apk/res/android", "name")?.nodeValue
                ?: attrs.getNamedItem("android:name")?.nodeValue
                ?: ""
            val toolsNode = attrs.getNamedItemNS("http://schemas.android.com/tools", "node")?.nodeValue
                ?: attrs.getNamedItem("tools:node")?.nodeValue
            if (toolsNode == "remove") continue

            activePermissions += name
            assertTrue(
                "Disallowed permission in AndroidManifest.xml: $name",
                name in allowedPermissions
            )
        }

        assertTrue("INTERNET must be declared", "android.permission.INTERNET" in activePermissions)
        assertTrue(
            "ACCESS_NETWORK_STATE must be declared",
            "android.permission.ACCESS_NETWORK_STATE" in activePermissions
        )

        val appNodes = doc.getElementsByTagName("application")
        assertEquals(1, appNodes.length)
        val appAttrs = appNodes.item(0).attributes
        val allowBackup = appAttrs.getNamedItemNS("http://schemas.android.com/apk/res/android", "allowBackup")?.nodeValue
        val usesCleartext = appAttrs.getNamedItemNS("http://schemas.android.com/apk/res/android", "usesCleartextTraffic")?.nodeValue
        assertEquals("false", allowBackup)
        assertEquals("false", usesCleartext)
    }
}
