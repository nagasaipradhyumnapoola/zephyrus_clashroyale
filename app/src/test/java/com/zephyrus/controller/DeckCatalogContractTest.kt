package com.zephyrus.controller

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pure JVM contract verification for bundled offline card metadata, PS-AI-01 scenario cards
 * (`Valkyrie`, `Fireball`, `Knight`, etc.), and ONNX vision classifier labels.
 */
class DeckCatalogContractTest {

    private fun resolveAssetFile(name: String): File {
        val candidates = listOf(
            File("src/main/assets/$name"),
            File("app/src/main/assets/$name")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate asset $name from ${File(".").absolutePath}")
    }

    @Test
    fun bundledCardDatabaseSupportsAllDefaultAndScenarioCards() {
        val raw = resolveAssetFile("card-data.json").readText()
        val array = JsonParser.parseString(raw).asJsonArray
        assertTrue("Expected >= 100 cards in bundled database", array.size() >= 100)

        val byName = mutableMapOf<String, Int>()
        array.forEach { el ->
            val obj = el.asJsonObject
            if (!obj.get("is_evolved").asBoolean) {
                byName[obj.get("name").asString] = obj.get("elixir").asInt
            }
        }

        // PS-AI-01 scenario cards + default practice deck
        val requiredCosts = mapOf(
            "Valkyrie" to 4,
            "Fireball" to 4,
            "Knight" to 3,
            "Archers" to 3,
            "Minions" to 3,
            "Arrows" to 3,
            "Giant" to 5,
            "Musketeer" to 4,
            "Mini P.E.K.K.A" to 4
        )
        requiredCosts.forEach { (card, expectedCost) ->
            assertEquals("Unexpected elixir cost for $card", expectedCost, byName[card])
        }
    }

    @Test
    fun cardClassifierLabelsMatchExpectedOutputDimension() {
        val raw = resolveAssetFile("card_classes.json").readText()
        val obj = JsonParser.parseString(raw).asJsonObject
        assertEquals("ONNX classifier exports 103 output logits", 103, obj.size())
        val uniqueValues = obj.entrySet().map { it.value.asString }.toSet()
        assertTrue("Unique card class keys should cover >= 100 cards", uniqueValues.size >= 100)
        assertTrue(uniqueValues.contains("valkyrie"))
        assertTrue(uniqueValues.contains("fireball"))
        assertTrue(uniqueValues.contains("knight"))
    }
}
