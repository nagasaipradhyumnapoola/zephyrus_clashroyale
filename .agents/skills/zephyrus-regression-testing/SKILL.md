---
name: zephyrus-regression-testing
description: Use when designing or running Rust unit tests, Kotlin unit tests, Compose UI tests, PracticeSimulator suites, or emulator ADB end-to-end QA in ZEPHYRUS.
---

# ZEPHYRUS Regression & Emulator Testing

## Scope
Covers automated testing across Rust (`cargo test`), JVM unit tests (`./gradlew testDebugUnitTest`), Android instrumentation (`connectedDebugAndroidTest`), `PracticeSimulator` scenarios, and ADB visual/lifecycle verification.

## Activation Criteria
- **Use when:** Adding any feature, fixing a bug (`BUGS.md`), running Phase 9 QA, or updating `TEST_REPORT.md`.
- **Pair with:** `test-driven-development`, `systematic-debugging`, `testing-setup`, `android-device-testing`, `android-e2e-verification`, `native-android-test-visually`.

## Implementation Guidance
- **Rust Deterministic Suite:** Test `session` (9-state FSM, lock, permission revocation, foreground exit), `intent` (single, sequential, queries, corrections, noise), `elixir` (`0..=10`, occluded, `1x`/`2x`/`3x`), `spatial` (aspect ratios, cutouts, card-type rejection), `validator` + `scheduler` + `verify` + `simulator` (valid, queued, insufficient elixir, stale, cancel, session switch, duplicate, failure).
- **Android Integration & UI:** Verify `RustJniIntegrationTest`, Compose screen states (loading, empty, permission-denied, standby, simulator), and `PracticeSimulator` offline voice/text-injected commands.
- **Emulator Lifecycle Matrix:** Test fresh APK install, permission grants/denials/revocation, screen off/on, rotation, low memory (`am send-trim-memory`), Emergency Stop, and offline flight-mode operation.
- **Environment Scope:** Limit ADB/automation interaction strictly to `com.zephyrus.controller` and authorized emulator/simulator environments.

## Constraints
- Never claim emulator or physical ARM64 device tests passed unless actually executed; explicitly distinguish emulator-verified vs physical-device-pending checks.

## Measurable Verification
- 100% pass rate on `cargo test` and `./gradlew testDebugUnitTest`.
- Connected emulator test run captures real `adb logcat` PID logs and PNG screenshots stored/inspected before reporting pass.
