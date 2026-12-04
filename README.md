<p align="center"><img src="logo.png" alt="ZEPHYRUS crest" width="120"></p>

# ZEPHYRUS — Offline Voice-to-Action Clash Royale Controller

**Your voice. Your arena.**

Maintained by [Naga Sai (@nagasaipradhyumnapoola)](https://github.com/nagasaipradhyumnapoola) · Version `1.0.0-rc.2`

ZEPHYRUS (`com.zephyrus.controller`) is a **100% offline, low-latency Android accessibility controller** built for hands-free Clash Royale gameplay using streaming on-device speech recognition (`sherpa-onnx` Zipformer + Silero VAD), INT8 hand-card vision (`card_classifier.onnx`), real-time elixir bar estimation, spatial arena coordinate mapping, and a deterministic **Rust/JNI core (`zephyrus-core`)** with a native **Jetpack Compose** control app and floating live HUD.

---

## PS-AI-01 Alignment: Problem & Scenario Mapping

Built for **PS-AI-01 (Voice-to-Action Clash Royale Controller)** — enabling accessibility players, challenge streamers, and hands-free multitaskers to command matches naturally without touching the screen:

| PS-AI-01 Requirement | Implementation in ZEPHYRUS | Module(s) |
|---|---|---|
| **Offline, sub-second streaming voice recognition** | Streaming Zipformer (`en-2023-06-26` INT8) + Silero VAD (`int8`) with 512 ms circular pre-roll ring, dynamic per-deck hotword biasing, and zero-allocation audio loop | [SpeechService.kt](app/src/main/java/com/zephyrus/controller/speech/SpeechService.kt), [hotwords.txt](app/src/main/assets/hotwords.txt) |
| **Natural sequential callouts** (*"Drop Valkyrie in the middle, then Fireball the right bridge"*) | Conversational normalization, alias & typo resolution across 100+ cards, sequential command splitter, lane/bridge/king-tower parser, negation/hypothetical rejection | [intent.rs](rust/zephyrus-core/src/intent.rs), [aliases.rs](rust/zephyrus-core/src/aliases.rs) |
| **Live hand & next-card recognition** | Consolidated ONNX Runtime C shim classifying 4 active hand slots + next card (`103` classifier logits) over double-buffered MediaProjection bitmaps | [ort_bridge.c](rust/zephyrus-core/c_shim/ort_bridge.c), [HandDetector.kt](app/src/main/java/com/zephyrus/controller/detection/HandDetector.kt) |
| **Elixir bar tracking (`1x` / `2x` / `3x`)** | Color-calibrated pixel elixir estimation with occlusion detection, regeneration tracking, and card cost / Mirror validation | [elixir.rs](rust/zephyrus-core/src/elixir.rs), [validator.rs](rust/zephyrus-core/src/validator.rs) |
| **Arena lanes, bridges & coordinate placement** | Resolution-independent spatial calibrator mapping `left_bridge`, `right_bridge`, `center`, `behind_king`, `pocket`, and tile zones | [spatial.rs](rust/zephyrus-core/src/spatial.rs), [CommandRouter.kt](app/src/main/java/com/zephyrus/controller/command/CommandRouter.kt) |
| **Sequential scheduling & outcome verification** | Deterministic elixir-gated queue, instant `Cancel` / `Stop` cancellation, and post-play verification across hand cycle changes | [scheduler.rs](rust/zephyrus-core/src/scheduler.rs), [verify.rs](rust/zephyrus-core/src/verify.rs) |
| **Live floating overlay HUD** | Compact & expanded Jetpack Compose HUD showing elixir, last transcript, pending queue, reaction speed (ms), and 1-tap `Emergency Stop` | [ZephyrusHud.kt](app/src/main/java/com/zephyrus/controller/ui/components/ZephyrusHud.kt), [OverlayManager.kt](app/src/main/java/com/zephyrus/controller/overlay/OverlayManager.kt) |
| **Hands-free UI & TalkBack accessibility** | WCAG 2.2 AA contrast, semantic headings, `LiveRegionMode.Polite` voice/elixir updates, `>= 48.dp` targets, offline Android TTS confirmations | [ACCESSIBILITY.md](ACCESSIBILITY.md), [EchoSpeechManager.kt](app/src/main/java/com/zephyrus/controller/speech/EchoSpeechManager.kt) |
| **Fail-closed privacy & offline security** | Zero `INTERNET` permission, `allowBackup="false"`, game-scoped 9-state FSM with monotonic session tokens, Practice Arena isolation | [SECURITY.md](SECURITY.md), [session.rs](rust/zephyrus-core/src/session.rs) |

> **Publisher Scope Boundary:** Live game gesture dispatch requires an explicitly authorized publisher adapter (`CommandRouter.hasVerifiedPublisherAuthorization = false` by default). Out of the box, the entire end-to-end voice, card/elixir/validation, queue scheduling, spoken TTS feedback, and floating HUD pipeline executes live inside the built-in **Practice Arena** (`PracticeSimulator`). No autonomous play or cloud AI is included.

---

## Architecture Overview

```mermaid
flowchart LR
  Voice["AudioRecord + Silero VAD + Zipformer INT8"] --> JNI["Typed Kotlin / JNI Bridge"]
  Frames["Single-App / Full-Screen MediaProjection + ONNX Vision"] --> JNI
  Text["Practice Arena Command Input"] --> JNI
  JNI --> Rust["Rust zephyrus-core (Intent + Elixir + Spatial + Validator + Scheduler)"]
  Rust --> Sim["Local PracticeSimulator"]
  Rust --> Gate["Authorized Publisher Dispatch Gate"]
  Sim --> Verify["Outcome Verification & Percentile Telemetry"]
  Rust --> Echo["Offline System TTS & Acoustic Echo Gate"]
  Verify --> UI["8 Modular Compose Screens + Live Floating HUD"]
```

---

## Quick Start & APK Selection (`1.0.0-rc.2`)

1. **Choose the right APK** from [GitHub Releases](https://github.com/nagasaipradhyumnapoola/zephyrus_clashroyale/releases):
   - **Android Phones / Physical Devices (ARM64):** `ZEPHYRUS-v1.0.0-rc.2-arm64-v8a.apk` (`71.4 MB`)
   - **Windows / Linux PC Emulators (Intel/AMD x86_64):** `ZEPHYRUS-v1.0.0-rc.2-x86_64.apk` (`72.2 MB`)
   - Minimum OS: Android 9 (API 28) · Target SDK: Android 15 (API 35) · 16 KB page-size aligned (`arm64-v8a`).
2. **Play End-to-End in Practice Arena:**
   - Open **Practice** tab.
   - Try voice commands (toggle **Practice Mic**) or typed commands such as:
     - *"Play Knight on the left, then Fireball the right bridge"*
     - *"Drop Valkyrie in the middle, then Fireball the right bridge"*
     - *"What cards do I have?"*, *"How much elixir do I have?"*, *"Cancel"*, *"Stop"*
   - Toggle **Expand** on the floating **Practice HUD** to watch live elixir regeneration, hand cycling, play logs, queue counts, and verification status.
3. **Device Setup (Optional Permissions for Live Scope):**
   - **Accessibility Service** (sideloaded Android 13+: enable *Allow restricted settings* in App Info first).
   - **Screen Capture Consent** (supports both *"A single app"* and *"Entire screen"* on Android 14+).
   - **Microphone, Notifications, Screen Overlay, and Offline System TTS Voice**.

---

## Engineering Verification Summary

| Suite | Scope | Result |
|---|---|---|
| **Rust Core (`cargo test` / `clippy`)** | Intent parser, 100+ card knowledge base, elixir estimator, spatial calibrator, 9-state session FSM, PracticeSimulator, telemetry | See [TEST_REPORT.md](TEST_REPORT.md) |
| **Android JVM Unit Tests (`testDebugUnitTest`)** | Speech safety timeline & echo filter, bundled 103-card/103-class contracts, manifest security & privacy invariants | See [TEST_REPORT.md](TEST_REPORT.md) |
| **Debug & R8 Release Instrumentation (`emulator-5556`)** | Native ONNX 5-ROI smoke test, 8-phrase offline Zipformer speech pipeline, 500-scenario/1000-action stress benchmark, Compose 8-screen flow + HUD + Accessibility compliance, live MediaProjection/AppOps lifecycle | See [TEST_REPORT.md](TEST_REPORT.md) & [BENCHMARK_REPORT.md](BENCHMARK_REPORT.md) |

---

## Key Documentation

- [ARCHITECTURE.md](ARCHITECTURE.md) · [RUST_CORE.md](RUST_CORE.md) · [ENGINES.md](ENGINES.md)
- [VOICE_PIPELINE.md](VOICE_PIPELINE.md) · [VISION_PIPELINE.md](VISION_PIPELINE.md) · [LIFECYCLE.md](LIFECYCLE.md)
- [ACCESSIBILITY.md](ACCESSIBILITY.md) · [SECURITY.md](SECURITY.md) · [PRIVACY.md](PRIVACY.md)
- [TEST_REPORT.md](TEST_REPORT.md) · [BENCHMARK_REPORT.md](BENCHMARK_REPORT.md) · [APK_SIZE_REPORT.md](APK_SIZE_REPORT.md)
- [BUILD.md](BUILD.md) · [RELEASE_INSTRUCTIONS.md](RELEASE_INSTRUCTIONS.md) · [CHANGELOG.md](CHANGELOG.md)

## Provenance & Licenses

ZEPHYRUS extends the MIT-licensed [Clash-Commander](https://github.com/youssofal/Clash-Commander) foundation. All upstream copyright and third-party model/runtime notices remain preserved in [LICENSE](LICENSE), [ATTRIBUTION.md](ATTRIBUTION.md), and [MODEL_LICENSES.md](MODEL_LICENSES.md).
