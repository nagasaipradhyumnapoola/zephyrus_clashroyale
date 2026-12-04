---
name: zephyrus-apk-optimization
description: Use when configuring Gradle splits, R8 minification, ProGuard keep rules, native symbol stripping, Cargo release LTO profiles, or auditing APK size in ZEPHYRUS.
---

# ZEPHYRUS APK Size & Packaging Optimization

## Scope
Drives release APK size from the `478.40 MB` baseline down to `< 80 MB` (`arm64-v8a` offline-ready release, stretch `<= 50 MB`) without breaking JNI, Compose, or ONNX Runtime.

## Activation Criteria
- **Use when:** Editing `app/build.gradle.kts`, `proguard-rules.pro`, `rust/Cargo.toml` / `rust/zephyrus-core/Cargo.toml`, `scripts/build_rust.ps1`, or `APK_SIZE_REPORT.md`.
- **Pair with:** `r8-analyzer`, `zephyrus-model-optimization`.

## Implementation Guidance
- **ABI-Specific Release Packaging:** Enable `splits { abi { isEnable = true; reset(); include("arm64-v8a"); isUniversalApk = false } }` (for release builds; keep `x86_64` available for emulator debug/QA).
- **R8 & Resource Shrinking:** Keep `isMinifyEnabled = true` and `isShrinkResources = true` in release; audit blast radius with `r8-analyzer` (`analyze.py`) and retain strict keep rules only for `com.zephyrus.controller.nativecore.ZephyrusNative` and `com.k2fsa.sherpa.onnx.*` JNI classes/methods.
- **Rust Size Profile:** Configure `[profile.release]` with `opt-level = "z"`, `lto = true`, `codegen-units = 1`, `panic = "abort"`, `strip = "symbols"`, and run NDK `llvm-strip` on `libzephyrus_core.so` so Gradle never ships unstripped debug symbols.
- **Asset Hygiene:** Compress card art, avoid bundling multi-MB custom fonts (`FontFamily.SansSerif`/`Monospace`), and never duplicate model weights between `assets/` and `filesDir` unless required by C file paths.

## Constraints
- Never strip JNI entry points required by `ZephyrusNative` or `sherpa-onnx`.
- Report actual byte-level ZIP Central Directory breakdown in `APK_SIZE_REPORT.md` — never estimate.

## Measurable Verification
- `ZEPHYRUS-release-arm64-v8a.apk` size `< 80 MB` (`83,886,080` bytes), including all offline STT, VAD, and card-classifier models.
- Zero `R8` missing-class warnings and verified launch + JNI execution on release build.
