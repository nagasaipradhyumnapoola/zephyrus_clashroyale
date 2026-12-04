# Task Plan: ZEPHYRUS Voice-to-Action Clash Royale Controller

## Goal
Establish a verified project-specific agent skill environment and complete Phases 6–10 of ZEPHYRUS (`com.zephyrus.controller`), delivering an offline, game-scoped, Rust-accelerated Android voice-to-action controller with full Compose UI, <80 MB ARM64 release APK, emulator verification, and complete documentation.

Current user-approved milestone (2026-12-04): finish the local APK and simulator tests first. Live-match testing is explicitly deferred until an approved test environment exists. This does not authorize enabling a live adapter without evidence.

Latest user priority: publish the installable APK first and continue remaining tests later. Publish an explicitly unverified prerelease, not a stable/fully tested release. Known speech-recognition failure remains disclosed; live adapters remain disabled.

## Next Step

Immediate user priority: commit and push all work so far as a documented WIP snapshot before more engineering or contributor-widget changes. The latest Android run has four failures out of 36; resolve the failures listed in CURRENT_CHECKPOINT.md before claiming phase completion or publishing a verified RC2.
The old-model speech-prefix failure has a passing seven-phrase generated-audio regression using the alternative INT8 model and BPE context/deck bias. Run the full debug and minified-release instrumentation on the isolated `zephyrus-qa` emulator, inspect unobscured screenshots, verify signed RC2 size/signatures, update measured evidence, commit/push the verified phase and publish its source/APKs. Human speech/physical performance and live-game execution remain separate gates; no authorized live adapter/environment has been supplied.

## Current Phase
Phase 9 (regression fixes include gaps discovered in Phases 3–8)

## Phases

### Phase 0: Baseline Audit and Measurements
- [x] Clone upstream `Clash-Commander` (`clash-commander-baseline` branch) and configure `origin` (`nagasaipradhyumnapoola/zephyrus_clashroyale`)
- [x] Inspect baseline APK (`478,403,200` B) via ZIP Central Directory and record `APK_SIZE_REPORT.md`
- [x] Document provenance and licenses in `ATTRIBUTION.md` and `MODEL_LICENSES.md`
- **Status:** complete

### Phase 1: Product Foundation & Identity
- [x] Migrate namespace/applicationId to `com.zephyrus.controller`
- [x] Adapt supplied ZEPHYRUS logo across adaptive icons, splash, notification, and HUD
- [x] Remove cloud clients (`AnthropicClient`, `GeminiClient`, `RoboflowClient`), `okhttp3`, `coil-compose`, and API key configs
- [x] Establish ZEPHYRUS design tokens (`ZephyrusColors`, `ZephyrusTypography`, `ZephyrusSpacing`, `ZephyrusTheme`)
- **Status:** complete

### Phase 2: Rust Native Core & JNI Bridge
- [x] Create `rust/zephyrus-core` (`error`, `session`, `telemetry`, `engine`, `jni_bridge`)
- [x] Build `libzephyrus_core.so` for `arm64-v8a` and `x86_64` via Android NDK (`scripts/build_rust.ps1`)
- [x] Create typed `ZephyrusNative.kt` JNI wrapper and `RustJniIntegrationTest.kt`
- **Status:** complete

### Phase 3: Game-Scoped Lifecycle & Permissions
- [x] Implement 9-state deterministic FSM (`SessionManager` in Rust + `SentinelController` in Kotlin)
- [x] Enforce `com.supercell.clashroyale` foreground gating, screen lock/unlock, permission revocation, and Emergency Stop
- [x] Implement DataStore settings (`SettingsRepository`) and Accessibility gesture execution (`ZephyrusAccessibilityService`)
- **Status:** complete

### Phase 4: Offline Bidirectional Voice Pipeline
- [x] Implement streaming Zipformer (`20M int8`) + `silero_vad.int8.onnx` in `SpeechService.kt`
- [x] Implement Rust NLU (`aliases.rs`, `knowledge.rs`, `intent.rs`, `response.rs`)
- [x] Implement offline Android `TextToSpeech` (`EchoSpeechManager`) with priority queue, deduplication, and 3-layer echo gating
- **Status:** complete

### Phase 5: Vision, Live Elixir & Spatial Intelligence
- [x] Export/quantize 103-class classifier to `card_classifier.onnx` (`1,629,630` B INT8, 32/32 parity) and remove `card_classifier.ptl`
- [x] Implement `c_shim/ort_bridge.c` (`ORT_API_VERSION 17`) binding shared `libonnxruntime.so`
- [x] Implement Rust `spatial.rs`, `delta.rs`, `elixir.rs`, `game_state.rs`, `vision.rs` and zero-copy buffer reuse in `HandDetector.kt`
- **Status:** complete

### Phase 6: Skill Environment, Command Orchestration, Simulator & Outcome Verification
- [x] Audit & install verified upstream skills into `.agents/skills/`, create 20 `zephyrus-*` skills, `AGENTS.md`, `SKILLS.md`, and Planning-with-Files docs
- [x] Wire `validator.rs`, `scheduler.rs`, `verify.rs`, `simulator.rs` into `engine.rs` and `jni_bridge.rs`
- [x] Connect `ZephyrusNative.kt`, `CommandRouter.kt`, `HandDetector.kt`, and `OverlayManager.kt` end-to-end with verified status & latency reporting
- [x] Add comprehensive Rust unit tests (valid play, sequential, insufficient elixir, stale observation, cancel, session switch, duplicate, simulator) and verify `:app:assembleDebug`
- **Status:** complete

### Phase 7: Production Compose UI (8 Screens) & Floating HUD
- [ ] Implement & polish full Jetpack Compose UI (Home, Setup, Practice, Voice, Deck, Performance, Settings, Developer Diagnostics) with Material 3 + ZEPHYRUS tokens (`collectAsStateWithLifecycle`, 48dp targets, TalkBack semantics)
- [ ] Polish `OverlayManager` compact & expanded HUD with live elixir, confidence, command status, verified outcome, measured latency, mute & emergency stop
- [ ] Build, install on Android emulator (`lens-test`), capture screenshots of every screen, inspect visually, and fix defects
- **Status:** in_progress

### Phase 8: APK Size (<80 MB) & Runtime Performance Optimization
- [ ] Configure ABI splits (`arm64-v8a`), R8 full mode/shrinking (`r8-analyzer`), symbol stripping, Rust release `opt-level = "z"` + LTO
- [ ] Audit final `ZEPHYRUS-release-arm64-v8a.apk` size (<80 MB target) and runtime memory/CPU/thermal behavior
- **Status:** pending

### Phase 9: Integration, Emulator, Simulator, Privacy & Regression QA
- [ ] Run full Rust unit/integration suite, Kotlin unit tests, and Android instrumentation/UI tests on emulator
- [ ] Verify offline operation, permission denial/revocation, screen lock, foreground exit/re-entry, TTS echo gating, and simulator end-to-end flows
- **Status:** in_progress

### Phase 10: Documentation Suite, Benchmarks, Signed Release APK & GitHub Publish
- [ ] Complete `README.md`, `ARCHITECTURE.md`, `BUILD.md`, `TEST_REPORT.md`, `BENCHMARK_REPORT.md`, `APK_SIZE_REPORT.md`, `PRIVACY.md`, `CHANGELOG.md`, `RELEASE_INSTRUCTIONS.md`
- [ ] Build & verify signed `ZEPHYRUS-release-arm64-v8a.apk` with SHA-256 checksum
- [ ] Commit and push final release to `origin/main`
- **Status:** pending

## Decisions Made
| Decision | Rationale |
|----------|-----------|
| Hybrid Kotlin/Compose + Rust (`zephyrus-core`) architecture | Keeps Android platform APIs in Kotlin and deterministic, latency-critical state/NLU/vision/validation in safe Rust via typed JNI (`jni 0.21`). |
| Consolidate vision onto `libonnxruntime.so` via C shim (`ORT_API_VERSION 17`) | Eliminates `60.4 MB` ARM64 `libpytorch_jni_lite.so` while preserving `32/32` Top-1 card classification parity. |
| Native Antigravity `superpowers` plugin + `.agents/skills/` workspace skills | Avoids duplicating `superpowers` (v7.0.0) and `ui-ux-pro-max` while pinning Android, Compose, Rust, visual testing, and 20 `zephyrus-*` skills in git. |

## Errors Encountered
| Error | Resolution |
|-------|------------|
| `visual-app-skills` symlinks (`scripts`, `references/*.md`) checked out as path-stub text files on Windows | Resolved stubs during installation by copying actual `shared/scripts/*` and `shared/references/*` into `.agents/skills/native-android-test-visually/`. |
