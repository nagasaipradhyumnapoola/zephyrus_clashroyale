# Changelog

All notable engineering phases for **ZEPHYRUS** (`com.zephyrus.controller`) are documented here.

## Phase 2 — Rust Native Foundation
- Created the `rust/zephyrus-core` workspace (`error`, `session`, `telemetry`, `engine`, `jni_bridge`) with LTO and size/performance release profile.
- Integrated `scripts/build_rust.ps1` and Gradle `:app:buildRustCore` (`preBuild` dependency) using Android NDK `27.1.12297006` for `arm64-v8a` (`352,744` B) and `x86_64` (`383,360` B).
- Added typed Kotlin JNI bridge (`ZephyrusNative.kt`) and Android instrumentation test (`RustJniIntegrationTest.kt`), wired `MainActivity` to initialize Rust on startup.
- Verified `cargo test` (4/4 passing) and full Android APK packaging.

## Phase 1 — Product Foundation & Identity
- Migrated Android namespace and `applicationId` to `com.zephyrus.controller` with label `ZEPHYRUS` and tagline `Your voice. Your arena.`.
- Processed the user-supplied crest logo into adaptive launcher icons, legacy density icons, monochrome notification icons, Android 12+ splash icon, and `zephyrus_crest.png`.
- Removed cloud AI clients, `INTERNET` permission, `okhttp3`, `coil-compose`, and `pytorch_android_lite` dependency.
- Established `ZEPHYRUS` design system tokens (`UI_DESIGN_SYSTEM.md`).

## Phase 0 — Baseline Audit & Measurements
- Preserved the upstream baseline on branch `clash-commander-baseline`.
- Performed byte-level ZIP Central Directory audit of the `478,403,200`-byte baseline APK and documented attribution and model licenses.
