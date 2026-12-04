# Findings & Research Notes

## Main-branch contributor history (2026-12-04)
- User explicitly requested their own account as the sole contributor shown for the default branch. The existing upstream commits explain the prior `youssofal` contributor listing; the repository is owned by `nagasaipradhyumnapoola` and is not marked as a fork.
- The full old history at `997ab31` is preserved locally, in a verified Git bundle, and on `zephyrus-history-before-main-cleanup`. The upstream baseline and all release tags remain unchanged.
- Main is being imported as a fresh snapshot authored by the configured Naga Sai account, with upstream copyright, MIT permission notice and provenance retained. No historical commit authors are relabeled. GitHub documents that contributor statistics may take about 24 hours to refresh after a history change.

## Repository restoration (2026-12-04)
- The user recreated `origin` and explicitly requested all local code and downloadable APK releases. Fresh remote inspection found only starter commit `f0f3632` containing a one-line README; no releases or project tags existed.
- Import preserves both histories through a normal unrelated-history merge, retaining the complete ZEPHYRUS README. The upstream baseline and APK source tag are unchanged; no force-push is used.
- Both existing APKs passed fresh SHA256 comparison against their audit reports and Android signature verification. Signing keys remain ignored and private. Publication remains an experimental prerelease with the known ASR defect and deferred tests disclosed.
- Final delivery verification: all 415 tracked GitHub file hashes match the local source tree; all 13 release asset SHA256 digests match their local files, and both APK URLs return HTTP 200 without authentication. Prerelease `v1.0.0-rc.1` is published (`draft=false`). No new runtime acceptance results are implied.

## Codex Resume Audit (2026-12-04)
- Located the existing working tree at `D:\Zephyrus`; HEAD and cached origin/main are `7429af8`. The local and origin baseline branches both point to `d627a26`; preserve them.
- Ten pre-existing modified files cover Compose lifecycle collection, signing/ABI packaging, ProGuard, ignore rules, and ONNX C error cleanup. No reset or checkout was performed.
- Continuity files conflict: `task_plan.md` still requires Phase 7 visual verification, while `IMPLEMENTATION_STATUS.md` labels Phase 7 complete and Phase 8 active. Treat completion claims as historical until freshly reproduced.
- Android test source currently contains one JNI integration test; no JVM unit-test directory exists. No ADB devices were attached at audit entry. Physical-device and runtime benchmark results remain unverified.
- Existing signing files are present and ignored; their contents must not be printed or committed.
- Fresh host checks: all 15 Rust tests pass; `cargo clippy --all-targets -- -D warnings` passes. `assembleDebug` succeeds; `testDebugUnitTest` reports NO-SOURCE, not a tested JVM suite.
- Booted the existing `lens-test` x86_64 emulator, installed `app-x86_64-debug.apk` successfully. Current ARM64 debug artifact is 86,593,900 bytes; release size is not yet measured.
- Remote read confirms origin/main `7429af85` and baseline `d627a26f`; no remote drift at audit time.
- Source audit found ignored controller/System UI foreground events, missing service-loss suspension, stale pause/lock queues, unguarded delayed second taps, and TTS preview outside allowed scope. These are release blockers; targeted fixes are in progress.
- Official sources checked 2026-12-04: Android requires consent for each MediaProjection session and restricts microphone FGS starts from background. Supercell terms/fair-play policy prohibit unauthorized automation. No publisher authorization has been supplied; ship a blocked real-game action adapter and exercise the separate local simulator.
- First emulator launch rendered after ~19 seconds under severe host/emulator contention and produced an ANR dialog. Treat that capture as failure, not a passed visual check. Removed eager native classifier initialization from Activity startup; metadata-only setup now defers native model load to eligible background scanning.
- Removed invented 8/12 ms typed-command timings and fake elixir voice preview from UI. Typed simulator input now has a separate timing path; actual acoustic latency remains unmeasured.
- Gradle native task omitted C shim, build.rs, workspace profile, and Cargo.lock inputs, allowing stale native binaries. Added those inputs before the next rebuild.
- Concurrent handoff work completed a normal commit/push `8ead398` (Phase 8 packaging) during initial audit. Reconciled new HEAD without resetting; all subsequent fixes remain atop that history.
- First Android test process failed startup ANR while emulator was settling. Re-running after boot established actual test results: JNI version assertion was stale (`0.2` vs native `0.6`); corrected it. An 18-test run passed real offline Zipformer/Silero silent inference but had 5 lifecycle setup failures; investigating fixture isolation rather than marking pass.
- NDK dynamic dependency inspection confirms sherpa JNI needs ORT but not the separate C/C++ API wrapper libraries; excluded the unused wrappers from APK packaging. Rust native binary already has no `.debug`/`.symtab` sections.
- Static review found microphone-free practice gated by microphone permission and inactive practice after background return. Native eligibility now separates text practice from microphone permission; UI provides explicit Resume Practice with mic off.
- Android run `ui-native-qa.log`: 26/26 tests passed (38.337 s), including eight-screen navigation, simulator execution, lifecycle/JNI/model/HUD tests. Visual evidence was rejected because unrelated Messages/System UI ANR dialogs covered screenshots even though Compose semantics tests passed underneath. Added active-window assertion before screenshot capture; created a separate clean `zephyrus-qa` AVD under task scratch rather than masking error dialogs or deleting the existing AVD.
- Actual runtime-speech integration now has an additional test using installed offline Android TTS to create silent file fixtures, feed real Zipformer/VAD, and execute recognized commands in Rust simulator. This is generated speech, not human-microphone accuracy; execution pending.
- Clean debug run: 28 tests executed, 3 failed. Screenshot active-root API returned null despite a visibly unobscured app; now validate actual WindowManager focused ownership. Stress incorrectly asserted display wording; structured verified outcome is now retained from initial execution instead of dropped. Generated speech genuinely produced truncated transcripts and no expected action; delegated focused model/fixture investigation, assertions retained.
- Final review closed nonatomic transcript source-ID checks under the native engine mutex and added explicit required audio authorization. Mic revocation cannot relabel stale voice as current typed input. Host regressions and JNI cases added.
- Native feedback-mode settings now synchronize from Compose preferences without activating runtime work. HUD default expansion and permission-requiring practice mic controls are wired. Practice also suspends on pause/window-focus/top-resumed loss, covering visible-but-inactive cases without Accessibility.
- Corrected stale Rust documentation: application contains C-FFI unsafe calls and a signed/unsigned borrowed pixel-slice conversion, not zero unsafe. Added safety rationale; host classifier is a stub, so an actual Android ORT inference smoke test is required.
- ELF inspection: inherited ARM64 ORT/sherpa libraries have 16 KiB PT_LOAD alignment, but the Rust library had 4 KiB. Added a target-specific linker flag preserving existing flags; final ARM64 rebuild/readelf and APK zip-alignment check are required before claiming compatibility.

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
