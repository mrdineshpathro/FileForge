<p align="center">
  <img src="docs/logo.png" alt="FileForge logo" width="128" />
</p>

<h1 align="center">FileForge</h1>
<p align="center"><b>Advanced File Manager — fast, lightweight, privacy-focused.</b></p>

<p align="center">
  <a href="https://github.com/mrdineshpathro/FileForge/actions/workflows/android-ci.yml"><img src="https://github.com/mrdineshpathro/FileForge/actions/workflows/android-ci.yml/badge.svg" alt="Build status" /></a>
  <a href="https://github.com/mrdineshpathro/FileForge/releases/latest"><img src="https://img.shields.io/github/v/release/mrdineshpathro/FileForge?label=release" alt="GitHub release" /></a>
  <a href="https://github.com/mrdineshpathro/FileForge/releases"><img src="https://img.shields.io/badge/Android-8.0%20%2B%20(API%2026)-3DDC84?logo=android" alt="Android compatibility" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-blue" alt="License GPL-3.0" /></a>
</p>

<p align="center">
  <a href="https://github.com/mrdineshpathro/FileForge/releases/latest/download/FileForge.apk"><b>⬇️ Download APK</b></a>
</p>

FileForge is an open-source Android file manager built with Kotlin and Jetpack Compose.
Every local file-management feature works **fully offline**: no account, no ads, no
analytics, no cloud, no tracking.

> **Status:** version 1.0.0 (Phase 1 of the roadmap). The permanent download link above
> activates when the first release is published — see [ROADMAP.md](ROADMAP.md).

## Features (v1.0.0)

- 🗂 **Advanced file explorer** — internal storage, SD cards, USB OTG; create, rename,
  copy, move, delete with real progress, transfer speed, ETA, cancellation and
  conflict resolution (replace / skip / keep both / apply to all)
- 🗑 **Recycle bin** — recoverable deletions with retention (7/15/30/60 days, default 30),
  restore to original or custom location, permanent delete, auto-purge
- 🔍 **Local search** — by name, regex, extension, size, date, hidden files and text
  file contents; search history; nothing ever leaves the device
- ⭐ **Favorites** and **recent files** (Room-backed)
- 🏠 **Dashboard** — storage overview rings per volume, category statistics
  (images/videos/audio/documents/APKs/archives/downloads/large files) from a real
  single-pass scan, quick tools, recent activity
- 🔄 **Automatic update checker** — WorkManager (24 h default), GitHub Releases API with
  ETag caching and rate-limit handling, **signed update manifest verification**
  (ECDSA P-256), download with resume, SHA-256 + package name + version code +
  signing-certificate verification, then Android's normal install prompt
- 🎨 **Themes** — light, dark, AMOLED black, system, Material You dynamic colour,
  six accent colours; edge-to-edge, RTL-ready, large-text friendly
- 🚀 **Splash screen** (AndroidX SplashScreen API) and first-run onboarding
- 📦 **Two build variants** — `github` (self-update + all-files access) and `play`
  (Play-safe permissions, Play-delivered updates)

Planned in later releases: advanced search & tabs, archives, storage analyzer,
duplicate finder, encrypted vault, SFTP/SMB/WebDAV/FTPS, wireless sharing, APK
inspector, root mode, file automation, local AI. See [ROADMAP.md](ROADMAP.md).

## Installation

1. Download **FileForge.apk** from the
   [latest release](https://github.com/mrdineshpathro/FileForge/releases/latest).
2. Open the file and allow installation from your browser/file manager when asked.
3. Grant **All files access** when FileForge asks (required for full file management).
4. Launch FileForge.

Full instructions: [INSTALLATION.md](INSTALLATION.md) (Kali Linux, Windows 11,
Android Studio, GitHub Actions).

## Building from source

```bash
git clone https://github.com/mrdineshpathro/FileForge.git
cd FileForge
./scripts/build_apk.sh github     # debug APK → app/build/outputs/apk/github/debug/
```

Details and expected output for every platform: [BUILD.md](BUILD.md).

## How updates work

1. WorkManager checks `api.github.com/.../releases/latest` every 24 hours (Wi-Fi aware,
   no token, ETag-cached).
2. The release ships a signed `update.json` + `update.json.sig`. The signature is
   verified against a public key embedded in the APK before anything is trusted.
3. The APK download is verified: size, SHA-256, package name, version code, minimum
   SDK and **signing certificate of the currently installed app**.
4. Only then does Android's standard installation dialog appear. Nothing installs
   silently, ever.

See [UPDATING.md](UPDATING.md) and [RELEASE.md](RELEASE.md).

## Privacy

FileForge collects nothing. No analytics, no crash reporters, no ad SDKs, no
tracking, no accounts, no hardcoded credentials. Search queries and file names are
processed strictly on-device. Details: [PRIVACY.md](PRIVACY.md).

## Supported storage

| Provider | Access |
|---|---|
| Internal storage | ✅ full (All files access) |
| SD cards | ✅ |
| USB OTG drives | ✅ |
| Storage Access Framework | 🔜 (Play variant, later phase) |
| Network (SFTP/SMB/WebDAV/FTPS) | 🔜 Phase 6 |
| Cloud (Drive/Dropbox/OneDrive/Nextcloud) | 🔜 Phase 12 |

## Documentation

| Document | Topic |
|---|---|
| [INSTALLATION.md](INSTALLATION.md) | Sideloading & platform guides |
| [BUILD.md](BUILD.md) | Compiling from source |
| [FEATURES.md](FEATURES.md) | Feature reference |
| [CONFIGURATION.md](CONFIGURATION.md) | Settings & build configuration |
| [UPDATING.md](UPDATING.md) | Update system internals |
| [RELEASE.md](RELEASE.md) | Publishing a release |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Code structure & decisions |
| [PERMISSIONS.md](PERMISSIONS.md) | Every permission explained |
| [TROUBLESHOOTING.md](TROUBLESHOOTING.md) | Common problems |
| [CONTRIBUTING.md](CONTRIBUTING.md) | How to contribute |
| [SECURITY.md](SECURITY.md) | Vulnerability reporting |
| [CHANGELOG.md](CHANGELOG.md) | Release history |
| [ROADMAP.md](ROADMAP.md) | Version plans |

## Contributing

Issues and pull requests welcome — read [CONTRIBUTING.md](CONTRIBUTING.md).
Please read [SECURITY.md](SECURITY.md) before reporting security issues.

## Developer

**Dinesh Pathro**
- GitHub: [github.com/mrdineshpathro](https://github.com/mrdineshpathro)
- Instagram: [mr_dineshpatro](https://www.instagram.com/mr_dineshpatro)
- Support: [buymeacoffee.com/mrdineshpathro](https://buymeacoffee.com/mrdineshpathro)

## License

FileForge is free software under the [GNU General Public License v3.0](LICENSE).
