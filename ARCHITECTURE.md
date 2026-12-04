# Architecture

Kotlin owns Android services, consent, Compose, AudioRecord, MediaProjection, offline platform TTS and windows. Rust owns intent, aliases, knowledge, state/geometry/elixir, validation, ordering, cancellation, simulator execution, verification and local telemetry.

`ZephyrusNative.kt` is the typed JNI gateway. A mutex protects the process-global Rust engine. Lifecycle transitions rotate monotonic session tokens and discard invalid work. Frames retain capture time/source session; JNI rejects stale, malformed, future, inactive and practice-overwriting frames.

```mermaid
sequenceDiagram
  participant User
  participant Android
  participant Rust
  participant Simulator
  User->>Android: Explicit command in Practice
  Android->>Rust: Transcript, session, genuine timing or zero for typed input
  Rust->>Rust: Parse, validate, order, check freshness
  Rust->>Simulator: Requested action when affordable and in hand
  Simulator-->>Rust: Hand cycle, cost, outcome
  Rust->>Rust: Verify
  Rust-->>Android: State, queue, available measurements
  Android-->>User: Compose / eligible offline feedback
```

Real-game gestures have a hard fail-closed publisher gate. Accessibility permission is not publisher authorization. No hidden state, process injection or autonomous play is used.

The engine mutex also serializes inference with lifecycle calls; suspension latency must be measured under load. Geometry uses calibrated normalized regions. Portrait/full-display assumptions and live corpus validation remain limitations; see VISION_PIPELINE.md.
