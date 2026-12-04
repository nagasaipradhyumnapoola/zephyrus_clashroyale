# ZEPHYRUS APK Size Report

## Baseline Package Breakdown (Measured)

Source artifact analyzed via ZIP Central Directory inspection:
- **Size**: `478,403,200` bytes (`456.24 MiB` / `478.40 MB`)
- **Total ZIP entries**: `947`

| Component | Compressed Bytes | Compressed (MiB) | Uncompressed (MiB) | Files | Notes |
|---|---:|---:|---:|---:|---|
| `assets/sherpa-onnx-zipformer-en-2023-04-01` | 167,791,195 | 160.02 | 180.10 | 6 | Offline Zipformer int8 (`encoder` alone = `187,789,280` B raw) |
| `lib/arm64-v8a` | 86,792,928 | 82.77 | 82.77 | 8 | Includes `libpytorch_jni_lite.so` (`60.42 MB`), `libonnxruntime.so` (`15.99 MB`), sherpa-onnx JNI/C APIs |
| `lib/x86` | 68,340,660 | 65.17 | 65.17 | 4 | Unstripped emulator ABI bundled in universal APK |
| `lib/x86_64` | 65,530,320 | 62.49 | 62.49 | 4 | Unstripped emulator ABI bundled in universal APK |
| `lib/armeabi-v7a` | 48,317,068 | 46.08 | 46.08 | 4 | Unstripped 32-bit ARM ABI bundled in universal APK |
| `classes*.dex` (13 DEX files) | 31,729,880 | 30.26 | 30.26 | 13 | Unminified debug/unshrunk bytecode (`classes.dex` = `17.31 MB`, `classes12.dex` = `11.28 MB`) |
| `assets/card_classifier.ptl` | 5,514,844 | 5.26 | 6.12 | 1 | PyTorch Mobile Lite YOLOv8n-cls FP32 (`103` classes) |
| `assets/silero_vad.onnx` | 1,959,549 | 1.87 | 2.22 | 1 | Unquantized Silero VAD |
| `resources.arsc` + `res/` | 2,222,847 | 2.12 | 2.83 | 815 | Includes `inter_regular.ttf` (`876 KB` raw) and unshrunk Material/AppCompat resources |
| `assets/card-data.json`, `card_classes.json`, `hotwords.txt` | 13,575 | 0.01 | 0.06 | 3 | Metadata & hotwords |
| Other (`okhttp3`, `kotlin`, `META-INF`, `AndroidManifest.xml`) | ~58,000 | ~0.06 | ~0.09 | 86 | Cloud HTTP client & metadata |

### Key Bottlenecks Identified

1. **Redundant ML Runtime (`libpytorch_jni_lite.so`)**: `239.6 MB` across 4 ABIs (`60.4 MB` on `arm64-v8a` alone) solely to execute a `6.12 MiB` card classifier, even though `libonnxruntime.so` (`15.99 MB`) is already present for `sherpa-onnx`.
2. **Oversized Offline Speech Model**: `160.02 MiB` compressed (`180.10 MiB` raw) for `sherpa-onnx-zipformer-en-2023-04-01`.
3. **Multi-ABI Fat Packaging**: Bundles `x86`, `x86_64`, `armeabi-v7a`, and `arm64-v8a` into one APK (`~182 MB` of unused emulator/legacy ABIs for ARM64 phones).
4. **No Release R8/Resource Shrinking**: `30.26 MiB` of unminified DEX files + unused OkHttp/Coil/cloud clients.

## ZEPHYRUS Optimization Targets & Strategy

- **Primary Target**: Complete offline-ready `arm64-v8a` release APK `<= 80 MB` (stretch `<= 50 MB`).
- **Planned Actions (Phases 4, 5, 8)**:
  - Consolidate card classifier onto ONNX Runtime (`libonnxruntime.so`) and quantize weights -> eliminate `pytorch_android_lite` (`-60.4 MB` on ARM64, `-239.6 MB` multi-ABI).
  - Benchmark and migrate to a streaming English Zipformer int8 model (`streaming-zipformer-en-20M` / `kroko`) + `silero_vad.int8.onnx` (`212 KB`).
  - Remove cloud clients (`AnthropicClient`, `GeminiClient`, `RoboflowClient`), `okhttp3`, and `coil-compose`.
  - Package `arm64-v8a` separately (`splits { abi }`), enable R8 (`isMinifyEnabled = true`, `isShrinkResources = true`), strip native debug symbols, and enable LTO + `opt-level = "z"` for the Rust `libzephyrus_core.so`.

*Optimized measurements will be recorded here upon completion of Phase 8 and Phase 10.*
