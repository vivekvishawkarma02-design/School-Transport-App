package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class ManifestPermissionAllowListTest {

    // Deliberately updated for T7 (per-vehicle plan-gated ads): AD_ID is declared for Google Mobile Ads.
    private val allowedPermissions = setOf(
        "android.permission.INTERNET",
        "android.permission.ACCESS_NETWORK_STATE",
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.ACCESS_COARSE_LOCATION",
        "android.permission.FOREGROUND_SERVICE",
        "android.permission.FOREGROUND_SERVICE_LOCATION",
        "android.permission.POST_NOTIFICATIONS",
        "android.permission.USE_BIOMETRIC",
        "com.google.android.gms.permission.AD_ID"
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
    fun `manifest declares only allowlisted permissions foreground location service and hardened flags`() {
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

        assertFalse(
            "ACCESS_BACKGROUND_LOCATION must NEVER be declared in School Transport",
            "android.permission.ACCESS_BACKGROUND_LOCATION" in activePermissions
        )
        assertTrue("INTERNET must be declared", "android.permission.INTERNET" in activePermissions)
        assertTrue(
            "ACCESS_NETWORK_STATE must be declared",
            "android.permission.ACCESS_NETWORK_STATE" in activePermissions
        )
        assertTrue(
            "ACCESS_FINE_LOCATION must be declared",
            "android.permission.ACCESS_FINE_LOCATION" in activePermissions
        )
        assertTrue(
            "FOREGROUND_SERVICE_LOCATION must be declared",
            "android.permission.FOREGROUND_SERVICE_LOCATION" in activePermissions
        )
        assertTrue(
            "POST_NOTIFICATIONS must be declared",
            "android.permission.POST_NOTIFICATIONS" in activePermissions
        )
        assertTrue(
            "AD_ID must be declared for Google Mobile Ads (T7)",
            "com.google.android.gms.permission.AD_ID" in activePermissions
        )

        val appNodes = doc.getElementsByTagName("application")
        assertEquals(1, appNodes.length)
        val appAttrs = appNodes.item(0).attributes
        val allowBackup = appAttrs.getNamedItemNS("http://schemas.android.com/apk/res/android", "allowBackup")?.nodeValue
        val usesCleartext = appAttrs.getNamedItemNS("http://schemas.android.com/apk/res/android", "usesCleartextTraffic")?.nodeValue
        assertEquals("false", allowBackup)
        assertEquals("false", usesCleartext)

        val serviceNodes = doc.getElementsByTagName("service")
        var foundLocationService = false
        for (i in 0 until serviceNodes.length) {
            val attrs = serviceNodes.item(i).attributes
            val svcName = attrs.getNamedItemNS("http://schemas.android.com/apk/res/android", "name")?.nodeValue
                ?: attrs.getNamedItem("android:name")?.nodeValue
                ?: ""
            if (svcName.endsWith("BusTripForegroundService")) {
                val exported = attrs.getNamedItemNS("http://schemas.android.com/apk/res/android", "exported")?.nodeValue
                val fgsType = attrs.getNamedItemNS("http://schemas.android.com/apk/res/android", "foregroundServiceType")?.nodeValue
                assertEquals("false", exported)
                assertEquals("location", fgsType)
                foundLocationService = true
            }
        }
        assertTrue("BusTripForegroundService must be declared with foregroundServiceType=location", foundLocationService)
    }
}
