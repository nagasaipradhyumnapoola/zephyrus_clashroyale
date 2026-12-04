# Changelog

All notable engineering phases for **ZEPHYRUS** (`com.zephyrus.controller`) are documented here.

## Phase 4 — Offline Bidirectional Voice Pipeline
- Implemented Rust NLU (`aliases.rs`, `knowledge.rs`, `intent.rs`, `response.rs`) supporting single/sequential commands, inline corrections, hand/elixir/affordability/card/mechanic/zone queries, cancellation, pause/resume, feedback modes, and ambiguity clarification.
- Switched offline ASR from the 180 MiB offline model to streaming English Zipformer (`20M int8`, `33.54 MiB`) + `silero_vad.int8.onnx` (`212 KB`) via `OnlineRecognizer`.
- Implemented `EchoSpeechManager` using Android native offline `TextToSpeech` with priority, deduplication, TTL expiry, earcon fallback, `AcousticEchoCanceler`, and output-aware microphone gating.
- Updated `scripts/bootstrap_sherpa_deps.ps1` and documented the pipeline in [VOICE_PIPELINE.md](VOICE_PIPELINE.md).

## Phase 3 — Game-Scoped Lifecycle Controller
- Implemented `SentinelController` backed by Rust `SessionManager` (`LIFECYCLE.md`) with 9 states, screen-lock receiver, emergency stop notifications, DataStore settings, and Tap-Tap / Drag-Drop Accessibility execution.

## Phase 2 — Rust Native Foundation
- Created the `rust/zephyrus-core` workspace (`error`, `session`, `telemetry`, `engine`, `jni_bridge`) with NDK cross-compilation for `arm64-v8a` and `x86_64`.

## Phase 1 — Product Foundation & Identity
- Migrated namespace/application ID to `com.zephyrus.controller`, replaced all branding assets using the supplied logo, removed cloud dependencies, and established the design system.

## Phase 0 — Baseline Audit & Measurements
- Preserved `clash-commander-baseline`, performed byte-level baseline APK breakdown (`478,403,200` B), and documented attribution and model licenses.
