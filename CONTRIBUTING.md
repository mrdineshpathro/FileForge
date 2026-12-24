# Contributing to FileForge

Thanks for helping improve FileForge!

## Ground rules

1. **Privacy first** — no analytics, trackers, ads, accounts or new network hosts
   without prior discussion in an issue.
2. **No fake functionality** — every button must work; untested features must be
   labelled as such, never presented as working.
3. **No data loss** — destructive operations require confirmation; copies are
   verified before sources are removed.
4. **GPL-3.0** — contributions are accepted under the GNU GPL v3.0.

## Development setup

```bash
git clone https://github.com/mrdineshpathro/FileForge.git
cd FileForge
# Android Studio (recommended) or JDK 17 + Android SDK 35:
./scripts/build_apk.sh github
./gradlew testGithubDebugUnitTest lintGithubDebug
```

See [BUILD.md](BUILD.md) for platform-specific instructions (Kali Linux,
Windows 11, Android Studio, CI).

## Pull request process

1. Open an issue describing the change (bug reports and feature requests use the
   issue templates).
2. Branch from `main`; keep PRs focused and reasonably small.
3. Requirements for merge:
   - `./gradlew testGithubDebugUnitTest lintGithubDebug` passes
   - New logic has unit tests
   - `README`/`CHANGELOG` updated when user-visible
   - No new permissions without a documented justification in PERMISSIONS.md
   - No secrets, keystores or personal data committed
4. CI (Android CI workflow) must be green.
5. A maintainer reviews; squash-merge is used unless a linear history is preferred.

## Code style

- Kotlin official style; ktlint-friendly formatting
- MVVM + unidirectional data flow; ViewModels expose `StateFlow`
- Suspend functions for I/O; never block the main thread
- Errors surface as `FfException` with user-facing messages via `toUserMessage()`
- Strings in Compose should be localisable (no concatenated sentences where a
  single resource fits)

## Testing

- Unit tests live in `app/src/test` and run on the JVM
- Use `TemporaryFolder` for file operations; never touch real user files
- Instrumented/UI tests: add under `app/src/androidTest` (emulator-based; not yet
  wired into CI — see ROADMAP)

## Reporting bugs / requesting features

Use the issue templates. For security issues see [SECURITY.md](SECURITY.md).

## Questions

Open a discussion issue with the `question` label, or contact the developer:
[github.com/mrdineshpathro](https://github.com/mrdineshpathro).
