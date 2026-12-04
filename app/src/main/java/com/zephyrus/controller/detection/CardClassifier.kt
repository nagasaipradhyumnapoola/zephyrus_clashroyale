package com.zephyrus.controller.detection

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.zephyrus.controller.deck.DeckManager

/**
 * On-device card classifier interface (Phase 1 namespace scaffold;
 * consolidated onto ONNX Runtime in Phase 5).
 */
object CardClassifier {

    private const val TAG = "Zephyrus"
    private const val CLASSES_ASSET = "card_classes.json"

    private var idx2key: Map<Int, String> = emptyMap()

    val isReady: Boolean get() = idx2key.isNotEmpty()

    fun supportedKeys(): Set<String> = idx2key.values.toSet()

    fun unsupportedDeckCards(deck: List<DeckManager.CardInfo>): List<DeckManager.CardInfo> {
        if (idx2key.isEmpty()) return deck
        val supported = supportedKeys()
        return deck.filter { it.key !in supported }
    }

    fun init(context: Context) {
        if (idx2key.isNotEmpty()) return
        try {
            val json = context.assets.open(CLASSES_ASSET).bufferedReader().use { it.readText() }
            val mapType = object : TypeToken<Map<String, String>>() {}.type
            val rawMap: Map<String, String> = Gson().fromJson(json, mapType)
            idx2key = rawMap.mapKeys { it.key.toInt() }
            Log.i(TAG, "CARD-ML: Loaded ${idx2key.size} supported card classes")
        } catch (e: Exception) {
            Log.e(TAG, "CARD-ML: Failed to load card classes: ${e.message}", e)
            idx2key = emptyMap()
        }
    }

    fun classifyHand(frame: Bitmap, deckCards: List<String>): Map<Int, String> {
        // Phase 5 connects ONNX Runtime inference here via ZephyrusNative / ORT session.
        return emptyMap()
    }
}
