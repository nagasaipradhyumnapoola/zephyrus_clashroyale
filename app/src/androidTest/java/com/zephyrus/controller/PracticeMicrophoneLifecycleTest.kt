package com.zephyrus.controller

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import com.zephyrus.controller.lifecycle.SentinelController
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.speech.SpeechService
import com.zephyrus.controller.accessibility.ZephyrusAccessibilityService
import com.zephyrus.controller.command.CommandRouter
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Emulator launched with -no-audio: exercises OS recorder/service lifecycle, no host microphone. */
class PracticeMicrophoneLifecycleTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)
    ).bufferedReader().use { it.readText() }

    private fun sendWindowEvent(pkg: String) = compose.runOnUiThread {
        @Suppress("DEPRECATION")
        val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
        try {
            event.packageName = pkg
            ZephyrusAccessibilityService().onAccessibilityEvent(event)
        } finally {
            @Suppress("DEPRECATION")
            event.recycle()
        }
    }

    @Test fun permissionRevocationAndVisiblePauseStopActualRecorder() {
        val pkg = instrumentation.targetContext.packageName
        try {
            shell("pm grant $pkg android.permission.RECORD_AUDIO")
            shell("appops set --uid $pkg RECORD_AUDIO allow")
            compose.onNodeWithTag("nav_PRACTICE").performClick()
            compose.runOnIdle { SentinelController.setPracticeMicrophoneEnabled(true) }
            compose.waitUntil(30_000) { SpeechService.instance?.isActivelyListening() == true }
            SystemClock.sleep(500L)
            assertTrue("Recorder must remain active after its worker begins reading", SpeechService.instance?.isActivelyListening() == true)
            val activeMemory = android.os.Debug.MemoryInfo()
            android.os.Debug.getMemoryInfo(activeMemory)
            var activeSession = ZephyrusNative.currentSessionId()
            assertTrue("Practice must own a real resumed focused window", SentinelController.hasFocusedPracticeWindow())
            assertTrue(compose.activity.hasWindowFocus())
            assertTrue(compose.activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
            // A non-focus-taking System UI privacy indicator is not foreground loss.
            sendWindowEvent(pkg) // establish the accessibility cache; do not accidentally skip a duplicate
            sendWindowEvent("com.android.systemui")
            assertTrue("A privacy indicator must not revoke a still-focused Practice session",
                ZephyrusNative.isSessionEligible(activeSession))
            assertTrue(SpeechService.instance?.isActivelyListening() == true)

            val lostOwner = Any()
            compose.runOnUiThread {
                SentinelController.onControllerWindowFocusChanged(lostOwner, true)
                SentinelController.onControllerWindowFocusChanged(lostOwner, false)
            }
            sendWindowEvent("com.android.systemui")
            compose.waitUntil(5000) { SpeechService.instance?.isActivelyListening() != true }
            assertFalse("Without focused ownership, the same event must revoke Practice", ZephyrusNative.isSessionEligible(activeSession))
            compose.runOnUiThread { compose.activity.onWindowFocusChanged(true) }
            assertFalse("Focus recovery must not restart Practice", SentinelController.snapshot.value.practiceMode)
            assertFalse(ZephyrusNative.isAudioAllowed())
            // Explicitly resume exactly as the visible Practice controls do.
            compose.runOnIdle {
                SentinelController.setPracticeMode(true)
                ZephyrusNative.startSimulatorJson(CommandRouter.deckCards, 7)
                SentinelController.setPracticeMicrophoneEnabled(true)
            }
            compose.waitUntil(30_000) { SpeechService.instance?.isActivelyListening() == true }
            activeSession = ZephyrusNative.currentSessionId()
            android.os.Debug.getMemoryInfo(activeMemory)
            val started = SystemClock.elapsedRealtime()
            shell("appops set --uid $pkg RECORD_AUDIO ignore")
            assertTrue("The OS must confirm revocation before testing the controller",
                shell("appops get --uid $pkg RECORD_AUDIO").contains("Uid mode: RECORD_AUDIO: ignore"))
            compose.waitUntil(5_000) { SpeechService.instance?.isActivelyListening() != true }
            val revokeObservedMs = SystemClock.elapsedRealtime() - started
            assertFalse("Revocation must invalidate the original speech session", ZephyrusNative.isSessionEligible(activeSession))
            assertFalse(ZephyrusNative.isAudioAllowed())
            assertTrue("Typed practice remains available", SentinelController.snapshot.value.practiceMode)
            shell("appops set --uid $pkg RECORD_AUDIO allow")
            compose.waitForIdle()
            assertFalse("Regrant must not silently start capture", SpeechService.instance?.isActivelyListening() == true)
            compose.runOnIdle { SentinelController.setPracticeMicrophoneEnabled(true) }
            compose.waitUntil(30_000) { SpeechService.instance?.isActivelyListening() == true }
            compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            compose.waitUntil(5_000) { SpeechService.instance?.isActivelyListening() != true }
            assertFalse(SentinelController.snapshot.value.practiceMode)
            assertFalse(ZephyrusNative.isAudioAllowed())
            val report = JSONObject().put("environment", "Android emulator with host audio disabled")
                .put("appops_command_to_observed_recorder_stop_ms", revokeObservedMs)
                .put("exact_os_revocation_event_timestamp_known", false)
                .put("physical_device", false)
                .put("active_recorder_total_pss_kib", activeMemory.totalPss)
                .put("includes_instrumentation", true)
            File(instrumentation.targetContext.getExternalFilesDir(null), "microphone-lifecycle.json").writeText(report.toString(2))
        } finally {
            compose.runOnUiThread { SentinelController.emergencyStop() }
            shell("appops set --uid $pkg RECORD_AUDIO allow")
            // Revoking a runtime permission kills this UID, including the instrumentation.
            // The host test runner revokes it after instrumentation has finished.
        }
    }
}
