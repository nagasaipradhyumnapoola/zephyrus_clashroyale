package com.zephyrus.controller.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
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
import com.zephyrus.controller.speech.SpeechService

class OverlayManager(private val context: Context) {

    companion object {
        private const val TAG = "Zephyrus"
        private const val COLOR_BG = 0xE609090B.toInt()
        private const val COLOR_ACCENT = 0xFF38BDF8.toInt()
        private const val COLOR_READY = 0xFF34D399.toInt()
        private const val COLOR_ERROR = 0xFFF87171.toInt()
    }

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var overlayView: View? = null
    private var statusText: TextView? = null
    private var handText: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private val handler = Handler(Looper.getMainLooper())

    private var minimizedView: View? = null
    private var isMinimized = false

    private val queueCheckRunnable = object : Runnable {
        override fun run() {
            CommandRouter.checkQueue()
            handler.postDelayed(this, 1000)
        }
    }

    fun setPassthrough(enabled: Boolean) {
        val params = layoutParams ?: return
        val view = overlayView ?: return
        if (enabled) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        }
        try {
            windowManager.updateViewLayout(view, params)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update overlay passthrough: ${e.message}")
        }
    }

    fun show() {
        if (overlayView != null) return

        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COLOR_BG)
            setPadding(24, 16, 24, 16)
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val crest = ImageView(context).apply {
            setImageResource(R.drawable.zephyrus_crest)
            layoutParams = LinearLayout.LayoutParams(36, 36).apply { rightMargin = 12 }
        }
        headerRow.addView(crest)

        val title = TextView(context).apply {
            text = "ZEPHYRUS"
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.12f
        }
        headerRow.addView(title)
        layout.addView(headerRow)

        val status = TextView(context).apply {
            text = "Standby"
            setTextColor(COLOR_ACCENT)
            textSize = 12f
            setPadding(0, 6, 0, 2)
            maxLines = 2
        }
        statusText = status
        layout.addView(status)

        val handDisplay = TextView(context).apply {
            text = ""
            setTextColor(COLOR_READY)
            textSize = 11f
            maxLines = 3
        }
        handText = handDisplay
        layout.addView(handDisplay)

        val buttonRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 8, 0, 0)
        }

        var isListening = false
        val btnListen = Button(context).apply {
            text = "Listen"
            textSize = 11f
            minWidth = 0; minimumWidth = 0
            minHeight = 0; minimumHeight = 0
            setPadding(16, 6, 16, 6)
            setOnClickListener {
                val svc = SpeechService.instance
                if (svc == null) {
                    updateStatus("ERROR: Speech service inactive")
                    return@setOnClickListener
                }
                if (!isListening) {
                    svc.onTranscript = { text, latencyMs ->
                        CommandRouter.handleTranscript(text, latencyMs)
                    }
                    svc.startListening()
                    text = "Mute"
                    isListening = true
                    updateStatus("Listening")
                } else {
                    svc.stopListening()
                    text = "Listen"
                    isListening = false
                    updateStatus("Muted")
                }
            }
        }
        buttonRow.addView(btnListen)

        val btnMinimize = Button(context).apply {
            text = "Compact"
            textSize = 11f
            minWidth = 0; minimumWidth = 0
            minHeight = 0; minimumHeight = 0
            setPadding(16, 6, 16, 6)
            setOnClickListener { minimize() }
        }
        buttonRow.addView(btnMinimize)

        val btnClose = Button(context).apply {
            text = "Stop"
            textSize = 11f
            minWidth = 0; minimumWidth = 0
            minHeight = 0; minimumHeight = 0
            setPadding(16, 6, 16, 6)
            setOnClickListener { hide() }
        }
        buttonRow.addView(btnClose)
        layout.addView(buttonRow)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 140
        }

        layoutParams = params
        overlayView = layout
        windowManager.addView(layout, params)
        CommandRouter.overlay = this

        if (!HandDetector.isScanning && ScreenCaptureService.instance != null) {
            HandDetector.startScanning(CommandRouter.deckCards, context) { hand ->
                handler.post {
                    updateHandDisplay(hand)
                    CommandRouter.checkQueue()
                }
            }
        }

        handler.removeCallbacks(queueCheckRunnable)
        handler.postDelayed(queueCheckRunnable, 1000)
    }

    private fun minimize() {
        if (isMinimized) return
        overlayView?.visibility = View.GONE
        val badge = ImageView(context).apply {
            setImageResource(R.drawable.zephyrus_crest)
            setBackgroundColor(COLOR_BG)
            setPadding(14, 14, 14, 14)
            contentDescription = "Expand ZEPHYRUS overlay"
            setOnClickListener { maximize() }
        }
        val miniParams = WindowManager.LayoutParams(
            88,
            88,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 12
            y = 140
        }
        minimizedView = badge
        windowManager.addView(badge, miniParams)
        isMinimized = true
    }

    private fun maximize() {
        if (!isMinimized) return
        minimizedView?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        minimizedView = null
        overlayView?.visibility = View.VISIBLE
        isMinimized = false
    }

    fun hide() {
        handler.removeCallbacks(queueCheckRunnable)
        HandDetector.stopScanning()
        CommandRouter.clearQueue()
        minimizedView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
            minimizedView = null
        }
        isMinimized = false
        overlayView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
            overlayView = null
            statusText = null
            handText = null
            layoutParams = null
        }
    }

    fun updateStatus(message: String) {
        val color = when {
            message.startsWith("PLAY:") -> COLOR_READY
            message.startsWith("ERROR") -> COLOR_ERROR
            else -> COLOR_ACCENT
        }
        statusText?.setTextColor(color)
        statusText?.text = message
    }

    fun updateHandDisplay(hand: Map<Int, String>) {
        val slots = (0..3).map { hand[it] ?: "?" }
        val next = hand[4] ?: "?"
        val queueInfo = CommandRouter.getQueueDisplay()
        val sb = StringBuilder("Hand: ${slots.joinToString(" | ")} | Next: $next")
        if (queueInfo.isNotEmpty()) sb.append("\nQueue: $queueInfo")
        handText?.text = sb.toString()
    }
}
