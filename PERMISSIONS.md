# Permissions

FileForge requests the minimum set required for its features. Every permission is
listed here with its justification and variant.

## `github` build (sideloaded distribution)

| Permission | Why | When requested |
|---|---|---|
| `MANAGE_EXTERNAL_STORAGE` | The core job of a file manager: browse, copy, move, delete across internal storage, SD card and USB OTG. Android requires *All files access* for this outside SAF. | On first explorer use (or onboarding) via Android's system screen; revocable in Settings → Apps → Special access. Without it the dashboard shows an explanation banner and non-storage features keep working. |
| `REQUEST_INSTALL_PACKAGES` | Install verified update APKs through Android's standard PackageInstaller dialog. | Only when you tap **Install now** on an update. |
| `INTERNET` | Update checking/downloading only (`api.github.com`, `github.com`). | Always present; feature can be disabled in Settings → Software update. |
| `ACCESS_NETWORK_STATE` | Detect connectivity for network-constrained update jobs and Wi-Fi-only downloads. | Never needs a prompt (normal permission). |
| `POST_NOTIFICATIONS` | Notify you when an update is available (Android 13+). | Prompted optionally at onboarding; without it an in-app badge is shown instead — updates are never hidden. |

Not requested (v1.0): camera, microphone, contacts, location, call logs,
Bluetooth, background location, `QUERY_ALL_PACKAGES`, exact-alarm, and any
foreground-service types (no background service yet).

## `play` build

| Difference | Reason |
|---|---|
| ❌ `MANAGE_EXTERNAL_STORAGE` | Play policy restricts it to qualifying use cases; the Play build uses granular media permissions plus the Storage Access Framework (Phase 2). |
| ❌ `REQUEST_INSTALL_PACKAGES` | Play-delivered updates use Google Play's own mechanism; self-update code paths are not active. |
| ✅ `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` / `READ_MEDIA_AUDIO` (Android 13+) or `READ_EXTERNAL_STORAGE` (Android 8–12) | Read photos, videos and music so the explorer, search, dashboard categories and the built-in viewers can show them. | Requested together from the dashboard permission banner the first time storage features are used; denial is non-fatal. |
| ✅ `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS` | Same update/notify features. |

## Storage Access Framework (Phase 2, in progress)

Folder grants via `ACTION_OPEN_DOCUMENT_TREE` are the next step for the Play
variant: URI grants are per-folder, user-revocable and scoped exactly like
Android intends. Until that lands, the Play build reads media through the
granular permissions above; non-media files outside granted areas may be listed
but not opened, and write operations remain limited.

## Runtime handling

- All prompts are deferred until the feature needs them (never at cold start
  except the onboarding explanation page, which itself has a Skip).
- Denial is non-fatal: FileForge explains what is unavailable and continues with
  everything that still works (spec §06).
- The Permission management entry point lives in Settings; every permission can be
  revoked in system settings without breaking app startup.

## Verification

`app/src/github/AndroidManifest.xml` and `app/src/play/AndroidManifest.xml` are
the only files that differ between variants — diff them to audit exactly what
each build can request.
