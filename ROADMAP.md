# FileForge Roadmap

Each phase preserves existing features, user data and update compatibility.
A phase is only marked complete when its features are implemented **and tested**.

## Phase 1 — v1.0.0 ✅ (this release)

Project setup, icon, splash, onboarding, dashboard, permission handling, file
explorer, safe file operations with progress/conflicts/journal, favorites, recent
files, basic search, recycle bin, settings, about, light/dark/AMOLED/dynamic
themes, automatic update checker with signed-manifest verification, GitHub
Actions, APK build, documentation, unit tests.

## Phase 2 — v1.1.0

Advanced search (filters UI, saved searches, excluded folders, background index),
multiple tabs, dual-panel navigation, batch renaming, built-in file viewers
(image viewer, video/audio player, document viewer, text editor with syntax
highlighting), Storage Access Framework provider for the Play variant.

## Phase 3 — v1.2.0

Archive creation/extraction (ZIP, TAR, GZIP, BZIP2, XZ; 7z/RAR where licensed),
password-protected archives, integrity testing, traversal/zip-symlink protections.

## Phase 4 — v1.3.0

Storage analyzer (pie/bar charts, largest files/folders, empty folders, temp
files, recoverable-space estimates), duplicate finder (size → partial hash →
SHA-256 pipeline, keep-newest/oldest/manual selection, never auto-deletes all
copies), safe cleanup with confirmation.

## Phase 5 — v1.4.0

Encrypted private vault: AES-256-GCM, Android Keystore, biometric/device-credential
lock, streaming encryption, encrypted metadata, screenshot blocking, tested
portable backup/recovery, auto-lock.

## Phase 6 — v1.5.0

Network storage: SFTP (host-key verification, SSH keys), SMB2/3, WebDAV over
HTTPS, FTPS, FTP (explicit insecure warning), secure credential storage, transfer
queue, retry.

## Phase 7 — v1.6.0

Wireless sharing: QR pairing, temporary codes, browser upload/download,
progress, session expiry, inactivity shutdown, persistent notification, explicit
stop-sharing.

## Phase 8 — v1.7.0

APK manager: metadata/permission/certificate inspection, SHA-256, split-APK
awareness, package export, install/uninstall/settings intents (never claims an
APK is "safe").

## Phase 9 — v1.8.0

Optional root mode (off by default, read-only first, explicit grants, mount and
ownership views; no privilege escalation or protected-partition writes), advanced
file properties.

## Phase 10 — v1.9.0

File automation: visual rules (triggers: new file, schedule, charging, Wi-Fi,
storage threshold; actions: copy/move/rename/compress/organise/backup/notify),
wizard, dry-run, logs, loop prevention.

## Phase 11 — v2.0.0

Local AI organisation: natural-language search over deterministic local parsing
first, optional on-device models with size/hardware disclosure, confirmations
before any AI-suggested file change.

## Phase 12 — v2.5.0

Cloud storage (Drive, Dropbox, OneDrive, Nextcloud, WebDAV) via official OAuth
flows; manual + scheduled sync; conflict resolution; offline availability.

## Phase 13 — v3.0.0

Performance hardening (benchmarks with measured numbers), adaptive tablet/foldable
interface, accessibility audit, final security review.

## Continuous

- Keep dependencies maintained and licensed appropriately
- Keep CI green: tests, lint, CodeQL, dependency review
- Device-matrix testing API 26 → latest (emulator workflow planned for CI)
