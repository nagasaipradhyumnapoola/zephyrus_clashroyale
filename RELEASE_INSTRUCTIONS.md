# RC2 installable candidate and verification

Version `1.0.0-rc.2`, application ID `com.zephyrus.controller`, versionCode2, minimum Android9/API28, target Android15/API35.

- `ZEPHYRUS-v1.0.0-rc.2-arm64-v8a.apk`: ARM64 phones, built/signed; physical execution unverified.
- `ZEPHYRUS-v1.0.0-rc.2-x86_64.apk`: Intel/AMD Android emulator on Windows/Linux. This is the laptop APK; it is not a Windows EXE.

Use the normal Android installer. An older debug-signed install cannot update to the private release certificate; preserve wanted data before removing an incompatible installation. The existing private release key is preserved locally and excluded from Git/source archives.

## Usage

1. Open Practice. Typed commands need no sensitive permissions.
2. For voice, grant Android microphone consent and explicitly enable Practice Mic; if a permission request interrupts activation, toggle it again after returning.
3. Bundled models load before capture begins. The switch is opt-in; wait for Android's microphone indicator before speaking.
4. Try “Play Knight left”, “Fireball right bridge”, “What cards do I have?”, “Cancel”, or “Stop”. Ordered requests are supported in the local action simulator.
5. Leaving/backgrounding/locking suspends voice. Resume is explicit, with mic off until opted in again.

Offline Android TTS voice data must already be installed for speech output. Use Minimal/Silent when uninterrupted command availability matters; full-duplex spoken interruption during TTS is unsupported.

## Release evidence

TEST_REPORT.md records 35 Rust, 10 JVM, 40 Debug Android and 40 signed Release Android passes. Lint has 0 errors/30 warnings. BENCHMARK_REPORT.md separates typed fixtures, generated file audio, idle recording and unmeasured physical/gameplay acceptance. SHA256SUMS.txt and APK_AUDIT assets describe the actual downloaded bytes.

Both APKs pass apksigner, zipalign and all ten packaged model/support digests. ARM64 native ELF segments have >=16 KiB alignment. Same-artifact instrumentation keeps are documented in BUILD.md; minification/resource shrinking remain enabled.

This is a prerelease for verified local-Practice scope. A publisher-authorized live action adapter, full physical/human/real-match acceptance, unsupported layout validation and inherited model redistribution review remain open. No complete Clash Royale match or maximum evaluation score is claimed.
