# ZEPHYRUS Vision Pipeline (Lens + Delta + Hand + Elixir + Spatial)

## Consolidated Inference Runtime
- **Eliminated PyTorch Mobile**: Removed `org.pytorch:pytorch_android_lite` and `card_classifier.ptl` (`6.41 MB` model + `60.4 MB` ARM64 runtime).
- **Quantized ONNX Card Classifier**: Exported and dynamically quantized to `assets/card_classifier.onnx` (`1,629,630` bytes, INT8, `32/32` Top-1 parity against baseline on synthetic crops).
- **Shared Runtime via C Shim**: `rust/zephyrus-core/c_shim/ort_bridge.c` binds directly to `libonnxruntime.so` (`v1.17.1`, `ORT_API_VERSION = 17`) already bundled for `sherpa-onnx`.

## Selective Delta & Elixir Pipeline
- `HandDetector` reuses a single `IntArray` pixel buffer with zero per-frame allocations.
- `DeltaVisionTracker` hashes calibrated card-slot ROIs (`spatial.rs`) and triggers ONNX classification only when a slot changes or freshness (`400 ms`) expires.
- `ElixirEstimator` reads the calibrated elixir bar strip, classifies magenta/dark pip ratios (`0..10`), detects white flashes/occlusions (`ObservationStatus::Unavailable`), and tracks confidence and regeneration phase.
- `ScreenGeometry` scales normalized arena coordinates across resolutions, aspect ratios, and display cutouts, and enforces card-type deployment constraints (preventing non-spell ground cards from targeting enemy towers directly).
