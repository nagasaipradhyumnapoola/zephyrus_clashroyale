---
name: zephyrus-rust-jni
description: Use when writing or auditing Rust modules in rust/zephyrus-core, C shims in c_shim/, externals in ZephyrusNative.kt, or NDK build scripts for libzephyrus_core.so.
---

# ZEPHYRUS Rust Core & JNI Bridge

## Scope
Covers safe Rust engineering, `jni` (`0.21`) boundary marshaling, `OnceLock<Mutex<ZephyrusEngine>>` synchronization, NDK cross-compilation (`arm64-v8a`, `x86_64`), and C ABI shims (`ort_bridge.c`).

## Activation Criteria
- **Use when:** Adding or modifying `#[no_mangle] pub extern "system"` JNI functions in `jni_bridge.rs`, `@JvmStatic external fun` declarations in `ZephyrusNative.kt`, `c_shim/`, or `scripts/build_rust.ps1`.
- **Pair with:** `rust-best-practices`, `rust-async-patterns`, `android-jni-security`.

## Implementation Guidance
- **Typed & Versioned Boundary:** Every JNI entry point maps 1:1 to a `ZephyrusNative` Kotlin method, exposes `CORE_VERSION`, and exchanges compact primitives or JSON DTOs rather than fine-grained per-field JNI callbacks.
- **Zero-Panic FFI:** Recover poisoned mutexes via `unwrap_or_else(|p| p.into_inner())`; never call `unwrap()`/`expect()` on untrusted JNI inputs or panic across FFI.
- **Zero Per-Frame Allocations:** Reuse `IntArray` pixel buffers in Kotlin (`HandDetector`) and preallocated `Vec<f32>` tensor buffers in `VisionPipeline`.
- **Safe Strings & Arrays:** Use `jni::JNIEnv::get_string` and `get_int_array_region` with explicit bounds checks and `ExceptionCheck()` safety. Keep `unsafe` confined strictly to `extern "C"` C-shim declarations (`ort_bridge.c`), never in application business logic.

## Constraints
- Target Android API 28+ (`minSdk = 28`, NDK `27.1.12297006`).
- Never cache `JNIEnv*` across threads or leak local references in loops.

## Measurable Verification
- `cargo clippy --all-targets -- -D warnings` and `cargo test` pass on host.
- `powershell -File scripts/build_rust.ps1` produces `libzephyrus_core.so` for both `arm64-v8a` and `x86_64` with zero linker errors.
- `RustJniIntegrationTest.kt` passes on Android emulator/device (`nativeGetVersion`, `nativeInitEngine`, health JSON).
