# Installable candidate and release gates

The deliverables are ABI-specific, signed ZEPHYRUS v1.0.0 APK candidates:

- ZEPHYRUS-v1.0.0-arm64-v8a.apk for ARM64 phones.
- ZEPHYRUS-v1.0.0-x86_64.apk for the test emulator.

BUILD.md describes Windows compilation. The user requested a GitHub prerelease before remaining tests. Publisher-authorized live actions, model redistribution clearance and physical acceptance remain unresolved; do not treat the prerelease as a production-ready release.

Install the appropriate ABI using Android's normal user-visible installer. A prior debug-signed install with the same application ID cannot update to the private release certificate; preserve any wanted data before removing an incompatible older installation. Do not use a debug certificate as a hidden signing fallback.

Start with typed Practice, which needs no sensitive permissions. Voice uses explicitly enabled local microphone capture and bundled ASR/VAD; offline Android TTS voice data must already be installed for speech output. Gameplay action dispatch remains blocked without an authorized adapter.

## Verification before any public release

1. All tests pass after the final source edit, including actual minified Android/JNI/model/UI execution.
2. apksigner verification succeeds and the SHA256 file matches delivered APK bytes.
3. Offline inference assets are present; ARM64 package is <=80,000,000 bytes.
4. Physical device, human speech, labeled real-match vision, latency, memory, suspension and 30-minute stability gates are measured.
5. Publisher authorization/adapter and inherited model licensing are resolved.
6. Test and benchmark reports distinguish generated fixtures, simulator, emulator and physical results.

Checksums and exact measured package breakdown are generated from the delivered bytes, not copied from historical Phase 8 builds.

RC1 source commit: `30aa69c46c4fbe652f8aeec9c4da156543957e4f`. GitHub prerelease tag: `v1.0.0-rc.1`. ARM64 APK is 56,201,289 bytes; see `SHA256SUMS.txt` and `APK_AUDIT-*.json` assets. The speech-prefix failure remains open and the newest runtime tests are deferred.
