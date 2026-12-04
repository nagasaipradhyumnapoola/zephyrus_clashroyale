package com.zephyrus.controller.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.zephyrus.controller.MainActivity
import com.zephyrus.controller.R
import com.zephyrus.controller.ui.theme.ZephyrusColors
import com.zephyrus.controller.ui.theme.ZephyrusSpacing
import com.zephyrus.controller.ui.theme.ZephyrusTypography

/**
 * Phase 1 brand & identity shell. Expanded into full 8-screen navigation across Phases 3-7.
 */
@Composable
fun ZephyrusPhase1Screen(activity: MainActivity) {
    val snapshot by activity.lifecycleSnapshot.collectAsState()
    val masterOn = snapshot.masterEnabled
    val overlayOk by activity.overlayGranted
    val accessibilityOk by activity.accessibilityEnabled
    val micOk by activity.micGranted
    val captureOk by activity.captureRunning
    val speechReady by activity.speechReady
    val crInstalled by activity.clashRoyaleInstalled
    val deck by activity.deckCards

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZephyrusColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(ZephyrusSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(ZephyrusSpacing.md)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ZephyrusSpacing.md)
        ) {
            Image(
                painter = painterResource(id = R.drawable.zephyrus_crest),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier.size(44.dp)
            )
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = ZephyrusTypography.Display,
                    color = ZephyrusColors.TextPrimary
                )
                Text(
                    text = "${stringResource(R.string.app_tagline)} · Core ${activity.rustCoreVersion.value}",
                    style = ZephyrusTypography.Caption,
                    color = ZephyrusColors.TextSecondary
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ZephyrusSpacing.cornerRadius))
                .background(ZephyrusColors.Surface)
                .border(1.dp, ZephyrusColors.BorderSubtle, RoundedCornerShape(ZephyrusSpacing.cornerRadius))
                .padding(ZephyrusSpacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = snapshot.state.name,
                    style = ZephyrusTypography.Title,
                    color = if (masterOn) ZephyrusColors.Accent else ZephyrusColors.TextSecondary
                )
                Text(
                    text = if (crInstalled) snapshot.reason else "Clash Royale (com.supercell.clashroyale) not installed",
                    style = ZephyrusTypography.Caption,
                    color = ZephyrusColors.TextMuted
                )
            }
            Switch(
                checked = masterOn,
                onCheckedChange = { activity.toggleMaster(it) }
            )
        }

        Surface(
            color = ZephyrusColors.Surface,
            shape = RoundedCornerShape(ZephyrusSpacing.cornerRadius),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ZephyrusColors.BorderSubtle, RoundedCornerShape(ZephyrusSpacing.cornerRadius))
        ) {
            Column(
                modifier = Modifier.padding(ZephyrusSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(ZephyrusSpacing.sm)
            ) {
                Text("Permissions & Subsystems", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
                StatusRow("Microphone", micOk) { activity.requestRuntimePermissions() }
                StatusRow("Overlay", overlayOk) { activity.requestOverlayPermission() }
                StatusRow("Accessibility", accessibilityOk) { activity.requestAccessibility() }
                StatusRow("Screen Capture", captureOk) { activity.startScreenCapture() }
                StatusRow("Offline Voice", speechReady) { activity.startSpeechService() }
            }
        }

        Surface(
            color = ZephyrusColors.Surface,
            shape = RoundedCornerShape(ZephyrusSpacing.cornerRadius),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ZephyrusColors.BorderSubtle, RoundedCornerShape(ZephyrusSpacing.cornerRadius))
        ) {
            Column(
                modifier = Modifier.padding(ZephyrusSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(ZephyrusSpacing.xs)
            ) {
                Text("Active Deck (${deck.size} cards)", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
                Text(
                    text = if (deck.isEmpty()) "No deck loaded" else deck.joinToString(" · ") { "${it.name} (${it.elixir})" },
                    style = ZephyrusTypography.Body,
                    color = ZephyrusColors.TextSecondary
                )
            }
        }

        if (crInstalled) {
            Button(
                onClick = { activity.openClashRoyale() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ZephyrusSpacing.minTouchTarget),
                shape = RoundedCornerShape(ZephyrusSpacing.cornerRadius)
            ) {
                Text("Open Clash Royale", style = ZephyrusTypography.Title)
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, ok: Boolean, onAction: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "$label: ${if (ok) "Ready" else "Required"}",
            style = ZephyrusTypography.Body,
            color = if (ok) ZephyrusColors.StatusReady else ZephyrusColors.TextSecondary
        )
        if (!ok) {
            TextButton(onClick = onAction) {
                Text("Grant")
            }
        }
    }
}
