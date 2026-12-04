---
name: zephyrus-architecture
description: Use when designing, refactoring, or reviewing cross-layer boundaries between Kotlin/Android services, Jetpack Compose UI, and the Rust zephyrus-core native engine in ZEPHYRUS.
---

# ZEPHYRUS Hybrid Architecture

## Scope
Governs module boundaries across the monorepo (`app/` Kotlin + Compose Android layer and `rust/zephyrus-core` native core) for `com.zephyrus.controller` (PS-AI-01: Voice-to-Action Clash Royale Controller).

## Activation Criteria
- **Use when:** Adding new subsystems, deciding whether logic belongs in Kotlin or Rust, modifying package layout, or auditing architectural drift.
- **Skip when:** Making isolated single-screen Compose styling tweaks (use `zephyrus-design-system`) or pure Rust internal refactors.

## Implementation Guidance
- **Kotlin / Jetpack Compose (`app/src/main/java/com/zephyrus/controller/`):** Owns Android platform integrations (`ComponentActivity`, `AccessibilityService`, `MediaProjection`, `ImageReader`, `AudioRecord`, `TextToSpeech`, `WindowManager` overlay, foreground services, runtime permissions, `DataStore`, and Compose UI).
- **Rust (`rust/zephyrus-core/src/`):** Owns deterministic, portable, allocation-sensitive processing (`session`, `intent`, `aliases`, `knowledge`, `response`, `vision`, `delta`, `elixir`, `spatial`, `game_state`, `validator`, `scheduler`, `verify`, `simulator`, `telemetry`, `engine`, `jni_bridge`).
- **Explicit Separation:** Keep execution (`ZephyrusAccessibilityService` / `PracticeSimulator`) decoupled from perception (`HandDetector` / `VisionPipeline`) and NLU (`IntentParser`).

## Constraints
- Zero cloud AI clients, remote APIs, telemetry SDKs, or autonomous gameplay ("autopilot") logic.
- Never rewrite Android platform callbacks (`MediaProjection`, `AudioRecord`, `TextToSpeech`, `AccessibilityService`) in Rust solely for branding.
- Every action requires explicit user voice intent; never invent or auto-play cards.

## Measurable Verification
- `cargo test` in `D:\Zephyrus\rust` passes 100% of unit tests.
- `./gradlew :app:assembleDebug` compiles cleanly with zero references to `com.yoyostudios.clashcompanion`, `AnthropicClient`, `GeminiClient`, or `RoboflowClient`.
- All architectural boundaries match [ARCHITECTURE.md](../../../ARCHITECTURE.md) and [RUST_CORE.md](../../../RUST_CORE.md).
