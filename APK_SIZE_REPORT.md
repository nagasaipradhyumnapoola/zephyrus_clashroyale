# ZEPHYRUS APK size report

## RC2 signed candidate — 2026-12-05

| ABI | Bytes | Decimal MB | MiB | SHA256 |
|---|---:|---:|---:|---|
| ARM64 | 75,826,973 | 75.827 | 72.314 | `7ecef44957a537ba0c255cf79b33fbbeb4c2e40bbacaca07d7b397acfbfb6325` |
| x86_64 | 76,674,342 | 76.674 | 73.122 | `2476cdb20375e17fadd577dedcc2e6d0f0b23964f9fe2cbc4976135212edfaa9` |

Both APKs pass Android apksigner verification with the existing private release certificate (v2), zipalign `-P 16`, ABI isolation and all ten packaged model/support asset digests. All five ARM64 native libraries have >=16 KiB PT_LOAD alignment, read from the packaged ELF bytes. This is not physical 16 KiB-page execution evidence.

The primary 80,000,000-byte target is met; the 50 MB stretch target is not. R8/resource shrink remain enabled, with API keeps for same-artifact testing. No PyTorch runtime, unused sherpa C/C++ wrappers or old speech model variants are packaged.

| ARM64 group | Compressed bytes | Raw bytes | Files |
|---|---:|---:|---:|
| other | 45,126 | 131,398 | 99 |
| dex | 6,996,248 | 6,996,248 | 1 |
| lib/arm64-v8a | 7,770,606 | 21,221,704 | 5 |
| other_models | 1,266,083 | 1,842,490 | 2 |
| speech_models | 59,181,170 | 72,654,782 | 4 |
| resources | 513,107 | 570,853 | 277 |

ZIP structures/signatures account for the remainder. Per-entry hashes/alignment are in the APK_AUDIT release assets. Runtime memory is reported separately in BENCHMARK_REPORT.md.

## Historical measurements

## RC1 Experimental Prerelease — 2026-12-04

Measured from the signed APK built from source commit `30aa69c46c4fbe652f8aeec9c4da156543957e4f`. This is package verification, not runtime acceptance.

- ARM64: **56,201,289 bytes / 56.201 MB / 53.598 MiB**. Passes the 80,000,000-byte target; the 50 MB stretch target is not met.
- x86_64: **58,802,922 bytes / 58.803 MB / 56.079 MiB**.
- ARM64 SHA256: `0f8dfffe3dca8a6530b19f6377441160f0d3e3e21f3f82d8e69b4aeeb9b3cc90`.
- x86_64 SHA256: `5bd2acd29aa07c45f785d3da4ef2cd9e9c12b51dc78b49363067dda0756b80e0`.
- Both signatures verified with APK Signature Scheme v2 using the existing ZEPHYRUS release certificate. No debug-signing fallback.
- APK ZIP alignment check passes; all five ARM64 native libraries have 16 KiB PT_LOAD alignment. This does not claim execution on a physical 16 KiB-page device.
- Only the selected ABI is packaged. No PyTorch runtime, extra sherpa C/C++ wrappers or duplicate speech-model variants are bundled. Production manifest has no INTERNET permission.

| ARM64 group | ZIP entry bytes | Raw bytes | Files |
|---|---:|---:|---:|
| Speech model + tokens | 30,513,031 | 35,166,853 | 4 |
| Native libraries | 21,220,912 | 21,220,912 | 5 |
| DEX | 2,615,940 | 2,615,940 | 1 |
| Card classifier + VAD | 1,266,083 | 1,842,490 | 2 |
| Resources | 466,938 | 523,245 | 273 |
| Other | 31,679 | 107,101 | 81 |

ZIP headers/signatures/alignment account for the remainder. `APK_AUDIT-*.json` release assets contain individual model hashes. Runtime memory, latency, accuracy and stability targets remain unmeasured; a known speech-prefix failure is disclosed in TEST_REPORT.md.

The sections below retain historical Phase 0/8 measurements; they are not the current RC1 byte counts.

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

*Measured Phase 8 Release APK Results (`app-arm64-v8a-release.apk` -> `ZEPHYRUS-v1.0.0-arm64-v8a.apk`):*

## Phase 8 Optimized Release APK Breakdown (Measured)

Source artifact analyzed via ZIP Central Directory inspection (`assembleRelease` with ABI splits, R8 minification, resource shrinking, Rust `opt-level = "z"` + ThinLTO + symbol stripping, and `debugSymbolLevel = "NONE"`):

- **`arm64-v8a` Release APK (`ZEPHYRUS-v1.0.0-arm64-v8a.apk`)**: **`60,847,813` bytes (`58.03 MiB` / `60.85 MB`)** — **87.28% reduction** from `478,403,200` bytes (`456.24 MiB`), well within the `<= 80 MB` target.
- **`x86_64` Release APK (`ZEPHYRUS-v1.0.0-x86_64.apk`)**: **`63,825,136` bytes (`60.87 MiB` / `63.83 MB`)**.

| Component (`arm64-v8a` Release) | Compressed Bytes | Compressed (MiB) | Uncompressed (MiB) | Files | Delta vs Baseline |
|---|---:|---:|---:|---:|---|
| `assets/sherpa-onnx-streaming-zipformer-en-20M-2023-02-17-mobile` | 30,513,031 | 29.10 | 33.54 | 4 | `-130.92 MiB` (migrated to 20M streaming int8) |
| `lib/arm64-v8a` (uncompressed page-aligned `.so` for direct `mmap`) | 25,906,768 | 24.71 | 24.71 | 7 | `-58.06 MiB` (`libpytorch_jni_lite.so` removed; `libzephyrus_core.so` = `607,376` B) |
| `classes.dex` (R8 minified single DEX) | 2,572,516 | 2.45 | 2.45 | 1 | `-27.81 MiB` (13 DEX -> 1 DEX) |
| `assets/card_classifier.onnx` (INT8) | 1,117,667 | 1.07 | 1.55 | 1 | `-4.19 MiB` (`card_classifier.ptl` removed) |
| `res/` + `resources.arsc` (R8 shrunk) | 466,890 | 0.45 | 0.50 | 273 | `-1.67 MiB` (815 -> 273 resource entries) |
| `assets/silero_vad.int8.onnx` | 148,416 | 0.14 | 0.20 | 1 | `-1.73 MiB` (FP32 -> INT8) |
| `assets/*.json`, `hotwords.txt`, `baseline.prof*`, `META-INF` | ~30,000 | ~0.03 | ~0.09 | ~80 | Removed `okhttp3` & unused assets |

> [!NOTE]
> Native `.so` libraries remain uncompressed (`useLegacyPackaging = false`) so Android loads them directly via zero-copy `mmap` from the APK (faster startup, lower installed `/data/app` storage overhead, and 16KB page compatibility). Switching to compressed `useLegacyPackaging = true` could save an additional ~13 MB in download size at the cost of extra installed disk space on-device, and is unnecessary given the `58.03 MiB` (`60.85 MB`) size already clears the `80 MB` ceiling with ~20 MB headroom.
