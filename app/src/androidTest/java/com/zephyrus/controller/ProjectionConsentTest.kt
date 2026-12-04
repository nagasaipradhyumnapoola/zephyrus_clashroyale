package com.zephyrus.controller

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.zephyrus.controller.capture.ScreenCaptureService
import com.zephyrus.controller.lifecycle.SentinelController
import com.zephyrus.controller.nativecore.ZephyrusNative
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Exercises Android's real consent UI and service; never creates an eligible game session. */
class ProjectionConsentTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun decliningConsentLeavesCaptureAndMicrophoneOff() {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        compose.runOnUiThread { SentinelController.emergencyStop() }
        compose.waitUntil(5000) { ScreenCaptureService.instance == null }
        compose.runOnUiThread { compose.activity.startScreenCapture() }
        var cancel: AccessibilityNodeInfo? = null
        val deadline = SystemClock.elapsedRealtime() + 10_000
        while (cancel == null && SystemClock.elapsedRealtime() < deadline) {
            cancel = automation.rootInActiveWindow?.findAccessibilityNodeInfosByViewId("android:id/button2")
                ?.firstOrNull { it.isEnabled && it.isClickable }
            if (cancel == null) SystemClock.sleep(100)
        }
        assertNotNull("Real Android consent must offer Cancel", cancel)
        assertTrue(cancel!!.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        compose.waitForIdle()
        assertNull(ScreenCaptureService.instance)
        assertFalse(SentinelController.readPermissions(compose.activity).projectionConsent)
        assertFalse(ZephyrusNative.isAudioAllowed())
        assertNull(ScreenCaptureService.copyLatestFrame(IntArray(0)))
    }

    @Test fun consentStaysIdleUntilExplicitStopAndNeverExposesHomePixels() {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        compose.runOnUiThread { SentinelController.emergencyStop() }
        compose.waitUntil(5000) { ScreenCaptureService.instance == null }
        compose.runOnUiThread { compose.activity.startScreenCapture() }
        try {
            var start: AccessibilityNodeInfo? = null
            val deadline = SystemClock.elapsedRealtime() + 10_000
            while (start == null && SystemClock.elapsedRealtime() < deadline) {
                val root = automation.rootInActiveWindow
                start = root?.findAccessibilityNodeInfosByViewId("android:id/button1")
                    ?.firstOrNull { it.isEnabled && it.isClickable }
                if (start == null) SystemClock.sleep(100)
            }
            assertNotNull("Real Android screen-sharing consent must appear", start)
            assertTrue("User consent button must accept the request",
                start!!.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            compose.waitUntil(10_000) { ScreenCaptureService.instance?.isProjectionActive() == true }
            // The original regression stopped the service ~300 ms after consent.
            SystemClock.sleep(1500)
            assertTrue(ScreenCaptureService.instance?.isProjectionActive() == true)
            assertTrue(ScreenCaptureService.isPaused)
            assertFalse(ZephyrusNative.isAudioAllowed())
            assertFalse(SentinelController.snapshot.value.masterEnabled)
            assertNull(ScreenCaptureService.copyLatestFrame(IntArray(0)))
            assertEquals(0L, ScreenCaptureService.getLatestFrameTimestampMs())
        } finally {
            compose.runOnUiThread { SentinelController.emergencyStop() }
        }
        compose.waitUntil(5000) { ScreenCaptureService.instance == null }
        assertFalse(SentinelController.readPermissions(compose.activity).projectionConsent)
    }
}
