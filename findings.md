# Findings & Research Notes

## Codex Resume Audit (2026-12-04)
- Located the existing working tree at `D:\Zephyrus`; HEAD and cached origin/main are `7429af8`. The local and origin baseline branches both point to `d627a26`; preserve them.
- Ten pre-existing modified files cover Compose lifecycle collection, signing/ABI packaging, ProGuard, ignore rules, and ONNX C error cleanup. No reset or checkout was performed.
- Continuity files conflict: `task_plan.md` still requires Phase 7 visual verification, while `IMPLEMENTATION_STATUS.md` labels Phase 7 complete and Phase 8 active. Treat completion claims as historical until freshly reproduced.
- Android test source currently contains one JNI integration test; no JVM unit-test directory exists. No ADB devices were attached at audit entry. Physical-device and runtime benchmark results remain unverified.
- Existing signing files are present and ignored; their contents must not be printed or committed.

## Environment & Toolchain (Verified 2026-12-04)
- **Workspace**: `D:\Zephyrus` (`git` remotes: `origin` -> `nagasaipradhyumnapoola/zephyrus_clashroyale`, `upstream` -> `youssofal/Clash-Commander`).
- **Rust**: `rustc 1.97.0`, `cargo 1.97.0`, installed targets: `aarch64-linux-android`, `x86_64-linux-android`, `x86_64-pc-windows-msvc`.
- **Android SDK**: `C:\Users\poola\AppData\Local\Android\Sdk` (NDK `27.1.12297006`, platforms `android-34`, `android-36`, `android-36.1`, AVD `lens-test`).
- **Java**: `C:\Program Files\Eclipse Adoptium\jdk-17.0.20.1+1` (used for Gradle) and JDK 25 on PATH.

## Upstream Skill Repository Audit
All 10 requested upstream repositories were cloned and audited before installation:
1. `obra/superpowers` (`22f0b463`, MIT) — Already installed natively as Antigravity plugin v7.0.0 (`15` skills).
2. `nextlevelbuilder/ui-ux-pro-max-skill` (`16ee3db4`, MIT) — Already installed globally in `~/.agents/skills/ui-ux-pro-max`. Guardrail enforced: use only for visual design/UX rules; never introduce web frameworks into Android.
3. `android/skills` (`7f7b2173`, Apache-2.0) — Installed `11` relevant skills (`jetpack-compose-performance`, `adaptive`, `anr-audit-and-fix`, `r8-analyzer`, `android-profiler`, `android-intent-security`, `android-jni-security`, `android-permissions-security`, `edge-to-edge`, `testing-setup`, `android-cli`). Audited `r8-analyzer/scripts/*.py` (clean local JSON/protobuf analysis).
4. `GuillemRoca/agent-skills-android` (`68fd141e`, MIT) — Installed `7` Android-specific skills (`android-accessibility`, `android-architecture`, `android-background-work`, `android-data-persistence`, `android-device-testing`, `android-e2e-verification`, `android-ui-engineering`).
5. `apollographql/skills` (`02e1fc57`, MIT) — Installed `rust-best-practices` (plus 9 handbook chapters in `references/`).
6. `wshobson/agents` (`e66c24f2`, MIT) — Installed `rust-async-patterns`, `memory-safety-patterns`, `wcag-audit-patterns`, `screen-reader-testing`, `mobile-android-design`.
7. `OthmanAdi/planning-with-files` (`fce3bd27`, MIT) — Installed `planning-with-files` (`init-session.ps1`, `check-complete.ps1`, `resolve-plan-dir.ps1`, templates).
8. `santimattius/performance-compose-skills` (`656fe499`, Apache-2.0) — Installed `9` Compose performance skills (`compose-architecture`, `compose-audit`, `compose-composition-core`, `compose-effects`, `compose-modifier-system`, `compose-animations`, `compose-previews-tooling`, `compose-quality`, `compose-views-interop`).
9. `lukas-hinterleitner/visual-app-skills` (`632a1f75`, Apache-2.0) — Installed `native-android-test-visually` with resolved `scripts/` and `references/`.
10. `freespirits/android-control-skill` (`aa4ae32a`, MIT) — Installed `12` ADB control skills (`android*`), bundled `scripts/android` + `scripts/android.cmd`, audited zero network calls, and verified `device list --json` on Windows.

## Codebase State at Phase 6 Entry
- Rust `zephyrus-core` has `validator.rs`, `scheduler.rs`, `verify.rs`, `simulator.rs` drafted (untracked) and already referenced in `lib.rs`, `CommandRouter.kt`, and `ZephyrusNative.kt`, but `engine.rs` and `jni_bridge.rs` still need full wiring for Phase 6 exports (`nativeHandleTranscript`, `nativeTickQueue`, `nativeGetPendingQueueJson`, `nativeStartSimulator`, `nativeStopSimulator`, `nativeTickSimulator`, `nativeReportGestureResult`, etc.) before `cargo test` and `:app:assembleDebug` will compile cleanly.
- `app/src/main/java/com/zephyrus/controller/ui/screens/` currently only has `ZephyrusPhase1Screen.kt` — Phase 7 will build the full 8-screen Compose UI and upgraded floating HUD.
