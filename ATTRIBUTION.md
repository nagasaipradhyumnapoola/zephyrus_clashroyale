# Open-Source Attribution & Provenance

ZEPHYRUS (`com.zephyrus.controller`) is an offline, game-scoped Clash Royale voice-to-action accessibility controller built on an MIT-licensed open-source foundation and substantially redesigned with a Rust native core, lifecycle state machine, bidirectional offline voice pipeline, live elixir engine, spatial calibration, command verification, and a new Jetpack Compose interface.

## Upstream Foundation License

The project retains the original MIT License copyright notice:

- **Original Foundation**: `Clash-Commander` (`com.yoyostudios.clashcompanion`)
- **Copyright**: `Copyright (c) 2026 Yoyo Studios`
- **License**: MIT License (see [LICENSE](LICENSE))

## Inherited & Third-Party Components

| Component | Purpose | License | Origin |
|---|---|---|---|
| **sherpa-onnx** | On-device VAD + Zipformer speech recognition runtime & JNI bindings (`com.k2fsa.sherpa.onnx`) | Apache-2.0 | [k2-fsa/sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) |
| **ONNX Runtime** | Native tensor inference runtime (`libonnxruntime.so`) | MIT | [microsoft/onnxruntime](https://github.com/microsoft/onnxruntime) |
| **Silero VAD** | Voice activity detection model | MIT | [snakers4/silero-vad](https://github.com/snakers4/silero-vad) |
| **cr-api-data (`card-data.json`)** | Clash Royale card metadata (IDs, names, elixir costs, types, descriptions) | MIT | RoyaleAPI Community Data |
| **Card Classifier (`card_classifier.ptl` / ONNX derivative)** | 103-class Clash Royale card-art classifier | See [MODEL_LICENSES.md](MODEL_LICENSES.md) | Inherited foundation asset |
| **Jetpack Compose & AndroidX** | UI toolkit, lifecycle, DataStore, Activity Compose | Apache-2.0 | Google / AOSP |
| **Kotlin & Coroutines** | Android platform language & structured concurrency | Apache-2.0 | JetBrains |
| **Rust std & crates (`jni`, `serde`, `serde_json`, `once_cell`)** | Native core engine, JNI boundary, deterministic logic | MIT / Apache-2.0 | Rust Ecosystem |

## Newly Engineered ZEPHYRUS Components

- `zephyrus-core` Rust crate (`intent`, `aliases`, `game_state`, `elixir`, `spatial`, `scheduler`, `validator`, `verify`, `knowledge`, `response`, `telemetry`, `session`, `delta`, `jni_bridge`)
- Game-scoped lifecycle controller (`Sentinel`, `Session`, `Guardian`) using `UsageStatsManager` / `AccessibilityService` foreground eligibility and strict out-of-game suspension
- Bidirectional offline TTS (`Echo`) with feedback modes (`Minimal`, `Normal`, `Beginner`, `Silent`) and TTS self-recognition echo gating
- Live elixir estimation engine and calibrated multi-aspect spatial engine
- Structured command lifecycle (`Recognized -> Interpreted -> Validated -> Pending -> Executing -> Verified / Failed / Cancelled / Expired`)
- Local practice arena simulator & deterministic test harness
- Completely new ZEPHYRUS Jetpack Compose UI and floating HUD
