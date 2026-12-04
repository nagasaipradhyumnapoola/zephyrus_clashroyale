package com.zephyrus.controller.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.zephyrus.controller.MainActivity
import com.zephyrus.controller.deck.DeckManager
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.ui.components.ZephyrusPanel
import com.zephyrus.controller.ui.components.ZephyrusSectionHeading
import com.zephyrus.controller.ui.theme.ZephyrusColors
import com.zephyrus.controller.ui.theme.ZephyrusSpacing
import com.zephyrus.controller.ui.theme.ZephyrusTypography

/**
 * Active 8-card deck viewer, tactical card inspector (via Rust KnowledgeBase), and deep-link importer.
 * Updating the deck automatically updates runtime Zipformer hotword biasing.
 */
@Composable
fun DeckScreen(activity: MainActivity) {
    val deck by activity.deckCards
    val warning by activity.deckModelWarning
    var deckInput by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }
    var selectedExplanation by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ZephyrusSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(ZephyrusSpacing.md)
    ) {
        Text(
            text = "Active Deck (${deck.size} cards)",
            style = ZephyrusTypography.Headline,
            color = ZephyrusColors.TextPrimary,
            modifier = Modifier.semantics { heading() }
        )

        if (!warning.isNullOrBlank()) {
            ZephyrusPanel(borderColor = ZephyrusColors.StatusWarning) {
                Text(
                    text = warning!!,
                    style = ZephyrusTypography.Body,
                    color = ZephyrusColors.StatusWarning,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        }

        ZephyrusPanel {
            ZephyrusSectionHeading("Deck Cards & Explanations")
            Spacer(modifier = Modifier.height(6.dp))
            deck.forEach { card ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget)
                        .clickable(onClickLabel = "Inspect ${card.name} card details") {
                            selectedExplanation = ZephyrusNative.explainCard(card.name)
                        }
                        .semantics(mergeDescendants = true) {}
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(card.name, style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
                        Text("${card.type} · ${card.rarity}", style = ZephyrusTypography.Caption, color = ZephyrusColors.TextSecondary)
                    }
                    Text("${card.elixir} elixir", style = ZephyrusTypography.Mono, color = ZephyrusColors.Accent)
                }
                HorizontalDivider(color = ZephyrusColors.BorderSubtle)
            }
        }

        if (!selectedExplanation.isNullOrBlank()) {
            ZephyrusPanel(borderColor = ZephyrusColors.Accent) {
                ZephyrusSectionHeading("Card Info", color = ZephyrusColors.Accent)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = selectedExplanation!!,
                    style = ZephyrusTypography.Body,
                    color = ZephyrusColors.TextPrimary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        }

        ZephyrusPanel {
            ZephyrusSectionHeading("Import Clash Royale Deck Link")
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = deckInput,
                onValueChange = { deckInput = it; importError = null },
                label = { Text("Deck link") },
                isError = importError != null,
                supportingText = { importError?.let { Text(it) } },
                placeholder = { Text("https://link.clashroyale.com/deck/en?deck=...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    val parsed = DeckManager.parseDeckFromText(deckInput)
                    if (!parsed.isNullOrEmpty()) {
                        activity.applyImportedDeck(parsed)
                        deckInput = ""
                        importError = null
                    } else {
                        importError = "Use a deck link containing exactly eight different supported card IDs."
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget),
                shape = RoundedCornerShape(ZephyrusSpacing.cornerRadius)
            ) {
                Text("Load Deck")
            }
        }
    }
}
