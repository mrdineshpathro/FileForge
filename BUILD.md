# Building FileForge

## Requirements

| Tool | Version |
|---|---|
| JDK | 17 (Temurin/OpenJDK) |
| Android SDK | platform `android-35`, build-tools `35.0.0` |
| Gradle | 8.9 (via wrapper — no global install needed) |
| Kotlin | 2.0.21 (resolved automatically) |
| Python | 3.x (release manifest generation only) |
| OpenSSL | 1.1+ (release signing only) |

## Quick start

```bash
chmod +x gradlew scripts/*.sh
./scripts/build_apk.sh github     # debug APK
```

## Gradle tasks

| Task | Output |
|---|---|
| `assembleGithubDebug` | `app/build/outputs/apk/github/debug/FileForge-github-debug.apk` |
| `assemblePlayDebug` | `app/build/outputs/apk/play/debug/FileForge-play-debug.apk` |
| `assembleGithubRelease` | `app/build/outputs/apk/github/release/FileForge-github-release.apk` (signed when `ANDROID_KEYSTORE_*` env vars are set, otherwise unsigned) |
| `testGithubDebugUnitTest` | JVM unit tests → `app/build/reports/tests/` |
| `lintGithubDebug` | Android lint → `app/build/reports/lint-results-github-debug.html` |
| `compileGithubDebugKotlin` | Fast compile check used by CodeQL |

Expected successful output of a debug build ends with:

```
BUILD SUCCESSFUL in …
```

and the APK file is listed by:

```bash
ls app/build/outputs/apk/github/debug/*.apk
```

## Per-platform notes

### Kali Linux

```bash
sudo apt update
sudo apt install -y openjdk-17-jdk git unzip
# Install Android SDK 35 (Android Studio or cmdline-tools), export ANDROID_HOME.
git clone https://github.com/mrdineshpathro/FileForge.git && cd FileForge
./gradlew --version          # first run downloads Gradle 8.9
./scripts/build_apk.sh github
```

### Windows 11

- Install JDK 17 and Android Studio; open the project and let it sync.
- Or, from PowerShell with `ANDROID_HOME` set:

```powershell
.\gradlew.bat assembleGithubDebug
```

### Android Studio

1. *File → Open* → select the repository root (the folder containing
   `settings.gradle.kts`).
2. Trust the project; Gradle sync downloads everything.
3. Choose variant **githubDebug** and Run, or *Build → Build APK(s)*.

### GitHub Actions

`.github/workflows/android-ci.yml` runs: wrapper validation → JDK 17 → unit tests
→ lint → both debug APKs → uploads `test-reports`, `room-schemas` and
`FileForge-debug-apks` artifacts. Forks get CI without secrets; release signing
only runs on authorized tag pushes (see RELEASE.md).

## Build variants

| | `github` | `play` |
|---|---|---|
| `MANAGE_EXTERNAL_STORAGE` | ✅ | ❌ |
| `REQUEST_INSTALL_PACKAGES` | ✅ | ❌ |
| Self-update via PackageInstaller | ✅ | ❌ (Google Play updates) |
| `InstallResultReceiver` | ✅ | ❌ |

Flavor-specific code lives in `app/src/github/` and `app/src/play/`.

## Code quality gates

```bash
./gradlew testGithubDebugUnitTest lintGithubDebug   # what CI runs before merging
```

Both must pass before a PR is merged; the Security workflow additionally runs
dependency review and CodeQL.
