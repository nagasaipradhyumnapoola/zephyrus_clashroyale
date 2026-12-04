# RC2 test report — 2026-12-05

Current candidate: `1.0.0-rc.2`. This report supersedes the RC1 and 52ce69a work-in-progress results; those revisions remain in Git history. It records executed checks, not a claim of complete physical/gameplay acceptance.

| Check | Actual result | Evidence / scope |
|---|---|---|
| Rust host suite | 35 passed, 0 failed | Deterministic intent/session/state/scheduler/verifier tests; Clippy all targets with warnings denied also passes |
| JVM unit suite | 10 passed, 0 failed | Speech/echo timeline, metadata/security contracts and production-token contrast |
| Android Lint | 0 errors, 30 warnings | Warnings remain, including dependency/target recommendations and platform/static diagnostics |
| Debug Android suite | 40/40 passed in 135.676 s | API35 x86_64 emulator |
| Signed R8 Release suite | 40/40 passed in 81.720 s | Actual signed release APK; same binary as x86_64 download |
| Pinned offline inputs | 14/14 verified | SHA256 and sizes; committed text bytes agree on Windows and reconstructed LF checkout |
| Packaged models/support assets | 10/10 per APK verified | Read from delivered ZIP bytes, not inferred from build inputs |
| Native vision | Five ROI calls succeed | Actual Android ONNX C/JNI runtime, synthetic pixels; no real-card accuracy claim |
| Consent flow | Grant/deny/idle/Emergency Stop pass | Real Android MediaProjection consent UI, no permission bypass |
| Recorder lifecycle | Pass | Actual AudioRecord; focused SystemUI indicator preserves Practice; withdrawn ownership, UID AppOps revoke and visible pause stop it; focus/regrant alone do not restart |
| Simulator stress | 500 scenarios, 1000 verified actions, 500 cancellations | Exact ordering/outcomes asserted; not a complete match |
| Standalone idle voice continuity | PASS: 1800.9 seconds, 114 observations | Accessibility enabled through Settings + Allow, no instrumentation, host audio disabled |

## Spoken fixture results

Eight offline Android TTS-generated phrases pass through the real bundled Zipformer/VAD model configuration and native simulator assertions: Knight left; Fireball right bridge; Cancel; hand query; elixir query; negated play; Stop; ordered Knight/Fireball sequence. See [actual transcripts](docs/qa/rc2/generated-speech.txt). Alias normalization accepts `night` as Knight. Raw word accuracy is not inferred from semantic success.

The generated-file replay uses a test replay loop and typed simulator timing, while a separate test exercises real recorder callbacks/lifecycle. This is integration evidence, not an end-to-end human acoustic corpus or microphone-to-game benchmark. Quiet prefixes beyond the finite pre-roll, accents, game sound and real-room echo remain acceptance work.

## Defects found and closed during this audit

- Reproduced old same-session speech dispatch, added an initially failing regression and atomic native timing rejection.
- Found non-focused SystemUI microphone privacy UI stopping a real standalone Practice recorder. Added a failing recorder regression, owner-bound Activity focus proof, negative ownership/focus recovery checks and reverified the full suites.
- Found failing CI section/file counting and Windows/LF digest disagreement; fixed canonical assets and strict cross-platform verification.
- Found muted caption contrast below 4.5:1; actual production-token regression fails before and passes after the palette correction.
- Traced release test linkage failures through R8 mapping. Preserved the tests' referenced AndroidX API types; the UI test now uses platform JSONObject for assertions rather than an app-internal stripped Gson getter. Assertions and minification remain enabled.
- Independently verified Antigravity's command endpoint, silence gate, class-count/HUD harness and idle-consent changes. Arbitrary single-app sharing was withheld because source identity was unverified; full-display, full-screen use is the supported scope.

## Conditions and remaining gates

Windows/JDK17; isolated `zephyrus-qa` Android15/API35 x86_64 emulator, 720x1600 display, host audio disabled. Host memory/CPU contention affects timings. Real screenshots cover eight screens, typed execution and compact/expanded HUD; the screenshot test checks focused-window ownership and the images were visually inspected.

No physical ARM64 execution, representative human/accent accuracy, full TalkBack conformance, real-match card/elixir accuracy, real speech latency, thermal or publisher-authorized live-game action test is claimed. The local simulator models hand cycling, elixir and requested placements, not an opponent or complete Clash Royale match. Live actions stay disabled. Release is a prerelease.

[Structured results](docs/qa/rc2/validation.json) · [Debug log](docs/qa/rc2/android-debug.txt) · [Release log](docs/qa/rc2/android-release.txt)
