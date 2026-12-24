# Troubleshooting

## Installation

**"App not installed" / blocked install**
- Enable *Install unknown apps* for the app you opened the APK with (browser,
  file manager). Android shows the exact toggle when installation is blocked.
- Ensure the APK wasn't truncated: compare `sha256sum` with `SHA256SUMS.txt`
  from the same release.

**"Incompatible with device"**
- FileForge requires Android 8.0 (API 26) or newer.

## Storage access

**Dashboard shows "All files access not granted" / explorer shows permission error**
- Tap *Open settings* in the banner → Apps → FileForge → Special access →
  All files access → allow. Android 11+ only; without it, only app-private
  directories are readable and the app tells you so (it never pretends otherwise).

**SD card / USB drive missing**
- Reconnect the drive; make sure it's mounted (Android shows a notification).
  Some OTG drives need a powered hub. Pull-to-refresh in the dashboard or use the
  refresh action in the explorer.

**Android/data or Android/obb folders are empty**
- Android itself blocks these folders for other apps, including file managers,
  on Android 11+. FileForge does not bypass this restriction.

## File operations

**Copy/move stuck or failed**
- Check the error message in the operation banner; interrupted operations are
  detected on next launch — partial destination files are removed automatically,
  originals were never touched.
- Cross-storage moves first copy + verify, then delete the source; if space runs
  out the copy fails safely.

**"Storage unavailable" after unplugging**
- The volume was disconnected mid-operation. Reconnect the device and retry;
  the journal entry shows what was in progress.

## Recycle bin

**Restored file has " (1)" suffix** — the original location was occupied; the
restore kept both instead of overwriting (by design).

**Files missing after reinstalling FileForge** — the trash *files* live on your
storage and survive uninstall, but the index lives in the app database which does
not. The folders are named `ff_*` inside `.FileForgeTrash/<volume>/`.

## Updates

**"Update check failed"**
- Verify connectivity to `api.github.com`. GitHub occasionally rate-limits
  unauthenticated requests; the message shows the retry window. FileForge keeps
  working and never claims "up to date" after a failed check.

**"Checksum verification failed — file deleted"**
- The download was corrupted or tampered with; tap Retry. If it repeats, the
  release assets may be broken — check the GitHub release page.

**"APK signing certificate does not match"**
- The downloaded APK was signed by a different key than your installed app
  (e.g., mixing a debug build with a release build). Uninstall the debug build
  and install the release, or vice versa.

**Install button does nothing / settings open instead**
- Android requires you to grant *install unknown apps* to FileForge itself;
  the app opens the exact settings page, then you return and tap Install again.

**Play build shows no self-update**
- Correct behaviour: Play builds update through Google Play (UPDATING.md).

## Build problems

**`SDK location not found`** — install the Android SDK and set `ANDROID_HOME`
(or create `local.properties` with `sdk.dir=…`).

**Gradle download fails** — the wrapper fetches Gradle 8.9 from
`services.gradle.org`; check proxy/firewall. CI runners have open access.

**Wrong Java version** — build needs JDK 17: `java -version`.

**`lint`/`test` task not found** — tasks are flavored: use
`testGithubDebugUnitTest` and `lintGithubDebug`.

## Reporting a bug

Collect: FileForge version (Settings → About), build variant (github/play),
device + Android version, steps, and logcat if possible:

```bash
adb logcat -d | grep -i -E "fileforge|AndroidRuntime" > logcat.txt
```

Never attach personal file contents. Open an issue with the bug template.
