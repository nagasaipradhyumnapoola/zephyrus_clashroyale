# Restore pinned local speech models and Android inference libraries. Runtime remains offline.
param([switch]$IncludeX86_64 = $true)
$ErrorActionPreference = 'Stop'
$taskRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$taskManifest = Get-Content -Raw -LiteralPath (Join-Path $PSScriptRoot 'offline_assets.json') | ConvertFrom-Json
$taskCache = Join-Path $env:TEMP 'zephyrus_sherpa_cache'
New-Item -ItemType Directory -Force -Path $taskCache | Out-Null

function Get-AssetSha256([string]$Path) {
    $taskHasher = [System.Security.Cryptography.SHA256]::Create()
    $taskStream = [System.IO.File]::OpenRead($Path)
    try { return ([System.BitConverter]::ToString($taskHasher.ComputeHash($taskStream))).Replace('-', '').ToLowerInvariant() }
    finally { $taskStream.Dispose(); $taskHasher.Dispose() }
}

function Test-Asset([string]$Path, $Entry) {
    if (!(Test-Path -LiteralPath $Path -PathType Leaf)) { return $false }
    if ((Get-Item -LiteralPath $Path).Length -ne $Entry.bytes) { return $false }
    return (Get-AssetSha256 $Path) -eq $Entry.sha256
}

function Fetch-Asset([string]$Path, $Entry) {
    if (Test-Asset $Path $Entry) { Write-Output "Verified cached $(Split-Path $Path -Leaf)"; return }
    New-Item -ItemType Directory -Force -Path (Split-Path $Path -Parent) | Out-Null
    $taskPartial = "$Path.partial"
    & curl.exe -4 --fail --location --silent --show-error --retry 2 --connect-timeout 15 --max-time 900 --output $taskPartial $Entry.url
    if ($LASTEXITCODE -ne 0 -or !(Test-Asset $taskPartial $Entry)) {
        throw "Download failed identity verification: $($Entry.url)"
    }
    Move-Item -LiteralPath $taskPartial -Destination $Path -Force
}

foreach ($taskEntry in (@($taskManifest.speech_files) + @($taskManifest.vad))) {
    Fetch-Asset (Join-Path $taskRoot $taskEntry.path) $taskEntry
}
$taskNative = @($taskManifest.native_libraries)
if (!$IncludeX86_64) { $taskNative = @($taskNative | Where-Object { $_.path -notmatch '/x86_64/' }) }
$taskMissingNative = @($taskNative | Where-Object { !(Test-Asset (Join-Path $taskRoot $_.path) $_) })
if ($taskMissingNative.Count -gt 0) {
    $taskArchive = Join-Path $taskCache 'sherpa-android.tar.bz2'
    Fetch-Asset $taskArchive $taskManifest.native_archive
    $taskExtract = Join-Path $taskCache ("extract_" + [guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $taskExtract | Out-Null
    try {
        $taskArchivePaths = @($taskNative | ForEach-Object { $_.archive_path })
        & tar -xjf $taskArchive -C $taskExtract @taskArchivePaths
        if ($LASTEXITCODE -ne 0) { throw 'Pinned Android archive extraction failed' }
        foreach ($taskEntry in $taskNative) {
            $taskSource = Join-Path $taskExtract $taskEntry.archive_path
            if (!(Test-Asset $taskSource $taskEntry)) { throw "Native library checksum mismatch: $($taskEntry.path)" }
            $taskDestination = Join-Path $taskRoot $taskEntry.path
            New-Item -ItemType Directory -Force -Path (Split-Path $taskDestination -Parent) | Out-Null
            Copy-Item -LiteralPath $taskSource -Destination $taskDestination -Force
        }
    } finally {
        $taskResolvedExtract = [System.IO.Path]::GetFullPath($taskExtract)
        $taskCachePrefix = [System.IO.Path]::GetFullPath($taskCache).TrimEnd('\', '/') + [System.IO.Path]::DirectorySeparatorChar
        if (!$taskResolvedExtract.StartsWith($taskCachePrefix, [System.StringComparison]::OrdinalIgnoreCase) -or
            !(Split-Path $taskResolvedExtract -Leaf).StartsWith('extract_')) {
            throw 'Refusing to remove an extraction directory outside the dependency cache'
        }
        Remove-Item -LiteralPath $taskResolvedExtract -Recurse -Force
    }
}
& (Join-Path $PSScriptRoot 'verify_offline_assets.ps1') -ProjectRoot $taskRoot -Arm64Only:(!$IncludeX86_64)
