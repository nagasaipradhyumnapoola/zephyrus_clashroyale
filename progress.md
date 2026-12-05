# ZEPHYRUS progress

## Independent RC2 audit â€” 2026-12-05
- Resumed clean committed Antigravity state 2848fbe. No reset/reimplementation; baseline and prior work preserved.
- Reproduced and fixed stale speech, caption contrast, CI checksum/counting, release test linkage and standalone SystemUI privacy-indicator suspension.
- Final code: Rust35/35 + clean Clippy, JVM10/10, Debug40/40 (135.676s), signed Release40/40 (81.720s), lint0 errors/30 warnings.
- ARM64 75,826,973 bytes; x86_64 76,674,342 bytes. Signature/alignment/10 packaged asset digests pass. Real eight-screen/HUD screenshots inspected.
- Standalone signed-APK idle voice observation passed for 1800.931 seconds (114 samples) with Accessibility enabled through real Settings/Allow; Home cleanup stopped capture. It is not human speech or gameplay evidence.
- Published [RC2](https://github.com/nagasaipradhyumnapoola/zephyrus_clashroyale/releases/tag/v1.0.0-rc.2) with 20 assets. Every uploaded size and GitHub SHA256 digest matches the local file; full source/runtime archive contains 475 source/runtime files at the tagged snapshot. Physical/live-game/human acceptance remains open; no numeric evaluator score is claimed.
- Manual post-soak check with real Accessibility enabled confirmed Home/reopen requires Resume, Gboard does not suspend typed Practice, and Run hides the keyboard and verifies Knight -> left_bridge. A stale suspension caption after Resume remains until the next command; recorded as a known display issue.

## Historical sessions

# Progress Log

## Save-and-push checkpoint â€” 2026-12-04
- User explicitly requested committing and pushing every current change before more work. Save the current candidate as WIP, including the new vocabulary, asset manifest and verifier, while excluding private signing credentials and generated build output.
- Latest debug build succeeded; complete Android instrumentation executed 36 tests with four failures in 76.561 seconds. Earlier seven-phrase speech and actual recorder lifecycle passes are revision-scoped, not a final acceptance claim. CURRENT_CHECKPOINT.md records the pending issues.

## Spoken-command regression continuation (2026-12-04)
- Reproduced the old 20M model failure on the isolated API35 x86_64 emulator after a fresh debug build. Seven generated phrases included lost card/control/negation prefixes; the test failed, retaining its action assertions.
- Replaced the active speech configuration with INT8 `en-2023-06-26`, actual BPE deck/context bias and stale-deck-result rejection. Kept the old model in local work backup and the original RC1 release. The revised Android test passed in 24.157 seconds: two verified simulator placements, pending cancellation, hand/elixir queries, negation rejection and Stop. This is generated offline file audio, not microphone/human/acoustic-latency validation.
- Fixed bare Stop through a failing regression followed by 34 passing Rust tests and clean Clippy. Added pinned asset identities and a build gate; clean dependency restoration passed, and missing/corrupt model fixtures were rejected.
- Full Android/debug/minified-release regression, final screenshots and signed RC2 artifacts are the next verification steps. Main history remains exclusively authored by the user; archived history and required notices are preserved.

## Main-branch contributor history (2026-12-04)
- Contributor APIs list only `nagasaipradhyumnapoola`, but a subsequent fresh browser check still showed two contributors in the homepage widget. The earlier statement that its visible cache had cleared was incorrect. Ownership documentation is pushed; visible-widget cleanup remains unverified.
- User authorized a new default-branch history with their account as the sole commit author. Preserved the complete old history in a verified local bundle and the `zephyrus-history-before-main-cleanup` branch before replacing main's ancestry.
- This imports the existing source; required license notices remain. Added direct APK, release and complete-source/model download links to README. Application code and existing release artifacts are unchanged by this repository operation.

## Repository restoration (2026-12-04)
- User explicitly authorized pushing the complete existing project and publishing APK downloads to the recreated origin.
- Preserved the remote starter commit while restoring local project history. APKs were freshly checked against recorded SHA256 values and passed signature verification; source and runtime archive inventories are being refreshed for publication.
- This is delivery of the existing experimental candidate. No new runtime tests or fixes are claimed; speech-prefix truncation and remaining device/end-to-end acceptance tests remain open.
- Delivery completed: both branches and tags are on origin, and `https://github.com/nagasaipradhyumnapoola/zephyrus_clashroyale/releases/tag/v1.0.0-rc.1` is a published, nondraft prerelease with 13 assets. All uploaded asset sizes and GitHub SHA256 digests match local files; both public APK download links return HTTP 200. The source archive records snapshot `db060f6`; subsequent documentation-only publication records do not change APK code.

## Codex continuation â€” 2026-12-04
- Latest user steering: prioritize building/signing/publishing the APK prerelease now; defer the remaining end-to-end tests. Keep known failures and incomplete verification visible.
- User confirmed the immediate milestone: finish the local APK and simulator tests first; live-match test remains deferred.
- Resumed actual `D:\Zephyrus` working tree, preserved uncommitted handoff changes and the baseline. Antigravity's final packaging commit `8ead398` was reconciled without reset.
- Added real session-bound transcript/frame JNI validation, pause/lock/permission cancellation, microphone-free typed Practice, explicit resume, offline model lifecycle, output echo guards, native Compose HUD and eight-screen integration tests. Source remains under final verification; no production-readiness claim.
- Host Rust suite grew from 15 to 31 passing tests with targeted failing regressions; parser fixtures cover 51 supported and 24 safety-negative inputs.
- One Android debug run passed 26/26 tests, but its screenshots were rejected due unrelated emulator dialogs. Clean isolated AVD created without altering the old AVD. Full lint completed with 0 errors / 30 warnings.
- A subsequent clean run correctly failed on a screenshot API returning no active root, an over-specific stress status assertion, and generated speech returning truncated transcripts. Window evidence now checks actual focused window; stress uses structured verified status; speech-model investigation is active.
- Public distribution, physical ARM64 and live-game authorization/accuracy/latency/soak gates remain unverified. Build artifacts and final reports will state these boundaries explicitly.

## Historical Summary (Phases 0â€“5, Completed Prior to Skill Environment Setup)
- **Phase 0 (`fd5f2b`)**: Baseline `Clash-Commander` audited (`478,403,200` B APK), `APK_SIZE_REPORT.md`, `ATTRIBUTION.md`, `MODEL_LICENSES.md` created.
- **Phase 1 (`3776bd0`)**: Migrated package to `com.zephyrus.controller`, adapted supplied `logo.png` into `zephyrus_crest.png` & adaptive icons, removed cloud clients (`Anthropic`, `Gemini`, `Roboflow`), established `UI_DESIGN_SYSTEM.md`.
- **Phase 2 (`544cc20`)**: Created `rust/zephyrus-core` (`libzephyrus_core.so`), `ZephyrusNative.kt`, `scripts/build_rust.ps1`, `RustJniIntegrationTest.kt`.
- **Phase 3 (`9998c17`)**: Implemented 9-state `SessionManager` + `SentinelController`, `SettingsRepository`, `ZephyrusAccessibilityService` tap/drag execution.
- **Phase 4 (`c5da698`)**: Implemented streaming Zipformer `20M int8` + `silero_vad.int8.onnx`, Rust NLU (`aliases`, `knowledge`, `intent`, `response`), `EchoSpeechManager` offline TTS + 3-layer echo gate.
- **Phase 5 (`5ea8ff4`)**: Exported INT8 `card_classifier.onnx` (`1,629,630` B, `32/32` parity), deleted `card_classifier.ptl`, implemented `c_shim/ort_bridge.c` + Rust `vision`, `elixir`, `spatial`, `delta`, `game_state`.

## Session: 2026-12-04 (Skill Environment + Phases 6â€“10)
- **Current Phase:** Phase 7 â€” Production Compose UI (8 Screens) & Floating HUD
- **Actions Taken:**
  - Shallow-cloned and audited all 10 requested upstream skill repositories (licenses, commit SHAs, scripts).
  - Installed 47 verified upstream skills into `D:\Zephyrus\.agents\skills\`, resolved Windows symlink stubs in `native-android-test-visually`, updated `android*` skill CLI paths, and verified `python .agents/skills/android/scripts/android device list --json`.
  - Created persistent planning files: `task_plan.md`, `findings.md`, `progress.md`, `DECISIONS.md`, `BUGS.md`.
  - Resolved `BUG-001` & `BUG-002`: expanded `zephyrus-core` deterministic tests (`15/15` passing in `cargo test`) and resolved all 12 `cargo clippy --all-targets -- -D warnings` diagnostics.
