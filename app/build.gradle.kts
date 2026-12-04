import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystoreProps = Properties().apply {
    val propsFile = rootProject.file("keystore.properties")
    if (propsFile.exists()) {
        FileInputStream(propsFile).use { load(it) }
    }
}

android {
    namespace = "com.zephyrus.controller"
    compileSdk = 36
    ndkVersion = "27.1.12297006"
    testBuildType = providers.gradleProperty("qaBuildType").getOrElse("debug")

    defaultConfig {
        applicationId = "com.zephyrus.controller"
        minSdk = 28
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.0-rc.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            val storePath = keystoreProps.getProperty("storeFile")
                ?: System.getenv("ZEPHYRUS_KEYSTORE_PATH")
            if (!storePath.isNullOrBlank() && rootProject.file(storePath).exists()) {
                storeFile = rootProject.file(storePath)
                storePassword = keystoreProps.getProperty("storePassword")
                    ?: System.getenv("ZEPHYRUS_KEYSTORE_PASSWORD")
                keyAlias = keystoreProps.getProperty("keyAlias")
                    ?: System.getenv("ZEPHYRUS_KEY_ALIAS")
                keyPassword = keystoreProps.getProperty("keyPassword")
                    ?: System.getenv("ZEPHYRUS_KEY_PASSWORD")
            }
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = false
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            ndk {
                debugSymbolLevel = "NONE"
            }
            val relSigning = signingConfigs.findByName("release")
            // Never silently label a debug-signed artifact as a release.
            signingConfig = relSigning?.takeIf { it.storeFile != null }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
                "proguard-instrumentation-api.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    sourceSets {
        getByName("main") {
            jniLibs.srcDirs("src/main/jniLibs", layout.buildDirectory.dir("generated/rustJniLibs"))
        }
    }

    packaging {
        jniLibs {
            // Compress libraries in the APK; Android extracts them for normal native loading.
            useLegacyPackaging = true
            // sherpa JNI depends directly on ORT, not the separate C/C++ API wrappers.
            excludes += setOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so")
            // Cargo's release profile already strips this library; avoid a second strip pass.
            keepDebugSymbols += "**/libzephyrus_core.so"
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Jetpack Compose
    val composeBom = platform("androidx.compose:compose-bom:2025.01.01")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // JSON parsing (card database metadata)
    implementation("com.google.code.gson:gson:2.11.0")

    // Unit & instrumentation testing
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

val buildRustCore by tasks.registering(Exec::class) {
    group = "rust"
    description = "Compile zephyrus-core native libraries via Android NDK"
    workingDir = rootProject.projectDir
    inputs.dir(rootProject.file("rust/zephyrus-core/src"))
    inputs.dir(rootProject.file("rust/zephyrus-core/c_shim"))
    inputs.file(rootProject.file("rust/zephyrus-core/build.rs"))
    inputs.file(rootProject.file("rust/Cargo.toml"))
    inputs.file(rootProject.file("rust/Cargo.lock"))
    inputs.file(rootProject.file("rust/zephyrus-core/Cargo.toml"))
    inputs.file(rootProject.file("scripts/build_rust.ps1"))
    outputs.dir(layout.buildDirectory.dir("generated/rustJniLibs"))
    commandLine(
        "powershell", "-NoProfile", "-ExecutionPolicy", "Bypass",
        "-File", rootProject.file("scripts/build_rust.ps1").absolutePath
    )
}

val verifyOfflineAssets by tasks.registering(Exec::class) {
    group = "verification"
    description = "Reject missing or changed bundled offline model/native dependencies"
    workingDir = rootProject.projectDir
    commandLine("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass",
        "-File", rootProject.file("scripts/verify_offline_assets.ps1").absolutePath)
}

tasks.named("preBuild") {
    dependsOn(verifyOfflineAssets, buildRustCore)
}
