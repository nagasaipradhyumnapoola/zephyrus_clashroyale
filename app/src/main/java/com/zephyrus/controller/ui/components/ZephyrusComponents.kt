package com.zephyrus.controller.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zephyrus.controller.R
import com.zephyrus.controller.nativecore.LifecycleState
import com.zephyrus.controller.ui.theme.ZephyrusColors
import com.zephyrus.controller.ui.theme.ZephyrusSpacing
import com.zephyrus.controller.ui.theme.ZephyrusTypography

/**
 * Elevated surface card container styled with [ZephyrusColors] tokens.
 */
@Composable
fun ZephyrusPanel(
    modifier: Modifier = Modifier,
    borderColor: Color = ZephyrusColors.BorderSubtle,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZephyrusSpacing.cornerRadius))
            .background(ZephyrusColors.Surface)
            .border(1.dp, borderColor, RoundedCornerShape(ZephyrusSpacing.cornerRadius))
            .padding(ZephyrusSpacing.lg),
        content = content
    )
}

@Composable
fun ZephyrusMasterTogglePanel(
    armed: Boolean,
    state: LifecycleState,
    reason: String,
    onToggle: (Boolean) -> Unit
) {
    val accent = when (state) {
        LifecycleState.BATTLE_ACTIVE, LifecycleState.GAME_LOBBY -> ZephyrusColors.StatusReady
        LifecycleState.STANDBY, LifecycleState.ACTIVATING -> ZephyrusColors.Accent
        LifecycleState.NEEDS_PERMISSION, LifecycleState.PAUSED -> ZephyrusColors.StatusWarning
        LifecycleState.ERROR -> ZephyrusColors.StatusError
        LifecycleState.DISABLED, LifecycleState.SESSION_ENDED -> ZephyrusColors.TextMuted
    }
    val stateLabel = when (state) {
        LifecycleState.DISABLED -> "OFF · DISABLED"
        LifecycleState.STANDBY -> "ARMED · STANDBY"
        LifecycleState.NEEDS_PERMISSION -> "ACTION NEEDED · PERMISSIONS"
        LifecycleState.ACTIVATING -> "ACTIVATING ENGINES"
        LifecycleState.GAME_LOBBY -> "ACTIVE · CLASH ROYALE LOBBY"
        LifecycleState.BATTLE_ACTIVE -> "LIVE · BATTLE ACTIVE"
        LifecycleState.PAUSED -> "PAUSED"
        LifecycleState.SESSION_ENDED -> "SESSION ENDED"
        LifecycleState.ERROR -> "RECOVERABLE ERROR"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 88.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (armed) ZephyrusColors.SurfaceElevated else ZephyrusColors.Surface)
            .border(1.5.dp, if (armed) accent else ZephyrusColors.BorderSubtle, RoundedCornerShape(14.dp))
            .clickable(
                role = Role.Switch,
                onClickLabel = if (armed) "Disable ZEPHYRUS companion" else "Arm ZEPHYRUS companion"
            ) { onToggle(!armed) }
            .semantics {
                stateDescription = stateLabel
                contentDescription = "ZEPHYRUS Master Toggle. Current state: $stateLabel. $reason"
            }
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StatusChip(label = stateLabel, color = accent, state = state)
            Text(
                text = if (armed) "Tap to disarm controller" else "Tap to arm ZEPHYRUS",
                style = ZephyrusTypography.Title,
                color = ZephyrusColors.TextPrimary
            )
            Text(
                text = reason,
                style = ZephyrusTypography.Caption,
                color = ZephyrusColors.TextSecondary
            )
        }

        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(if (armed) accent else ZephyrusColors.SurfacePressed)
                .border(2.dp, if (armed) accent else ZephyrusColors.BorderActive, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_ui_power),
                contentDescription = null,
                tint = if (armed) ZephyrusColors.Background else ZephyrusColors.TextSecondary,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

@Composable
fun StatusChip(label: String, color: Color, state: LifecycleState) {
    val iconRes = when (state) {
        LifecycleState.BATTLE_ACTIVE, LifecycleState.GAME_LOBBY, LifecycleState.STANDBY, LifecycleState.ACTIVATING ->
            R.drawable.ic_ui_check
        LifecycleState.NEEDS_PERMISSION -> R.drawable.ic_ui_warning
        LifecycleState.PAUSED -> R.drawable.ic_ui_pause
        LifecycleState.ERROR -> R.drawable.ic_ui_error
        else -> R.drawable.ic_ui_power
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(painter = painterResource(id = iconRes), contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Text(
            text = label,
            style = ZephyrusTypography.Caption.copy(fontWeight = FontWeight.Bold),
            color = color
        )
    }
}

/** Accessible screen or card heading announced as a navigation landmark by TalkBack. */
@Composable
fun ZephyrusSectionHeading(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = ZephyrusColors.TextPrimary
) {
    Text(
        text = text,
        style = ZephyrusTypography.Title,
        color = color,
        modifier = modifier.semantics { heading() }
    )
}

/** Outlined status pill announcing readiness with merged accessible label. */
@Composable
fun ReadinessBadge(ok: Boolean, okText: String = "READY", missingText: String = "REQUIRED") {
    val color = if (ok) ZephyrusColors.StatusReady else ZephyrusColors.StatusWarning
    val resolvedText = if (ok) okText else missingText
    Surface(
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = resolvedText
        },
        color = Color.Transparent,
        border = BorderStroke(1.dp, color),
        shape = RoundedCornerShape(6.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                painter = painterResource(id = if (ok) R.drawable.ic_ui_check else R.drawable.ic_ui_warning),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = resolvedText,
                style = ZephyrusTypography.Mono,
                color = color
            )
        }
    }
}

/** Single key-value telemetry row grouped cleanly for screen-reader traversal. */
@Composable
fun MetricRow(label: String, value: String, highlight: Color = ZephyrusColors.TextPrimary) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "$label: $value"
            }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, modifier = Modifier.weight(0.42f).padding(end = 8.dp), style = ZephyrusTypography.Body, color = ZephyrusColors.TextSecondary)
        Text(text = value, modifier = Modifier.weight(0.58f), textAlign = TextAlign.End, style = ZephyrusTypography.Mono, color = highlight)
    }
}
