package com.zephyrus.controller

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.Lifecycle
import com.google.gson.JsonParser
import com.zephyrus.controller.data.SettingsRepository
import com.zephyrus.controller.lifecycle.SentinelController
import com.zephyrus.controller.nativecore.ZephyrusNative
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Real native Compose navigation and text->JNI->Rust simulator; never enables a mic. */
class ComposeFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun capture(name: String) {
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val windowState = ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand("dumpsys window")
        ).bufferedReader().use { it.readText() }
        val focusedWindow = windowState.lineSequence().firstOrNull { it.contains("mCurrentFocus=") }.orEmpty()
        assertTrue("A system or other-app dialog must not obscure evidence: $focusedWindow",
            focusedWindow.contains("${instrumentation.targetContext.packageName}/"))
        val directory = File(instrumentation.targetContext.getExternalFilesDir(null), "qa-screenshots")
        directory.mkdirs()
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        requireNotNull(bitmap) { "No screenshot for $name" }
        File(directory, "$name.png").outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        bitmap.recycle()
    }

    @Test fun eightScreensRenderAndPracticeExecutesThenStops() {
        compose.onNodeWithText("Your voice. Your arena.").assertIsDisplayed()
        assertFalse("No audio on home", ZephyrusNative.isAudioAllowed())
        capture("01-home")
        compose.onNodeWithTag("nav_SETUP").performClick()
        compose.onNodeWithText("Setup & Permissions").assertIsDisplayed()
        capture("02-setup")
        compose.onNodeWithTag("nav_PRACTICE").performClick()
        compose.onNodeWithText("Practice Arena Simulator").assertIsDisplayed()
        capture("03-practice")
        compose.onNodeWithTag("practice_command").performScrollTo().performTextReplacement("Play Knight on the left")
        compose.onNodeWithText("Run in Practice Arena").performScrollTo().performClick()
        compose.waitUntil(15_000) {
            JsonParser.parseString(ZephyrusNative.getSimulatorSnapshotJson()).asJsonObject
                .getAsJsonArray("play_log")?.size() == 1
        }
        val snapshot = JsonParser.parseString(ZephyrusNative.getSimulatorSnapshotJson()).asJsonObject
        assertEquals("Knight", snapshot.getAsJsonArray("play_log")[0].asJsonObject["card"].asString)
        capture("04-practice-executed")
        compose.onNodeWithContentDescription("Expand HUD").performScrollTo()
        capture("04a-hud-compact")
        compose.onNodeWithContentDescription("Expand HUD").performClick()
        compose.onNodeWithContentDescription("Collapse HUD").performScrollTo()
        capture("04b-hud-expanded")
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        assertFalse("Visible but paused practice must suspend", SentinelController.snapshot.value.practiceMode)
        assertFalse(ZephyrusNative.isAudioAllowed())
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.onNodeWithText("Resume Practice Arena").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(SentinelController.snapshot.value.practiceMode) }
        compose.onNodeWithTag("nav_VOICE").performClick()
        compose.onNodeWithText("Voice & Audio").assertIsDisplayed()
        assertFalse("Leaving practice revokes audio", ZephyrusNative.isAudioAllowed())
        assertFalse(SentinelController.snapshot.value.practiceMode)
        capture("05-voice")
        compose.onNodeWithTag("nav_DECK").performClick()
        compose.onNodeWithText("Active Deck (8 cards)").assertIsDisplayed()
        capture("06-deck")
        compose.onNodeWithContentDescription("Performance").performClick()
        compose.onNodeWithText("Performance & Telemetry").assertIsDisplayed()
        capture("07-performance")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Settings & Privacy").assertIsDisplayed()
        capture("08-settings")
        runBlocking { SettingsRepository(compose.activity.applicationContext).setDeveloperDiagnostics(true) }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription("Developer Diagnostics").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Developer Diagnostics").performClick()
        compose.onNodeWithText("Deterministic Fixture Playback").assertIsDisplayed()
        capture("09-diagnostics")
        compose.onNodeWithText("Run 5-Sample Rust NLU Fixture").performClick()
        compose.onNodeWithText("Cancel =>", substring = true).assertExists()
        assertFalse("Diagnostics do not arm audio", ZephyrusNative.isAudioAllowed())
    }
}
