# Changelog

All notable engineering phases for **ZEPHYRUS** (`com.zephyrus.controller`) are documented here.

## Phase 6 — Command Orchestration & Outcome Verification
- Implemented Rust `validator.rs` (session eligibility, confidence gating, card-in-hand, elixir reliability/affordability, observation freshness, spatial legality), `scheduler.rs` (ordered bounded FIFO, TTL expiry, cancellation, session invalidation), `verify.rs` (post-action observable verification via simulator ack, hand slot cycling, and elixir delta without blind retries), and `simulator.rs` (deterministic 4-card hand + 4-card cycle queue + 1x/2x/3x elixir regeneration).
- Wired Kotlin `CommandRouter` directly to Rust orchestration, supporting both live Accessibility gesture execution (`TAP_TAP` and `DRAG_DROP`) and local Practice Arena execution with monotonic latency telemetry.

## Phase 5 — Vision & Game-State Intelligence
- Exported and quantized `card_classifier.onnx` (`1,629,630` B INT8), implemented `c_shim/ort_bridge.c` (`ORT_API_VERSION 17`) in Rust `vision.rs`, and built `spatial.rs`, `delta.rs`, `elixir.rs`, and `game_state.rs`.

## Phase 4 — Offline Bidirectional Voice Pipeline
- Implemented Rust NLU (`aliases.rs`, `knowledge.rs`, `intent.rs`, `response.rs`), streaming Zipformer (`20M int8`) + `silero_vad.int8.onnx`, and `EchoSpeechManager` offline TTS with echo gating.

## Phase 3 — Game-Scoped Lifecycle Controller
- Implemented `SentinelController` backed by Rust `SessionManager` (`LIFECYCLE.md`) with 9 states, screen lock/emergency stop, and DataStore settings.

## Phase 2 — Rust Native Foundation
- Created `rust/zephyrus-core` (`error`, `session`, `telemetry`, `engine`, `jni_bridge`) with NDK builds for `arm64-v8a` and `x86_64`.

## Phase 1 — Product Foundation & Identity
- Migrated namespace/application ID to `com.zephyrus.controller`, replaced branding assets using the supplied logo, removed cloud dependencies, and established the design system.

## Phase 0 — Baseline Audit & Measurements
- Preserved `clash-commander-baseline`, performed byte-level baseline APK breakdown (`478,403,200` B), and documented attribution and model licenses.
