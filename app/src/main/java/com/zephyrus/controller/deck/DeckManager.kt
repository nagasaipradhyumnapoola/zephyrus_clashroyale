package com.zephyrus.controller.deck

import android.content.Context
import android.content.res.AssetManager
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.Immutable
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.zephyrus.controller.command.CommandRouter
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.speech.SpeechService

object DeckManager {

    private const val TAG = "Zephyrus"
    private const val PREFS_NAME = "zephyrus_deck"
    private const val PREF_DECK_IDS = "deck_card_ids"
    const val DECK_HOTWORDS_FILE = "deck_hotwords.txt"

    /** Immutable Clash Royale card metadata loaded from bundled offline catalog. */
    @Immutable
    data class CardInfo(
        val id: Long,
        val name: String,
        val elixir: Int,
        val type: String,
        val key: String,
        val rarity: String = "",
        val description: String = ""
    )

    private data class RawCard(
        val id: Long = 0,
        val name: String = "",
        val elixir: Int = 0,
        val type: String = "",
        val key: String = "",
        val rarity: String = "",
        val description: String = "",
        val is_evolved: Boolean = false
    )

    private var cardDatabase: Map<Long, CardInfo>? = null

    var currentDeck: List<CardInfo> = emptyList()
        private set

    fun allCards(): List<CardInfo> = cardDatabase?.values?.toList().orEmpty()

    fun loadCardDatabase(assets: AssetManager) {
        if (cardDatabase != null) return
        try {
            val json = assets.open("card-data.json").bufferedReader().use { it.readText() }
            ZephyrusNative.loadCardDataJson(json)
            val listType = object : TypeToken<List<RawCard>>() {}.type
            val rawCards: List<RawCard> = Gson().fromJson(json, listType)

            cardDatabase = rawCards
                .filter { !it.is_evolved }
                .associate { raw ->
                    raw.id to CardInfo(
                        id = raw.id,
                        name = raw.name,
                        elixir = raw.elixir,
                        type = raw.type,
                        key = raw.key,
                        rarity = raw.rarity,
                        description = raw.description
                    )
                }
            Log.i(TAG, "DECK: Card database loaded: ${cardDatabase!!.size} cards")
        } catch (e: Exception) {
            Log.e(TAG, "DECK: Failed to load card database: ${e.message}", e)
            cardDatabase = emptyMap()
        }
    }

    fun parseDeckUrl(url: String): List<CardInfo>? {
        val db = cardDatabase ?: return null
        if (db.isEmpty()) return null
        return try {
            val uri = Uri.parse(url)
            val deckParam = uri.getQueryParameter("deck")
            if (deckParam.isNullOrBlank()) null else parseDeckParam(deckParam)
        } catch (e: Exception) {
            Log.e(TAG, "DECK: Failed to parse URL: ${e.message}", e)
            null
        }
    }

    fun parseDeckFromText(text: String): List<CardInfo>? {
        val deckPattern = Regex("""deck=([0-9;]+)""")
        val deckMatch = deckPattern.find(text) ?: return null
        return parseDeckParam(deckMatch.groupValues[1])
    }

    fun parseDeckParam(deckParam: String): List<CardInfo>? {
        val db = cardDatabase ?: return null
        if (db.isEmpty()) return null
        val parts = deckParam.split(";")
        if (parts.size != 8) return null
        val ids = parts.map { it.trim().toLongOrNull() ?: return null }
        if (ids.distinct().size != 8) return null
        return ids.map { db[it] ?: return null }
    }

    fun loadDefaultPracticeDeck(): List<CardInfo> {
        val db = cardDatabase ?: return emptyList()
        val defaultNames = setOf(
            "Knight", "Archers", "Minions", "Arrows",
            "Fireball", "Giant", "Musketeer", "Mini P.E.K.K.A"
        )
        return db.values.filter { it.name in defaultNames }.take(8)
    }

    fun setDeck(cards: List<CardInfo>, context: Context? = null) {
        currentDeck = cards
        CommandRouter.deckCards = cards.map { it.name }
        SpeechService.instance?.reloadHotwords()

        context?.let { writeDeckHotwords(it, cards) }
        context?.let { ctx ->
            try {
                val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val idsString = cards.joinToString(";") { it.id.toString() }
                prefs.edit().putString(PREF_DECK_IDS, idsString).apply()
            } catch (e: Exception) {
                Log.w(TAG, "DECK: Failed to save deck: ${e.message}")
            }
        }
    }

    private fun writeDeckHotwords(context: Context, cards: List<CardInfo>) {
        try {
            fun norm(s: String): String = s.lowercase().replace(Regex("""[^a-z0-9]"""), "")
            val deckNames = cards.map { it.name.uppercase() }.toSet()
            val deckNorms = cards.map { norm(it.name) }.toSet()

            val baseLines = context.assets.open("hotwords.txt")
                .bufferedReader().use { it.readLines() }

            val sb = StringBuilder()
            val seenNorms = mutableSetOf<String>()
            for (line in baseLines) {
                val trimmed = line.trim()
                if (trimmed.isBlank()) continue
                val colonIdx = trimmed.lastIndexOf(':')
                if (colonIdx < 0) {
                    sb.appendLine(trimmed)
                    continue
                }
                val word = trimmed.substring(0, colonIdx).trim()
                val wordNorm = norm(word)
                seenNorms.add(wordNorm)
                val weight = if (deckNorms.contains(wordNorm)) 6.0f else 1.0f
                sb.appendLine("$word :$weight")
            }

            for (deckName in deckNames) {
                if (!seenNorms.contains(norm(deckName))) {
                    sb.appendLine("$deckName :6.0")
                }
            }

            java.io.File(context.filesDir, DECK_HOTWORDS_FILE).writeText(sb.toString())
        } catch (e: Exception) {
            Log.w(TAG, "DECK: Failed to write deck hotwords: ${e.message}")
        }
    }

    fun loadSavedDeck(context: Context): Boolean {
        val db = cardDatabase ?: return false
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val idsString = prefs.getString(PREF_DECK_IDS, null) ?: return false
            val ids = idsString.split(";").mapNotNull { it.trim().toLongOrNull() }
            val cards = ids.mapNotNull { db[it] }
            if (cards.size >= 4) {
                setDeck(cards)
                return true
            }
        } catch (e: Exception) {
            Log.w(TAG, "DECK: Failed to load saved deck: ${e.message}")
        }
        return false
    }
}
