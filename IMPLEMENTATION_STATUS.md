# ZEPHYRUS implementation status

## Current checkpoint — 2026-12-04

All current engineering work is being saved at the user's request as a work-in-progress snapshot. The active source now uses the `en-2023-06-26` INT8 speech model and version `1.0.0-rc.2`; Rust tests number 34. The latest complete Android debug run executed 36 tests with four failures. No signed RC2 release or final end-to-end pass is claimed. See [CURRENT_CHECKPOINT.md](CURRENT_CHECKPOINT.md) for the current implementation, exact failures and verification boundaries. The RC1-era table below is historical and is superseded by this checkpoint.

Updated 2026-12-04. Current user priority is an installable APK prerelease first; remaining end-to-end tests follow later. **This is not a stable, fully tested product release.**

| Area | Current implementation | Verification / remaining gap |
|---|---|---|
| Foundation / brand | Existing upstream history, baseline, supplied crest, namespace and Compose theme retained | Baseline branch unchanged; existing source resumed without reset |
| Rust / JNI | Real Android native library, intent/state/elixir/spatial/scheduler/verifier/telemetry | 33 host tests and Clippy pass; latest native Android boundary rerun deferred |
| Lifecycle | Foreground/lock/pause/session cancellation, AppOps observers, focus-scoped Practice | Prior Android logical suite passed; latest actual OS permission/microphone tests authored but deferred |
| Speech | Bundled streaming Zipformer 20M int8 + Silero VAD | **Known reproducible prefix truncation; expected spoken actions fail. Not fixed.** |
| Offline TTS | Installed offline Android voices, guarded output, echo history fix | Earlier silence/model checks passed; newest echo tests compiled but not run |
| Vision / elixir | Actual ONNX C shim, normalized regions and estimators | Actual five-ROI Android smoke test authored but not run; real-match accuracy unmeasured |
| Orchestration | Ordered explicit commands, resource checks, atomic queue acceptance, cancellation, positive verification | Host tests pass; prior JNI simulator cases pass; latest stress/release suite deferred |
| UI / HUD | Eight Compose screens and shared compact/expanded Compose HUD | Prior 26-test run passed, but its screenshots were obscured; clean Home observed, full final visual audit deferred |
| Packaging | ABI-specific release, R8/resource shrink, private release signing, ARM64 16 KiB linker flag | Final prerelease build/signature/byte audit recorded in release assets |
| Release | Experimental APK candidate, source, checksum and reports | Stable release, physical ARM64 acceptance and live-match testing remain deferred |

## Runtime scope

Typed local Practice is the demonstrated execution path and needs no sensitive permissions. Microphone Practice is separate opt-in. No publisher-authorized real-game adapter/environment is available; gameplay gestures remain blocked.

## Acceptance not established

Human speech/accents, acoustic latency, labeled match card/elixir accuracy, physical memory/thermal/battery behavior, 30-minute device stability, loaded foreground-loss suspension timing, full capture geometry, model redistribution clearance and live-match success.
