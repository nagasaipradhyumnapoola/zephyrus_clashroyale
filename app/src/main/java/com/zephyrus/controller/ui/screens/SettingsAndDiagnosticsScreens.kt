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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.zephyrus.controller.command.CommandRouter
import com.zephyrus.controller.data.GestureMode
import com.zephyrus.controller.data.SettingsRepository
import com.zephyrus.controller.data.ZephyrusSettings
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.ui.components.MetricRow
import com.zephyrus.controller.ui.components.ZephyrusPanel
import com.zephyrus.controller.ui.theme.ZephyrusColors
import com.zephyrus.controller.ui.theme.ZephyrusSpacing
import com.zephyrus.controller.ui.theme.ZephyrusTypography
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(settingsRepo: SettingsRepository) {
    val settings by settingsRepo.settingsFlow.collectAsStateWithLifecycle(initialValue = ZephyrusSettings())
    val scope = rememberCoroutineScope()
    var showLicenses by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val notices = remember { context.assets.open("THIRD_PARTY_NOTICES.txt").bufferedReader().use { it.readText() } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ZephyrusSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(ZephyrusSpacing.md)
    ) {
        Text("Settings & Privacy", style = ZephyrusTypography.Headline, color = ZephyrusColors.TextPrimary)

        ZephyrusPanel {
            Text("Hands-Free Gesture Mode", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            GestureMode.entries.forEach { gm ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget)
                        .clickable {
                            CommandRouter.gestureMode = gm
                            scope.launch { settingsRepo.setGestureMode(gm) }
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = settings.gestureMode == gm,
                        onClick = {
                            CommandRouter.gestureMode = gm
                            scope.launch { settingsRepo.setGestureMode(gm) }
                        }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(gm.label, style = ZephyrusTypography.Body, color = ZephyrusColors.TextPrimary)
                }
            }
        }

        ZephyrusPanel {
            Text("Overlay & Developer", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Start HUD in Compact Mode", style = ZephyrusTypography.Body, color = ZephyrusColors.TextPrimary)
                Switch(
                    checked = settings.overlayCompactDefault,
                    onCheckedChange = { scope.launch { settingsRepo.setOverlayCompactDefault(it) } }
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Developer Diagnostics Tab", style = ZephyrusTypography.Body, color = ZephyrusColors.TextPrimary)
                Switch(
                    checked = settings.developerDiagnosticsEnabled,
                    onCheckedChange = { scope.launch { settingsRepo.setDeveloperDiagnostics(it) } }
                )
            }
        }

        ZephyrusPanel {
            Text("Privacy Commitments", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            MetricRow("Network Permission", "None (100% offline)")
            MetricRow("Cloud AI / Telemetry", "Zero external requests")
            MetricRow("Audio / Screen Storage", "In-memory only, never saved")
            MetricRow("App Scope", "Clash Royale or explicit Practice")
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ZephyrusSpacing.sm)) {
            OutlinedButton(
                onClick = { showLicenses = true },
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget),
                shape = RoundedCornerShape(ZephyrusSpacing.cornerRadius)
            ) {
                Text("Open-Source Licenses")
            }
            OutlinedButton(
                onClick = { scope.launch { settingsRepo.resetAll() } },
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget),
                shape = RoundedCornerShape(ZephyrusSpacing.cornerRadius)
            ) {
                Text("Reset Preferences")
            }
        }
    }

    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            confirmButton = {
                TextButton(onClick = { showLicenses = false }) { Text("Close") }
            },
            title = { Text("Licenses & Attribution") },
            text = {
                Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                Text(notices, style = ZephyrusTypography.Body)
                Text(
                    "ZEPHYRUS is built on an MIT-licensed open-source foundation (Copyright (c) 2026 Yoyo Studios).\n\n" +
                        "Third-party components:\n" +
                        "· sherpa-onnx & Zipformer English (Apache-2.0)\n" +
                        "· ONNX Runtime (MIT)\n" +
                        "· Silero VAD (MIT)\n" +
                        "· cr-api-data Card Metadata (MIT)\n" +
                        "· Jetpack Compose & AndroidX (Apache-2.0)\n" +
                        "· Rust std, jni, serde, serde_json (MIT / Apache-2.0)",
                    style = ZephyrusTypography.Body
                )
                }
            }
        )
    }
}

@Composable
fun DiagnosticsScreen() {
    val clipboard = LocalClipboardManager.current
    var healthJson by remember { mutableStateOf(ZephyrusNative.getHealthJson()) }
    var lastFixtureOut by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ZephyrusSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(ZephyrusSpacing.md)
    ) {
        Text("Developer Diagnostics", style = ZephyrusTypography.Headline, color = ZephyrusColors.Accent)

        ZephyrusPanel {
            Text("Deterministic Fixture Playback", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = {
                    val samples = listOf(
                        "Play Knight on the left.",
                        "Drop Valkyrie in the middle, then Fireball the right bridge.",
                        "What cards do I have?",
                        "How much elixir do I have?",
                        "Cancel"
                    )
                    val results = samples.map { phrase ->
                        val parsed = ZephyrusNative.parseTranscriptJson(phrase, CommandRouter.deckCards)
                        "$phrase => $parsed"
                    }
                    lastFixtureOut = results.joinToString("\n\n")
                    healthJson = ZephyrusNative.getHealthJson()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget)
            ) {
                Text("Run 5-Sample Rust NLU Fixture")
            }
            if (lastFixtureOut.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(lastFixtureOut, style = ZephyrusTypography.Mono, color = ZephyrusColors.TextSecondary)
            }
        }

        ZephyrusPanel {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Rust Engine Snapshot", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
                Row {
                    TextButton(onClick = { healthJson = ZephyrusNative.getHealthJson() }) { Text("Refresh") }
                    TextButton(onClick = { clipboard.setText(AnnotatedString(healthJson)) }) { Text("Copy") }
                }
            }
            Text(healthJson, style = ZephyrusTypography.Mono, color = ZephyrusColors.TextSecondary)
        }
    }
}
