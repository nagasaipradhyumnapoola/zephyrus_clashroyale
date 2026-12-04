---
name: zephyrus-model-optimization
description: Use when exporting, quantizing, benchmarking, or validating ONNX/TFLite/sherpa-onnx ML models, hotwords, or model licenses in ZEPHYRUS.
---

# ZEPHYRUS Model Optimization & Licensing

## Scope
Governs ML model footprint, INT8 quantization, runtime consolidation, accuracy parity validation, checksum verification, and license compliance (`MODEL_LICENSES.md`).

## Activation Criteria
- **Use when:** Updating `card_classifier.onnx`, `silero_vad.int8.onnx`, `sherpa-onnx` Zipformer models, `scripts/export_card_classifier.py`, `scripts/bootstrap_sherpa_deps.ps1`, or `MODEL_LICENSES.md`.

## Implementation Guidance
- **Runtime Consolidation:** Run both ASR/VAD (`sherpa-onnx`) and card classification (`card_classifier.onnx`) on the single shared `libonnxruntime.so`. Never bundle PyTorch Mobile or duplicate ONNX Runtime binaries.
- **Quantized Models Only:** Use `streaming-zipformer-en-20M-2023-02-17-mobile` (INT8 encoder/joiner), `silero_vad.int8.onnx` (`~212 KB`), and INT8 quantized `card_classifier.onnx` (`1,629,630` B).
- **Zero-Weight TTS:** Rely on Android system offline `TextToSpeech` (`0 B` APK footprint).
- **Parity Before Replacement:** Any model swap or quantization MUST pass parity/WER/accuracy checks against the baseline before replacing the active asset.
- **Checksum & Reproducibility:** Record SHA-256 checksums and pinned upstream sources in `scripts/bootstrap_sherpa_deps.ps1` and `MODEL_LICENSES.md`.

## Constraints
- Never sacrifice reliable command or card recognition just to shave megabytes.
- Keep all essential inference models bundled inside the offline-ready APK (`ZEPHYRUS-release-arm64-v8a.apk`).
- Retain Apache-2.0, MIT, and Ultralytics YOLOv8 provenance notices in `MODEL_LICENSES.md` and the in-app licenses view.

## Measurable Verification
- `card_classifier.onnx` achieves `32/32` Top-1 parity on reference crops (`scripts/export_card_classifier.py`).
- All bundled assets verify via SHA-256 and pass cold-start loading tests on emulator/device.
