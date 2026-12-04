# Accessibility Architecture & Verification (`ACCESSIBILITY.md`)

ZEPHYRUS implements native accessible controls and voice actions in explicitly activated Practice. This is an implementation report, not a certification of full WCAG or TalkBack conformance.

## 1. Hands-Free Motor Accessibility Design

- **Zero-Touch Arena Control:** Voice commands support sequential plays (*"Drop Valkyrie in the middle, then Fireball the right bridge"*), queries (*"What cards do I have?"*, *"How much elixir do I have?"*, *"What can I play?"*), novice explanations, and instant cancellation (*"Cancel"*, *"Stop"*).
- **Multi-Modal Confirmations:** Offline system TTS spoken feedback (`EchoSpeechManager`) works alongside earcons and the floating `ZephyrusHud` status overlay so players never need to look away from the arena or tap small UI controls.
- **Scope and stop controls:** Full-display MediaProjection consent on the tested configuration, Emergency Stop in HUD/notifications, and session invalidation on lock/background transitions. Single-app and split-screen acceptance remain unsupported.

## 2. Jetpack Compose UI & TalkBack Compliance

- **Heading Hierarchy:** Every top bar title and section header across all 8 screens carries `Modifier.semantics { heading() }`.
- **Live Regions:** Dynamic spoken transcripts, command execution statuses, elixir gauges, play logs, and HUD details expose `LiveRegionMode.Polite` so TalkBack announces updates without stealing focus.
- **Merged Semantic Elements:** `ZephyrusMasterTogglePanel`, `ReadinessBadge`, `MetricRow`, `DeckScreen` cards, and `SettingsScreen` / `PracticeScreen` toggle rows merge descendants and provide explicit `Role.Switch` / `Role.RadioButton` + `stateDescription` (`Selected`/`Not selected`, `Active`/`Off`, `Enabled`/`Disabled`).
- **Minimum Touch Targets:** Interactive buttons, navigation controls, filters (`1x`/`2x`/`3x`), switches, and HUD actions enforce `defaultMinSize(minHeight = 48.dp)` (`heightIn(min = 48.dp)`).
- **High-Contrast Color Tokens:** `ZephyrusColors` dark obsidian background (`#09090B`) pairs with high-contrast text (`#F8FAFC`), sky accent (`#38BDF8`), emerald ready (`#22C55E`), and coral error (`#F43F5E`) tokens.
- **Automated Verification:** `AccessibilityComplianceTest` and `ZephyrusHudTest` check selected roles, touch targets and HUD controls. `ColorContrastTest` checks actual primary/secondary/muted text tokens on four opaque UI surfaces against 4.5:1. The former muted token failed at 3.23–4.12:1 and was corrected. See TEST_REPORT.md for actual Debug/Release results.

## Acceptance still required

Full human TalkBack traversal, all rendered color combinations, large-font coverage, different motor/speech needs and physical acoustic echo remain unverified. Semantics tests alone do not establish conformance.

Initial Android permissions/setup require interaction through the OS or the user's chosen assistive technology. Pause/Stop disable the microphone; Resume requires an explicit visible UI action. Fully hands-free setup/navigation has not been established. TTS gates recognition during playback and a 320 ms tail; spoken interruption during feedback is unsupported. Use Minimal/Silent or the visible Emergency Stop control.

Practice is an action simulator with hand/elixir/queue verification, not a complete Clash Royale match. Live game actions remain disabled pending a publisher-authorized adapter.
