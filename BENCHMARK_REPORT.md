# RC2 benchmark report â€” 2026-12-05

Actual measurements only. Typed JNI, generated file audio, standalone idle recording and physical gameplay are separate scopes.

| Measurement | Observed value | Conditions |
|---|---:|---|
| ARM64 signed APK | 75,826,973 bytes / 75.827 MB | <=80,000,000-byte target met; <=50 MB stretch not met |
| x86_64 signed APK | 76,674,342 bytes / 76.674 MB | Emulator package |
| Typed two-action JNI round trip median / P95 | 327 / 1794 microseconds | 500 deterministic scenarios; excludes recording/ASR/rendering/real gestures |
| Stress wall time | 972 ms | 1000 actions and 500 cancel checks |
| Stress process PSS before / after | 84433 / 77591 KiB | Instrumented emulator, typed simulator |
| Command-to-observed recorder stop | 114 ms | One actual UID AppOps revoke case; exact OS event time unknown |
| Active recorder process PSS | 251520 KiB | Includes instrumentation; not a physical RAM result |
| Standalone voice observation | PASS: 1800.9 seconds, 114 observations | Idle foreground Practice with recorder and Accessibility active, no host audio |
| Observed standalone PSS peak | 247,773 KiB / 253.720 MB / 241.966 MiB | Emulator; sampled, not a universal peak or physical result |

The observed emulator PSS exceeds a 250,000,000-byte interpretation of the RAM target. No <=250 MB physical RAM claim is made. A 30-minute idle recording observation does not establish 30 minutes of live gameplay, acoustic load or thermal stability.

## Unmeasured acceptance targets

- Human speech-end to action: median <=350 ms / P95 <=600 ms.
- Human speech-end to verified outcome: median <=700 ms / P95 <=1200 ms, excluding intentional waits.
- Intent >=97% and real-match card/elixir >=98% each on defined held-out corpora.
- Physical event-to-suspension <=500 ms and representative 30-minute physical stability.

RC2 uses 400 ms trailing-silence endpointing plus VAD and decode. A <=350 ms acoustic median is therefore not established. Recorder sample-clock/VAD endpoints are estimates; typed fixtures produce no speech latency samples. No historical ~170 ms figure is reused.

[Raw stress metrics](docs/qa/rc2/simulator-stress.json) Â· [Recorder metrics](docs/qa/rc2/microphone-lifecycle.json) Â· [Standalone observation](docs/qa/rc2/standalone-voice-soak.json)

![Standalone idle voice PSS](docs/qa/rc2/STABILITY_PSS.png)
