package com.zephyrus.controller

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import com.zephyrus.controller.lifecycle.SentinelController
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.speech.SpeechService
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
            val activeSession = ZephyrusNative.currentSessionId()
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
