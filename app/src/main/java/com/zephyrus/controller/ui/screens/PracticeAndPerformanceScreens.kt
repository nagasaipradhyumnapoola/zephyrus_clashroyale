package com.zephyrus.controller.ui.screens

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.google.gson.JsonParser
import com.zephyrus.controller.MainActivity
import com.zephyrus.controller.command.CommandRouter
import com.zephyrus.controller.lifecycle.SentinelController
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.ui.components.MetricRow
import com.zephyrus.controller.ui.components.ZephyrusPanel
import com.zephyrus.controller.ui.components.ZephyrusHud
import com.zephyrus.controller.ui.components.ZephyrusHudState
import com.zephyrus.controller.ui.theme.ZephyrusColors
import com.zephyrus.controller.ui.theme.ZephyrusSpacing
import com.zephyrus.controller.ui.theme.ZephyrusTypography
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun PracticeScreen(activity: MainActivity) {
    val deck by activity.deckCards
    val hud by CommandRouter.hudState.collectAsStateWithLifecycle()
    val snapshot by activity.lifecycleSnapshot.collectAsStateWithLifecycle()

    var practiceMicActive by remember { mutableStateOf(false) }
    var simPhase by remember { mutableStateOf("NORMAL_1X") }
    var simText by remember { mutableStateOf("Play Knight on the left, then Fireball the right bridge") }
    var simJson by remember { mutableStateOf("{}") }
    var hudExpanded by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    // Ensure Practice Arena is strictly scoped to this screen
    DisposableEffect(Unit) {
        SentinelController.setPracticeMode(true)
        val deckNames = deck.map { it.name }.ifEmpty { CommandRouter.deckCards }
        ZephyrusNative.startSimulatorJson(deckNames, 7, simPhase, SystemClock.elapsedRealtime())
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ZephyrusSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(ZephyrusSpacing.md)
    ) {
        Text("Practice Arena Simulator", style = ZephyrusTypography.Headline, color = ZephyrusColors.TextPrimary)
        Text(
            "Explicit test mode. Voice input activates only when toggled here and stops immediately upon leaving this screen.",
            style = ZephyrusTypography.Caption,
            color = ZephyrusColors.TextSecondary
        )

        if (!snapshot.practiceMode) {
            Button(onClick = {
                practiceMicActive = false
                SentinelController.setPracticeMode(true)
                ZephyrusNative.startSimulatorJson(deck.map { it.name }.ifEmpty { CommandRouter.deckCards }, 7, simPhase)
            }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) {
                Text("Resume Practice Arena")
            }
        }

        // Deliberate Practice Voice Activation
        ZephyrusPanel(borderColor = if (practiceMicActive) ZephyrusColors.Accent else ZephyrusColors.BorderSubtle) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                    onCheckedChange = { on ->
                        if (on && !activity.micGranted.value) {
                            activity.requestRuntimePermissions()
                        } else {
                            practiceMicActive = on
                            SentinelController.setPracticeMicrophoneEnabled(on)
                        }
                    }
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
                Text("Elixir: ${"%.1f".format(elixir)} / 10", style = ZephyrusTypography.Title, color = ZephyrusColors.Accent)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("NORMAL_1X" to "1x", "DOUBLE_2X" to "2x", "TRIPLE_3X" to "3x").forEach { (id, lbl) ->
                        FilterChip(
                            selected = simPhase == id,
                            onClick = {
                                simPhase = id
                                val deckNames = deck.map { it.name }.ifEmpty { CommandRouter.deckCards }
                                ZephyrusNative.startSimulatorJson(deckNames, elixir.toInt().coerceIn(0, 10), id)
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
                    .clip(RoundedCornerShape(4.dp)),
                color = ZephyrusColors.Accent,
                trackColor = ZephyrusColors.SurfacePressed
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text("Current Hand · Next: $nextCard", style = ZephyrusTypography.Caption, color = ZephyrusColors.TextSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 0..3) {
                    val card = handArr?.takeIf { i < it.size() && !it.get(i).isJsonNull }?.get(i)?.asString ?: "?"
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ZephyrusColors.SurfaceElevated)
                            .border(1.dp, ZephyrusColors.BorderSubtle, RoundedCornerShape(8.dp))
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
            Text("Test a command", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
            Text("Typed commands test the local simulator. Speech latency is measured only from actual microphone input.", style = ZephyrusTypography.Caption, color = ZephyrusColors.TextSecondary)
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
                onClick = { CommandRouter.handleTypedTranscript(simText) },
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
                listOf("What cards do I have?", "How much elixir do I have?", "Cancel").forEach { phrase ->
                    OutlinedButton(
                        onClick = { CommandRouter.handleTypedTranscript(phrase) },
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Text(phrase, style = ZephyrusTypography.Caption)
                    }
                }
            }
        }

        // Status & Verified Outcomes
        ZephyrusPanel {
            Text("Execution & Verification", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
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
                Text("Play Log (${playLog.size()})", style = ZephyrusTypography.Caption, color = ZephyrusColors.TextSecondary)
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

        Text("Practice HUD preview", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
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
                hand = (0..3).mapNotNull { index -> handArr?.takeIf { index < it.size() }?.get(index)?.takeIf { !it.isJsonNull }?.asString },
                nextCard = nextCard,
                isSimulator = true
            ),
            expanded = hudExpanded,
            onExpandedChange = { hudExpanded = it },
            onMute = {
                if (!practiceMicActive && !activity.micGranted.value) {
                    activity.requestRuntimePermissions()
                } else {
                    practiceMicActive = !practiceMicActive
                    SentinelController.setPracticeMicrophoneEnabled(practiceMicActive)
                }
            },
            onEmergencyStop = { SentinelController.emergencyStop() },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun PerformanceScreen() {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var healthJson by remember { mutableStateOf(ZephyrusNative.getHealthJson()) }

    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                healthJson = ZephyrusNative.getHealthJson()
                delay(1000)
            }
        }
    }

    val apkMb = remember {
        runCatching {
            val path = context.packageManager.getApplicationInfo(context.packageName, 0).sourceDir
            File(path).length() / (1024.0 * 1024.0)
        }.getOrDefault(0.0)
    }

    val extractedModelMb = remember {
        runCatching {
            context.filesDir.walkTopDown()
                .filter { it.isFile && (it.name.endsWith(".onnx") || it.name.endsWith(".txt")) }
                .sumOf { it.length() } / (1024.0 * 1024.0)
        }.getOrDefault(0.0)
    }

    val memInfo = remember(healthJson) {
        val mi = Debug.MemoryInfo()
        Debug.getMemoryInfo(mi)
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val sysMi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(sysMi)
        Pair(mi.totalPss / 1024.0, sysMi.availMem / (1024.0 * 1024.0))
    }

    val obj = remember(healthJson) { runCatching { JsonParser.parseString(healthJson).asJsonObject }.getOrNull() }
    val tel = obj?.getAsJsonObject("telemetry")
    val actionSum = tel?.getAsJsonObject("speech_to_action")
    val verifySum = tel?.getAsJsonObject("speech_to_verified")
    val intentSum = tel?.getAsJsonObject("intent_parse_us")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ZephyrusSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(ZephyrusSpacing.md)
    ) {
        Text("Performance & Telemetry", style = ZephyrusTypography.Headline, color = ZephyrusColors.TextPrimary)

        ZephyrusPanel {
            Text("Footprint & Memory (Live)", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            MetricRow("Installed APK Size", if (apkMb > 0) "${"%.2f".format(apkMb)} MiB" else "Unavailable")
            MetricRow("Extracted Model Files", if (extractedModelMb > 0) "${"%.2f".format(extractedModelMb)} MiB" else "Not extracted yet")
            MetricRow("Process PSS Memory", "${"%.1f".format(memInfo.first)} MiB")
            MetricRow("System Available RAM", "${"%.0f".format(memInfo.second)} MiB")
            MetricRow("Rust Core Version", obj?.get("core_version")?.asString ?: "-")
            MetricRow("Knowledge DB Cards", "${obj?.get("knowledge_cards")?.asInt ?: 0}")
        }

        ZephyrusPanel {
            Text("Speech Endpoint to Action", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
            Text("Estimated from VAD sample timing; includes queued waits. Typed commands produce no speech samples.", style = ZephyrusTypography.Caption, color = ZephyrusColors.TextSecondary)
            val n = actionSum?.get("sample_count")?.asInt ?: 0
            MetricRow("Samples", "$n")
            MetricRow("Median / P95 / Max", if (n > 0) {
                "${actionSum?.get("median_ms")?.asLong} / ${actionSum?.get("p95_ms")?.asLong} / ${actionSum?.get("max_ms")?.asLong} ms"
            } else "No samples recorded")
        }

        ZephyrusPanel {
            Text("Speech-End to Verified Result", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
            val n = verifySum?.get("sample_count")?.asInt ?: 0
            MetricRow("Samples", "$n")
            MetricRow("Median / P95 / Max", if (n > 0) {
                "${verifySum?.get("median_ms")?.asLong} / ${verifySum?.get("p95_ms")?.asLong} / ${verifySum?.get("max_ms")?.asLong} ms"
            } else "No samples recorded")
        }

        ZephyrusPanel {
            Text("Rust Intent Parser Latency", style = ZephyrusTypography.Title, color = ZephyrusColors.TextPrimary)
            val n = intentSum?.get("sample_count")?.asInt ?: 0
            MetricRow("Samples", "$n")
            MetricRow("Median / P95 / Max", if (n > 0) {
                "${intentSum?.get("median_ms")?.asLong} / ${intentSum?.get("p95_ms")?.asLong} / ${intentSum?.get("max_ms")?.asLong} us"
            } else "No samples recorded")
        }
    }
}
