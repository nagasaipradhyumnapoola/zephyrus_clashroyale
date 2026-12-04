---
name: zephyrus-realtime-performance
description: Use when optimizing frame scan loops, audio buffers, thread pools, coroutine dispatchers, Compose recomposition, battery, or sustained thermal behavior in ZEPHYRUS.
---

# ZEPHYRUS Real-Time Performance & Resource Budget

## Scope
Maintains sub-350 ms median command responsiveness while preventing GC stalls, ANRs, battery drain, and thermal throttling during active Clash Royale matches.

## Activation Criteria
- **Use when:** Reviewing `HandDetector.kt`, `SpeechService.kt`, `OverlayManager.kt`, `CommandRouter.kt`, Compose UI state/lists, or running profiler/ANR audits.
- **Pair with:** `jetpack-compose-performance`, `compose-architecture`, `compose-audit`, `anr-audit-and-fix`, `android-profiler`.

## Implementation Guidance
- **Bounded Work & Reuse:** Reuse `IntArray` image buffers (`HandDetector`) and audio buffers (`SpeechService`); use `DeltaVisionTracker` to skip unchanged card slots.
- **Thread Discipline:** Keep audio capture, vision scanning, and TTS on dedicated bounded dispatchers/executors (`Dispatchers.Default` / single-thread handlers); never block `Main` thread or hold Rust `Mutex` locks across long operations.
- **Compose Hygiene:** Use `collectAsStateWithLifecycle()`, `@Immutable` state classes, `Modifier.offset { }`/`graphicsLayer { }` lambdas for HUD animations, and `LazyColumn` with stable `key`s.
- **Idle Zero Cost:** When outside Clash Royale (`STANDBY` / `DISABLED`), zero capture loops, zero vision ticks, and zero audio threads may run.

## Constraints
- Never profile Compose or native latency on debug builds alone for final benchmarks; measure release/profileable builds.

## Measurable Verification
- Zero main-thread ANRs or `StrictMode` violations during emulator/device runs.
- Sustained active-session CPU/memory footprint and per-stage latencies measured and recorded honestly in `BENCHMARK_REPORT.md`.
