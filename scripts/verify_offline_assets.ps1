param(
    [string]$ProjectRoot = (Join-Path $PSScriptRoot '..'),
    [switch]$Arm64Only
)
$ErrorActionPreference = 'Stop'
function Get-AssetSha256([string]$Path) {
    $taskHasher = [System.Security.Cryptography.SHA256]::Create()
    $taskStream = [System.IO.File]::OpenRead($Path)
    try { return ([System.BitConverter]::ToString($taskHasher.ComputeHash($taskStream))).Replace('-', '').ToLowerInvariant() }
    finally { $taskStream.Dispose(); $taskHasher.Dispose() }
}
$taskRoot = (Resolve-Path -LiteralPath $ProjectRoot).Path.TrimEnd('\', '/')
$taskPrefix = $taskRoot + [System.IO.Path]::DirectorySeparatorChar
$taskManifest = Get-Content -Raw -LiteralPath (Join-Path $PSScriptRoot 'offline_assets.json') | ConvertFrom-Json
$taskEntries = @($taskManifest.speech_files) + @($taskManifest.vad) + @($taskManifest.native_libraries) + @($taskManifest.support_files)
if ($Arm64Only) { $taskEntries = @($taskEntries | Where-Object { $_.path -notmatch '/x86_64/' }) }
foreach ($taskEntry in $taskEntries) {
    $taskPath = [System.IO.Path]::GetFullPath((Join-Path $taskRoot $taskEntry.path))
    if (!$taskPath.StartsWith($taskPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
        throw "Asset path escaped the project: $($taskEntry.path)"
    }
    if (!(Test-Path -LiteralPath $taskPath -PathType Leaf)) {
        throw "Missing offline dependency: $($taskEntry.path). Run scripts/bootstrap_sherpa_deps.ps1."
    }
    if ((Get-Item -LiteralPath $taskPath).Length -ne $taskEntry.bytes) {
        throw "Offline dependency size mismatch: $($taskEntry.path)"
    }
    $taskHash = Get-AssetSha256 $taskPath
    if ($taskHash -ne $taskEntry.sha256) {
        throw "Offline dependency checksum mismatch: $($taskEntry.path)"
    }
}
Write-Output "Verified $($taskEntries.Count) offline model, vocabulary and native dependencies against pinned SHA256 values."
