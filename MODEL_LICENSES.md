# Model licenses and provenance

Checked 2026-12-04. Repository/runtime licensing does not by itself establish the license of every bundled trained weight or training dataset.

| Asset | Provenance | Status |
|---|---|---|
| Active RC2 INT8 Zipformer en-2023-06-26 | [Model author's repository](https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-en-2023-06-26), revision 672fbf1b30579d6585301139bb363f42a0ad4a24; exact files in scripts/offline_assets.json | Model card declares Apache-2.0. Runtime and dataset provenance remain distinct; this does not clear the other inherited assets. |
| Historical RC1 Streaming Zipformer English 20M mobile int8 | k2-fsa/sherpa-onnx asr-models release, 2023-02-17-mobile variant; not packaged in RC2 | Runtime repository is Apache-2.0. Model-specific weight/training-data terms need final distribution review; no blanket approval is claimed. |
| Silero VAD int8 | snakers4/silero-vad via sherpa-onnx model release | Upstream repository MIT verified through GitHub license API; retain notice and verify specific derivative provenance. |
| card_classifier.onnx, 103 classes | Local INT8 derivative of inherited YOLOv8n-cls card_classifier.ptl | Specific model license unresolved. Upstream foundation MIT does not establish separate weight licensing. Ultralytics repository license API returns AGPL-3.0. Confirm compliance for the actual trained model, obtain an appropriate license or retrain on a permissively licensed backbone with suitable data. |
| Android TTS | Installed system offline English voice | No neural TTS weights redistributed by ZEPHYRUS; system/voice provider terms apply. |

Primary sources: [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx), [Silero](https://github.com/snakers4/silero-vad), [Ultralytics licensing](https://www.ultralytics.com/license). The Ultralytics page describes AGPL/Enterprise alternatives; this document does not claim the inherited asset is automatically cleared under either.

Card art and Supercell game content have separate provenance from the ML runtime. Model/classifier licensing and publisher authorization remain unresolved production-distribution gates. The user requested an experimental APK prerelease before remaining tests; this is not a licensing-clearance claim.

APK audit JSON records actual bundled model bytes and SHA256, which establish artifact identity, not legal clearance.
