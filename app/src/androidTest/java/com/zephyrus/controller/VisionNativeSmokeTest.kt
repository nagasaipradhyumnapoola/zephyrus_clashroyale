package com.zephyrus.controller

import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import com.zephyrus.controller.detection.CardClassifier
import com.zephyrus.controller.nativecore.ZephyrusNative
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Synthetic pixels exercise actual Android ORT/C/JNI, not live-game recognition accuracy. */
class VisionNativeSmokeTest {
    @Test fun bundledClassifierExecutesFiveRoisThroughNativeRuntime() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ZephyrusNative.initEngine()
        ZephyrusNative.setMasterToggle(false)
        ZephyrusNative.onScreenLock(false)
        ZephyrusNative.setPermissions(true, true, true, true, true)
        ZephyrusNative.setMasterToggle(true)
        val session = ZephyrusNative.onForegroundPackage("com.supercell.clashroyale")
        try {
            // Synthetic native eligibility only: no platform service, real game or gestures.
            val cards = context.assets.open("card-data.json").bufferedReader().use { it.readText() }
            assertTrue(ZephyrusNative.loadCardDataJson(cards) > 0)
            CardClassifier.init(context)
            assertTrue("The real bundled ONNX classifier must load", CardClassifier.isReady)
            assertEquals(103, CardClassifier.classCount())
            assertEquals(102, CardClassifier.supportedKeys().size)
            val pixels = IntArray(720 * 1600) { 0xff999999.toInt() }
            val now = SystemClock.elapsedRealtime()
            val result = JSONObject(ZephyrusNative.processFrameJson(
                pixels, 720, 1600, 0, 0,
                listOf("Knight", "Archers", "Minions", "Arrows", "Fireball", "Giant", "Musketeer", "Mini P.E.K.K.A"),
                nowMs = now, sourceSessionId = session.sessionId, receivedAtMs = now))
            assertFalse("Native vision returned an error: $result", result.has("error"))
            assertEquals("All 5 ROI inference calls must succeed", 5, result.getInt("slots_classified"))
            assertEquals(session.sessionId, result.getJSONObject("snapshot").getLong("session_id"))
        } finally {
            ZephyrusNative.setMasterToggle(false)
            ZephyrusNative.setPermissions(false, false, false, false, false)
        }
    }
}
