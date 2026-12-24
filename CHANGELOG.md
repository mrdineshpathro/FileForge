# Changelog

All notable changes to FileForge are documented here.
Format follows [Keep a Changelog](https://keepachangelog.com/); versions are semantic.

## [1.1.0] — Phase 2 (in development)

### Added
- Play flavor storage access: `READ_MEDIA_IMAGES`/`READ_MEDIA_VIDEO`/
  `READ_MEDIA_AUDIO` (Android 13+) with `READ_EXTERNAL_STORAGE` fallback,
  runtime-requested from the dashboard banner; the GitHub flavor keeps
  All-files access.

- Advanced search: filter panel with file-type chips, size range, modified-date
  presets and extension matching; saved searches (name, query and filters,
  persisted in Room) with apply/delete; per-folder search exclusions stored in
  preferences and honoured by the search engine.

- Built-in file viewers: image viewer with pinch-zoom and double-tap zoom,
  text editor with syntax highlighting, undo-free save with binary/too-large
  guards, video and audio player (Media3/ExoPlayer) and a paged PDF viewer
  (Android PdfRenderer). Files with no built-in viewer still open in the
  system app; "Open with" always forces the system app.

- Multiple explorer tabs: open, switch and close tabs from the tab strip or the
  overflow menu; each tab keeps its own folder, back and forward history.

- Batch rename for multi-selection: prefix, suffix, find & replace (literal or
  regular expression) and sequential numbering, with live preview, duplicate /
  collision validation and per-file failure reporting.

## [1.0.0] — Phase 1

### Added
- Android project (Kotlin, Jetpack Compose, Material 3, Hilt, Room, DataStore,
  WorkManager, OkHttp, kotlinx.serialization), Gradle Kotlin DSL with version catalog
- Adaptive launcher icon (folder + forge spark), AndroidX splash screen,
  first-run onboarding (features, storage, privacy, permissions, updates, themes)
- Home dashboard: per-volume storage rings, category statistics from a real
  single-pass storage scan (cached in Room), quick tools, recent activity,
  refresh + update-available dialog
- Advanced file explorer: browse internal/SD/OTG volumes, multi-select, select all,
  invert, breadcrumbs, back/forward history, list & grid views with adjustable
  thumbnail size, sorting (name/size/extension/modified, asc/desc, folders first),
  hidden files toggle, per-item menu (properties, rename, share, favorite, copy path,
  delete), new file/folder, open-with via FileProvider, share sheet
- Safe file operations with progress, speed, ETA, cancellation and conflict
  resolution (replace / skip / keep both, apply to all); cross-storage moves verify
  the copy before deleting the original; persistent operation journal with
  interrupted-operation recovery on launch
- Recycle bin: per-volume hidden trash folder, restore to original or custom path,
  permanent delete, empty bin, retention setting (default 30 days), auto-purge
- Local search: name, regex, extension, category, size/date ranges, hidden files,
  text-content matching, search history, cancellation, result cap
- Favorites and recent files (Room)
- Settings: theme mode, accent colour, grid size, animations, default view/sort,
  hidden files, confirm-before-delete, conflict policy, trash retention, screenshot
  protection, full update settings, About
- Automatic update system: WorkManager periodic checks, GitHub Releases API with
  ETag + rate-limit handling, ECDSA P-256 signed `update.json` verification,
  resumable download with SHA-256/size/package/version/signing-certificate checks,
  PackageInstaller flow with unknown-sources settings hand-off, release-channel
  (stable/beta) and interval settings, in-app update screen
- `github` and `play` product flavors with separate permissions
- GitHub Actions: Android CI (tests, lint, two debug APKs), release pipeline
  (tag validation, signed build, signature verification, checksums, signed update
  manifest, GitHub Release with verified assets), Security workflow (dependency
  review + CodeQL), all third-party actions pinned to commit SHAs
- Unit tests: update manifest signature verification (valid/tampered/wrong key),
  manifest validation, GitHub client HTTP behaviour (200/403/404/500/304, ETag,
  beta channel, trusted URL allowlist), name validation, search filters, sort
  ordering, SHA-256 vectors, size/date formatting, trash/file-tree utilities
- Full documentation set, GPL-3.0 license, issue templates

### Known limitations
- R8 minification disabled until device QA passes (see ARCHITECTURE.md)
- No SAF-based browsing yet: the Play variant cannot browse shared storage until
  Phase 2 SAF support lands; the GitHub variant uses All files access
- Archive management, analyzer, duplicates, vault, networking, wireless sharing,
  APK inspector, root, automation, AI and cloud are future phases (ROADMAP.md)
- Screenshots pending device capture

[1.0.0]: https://github.com/mrdineshpathro/FileForge/releases/tag/v1.0.0
