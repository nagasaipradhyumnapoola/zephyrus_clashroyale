package com.zephyrus.controller.detection

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.zephyrus.controller.deck.DeckManager
import com.zephyrus.controller.nativecore.ZephyrusNative
import java.io.File

/**
 * Consolidated ONNX Runtime card classifier backed by Rust VisionPipeline
 * and the shared libonnxruntime.so binary (zero PyTorch Mobile dependency).
 */
object CardClassifier {

    private const val TAG = "ZephyrusVision"
    private const val MODEL_ASSET = "card_classifier.onnx"
    private const val CLASSES_ASSET = "card_classes.json"

    private var idx2key: Map<Int, String> = emptyMap()

    @Volatile
    var isReady: Boolean = false
        private set

    fun supportedKeys(): Set<String> = idx2key.values.toSet()

    fun unsupportedDeckCards(deck: List<DeckManager.CardInfo>): List<DeckManager.CardInfo> {
        if (idx2key.isEmpty()) return deck
        val supported = supportedKeys()
        return deck.filter { it.key !in supported }
    }

    fun init(context: Context) {
        if (isReady) return
        try {
            runCatching { System.loadLibrary("onnxruntime") }

            val classesJson = context.assets.open(CLASSES_ASSET).bufferedReader().use { it.readText() }
            val mapType = object : TypeToken<Map<String, String>>() {}.type
            val rawMap: Map<String, String> = Gson().fromJson(classesJson, mapType)
            idx2key = rawMap.mapKeys { it.key.toInt() }

            val modelFile = File(context.filesDir, MODEL_ASSET)
            if (!modelFile.exists() || modelFile.length() == 0L) {
                context.assets.open(MODEL_ASSET).use { input ->
                    modelFile.outputStream().use { output -> input.copyTo(output) }
                }
            }

            val count = ZephyrusNative.initVision(modelFile.absolutePath, classesJson)
            isReady = count > 0
            Log.i(TAG, "Initialized consolidated ONNX card classifier ($count classes, ready=$isReady)")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize ONNX vision classifier: ${e.message}", e)
            isReady = false
        }
    }
}
