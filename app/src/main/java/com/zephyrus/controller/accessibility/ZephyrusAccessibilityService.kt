package com.zephyrus.controller.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.zephyrus.controller.data.GestureMode
import com.zephyrus.controller.lifecycle.SentinelController

class ZephyrusAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "Zephyrus"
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

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        SentinelController.init(applicationContext)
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
                val pkg = event.packageName?.toString()
                if (!pkg.isNullOrBlank() && pkg != currentForegroundPackage) {
                    // Ignore transient system/IME overlays when determining app ownership
                    if (!isTransientSystemPackage(pkg)) {
                        currentForegroundPackage = pkg
                        onForegroundPackageChanged?.invoke(pkg)
                    }
                }
            }
        }
    }

    private fun isTransientSystemPackage(pkg: String): Boolean {
        return pkg == "com.android.systemui" ||
            pkg.contains("inputmethod") ||
            pkg == "com.zephyrus.controller"
    }

    override fun onInterrupt() {
        Log.w(TAG, "ZephyrusAccessibilityService interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        currentForegroundPackage = null
        Log.i(TAG, "ZephyrusAccessibilityService destroyed")
    }

    fun safeTap(x: Float, y: Float, callback: GestureResultCallback? = null): Boolean {
        if (isTouchActive) {
            Log.w(TAG, "Touch active — skipping gesture")
            return false
        }
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 50))
            .build()
        return dispatchGesture(gesture, callback, null)
    }

    fun safeDrag(
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        durationMs: Long = 180L,
        callback: GestureResultCallback? = null
    ): Boolean {
        if (isTouchActive) {
            Log.w(TAG, "Touch active — skipping drag")
            return false
        }
        val path = Path().apply {
            moveTo(fromX, fromY)
            lineTo(toX, toY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()
        return dispatchGesture(gesture, callback, null)
    }

    fun playCard(
        slotX: Float,
        slotY: Float,
        zoneX: Float,
        zoneY: Float,
        gestureMode: GestureMode = GestureMode.TAP_TAP,
        onFinished: ((Boolean) -> Unit)? = null
    ) {
        if (gestureMode == GestureMode.DRAG_DROP) {
            val ok = safeDrag(slotX, slotY, zoneX, zoneY, 180L, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onFinished?.invoke(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onFinished?.invoke(false)
                }
            })
            if (!ok) onFinished?.invoke(false)
            return
        }

        val tapOk = safeTap(slotX, slotY, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                handler.postDelayed({
                    val ok2 = safeTap(zoneX, zoneY, object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            onFinished?.invoke(true)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            onFinished?.invoke(false)
                        }
                    })
                    if (!ok2) onFinished?.invoke(false)
                }, 70)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                onFinished?.invoke(false)
            }
        })
        if (!tapOk) {
            onFinished?.invoke(false)
        }
    }
}
