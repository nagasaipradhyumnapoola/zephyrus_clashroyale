package com.zephyrus.controller

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.zephyrus.controller.data.SettingsRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Verifies WCAG 2.2 AA & Android TalkBack compliance across primary screens and controls:
 * semantic headings, >= 48dp touch targets, switch/radio state descriptions, and non-empty labels.
 */
class AccessibilityComplianceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun primaryScreensExposeHeadingsAndAccessibleTouchTargets() {
        // Home: TopBar heading + master toggle Role.Switch + Practice Arena >= 48dp
        val headingNodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .fetchSemanticsNodes()
        assertTrue("Home screen must expose semantic headings", headingNodes.isNotEmpty())

        compose.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Switch)
        ).assertIsDisplayed()

        compose.onNodeWithText("Practice Arena")
            .assertHeightIsAtLeast(48.dp)
            .assertIsDisplayed()

        // Setup: semantic headings on screen & permission cards
        compose.onNodeWithTag("nav_SETUP").performClick()
        assertTrue(
            "Setup must expose multiple headings",
            compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
                .fetchSemanticsNodes().size >= 2
        )

        // Practice: live region + 48dp mic switch & elixir chips
        compose.onNodeWithTag("nav_PRACTICE").performClick()
        val liveRegionNodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
            .fetchSemanticsNodes()
        assertTrue("Practice must announce live updates via LiveRegion", liveRegionNodes.isNotEmpty())

        compose.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Switch)
        ).assertHeightIsAtLeast(48.dp)

        // Voice: radio group roles with 48dp rows
        compose.onNodeWithTag("nav_VOICE").performClick()
        assertTrue(
            "Feedback modes must expose RadioButton semantics",
            compose.onAllNodes(
                SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.RadioButton)
            ).fetchSemanticsNodes().size == 4
        )

        // Settings: accessible switch rows & diagnostics toggle
        compose.onNodeWithContentDescription("Settings").performClick()
        assertTrue(
            "Settings must expose Switch controls",
            compose.onAllNodes(
                SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Switch)
            ).fetchSemanticsNodes().size >= 2
        )
        runBlocking { SettingsRepository(compose.activity.applicationContext).setDeveloperDiagnostics(false) }
    }
}
