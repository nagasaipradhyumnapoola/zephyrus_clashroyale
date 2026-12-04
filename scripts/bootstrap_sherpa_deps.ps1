# Downloads and verifies ZEPHYRUS offline streaming ASR, Silero VAD (int8),
# and sherpa-onnx Android JNI libraries for arm64-v8a (and optional x86_64 emulator).
param(
    [switch]$IncludeX86_64 = $true
)

$ErrorActionPreference = "Stop"

$RootDir = (Resolve-Path (Join-Path $PSScriptRoot ".."))
Set-Location $RootDir

$AssetsDir = Join-Path $RootDir "app\src\main\assets"
$ModelDir = Join-Path $AssetsDir "sherpa-onnx-streaming-zipformer-en-20M-2023-02-17-mobile"
$Arm64JniDir = Join-Path $RootDir "app\src\main\jniLibs\arm64-v8a"
$X86_64JniDir = Join-Path $RootDir "app\src\main\jniLibs\x86_64"

$ZipformerUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-streaming-zipformer-en-20M-2023-02-17-mobile.tar.bz2"
$SileroVadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad.int8.onnx"
$SherpaAndroidUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.12.23/sherpa-onnx-v1.12.23-android.tar.bz2"

$CacheDir = Join-Path $env:TEMP "zephyrus_sherpa_cache"
New-Item -ItemType Directory -Force -Path $CacheDir, $ModelDir, $Arm64JniDir | Out-Null
if ($IncludeX86_64) { New-Item -ItemType Directory -Force -Path $X86_64JniDir | Out-Null }

function Fetch-Asset([string]$Url, [string]$OutPath) {
    if ((Test-Path $OutPath) -and ((Get-Item $OutPath).Length -gt 0)) {
        Write-Host "OK  : cached $(Split-Path $OutPath -Leaf)"
        return
    }
    Write-Host "GET : $Url"
    & curl.exe -4 -L -sS -o $OutPath $Url
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path $OutPath) -or ((Get-Item $OutPath).Length -le 0)) {
        throw "Download failed: $Url"
    }
}

$ZipformerTar = Join-Path $CacheDir "zipformer-20m-mobile.tar.bz2"
$VadFile = Join-Path $AssetsDir "silero_vad.int8.onnx"
$SherpaTar = Join-Path $CacheDir "sherpa-android.tar.bz2"

Fetch-Asset $ZipformerUrl $ZipformerTar
Fetch-Asset $SileroVadUrl $VadFile
Fetch-Asset $SherpaAndroidUrl $SherpaTar

$TmpExtract = Join-Path $CacheDir "extract_$([guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory -Force -Path $TmpExtract | Out-Null
try {
    $ModelFiles = @(
        "sherpa-onnx-streaming-zipformer-en-20M-2023-02-17-mobile/encoder-epoch-99-avg-1.int8.onnx",
        "sherpa-onnx-streaming-zipformer-en-20M-2023-02-17-mobile/decoder-epoch-99-avg-1.onnx",
        "sherpa-onnx-streaming-zipformer-en-20M-2023-02-17-mobile/joiner-epoch-99-avg-1.int8.onnx",
        "sherpa-onnx-streaming-zipformer-en-20M-2023-02-17-mobile/tokens.txt"
    )
    & tar -xjf $ZipformerTar -C $TmpExtract @ModelFiles
    if ($LASTEXITCODE -ne 0) { throw "Failed to extract streaming Zipformer 20M files" }
    foreach ($rel in $ModelFiles) {
        Copy-Item -Force (Join-Path $TmpExtract $rel) (Join-Path $ModelDir (Split-Path $rel -Leaf))
    }

    $Abis = @("arm64-v8a")
    if ($IncludeX86_64) { $Abis += "x86_64" }
    foreach ($abi in $Abis) {
        $SoPaths = @(
            "./jniLibs/$abi/libonnxruntime.so",
            "./jniLibs/$abi/libsherpa-onnx-jni.so",
            "./jniLibs/$abi/libsherpa-onnx-c-api.so",
            "./jniLibs/$abi/libsherpa-onnx-cxx-api.so"
        )
        & tar -xjf $SherpaTar -C $TmpExtract @SoPaths
        if ($LASTEXITCODE -ne 0) { throw "Failed extracting $abi JNI libs" }
        $TargetDir = Join-Path $RootDir "app\src\main\jniLibs\$abi"
        New-Item -ItemType Directory -Force -Path $TargetDir | Out-Null
        foreach ($rel in $SoPaths) {
            Copy-Item -Force (Join-Path $TmpExtract $rel) (Join-Path $TargetDir (Split-Path $rel -Leaf))
        }
    }
} finally {
    if (Test-Path $TmpExtract) { Remove-Item -Recurse -Force $TmpExtract }
}

Write-Host "Verified ZEPHYRUS offline voice assets:"
Get-ChildItem $ModelDir | Select-Object Name, Length
Get-Item $VadFile | Select-Object Name, Length
