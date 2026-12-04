package com.zephyrus.controller.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.zephyrus.controller.MainActivity
import com.zephyrus.controller.lifecycle.SentinelController
import com.zephyrus.controller.R
import com.zephyrus.controller.speech.EchoSpeechManager
import com.zephyrus.controller.ui.components.MetricRow
import com.zephyrus.controller.ui.components.ReadinessBadge
import com.zephyrus.controller.ui.components.ZephyrusMasterTogglePanel
import com.zephyrus.controller.ui.components.ZephyrusPanel
import com.zephyrus.controller.ui.theme.ZephyrusColors
import com.zephyrus.controller.ui.theme.ZephyrusSpacing
import com.zephyrus.controller.ui.theme.ZephyrusTypography

@Composable
fun HomeScreen(
    activity: MainActivity,
    onOpenSetup: () -> Unit,
    onOpenPractice: () -> Unit
) {
    val snapshot by activity.lifecycleSnapshot.collectAsStateWithLifecycle()
    val overlayOk by activity.overlayGranted
    val accessibilityOk by activity.accessibilityEnabled
    val micOk by activity.micGranted
    val notifOk by activity.notificationGranted
    val captureOk by activity.captureRunning
    val crInstalled by activity.clashRoyaleInstalled
    val hasOfflineTts by EchoSpeechManager.hasOfflineVoice.collectAsStateWithLifecycle()
    val deck by activity.deckCards

    val coreReady = overlayOk && accessibilityOk && micOk && notifOk

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ZephyrusSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(ZephyrusSpacing.md)
    ) {
        // Brand Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ZephyrusSpacing.md)
        ) {
            Image(
                painter = painterResource(id = R.drawable.zephyrus_crest),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier.size(48.dp)
            )
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = ZephyrusTypography.Display,
                    color = ZephyrusColors.TextPrimary
                )
                Text(
                    text = stringResource(R.string.app_tagline),
                    style = ZephyrusTypography.Caption,
                    color = ZephyrusColors.TextSecondary
                )
            }
        }

        // Large Accessible Master Control
        ZephyrusMasterTogglePanel(
            armed = snapshot.masterEnabled,
            state = snapshot.state,
            reason = if (snapshot.masterEnabled) {
                snapshot.reason
            } else {
                "All audio, vision, and overlay subsystems are fully stopped."
            },
            onToggle = { activity.toggleMaster(it) }
        )

        if (snapshot.manuallyPaused) {
            OutlinedButton(
                onClick = { SentinelController.setManualPause(false) },
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
            ) { Text("Resume companion") }
        }

        // Setup & Engine Readiness Summary
        ZephyrusPanel {
            Text("Game actions are unavailable: no publisher-authorized adapter is installed. Use Practice Arena for local command execution.", style = ZephyrusTypography.Caption, color = ZephyrusColors.StatusWarning)
            Spacer(modifier = Modifier.height(ZephyrusSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("System Readiness", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
                ReadinessBadge(ok = coreReady, okText = "CORE READY", missingText = "SETUP NEEDED")
            }
            Spacer(modifier = Modifier.height(ZephyrusSpacing.sm))
            MetricRow(
                "Clash Royale",
                if (crInstalled) "Installed" else "Not installed",
                if (crInstalled) ZephyrusColors.StatusReady else ZephyrusColors.StatusWarning
            )
            MetricRow(
                "Core Permissions",
                listOf(micOk, overlayOk, accessibilityOk, notifOk).count { it }.let { "$it / 4 granted" },
                if (coreReady) ZephyrusColors.StatusReady else ZephyrusColors.StatusWarning
            )
            MetricRow(
                "Screen Capture",
                if (captureOk) "Consented (game-scoped)" else "Requested on launch",
                if (captureOk) ZephyrusColors.StatusReady else ZephyrusColors.TextSecondary
            )
            MetricRow(
                "Offline Voice Output",
                if (hasOfflineTts) "Offline voice available" else "Earcon fallback (install voice)",
                if (hasOfflineTts) ZephyrusColors.StatusReady else ZephyrusColors.StatusWarning
            )
            MetricRow(
                "Active Deck",
                if (deck.isEmpty()) "None" else "${deck.size} cards loaded",
                ZephyrusColors.TextPrimary
            )

            if (!coreReady) {
                Spacer(modifier = Modifier.height(ZephyrusSpacing.md))
                OutlinedButton(
                    onClick = onOpenSetup,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget),
                    shape = RoundedCornerShape(ZephyrusSpacing.cornerRadius)
                ) {
                    Text("Complete Permission Setup")
                }
            }
        }

        // Primary Launch Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ZephyrusSpacing.sm)
        ) {
            Button(
                onClick = { activity.openClashRoyale() },
                enabled = crInstalled,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 56.dp),
                shape = RoundedCornerShape(ZephyrusSpacing.cornerRadius)
            ) {
                Text(
                    if (crInstalled) "Open Clash Royale" else "Clash Royale Missing",
                    style = ZephyrusTypography.Title
                )
            }
            OutlinedButton(
                onClick = onOpenPractice,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 56.dp),
                shape = RoundedCornerShape(ZephyrusSpacing.cornerRadius)
            ) {
                Text("Practice Arena", style = ZephyrusTypography.Title)
            }
        }
    }
}

@Composable
fun SetupScreen(activity: MainActivity) {
    val context = LocalContext.current
    val overlayOk by activity.overlayGranted
    val accessibilityOk by activity.accessibilityEnabled
    val micOk by activity.micGranted
    val notifOk by activity.notificationGranted
    val captureOk by activity.captureRunning
    val hasOfflineTts by EchoSpeechManager.hasOfflineVoice.collectAsStateWithLifecycle()
    val offlineVoices by EchoSpeechManager.offlineVoiceNames.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ZephyrusSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(ZephyrusSpacing.md)
    ) {
        Text("Setup & Permissions", style = ZephyrusTypography.Headline, color = ZephyrusColors.TextPrimary)
        Text(
            "ZEPHYRUS runs locally with no network permission. Audio and perception work only in an eligible game session or explicitly activated Practice Arena.",
            style = ZephyrusTypography.Body,
            color = ZephyrusColors.TextSecondary
        )

        PermissionCard(
            title = "1. Accessibility Service",
            explanation = "Detects when Clash Royale enters or leaves the foreground. Game actions require a publisher-authorized adapter, which is not installed in this build.",
            granted = accessibilityOk,
            actionLabel = "Open Accessibility Settings",
            onAction = { activity.requestAccessibility() }
        )

        PermissionCard(
            title = "2. Microphone & Notifications",
            explanation = "Captures voice commands exclusively while Clash Royale (or explicit Practice Arena) is active, with an emergency stop notification.",
            granted = micOk && notifOk,
            actionLabel = "Grant Microphone & Notification",
            onAction = { activity.requestRuntimePermissions() }
        )

        PermissionCard(
            title = "3. Screen Overlay",
            explanation = "Displays the compact live status, elixir, and latency HUD only while Clash Royale is on screen.",
            granted = overlayOk,
            actionLabel = "Allow Display Over Apps",
            onAction = { activity.requestOverlayPermission() }
        )

        PermissionCard(
            title = "4. Screen Capture Consent",
            explanation = "Reads your 4 hand slots, next card, and live elixir bar via MediaProjection. Frames are processed in RAM and never saved or transmitted.",
            granted = captureOk,
            actionLabel = "Grant Screen Capture",
            onAction = { activity.startScreenCapture() }
        )

        PermissionCard(
            title = "5. Built-In Offline Text-to-Speech",
            explanation = if (hasOfflineTts) {
                "Verified ${offlineVoices.size} offline English system voice(s) ready."
            } else {
                "No offline English TTS voice installed on this device. Install an offline voice in Android settings or use earcon + HUD fallback."
            },
            granted = hasOfflineTts,
            actionLabel = "Install Offline Voice",
            onAction = { EchoSpeechManager.openInstallTtsVoices(context) }
        )
    }
}

@Composable
private fun PermissionCard(
    title: String,
    explanation: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    ZephyrusPanel(
        borderColor = if (granted) ZephyrusColors.BorderSubtle else ZephyrusColors.BorderActive
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                style = ZephyrusTypography.Title,
                color = ZephyrusColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            ReadinessBadge(ok = granted, okText = "GRANTED", missingText = "REQUIRED")
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(explanation, style = ZephyrusTypography.Body, color = ZephyrusColors.TextSecondary)
        if (!granted) {
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onAction,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget),
                shape = RoundedCornerShape(ZephyrusSpacing.cornerRadius)
            ) {
                Text(actionLabel)
            }
        }
    }
}
