# Changelog

All notable engineering phases for **ZEPHYRUS** (`com.zephyrus.controller`) are documented here.

## Phase 0 — Baseline Audit & Measurements
- Preserved the upstream baseline on branch `clash-commander-baseline`.
- Performed a byte-level ZIP Central Directory audit of the `478,403,200`-byte (`456.24 MiB`) baseline APK.
- Audited all Gradle dependencies, assets (`card_classifier.ptl`, `card-data.json`, `card_classes.json`, `hotwords.txt`, `sherpa-onnx` models), Android permissions, services, and cloud integrations (`AnthropicClient`, `GeminiClient`, `RoboflowClient`).
- Established [APK_SIZE_REPORT.md](APK_SIZE_REPORT.md), [ATTRIBUTION.md](ATTRIBUTION.md), [MODEL_LICENSES.md](MODEL_LICENSES.md), and [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md).
