package com.zephyrus.controller.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zephyrus.controller.R
import com.zephyrus.controller.ui.theme.ZephyrusColors
import com.zephyrus.controller.ui.theme.ZephyrusTypography

/** Values supplied by the current session. Null means unavailable, never an estimated result. */
@Immutable
data class ZephyrusHudState(
    val status: String = "Standby",
    val microphoneListening: Boolean = false,
    val voiceDetected: Boolean = false,
    val muted: Boolean = false,
    val elixir: Int? = null,
    val elixirConfidence: Float? = null,
    val lastTranscript: String = "",
    val commandStatus: String = "No command",
    val pendingCount: Int = 0,
    val lastSpeechToActionMs: Long? = null,
    val lastSpeechToVerifiedMs: Long? = null,
    val lastOutcomeOk: Boolean? = null,
    val hand: List<String> = emptyList(),
    val nextCard: String? = null,
    val warning: String? = null,
    val isSimulator: Boolean = false
)

/** Shared by the eligible floating window and the explicit in-app Practice HUD preview. */
@Composable
fun ZephyrusHud(
    state: ZephyrusHudState,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onMute: () -> Unit,
    onEmergencyStop: () -> Unit,
    modifier: Modifier = Modifier,
    onDragBy: ((Float, Float) -> Unit)? = null
) {
    val statusColor = when {
        state.muted -> ZephyrusColors.StatusWarning
        state.voiceDetected -> ZephyrusColors.StatusReady
        state.microphoneListening -> ZephyrusColors.Accent
        else -> ZephyrusColors.TextSecondary
    }
    val headerDrag = if (onDragBy == null) Modifier else Modifier
        .pointerInput(onDragBy) {
            detectDragGestures { change, amount ->
                change.consume()
                onDragBy(amount.x, amount.y)
            }
        }
        .semantics {
            contentDescription = "Move ZEPHYRUS HUD"
            customActions = listOf(
                CustomAccessibilityAction("Move left") { onDragBy(-32f, 0f); true },
                CustomAccessibilityAction("Move right") { onDragBy(32f, 0f); true },
                CustomAccessibilityAction("Move up") { onDragBy(0f, -32f); true },
                CustomAccessibilityAction("Move down") { onDragBy(0f, 32f); true }
            )
        }

    BoxWithConstraints(modifier = modifier.widthIn(max = 360.dp)) {
        val boundedHeight = constraints.hasBoundedHeight
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = ZephyrusColors.Surface,
            shape = RoundedCornerShape(14.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, ZephyrusColors.BorderActive)
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).then(headerDrag),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        painterResource(R.drawable.zephyrus_crest),
                        contentDescription = "ZEPHYRUS crest",
                        modifier = Modifier.size(28.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (state.isSimulator) "PRACTICE HUD" else "ZEPHYRUS HUD",
                            style = ZephyrusTypography.Mono, color = ZephyrusColors.TextSecondary
                        )
                        Text(
                            state.status, style = ZephyrusTypography.Caption, color = statusColor,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        state.elixir?.let { value ->
                            val confidence = state.elixirConfidence?.takeIf { it.isFinite() }
                                ?.let { " · ${(it.coerceIn(0f, 1f) * 100).toInt()}%" }.orEmpty()
                            "Elixir $value$confidence"
                        } ?: "Elixir unavailable",
                        style = ZephyrusTypography.Mono, color = ZephyrusColors.Accent,
                        modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        state.lastSpeechToActionMs?.let { "Action $it ms" } ?: "Action unmeasured",
                        style = ZephyrusTypography.Mono, color = ZephyrusColors.TextSecondary,
                        maxLines = 1
                    )
                }

                if (expanded) {
                    // Nonweighted header/controls are measured first when height is bounded, keeping Stop visible.
                    val detailModifier = (if (boundedHeight) Modifier.weight(1f, fill = false) else Modifier)
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(top = 8.dp)
                    Column(
                        detailModifier,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (state.lastTranscript.isNotBlank()) {
                            HudDetail(
                                "Heard: ${state.lastTranscript}",
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                            )
                        }
                        HudDetail(
                            state.commandStatus,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        )
                        HudDetail("Queued: ${state.pendingCount}")
                        HudDetail(state.lastSpeechToVerifiedMs?.let { "Verified in $it ms" } ?: "Verification unmeasured")
                        state.lastOutcomeOk?.let { HudDetail(if (it) "Outcome verified" else "Outcome failed") }
                        HudDetail(if (state.hand.isEmpty()) "Hand unavailable" else "Hand: ${state.hand.joinToString(" · ")}")
                        state.nextCard?.let { HudDetail("Next: $it") }
                        state.warning?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = ZephyrusTypography.Caption, color = ZephyrusColors.StatusWarning)
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = onMute,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                            contentDescription = if (state.muted) "Resume companion" else "Mute companion"
                            stateDescription = if (state.muted) "Muted" else "Not muted"
                        }
                    ) {
                        Text(if (state.muted) "Resume" else "Mute", style = ZephyrusTypography.Caption)
                    }
                    TextButton(
                        onClick = { onExpandedChange(!expanded) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                            contentDescription = if (expanded) "Collapse HUD" else "Expand HUD"
                            stateDescription = if (expanded) "Expanded" else "Compact"
                        }
                    ) {
                        Text(if (expanded) "Compact" else "Expand", style = ZephyrusTypography.Caption)
                    }
                    TextButton(
                        onClick = onEmergencyStop,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                            contentDescription = "Emergency stop"
                        }
                    ) {
                        Text("Stop", style = ZephyrusTypography.Caption, color = ZephyrusColors.StatusError)
                    }
                }
            }
        }
    }
}

@Composable
private fun HudDetail(text: String, modifier: Modifier = Modifier) {
    Text(text, style = ZephyrusTypography.Caption, color = ZephyrusColors.TextSecondary, modifier = modifier)
}
