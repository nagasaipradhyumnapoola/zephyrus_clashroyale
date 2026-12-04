package com.zephyrus.controller.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.google.gson.JsonParser
import com.zephyrus.controller.MainActivity
import com.zephyrus.controller.command.CommandRouter
import com.zephyrus.controller.lifecycle.SentinelController
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.ui.components.MetricRow
import com.zephyrus.controller.ui.components.ZephyrusHud
import com.zephyrus.controller.ui.components.ZephyrusHudState
import com.zephyrus.controller.ui.components.ZephyrusPanel
import com.zephyrus.controller.ui.components.ZephyrusSectionHeading
import com.zephyrus.controller.ui.theme.ZephyrusColors
import com.zephyrus.controller.ui.theme.ZephyrusSpacing
import com.zephyrus.controller.ui.theme.ZephyrusTypography
import kotlinx.coroutines.delay

/**
 * Local Practice Arena screen executing spoken or typed commands end-to-end through the Rust
 * `PracticeSimulator`, elixir estimator, hand cycler, and floating Compose HUD preview.
 */
@Composable
fun PracticeScreen(activity: MainActivity) {
    val deck by activity.deckCards
    val hud by CommandRouter.hudState.collectAsStateWithLifecycle()
    val snapshot by activity.lifecycleSnapshot.collectAsStateWithLifecycle()
    val practiceMicActive by SentinelController.practiceMicActive.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var simPhase by remember { mutableStateOf("NORMAL_1X") }
    var simText by remember { mutableStateOf("Play Knight on the left, then Fireball the right bridge") }
    var simJson by remember { mutableStateOf("{}") }
    var hudExpanded by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    DisposableEffect(Unit) {
        SentinelController.setPracticeMode(true)
        val deckNames = deck.map { it.name }.ifEmpty { CommandRouter.deckCards }
        ZephyrusNative.startSimulatorJson(deckNames, 7, simPhase, SystemClock.elapsedRealtime())
        CommandRouter.resetPracticeStatus()
        simJson = ZephyrusNative.getSimulatorSnapshotJson()
        onDispose {
            SentinelController.setPracticeMode(false)
            ZephyrusNative.stopSimulator()
        }
    }

    LaunchedEffect(simPhase, snapshot.practiceMode) {
        if (!snapshot.practiceMode) {
            simJson = ZephyrusNative.getSimulatorSnapshotJson()
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                CommandRouter.checkQueue()
                simJson = ZephyrusNative.getSimulatorSnapshotJson()
                delay(250)
            }
        }
    }

    val simObj = remember(simJson) { runCatching { JsonParser.parseString(simJson).asJsonObject }.getOrNull() }
    val elixir = simObj?.get("elixir")?.asFloat ?: 0f
    val handArr = simObj?.getAsJsonArray("hand")
    val nextCard = simObj?.get("next_card")?.takeIf { !it.isJsonNull }?.asString ?: "-"
    val playLog = simObj?.getAsJsonArray("play_log")
    val handList = remember(simJson) {
        (0..3).mapNotNull { index ->
            handArr?.takeIf { index < it.size() }?.get(index)?.takeIf { !it.isJsonNull }?.asString
        }
    }
    val phases = remember { listOf("NORMAL_1X" to "1x", "DOUBLE_2X" to "2x", "TRIPLE_3X" to "3x") }
    val quickPhrases = remember { listOf("What cards do I have?", "How much elixir do I have?", "Cancel") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ZephyrusSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(ZephyrusSpacing.md)
    ) {
        Text(
            text = "Practice Arena Simulator",
            style = ZephyrusTypography.Headline,
            color = ZephyrusColors.TextPrimary,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = "Explicit test mode. Voice input activates only when toggled here and stops immediately upon leaving this screen.",
            style = ZephyrusTypography.Caption,
            color = ZephyrusColors.TextSecondary
        )

        if (!snapshot.practiceMode) {
            Button(
                onClick = {
                    SentinelController.setPracticeMode(true, enableMicrophone = false)
                    ZephyrusNative.startSimulatorJson(deck.map { it.name }.ifEmpty { CommandRouter.deckCards }, 7, simPhase)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget)
            ) {
                Text("Resume Practice Arena")
            }
        }

        // Deliberate Practice Voice Activation (entire row is an accessible switch target)
        val toggleMic: (Boolean) -> Unit = { on ->
            if (on && !activity.micGranted.value) {
                activity.requestRuntimePermissions()
            } else {
                SentinelController.setPracticeMicrophoneEnabled(on)
            }
        }
        ZephyrusPanel(borderColor = if (practiceMicActive) ZephyrusColors.Accent else ZephyrusColors.BorderSubtle) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget)
                    .clickable(
                        enabled = snapshot.practiceMode,
                        role = Role.Switch,
                        onClickLabel = if (practiceMicActive) "Turn off Practice Microphone" else "Turn on Practice Microphone"
                    ) { toggleMic(!(practiceMicActive && snapshot.practiceMode)) }
                    .semantics(mergeDescendants = true) {
                        stateDescription = if (practiceMicActive && snapshot.practiceMode) "Active" else "Off"
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (practiceMicActive) "Practice Mic Active" else "Practice Mic Off",
                        style = ZephyrusTypography.Title,
                        color = if (practiceMicActive) ZephyrusColors.Accent else ZephyrusColors.TextPrimary
                    )
                    Text(
                        "Lifecycle: ${snapshot.state.name}",
                        style = ZephyrusTypography.Mono,
                        color = ZephyrusColors.TextMuted
                    )
                }
                Switch(
                    checked = practiceMicActive && snapshot.practiceMode,
                    enabled = snapshot.practiceMode,
                    onCheckedChange = null
                )
            }
        }

        // Live Elixir & Battle Phase
        ZephyrusPanel {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Elixir: ${"%.1f".format(elixir)} / 10",
                    style = ZephyrusTypography.Title,
                    color = ZephyrusColors.Accent,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    phases.forEach { (id, lbl) ->
                        FilterChip(
                            selected = simPhase == id,
                            onClick = {
                                simPhase = id
                                val deckNames = deck.map { it.name }.ifEmpty { CommandRouter.deckCards }
                                ZephyrusNative.startSimulatorJson(deckNames, elixir.toInt().coerceIn(0, 10), id)
                            },
                            modifier = Modifier
                                .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget)
                                .semantics {
                                    contentDescription = "$lbl elixir speed"
                                    stateDescription = if (simPhase == id) "Selected" else "Not selected"
                                },
                            label = { Text(lbl) }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { (elixir / 10f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .semantics { contentDescription = "Elixir bar ${"%.1f".format(elixir)} of 10" },
                color = ZephyrusColors.Accent,
                trackColor = ZephyrusColors.SurfacePressed
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text("Current Hand · Next: $nextCard", style = ZephyrusTypography.Caption, color = ZephyrusColors.TextSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 0..3) {
                    val card = handList.getOrElse(i) { "?" }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ZephyrusColors.SurfaceElevated)
                            .border(1.dp, ZephyrusColors.BorderSubtle, RoundedCornerShape(8.dp))
                            .semantics(mergeDescendants = true) {
                                contentDescription = "Hand slot ${i + 1}: $card"
                            }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(card, style = ZephyrusTypography.Caption, color = ZephyrusColors.TextPrimary, maxLines = 1)
                    }
                }
            }
        }

        // Command Input / Quick Phrases
        ZephyrusPanel {
            ZephyrusSectionHeading("Test a command")
            Text(
                "Typed commands test the local simulator. Speech latency is measured only from actual microphone input.",
                style = ZephyrusTypography.Caption,
                color = ZephyrusColors.TextSecondary
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = simText,
                onValueChange = { simText = it },
                singleLine = true,
                label = { Text("Practice command") },
                modifier = Modifier.fillMaxWidth().testTag("practice_command")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    CommandRouter.handleTypedTranscript(simText)
                },
                enabled = snapshot.practiceMode,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget),
                shape = RoundedCornerShape(ZephyrusSpacing.cornerRadius)
            ) {
                Text("Run in Practice Arena")
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                quickPhrases.forEach { phrase ->
                    OutlinedButton(
                        onClick = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            CommandRouter.handleTypedTranscript(phrase)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = ZephyrusSpacing.minTouchTarget),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Text(phrase, style = ZephyrusTypography.Caption)
                    }
                }
            }
        }

        // Status & Verified Outcomes
        ZephyrusPanel {
            ZephyrusSectionHeading("Execution & Verification")
            Spacer(modifier = Modifier.height(4.dp))
            MetricRow("Last Transcript", hud.lastTranscript.ifBlank { "-" })
            MetricRow(
                "Status",
                hud.commandStatus,
                when (hud.lastOutcomeOk) {
                    true -> ZephyrusColors.StatusReady
                    false -> ZephyrusColors.StatusError
                    null -> ZephyrusColors.Accent
                }
            )
            MetricRow("Pending Queue", "${hud.pendingCount}")
            MetricRow("Action Latency", hud.lastSpeechToActionMs?.let { "${it} ms" } ?: "-")
            MetricRow("Verified Latency", hud.lastSpeechToVerifiedMs?.let { "${it} ms" } ?: "-")

            if (playLog != null && playLog.size() > 0) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Play Log (${playLog.size()})",
                    style = ZephyrusTypography.Caption,
                    color = ZephyrusColors.TextSecondary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                for (i in (playLog.size() - 1) downTo maxOf(0, playLog.size() - 4)) {
                    val entry = playLog.get(i).asJsonObject
                    Text(
                        "· ${entry.get("card").asString} -> ${entry.get("zone").asString} (${entry.get("cost").asInt} elixir)",
                        style = ZephyrusTypography.Mono,
                        color = ZephyrusColors.StatusReady
                    )
                }
            }
        }

        ZephyrusSectionHeading("Practice HUD preview")
        ZephyrusHud(
            state = ZephyrusHudState(
                status = if (snapshot.practiceMode) "Local simulator" else "Practice suspended",
                microphoneListening = practiceMicActive && snapshot.practiceMode,
                muted = !practiceMicActive,
                elixir = elixir.toInt(),
                lastTranscript = hud.lastTranscript,
                commandStatus = hud.commandStatus,
                pendingCount = hud.pendingCount,
                lastSpeechToActionMs = hud.lastSpeechToActionMs,
                lastSpeechToVerifiedMs = hud.lastSpeechToVerifiedMs,
                lastOutcomeOk = hud.lastOutcomeOk,
                hand = handList,
                nextCard = nextCard,
                isSimulator = true
            ),
            expanded = hudExpanded,
            onExpandedChange = {
                focusManager.clearFocus()
                keyboardController?.hide()
                hudExpanded = it
            },
            onMute = {
                if (!practiceMicActive && !activity.micGranted.value) {
                    activity.requestRuntimePermissions()
                } else {
                    SentinelController.setPracticeMicrophoneEnabled(!practiceMicActive)
                }
            },
            onEmergencyStop = { SentinelController.emergencyStop() },
            modifier = Modifier.fillMaxWidth()
        )
    }
}
