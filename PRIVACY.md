# FileForge Privacy Policy

**Last updated:** 2026-12-24 · **Version:** 1.0.0

FileForge is built privacy-first. The short version: **we collect nothing, because
there is no one to collect it for.**

## Data collection

FileForge does **not** collect, transmit, sell or share any data. Specifically:

- No analytics, telemetry or crash-reporting services
- No advertising SDKs or trackers
- No accounts, registrations or user identifiers
- No cloud services for core functionality
- No hardcoded API credentials or third-party keys

## Data that never leaves your device

- File names, file contents, folder structures
- Search queries and search history
- Favorites, recents, recycle-bin metadata
- Settings and preferences (stored in app-private DataStore)
- The Room database (app-private storage)

## Network activity (opt-out capable)

FileForge contacts exactly one host, only for the update feature:

| Host | Purpose | Default |
|---|---|---|
| `api.github.com` | Check for new FileForge releases (public metadata) | every 24 h, disable in Settings → Software update |
| `github.com` / `objects.githubusercontent.com` | Download a release APK you explicitly chose to install | only after you tap "Download" |

Requests carry no identifiers beyond a standard `User-Agent` and (for caching) an
HTTP ETag. No GitHub token is embedded in the app.

## Storage access

- **GitHub build:** uses Android's *All files access* (`MANAGE_EXTERNAL_STORAGE`)
  because a file manager must manage files. This permission is requested through
  Android's system screen and can be revoked at any time.
- **Play build:** does not request All-files access or install permissions
  (see PERMISSIONS.md).
- Recycle-bin files are moved to a hidden `.FileForgeTrash` folder **on the same
  storage volume**. They survive app uninstallation; the index that maps them back
  to their original locations lives in the app database and does not survive
  uninstall. Empty the bin before uninstalling if you want a clean removal.

## Update verification

Downloaded updates are verified on-device (manifest signature, SHA-256, package
name, version code, signing certificate). Verification happens locally; no
verification data is sent anywhere.

## Children

FileForge is not directed at children under 13 and collects no data from anyone,
including children.

## Changes

Any future change to this policy will be published in this file with an updated
date and referenced in the changelog before it takes effect.

## Contact

Questions: open an issue at
[github.com/mrdineshpathro/FileForge/issues](https://github.com/mrdineshpathro/FileForge/issues)
or contact the developer at [github.com/mrdineshpathro](https://github.com/mrdineshpathro).
