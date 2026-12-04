package com.zephyrus.controller.detection

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Immutable
import com.google.gson.JsonParser
import com.zephyrus.controller.capture.ScreenCaptureService
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.lifecycle.SentinelController
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.*

/** Immutable snapshot of live elixir bar estimation produced by Rust `ElixirEstimator`. */
@Immutable
data class ElixirObservation(
    val value: Float = 0f,
    val integerValue: Int = 0,
    val confidence: Float = 0f,
    val status: String = "UNAVAILABLE",
    val timestampMs: Long = 0L
)

/**
 * Selective delta vision scanner backed by Rust VisionPipeline (delta hashing,
 * live elixir estimation, and ORT card classification).
 */
object HandDetector {

    private const val TAG = "ZephyrusVision"
    private const val SCAN_INTERVAL_MS = 180L

    @Volatile
    var currentHand: Map<Int, String> = emptyMap()
        private set

    @Volatile
    var currentElixir: ElixirObservation = ElixirObservation()
        private set

    @Volatile
    var inBattle: Boolean = false
        private set

    @Volatile
    var lastVisionLatencyMs: Long = 0L
        private set

    val cardToSlot: Map<String, Int>
        get() = currentHand.filterKeys { it < 4 }.entries.associate { (slot, card) -> card to slot }

    val nextCard: String?
        get() = currentHand[4]

    private var scanJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val scanGeneration = AtomicLong(0L)
    private val stateLock = Any()
    private var insetTop = 0
    private var insetBottom = 0

    fun setDisplayInsets(top: Int, bottom: Int) {
        insetTop = top.coerceAtLeast(0)
        insetBottom = bottom.coerceAtLeast(0)
    }

    @Synchronized
    fun startScanning(
        deckCards: List<String>,
        context: Context,
        onStateUpdated: ((Map<Int, String>) -> Unit)? = null
    ) {
        if (scanJob?.isActive == true) return
        val sessionId = ZephyrusNative.currentSessionId()
        if (!isFrameSessionAllowed(sessionId)) return
        val generation = scanGeneration.incrementAndGet()
        scanJob = scope.launch {
            if (!isActive || !isFrameSessionAllowed(sessionId)) return@launch
            CardClassifier.init(context.applicationContext)
            if (!isActive || !isFrameSessionAllowed(sessionId) || !CardClassifier.isReady) return@launch
            var reusablePixels = IntArray(0)
            var lastFrameTimestampMs = 0L
            var lastHand = emptyMap<Int, String>()
            while (isActive) {
                if (!isFrameSessionAllowed(sessionId) || scanGeneration.get() != generation) break
                val frame = ScreenCaptureService.copyLatestFrame(reusablePixels)
                if (frame == null || frame.sessionId != sessionId || frame.capturedAtMs == lastFrameTimestampMs) {
                    delay(SCAN_INTERVAL_MS)
                    continue
                }

                try {
                    if (!isActive || !isFrameSessionAllowed(sessionId)) break
                    reusablePixels = frame.pixels
                    lastFrameTimestampMs = frame.capturedAtMs
                    val w = frame.width
                    val h = frame.height
                    val json = ZephyrusNative.processFrameJson(
                        argbPixels = reusablePixels,
                        width = w,
                        height = h,
                        insetTop = insetTop,
                        insetBottom = insetBottom,
                        deckCards = deckCards,
                        phase = "NORMAL_1X",
                        nowMs = frame.capturedAtMs,
                        sourceSessionId = frame.sessionId
                    )

                    if (!isActive || !isFrameSessionAllowed(sessionId) || scanGeneration.get() != generation) break
                    val root = JsonParser.parseString(json).asJsonObject
                    synchronized(stateLock) {
                        if (!isActive || !isFrameSessionAllowed(sessionId) || scanGeneration.get() != generation) return@synchronized
                        lastVisionLatencyMs = root.get("vision_latency_ms")?.asLong ?: 0L
                        val snap = root.getAsJsonObject("snapshot")
                        if (snap != null) {
                            inBattle = snap.get("in_battle")?.asBoolean ?: false
                            val handArr = snap.getAsJsonArray("hand")
                            val newHand = mutableMapOf<Int, String>()
                            if (handArr != null) {
                                for (i in 0 until handArr.size()) {
                                    val el = handArr.get(i)
                                    if (!el.isJsonNull) {
                                        val obj = el.asJsonObject
                                        val name = obj.get("card_name")?.asString
                                        if (!name.isNullOrBlank()) newHand[i] = name
                                    }
                                }
                            }
                            val nextObj = snap.get("next_card")
                            if (nextObj != null && !nextObj.isJsonNull) {
                                val name = nextObj.asJsonObject.get("card_name")?.asString
                                if (!name.isNullOrBlank()) newHand[4] = name
                            }
                            currentHand = newHand.toMap()

                            val elixirObj = snap.getAsJsonObject("elixir")
                            if (elixirObj != null) {
                                currentElixir = ElixirObservation(
                                    value = elixirObj.get("value")?.asFloat ?: 0f,
                                    integerValue = elixirObj.get("integer_value")?.asInt ?: 0,
                                    confidence = elixirObj.get("confidence")?.asFloat ?: 0f,
                                    status = elixirObj.get("status")?.asString ?: "UNAVAILABLE",
                                    timestampMs = elixirObj.get("timestamp_ms")?.asLong ?: 0L
                                )
                            }

                            if (currentHand != lastHand) {
                                lastHand = currentHand
                                onStateUpdated?.invoke(currentHand)
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Vision scan warning: ${e.message}")
                }
                delay(SCAN_INTERVAL_MS)
            }
        }
    }

    @Synchronized
    fun stopScanning() {
        scanGeneration.incrementAndGet()
        scanJob?.cancel()
        scanJob = null
        synchronized(stateLock) {
            currentHand = emptyMap()
            currentElixir = ElixirObservation()
            inBattle = false
            lastVisionLatencyMs = 0L
        }
    }

    private fun isFrameSessionAllowed(sessionId: Long): Boolean =
        ZephyrusNative.isSessionEligible(sessionId) && !ScreenCaptureService.isPaused &&
            SentinelController.snapshot.value.foregroundPackage == SentinelController.CLASH_ROYALE_PACKAGE &&
            !SentinelController.snapshot.value.practiceMode

    val isScanning: Boolean
        get() = scanJob?.isActive == true
}
