# ZEPHYRUS Rust Native Core (`zephyrus-core`)

`zephyrus-core` is the reusable, platform-independent processing engine compiled to `libzephyrus_core.so` for `arm64-v8a` and `x86_64` via the Android NDK (`build_rust.ps1`) and invoked through `com.zephyrus.controller.nativecore.ZephyrusNative`.

## Module Architecture (`rust/zephyrus-core/src/`)
- `lib.rs` — Core version metadata (`CORE_VERSION`) and public module exports.
- `error.rs` — Typed `ZephyrusError` and `ZephyrusResult<T>` error contracts.
- `session.rs` — `SessionManager`, `LifecycleState` (`Disabled`, `Standby`, `NeedsPermission`, `Activating`, `GameLobby`, `BattleActive`, `Paused`, `SessionEnded`, `Error`), session token rotation, foreground eligibility, and fail-closed audio gating.
- `telemetry.rs` — Monotonic pipeline latency breakdown (`SpeechOnset`, `SpeechEndpoint`, `RecognitionComplete`, `IntentComplete`, `ValidationComplete`, `ActionSubmitted`, `ActionComplete`, `VerificationComplete`) and rolling `median` / `p95` / `max` summaries.
- `engine.rs` — Thread-safe `ZephyrusEngine` owning session and telemetry state.
- `jni_bridge.rs` — Typed `#[no_mangle] extern "system"` JNI functions wrapped safely via `jni` `0.21` and synchronized by `OnceLock<Mutex<ZephyrusEngine>>`.

## Unsafe Rust Audit
- `zephyrus-core` contains **zero** `unsafe` blocks in application logic; JNI pointer conversion and UTF-8 string marshaling are handled through the `jni` crate's safe wrappers.
- Engine state synchronization uses `std::sync::{OnceLock, Mutex}` with poison recovery so native panics cannot occur across the FFI boundary.
