[CmdletBinding()]
param(
    [ValidateSet("msi", "app-image")]
    [string]$InstallerType = "msi",
    [string]$VlcHome = "",
    [switch]$SkipTests
)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $projectRoot

function Assert-Command([string]$Name, [string]$Help) {
    if (-not (Get-Command $Name -ErrorAction SilentlyContinue)) {
        throw "$Name was not found. $Help"
    }
}

Assert-Command "mvn" "Install Maven and add it to PATH."
Assert-Command "jpackage" "Install a full JDK 21+ and add it to PATH."

if ($InstallerType -eq "msi") {
    if (-not (Get-Command candle.exe -ErrorAction SilentlyContinue) -or
        -not (Get-Command light.exe -ErrorAction SilentlyContinue)) {
        throw "MSI packaging requires WiX Toolset (candle.exe and light.exe). Install WiX, then rerun .\package.ps1. Use -InstallerType app-image only for a folder build."
    }
}

if (-not $SkipTests) {
    Write-Host "Running tests..." -ForegroundColor Cyan
    & mvn -s (Join-Path $projectRoot "maven-settings.xml") test
    if ($LASTEXITCODE -ne 0) { throw "Tests failed; packaging was stopped." }
}

Write-Host "Building Learn VLC..." -ForegroundColor Cyan
# Avoid deleting a valid incremental compiler state on JDK 24 + JavaFX 21.
# CI release jobs should use a fresh workspace instead.
$skipTestArgs = @()
if ($SkipTests) { $skipTestArgs = @("-Dmaven.test.skip=true") }
& mvn -s (Join-Path $projectRoot "maven-settings.xml") package `
    org.apache.maven.plugins:maven-dependency-plugin:3.7.0:copy-dependencies `
    "-DincludeScope=runtime" "-DoutputDirectory=target/app-input" @skipTestArgs
if ($LASTEXITCODE -ne 0) { throw "Maven build failed; packaging was stopped." }

$mainJar = "learn-vlc-0.1.0-SNAPSHOT.jar"
Copy-Item "target/$mainJar" "target/app-input/$mainJar" -Force
New-Item -ItemType Directory -Path "target/app-input/diagnostics" -Force | Out-Null
Copy-Item "check-env.ps1" "target/app-input/diagnostics/check-env.ps1" -Force
Copy-Item "VLC-REQUIREMENTS.md" "target/app-input/diagnostics/VLC-REQUIREMENTS.md" -Force
Copy-Item "Update-LearnVLC.ps1" "target/app-input/diagnostics/Update-LearnVLC.ps1" -Force

if ($VlcHome) {
    $resolvedVlcHome = (Resolve-Path $VlcHome -ErrorAction Stop).Path
    if (-not (Test-Path (Join-Path $resolvedVlcHome "libvlc.dll"))) {
        throw "VlcHome must contain libvlc.dll: $resolvedVlcHome"
    }
    Write-Host "Bundling VLC runtime from $resolvedVlcHome" -ForegroundColor Yellow
    Copy-Item $resolvedVlcHome "target/app-input/vlc" -Recurse -Force
}

$output = "target/dist"
if (Test-Path $output) { Remove-Item $output -Recurse -Force }
New-Item -ItemType Directory -Path $output -Force | Out-Null

$jpackageArgs = @(
    "--type", $InstallerType,
    "--name", "LearnVLC",
    "--input", "target/app-input",
    "--main-jar", $mainJar,
    "--main-class", "com.learnvlc.LearnVlcApp",
    "--dest", $output,
    "--app-version", "0.1.0",
    "--vendor", "Learn VLC",
    "--description", "Offline course player powered by VLC",
    "--java-options", "--enable-native-access=ALL-UNNAMED",
    "--java-options", "--sun-misc-unsafe-memory-access=allow"
)

if ($InstallerType -eq "msi") {
    $jpackageArgs += @(
        "--win-menu",
        "--win-menu-group", "Learn VLC",
        "--win-shortcut",
        "--win-dir-chooser",
        "--win-per-user-install"
    )
}

Write-Host "Creating $InstallerType distribution..." -ForegroundColor Cyan
& jpackage @jpackageArgs
if ($LASTEXITCODE -ne 0) { throw "jpackage failed." }

Write-Host "Created: $output" -ForegroundColor Green
if ($VlcHome) {
    Write-Host "VLC runtime was bundled. Confirm your organization has redistribution rights before shipping it." -ForegroundColor Yellow
} else {
    Write-Host "No VLC runtime was bundled. Use -VlcHome with an authorized VLC distribution or install VLC separately." -ForegroundColor Yellow
}
