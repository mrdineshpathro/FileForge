# Features

Status: ✅ implemented & unit-tested · 🔜 planned (see ROADMAP.md)

## File management (✅)

| Capability | Details |
|---|---|
| Browsing | Internal storage, SD cards, USB OTG via StorageManager; breadcrumbs; back/forward history; up-navigation |
| Views | List, detailed list, grid with small/medium/large thumbnails |
| Sorting | Name, size, extension, last modified · ascending/descending · folders first |
| Selection | Long-press multi-select, select all, invert, clear |
| Operations | Create file/folder, rename, copy, cut, move, delete to recycle bin, share, open-with, copy path, add to favorites |
| Safety | Progress with bytes/speed/ETA, cancellation, conflict policy (ask/replace/skip/keep-both + apply-to-all), size verification of every copied file, cross-storage moves delete originals **only after verification**, persistent journal + interrupted-operation recovery |
| Hidden files | Toggle (persisted) |

## Recycle bin (✅)

Move-to-bin deletes are recoverable. Per-volume hidden `.FileForgeTrash` folder;
restore to original or custom destination (auto "keep both" on collision);
permanent delete with confirmation; empty bin; retention 7/15/30/60/never days
(default 30) with automatic purge; days-remaining display; uninstall note.

## Search (✅)

On-device recursive search across all volumes: substring or regex, extension,
category (image/video/audio/document/archive/APK), size range, date range,
hidden files, folders-only, text-content matching (files ≤ 2 MB, text formats).
Live result streaming with cancellation, history, cap at 2 000 results with a
"refine your query" notice. **No query ever leaves the device.**

## Dashboard (✅)

- Storage ring per volume (StatFs) with used/total/percentage
- Category cards (images, videos, audio, documents, APKs, archives, downloads,
  large files) from a single-pass scan with progress, cached in Room
- Quick tools: search, recycle bin, favorites, software updates (badge), about
- Recent activity (files opened in FileForge)
- Interrupted-operation notice, permission banner when All-files access is
  missing, pull-refresh via refresh action

## Updates (✅) — see UPDATING.md

Automatic checks (WorkManager, 24 h default, network-constrained), manual check,
signed manifest verification, verified download with progress/cancel/resume,
release notes, skip-version, remind-later, stable/beta channel, full settings
screen, notifications + in-app badge, honest failure states (an error is never
reported as "up to date").

## Themes & accessibility (✅)

Light / Dark / AMOLED / System / Material You dynamic colour + six accent
colours; edge-to-edge; RTL-ready layout (`supportsRtl`); scalable typography;
content descriptions on icon buttons; touch targets ≥ 40 dp; portrait, landscape
and tablet layouts; reduced-motion respected via the Animations setting.

## Onboarding (✅)

Six pages: features, search, privacy/offline, storage-access permission,
optional update checks, theming — with skip and progress indicator. Permission
requests happen only on the relevant page/explorer use.

## Planned phases (🔜)

Advanced search & tabs (2), viewers & text editor (2), archives (3), analyzer &
duplicates (4), encrypted vault (5), network storage (6), wireless sharing (7),
APK inspector (8), root mode (9), automation (10), local AI (11), cloud (12),
tablet/adaptivity polish (13). Details in ROADMAP.md.
