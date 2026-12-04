package com.zephyrus.controller.detection

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.zephyrus.controller.capture.ScreenCaptureService
import com.zephyrus.controller.nativecore.ZephyrusNative
import kotlinx.coroutines.*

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
    private var reusablePixels = IntArray(0)
    private var insetTop = 0
    private var insetBottom = 0

    fun setDisplayInsets(top: Int, bottom: Int) {
        insetTop = top.coerceAtLeast(0)
        insetBottom = bottom.coerceAtLeast(0)
    }

    fun startScanning(
        deckCards: List<String>,
        context: Context,
        onStateUpdated: ((Map<Int, String>) -> Unit)? = null
    ) {
        if (scanJob?.isActive == true) return
        CardClassifier.init(context)

        scanJob = scope.launch {
            var lastHand = emptyMap<Int, String>()
            while (isActive) {
                val frame = ScreenCaptureService.getLatestFrame()
                if (frame == null || frame.isRecycled) {
                    delay(SCAN_INTERVAL_MS)
                    continue
                }

                try {
                    val w = frame.width
                    val h = frame.height
                    val total = w * h
                    if (reusablePixels.size != total) {
                        reusablePixels = IntArray(total)
                    }
                    frame.getPixels(reusablePixels, 0, w, 0, 0, w, h)

                    val json = ZephyrusNative.processFrameJson(
                        argbPixels = reusablePixels,
                        width = w,
                        height = h,
                        insetTop = insetTop,
                        insetBottom = insetBottom,
                        deckCards = deckCards,
                        phase = "NORMAL_1X",
                        nowMs = SystemClock.elapsedRealtime()
                    )

                    val root = JsonParser.parseString(json).asJsonObject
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
                } catch (e: Exception) {
                    Log.w(TAG, "Vision scan warning: ${e.message}")
                }
                delay(SCAN_INTERVAL_MS)
            }
        }
    }

    fun stopScanning() {
        scanJob?.cancel()
        scanJob = null
        currentHand = emptyMap()
        currentElixir = ElixirObservation()
        inBattle = false
    }

    val isScanning: Boolean
        get() = scanJob?.isActive == true
}
