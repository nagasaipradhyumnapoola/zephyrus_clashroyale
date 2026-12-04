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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zephyrus.controller.command.CommandRouter
import com.zephyrus.controller.data.GestureMode
import com.zephyrus.controller.data.SettingsRepository
import com.zephyrus.controller.data.ZephyrusSettings
import com.zephyrus.controller.ui.components.MetricRow
import com.zephyrus.controller.ui.components.ZephyrusPanel
import com.zephyrus.controller.ui.components.ZephyrusSectionHeading
import com.zephyrus.controller.ui.theme.ZephyrusColors
import com.zephyrus.controller.ui.theme.ZephyrusSpacing
import com.zephyrus.controller.ui.theme.ZephyrusTypography
import kotlinx.coroutines.launch

/**
 * Gesture mode preferences, HUD behavior, explicit local-only privacy commitments, and notices.
 */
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
        Text(
            text = "Settings & Privacy",
            style = ZephyrusTypography.Headline,
            color = ZephyrusColors.TextPrimary,
            modifier = Modifier.semantics { heading() }
        )

        ZephyrusPanel {
            ZephyrusSectionHeading("Hands-Free Gesture Mode")
            Spacer(modifier = Modifier.height(6.dp))
            GestureMode.entries.forEach { gm ->
                val selected = settings.gestureMode == gm
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget)
                        .clickable(
                            role = Role.RadioButton,
                            onClickLabel = "Select ${gm.label}"
                        ) {
                            CommandRouter.gestureMode = gm
                            scope.launch { settingsRepo.setGestureMode(gm) }
                        }
                        .semantics(mergeDescendants = true) {
                            stateDescription = if (selected) "Selected" else "Not selected"
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selected, onClick = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(gm.label, style = ZephyrusTypography.Body, color = ZephyrusColors.TextPrimary)
                }
            }
        }

        ZephyrusPanel {
            ZephyrusSectionHeading("Overlay & Developer")
            AccessibleSettingSwitchRow(
                label = "Start HUD in Compact Mode",
                checked = settings.overlayCompactDefault,
                onToggle = { next -> scope.launch { settingsRepo.setOverlayCompactDefault(next) } }
            )
            AccessibleSettingSwitchRow(
                label = "Developer Diagnostics Tab",
                checked = settings.developerDiagnosticsEnabled,
                onToggle = { next -> scope.launch { settingsRepo.setDeveloperDiagnostics(next) } }
            )
        }

        ZephyrusPanel {
            ZephyrusSectionHeading("Privacy Commitments")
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
                TextButton(
                    onClick = { showLicenses = false },
                    modifier = Modifier.defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget)
                ) {
                    Text("Close")
                }
            },
            title = { Text("Licenses & Attribution") },
            text = {
                Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                    Text(notices, style = ZephyrusTypography.Body)
                    Text(
                        "ZEPHYRUS extends an MIT-licensed open-source baseline (Copyright (c) 2026 Yoyo Studios).\n\n" +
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
private fun AccessibleSettingSwitchRow(
    label: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget)
            .clickable(role = Role.Switch, onClickLabel = "Toggle $label") { onToggle(!checked) }
            .semantics(mergeDescendants = true) {
                stateDescription = if (checked) "Enabled" else "Disabled"
            },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = ZephyrusTypography.Body, color = ZephyrusColors.TextPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}
