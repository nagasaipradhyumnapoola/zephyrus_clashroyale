<p align="center"><img src="logo.png" alt="ZEPHYRUS crest" width="120"></p>

# ZEPHYRUS

**Your voice. Your arena.**

**Repository owner and ZEPHYRUS maintainer:** [Naga Sai (@nagasaipradhyumnapoola)](https://github.com/nagasaipradhyumnapoola).

**Current main is a work-in-progress checkpoint:** the latest complete Android run has four failures out of 36 tests. See [CURRENT_CHECKPOINT.md](CURRENT_CHECKPOINT.md). Published RC1 APKs are separate, earlier artifacts; no verified RC2 is claimed.

**Experimental prerelease:** the signed APK is being published at the user's request before remaining end-to-end tests. A known streaming-recognition issue truncates spoken commands. Typed Practice is the currently demonstrated execution path. See TEST_REPORT.md before use.

An Android voice-to-action controller with local streaming speech recognition, Kotlin/Compose platform integration and a real Rust/JNI core.

## Current capability

ZEPHYRUS interprets explicit card/position commands, answers hand/elixir/card questions, checks resources and freshness, preserves order and verifies local simulator outcomes. Eight native Compose screens share a compact/expanded Compose HUD.

**Real-game action dispatch is blocked in this build.** No publisher-authorized adapter or authorization evidence has been supplied. The local Practice Arena is the execution environment. No autonomous strategy, unattended play, injection, hidden state or cloud reasoning is provided.

Implemented does not mean accepted against every target. See [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md), [TEST_REPORT.md](TEST_REPORT.md) and [BENCHMARK_REPORT.md](BENCHMARK_REPORT.md). Physical ARM64 testing, microphone accuracy, real-match vision and acoustic latency remain separate gates.

## Downloads and complete project files

- [ARM64 phone APK](https://github.com/nagasaipradhyumnapoola/zephyrus_clashroyale/releases/download/v1.0.0-rc.1/ZEPHYRUS-v1.0.0-arm64-v8a.apk)
- [Release files, emulator APK, checksums and documentation](https://github.com/nagasaipradhyumnapoola/zephyrus_clashroyale/releases/tag/v1.0.0-rc.1)
- [Source with bundled offline models and native inference libraries](https://github.com/nagasaipradhyumnapoola/zephyrus_clashroyale/releases/download/v1.0.0-rc.1/ZEPHYRUS-source-with-offline-models.zip)

The Git repository contains the project source, tests, build scripts and documentation. The source archive additionally contains the ignored speech models and native libraries for ARM64 and x86_64; its manifest records the exact snapshot and file hashes. Signing credentials remain private. See [BUILD.md](BUILD.md) for installed toolchain requirements and [REPOSITORY_HISTORY.md](REPOSITORY_HISTORY.md) for the preserved history.

## Try the execution pipeline

1. Install the ARM64 APK on a compatible phone, or the separate x86_64 build on an emulator. Android 9 / API 28 is the minimum.
2. Open **Practice**. Text practice needs no microphone, accessibility, overlay or capture permission.
3. With the default deck, try **"Play Knight on the left, then Fireball the right bridge"**.
4. Inspect the hand, next card, elixir, queue, play log and verification status. Speech latency remains unmeasured for typed input.
5. Try **"What cards do I have?"**, **"How much elixir do I have?"**, **"What can I play?"** and **"Cancel"**.
6. Voice practice is a separate explicit microphone opt-in. Grant microphone permission and enable it while visible. Install an offline English system TTS voice for spoken feedback. Backgrounding suspends practice; **Resume Practice Arena** restarts with microphone off.

Unsupported, negated, hypothetical or ambiguous requests are rejected. This is a constrained intent engine. Card availability, aliases and model coverage limit execution.

## Lifecycle and architecture

The master toggle arms standby. Foreground detection uses `com.supercell.clashroyale`. Capture/audio/overlays need Android permissions and current eligibility; actions additionally need a publisher-authorized adapter, unavailable here. Lock, foreground/permission loss, stop and session changes revoke work. Projection needs system consent; microphone services may require visible user activation.

```mermaid
flowchart LR
  Voice[AudioRecord + local VAD / Zipformer] --> JNI[Typed Kotlin / JNI]
  Text[Explicit Practice text] --> JNI
  Frames[Consented eligible frames] --> JNI
  JNI --> Rust[Rust intent + state + validation + queue]
  Rust --> Sim[Local PracticeSimulator]
  Rust --> Gate[Publisher adapter: blocked]
  Sim --> Verify[Verification + telemetry]
  Rust --> Echo[Eligible native offline TTS]
  Verify --> UI[Compose screens + HUD]
```

## Engineering and evidence

- [ARCHITECTURE.md](ARCHITECTURE.md) / [ENGINES.md](ENGINES.md)
- [RUST_CORE.md](RUST_CORE.md) / [LIFECYCLE.md](LIFECYCLE.md)
- [VOICE_PIPELINE.md](VOICE_PIPELINE.md) / [VISION_PIPELINE.md](VISION_PIPELINE.md)
- [UI_DESIGN_SYSTEM.md](UI_DESIGN_SYSTEM.md)
- [BUILD.md](BUILD.md) / [RELEASE_INSTRUCTIONS.md](RELEASE_INSTRUCTIONS.md)
- [TEST_REPORT.md](TEST_REPORT.md) / [BENCHMARK_REPORT.md](BENCHMARK_REPORT.md) / [APK_SIZE_REPORT.md](APK_SIZE_REPORT.md)
- [PRIVACY.md](PRIVACY.md) / [ATTRIBUTION.md](ATTRIBUTION.md) / [MODEL_LICENSES.md](MODEL_LICENSES.md)

Runtime inference uses bundled models and no INTERNET permission, API key or backend. Build dependencies and system voice installation may need network access.

## Provenance

ZEPHYRUS extends the MIT-licensed [Clash-Commander](https://github.com/youssofal/Clash-Commander) foundation. Required upstream and third-party notices are retained in [LICENSE](LICENSE) and [ATTRIBUTION.md](ATTRIBUTION.md).

`clash-commander-baseline` remains at upstream `d627a26`. The MIT notice remains in [LICENSE](LICENSE). The inherited YOLO-derived classifier has unresolved redistribution obligations in [MODEL_LICENSES.md](MODEL_LICENSES.md); repository MIT licensing alone does not resolve model licensing.
