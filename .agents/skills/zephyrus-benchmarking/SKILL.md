---
name: zephyrus-benchmarking
description: Use when collecting, computing, or reporting latency percentiles, recognition accuracy, elixir accuracy, RAM/CPU/battery metrics, or BENCHMARK_REPORT.md in ZEPHYRUS.
---

# ZEPHYRUS True Benchmarking & Telemetry

## Scope
Ensures honest, monotonic, end-to-end measurement across `telemetry.rs`, the Performance screen, and `BENCHMARK_REPORT.md`.

## Activation Criteria
- **Use when:** Updating `rust/zephyrus-core/src/telemetry.rs`, building the Performance screen, running latency/accuracy/resource benchmarks, or authoring `BENCHMARK_REPORT.md`.

## Implementation Guidance
- **8 Monotonic Pipeline Timestamps (`PipelineStage`):** `SpeechOnset`, `SpeechEndpoint`, `RecognitionComplete`, `IntentComplete`, `ValidationComplete`, `ActionSubmitted`, `ActionComplete`, `VerificationComplete`.
- **Separate Latency Reporting:** Always report **Speech-End-to-Action** (`SpeechEndpoint -> ActionComplete`) and **Speech-End-to-Verified** (`SpeechEndpoint -> VerificationComplete`) separately, excluding intentional resource-wait queue pauses when reporting immediate command responsiveness.
- **Real Statistics:** Compute `median`, `p95`, and `max` over actual recorded samples (`LatencyMetrics`). When `sample_count == 0`, display `—` / `"No samples yet"` rather than placeholder numbers.
- **Targets (Not Guarantees):** Median `< 350 ms`, P95 `< 600 ms`, command accuracy `>= 97%`, elixir accuracy `>= 98%`, simulator verified success `>= 99%`. Report actual measured results, including failures or shortfalls.

## Constraints
- **ZERO FABRICATED METRICS:** Never reuse Clash Commander's `~170 ms` claim, hardcode fake FPS/RAM/latency numbers, or report unexecuted benchmarks as passed.

## Measurable Verification
- `telemetry::tests::computes_real_percentiles_without_fabrication` passes.
- `BENCHMARK_REPORT.md` cites exact commands, test fixtures, sample counts (`N`), hardware/emulator specs, and observed outputs.
