---
name: zephyrus-design-system
description: Use when designing or implementing any Compose screen, overlay HUD, theme token, typography, spacing, icon, or accessibility attribute in ZEPHYRUS.
---

# ZEPHYRUS Native Compose Design System

## Scope
Enforces ZEPHYRUS's obsidian/charcoal native Android visual identity (`UI_DESIGN_SYSTEM.md`), 8-screen architecture, compact/expanded floating HUD, and TalkBack/WCAG accessibility in Jetpack Compose + Material 3.

## Activation Criteria
- **Use when:** Building or reviewing `app/src/main/java/com/zephyrus/controller/ui/**`, `OverlayManager.kt`, `res/values/themes.xml`, or any visual element.
- **Pair with:** `ui-ux-pro-max`, `android-ui-engineering`, `android-accessibility`, `wcag-audit-patterns`, `edge-to-edge`, `adaptive`, `native-android-test-visually`.

## Implementation Guidance
- **Authoritative Palette (`ZephyrusColors`):** `Background` `#09090B`, `Surface` `#121216`, `SurfaceElevated` `#1A1A20`, `SurfacePressed` `#23232B`, `BorderSubtle` `#27272F`, `BorderActive` `#3F3F4C`, `TextPrimary` `#F4F4F5`, `TextSecondary` `#A1AA`, `TextMuted` `#71717A`, `Accent` `#38BDF8`, `StatusReady` `#34D399`, `StatusWarning` `#FBBF24`, `StatusError` `#F87171`.
- **Brand Identity:** Use `res/drawable-nodpi/zephyrus_crest.png` (adapted from user-supplied `logo.png`). Never generate replacement logos.
- **Required Screens (plus Simulator):** Home (Master ON/OFF toggle, lifecycle status, Clash Royale install check, setup readiness, Open Clash Royale action), Setup (Accessibility, Mic, Overlay, Screen Capture, Notification, Offline TTS voice check), Voice (preview, rate, pitch, volume, feedback mode, mic test), Deck (8 cards, elixir costs, aliases, model compatibility badges), Simulator (Practice Arena mode), Performance (APK size, model size, RAM, real latency metrics), Settings (privacy, accessibility, theme, reset, upstream licenses), Developer Diagnostics (hidden behind developer toggle: logs, fixtures, test report).
- **Floating HUD (`OverlayManager`):** Compact mode (minimal footprint, listening status, elixir pill, mute/stop) and Expanded mode (transcript, command status, measured latency, optional hand). Never cover Clash Royale hand cards, elixir bar, or arena controls.
- **Accessibility & Edge-to-Edge:** `>= 48.dp` touch targets, `contentDescription` on every meaningful icon/crest/button, text+icon paired with color, `statusBarsPadding`/`navigationBarsPadding`, and explicit loading/error/empty/permission-denied/standby/active states.

## Constraints
- **STRICT NATIVE RULE:** Implement strictly in Kotlin + Jetpack Compose + Material 3. NEVER introduce React, Tailwind CSS, WebViews, HTML UIs, Clash Commander blue/gold themes, AI gradients, glowing borders, or chatbot bubbles.

## Measurable Verification
- All screens and HUD modes are installed on Android emulator, screenshotted via `adb` (`native-android-test-visually` / `android-screenshot`), and visually inspected for contrast, clipping, cutout overlap, and 48dp touch targets.
- `screen-reader-testing` / Compose semantics checks pass on interactive controls.
