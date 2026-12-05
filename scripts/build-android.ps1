# Build Android shared libraries (.so) + Kotlin bindings for the Jasmine agent loop.
#
# Prerequisites:
#   - rustup targets: aarch64-linux-android, armv7-linux-androideabi, x86_64-linux-android
#   - cargo-ndk (cargo install cargo-ndk)
#   - Android NDK (r26+), located via -NdkPath, ANDROID_NDK_HOME, or ANDROID_HOME/ndk
#
# Outputs:
#   crates/ffi/dist/jniLibs/<abi>/libjasmine_ffi.so
#   bindings/kotlin/dev/jasmine/agent/jasmine.kt

param(
    [string]$NdkPath = "",
    [string]$Platform = "21",
    [switch]$SkipBindings
)

$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$ffiDir = Join-Path $root "crates/ffi"
$bindingsDir = Join-Path $root "bindings/kotlin"
# workspace 共享 target 目录
$hostTarget = Join-Path $root "target"
$targets = @("aarch64-linux-android", "armv7-linux-androideabi", "x86_64-linux-android")
$abis = @("arm64-v8a", "armeabi-v7a", "x86_64")

function Resolve-NdkPath {
    param([string]$Explicit)

    if ($Explicit) { return $Explicit }
    if ($env:ANDROID_NDK_HOME) { return $env:ANDROID_NDK_HOME }

    foreach ($sdk in @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT)) {
        if (-not $sdk) { continue }
        $ndkRoot = Join-Path $sdk "ndk"
        if (-not (Test-Path $ndkRoot)) { continue }

        $latest = Get-ChildItem $ndkRoot -Directory |
            Sort-Object { [version]($_.Name -replace '[^0-9.]', '') } |
            Select-Object -Last 1
        if ($latest) { return $latest.FullName }
    }

    throw "Android NDK not found. Pass -NdkPath or set ANDROID_NDK_HOME."
}

if (-not (Get-Command cargo-ndk -ErrorAction SilentlyContinue)) {
    throw "cargo-ndk not found. Install it with: cargo install cargo-ndk"
}

$installed = rustup target list --installed
foreach ($target in $targets) {
    if ($installed -notcontains $target) {
        Write-Host "Adding rust target $target"
        rustup target add $target
    }
}

$ndk = Resolve-NdkPath $NdkPath
$env:ANDROID_NDK_HOME = $ndk
Write-Host "NDK: $ndk (API level $Platform)"

Push-Location $ffiDir
try {
    if (-not $SkipBindings) {
        Write-Host "Building host library for binding generation..."
        cargo build
        if ($LASTEXITCODE -ne 0) { throw "host build failed" }

        Write-Host "Generating Kotlin bindings..."
        cargo run -q --features cli --bin uniffi-bindgen -- generate `
            --library (Join-Path $hostTarget "debug/jasmine_ffi.dll") `
            --language kotlin `
            --out-dir $bindingsDir `
            --config uniffi.toml `
            --no-format
        if ($LASTEXITCODE -ne 0) { throw "binding generation failed" }
    }

    $ndkArgs = @()
    foreach ($abi in $abis) { $ndkArgs += @("-t", $abi) }

    Write-Host "Cross-compiling release libraries..."
    cargo ndk @ndkArgs -P $Platform -o dist/jniLibs build --release
    if ($LASTEXITCODE -ne 0) { throw "cargo ndk failed" }
}
finally {
    Pop-Location
}

Write-Host ""
Write-Host "Libraries:"
Get-ChildItem (Join-Path $ffiDir "dist/jniLibs") -Recurse -Filter "*.so" |
    ForEach-Object { Write-Host ("  {0}  ({1:N0} KB)" -f $_.FullName, ($_.Length / 1KB)) }
Write-Host "Kotlin bindings: $bindingsDir"
