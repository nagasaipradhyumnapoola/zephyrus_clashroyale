<p align="center"><img src="logo.png" alt="ZEPHYRUS crest" width="120"></p>

# ZEPHYRUS — Offline Voice-to-Action Clash Royale Controller

**Your voice. Your arena.**

Maintained by [Naga Sai (@nagasaipradhyumnapoola)](https://github.com/nagasaipradhyumnapoola) · Version `1.0.0-rc.2`

[![CI](https://github.com/nagasaipradhyumnapoola/zephyrus_clashroyale/actions/workflows/ci.yml/badge.svg)](https://github.com/nagasaipradhyumnapoola/zephyrus_clashroyale/actions/workflows/ci.yml)

ZEPHYRUS (`com.zephyrus.controller`) is an **offline Android voice-to-action controller** for PS-AI-01, designed to make game controls more accessible through spoken instructions. It currently lets users practice voice and typed commands in a local simulator.

Under the hood, it uses on-device speech recognition (`sherpa-onnx` Zipformer + Silero VAD), an INT8 hand-card classifier, elixir estimation, spatial arena mapping, a **Rust/JNI core** and a native **Jetpack Compose** app and HUD.

**Current release scope:** spoken or typed requests execute in the local Practice Arena simulator. Real Clash Royale actions remain disabled until a publisher-authorized adapter is supplied. Generated-audio and emulator tests verify integration; human speech accuracy, physical ARM64 performance and complete real matches remain unverified. See [test evidence](TEST_REPORT.md) and [evaluation mapping](EVALUATION_EVIDENCE.md).

---

## PS-AI-01 Alignment: Problem & Scenario Mapping

Built for **PS-AI-01 (Voice-to-Action Clash Royale Controller)** — enabling accessibility players, challenge streamers, and hands-free multitaskers to command matches naturally without touching the screen:

| PS-AI-01 Requirement | Implementation in ZEPHYRUS | Module(s) |
|---|---|---|
| **Offline streaming voice recognition** | Zipformer (`en-2023-06-26` INT8) + Silero VAD with a 512 ms pre-roll ring, deck hotwords and reusable PCM buffers; actual acoustic latency targets remain unmeasured | [SpeechService.kt](app/src/main/java/com/zephyrus/controller/speech/SpeechService.kt), [hotwords.txt](app/src/main/assets/hotwords.txt) |
| **Natural sequential callouts** (*"Drop Valkyrie in the middle, then Fireball the right bridge"*) | Conversational normalization, alias & typo resolution across 100+ cards, sequential command splitter, lane/bridge/king-tower parser, negation/hypothetical rejection | [intent.rs](rust/zephyrus-core/src/intent.rs), [aliases.rs](rust/zephyrus-core/src/aliases.rs) |
| **Live hand & next-card recognition** | Consolidated ONNX Runtime C shim classifying 4 active hand slots + next card (`103` classifier logits) over double-buffered MediaProjection bitmaps | [ort_bridge.c](rust/zephyrus-core/c_shim/ort_bridge.c), [HandDetector.kt](app/src/main/java/com/zephyrus/controller/detection/HandDetector.kt) |
| **Elixir state and affordability** | Pixel estimation with occlusion rejection, regeneration and Mirror validation; Practice supports 1x/2x/3x fixtures. Automatic live phase detection remains incomplete | [elixir.rs](rust/zephyrus-core/src/elixir.rs), [validator.rs](rust/zephyrus-core/src/validator.rs) |
| **Arena lanes, bridges & coordinate placement** | Resolution-independent spatial calibrator mapping `left_bridge`, `right_bridge`, `center`, `behind_king`, `pocket`, and tile zones | [spatial.rs](rust/zephyrus-core/src/spatial.rs), [CommandRouter.kt](app/src/main/java/com/zephyrus/controller/command/CommandRouter.kt) |
| **Sequential scheduling & outcome verification** | Deterministic elixir-gated queue, instant `Cancel` / `Stop` cancellation, and post-play verification across hand cycle changes | [scheduler.rs](rust/zephyrus-core/src/scheduler.rs), [verify.rs](rust/zephyrus-core/src/verify.rs) |
| **Live floating overlay HUD** | Compact & expanded Jetpack Compose HUD showing elixir, last transcript, pending queue, reaction speed (ms), and 1-tap `Emergency Stop` | [ZephyrusHud.kt](app/src/main/java/com/zephyrus/controller/ui/components/ZephyrusHud.kt), [OverlayManager.kt](app/src/main/java/com/zephyrus/controller/overlay/OverlayManager.kt) |
| **Accessible native controls** | Semantic headings, live regions, switch/radio roles, tested touch targets and text-token contrast, offline TTS confirmations; full TalkBack / hands-free setup acceptance remains open | [ACCESSIBILITY.md](ACCESSIBILITY.md), [EchoSpeechManager.kt](app/src/main/java/com/zephyrus/controller/speech/EchoSpeechManager.kt) |
| **Fail-closed privacy & offline security** | Zero `INTERNET` permission, `allowBackup="false"`, game-scoped 9-state FSM with monotonic session tokens, Practice Arena isolation | [SECURITY.md](SECURITY.md), [session.rs](rust/zephyrus-core/src/session.rs) |

> **Publisher scope:** `CommandRouter.hasVerifiedPublisherAuthorization = false`. Practice exercises voice/intent, simulated hand/elixir state, validation, ordered scheduling and outcome verification. The Android vision test separately executes five regions through the real ONNX classifier using synthetic pixels; it does not measure real-match recognition accuracy. No autonomous play or cloud inference is included.

---

## Architecture Overview

```mermaid
flowchart LR
  Voice["AudioRecord + Silero VAD + Zipformer INT8"] --> JNI["Typed Kotlin / JNI Bridge"]
  Frames["Consent-Based Full-Display MediaProjection + ONNX Vision"] --> JNI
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
   - **Android Phones (ARM64):** `ZEPHYRUS-v1.0.0-rc.2-arm64-v8a.apk` (`75.827 MB`; built/signed, physical execution unverified)
   - **Windows / Linux PC Emulators (Intel/AMD x86_64):** `ZEPHYRUS-v1.0.0-rc.2-x86_64.apk` (`76.674 MB`; verified on API35 emulator)
   - The custom `ZEPHYRUS-source-and-offline-assets-rc2.zip` release asset includes source and runtime models; GitHub's automatic source ZIP needs the documented bootstrap.
   - Minimum OS: Android 9 (API 28) · Target SDK: Android 15 (API 35) · 16 KB page-size aligned (`arm64-v8a`).
2. **Play End-to-End in Practice Arena:**
   - Open **Practice** tab.
   - For voice, grant Android's microphone request and explicitly enable **Practice Mic**. Bundled models must load before recording starts; wait for Android's microphone indicator before speaking. The switch represents voice opt-in, not an acoustic-readiness measurement.
   - Try voice commands (toggle **Practice Mic**) or typed commands such as:
     - *"Play Knight on the left, then Fireball the right bridge"*
     - *"Drop Valkyrie in the middle, then Fireball the right bridge"*
     - *"What cards do I have?"*, *"How much elixir do I have?"*, *"Cancel"*, *"Stop"*
   - Toggle **Expand** on the floating **Practice HUD** to watch live elixir regeneration, hand cycling, play logs, queue counts, and verification status.
3. **Device Setup (Optional Permissions for Live Scope):**
   - **Accessibility Service** (sideloaded Android 13+: enable *Allow restricted settings* in App Info first).
   - **Screen Capture Consent:** full-display sharing, paused outside eligible game scope. Single-app and split-screen capture are unsupported because source/layout validation is incomplete.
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
- [EVALUATION_EVIDENCE.md](EVALUATION_EVIDENCE.md) — six evaluation areas with implementation, evidence and remaining limits
- [TEST_REPORT.md](TEST_REPORT.md) · [BENCHMARK_REPORT.md](BENCHMARK_REPORT.md) · [APK_SIZE_REPORT.md](APK_SIZE_REPORT.md)
- [BUILD.md](BUILD.md) · [RELEASE_INSTRUCTIONS.md](RELEASE_INSTRUCTIONS.md) · [CHANGELOG.md](CHANGELOG.md)

## Real release screenshots

Captured from the signed APK on the isolated Android emulator, with focused-window checks. [All screenshots](docs/screenshots/rc2).

<p>
<img src="docs/screenshots/rc2/01-home.png" alt="ZEPHYRUS home and explicit game-action boundary" width="220">
<img src="docs/screenshots/rc2/03-practice.png" alt="Local Practice Arena, microphone off by default" width="220">
<img src="docs/screenshots/rc2/04b-hud-expanded.png" alt="Expanded native HUD showing a verified simulator placement" width="220">
<img src="docs/screenshots/rc2/05-voice.png" alt="Offline voice output modes and controls" width="220">
</p>

## Provenance & Licenses

ZEPHYRUS extends the MIT-licensed [Clash-Commander](https://github.com/youssofal/Clash-Commander) foundation. All upstream copyright and third-party model/runtime notices remain preserved in [LICENSE](LICENSE), [ATTRIBUTION.md](ATTRIBUTION.md), and [MODEL_LICENSES.md](MODEL_LICENSES.md).
