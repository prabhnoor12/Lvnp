# VLC runtime requirement

Learn VLC uses `vlcj` to connect to the native VLC/libVLC runtime. The Windows MSI can optionally include a VLC runtime copied from a locally installed VLC directory. Use that mode only after confirming that your organization has the required VideoLAN redistribution rights. Otherwise, deploy the official VLC installer separately with the school’s software-management system.

## Windows setup

1. Install the 64-bit desktop version of VLC from [videolan.org](https://www.videolan.org/vlc/).
2. Install VLC before launching LearnVLC.
3. Keep VLC and LearnVLC on the same architecture: 64-bit VLC with a 64-bit Java runtime.

The application checks for VLC at startup. If it cannot find VLC, it displays a clear status message and leaves the course library available.

## School deployment

Build an MSI with an authorized local VLC runtime:

```powershell
.\package.ps1 -InstallerType msi -VlcHome "C:\Program Files\VideoLAN\VLC"
```

Build a Java/VLC-independent app image for testing:

```powershell
.\package.ps1 -InstallerType app-image
```

For silent IT deployment, install an MSI and an authorized VLC installer through the provided bootstrap script:

```powershell
.\Install-LearnVLC.ps1 -MsiPath .\target\dist\LearnVLC-0.1.0.msi -VlcInstallerPath .\vlc-win64.exe
```

The bootstrap script uses VLC’s silent `/S` switch and Windows Installer’s `/qn /norestart` switches. Test the exact VLC version and installer behavior in your school’s managed environment before broad deployment.

For managed automatic updates, host an HTTPS JSON manifest and schedule `Update-LearnVLC.ps1` through the school’s device-management tool. The updater verifies the MSI SHA-256 hash before installing it silently.
