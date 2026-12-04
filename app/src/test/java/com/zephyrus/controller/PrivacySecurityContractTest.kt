package com.zephyrus.controller

import com.zephyrus.controller.command.CommandRouter
import com.zephyrus.controller.data.FeedbackMode
import com.zephyrus.controller.data.GestureMode
import com.zephyrus.controller.data.ZephyrusSettings
import com.zephyrus.controller.nativecore.LifecycleState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Verifies offline-first privacy invariants, AndroidManifest security hardening,
 * fail-closed authorization policy, and default settings constraints.
 */
class PrivacySecurityContractTest {

    private fun resolveManifest(): File {
        val candidates = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate AndroidManifest.xml from ${File(".").absolutePath}")
    }

    @Test
    fun manifestEnforcesOfflineNoBackupAndProtectedServices() {
        val xml = resolveManifest().readText()
        assertFalse("Manifest must not request INTERNET", xml.contains("android.permission.INTERNET"))
        assertFalse("Manifest must not request ACCESS_NETWORK_STATE", xml.contains("ACCESS_NETWORK_STATE"))
        assertTrue("Manifest must disable cloud/auto backup", xml.contains("android:allowBackup=\"false\""))
        assertTrue("Manifest must disable cleartext traffic", xml.contains("android:usesCleartextTraffic=\"false\""))
        assertTrue("Manifest must scope visibility to Clash Royale", xml.contains("com.supercell.clashroyale"))
    }

    @Test
    fun commandRouterMaintainsHardPublisherAuthorizationBoundary() {
        assertFalse(
            "Publisher authorization must default to false until officially authorized",
            CommandRouter.hasVerifiedPublisherAuthorization
        )
        assertTrue(CommandRouter.LIVE_ACTION_BLOCK_REASON.contains("Practice", ignoreCase = true))
        val routerSrc = checkNotNull(resolveManifest().parentFile)
            .resolve("java/com/zephyrus/controller/command/CommandRouter.kt").readText()
        assertTrue("Emergency stop must clear handler callbacks", routerSrc.contains("handler.removeCallbacksAndMessages(null)"))
    }

    @Test
    fun defaultSettingsAndLifecycleEnumsAreComplete() {
        val defaults = ZephyrusSettings()
        assertEquals(FeedbackMode.NORMAL, defaults.feedbackMode)
        assertEquals(GestureMode.TAP_TAP, defaults.gestureMode)
        assertTrue(defaults.overlayCompactDefault)
        assertFalse(defaults.developerDiagnosticsEnabled)
        assertEquals(9, LifecycleState.entries.size)
    }

    @Test
    fun accessibilityConfigAndServicesFollowLeastPrivilege() {
        val manifestFile = resolveManifest()
        val xml = manifestFile.readText()
        assertTrue(xml.contains("android:name=\".speech.SpeechService\"") && xml.contains("android:exported=\"false\""))
        assertTrue(xml.contains("android:name=\".capture.ScreenCaptureService\"") && xml.contains("android:exported=\"false\""))

        val a11yXml = checkNotNull(manifestFile.parentFile)
            .resolve("res/xml/accessibility_service_config.xml").readText()
        assertTrue(a11yXml.contains("android:canPerformGestures=\"true\""))
        assertTrue(a11yXml.contains("typeWindowStateChanged"))
    }
}
