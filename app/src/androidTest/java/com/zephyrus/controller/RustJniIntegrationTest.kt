package com.zephyrus.controller

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.nativecore.LifecycleState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RustJniIntegrationTest {

    @After
    fun cleanUp() {
        ZephyrusNative.setMasterToggle(false, 400L)
        ZephyrusNative.stopSimulator()
    }

    @Test
    fun rustCoreLoadsAndEnforcesGameScopedSession() {
        assertTrue("libzephyrus_core.so should load via JNI", ZephyrusNative.isLoaded)
        assertEquals("0.6.0-rust", ZephyrusNative.safeVersion())

        ZephyrusNative.initEngine(100L)
        ZephyrusNative.setMasterToggle(false, 101L)
        ZephyrusNative.stopSimulator()
        ZephyrusNative.onScreenLock(false, 102L)
        ZephyrusNative.onForegroundPackage("com.android.settings", 103L)
        ZephyrusNative.setPermissions(
            microphone = true,
            overlay = true,
            accessibility = true,
            projectionConsent = true,
            notifications = true,
            nowMs = 110L
        )
        val standby = ZephyrusNative.setMasterToggle(true, 120L)
        assertEquals(LifecycleState.STANDBY, standby.state)
        assertFalse(ZephyrusNative.isAudioAllowed())

        val lobby = ZephyrusNative.onForegroundPackage("com.supercell.clashroyale", 200L)
        assertEquals(LifecycleState.GAME_LOBBY, lobby.state)
        assertTrue(ZephyrusNative.isAudioAllowed())

        val suspended = ZephyrusNative.onForegroundPackage("com.android.settings", 300L)
        assertEquals(LifecycleState.STANDBY, suspended.state)
        assertFalse(ZephyrusNative.isSessionEligible(lobby.sessionId))
        assertFalse(ZephyrusNative.isAudioAllowed())
    }
}
