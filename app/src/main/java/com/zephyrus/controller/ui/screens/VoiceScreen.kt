package com.zephyrus.controller.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zephyrus.controller.data.FeedbackMode
import com.zephyrus.controller.data.SettingsRepository
import com.zephyrus.controller.data.ZephyrusSettings
import com.zephyrus.controller.speech.EchoSpeechManager
import com.zephyrus.controller.speech.SpeechService
import com.zephyrus.controller.ui.components.ReadinessBadge
import com.zephyrus.controller.ui.components.ZephyrusPanel
import com.zephyrus.controller.ui.components.ZephyrusSectionHeading
import com.zephyrus.controller.ui.theme.ZephyrusColors
import com.zephyrus.controller.ui.theme.ZephyrusSpacing
import com.zephyrus.controller.ui.theme.ZephyrusTypography
import kotlinx.coroutines.launch

/**
 * Offline speech feedback and VAD calibration screen.
 * Configures system TTS voice output mode, rate/pitch/volume, and Silero VAD threshold.
 */
@Composable
fun VoiceScreen(settingsRepo: SettingsRepository) {
    val context = LocalContext.current
    val settings by settingsRepo.settingsFlow.collectAsStateWithLifecycle(initialValue = ZephyrusSettings())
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
        Text(
            text = "Voice & Audio",
            style = ZephyrusTypography.Headline,
            color = ZephyrusColors.TextPrimary,
            modifier = Modifier.semantics { heading() }
        )

        ZephyrusPanel {
            ZephyrusSectionHeading("Feedback Mode")
            Spacer(modifier = Modifier.height(ZephyrusSpacing.sm))
            FeedbackMode.entries.forEach { mode ->
                val selected = settings.feedbackMode == mode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget)
                        .clickable(
                            role = Role.RadioButton,
                            onClickLabel = "Select ${mode.label} feedback mode"
                        ) {
                            scope.launch { settingsRepo.setFeedbackMode(mode) }
                        }
                        .semantics(mergeDescendants = true) {
                            stateDescription = if (selected) "Selected" else "Not selected"
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = null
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
                ZephyrusSectionHeading("Offline Speech Output")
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget)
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { contentDescription = "$label: $display" },
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = ZephyrusTypography.Body, color = ZephyrusColors.TextSecondary)
            Text(display, style = ZephyrusTypography.Mono, color = ZephyrusColors.Accent)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.semantics {
                contentDescription = label
                stateDescription = display
            }
        )
    }
}
