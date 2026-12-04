package com.zephyrus.controller.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zephyrus.controller.MainActivity
import com.zephyrus.controller.data.FeedbackMode
import com.zephyrus.controller.data.SettingsRepository
import com.zephyrus.controller.deck.DeckManager
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.speech.EchoPriority
import com.zephyrus.controller.speech.EchoSpeechManager
import com.zephyrus.controller.speech.SpeechService
import com.zephyrus.controller.ui.components.ReadinessBadge
import com.zephyrus.controller.ui.components.ZephyrusPanel
import com.zephyrus.controller.ui.theme.ZephyrusColors
import com.zephyrus.controller.ui.theme.ZephyrusSpacing
import com.zephyrus.controller.ui.theme.ZephyrusTypography
import kotlinx.coroutines.launch

@Composable
fun VoiceScreen(settingsRepo: SettingsRepository) {
    val context = LocalContext.current
    val settings by settingsRepo.settingsFlow.collectAsStateWithLifecycle(initialValue = com.zephyrus.controller.data.ZephyrusSettings())
    val hasOffline by EchoSpeechManager.hasOfflineVoice.collectAsStateWithLifecycle()
    val offlineVoices by EchoSpeechManager.offlineVoiceNames.collectAsStateWithLifecycle()
    val selectedVoice by EchoSpeechManager.selectedVoiceName.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ZephyrusSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(ZephyrusSpacing.md)
    ) {
        Text("Voice & Audio", style = ZephyrusTypography.Headline, color = ZephyrusColors.TextPrimary)

        ZephyrusPanel {
            Text("Feedback Mode", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
            Spacer(modifier = Modifier.height(ZephyrusSpacing.sm))
            FeedbackMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget)
                        .clickable {
                            scope.launch { settingsRepo.setFeedbackMode(mode) }
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = settings.feedbackMode == mode,
                        onClick = { scope.launch { settingsRepo.setFeedbackMode(mode) } }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(mode.label, style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
                        Text(mode.summary, style = ZephyrusTypography.Caption, color = ZephyrusColors.TextSecondary)
                    }
                }
            }
        }

        ZephyrusPanel {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Offline Speech Output", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
                ReadinessBadge(ok = hasOffline, okText = "OFFLINE READY", missingText = "NO OFFLINE VOICE")
            }
            Spacer(modifier = Modifier.height(ZephyrusSpacing.sm))
            if (!hasOffline) {
                Text(
                    "Install an offline English voice in Android TTS settings for spoken confirmations.",
                    style = ZephyrusTypography.Caption,
                    color = ZephyrusColors.StatusWarning
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { EchoSpeechManager.openInstallTtsVoices(context) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open Android Voice Installer")
                }
            } else {
                Text(
                    "Selected voice: ${selectedVoice ?: "Default English"} (${offlineVoices.size} offline available)",
                    style = ZephyrusTypography.Caption,
                    color = ZephyrusColors.TextSecondary
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            SliderControl("Speech Rate", settings.speechRate, 0.6f..1.8f, "${"%.2f".format(settings.speechRate)}x") { r ->
                scope.launch { settingsRepo.setSpeechParams(r, settings.speechPitch, settings.speechVolume) }
            }
            SliderControl("Pitch", settings.speechPitch, 0.6f..1.6f, "${"%.2f".format(settings.speechPitch)}") { p ->
                scope.launch { settingsRepo.setSpeechParams(settings.speechRate, p, settings.speechVolume) }
            }
            SliderControl("Volume", settings.speechVolume, 0.0f..1.0f, "${(settings.speechVolume * 100).toInt()}%") { v ->
                scope.launch { settingsRepo.setSpeechParams(settings.speechRate, settings.speechPitch, v) }
            }
            SliderControl("Mic VAD Threshold", settings.micSensitivity, 0.2f..0.85f, "${"%.2f".format(settings.micSensitivity)}") { t ->
                SpeechService.vadThreshold = t
                scope.launch { settingsRepo.setMicSensitivity(t) }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Spoken feedback is available during an active game session or explicitly enabled Practice Arena voice session.",
                style = ZephyrusTypography.Caption,
                color = ZephyrusColors.TextSecondary
            )
        }
    }
}

@Composable
private fun SliderControl(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = ZephyrusTypography.Body, color = ZephyrusColors.TextSecondary)
            Text(display, style = ZephyrusTypography.Mono, color = ZephyrusColors.Accent)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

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
        Text("Active Deck (${deck.size} cards)", style = ZephyrusTypography.Headline, color = ZephyrusColors.TextPrimary)

        if (!warning.isNullOrBlank()) {
            ZephyrusPanel(borderColor = ZephyrusColors.StatusWarning) {
                Text(warning!!, style = ZephyrusTypography.Body, color = ZephyrusColors.StatusWarning)
            }
        }

        ZephyrusPanel {
            Text("Deck Cards & Explanations", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            deck.forEach { card ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable {
                            selectedExplanation = ZephyrusNative.explainCard(card.name)
                        }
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
                Text("Card Info", style = ZephyrusTypography.Title, color = ZephyrusColors.Accent)
                Spacer(modifier = Modifier.height(4.dp))
                Text(selectedExplanation!!, style = ZephyrusTypography.Body, color = ZephyrusColors.TextPrimary)
            }
        }

        ZephyrusPanel {
            Text("Import Clash Royale Deck Link", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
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
