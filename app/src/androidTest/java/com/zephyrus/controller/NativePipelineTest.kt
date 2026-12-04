package com.zephyrus.controller

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.zephyrus.controller.nativecore.LifecycleState
import com.zephyrus.controller.nativecore.ZephyrusNative
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Real Kotlin -> JNI -> Rust tests. All execution remains inside PracticeSimulator. */
@RunWith(AndroidJUnit4::class)
class NativePipelineTest {
    private val deck = listOf("Valkyrie", "Fireball", "Knight", "Giant", "Archers", "Arrows", "Musketeer", "Mini P.E.K.K.A")

    @Before
    fun startPractice() {
        assertTrue("Native library must load: ${ZephyrusNative.loadError}", ZephyrusNative.isLoaded)
        ZephyrusNative.initEngine(100L)
        assertTrue(ZephyrusNative.setFeedbackMode("NORMAL"))
        ZephyrusNative.setMasterToggle(false, 101L)
        ZephyrusNative.stopSimulator()
        ZephyrusNative.onScreenLock(false, 102L)
        ZephyrusNative.setPermissions(false, false, false, false, false, 110L)
        ZephyrusNative.onForegroundPackage("com.zephyrus.controller", 120L)
        val session = ZephyrusNative.setPracticeMode(true, 130L)
        assertEquals(LifecycleState.BATTLE_ACTIVE, session.state)
        assertTrue(ZephyrusNative.isSessionEligible(session.sessionId))
        assertFalse("Typed simulator must not enable audio without permission", ZephyrusNative.isAudioAllowed())
        ZephyrusNative.startSimulatorJson(deck, initialElixir = 7, nowMs = 1000L)
    }

    @After
    fun stopPractice() {
        ZephyrusNative.setFeedbackMode("NORMAL")
        ZephyrusNative.setMasterToggle(false, 30_000L)
        ZephyrusNative.stopSimulator()
    }

    // Typed transcripts intentionally have no speech latency sample.
    private fun command(text: String, nowMs: Long) = JSONObject(
        ZephyrusNative.handleTranscriptJson(text, deck, 0L, 0L, 0L, nowMs,
            sourceSessionId = ZephyrusNative.currentSessionId(), requireAudio = false)
    )

    private fun snapshot() = JSONObject(ZephyrusNative.getSimulatorSnapshotJson())
    private fun queue() = JSONArray(ZephyrusNative.getPendingQueueJson())

    @Test
    fun sequentialCommandWaitsForElixirAndVerifiesExactOrder() {
        val result = command("Drop Valkyrie in the middle then Fireball the right bridge", 1000L)
        assertTrue(result.getBoolean("use_simulator"))
        assertEquals("Valkyrie", result.getJSONObject("dispatched_plan").getString("card"))
        assertEquals("VERIFIED", result.getJSONObject("verified_update").getString("status"))
        assertEquals(1, queue().length())
        assertEquals("Fireball", queue().getJSONObject(0).getString("card"))
        assertTrue(JSONObject(ZephyrusNative.tickQueueJson(2000L)).isNull("dispatched_plan"))
        val second = JSONObject(ZephyrusNative.tickQueueJson(4000L))
        assertEquals("Fireball", second.getJSONObject("dispatched_plan").getString("card"))
        assertEquals("VERIFIED", second.getJSONObject("verified_update").getString("status"))
        val log = snapshot().getJSONArray("play_log")
        assertEquals(2, log.length())
        assertEquals("Valkyrie", log.getJSONObject(0).getString("card"))
        assertEquals("center", log.getJSONObject(0).getString("zone"))
        assertEquals("Fireball", log.getJSONObject(1).getString("card"))
        assertEquals("right_bridge", log.getJSONObject(1).getString("zone"))
        assertEquals(0, queue().length())
        val telemetry = JSONObject(ZephyrusNative.getHealthJson()).getJSONObject("telemetry")
        assertEquals(0, telemetry.getJSONObject("speech_to_verified").getInt("sample_count"))
    }

    @Test
    fun cancelPauseAndScreenLockDiscardQueuedCommandsImmediately() {
        ZephyrusNative.startSimulatorJson(deck, initialElixir = 0, nowMs = 1000L)
        command("Giant left", 1010L)
        assertEquals(1, queue().length())
        command("cancel", 1020L)
        assertEquals(0, queue().length())
        command("Giant left", 1030L)
        val beforePause = ZephyrusNative.currentSessionId()
        ZephyrusNative.setManualPause(true, 1040L)
        assertEquals(0, queue().length())
        assertFalse(ZephyrusNative.isSessionEligible(beforePause))
        ZephyrusNative.setManualPause(false, 1050L)
        ZephyrusNative.startSimulatorJson(deck, initialElixir = 0, nowMs = 1060L)
        command("Giant left", 1070L)
        val beforeLock = ZephyrusNative.currentSessionId()
        ZephyrusNative.onScreenLock(true, 1080L)
        assertEquals(0, queue().length())
        assertFalse(ZephyrusNative.isSessionEligible(beforeLock))
        assertFalse(snapshot().getBoolean("active"))
        assertEquals("null", ZephyrusNative.reportGestureResultJson(999L, true, 1090L))
    }

    @Test
    fun simulatorRestartCannotExecuteCommandsFromPreviousRun() {
        ZephyrusNative.startSimulatorJson(deck, initialElixir = 0, nowMs = 1000L)
        command("Giant left", 1010L)
        assertEquals(1, queue().length())
        ZephyrusNative.startSimulatorJson(deck, initialElixir = 10, phase = "DOUBLE_2X", nowMs = 1020L)
        ZephyrusNative.tickQueueJson(1030L)
        assertEquals(0, queue().length())
        assertEquals(0, snapshot().getJSONArray("play_log").length())
    }

    @Test
    fun ambientAndNegatedSpeechNeverCreatesSimulatorActions() {
        val corpus = listOf("don't play Knight left", "do not play Giant right", "should I play Knight left",
            "what if I play Fireball right", "I played Knight left", "Knight left or Fireball right",
            "Knight left then don't play Fireball right", "maybe Giant left", "Knight left and Fireball right")
        corpus.forEachIndexed { index, text ->
            val result = command(text, 1000L + index)
            assertTrue("Unexpected action for $text", result.isNull("dispatched_plan"))
            assertEquals(0, queue().length())
        }
        assertEquals(0, snapshot().getJSONArray("play_log").length())
    }

    @Test
    fun staleAndMismatchedScreenFramesCannotOverwriteSimulator() {
        val oldSession = ZephyrusNative.currentSessionId()
        ZephyrusNative.setManualPause(true, 1010L)
        ZephyrusNative.setManualPause(false, 1020L)
        ZephyrusNative.startSimulatorJson(deck, initialElixir = 7, nowMs = 1030L)
        val stale = JSONObject(ZephyrusNative.processFrameJson(
            IntArray(16), 4, 4, 0, 0, deck, nowMs = 1030L,
            sourceSessionId = oldSession, receivedAtMs = 1040L))
        assertTrue(stale.has("error"))
        val mismatched = JSONObject(ZephyrusNative.processFrameJson(
            IntArray(1), 4, 4, 0, 0, deck, nowMs = 1030L,
            sourceSessionId = ZephyrusNative.currentSessionId(), receivedAtMs = 1040L))
        assertTrue(mismatched.has("error"))
        assertEquals("Valkyrie", JSONObject(ZephyrusNative.getGameStateJson())
            .getJSONArray("hand").getJSONObject(0).getString("card_name"))
        assertTrue(snapshot().getBoolean("active"))
    }

    @Test
    fun staleSpeechCannotBecomeTypedPracticeAfterMicrophoneRevocation() {
        ZephyrusNative.setPermissions(true, false, false, false, false, 1010L)
        val capturedSession = ZephyrusNative.currentSessionId()
        ZephyrusNative.setPermissions(false, false, false, false, false, 1020L)
        val current = ZephyrusNative.currentSessionId()
        assertTrue(ZephyrusNative.isSessionEligible(current))
        assertFalse(ZephyrusNative.isSessionEligible(capturedSession))
        val stale = JSONObject(ZephyrusNative.handleTranscriptJson("Knight left", deck, 900L, 980L, 20L, 1030L,
            sourceSessionId = capturedSession, requireAudio = true))
        assertTrue(stale.has("error"))
        val noAudio = JSONObject(ZephyrusNative.handleTranscriptJson("Knight left", deck, 900L, 980L, 20L, 1040L,
            sourceSessionId = current, requireAudio = true))
        assertTrue(noAudio.has("error"))
        val staleTyped = JSONObject(ZephyrusNative.handleTranscriptJson("Knight left", deck, 0L, 0L, 0L, 1050L,
            sourceSessionId = capturedSession, requireAudio = false))
        assertTrue(staleTyped.has("error"))
        assertEquals(0, snapshot().getJSONArray("play_log").length())
        assertEquals(0, queue().length())
        assertEquals("Knight", command("Knight left", 1060L).getJSONObject("dispatched_plan").getString("card"))
    }

    @Test
    fun feedbackSettingChangesNativeResponsesWithoutActivatingDisabledRuntime() {
        assertTrue(ZephyrusNative.setFeedbackMode("BEGINNER"))
        assertTrue(command("hand", 1010L).getJSONObject("speech").getString("text")
            .contains("Say a card name and lane"))
        assertTrue(ZephyrusNative.setFeedbackMode("SILENT"))
        assertTrue(command("hand", 1020L).isNull("speech"))
        assertFalse(ZephyrusNative.setFeedbackMode("LOUD"))
        assertTrue(command("hand", 1030L).isNull("speech"))
        assertTrue(ZephyrusNative.setFeedbackMode("MINIMAL"))
        ZephyrusNative.startSimulatorJson(deck, initialElixir = 0, nowMs = 1040L)
        assertTrue(command("Giant left", 1050L).isNull("speech"))
        ZephyrusNative.setMasterToggle(false, 1060L)
        val before = JSONObject(ZephyrusNative.getHealthJson()).getJSONObject("session").toString()
        assertTrue(ZephyrusNative.setFeedbackMode("NORMAL"))
        assertEquals(before, JSONObject(ZephyrusNative.getHealthJson()).getJSONObject("session").toString())
        assertFalse(ZephyrusNative.isAudioAllowed())
        assertFalse(snapshot().getBoolean("active"))
    }
}
