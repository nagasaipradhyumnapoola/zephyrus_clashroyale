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

testDebugUnitTest currently reports NO-SOURCE, not passing JVM test coverage. Kotlin/JNI, lifecycle, model and Compose tests live under app/src/androidTest.

The current bootstrap uses scripts/offline_assets.json to pin model/native URLs, sizes and SHA256 values. scripts/verify_offline_assets.ps1 runs before Gradle preBuild and rejects missing or changed dependencies. A clean asset restore and missing/corrupt fixtures were tested; see CURRENT_CHECKPOINT.md for the current Android failures and unverified release/device gates. Model-specific licensing/provenance still requires review.
