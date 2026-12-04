package com.zephyrus.controller.command

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.zephyrus.controller.accessibility.ZephyrusAccessibilityService
import com.zephyrus.controller.command.CommandParser.CommandTier
import com.zephyrus.controller.detection.HandDetector
import com.zephyrus.controller.overlay.OverlayManager
import com.zephyrus.controller.util.Coordinates

/**
 * Phase 1 local offline command router (no cloud APIs, no autopilot).
 * Replaced by the Rust-backed orchestration, validation, and verification engine in Phases 2-6.
 */
object CommandRouter {

    private const val TAG = "Zephyrus"

    var overlay: OverlayManager? = null

    var deckCards = listOf(
        "Knight", "Archers", "Minions", "Arrows",
        "Fireball", "Giant", "Musketeer", "Mini P.E.K.K.A"
    )

    @Volatile
    private var isBusy = false
    private val handler = Handler(Looper.getMainLooper())

    data class QueuedCommand(
        val card: String,
        val zone: String,
        val timestamp: Long = System.currentTimeMillis(),
        var lastAttemptMs: Long = 0L
    )

    private val commandQueue = mutableListOf<QueuedCommand>()
    private const val QUEUE_TIMEOUT_MS = 120_000L
    private const val QUEUE_RETRY_COOLDOWN_MS = 1500L

    fun handleTranscript(transcript: String, sttLatencyMs: Long) {
        val cleaned = CommandParser.cleanTranscript(transcript)
        if (cleaned.isBlank()) return

        if (cleaned == "cancel" || cleaned == "clear") {
            clearQueue()
            overlay?.updateStatus("Cancelled pending commands")
            return
        }

        if (isBusy) {
            Log.d(TAG, "Busy executing gesture — queuing '$cleaned'")
        }

        val segments = cleaned.split(" then ").map { it.trim() }.filter { it.isNotEmpty() }
        if (segments.isEmpty()) return

        val first = CommandParser.parse(segments.first(), deckCards)
        when (first.tier) {
            CommandTier.FAST, CommandTier.QUEUE -> {
                val zone = first.zone ?: "left_bridge"
                if (first.card.isNotBlank()) {
                    executeOrQueue(first.card, zone, sttLatencyMs, first.tier == CommandTier.QUEUE)
                }
            }
            CommandTier.IGNORE, CommandTier.SMART, CommandTier.TARGETING, CommandTier.CONDITIONAL -> {
                overlay?.updateStatus("Unrecognized or unsupported command: $cleaned")
            }
        }

        for (i in 1 until segments.size) {
            val next = CommandParser.parse(segments[i], deckCards)
            if (next.card.isNotBlank()) {
                val zone = next.zone ?: "left_bridge"
                enqueue(next.card, zone)
            }
        }
    }

    private fun executeOrQueue(card: String, zone: String, sttLatencyMs: Long, forceQueue: Boolean) {
        if (forceQueue) {
            enqueue(card, zone)
            return
        }
        val slot = HandDetector.cardToSlot[card]
        if (slot == null) {
            enqueue(card, zone)
            overlay?.updateStatus("Queued $card -> $zone (waiting for hand)")
            return
        }
        dispatchPlay(card, slot, zone, sttLatencyMs)
    }

    private fun dispatchPlay(card: String, slot: Int, zone: String, sttLatencyMs: Long) {
        val acc = ZephyrusAccessibilityService.instance
        if (acc == null) {
            overlay?.updateStatus("ERROR: Accessibility service unavailable")
            return
        }
        val slotPos = Coordinates.CARD_SLOTS.getOrNull(slot) ?: return
        val zonePos = Coordinates.ZONE_MAP[zone] ?: Coordinates.CENTER
        isBusy = true
        overlay?.setPassthrough(true)
        acc.playCard(slotPos.first, slotPos.second, zonePos.first, zonePos.second) { ok ->
            handler.post {
                overlay?.setPassthrough(false)
                isBusy = false
                if (ok) {
                    overlay?.updateStatus("PLAY: $card -> $zone (${sttLatencyMs}ms STT)")
                } else {
                    overlay?.updateStatus("ERROR: Gesture cancelled for $card")
                }
            }
        }
    }

    private fun enqueue(card: String, zone: String) {
        if (commandQueue.size >= 8) return
        commandQueue.add(QueuedCommand(card, zone))
    }

    fun checkQueue() {
        val now = System.currentTimeMillis()
        commandQueue.removeAll { now - it.timestamp > QUEUE_TIMEOUT_MS }
        val head = commandQueue.firstOrNull() ?: return
        if (isBusy) return
        if (now - head.lastAttemptMs < QUEUE_RETRY_COOLDOWN_MS) return
        val slot = HandDetector.cardToSlot[head.card] ?: return
        head.lastAttemptMs = now
        commandQueue.removeAt(0)
        dispatchPlay(head.card, slot, head.zone, 0L)
    }

    fun clearQueue() {
        commandQueue.clear()
    }

    fun invalidateSession() {
        commandQueue.clear()
        isBusy = false
    }

    fun getQueueDisplay(): String =
        commandQueue.joinToString("\n") { "${it.card} -> ${it.zone}" }
}
