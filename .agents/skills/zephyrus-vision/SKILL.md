---
name: zephyrus-vision
description: Use when modifying CardClassifier, HandDetector, ScreenCaptureService, c_shim/ort_bridge.c, vision.rs, delta.rs, or card_classifier.onnx / card_classes.json.
---

# ZEPHYRUS Real-Time Vision Pipeline (Lens & Delta)

## Scope
Covers `MediaProjection` capture, selective ROI delta hashing (`delta.rs`), ONNX Runtime INT8 card classification (`vision.rs` + `c_shim/ort_bridge.c` + `card_classifier.onnx`), hand-slot freshness tracking, and deck compatibility checks.

## Activation Criteria
- **Use when:** Editing `HandDetector.kt`, `CardClassifier.kt`, `ScreenCaptureService.kt`, `rust/zephyrus-core/src/vision.rs`, `delta.rs`, `c_shim/ort_bridge.c`, or `scripts/export_card_classifier.py`.
- **Pair with:** `zephyrus-elixir`, `zephyrus-model-optimization`, `zephyrus-realtime-performance`.

## Implementation Guidance
- **Single Runtime Consolidation:** Execute `card_classifier.onnx` (`1,629,630` B INT8) via `c_shim/ort_bridge.c` (`ORT_API_VERSION 17`) using `libonnxruntime.so` already bundled with `sherpa-onnx`. Never reintroduce `pytorch_android_lite`.
- **Selective ROI & Delta Tracking:** Hash calibrated 4-hand-slot + next-card ROIs (`delta.rs`) and run ONNX inference only when ROI hashes change or freshness (`400 ms`) expires. Never run full-screen neural inference per frame.
- **Zero-Copy Frame Buffer:** Reuse a single `IntArray` buffer in `HandDetector` across frames; pass dimensions + display insets (`insetTop`, `insetBottom`) to `ZephyrusNative.processFrameJson`.
- **Graceful Degradation:** Distinguish dimmed insufficient-elixir cards from empty/transitioning slots via temporal smoothing (`SLOT_GRACE_MISSES`) and brightness normalization (`TARGET_BRIGHTNESS = 0.45`). Flag stale frames, loading screens, overlays, and unsupported deck cards (`CardClassifier.unsupportedDeckCards`).

## Constraints
- App-scoped `MediaProjection` preferred; immediately pause capture and discard buffered pixels when `com.supercell.clashroyale` is not foreground.
- Never write captured frames to disk by default.

## Measurable Verification
- `card_classifier.onnx` matches baseline PyTorch predictions `32/32` Top-1 on synthetic crops.
- `HandDetector` allocates zero per-frame `Bitmap` copies on the hot scan loop (`180 ms` cadence).
- Unsupported cards in imported decks are explicitly surfaced in Deck UI & warnings.
