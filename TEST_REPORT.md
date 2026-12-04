# Test report — 2026-12-04

## Latest work-in-progress checkpoint

The latest current-source debug build passed, but the complete Android run had **36 tests and four failures in 76.561 seconds**. Rust has **34 passing host tests** and clean Clippy. An earlier seven-phrase generated-audio test and an independent actual emulator recorder lifecycle test passed; the subsequent faster endpoint configuration regressed word endings. See [CURRENT_CHECKPOINT.md](CURRENT_CHECKPOINT.md) for the four failures. Results below describe earlier RC1 revisions unless explicitly stated otherwise; they do not certify the current candidate.

## Prerelease decision

The user explicitly prioritized releasing the APK before remaining tests. The release is marked experimental/prerelease. Known failures remain visible; no final-APK end-to-end pass is claimed.

## Observed results

- Fresh final Rust source: **33 passed, 0 failed**; Clippy all targets with warnings denied passed. Logs: rust-final.log / clippy-final.log in release evidence.
- Parser fixtures include 51 supported and 24 safety-negative transcripts; this is not acoustic speech accuracy.
- Earlier debug Android run on lens-test API35 x86_64: **26 passed in 38.337 seconds**, including navigation, typed execution, lifecycle/JNI, model silence inference and HUD semantics. This predates the latest changes.
- Those screenshots were rejected because unrelated emulator error dialogs obscured them. A separate clean QA AVD and focused-window screenshot check replaced that evidence path.
- Subsequent clean debug run: **28 tests, 3 failures**. Screenshot active-root API returned null; test now checks WindowManager focus. Stress asserted display wording; now checks structured verification evidence. Both fixes await rerun.
- The third failure is a **genuine speech failure**: generated offline phrases became fragments such as 't on the left', 'ulight bridge' and 'l'. Expected card deployments did not occur. Upstream reference speech also lost its beginning across Android and Windows. No production model/configuration workaround was accepted.
- A later debug app/test compilation succeeded after Echo fixes. The three new Echo tests were compiled but not executed.
- Full lint at an earlier source revision completed with **0 errors and 30 warnings**. The final release build runs its normal release-vital checks; full final lint rerun is deferred.

## Deferred after APK publication

Actual minified-release instrumentation; all unobscured final screenshots; 500-scenario/1000-action simulator stress; actual emulator microphone/AppOps/focus lifecycle; native five-ROI ONNX inference; newest echo/settings/JNI cases; speech-pipeline repair.

## Environment boundary

Windows host; Android15/API35 x86_64 emulators. Clean zephyrus-qa uses host GPU, 720x1600 logical display / density280, host audio disabled and airplane mode enabled. Host memory pressure affected early emulator boot and caused unrelated system ANRs; timings are not physical-device benchmarks.

No physical ARM64, human microphone/echo, live-match vision, acoustic latency, 30-minute stability or publisher-authorized game action test passed. The local simulator models hand cycling, elixir and requested deployments; it is not a complete Clash Royale match.
