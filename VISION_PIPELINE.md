# Vision, elixir and spatial pipeline

MediaProjection supplies normally consented full-display frames. On API 34+, default-display configuration removes ambiguous unrelated app-window selection. Ineligible capture detaches the virtual-display surface and discards queued frames. Projection stop releases resources and revokes readiness.

Images are copied under the producer lock with original capture time/session. HandDetector scans on an eligible background worker at a nominal 200 ms interval. JNI rejects stale source IDs, old/future images, invalid dimensions and pixel-count mismatches. Effective FPS remains a device measurement.

Rust computes hand/next-card/elixir ROIs. Delta hashes limit classification work. The inherited 103-class INT8 model uses shared ORT through a C shim. The historical 32/32 synthetic export-parity check establishes conversion parity only; it is not match accuracy.

Elixir uses bar color/pip observations, confidence/freshness and regeneration phases. Named zones resolve to scaled coordinates with card-type checks.

## Remaining live acceptance

Captured-content resizing, rotation, nav/cutout calibration, letterboxing and device-specific geometry remain unverified. Portrait full-display is the design assumption. Game updates, occlusion/effects and card variants need a labeled real-match corpus. Card/elixir >=98% is unmeasured. Real-game actions remain blocked pending authorization and adapter validation.
