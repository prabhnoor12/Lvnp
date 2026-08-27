[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [string]$MsiPath,
    [string]$VlcInstallerPath = "",
    [switch]$SkipVlc
)

$ErrorActionPreference = "Stop"
$msi = (Resolve-Path $MsiPath -ErrorAction Stop).Path

if (-not $SkipVlc) {
    if (-not $VlcInstallerPath) {
        throw "Provide -VlcInstallerPath with an authorized 64-bit VLC installer, or use -SkipVlc."
    }
    $vlcInstaller = (Resolve-Path $VlcInstallerPath -ErrorAction Stop).Path
    Write-Host "Installing VLC silently..."
    $vlcProcess = Start-Process -FilePath $vlcInstaller -ArgumentList "/S" -Wait -PassThru
    if ($vlcProcess.ExitCode -ne 0) { throw "VLC installer failed with exit code $($vlcProcess.ExitCode)." }
}

Write-Host "Installing Learn VLC silently..."
$msiProcess = Start-Process msiexec.exe -ArgumentList @("/i", $msi, "/qn", "/norestart", "ALLUSERS=0") -Wait -PassThru
if ($msiProcess.ExitCode -notin @(0, 3010)) { throw "Learn VLC installer failed with exit code $($msiProcess.ExitCode)." }

Write-Host "Learn VLC installation completed." -ForegroundColor Green
