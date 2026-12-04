package com.zephyrus.controller

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.zephyrus.controller.ui.components.ZephyrusHud
import com.zephyrus.controller.ui.components.ZephyrusHudState
import com.zephyrus.controller.ui.theme.ZephyrusTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the same stateless composable used by the overlay; never creates a window or gesture. */
@RunWith(AndroidJUnit4::class)
class ZephyrusHudTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun setHudContent(content: @Composable () -> Unit) {
        compose.runOnUiThread { compose.activity.setContent(content = content) }
    }

    @Test
    fun compactControlsExpandIntoMeasuredSimulatorDetails() {
        var muteCount = 0
        var stopCount = 0
        setHudContent {
            var expanded by remember { mutableStateOf(false) }
            ZephyrusTheme {
                ZephyrusHud(
                    state = ZephyrusHudState(
                        status = "Practice fixture", isSimulator = true,
                        hand = listOf("Knight", "Archers"), lastTranscript = "Knight left",
                        lastSpeechToActionMs = 83L, lastSpeechToVerifiedMs = 126L,
                        commandStatus = "Verified fixture", lastOutcomeOk = true
                    ),
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                    onMute = { muteCount++ },
                    onEmergencyStop = { stopCount++ }
                )
            }
        }
        listOf("Mute companion", "Expand HUD", "Emergency stop").forEach { description ->
            compose.onNodeWithContentDescription(description)
                .assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        }
        compose.onNodeWithContentDescription("Expand HUD").performClick()
        compose.onNodeWithText("Hand: Knight · Archers").assertIsDisplayed()
        compose.onNodeWithText("Verified in 126 ms").assertIsDisplayed()
        compose.onNodeWithContentDescription("Collapse HUD").assertIsDisplayed()
        compose.onNodeWithContentDescription("Mute companion").performClick()
        compose.onNodeWithContentDescription("Emergency stop").performClick()
        compose.runOnIdle {
            assertEquals(1, muteCount)
            assertEquals(1, stopCount)
        }
    }

    @Test
    fun missingTelemetryIsShownAsUnmeasured() {
        setHudContent {
            ZephyrusTheme {
                ZephyrusHud(
                    state = ZephyrusHudState(), expanded = true,
                    onExpandedChange = {}, onMute = {}, onEmergencyStop = {}
                )
            }
        }
        compose.onNodeWithText("Elixir unavailable").assertIsDisplayed()
        compose.onNodeWithText("Action unmeasured").assertIsDisplayed()
        compose.onNodeWithText("Verification unmeasured").assertIsDisplayed()
        compose.onNodeWithText("Hand unavailable").assertIsDisplayed()
    }

    @Test
    fun expandedDetailsKeepEmergencyStopVisibleInShortWindow() {
        compose.setContent {
            ZephyrusTheme {
                ZephyrusHud(
                    state = ZephyrusHudState(
                        lastTranscript = "A deliberately long fixture transcript that needs several lines",
                        warning = "Permission and authorization details remain scrollable."
                    ),
                    expanded = true, onExpandedChange = {}, onMute = {}, onEmergencyStop = {},
                    modifier = Modifier.heightIn(max = 180.dp)
                )
            }
        }
        compose.onNodeWithContentDescription("Emergency stop").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("Collapse HUD").assertIsDisplayed()
    }
}
