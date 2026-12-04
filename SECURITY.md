# Security Policy & Privacy Guarantees (`SECURITY.md`)

ZEPHYRUS (`com.zephyrus.controller`) is designed on a **fail-closed, zero-network, on-device** architecture.

## Core Security Boundaries

1. **Zero Network Egress:** `AndroidManifest.xml` declares no `INTERNET`, `ACCESS_NETWORK_STATE`, or telemetry permissions, sets `android:allowBackup="false"`, and sets `android:usesCleartextTraffic="false"`. Speech recognition (Zipformer + Silero VAD), voice feedback (system offline TTS), vision classification (`card_classifier.onnx`), and orchestration (`libzephyrus_core.so`) run locally on device.
2. **Game-Scoped Activation & Monotonic Session Tokens:** Every session transition (master disarm, foreground change away from `com.supercell.clashroyale`, screen lock, permission loss, or emergency stop) rotates a monotonic session token inside the Rust FSM (`rust/zephyrus-core/src/session.rs`), immediately rejecting stale audio frames, stale video frames, and pending queued actions.
3. **Ephemeral In-Memory Processing:** `AudioRecord` PCM chunks and `MediaProjection` RGBA bitmaps live strictly in volatile RAM and are released/recycled cleanly on teardown or pause. Neither audio nor screen frames are written to disk or persisted across restarts.
4. **Exported Component & Intent Hygiene:** All background services (`ScreenCaptureService`, `SpeechService`) have `android:exported="false"`, internal notification `PendingIntent`s use `FLAG_IMMUTABLE`, explicit package scoping is applied to internal emergency-stop broadcasts, and `ZephyrusAccessibilityService` requires explicit system Accessibility opt-in.
5. **Memory-Safe Native Core & Hardened C Shim:** Core command parsing, state validation, and scheduling execute in Rust (`zephyrus-core`), while the minimal C bridge (`c_shim/ort_bridge.c`) validates pointers, bounds, and cleans up dynamic library handles on every initialization failure path.

## Supported Versions & Reporting

| Version | Supported |
|---|---|
| `1.0.0-rc.2` | Active |
| `< 1.0.0-rc.2` | Security fixes applied forward |

Please report suspected vulnerabilities privately via GitHub Security Advisories on `nagasaipradhyumnapoola/zephyrus_clashroyale` with reproduction details.
