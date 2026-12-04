# ZEPHYRUS Lifecycle & Privacy State Machine

## Explicit Lifecycle States (`LifecycleState` in `rust/zephyrus-core/src/session.rs`)

| State | Meaning | Audio Allowed | Vision Allowed | Overlay Visible |
|---|---|---|---|---|
| `DISABLED` | Master toggle is OFF | No | No | No |
| `STANDBY` | Armed, but `com.supercell.clashroyale` is not foreground | No | No | No |
| `NEEDS_PERMISSION` | Core permissions missing while game is eligible | No | No | No |
| `ACTIVATING` | Eligible game detected, initializing engines | Only if core ready | Only if consented | When overlay ready |
| `GAME_LOBBY` | Clash Royale foreground, pre-battle / lobby | Yes | Yes (standby scan) | Yes |
| `BATTLE_ACTIVE` | Active match (or explicitly launched Practice Mode) | Yes | Yes (live battle) | Yes |
| `PAUSED` | Screen locked or manually paused | No | No | Hidden / paused |
| `SESSION_ENDED` | Match completed, waiting for next match or exit | Yes (lobby) | Standby | Yes |
| `ERROR` | Recoverable subsystem failure | No | No | No |

## Session Isolation & Fail-Closed Guarantees
- Every transition into or out of an active session rotates `session_id` monotonically inside Rust `SessionManager`.
- `ZephyrusNative.isAudioAllowed()` is checked in Rust before `AudioRecord` starts and on every foreground/lock/permission transition.
- Leaving `com.supercell.clashroyale`, locking the screen, revoking permissions, or pressing Emergency Stop immediately halts `SpeechService`, pauses `ScreenCaptureService` and clears buffered frames, stops TTS output, invalidates pending command queues, and hides `OverlayManager`.
