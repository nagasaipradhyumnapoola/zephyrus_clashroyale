package com.zephyrus.controller.overlay

import android.app.KeyguardManager
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.zephyrus.controller.accessibility.ZephyrusAccessibilityService
import com.zephyrus.controller.capture.ScreenCaptureService
import com.zephyrus.controller.command.CommandRouter
import com.zephyrus.controller.detection.HandDetector
import com.zephyrus.controller.lifecycle.SentinelController
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.speech.SpeechService
import com.zephyrus.controller.ui.components.ZephyrusHud
import com.zephyrus.controller.ui.components.ZephyrusHudState
import com.zephyrus.controller.ui.theme.ZephyrusTheme
import kotlin.math.roundToInt

/** A game-scoped window host. The HUD itself is shared with the explicit Practice preview. */
class OverlayManager(private val context: Context) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var rootView: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var sessionId = 0L
    private var safeBounds = Rect()
    private var hudState by mutableStateOf(ZephyrusHudState())
    private var expanded by mutableStateOf(false)

    private val dragBy: (Float, Float) -> Unit = { dx, dy ->
        layoutParams?.let {
            it.x += dx.roundToInt()
            it.y += dy.roundToInt()
            clampAndUpdateWindow(force = true)
        }
    }

    private val refreshRunnable = object : Runnable {
        override fun run() {
            if (rootView == null) return
            if (!isEligible() || sessionId != SentinelController.snapshot.value.sessionId) {
                hide()
                SentinelController.refreshPermissions(context)
                return
            }
            if (topSafeBounds() != safeBounds) {
                val wasExpanded = expanded
                hide()
                show(wasExpanded)
                return
            }
            CommandRouter.checkQueue()
            refreshLiveMetrics()
            if (rootView != null) handler.postDelayed(this, 250L)
        }
    }

    fun show(startExpanded: Boolean = defaultExpanded): Unit = onMain {
        if (!isEligible()) {
            hide()
            return@onMain
        }
        if (rootView != null) {
            if (sessionId == SentinelController.snapshot.value.sessionId) return@onMain
            hide()
        }
        expanded = startExpanded
        sessionId = SentinelController.snapshot.value.sessionId
        hudState = ZephyrusHudState()
        safeBounds = topSafeBounds()
        val width = (safeBounds.width() - dp(24)).coerceAtMost(dp(360)).coerceAtLeast(1)
        val maxHeightDp = (safeBounds.height() / context.resources.displayMetrics.density).coerceAtLeast(1f)
        val windowOwner = OverlayOwner()
        val view = ComposeView(context).apply {
            setViewTreeLifecycleOwner(windowOwner)
            setViewTreeSavedStateRegistryOwner(windowOwner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                ZephyrusTheme {
                    ZephyrusHud(
                        state = hudState,
                        expanded = expanded,
                        onExpandedChange = { expanded = it },
                        onMute = { SentinelController.setManualPause(!hudState.muted) },
                        onEmergencyStop = { SentinelController.emergencyStop() },
                        modifier = Modifier.heightIn(max = maxHeightDp.dp),
                        onDragBy = dragBy
                    )
                }
            }
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> clampAndUpdateWindow() }
        }
        val params = WindowManager.LayoutParams(
            width, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = safeBounds.left + dp(12)
            y = safeBounds.top + dp(8)
        }
        rootView = view
        layoutParams = params
        owner = windowOwner
        try {
            windowOwner.resume()
            windowManager.addView(view, params)
            CommandRouter.overlay = this
            refreshLiveMetrics()
            handler.post(refreshRunnable)
            Log.i(TAG, "Compose HUD shown for session $sessionId")
        } catch (error: RuntimeException) {
            Log.w(TAG, "Overlay unavailable", error)
            hide()
        }
    }

    fun hide(): Unit = onMain {
        handler.removeCallbacks(refreshRunnable)
        val view = rootView
        rootView = null
        layoutParams = null
        owner?.destroy()
        owner = null
        view?.disposeComposition()
        if (view != null) runCatching { windowManager.removeViewImmediate(view) }
        if (CommandRouter.overlay === this) CommandRouter.overlay = null
        sessionId = 0L
        hudState = ZephyrusHudState()
    }

    fun setPassthrough(enabled: Boolean): Unit = onMain {
        if (!canRefresh(sessionId)) return@onMain
        val params = layoutParams ?: return@onMain
        params.flags = if (enabled) params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            else params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        clampAndUpdateWindow(force = true)
    }

    fun updateStatus(message: String): Unit {
        val sourceSession = SentinelController.snapshot.value.sessionId
        onMain {
            if (!canRefresh(sourceSession)) return@onMain
            hudState = hudState.copy(commandStatus = message)
        }
    }

    fun updateHandDisplay(hand: Map<Int, String>): Unit {
        val sourceSession = SentinelController.snapshot.value.sessionId
        onMain {
            if (!canRefresh(sourceSession)) return@onMain
            hudState = hudState.copy(hand = (0..3).map { hand[it] ?: "?" }, nextCard = hand[4])
        }
    }

    private fun canRefresh(sourceSession: Long): Boolean {
        if (rootView == null) return false
        if (sourceSession != sessionId || sessionId != SentinelController.snapshot.value.sessionId || !isEligible()) {
            hide()
            return false
        }
        return true
    }

    private fun refreshLiveMetrics() {
        if (!canRefresh(sessionId)) return
        val speech = SpeechService.instance
        val listening = speech?.isActivelyListening() == true
        val hearing = listening && speech?.isVoiceActivityDetected == true
        val router = CommandRouter.hudState.value
        val elixir = HandDetector.currentElixir
        val elixirFresh = elixir.status == "VALID" && elixir.timestampMs > 0L &&
            SystemClock.elapsedRealtime() - elixir.timestampMs in 0L..1000L
        val captureActive = ScreenCaptureService.instance?.isProjectionActive() == true
        hudState = hudState.copy(
            status = when {
                hearing -> "Hearing voice"
                listening -> "Listening"
                speech != null && !speech.isReady() -> "Loading offline voice"
                else -> "Microphone off"
            },
            microphoneListening = listening,
            voiceDetected = hearing,
            muted = SentinelController.snapshot.value.manuallyPaused,
            elixir = if (elixirFresh) elixir.integerValue else null,
            elixirConfidence = if (elixirFresh) elixir.confidence else null,
            lastTranscript = router.lastTranscript,
            commandStatus = router.commandStatus,
            pendingCount = router.pendingCount,
            lastSpeechToActionMs = router.lastSpeechToActionMs,
            lastSpeechToVerifiedMs = router.lastSpeechToVerifiedMs,
            lastOutcomeOk = router.lastOutcomeOk,
            warning = when {
                !CommandRouter.hasVerifiedPublisherAuthorization -> CommandRouter.LIVE_ACTION_BLOCK_REASON
                !captureActive -> "Screen capture inactive. Open ZEPHYRUS to grant consent."
                else -> null
            }
        )
    }

    private fun isEligible(): Boolean = runCatching {
        val snapshot = SentinelController.snapshot.value
        val permissions = SentinelController.readPermissions(context)
        snapshot.masterEnabled && !snapshot.practiceMode && !snapshot.screenLocked &&
            snapshot.foregroundPackage == SentinelController.CLASH_ROYALE_PACKAGE &&
            SentinelController.isSessionCurrent(snapshot.sessionId) &&
            ZephyrusNative.isAudioAllowed() && permissions.microphone && permissions.overlay &&
            permissions.accessibility && ZephyrusAccessibilityService.instance != null &&
            context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false &&
            context.getSystemService(PowerManager::class.java)?.isInteractive == true
    }.getOrDefault(false)

    private fun clampAndUpdateWindow(force: Boolean = false) {
        val view = rootView ?: return
        val params = layoutParams ?: return
        if (sessionId != SentinelController.snapshot.value.sessionId || !isEligible()) {
            hide()
            return
        }
        val oldX = params.x
        val oldY = params.y
        params.x = params.x.coerceIn(safeBounds.left, (safeBounds.right - view.width).coerceAtLeast(safeBounds.left))
        params.y = params.y.coerceIn(safeBounds.top, (safeBounds.bottom - view.height).coerceAtLeast(safeBounds.top))
        if (!force && params.x == oldX && params.y == oldY) return
        try {
            windowManager.updateViewLayout(view, params)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Overlay window no longer available", error)
            hide()
        }
    }

    private fun topSafeBounds(): Rect {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            return Rect(
                insets.left, insets.top,
                metrics.bounds.width() - insets.right,
                (metrics.bounds.height() * 0.45f).toInt().coerceAtLeast(insets.top + 1)
            )
        }
        val metrics = context.resources.displayMetrics
        return Rect(dp(8), dp(32), metrics.widthPixels - dp(8), (metrics.heightPixels * 0.45f).toInt())
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).roundToInt()

    private inline fun onMain(crossinline action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) action() else handler.post { action() }
    }

    private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val savedState = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

        init {
            savedState.performAttach()
            savedState.performRestore(null)
            registry.currentState = Lifecycle.State.CREATED
        }

        fun resume() { registry.currentState = Lifecycle.State.RESUMED }
        fun destroy() { registry.currentState = Lifecycle.State.DESTROYED }
    }

    companion object {
        private const val TAG = "ZephyrusHUD"
        @Volatile var defaultExpanded: Boolean = false
    }
}
