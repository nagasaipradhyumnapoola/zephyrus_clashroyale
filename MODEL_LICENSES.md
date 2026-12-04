# Model Licenses & Distribution Obligations

This document tracks all machine-learning model assets bundled or evaluated for ZEPHYRUS, their upstream provenance, and redistribution obligations.

## Active / Candidate Speech & VAD Models

| Asset | Source | License | Obligations |
|---|---|---|---|
| **sherpa-onnx Zipformer English models** (`sherpa-onnx-zipformer-en-2023-04-01`, `sherpa-onnx-streaming-zipformer-en-20M-2023-02-17`, `sherpa-onnx-streaming-zipformer-en-kroko-2025-08-06`) | `k2-fsa/sherpa-onnx` (`asr-models`) | Apache-2.0 | Retain Apache-2.0 license notice and attribution in distribution documentation and in-app license viewer. Verify any model-specific model-card terms (e.g., Kroko/LibriSpeech/GigaSpeech training corpus notes) before selecting the final bundled model. |
| **Silero VAD** (`silero_vad.onnx` / `silero_vad.int8.onnx`) | `snakers4/silero-vad` via `k2-fsa/sherpa-onnx` | MIT | Retain MIT copyright and permission notice. |

## Card Vision Classifier

| Asset | Source | License | Obligations & Notes |
|---|---|---|---|
| **Baseline `card_classifier.ptl`** | Inherited repository (`103` card classes, `YOLOv8n-cls` weights exported to TorchScript Lite) | **Inherited MIT repository asset; Ultralytics YOLOv8 architecture note** | The upstream repository distributes `card_classifier.ptl` under its MIT-licensed repo. Because Ultralytics YOLOv8 training code is AGPL-3.0 (unless covered by an Ultralytics Enterprise license), **verify licensing compliance before commercial redistribution** or retrain using an Apache-2.0/MIT backbone (e.g., MobileNetV3 / ConvNeXt-Tiny / timm). Any ONNX/INT8 derivative produced locally from `card_classifier.ptl` inherits the same upstream provenance disclosure. |

## Built-In Offline Text-to-Speech

- ZEPHYRUS does **not** bundle any neural TTS weights (`0 B` model footprint). It uses Android's platform `android.speech.tts.TextToSpeech` with user-installed offline system voices.
