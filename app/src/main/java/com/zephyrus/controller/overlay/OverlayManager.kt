package com.zephyrus.controller.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.zephyrus.controller.R
import com.zephyrus.controller.capture.ScreenCaptureService
import com.zephyrus.controller.command.CommandRouter
import com.zephyrus.controller.detection.HandDetector
import com.zephyrus.controller.lifecycle.SentinelController
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.speech.SpeechService

/**
 * Game-scoped ZEPHYRUS floating HUD with Compact and Expanded modes.
 * Renders only while Clash Royale is eligible; never covers cards or elixir bar.
 */
class OverlayManager(private val context: Context) {

    companion object {
        private const val TAG = "ZephyrusHUD"
        private const val COLOR_BG = 0xEB09090B.toInt()
        private const val COLOR_BORDER = 0xFF27272F.toInt()
        private const val COLOR_TEXT = 0xFFF4F4F5.toInt()
        private const val COLOR_MUTED = 0xFFA1A1AA.toInt()
        private const val COLOR_ACCENT = 0xFF38BDF8.toInt()
        private const val COLOR_READY = 0xFF34D399.toInt()
        private const val COLOR_WARN = 0xFFFBBF24.toInt()
        private const val COLOR_ERROR = 0xFFF87171.toInt()
    }

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var rootView: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var statusBadge: TextView? = null
    private var micIndicator: TextView? = null
    private var elixirView: TextView? = null
    private var latencyView: TextView? = null
    private var transcriptView: TextView? = null
    private var expandedPanel: LinearLayout? = null
    private var handView: TextView? = null
    private var warningView: TextView? = null
    private var expandBtn: Button? = null
    private var muteBtn: Button? = null

    private var isExpanded = false
    private var isMuted = false

    private val refreshRunnable = object : Runnable {
        override fun run() {
            CommandRouter.checkQueue()
            refreshLiveMetrics()
            handler.postDelayed(this, 250)
        }
    }

    fun setPassthrough(enabled: Boolean) {
        val params = layoutParams ?: return
        val view = rootView ?: return
        if (enabled) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        }
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun show(startExpanded: Boolean = false) {
        if (rootView != null) return
        isExpanded = startExpanded

        val bg = GradientDrawable().apply {
            setColor(COLOR_BG)
            cornerRadius = 22f
            setStroke(2, COLOR_BORDER)
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(24, 16, 24, 16)
        }

        // Top compact telemetry strip
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val crest = ImageView(context).apply {
            setImageResource(R.drawable.zephyrus_crest)
            contentDescription = "ZEPHYRUS HUD"
            layoutParams = LinearLayout.LayoutParams(42, 42).apply { rightMargin = 14 }
        }
        topRow.addView(crest)

        val micDot = TextView(context).apply {
            text = "●"
            textSize = 13f
            setTextColor(COLOR_ACCENT)
            setPadding(0, 0, 8, 0)
        }
        micIndicator = micDot
        topRow.addView(micDot)

        val status = TextView(context).apply {
            text = "LISTENING"
            setTextColor(COLOR_TEXT)
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 14, 0)
        }
        statusBadge = status
        topRow.addView(status)

        val elixir = TextView(context).apply {
            text = "--⚡"
            setTextColor(COLOR_ACCENT)
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setPadding(0, 0, 12, 0)
        }
        elixirView = elixir
        topRow.addView(elixir)

        val latency = TextView(context).apply {
            text = "--ms"
            setTextColor(COLOR_READY)
            textSize = 11f
            typeface = Typeface.MONOSPACE
        }
        latencyView = latency
        topRow.addView(latency)

        container.addView(topRow)

        val transcript = TextView(context).apply {
            text = "Ready for voice command"
            setTextColor(COLOR_MUTED)
            textSize = 11f
            maxLines = 2
            setPadding(0, 6, 0, 4)
        }
        transcriptView = transcript
        container.addView(transcript)

        // Expanded details section
        val expLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (isExpanded) View.VISIBLE else View.GONE
            setPadding(0, 4, 0, 6)
        }
        val hand = TextView(context).apply {
            text = "Hand: waiting for frame..."
            setTextColor(COLOR_READY)
            textSize = 11f
            typeface = Typeface.MONOSPACE
        }
        handView = hand
        expLayout.addView(hand)

        val warn = TextView(context).apply {
            text = ""
            setTextColor(COLOR_WARN)
            textSize = 10f
            visibility = View.GONE
            setPadding(0, 4, 0, 0)
        }
        warningView = warn
        expLayout.addView(warn)
        expandedPanel = expLayout
        container.addView(expLayout)

        // Accessible compact controls row
        val controls = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 4, 0, 0)
        }

        val btnMute = makeHudButton("Mute") {
            isMuted = !isMuted
            SentinelController.setManualPause(isMuted)
            muteBtn?.text = if (isMuted) "Unmute" else "Mute"
            statusBadge?.text = if (isMuted) "PAUSED" else "LISTENING"
        }
        muteBtn = btnMute
        controls.addView(btnMute)

        val btnExp = makeHudButton(if (isExpanded) "Compact" else "Expand") {
            isExpanded = !isExpanded
            expandedPanel?.visibility = if (isExpanded) View.VISIBLE else View.GONE
            expandBtn?.text = if (isExpanded) "Compact" else "Expand"
        }
        expandBtn = btnExp
        controls.addView(btnExp)

        val btnStop = makeHudButton("Stop", COLOR_ERROR) {
            SentinelController.emergencyStop()
        }
        controls.addView(btnStop)
        container.addView(controls)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 20
            y = 120
        }

        // Drag support on top header so user can keep HUD clear of any arena area
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        topRow.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = ev.rawX
                    touchY = ev.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (ev.rawX - touchX).toInt()
                    params.y = startY + (ev.rawY - touchY).toInt()
                    runCatching { windowManager.updateViewLayout(container, params) }
                    true
                }
                else -> false
            }
        }

        layoutParams = params
        rootView = container
        windowManager.addView(container, params)
        CommandRouter.overlay = this

        handler.removeCallbacks(refreshRunnable)
        handler.post(refreshRunnable)
        Log.i(TAG, "ZEPHYRUS floating HUD shown")
    }

    private fun makeHudButton(label: String, textColor: Int = COLOR_TEXT, onClick: () -> Unit): Button {
        return Button(context).apply {
            text = label
            textSize = 10f
            setTextColor(textColor)
            setBackgroundColor(0xFF1A1A20.toInt())
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            setPadding(18, 10, 18, 10)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = 8 }
            setOnClickListener { onClick() }
        }
    }

    private fun refreshLiveMetrics() {
        val svc = SpeechService.instance
        val vadActive = svc?.isVoiceActivityDetected == true
        micIndicator?.setTextColor(
            when {
                isMuted -> COLOR_WARN
                vadActive -> COLOR_READY
                svc?.isActivelyListening() == true -> COLOR_ACCENT
                else -> COLOR_MUTED
            }
        )
        statusBadge?.text = when {
            isMuted -> "PAUSED"
            vadActive -> "HEARING"
            svc?.isActivelyListening() == true -> "LISTENING"
            else -> "STANDBY"
        }

        val el = HandDetector.currentElixir
        elixirView?.text = if (el.status == "VALID") {
            "${el.integerValue}⚡ ${(el.confidence * 100).toInt()}%"
        } else {
            "--⚡"
        }

        val hud = CommandRouter.hudState.value
        latencyView?.text = hud.lastSpeechToActionMs?.let { "${it}ms" } ?: "--ms"
        if (hud.lastTranscript.isNotBlank()) {
            transcriptView?.text = "\"${hud.lastTranscript}\" · ${hud.commandStatus}"
        }

        val captureActive = ScreenCaptureService.instance?.isProjectionActive() == true
        warningView?.apply {
            if (!captureActive) {
                text = "Screen capture inactive — tap ZEPHYRUS to grant consent"
                visibility = View.VISIBLE
            } else {
                visibility = View.GONE
            }
        }
    }

    fun updateStatus(message: String) {
        handler.post {
            transcriptView?.text = message
        }
    }

    fun updateHandDisplay(hand: Map<Int, String>) {
        handler.post {
            val slots = (0..3).map { hand[it] ?: "?" }
            val next = hand[4] ?: "?"
            val pending = ZephyrusNative.getPendingQueueJson()
            val pendingTag = if (pending != "[]" && pending.length > 4) "\nQueue active" else ""
            handView?.text = "Hand: ${slots.joinToString(" | ")} · Next: $next$pendingTag"
        }
    }

    fun hide() {
        handler.removeCallbacks(refreshRunnable)
        rootView?.let {
            runCatching { windowManager.removeView(it) }
            rootView = null
            layoutParams = null
        }
        Log.i(TAG, "ZEPHYRUS floating HUD hidden")
    }
}
