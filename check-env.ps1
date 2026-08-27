[CmdletBinding()]
param(
    [string]$InstalledAppPath = ""
)

$ErrorActionPreference = "Stop"

Write-Host "Learn VLC environment check" -ForegroundColor Cyan
Write-Host ""

$java = Get-Command java -ErrorAction SilentlyContinue
$mvn = Get-Command mvn -ErrorAction SilentlyContinue
$jpackage = Get-Command jpackage -ErrorAction SilentlyContinue

if ($InstalledAppPath) {
    $app = (Resolve-Path $InstalledAppPath -ErrorAction Stop).Path
    $launcher = Join-Path $app "LearnVLC.exe"
    if (-not (Test-Path $launcher)) { throw "LearnVLC.exe was not found under $app." }
    Write-Host "Installed app: $launcher" -ForegroundColor Green
} else {
    if (-not $java) { throw "Java was not found on PATH." }
    if (-not $mvn) { throw "Maven was not found on PATH." }
    if (-not $jpackage) { throw "jpackage was not found. Install a full JDK, not only a JRE." }

    Write-Host "Java:     $($java.Source)"
    java -version
    Write-Host "Maven:    $($mvn.Source)"
    mvn -version
    Write-Host "jpackage: $($jpackage.Source)"
    jpackage --version
}

$vlcCandidates = @(
    "C:\Program Files\VideoLAN\VLC\vlc.exe",
    "C:\Program Files\VideoLAN\VLC\libvlc.dll"
)
$vlc = $vlcCandidates | Where-Object { Test-Path $_ } | Select-Object -First 1
if ($InstalledAppPath) {
    $bundledVlc = Join-Path $app "app\vlc\libvlc.dll"
    if (Test-Path $bundledVlc) { $vlc = $bundledVlc }
}
if ($vlc) { Write-Host "VLC:      found ($vlc)" -ForegroundColor Green }
else { Write-Host "VLC:      not found - install 64-bit VLC before playback" -ForegroundColor Yellow }

Write-Host ""
Write-Host "Environment looks usable." -ForegroundColor Green
