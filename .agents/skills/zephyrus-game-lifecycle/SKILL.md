---
name: zephyrus-game-lifecycle
description: Use when modifying SentinelController, SessionManager, LifecycleState transitions, foreground package detection, MediaProjection/AudioRecord gating, screen lock handling, or Emergency Stop.
---

# ZEPHYRUS Game-Scoped Lifecycle Controller

## Scope
Enforces strict `com.supercell.clashroyale`-scoped activation, 9-state deterministic FSM transitions, session ID rotation, permission recovery, and fail-closed suspension.

## Activation Criteria
- **Use when:** Editing `rust/zephyrus-core/src/session.rs`, `SentinelController.kt`, `ZephyrusAccessibilityService.kt`, `ScreenCaptureService.kt`, or notification/overlay emergency stop actions.
- **Pair with:** `zephyrus-privacy`, `android-permissions-security`, `android-background-work`.

## Implementation Guidance
- **9 Explicit States (`LifecycleState`):** `DISABLED`, `STANDBY`, `NEEDS_PERMISSION`, `ACTIVATING`, `GAME_LOBBY`, `BATTLE_ACTIVE`, `PAUSED`, `SESSION_ENDED`, `ERROR`.
- **Master Toggle Primacy:** One master toggle moves between `DISABLED` and active eligibility (`STANDBY` / `ACTIVATING`). Never require users to manually boot six separate services. Do not auto-start listening on reboot or cold process launch.
- **Monotonic `session_id`:** Every entry into or exit from an active game session rotates `session_id` in Rust `SessionManager`. All frames, transcripts, commands, and verifications carry `session_id` and are rejected if stale.
- **Foreground & Lock Priority:** `com.supercell.clashroyale` loss, `ACTION_SCREEN_OFF`, permission revocation, or `ACTION_EMERGENCY_STOP` immediately: (1) halts `SpeechService` mic capture, (2) stops `EchoSpeechManager` TTS, (3) pauses `ScreenCaptureService` and clears buffered frames, (4) invalidates pending `CommandScheduler` queues, and (5) hides `OverlayManager`.
- **Practice Mode Exception:** Only runs when explicitly launched inside ZEPHYRUS UI (`PracticeSimulator`) and terminates immediately when Practice Mode closes or ZEPHYRUS loses foreground.

## Constraints
- Never capture, analyze, or listen outside `com.supercell.clashroyale` (or active explicit Practice Mode).
- Never bypass Android `MediaProjection` single-session consent or restricted settings dialogs.

## Measurable Verification
- Rust `session::tests::*` pass (`standby_outside_clash_royale_blocks_audio`, `activates_only_in_clash_royale_and_invalidates_on_exit`, `lock_screen_pauses_and_blocks_audio`, `revoking_permission_during_match_suspends_immediately`, `practice_mode_requires_zephyrus_foreground`).
- Emulator/device logcat verifies `isAudioAllowed() == false` and overlay hidden within 100 ms of leaving Clash Royale or pressing Emergency Stop.
