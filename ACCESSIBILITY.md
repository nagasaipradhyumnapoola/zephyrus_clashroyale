# Accessibility Architecture & Verification (`ACCESSIBILITY.md`)

ZEPHYRUS is built specifically to enable hands-free mobile strategy play for motor-accessibility users while keeping the Android control app itself fully compliant with Android Accessibility / WCAG 2.2 AA standards.

## 1. Hands-Free Motor Accessibility Design

- **Zero-Touch Arena Control:** Voice commands support sequential plays (*"Drop Valkyrie in the middle, then Fireball the right bridge"*), queries (*"What cards do I have?"*, *"How much elixir do I have?"*, *"What can I play?"*), novice explanations, and instant cancellation (*"Cancel"*, *"Stop"*).
- **Multi-Modal Confirmations:** Offline system TTS spoken feedback (`EchoSpeechManager`) works alongside earcons and the floating `ZephyrusHud` status overlay so players never need to look away from the arena or tap small UI controls.
- **Safety Guarantees:** Single-app MediaProjection support (`Android 14+`), fail-closed `Emergency Stop` in both HUD and persistent foreground notifications, and instant pause upon lock or background transition.

## 2. Jetpack Compose UI & TalkBack Compliance

- **Heading Hierarchy:** Every top bar title and section header across all 8 screens carries `Modifier.semantics { heading() }`.
- **Live Regions:** Dynamic spoken transcripts, command execution statuses, elixir gauges, play logs, and HUD details expose `LiveRegionMode.Polite` so TalkBack announces updates without stealing focus.
- **Merged Semantic Elements:** `ZephyrusMasterTogglePanel`, `ReadinessBadge`, `MetricRow`, `DeckScreen` cards, and `SettingsScreen` / `PracticeScreen` toggle rows merge descendants and provide explicit `Role.Switch` / `Role.RadioButton` + `stateDescription` (`Selected`/`Not selected`, `Active`/`Off`, `Enabled`/`Disabled`).
- **Minimum Touch Targets:** Interactive buttons, navigation controls, filters (`1x`/`2x`/`3x`), switches, and HUD actions enforce `defaultMinSize(minHeight = 48.dp)` (`heightIn(min = 48.dp)`).
- **High-Contrast Color Tokens:** `ZephyrusColors` dark obsidian background (`#09090B`) pairs with high-contrast text (`#F8FAFC`), sky accent (`#38BDF8`), emerald ready (`#22C55E`), and coral error (`#F43F5E`) tokens.
- **Automated Verification:** Verified via `AccessibilityComplianceTest` and `ZephyrusHudTest` under Jetpack Compose UI testing across both Debug and R8-minified Release builds.
