package com.zephyrus.controller.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.activity.compose.BackHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zephyrus.controller.MainActivity
import com.zephyrus.controller.R
import com.zephyrus.controller.data.SettingsRepository
import com.zephyrus.controller.data.ZephyrusSettings
import com.zephyrus.controller.ui.screens.*
import com.zephyrus.controller.ui.theme.ZephyrusColors
import com.zephyrus.controller.ui.theme.ZephyrusTypography

enum class ZephyrusRoute(val label: String) {
    HOME("Home"),
    SETUP("Setup"),
    PRACTICE("Practice"),
    VOICE("Voice"),
    DECK("Deck"),
    PERFORMANCE("Performance"),
    SETTINGS("Settings"),
    DIAGNOSTICS("Diagnostics")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZephyrusAppShell(activity: MainActivity, settingsRepo: SettingsRepository) {
    val settings by settingsRepo.settingsFlow.collectAsStateWithLifecycle(initialValue = ZephyrusSettings())
    var currentRoute by remember { mutableStateOf(ZephyrusRoute.HOME) }
    BackHandler(enabled = currentRoute != ZephyrusRoute.HOME) { currentRoute = ZephyrusRoute.HOME }

    Scaffold(
        containerColor = ZephyrusColors.Background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ZephyrusColors.Background,
                    titleContentColor = ZephyrusColors.TextPrimary
                ),
                title = {
                    Text(
                        text = currentRoute.label,
                        style = ZephyrusTypography.Headline,
                        modifier = Modifier.semantics { heading() }
                    )
                },
                actions = {
                    IconButton(onClick = { currentRoute = ZephyrusRoute.PERFORMANCE }) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_nav_perf),
                            contentDescription = "Performance",
                            tint = if (currentRoute == ZephyrusRoute.PERFORMANCE) ZephyrusColors.Accent else ZephyrusColors.TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(onClick = { currentRoute = ZephyrusRoute.SETTINGS }) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_nav_settings),
                            contentDescription = "Settings",
                            tint = if (currentRoute == ZephyrusRoute.SETTINGS) ZephyrusColors.Accent else ZephyrusColors.TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    if (settings.developerDiagnosticsEnabled) {
                        IconButton(onClick = { currentRoute = ZephyrusRoute.DIAGNOSTICS }) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_nav_diag),
                                contentDescription = "Developer Diagnostics",
                                tint = if (currentRoute == ZephyrusRoute.DIAGNOSTICS) ZephyrusColors.Accent else ZephyrusColors.TextSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = ZephyrusColors.Surface,
                tonalElevation = 0.dp
            ) {
                val items = remember {
                    listOf(
                        Triple(ZephyrusRoute.HOME, "Home", R.drawable.ic_nav_home),
                        Triple(ZephyrusRoute.SETUP, "Setup", R.drawable.ic_nav_setup),
                        Triple(ZephyrusRoute.PRACTICE, "Practice", R.drawable.ic_nav_practice),
                        Triple(ZephyrusRoute.VOICE, "Voice", R.drawable.ic_nav_voice),
                        Triple(ZephyrusRoute.DECK, "Deck", R.drawable.ic_nav_deck),
                    )
                }
                items.forEach { (route, label, iconRes) ->
                    NavigationBarItem(
                        modifier = Modifier.testTag("nav_${route.name}"),
                        selected = currentRoute == route,
                        onClick = { currentRoute = route },
                        icon = {
                            Icon(
                                painter = painterResource(id = iconRes),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        label = { Text(label, style = ZephyrusTypography.Caption, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = ZephyrusColors.Accent,
                            selectedTextColor = ZephyrusColors.Accent,
                            unselectedIconColor = ZephyrusColors.TextSecondary,
                            unselectedTextColor = ZephyrusColors.TextSecondary,
                            indicatorColor = ZephyrusColors.AccentMuted
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ZephyrusColors.Background)
                .padding(innerPadding)
        ) {
            when (currentRoute) {
                ZephyrusRoute.HOME -> HomeScreen(
                    activity = activity,
                    onOpenSetup = { currentRoute = ZephyrusRoute.SETUP },
                    onOpenPractice = { currentRoute = ZephyrusRoute.PRACTICE }
                )
                ZephyrusRoute.SETUP -> SetupScreen(activity)
                ZephyrusRoute.PRACTICE -> PracticeScreen(activity)
                ZephyrusRoute.VOICE -> VoiceScreen(settingsRepo)
                ZephyrusRoute.DECK -> DeckScreen(activity)
                ZephyrusRoute.PERFORMANCE -> PerformanceScreen()
                ZephyrusRoute.SETTINGS -> SettingsScreen(settingsRepo)
                ZephyrusRoute.DIAGNOSTICS -> DiagnosticsScreen()
            }
        }
    }
}
