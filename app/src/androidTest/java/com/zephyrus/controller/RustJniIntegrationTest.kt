package com.zephyrus.controller

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.zephyrus.controller.nativecore.ZephyrusNative
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RustJniIntegrationTest {

    @Test
    fun rustCoreLoadsAndEnforcesGameScopedSession() {
        assertTrue("libzephyrus_core.so should load via JNI", ZephyrusNative.isLoaded)
        assertEquals("0.2.0-rust", ZephyrusNative.safeVersion())

        ZephyrusNative.initEngine(100L)
        ZephyrusNative.setPermissions(
            microphone = true,
            overlay = true,
            accessibility = true,
            projectionConsent = true,
            notifications = true,
            nowMs = 110L
        )
        val standby = ZephyrusNative.setMasterToggle(true, 120L)
        assertTrue(standby.contains("STANDBY"))
        assertFalse(ZephyrusNative.isAudioAllowed())

        val lobby = ZephyrusNative.onForegroundPackage("com.supercell.clashroyale", 200L)
        assertTrue(lobby.contains("GAME_LOBBY"))
        assertTrue(ZephyrusNative.isAudioAllowed())

        val suspended = ZephyrusNative.onForegroundPackage("com.android.settings", 300L)
        assertTrue(suspended.contains("STANDBY"))
        assertFalse(ZephyrusNative.isAudioAllowed())
    }
}
