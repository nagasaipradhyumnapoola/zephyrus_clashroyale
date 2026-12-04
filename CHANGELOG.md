# Changelog

All notable engineering phases for **ZEPHYRUS** (`com.zephyrus.controller`) are documented here.

## Phase 8 — APK Size & Performance Optimization
- Configured ABI splits (`arm64-v8a` and `x86_64`), R8 full code & resource shrinking, `debugSymbolLevel = "NONE"`, Gson ProGuard keep rules, and release APK signing in [app/build.gradle.kts](file:///d:/Zephyrus/app/build.gradle.kts) (excluding keystore secrets from git).
- Fixed all `OrtStatus*` unused-result warnings in [ort_bridge.c](file:///d:/Zephyrus/rust/zephyrus-core/c_shim/ort_bridge.c) and verified zero Clippy/C compiler warnings.
- Built and verified signed `ZEPHYRUS-v1.0.0-arm64-v8a.apk` at **`60,847,813` bytes (`58.03 MiB`)**, an **87.28% reduction** from the `478,403,200`-byte baseline (`APK_SIZE_REPORT.md`).

## Phase 7 — Production UI & Floating HUD
- Rebuilt the entire frontend in Jetpack Compose using the ZEPHYRUS near-black/charcoal design system across 8 screens: `Home` (64dp accessible master toggle + readiness), `Setup` (permission explanations + offline TTS installer check), `Practice` (live local simulator with regenerating elixir and hand cycling), `Voice` (feedback modes, rate/pitch/volume, VAD sensitivity, offline voice preview), `Deck` (active cards, elixir costs, tap-to-explain, link import), `Performance` (real APK/model/RAM/latency telemetry), `Settings` (Tap-Tap vs Drag-Drop, privacy audit, licenses, developer toggle), and `Diagnostics` (developer-only NLU fixture playback + Rust health JSON).
- Rebuilt `OverlayManager` as a compact/expanded draggable floating HUD showing the supplied crest, live VAD activity, elixir + confidence, latest transcript/status, measured latency, hand + queue, and mute/stop controls.

## Phase 6 — Command Orchestration & Verification
- Implemented Rust `validator.rs`, `scheduler.rs`, `verify.rs`, and `simulator.rs`, and wired Kotlin `CommandRouter` to Rust orchestration.

## Phase 5 — Vision & Game-State Intelligence
- Consolidated card classification onto ONNX Runtime (`card_classifier.onnx` INT8), implemented `ort_bridge.c`, `spatial.rs`, `delta.rs`, `elixir.rs`, and `game_state.rs`.

## Phase 4 — Offline Bidirectional Voice Pipeline
- Implemented Rust NLU (`aliases.rs`, `knowledge.rs`, `intent.rs`, `response.rs`), streaming Zipformer (`20M int8`) + `silero_vad.int8.onnx`, and `EchoSpeechManager` offline TTS with echo gating.

## Phase 3 — Game-Scoped Lifecycle Controller
- Implemented `SentinelController` backed by Rust `SessionManager` (`LIFECYCLE.md`) with 9 states, screen lock/emergency stop, and DataStore settings.

## Phase 2 — Rust Native Foundation
- Created `rust/zephyrus-core` with NDK cross-compilation for `arm64-v8a` and `x86_64`.

## Phase 1 — Product Foundation & Identity
- Migrated namespace/application ID to `com.zephyrus.controller`, replaced branding assets using the supplied logo, removed cloud dependencies, and established the design system.

## Phase 0 — Baseline Audit & Measurements
- Preserved `clash-commander-baseline`, performed byte-level baseline APK breakdown (`478,403,200` B), and documented attribution and model licenses.
