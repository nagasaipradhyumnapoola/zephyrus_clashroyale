# Changelog

All notable engineering phases for **ZEPHYRUS** (`com.zephyrus.controller`) are documented here.

## Phase 1 — Product Foundation & Identity
- Migrated Android namespace and `applicationId` to `com.zephyrus.controller` with label `ZEPHYRUS` and tagline `Your voice. Your arena.`.
- Processed the user-supplied crest logo into adaptive launcher icons (`mipmap-anydpi-v26`), legacy density icons, monochrome notification icons, Android 12+ splash icon, and brand drawable (`zephyrus_crest.png`).
- Removed cloud AI clients (`AnthropicClient`, `GeminiClient`, `RoboflowClient`, `OpusCoach`, `ArenaDetector`), `INTERNET` permission, `okhttp3`, `coil-compose`, and `pytorch_android_lite` dependency.
- Added `POST_NOTIFICATIONS`, `androidx.datastore:datastore-preferences`, `androidx.core:core-splashscreen`, and `ZEPHYRUS` design system tokens (`ZephyrusColors`, `ZephyrusTypography`, `ZephyrusSpacing`, `ZephyrusTheme`, documented in [UI_DESIGN_SYSTEM.md](UI_DESIGN_SYSTEM.md)).
- Verified clean `:app:assembleDebug` build (`BUILD SUCCESSFUL`).

## Phase 0 — Baseline Audit & Measurements
- Preserved the upstream baseline on branch `clash-commander-baseline`.
- Performed a byte-level ZIP Central Directory audit of the `478,403,200`-byte (`456.24 MiB`) baseline APK.
- Audited all Gradle dependencies, assets, Android permissions, services, and model licenses.
- Established [APK_SIZE_REPORT.md](APK_SIZE_REPORT.md), [ATTRIBUTION.md](ATTRIBUTION.md), [MODEL_LICENSES.md](MODEL_LICENSES.md), and [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md).
