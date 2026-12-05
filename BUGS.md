# Defects and acceptance gaps — RC2

## Fixed and independently verified

- Cancel/Stop and trailing-word truncation regression: current 400ms endpoint/VAD configuration passes the eight generated phrase assertions.
- Silence dispatch: VAD-gated silence cannot open an ASR utterance; raw-model text in isolation is not treated as a command.
- Classifier-count test: 103 output indices include two heal-spirit labels, so 102 unique labels is the actual inherited contract.
- HUD setContent test setup corrected while retaining layout/stop assertions.
- Setup capture consent no longer self-destructs ~300ms after grant; real grant/deny/idle/stop tests pass.
- Unsafe arbitrary app-window sharing is withheld; full-display/full-screen scope is explicit. Single-app support is not claimed completed.
- Same-session delayed speech is rejected atomically before queue mutation; regression first failed before the fix.
- SystemUI microphone privacy event no longer stops still-focused explicit Practice. Actual focus loss/revocation still stops capture; focus recovery alone cannot restart it. Verified by red/green recorder regression and standalone observation.
- Muted text failed 4.5:1 normal-text contrast; corrected token passes all 12 production text/surface checks.
- CI file counting and CRLF/LF pinned-checksum incompatibility fixed; strict hashes retained.
- R8 same-artifact instrumentation linkage corrected with referenced API keeps and platform JSON test parsing, keeping assertions/minification enabled.

## Open acceptance / limitations

- After explicit Practice Resume, the previous `Session suspended` caption can remain until the next command. Native state and Run are active; the manual Accessibility/Gboard command check verified execution. This is a display issue in the released binary.

- No publisher-authorized real-game action adapter; no complete Clash Royale match test.
- Physical ARM64, human/accent/noisy-speech/echo, live card/elixir accuracy and real latency targets remain unmeasured.
- Quiet prefixes beyond the finite VAD pre-roll need acoustic safety testing.
- Live phase currently uses NORMAL_1X; automatic 2x/3x/overtime detection incomplete.
- Inherited model covers 102 unique labels, not the entire current game catalogue.
- Single-app, split-screen layouts and OEM projection overrides unaccepted; full-display sources can include other visible windows.
- Pause/Stop requires visible explicit Resume; TTS is half-duplex, so spoken interruption during feedback is unavailable.
- Cold voice activation loads bundled models before recording. The Practice Mic switch represents opt-in; wait for Android's microphone indicator before speaking.
- RAM target is not established on physical hardware; observed standalone emulator PSS exceeds 250 MB decimal. Full TalkBack/large-font/hands-free setup certification and inherited model redistribution review remain open.

See TEST_REPORT.md for exact suites/results and BENCHMARK_REPORT.md for measured limits. Historical defects/evidence remain in Git history.
