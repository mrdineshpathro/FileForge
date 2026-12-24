# Installing FileForge

## From a release (recommended)

1. On your phone, open the latest release:
   **https://github.com/mrdineshpathro/FileForge/releases/latest**
2. Tap **FileForge.apk** (byte-identical to the signed universal APK).
3. Android will ask for permission to install from your browser/file manager —
   allow it once.
4. Confirm the installation dialog.
5. On first launch, grant **All files access** when prompted (Settings → Apps →
   Special access → All files access → FileForge, if you skipped the prompt).
6. (Optional) allow notifications to receive update alerts.

Verify the download if you like:

```bash
# Compare against SHA256SUMS.txt from the same release
sha256sum -c SHA256SUMS.txt
```

The in-app updater performs the same SHA-256 check plus manifest-signature,
package-name, version-code and signing-certificate verification before every
update install.

## From source

### Kali Linux / any Linux

```bash
sudo apt install openjdk-17-jdk unzip
# Android SDK: either install Android Studio, or command-line tools:
mkdir -p ~/android-sdk/cmdline-tools && cd ~/android-sdk/cmdline-tools
# download commandlinetools-linux from developer.android.com, then:
sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"
cd FileForge
./scripts/build_apk.sh github
```

Output: `app/build/outputs/apk/github/debug/FileForge-github-debug.apk`

### Windows 11

1. Install JDK 17 (Temurin) and Android Studio (SDK 35 + build-tools 35).
2. In Android Studio: *Open* the `FileForge` folder, let Gradle sync finish.
3. Select the `github` build variant, click **Run** — or build an APK via
   *Build → Build Bundle(s) / APK(s) → Build APK(s)*.

Command line (PowerShell, after setting `ANDROID_HOME`):

```powershell
.\gradlew.bat assembleGithubDebug
```

### Android Studio

Open the project root, wait for sync, pick the `githubDebug` run configuration,
press Run. See [BUILD.md](BUILD.md) for details.

### GitHub Actions (no local toolchain)

Push the repository to GitHub with the workflows in `.github/workflows/`:

1. **Android CI** runs automatically on every push/PR and uploads
   `FileForge-debug-apks` artifacts (download from the workflow run page).
2. To produce a signed release, configure the secrets listed in
   [RELEASE.md](RELEASE.md) and push a tag `vX.Y.Z`.

## Play build

The `play` flavor compiles to a Play-safe variant (no All-files access, no
self-update). Google Play distribution requires a Play Console account and store
listing assets — publishing is intentionally **not** automated and requires the
repository owner's authorization.

## Uninstalling

Uninstalling FileForge removes its database (favorites, recents, trash index,
settings). Recycle-bin files live in the hidden `.FileForgeTrash` folder on your
storage and **survive uninstall** — delete that folder manually if you want it
gone. See PRIVACY.md.
