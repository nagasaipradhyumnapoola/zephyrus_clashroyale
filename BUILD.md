# Build on Windows

Requires JDK 17, Android SDK platform 36, Windows NDK 27.1.12297006 or compatible, Rust/MSVC and Android Rust targets. Kotlin/Compose/AGP versions are in Gradle; Rust dependencies are pinned by Cargo.lock.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.20.1+1'
rustup target add aarch64-linux-android x86_64-linux-android
# When ignored model/native dependencies are missing:
.\scripts\bootstrap_sherpa_deps.ps1
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest --max-workers=2 --console=plain
.\gradlew.bat :app:assembleRelease --max-workers=2 --console=plain
```

Gradle pre-build compiles the real Rust crate for both packaged ABIs. Inputs include Rust sources, C shim, build.rs, workspace profile and Cargo.lock. Release enables R8/resource shrinking and ABI-specific APKs. Dynamic-dependency inspection showed sherpa JNI needs ORT but not the separate C/C++ API wrappers; those wrappers are excluded.

Signing reads ignored keystore.properties or ZEPHYRUS_KEYSTORE_* / ZEPHYRUS_KEY_ALIAS environment variables. Missing signing no longer silently uses the Android debug key. Back up the private key to preserve update compatibility.

```powershell
Push-Location rust
cargo test
cargo clippy --all-targets -- -D warnings
Pop-Location
.\gradlew.bat :app:testDebugUnitTest --console=plain
.\gradlew.bat :app:connectedDebugAndroidTest --max-workers=2 --console=plain
# Instrumentation against actual minified release:
.\gradlew.bat :app:assembleReleaseAndroidTest -PqaBuildType=release --max-workers=2 --console=plain
```

`testDebugUnitTest` runs 10 JVM tests, including actual production-token contrast. JNI, lifecycle, model, system-consent and Compose tests live under `app/src/androidTest` (40 tests). See TEST_REPORT.md for measured results.

The bootstrap uses scripts/offline_assets.json to pin URLs, sizes and SHA256 values. scripts/verify_offline_assets.ps1 runs before Gradle preBuild and rejects missing or changed dependencies. Pinned text assets have canonical LF bytes via .gitattributes so Windows and Linux checks agree. `python scripts/verify_source_contracts.py` validates committed identities without downloading weights; actual APK builds verify all 14 runtime/support inputs. Use the PowerShell bootstrap for the supported Windows build; the shell bootstrap is historical.

Release instrumentation is a separate APK. Its calls into app libraries are outside the app shrinker's reachability graph. `app/proguard-instrumentation-api.pro` preserves the AndroidX types actually referenced by the compiled tests. Regenerate after test/library changes using the matching mapping/test APK, then rebuild and rerun both:

```powershell
python scripts/generate_instrumentation_keeps.py app/build/outputs/apk/androidTest/release/app-release-androidTest.apk app/build/outputs/mapping/release/mapping.txt app/proguard-instrumentation-api.pro
python scripts/audit_apk.py app/build/outputs/apk/release/app-arm64-v8a-release.apk --verify-offline-assets --output APK_AUDIT-arm64-v8a.json
```

API keeps trade some shrinking for same-artifact test compatibility; they do not establish a performance improvement. The APK audit verifies packaged model/support digests, ABI sizes and ARM64 ELF load-segment alignment. Also run Android `apksigner verify` and `zipalign -c -P 16 4` against the delivered bytes. See MODEL_LICENSES.md for model provenance.
