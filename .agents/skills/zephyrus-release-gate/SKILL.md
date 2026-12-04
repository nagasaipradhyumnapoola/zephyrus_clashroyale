---
name: zephyrus-release-gate
description: Use when preparing the signed ARM64 release APK, checking release readiness, verifying checksums, or executing final pre-release checks in ZEPHYRUS.
---

# ZEPHYRUS Release Gate & Artifact Verification

## Scope
Enforces the final release checklist before producing `ZEPHYRUS-release-arm64-v8a.apk` and declaring a release ready.

## Activation Criteria
- **Use when:** Running Phase 8/10 release builds, signing APKs, verifying `RELEASE_INSTRUCTIONS.md`, or completing final verification.
- **Pair with:** `verification-before-completion`, `zephyrus-apk-optimization`, `zephyrus-privacy`.

## Implementation Guidance
- **Pre-Release Gates:**
  1. All Rust (`cargo test`, `cargo clippy`) and Gradle tests pass after the final edit.
  2. `ZEPHYRUS-release-arm64-v8a.apk` exists in the documented release directory (`release/` or `app/build/outputs/apk/release/`), is `< 80 MB`, and includes all offline STT, VAD, and ONNX card-classifier models.
  3. `apksigner verify --verbose --print-certs` succeeds cleanly on the release APK.
  4. SHA-256 checksum generated via `Get-FileHash -Algorithm SHA256` and recorded in `RELEASE_INSTRUCTIONS.md`.
  5. Private keystores (`.jks`, `.keystore`, passwords) are excluded via `.gitignore` and never committed or printed.
  6. All 8 Compose screens and compact/expanded HUD inspected visually via real screenshots.
  7. All required deliverables exist and reflect observed reality (`README.md`, `ARCHITECTURE.md`, `BUILD.md`, `TEST_REPORT.md`, `BENCHMARK_REPORT.md`, `APK_SIZE_REPORT.md`, `PRIVACY.md`, `ATTRIBUTION.md`, `MODEL_LICENSES.md`, `CHANGELOG.md`).

## Constraints
- Never claim an APK exists or passes verification without running the build and `apksigner` after the final code change.

## Measurable Verification
- `Test-Path <release-apk>`, `(Get-Item <release-apk>).Length -lt 83886080`, `apksigner verify` exit code `0`, and `git status` shows zero untracked secrets.
