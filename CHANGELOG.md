# Changelog

All notable engineering phases for **ZEPHYRUS** (`com.zephyrus.controller`) are documented here.

## Phase 5 — Vision & Game-State Intelligence
- Exported and quantized the 103-class card classifier to `card_classifier.onnx` (`1,629,630` bytes INT8, `32/32` Top-1 parity with PyTorch baseline) and removed `card_classifier.ptl` (`6.41 MB`).
- Implemented `c_shim/ort_bridge.c` (`ORT_API_VERSION 17`) in Rust (`vision.rs`) binding directly to the shared `libonnxruntime.so` bundled with `sherpa-onnx`.
- Implemented Rust `spatial.rs` (multi-aspect geometry + display inset calibration + card-type zone validation), `delta.rs` (selective ROI change detection), `elixir.rs` (0–10 pip live elixir estimator with occlusion detection), and `game_state.rs` (unified immutable snapshot).
- Updated `HandDetector` to reuse a single `IntArray` frame buffer with zero per-frame bitmap copies.
- Documented in [VISION_PIPELINE.md](VISION_PIPELINE.md).

## Phase 4 — Offline Bidirectional Voice Pipeline
- Implemented Rust NLU (`aliases.rs`, `knowledge.rs`, `intent.rs`, `response.rs`), streaming Zipformer (`20M int8`) + `silero_vad.int8.onnx`, and `EchoSpeechManager` offline TTS with echo gating.

## Phase 3 — Game-Scoped Lifecycle Controller
- Implemented `SentinelController` backed by Rust `SessionManager` (`LIFECYCLE.md`) with 9 states, screen lock/emergency stop, DataStore settings, and Tap-Tap / Drag-Drop Accessibility execution.

## Phase 2 — Rust Native Foundation
- Created `rust/zephyrus-core` (`error`, `session`, `telemetry`, `engine`, `jni_bridge`) with NDK builds for `arm64-v8a` and `x86_64`.

## Phase 1 — Product Foundation & Identity
- Migrated namespace/application ID to `com.zephyrus.controller`, replaced branding assets using the supplied logo, removed cloud dependencies, and established the design system.

## Phase 0 — Baseline Audit & Measurements
- Preserved `clash-commander-baseline`, performed byte-level baseline APK breakdown (`478,403,200` B), and documented attribution and model licenses.
