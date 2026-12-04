package com.zephyrus.controller

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.content.BroadcastReceiver
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.JsonObject
import com.zephyrus.controller.accessibility.ZephyrusAccessibilityService
import com.zephyrus.controller.command.CommandRouter
import com.zephyrus.controller.lifecycle.SentinelController
import com.zephyrus.controller.nativecore.ZephyrusNative
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Synthetic lifecycle input only: never binds accessibility or dispatches game gestures. */
@RunWith(AndroidJUnit4::class)
class LifecycleSafetyTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var service: ZephyrusAccessibilityService
    private var priorForegroundCallback: ((String) -> Unit)? = null

    @Before
    fun prepareSyntheticSession() {
        assertTrue("Native safety engine must load", ZephyrusNative.isLoaded)
        instrumentation.runOnMainSync {
            service = ZephyrusAccessibilityService()
            priorForegroundCallback = ZephyrusAccessibilityService.onForegroundPackageChanged
            ZephyrusAccessibilityService.onForegroundPackageChanged = {
                ZephyrusNative.onForegroundPackage(it)
            }
            ZephyrusNative.initEngine()
            // nativeInit initializes a process singleton; it does not reset earlier test state.
            ZephyrusNative.setMasterToggle(false)
            ZephyrusNative.onScreenLock(false)
            ZephyrusNative.setManualPause(false)
            ZephyrusNative.onForegroundPackage("")
            ZephyrusNative.setPermissions(true, true, true, true, true)
            ZephyrusNative.setMasterToggle(true)
            ZephyrusNative.onForegroundPackage("com.supercell.clashroyale")
        }
        assertTrue(ZephyrusNative.isAudioAllowed())
    }

    @After
    fun clearSyntheticSession() {
        instrumentation.runOnMainSync {
            service.onDestroy()
            ZephyrusAccessibilityService.onForegroundPackageChanged = priorForegroundCallback
            ZephyrusNative.setMasterToggle(false)
            ZephyrusNative.onScreenLock(false)
            ZephyrusNative.onForegroundPackage("")
            CommandRouter.invalidateSession()
        }
    }

    @Test
    fun openingZephyrusImmediatelyInvalidatesGameSession() {
        assertForegroundLoss("com.zephyrus.controller")
    }

    @Test
    fun systemUiImmediatelyInvalidatesGameSession() {
        assertForegroundLoss("com.android.systemui")
    }

    @Test
    fun keyboardImmediatelyInvalidatesGameSession() {
        assertForegroundLoss("com.android.inputmethod.latin")
    }

    @Test
    fun unknownWindowFailsClosed() {
        assertForegroundLoss(null)
    }

    @Test
    fun accessibilityInterruptionInvalidatesSession() {
        val sessionId = ZephyrusNative.currentSessionId()
        instrumentation.runOnMainSync { service.onInterrupt() }
        assertFalse(ZephyrusNative.isAudioAllowed())
        assertFalse(ZephyrusNative.isSessionEligible(sessionId))
    }

    @Test
    fun accessibilityDestructionInvalidatesSession() {
        val sessionId = ZephyrusNative.currentSessionId()
        instrumentation.runOnMainSync { service.onDestroy() }
        assertFalse(ZephyrusNative.isAudioAllowed())
        assertFalse(ZephyrusNative.isSessionEligible(sessionId))
    }

    @Test
    fun accessibilityInterruptionCancelsDelayedWork() {
        val ran = AtomicBoolean(false)
        val drained = CountDownLatch(1)
        instrumentation.runOnMainSync {
            val field = ZephyrusAccessibilityService::class.java.getDeclaredField("handler")
            field.isAccessible = true
            (field.get(service) as Handler).postDelayed({ ran.set(true) }, 40)
            service.onInterrupt()
            Handler(Looper.getMainLooper()).postDelayed({ drained.countDown() }, 100)
        }
        assertTrue("Main queue should drain", drained.await(2, TimeUnit.SECONDS))
        assertFalse("Delayed gestures/touch callbacks must be removed on interruption", ran.get())
    }

    @Test
    fun screenOffInvalidatesLastForegroundOwnerAndSession() {
        val sessionId = ZephyrusNative.currentSessionId()
        instrumentation.runOnMainSync {
            val field = SentinelController::class.java.getDeclaredField("screenReceiver")
            field.isAccessible = true
            (field.get(SentinelController) as BroadcastReceiver).onReceive(null, Intent(Intent.ACTION_SCREEN_OFF))
        }
        assertFalse(ZephyrusNative.isAudioAllowed())
        assertFalse(ZephyrusNative.isSessionEligible(sessionId))
        assertEquals("", SentinelController.snapshot.value.foregroundPackage)
        assertTrue(SentinelController.snapshot.value.screenLocked)
    }

    @Test
    fun suspendingRouterCancelsDelayedVerification() {
        val ran = AtomicBoolean(false)
        val drained = CountDownLatch(1)
        instrumentation.runOnMainSync {
            val field = CommandRouter::class.java.getDeclaredField("handler")
            field.isAccessible = true
            (field.get(CommandRouter) as Handler).postDelayed({ ran.set(true) }, 40)
            CommandRouter.invalidateSession()
            Handler(Looper.getMainLooper()).postDelayed({ drained.countDown() }, 100)
        }
        assertTrue("Main queue should drain", drained.await(2, TimeUnit.SECONDS))
        assertFalse("Verification from a suspended session must be cancelled", ran.get())
    }

    @Test
    fun inactiveTranscriptCannotChangeCommandState() {
        instrumentation.runOnMainSync {
            ZephyrusNative.setMasterToggle(false)
            CommandRouter.invalidateSession()
            val before = CommandRouter.hudState.value
            CommandRouter.handleTranscript("play knight left bridge", 10,
                sourceSessionId = ZephyrusNative.currentSessionId())
            assertEquals(before, CommandRouter.hudState.value)
        }
    }

    @Test
    fun livePlanWithoutPublisherAuthorizationReportsBlocked() {
        instrumentation.runOnMainSync {
            CommandRouter.invalidateSession()
            val entry = CommandRouter::class.java.getDeclaredMethod(
                "executeLiveAccessibilityPlan", Long::class.javaPrimitiveType, JsonObject::class.java
            ).apply { isAccessible = true }
            // Empty plan intentionally proves the authorization gate runs before adapter parsing.
            entry.invoke(CommandRouter, 1L, JsonObject())
            val hud = CommandRouter.hudState.value
            assertTrue(hud.commandStatus.contains("publisher authorization", ignoreCase = true))
            assertEquals(0, hud.pendingCount)
            assertEquals(false, hud.lastOutcomeOk)
        }
    }

    private fun assertForegroundLoss(packageName: String?) {
        val sessionId = ZephyrusNative.currentSessionId()
        instrumentation.runOnMainSync {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val event = AccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
                event.packageName = packageName
                service.onAccessibilityEvent(event)
            } else {
                @Suppress("DEPRECATION")
                val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
                try {
                    event.packageName = packageName
                    service.onAccessibilityEvent(event)
                } finally {
                    @Suppress("DEPRECATION")
                    event.recycle()
                }
            }
        }
        assertFalse("Foreground loss must block audio", ZephyrusNative.isAudioAllowed())
        assertFalse("Foreground loss must reject the old session", ZephyrusNative.isSessionEligible(sessionId))
    }
}
