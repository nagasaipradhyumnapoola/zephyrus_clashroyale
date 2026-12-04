# Benchmark report

No historical baseline latency is reused as a result. RC1 ARM64 package size is **56,201,289 bytes**, with signatures/checksums verified. Runtime benchmarks and the latest emulator stress run are deferred at the user's request; this is not an ARM64 gameplay benchmark.

| Requirement | Target | Evidence boundary |
|---|---|---|
| Offline ARM64 APK | <=80,000,000 bytes; stretch <=50,000,000 | RC1 56,201,289 bytes: primary target met, stretch not met |
| Speech-end to action | Median <=350 ms / P95 <=600 ms | Physical/acoustic unmeasured; estimated VAD endpoint includes endpoint/decode delay |
| Speech-end to verified | Median <=700 ms / P95 <=1200 ms, excluding waits | Physical unmeasured; current telemetry also needs intentional waits separated for this acceptance comparison |
| Intent accuracy | >=97% | 75 deterministic fixtures in the passing 33-test host suite; no held-out acoustic corpus |
| Card and elixir | >=98% each | No labeled live-match corpus |
| Simulator verification | >=99% | Scenario tests, plus final stress results; no complete-match claim |
| Ordering/cancel/stale | 100% defined suite | Tested logical cases; not universal proof |
| Unintended action | Target zero | Safety-negative fixtures; no general speech guarantee |
| RAM | <=250 MB | Final emulator samples have narrow scope; physical peak unmeasured |
| Stability | 30 minutes | Full real-time device run pending |
| Foreground-loss suspension | <=500 ms from event | Synthetic gate tests; loaded device event timing pending |

The recognizer currently uses 550 ms trailing silence. That alone makes a <=350 ms median acoustic endpoint-to-action target doubtful; reducing the endpoint threshold requires measured accuracy/latency tradeoff tests, not changing reported timestamps.

Generated speech tests prove integration only. Typed JNI simulator round-trip timing excludes capture, speech recognition, rendering and game gestures and must be labeled accordingly.
