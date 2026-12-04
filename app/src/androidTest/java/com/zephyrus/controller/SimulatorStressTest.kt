package com.zephyrus.controller

import android.os.Debug
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import com.zephyrus.controller.nativecore.ZephyrusNative
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Measures typed JNI execution only; never labels this as microphone/game latency. */
class SimulatorStressTest {
    @Test fun fiveHundredIndependentScenariosPreserveOrderAndCancel() {
        val deck = listOf("Knight", "Fireball", "Archers", "Giant", "Minions", "Arrows", "Musketeer", "Mini P.E.K.K.A")
        ZephyrusNative.initEngine()
        ZephyrusNative.setMasterToggle(false)
        ZephyrusNative.onScreenLock(false)
        ZephyrusNative.setPermissions(false, false, false, false, false)
        ZephyrusNative.onForegroundPackage("com.zephyrus.controller")
        ZephyrusNative.setPracticeMode(true)
        val started = SystemClock.elapsedRealtime()
        val durations = mutableListOf<Long>()
        var verifiedActions = 0
        val memoryBefore = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }.totalPss
        try {
            repeat(500) {
                ZephyrusNative.startSimulatorJson(deck, 10)
                val before = System.nanoTime()
                val result = JSONObject(ZephyrusNative.handleTranscriptJson(
                    "Play Knight left then Fireball right bridge", deck, 0, 0, 0,
                    sourceSessionId = ZephyrusNative.currentSessionId(), requireAudio = false))
                assertEquals("Knight", result.getJSONObject("dispatched_plan").getString("card"))
                assertEquals("VERIFIED", result.getJSONObject("verified_update").getString("status"))
                val tick = JSONObject(ZephyrusNative.tickQueueJson())
                assertEquals("VERIFIED", tick.getJSONObject("verified_update").getString("status"))
                val log = JSONObject(ZephyrusNative.getSimulatorSnapshotJson()).getJSONArray("play_log")
                assertEquals(2, log.length())
                assertEquals("Knight", log.getJSONObject(0).getString("card"))
                assertEquals("Fireball", log.getJSONObject(1).getString("card"))
                assertEquals(0, JSONArray(ZephyrusNative.getPendingQueueJson()).length())
                verifiedActions += 2
                durations += (System.nanoTime() - before) / 1000
                ZephyrusNative.startSimulatorJson(deck, 0)
                ZephyrusNative.handleTranscriptJson("Giant left", deck, 0, 0, 0,
                    sourceSessionId = ZephyrusNative.currentSessionId(), requireAudio = false)
                assertEquals(1, JSONArray(ZephyrusNative.getPendingQueueJson()).length())
                ZephyrusNative.handleTranscriptJson("cancel", deck, 0, 0, 0,
                    sourceSessionId = ZephyrusNative.currentSessionId(), requireAudio = false)
                assertEquals(0, JSONArray(ZephyrusNative.getPendingQueueJson()).length())
                assertEquals(0, JSONObject(ZephyrusNative.getSimulatorSnapshotJson()).getJSONArray("play_log").length())
            }
            durations.sort()
            val report = JSONObject().put("environment", "Android x86_64 emulator; typed JNI simulator")
                .put("scenarios", 500).put("verified_actions", verifiedActions).put("cancel_checks", 500)
                .put("wall_duration_ms", SystemClock.elapsedRealtime() - started)
                .put("typed_two_action_roundtrip_median_us", durations[durations.size / 2])
                .put("typed_two_action_roundtrip_p95_us", durations[(durations.size * .95).toInt() - 1])
                .put("pss_before_kib", memoryBefore)
                .put("pss_after_kib", Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }.totalPss)
                .put("speech_latency_measured", false).put("physical_device", false)
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            File(context.getExternalFilesDir(null), "simulator-stress.json").writeText(report.toString(2))
        } finally {
            ZephyrusNative.setMasterToggle(false)
            ZephyrusNative.stopSimulator()
        }
    }
}
