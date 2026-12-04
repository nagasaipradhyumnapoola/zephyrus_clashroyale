---
name: zephyrus-privacy
description: Use when auditing permissions, AndroidManifest.xml, DataStore persistence, foreground services, MediaProjection consent, logging, or privacy guarantees in ZEPHYRUS.
---

# ZEPHYRUS Privacy, Security & Permission Compliance

## Scope
Enforces zero-network offline operation, least-privilege Android permissions, game-scoped capture/audio boundaries, ephemeral memory handling, and transparent `PRIVACY.md` documentation.

## Activation Criteria
- **Use when:** Modifying `AndroidManifest.xml`, `SettingsRepository.kt`, `ScreenCaptureService.kt`, `SpeechService.kt`, `MainActivity.kt` permission flows, or `PRIVACY.md`.
- **Pair with:** `zephyrus-game-lifecycle`, `android-permissions-security`, `android-intent-security`.

## Implementation Guidance
- **Minimal Manifest Permissions:** Keep only `RECORD_AUDIO`, `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`, `POST_NOTIFICATIONS` (API 33+), `BIND_ACCESSIBILITY_SERVICE`, and `<queries>` for `com.supercell.clashroyale`. Remove `INTERNET` permission if not needed for any local operation (or verify zero outbound connections).
- **Pre-Request Rationale:** Explain why each sensitive permission is needed before triggering system settings/dialogs.
- **No Persistent Raw Capture:** Never save raw microphone audio, PCM dumps, or MediaProjection screen frames to internal/external storage by default. Store only minimal preferences (`SettingsRepository` DataStore) and active deck config.
- **Zero Secrets & Zero Bypass:** No API keys, hidden APIs, root checks, anti-cheat evasion, or automated bypass of Android restricted settings / projection consent dialogs.
- **Emergency Stop Everywhere:** Expose immediate kill/stop in both the floating HUD and persistent foreground notification (`ACTION_EMERGENCY_STOP`).

## Constraints
- If any permission is revoked at runtime, immediately transition to `NEEDS_PERMISSION` / `PAUSED` and surface actionable recovery UI.

## Measurable Verification
- `PRIVACY.md` matches actual `AndroidManifest.xml` permissions and `SettingsRepository` keys 1:1.
- Static scan confirms zero `OkHttp`, `HttpURLConnection`, `Retrofit`, `Firebase`, `Supabase`, or hardcoded API keys.
- Emulator test verifies permission denial/revocation cleanly suspends audio/vision without crashing.
