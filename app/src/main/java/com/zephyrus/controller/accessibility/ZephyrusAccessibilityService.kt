package com.zephyrus.controller.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.zephyrus.controller.data.GestureMode
import com.zephyrus.controller.command.CommandRouter
import com.zephyrus.controller.lifecycle.SentinelController
import com.zephyrus.controller.nativecore.ZephyrusNative
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class ZephyrusAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "Zephyrus"
        @Volatile
        var instance: ZephyrusAccessibilityService? = null
            private set

        @Volatile
        var currentForegroundPackage: String? = null
            private set

        var onForegroundPackageChanged: ((String) -> Unit)? = null
    }

    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var isTouchActive = false

    private val pendingActions = ConcurrentHashMap.newKeySet<(Boolean) -> Unit>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        // A new connection must establish foreground ownership again.
        currentForegroundPackage = null
        SentinelController.init(applicationContext)
        SentinelController.onForegroundPackageChanged("")
        SentinelController.refreshPermissions(applicationContext)
        Log.i(TAG, "ZephyrusAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        when (event?.eventType) {
            AccessibilityEvent.TYPE_TOUCH_INTERACTION_START -> {
                isTouchActive = true
            }
            AccessibilityEvent.TYPE_TOUCH_INTERACTION_END -> {
                handler.postDelayed({ isTouchActive = false }, 100)
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val pkg = event.packageName?.toString().orEmpty()
                if (pkg != currentForegroundPackage) {
                    // Starting AudioRecord can show a System UI privacy indicator without
                    // taking focus. Our own Activity supplies independent focus evidence.
                    // Actual focus loss still suspends Practice from Activity callbacks;
                    // the live-game path continues to fail closed on every System UI event.
                    if (pkg == "com.android.systemui" && SentinelController.hasFocusedPracticeWindow()) return
                    val isTypedPracticeIme = SentinelController.snapshot.value.practiceMode &&
                        !SentinelController.practiceMicActive.value &&
                        SentinelController.snapshot.value.foregroundPackage == packageName &&
                        isConfiguredImePackage(pkg)
                    if (isTypedPracticeIme) return
                    // Unknown, system, IME, and our own windows all end game ownership.
                    currentForegroundPackage = pkg
                    cancelPendingGestures()
                    onForegroundPackageChanged?.invoke(pkg)
                }
            }
        }
    }

    private fun isConfiguredImePackage(pkg: String): Boolean {
        if (pkg.isBlank()) return false
        val defaultIme = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?: return false
        val imeComponent = android.content.ComponentName.unflattenFromString(defaultIme)
        return imeComponent?.packageName == pkg
    }

    override fun onInterrupt() {
        disconnectAndSuspend()
        Log.w(TAG, "ZephyrusAccessibilityService interrupted")
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        disconnectAndSuspend()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disconnectAndSuspend()
        super.onDestroy()
        Log.i(TAG, "ZephyrusAccessibilityService destroyed")
    }

    private fun disconnectAndSuspend() {
        cancelPendingGestures()
        if (instance === this) instance = null
        currentForegroundPackage = null
        SentinelController.onAccessibilityUnavailable()
    }

    fun cancelPendingGestures() {
        handler.removeCallbacksAndMessages(null)
        isTouchActive = false
        pendingActions.toList().forEach { it(false) }
    }

    private fun canDispatch(sessionId: Long): Boolean =
        CommandRouter.hasVerifiedPublisherAuthorization &&
            instance === this && !isTouchActive &&
            currentForegroundPackage == SentinelController.CLASH_ROYALE_PACKAGE &&
            SentinelController.isSessionCurrent(sessionId)

    fun safeTap(
        x: Float,
        y: Float,
        callback: GestureResultCallback? = null,
        sessionId: Long = ZephyrusNative.currentSessionId()
    ): Boolean {
        if (!canDispatch(sessionId) || !x.isFinite() || !y.isFinite()) return false
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 50))
            .build()
        return try {
            dispatchGesture(gesture, callback, null)
        } catch (_: SecurityException) {
            disconnectAndSuspend()
            false
        }
    }

    fun safeDrag(
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        durationMs: Long = 180L,
        callback: GestureResultCallback? = null,
        sessionId: Long = ZephyrusNative.currentSessionId()
    ): Boolean {
        if (!canDispatch(sessionId) || durationMs <= 0 ||
            !listOf(fromX, fromY, toX, toY).all { it.isFinite() }) return false
        val path = Path().apply {
            moveTo(fromX, fromY)
            lineTo(toX, toY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()
        return try {
            dispatchGesture(gesture, callback, null)
        } catch (_: SecurityException) {
            disconnectAndSuspend()
            false
        }
    }

    fun playCard(
        slotX: Float,
        slotY: Float,
        zoneX: Float,
        zoneY: Float,
        gestureMode: GestureMode = GestureMode.TAP_TAP,
        onFinished: ((Boolean) -> Unit)? = null
    ) {
        val sessionId = ZephyrusNative.currentSessionId()
        if (!canDispatch(sessionId)) {
            onFinished?.invoke(false)
            return
        }
        val finished = AtomicBoolean(false)
        lateinit var finish: (Boolean) -> Unit
        finish = { ok ->
            if (finished.compareAndSet(false, true)) {
                pendingActions.remove(finish)
                onFinished?.invoke(ok && canDispatch(sessionId))
            }
        }
        pendingActions.add(finish)
        if (gestureMode == GestureMode.DRAG_DROP) {
            val ok = safeDrag(slotX, slotY, zoneX, zoneY, 180L, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    finish(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    finish(false)
                }
            }, sessionId)
            if (!ok) finish(false)
            return
        }

        val tapOk = safeTap(slotX, slotY, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (finished.get() || !canDispatch(sessionId)) {
                    finish(false)
                    return
                }
                handler.postDelayed({
                    if (finished.get() || !canDispatch(sessionId)) {
                        finish(false)
                        return@postDelayed
                    }
                    val ok2 = safeTap(zoneX, zoneY, object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            finish(true)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            finish(false)
                        }
                    }, sessionId)
                    if (!ok2) finish(false)
                }, 70)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                finish(false)
            }
        }, sessionId)
        if (!tapOk) {
            finish(false)
        }
    }
}
