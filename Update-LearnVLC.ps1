[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [uri]$ManifestUrl,
    [string]$CurrentVersion = "0.1.0",
    [string]$DownloadDirectory = "$env:TEMP\LearnVLC-updates"
)

$ErrorActionPreference = "Stop"
if ($ManifestUrl.Scheme -ne "https") { throw "Update manifests must use HTTPS." }

$manifest = Invoke-RestMethod -Uri $ManifestUrl -UseBasicParsing
if (-not $manifest.version -or -not $manifest.msiUrl -or -not $manifest.sha256) {
    throw "Update manifest must contain version, msiUrl, and sha256."
}
if ([version]$manifest.version -le [version]$CurrentVersion) {
    Write-Host "Learn VLC is current ($CurrentVersion)."
    exit 0
}

$msiUrl = [uri]$manifest.msiUrl
if ($msiUrl.Scheme -ne "https") { throw "Update MSI URLs must use HTTPS." }
New-Item -ItemType Directory -Path $DownloadDirectory -Force | Out-Null
$msiPath = Join-Path $DownloadDirectory ("LearnVLC-" + $manifest.version + ".msi")
Invoke-WebRequest -Uri $msiUrl -OutFile $msiPath -UseBasicParsing

$actualHash = (Get-FileHash -Path $msiPath -Algorithm SHA256).Hash.ToLowerInvariant()
if ($actualHash -ne $manifest.sha256.ToString().ToLowerInvariant()) {
    Remove-Item -LiteralPath $msiPath -Force
    throw "Downloaded update failed SHA-256 verification."
}

Write-Host "Installing Learn VLC $($manifest.version)..."
$process = Start-Process msiexec.exe -ArgumentList @("/i", $msiPath, "/qn", "/norestart", "ALLUSERS=0") -Wait -PassThru
if ($process.ExitCode -notin @(0, 3010)) { throw "Update failed with exit code $($process.ExitCode)." }
Write-Host "Learn VLC updated to $($manifest.version)." -ForegroundColor Green
