# ZEPHYRUS UI Design System

## Brand Foundation
- **Product**: ZEPHYRUS (`Your voice. Your arena.`)
- **Brand Mark**: Monochrome white-on-obsidian geometric crest (`res/drawable-nodpi/zephyrus_crest.png`), adapted across adaptive launcher icons (`mipmap-anydpi-v26`), legacy icons, Android 12+ splash screen (`Theme.Zephyrus.Splash`), monochrome notification icon (`ic_zephyrus_notification`), and floating HUD badge.
- **Visual Direction**: Minimal, deliberate, near-black and charcoal surfaces with zero generic gradients, zero glowing borders, and zero chatbot bubbles.

## Color Tokens (`ZephyrusColors`)
| Token | Hex | Usage |
|---|---|---|
| `Background` | `#09090B` | Primary canvas & splash background |
| `Surface` | `#121216` | Primary container & navigation surface |
| `SurfaceElevated` | `#1A1A20` | Interactive panels & HUD container |
| `SurfacePressed` | `#23232B` | Pressed/selected states |
| `BorderSubtle` | `#27272F` | 1dp hairline dividers and borders |
| `BorderActive` | `#3F3F4C` | Focused / armed outline |
| `TextPrimary` | `#F4F4F5` | Primary headings & readable body |
| `TextSecondary` | `#A1A1AA` | Supporting descriptions |
| `TextMuted` | `#92929E` | Labels & telemetry metadata |
| `Accent` | `#38BDF8` | Active listening, live elixir telemetry & primary actions |
| `StatusReady` | `#34D399` | Verified outcome & ready indicators |
| `StatusWarning` | `#FBBF24` | Permission needed & caution indicators |
| `StatusError` | `#F87171` | Failure & emergency stop states |

## Typography & Spacing
- Native system sans-serif (`FontFamily.SansSerif`) and monospace (`FontFamily.Monospace`) for telemetry timings — zero bundled multi-megabyte font files.
- Minimum interactive touch target: `48.dp` (`ZephyrusSpacing.minTouchTarget`).
- Base spacing unit: `4.dp` / `8.dp` / `12.dp` / `16.dp` / `24.dp`, corner radius `10.dp`.

## Accessibility Commitments
- Every status indicator pairs color with explicit text and icon/symbol (never color alone).
- Content descriptions on crest, controls, mute/stop triggers, and floating HUD toggles for TalkBack compatibility.
- Respects display cutouts and system bars (`statusBarsPadding`, `navigationBarsPadding`).
