---
name: zephyrus-elixir
description: Use when working on live elixir bar estimation, elixir regeneration phases, occlusion detection, ElixirEstimator in elixir.rs, or elixir-gated action validation.
---

# ZEPHYRUS Live Elixir Engine

## Scope
Implements real-time 0–10 elixir estimation from calibrated screen strips (`elixir.rs`), battle phase regeneration modeling (`Normal1x`, `Double2x`, `Triple3x`), occlusion/flash handling, and affordability gating.

## Activation Criteria
- **Use when:** Modifying `rust/zephyrus-core/src/elixir.rs`, `HandDetector.kt` `ElixirObservation`, elixir UI indicators, or elixir validation in `validator.rs`.
- **Pair with:** `zephyrus-vision`, `zephyrus-state-engine`, `zephyrus-verification`.

## Implementation Guidance
- **Structured Observation (`ElixirObservation`):** Track `value: f32` (fractional pip progress), `integer_value: u8` (`0..=10`), `confidence: f32`, `status: ObservationStatus` (`Available`, `Uncertain`, `Unavailable`), `phase: BattlePhase`, and monotonic `timestamp_ms`.
- **Visual Strip Analysis:** Sample the calibrated elixir bar ROI (`spatial.rs`), classify magenta active pips vs dark empty segments, and detect white card-play/overtime flashes or occlusions (`ObservationStatus::Unavailable`) rather than reporting bogus `0` elixir.
- **Temporal Consistency & Spending:** Smooth noisy single-frame dips while snapping cleanly when a known card cost is spent; integrate `BattlePhase` regeneration rates (`0.357/s`, `0.714/s`, `1.071/s`).
- **Honest Uncertainty:** If `elixir_is_reliable()` is false, `validator.rs` MUST reject live-mode execution and `EchoResponseEngine` MUST explicitly state `"I could not reliably determine your current elixir."`

## Constraints
- Never fabricate precision beyond visual evidence or allow uncertain-elixir actions in live Clash Royale sessions.

## Measurable Verification
- `elixir.rs` unit tests cover `0..=10` pip strips, occluded/flash frames (`Unavailable`), and `1x`/`2x`/`3x` regeneration.
- Labeled fixture benchmark targets `> 98%` integer elixir accuracy on supported observations.
