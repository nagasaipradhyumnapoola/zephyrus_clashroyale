# Known Defects & Resolution Log (`BUGS.md`)

| ID | Phase | Severity | Component | Description | Status | Resolution |
|---|---|---|---|---|---|---|
| **BUG-001** | Phase 4 | Medium | `rust/zephyrus-core/src/intent.rs:554` | Unused `confidence` field in `IntentResponse::NeedsLocation` triggers `dead_code` compiler warning. | **Open** | Wire into spoken disambiguation/telemetry or remove/mark intentionally used in Phase 6. |
| **BUG-002** | Phase 6 | High | `engine.rs` / `jni_bridge.rs` | Phase 6 Rust modules (`validator.rs`, `scheduler.rs`, `verify.rs`, `simulator.rs`) were drafted and referenced by Kotlin (`CommandRouter.kt`, `ZephyrusNative.kt`), but not yet wired into `engine.rs` and `jni_bridge.rs`. | **In Progress** | Complete `engine.rs` orchestration and `jni_bridge.rs` exports + tests in Phase 6. |
| **BUG-003** | Phase 6 | Medium | `rust/zephyrus-core/src/jni_bridge.rs` | `nativeSetGeometry` / `nativeProcessFrame` / `nativeResolveZoneJson` need complete end-to-end verification with `CommandRouter.kt` and `HandDetector.kt`. | **Open** | Verify in Phase 6 & Phase 9 integration tests. |
| **BUG-004** | Phase 5 | Low | `app/build.gradle.kts` (`stripDebugDebugSymbols`) | Gradle prints `Unable to strip the following libraries, packaging them as they are: libzephyrus_core.so`. | **Open** | Add NDK symbol stripping (`llvm-strip`) or release strip configuration in Phase 8. |
