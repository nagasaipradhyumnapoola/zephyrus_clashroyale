package com.zephyrus.controller.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zephyrus.controller.MainActivity
import com.zephyrus.controller.speech.EchoSpeechManager
import com.zephyrus.controller.ui.components.ReadinessBadge
import com.zephyrus.controller.ui.components.ZephyrusPanel
import com.zephyrus.controller.ui.components.ZephyrusSectionHeading
import com.zephyrus.controller.ui.theme.ZephyrusColors
import com.zephyrus.controller.ui.theme.ZephyrusSpacing
import com.zephyrus.controller.ui.theme.ZephyrusTypography

/**
 * Guided permission onboarding covering Accessibility, Microphone & Notifications,
 * System Overlay, MediaProjection Screen Capture consent, and Offline Android TTS voices.
 */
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
        Text(
            text = "Setup & Permissions",
            style = ZephyrusTypography.Headline,
            color = ZephyrusColors.TextPrimary,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = "ZEPHYRUS runs locally with no network permission. Audio and perception work only in an eligible game session or explicitly activated Practice Arena.",
            style = ZephyrusTypography.Body,
            color = ZephyrusColors.TextSecondary
        )

        PermissionCard(
            title = "1. Accessibility Service",
            explanation = "Detects when Clash Royale enters or leaves the foreground. On Android 13+, sideloaded APKs must first enable 'Allow restricted settings' in App Info. Game actions require a publisher-authorized adapter, which is not installed in this build.",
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
            explanation = "Shares the entire display with Android consent; reading stays paused outside a foreground game session. Use Clash Royale full screen. Single-app and split-screen capture are unsupported until the selected source can be verified. Frames stay in RAM.",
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
            ZephyrusSectionHeading(
                text = title,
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
