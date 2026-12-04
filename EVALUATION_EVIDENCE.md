# Evaluation evidence and PS-AI-01 acceptance

Research checked 2026-12-05. “II2S” is interpreted as the H2S / Hack2skill evaluation mentioned in the supplied handoff. No public document establishing a separate II2S weighting formula was found. No numeric future score is claimed.

The [PromptWars event organizer's evaluation guidance](https://www.devlinkhub.in/events/promptwar-x-delinkhub) identifies code quality, security, efficiency, testing, accessibility and problem-statement alignment. The [Hack2skill event page](https://hack2skill.com/event/promptwars) did not expose a detailed rubric through public text retrieval. These sources do not establish weights, thresholds, or a guaranteed score for this Android project.

| Area | Reviewable implementation / evidence | Remaining acceptance gap |
|---|---|---|
| Problem alignment | Offline speech -> native intent -> ordered explicit commands -> validator -> local simulator -> observable verification; see README, ARCHITECTURE.md and SyntheticSpeechPipelineTest | Real Clash Royale execution remains disabled pending a publisher-authorized adapter. Practice is an action simulator, not a complete Clash Royale match with an opponent. |
| Testing | Rust and JVM regression tests; Android real model/JNI, UI, permission, recorder, consent and simulator tests; CI runs source contracts/JVM/lint/Rust | Test totals and actual results are in TEST_REPORT.md; generated speech is not a representative human corpus. |
| Security | No INTERNET permission; no backup; protected services; session provenance; atomic stale-speech rejection; no hidden APIs or authorization bypass | Physical device permission / OEM coverage remains unverified. |
| Efficiency | ABI-specific signed APKs, R8/resource shrink, shared ONNX runtime, reusable pixel/audio buffers | BENCHMARK_REPORT.md distinguishes typed-fixture timing from real speech latency; device RAM/thermal targets need a physical ARM64 run. Broad keep rules currently preserve instrumentation compatibility. |
| Accessibility | Compose headings, switch/radio semantics, live regions, accessible stop controls, automated size/semantics checks | Full WCAG/TalkBack conformance, human usability and completely hands-free setup are not established. Pause disables the mic and requires explicit UI resume. TTS gates recognition during playback. |
| Code quality | Focused Compose screen files, deterministic Rust modules, documented architecture and bounded queues, Clippy/lint/CI | No claim that adding annotations or documentation alone improves runtime performance or guarantees evaluator points. |

## Evidence rules

- Read the current TEST_REPORT.md, APK_SIZE_REPORT.md and release checksums for final build results.
- Never relabel synthetic speech, typed JNI timings, synthetic vision pixels or emulator tests as physical gameplay evidence.
- “103 classes” means 103 output logits and 102 unique card labels: the inherited model contains two heal-spirit labels. It does not cover the entire current game catalogue.
- Live perception currently supplies NORMAL_1X; 2x/3x selectable phases are simulator fixtures. Automatic live phase detection is incomplete.
- Full-display capture requires fresh Android consent. Single-app/split-screen support is deferred until source identity and layout can be established; the tested Android configuration honors the default-display opt-out. OEM overrides are not verified.
- Correctness and reproducible evidence take priority over unsupported performance claims or text designed to influence an evaluator.
