package com.zephyrus.controller.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.zephyrus.controller.command.CommandRouter
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.ui.components.ZephyrusPanel
import com.zephyrus.controller.ui.components.ZephyrusSectionHeading
import com.zephyrus.controller.ui.theme.ZephyrusColors
import com.zephyrus.controller.ui.theme.ZephyrusSpacing
import com.zephyrus.controller.ui.theme.ZephyrusTypography

/**
 * Developer NLU fixture runner and raw Rust health JSON snapshot inspector.
 * Never activates microphone or live game control.
 */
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
        Text(
            text = "Developer Diagnostics",
            style = ZephyrusTypography.Headline,
            color = ZephyrusColors.Accent,
            modifier = Modifier.semantics { heading() }
        )

        ZephyrusPanel {
            ZephyrusSectionHeading("Deterministic Fixture Playback")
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
                Text(
                    text = lastFixtureOut,
                    style = ZephyrusTypography.Mono,
                    color = ZephyrusColors.TextSecondary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        }

        ZephyrusPanel {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ZephyrusSectionHeading("Rust Engine Snapshot")
                Row {
                    TextButton(
                        onClick = { healthJson = ZephyrusNative.getHealthJson() },
                        modifier = Modifier.defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget)
                    ) {
                        Text("Refresh")
                    }
                    TextButton(
                        onClick = { clipboard.setText(AnnotatedString(healthJson)) },
                        modifier = Modifier.defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget)
                    ) {
                        Text("Copy")
                    }
                }
            }
            Text(healthJson, style = ZephyrusTypography.Mono, color = ZephyrusColors.TextSecondary)
        }
    }
}
