package com.zephyrus.controller.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zephyrus.controller.MainActivity
import com.zephyrus.controller.R
import com.zephyrus.controller.lifecycle.SentinelController
import com.zephyrus.controller.speech.EchoSpeechManager
import com.zephyrus.controller.ui.components.MetricRow
import com.zephyrus.controller.ui.components.ReadinessBadge
import com.zephyrus.controller.ui.components.ZephyrusMasterTogglePanel
import com.zephyrus.controller.ui.components.ZephyrusPanel
import com.zephyrus.controller.ui.components.ZephyrusSectionHeading
import com.zephyrus.controller.ui.theme.ZephyrusColors
import com.zephyrus.controller.ui.theme.ZephyrusSpacing
import com.zephyrus.controller.ui.theme.ZephyrusTypography

/**
 * Companion landing screen with the accessible master arm switch, system readiness checks,
 * and quick launch controls for Clash Royale or local Practice Arena.
 */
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
        Row(
            modifier = Modifier.semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ZephyrusSpacing.md)
        ) {
            Image(
                painter = painterResource(id = R.drawable.zephyrus_crest),
                contentDescription = null,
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
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget)
            ) {
                Text("Resume companion")
            }
        }

        ZephyrusPanel {
            Text(
                text = "Game actions are unavailable: no publisher-authorized adapter is installed. Use Practice Arena for local command execution.",
                style = ZephyrusTypography.Caption,
                color = ZephyrusColors.StatusWarning,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
            Spacer(modifier = Modifier.height(ZephyrusSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ZephyrusSectionHeading("System Readiness")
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ZephyrusSpacing.sm)
        ) {
            Button(
                onClick = { activity.openClashRoyale() },
                enabled = crInstalled,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 56.dp)
                    .semantics {
                        contentDescription = if (crInstalled) "Open Clash Royale" else "Clash Royale Missing"
                    },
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
