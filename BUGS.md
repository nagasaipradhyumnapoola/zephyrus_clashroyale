# Known Defects & Resolution Log (`BUGS.md`)

## Codex continuation findings
- Fixed in source, final Android verification pending: stale paused/locked queues, nonatomic transcript session checks across revocation, stale frames relabeled as current, speculative verification before gesture acknowledgement, no-permission Practice, practice focus loss, readiness timer/duplicate callbacks, out-of-scope TTS, and incomplete Compose HUD.
- Active blocker: generated offline TTS phrases are recognized as truncated fragments by the current speech test. Do not relax command matching to allow them; investigate fixture/streaming model/runtime behavior.
- Live acceptance blocker: no publisher-authorized adapter/environment; full-display portrait capture geometry and device suspension timing are not established by simulator fixtures.
- Test evidence issue: Compose semantic tests can pass beneath unrelated system dialogs; captures must also validate focused-window ownership and be visually inspected.

| ID | Phase | Severity | Component | Description | Status | Resolution |
|---|---|---|---|---|---|---|
| **BUG-001** | Phase 4 | Medium | `rust/zephyrus-core/src/intent.rs:554` | Unused `confidence` field in `IntentResponse::NeedsLocation` triggers `dead_code` compiler warning. | **Resolved** | Removed unused field and verified zero warnings with `cargo clippy --all-targets -- -D warnings`. |
| **BUG-002** | Phase 6 | High | `engine.rs` / `jni_bridge.rs` | Phase 6 Rust modules (`validator.rs`, `scheduler.rs`, `verify.rs`, `simulator.rs`) were drafted and referenced by Kotlin (`CommandRouter.kt`, `ZephyrusNative.kt`), but not yet wired into `engine.rs` and `jni_bridge.rs`. | **Resolved** | Wired full orchestration, JNI exports, and 15 deterministic Rust tests (`cargo test` 15/15, `clippy` 0 warnings). |
| **BUG-003** | Phase 6 | Medium | `rust/zephyrus-core/src/jni_bridge.rs` | `nativeSetGeometry` / `nativeProcessFrame` / `nativeResolveZoneJson` need complete end-to-end verification with `CommandRouter.kt` and `HandDetector.kt`. | **Open** | Verify in Phase 6 & Phase 9 integration tests. |
| **BUG-004** | Phase 5 | Low | `app/build.gradle.kts` (`stripDebugDebugSymbols`) | Gradle prints `Unable to strip the following libraries, packaging them as they are: libzephyrus_core.so`. | **Open** | Add NDK symbol stripping (`llvm-strip`) or release strip configuration in Phase 8. |
