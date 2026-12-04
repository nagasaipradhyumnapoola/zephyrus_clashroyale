# Builds zephyrus-core Rust shared libraries for Android ABIs using ANDROID_HOME / NDK.
param(
    [string[]]$Abis = @("arm64-v8a", "x86_64"),
    [switch]$Release = $true
)

$ErrorActionPreference = "Stop"

$RootDir = (Resolve-Path (Join-Path $PSScriptRoot ".."))
$RustDir = Join-Path $RootDir "rust"
$OutBase = Join-Path $RootDir "app\build\generated\rustJniLibs"

$SdkRoot = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } elseif ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { Join-Path $env:LOCALAPPDATA "Android\Sdk" }
$NdkDirRoot = Join-Path $SdkRoot "ndk"
if (-not (Test-Path $NdkDirRoot)) {
    throw "Android NDK not found under $NdkDirRoot"
}
$NdkDir = (Get-ChildItem $NdkDirRoot | Sort-Object Name -Descending | Select-Object -First 1).FullName
$LlvmBin = Join-Path $NdkDir "toolchains\llvm\prebuilt\windows-x86_64\bin"

if (-not (Test-Path $LlvmBin)) {
    throw "NDK LLVM toolchain not found at $LlvmBin"
}

$env:CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER = Join-Path $LlvmBin "aarch64-linux-android28-clang.cmd"
$env:CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER = Join-Path $LlvmBin "x86_64-linux-android28-clang.cmd"
$env:CC_aarch64_linux_android = $env:CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER
$env:CC_x86_64_linux_android = $env:CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER
$env:AR_aarch64_linux_android = Join-Path $LlvmBin "llvm-ar.exe"
$env:AR_x86_64_linux_android = Join-Path $LlvmBin "llvm-ar.exe"

# Android devices with 16 KiB pages cannot load Rust's default 4 KiB-aligned ELF.
# Preserve any caller-provided target flags and request the required ARM64 layout.
$taskArmRustFlags = [string]$env:CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS
if (-not $taskArmRustFlags.Contains("max-page-size=16384")) {
    $env:CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS =
        ($taskArmRustFlags + " -C link-arg=-Wl,-z,max-page-size=16384").Trim()
}

$AbiMap = @{
    "arm64-v8a" = "aarch64-linux-android"
    "x86_64"    = "x86_64-linux-android"
}

Push-Location $RustDir
try {
    foreach ($abi in $Abis) {
        $triple = $AbiMap[$abi]
        if (-not $triple) { throw "Unsupported ABI: $abi" }

        Write-Host "Building zephyrus-core for $abi ($triple)..."
        if ($Release) {
            & cargo build -p zephyrus-core --target $triple --release
        } else {
            & cargo build -p zephyrus-core --target $triple
        }
        if ($LASTEXITCODE -ne 0) {
            throw "cargo build failed for $triple"
        }

        $profileDir = if ($Release) { "release" } else { "debug" }
        $soSrc = Join-Path $RustDir "target\$triple\$profileDir\libzephyrus_core.so"
        $dstDir = Join-Path $OutBase $abi
        New-Item -ItemType Directory -Force -Path $dstDir | Out-Null
        Copy-Item -Force $soSrc (Join-Path $dstDir "libzephyrus_core.so")
        $size = (Get-Item (Join-Path $dstDir "libzephyrus_core.so")).Length
        Write-Host "Packaged $abi libzephyrus_core.so ($size bytes)"
    }
} finally {
    Pop-Location
}
