# Architecture

## Overview

Single-module Android application (`:app`) with **package-level layering** that
mirrors the suggested multi-module layout. Rationale: this repository builds on
CI without a local Android SDK, and a single compilation unit eliminates
cross-module wiring failures while keeping the same separation of concerns.
Modules can be split out later without changing package names (see below).

```
ui (Compose)  →  feature (screens + ViewModels)  →  core (domain + data)
```

- **Presentation** — Jetpack Compose + Material 3, MVVM with `StateFlow`,
  Navigation Compose routes in `ui/navigation`.
- **Domain logic** — `core/filesystem` (scanner, operation engine, trash,
  analyzer, volumes), `core/search`, `core/updater`.
- **Data** — Room (`core/database`), DataStore (`core/datastore`), OkHttp for
  the GitHub API (`core/updater`).
- **Dependency injection** — Hilt (`di/`), one module per concern plus
  flavor-specific `InstallerModule` for `github`/`play`.

## Key decisions

### Filesystem abstraction
`StorageVolumes` enumerates internal/SD/OTG volumes (StorageManager on API 30+,
conservative `/storage` scan below). All operations accept `java.io.File` paths;
document-URI-only providers are deliberately not assumed convertible — a future
SAF provider will implement the same operation surface behind capability flags
(operations that a provider cannot do are disabled with an explanation, per spec).

### Operation engine (`OperationRunner`)
- One operation at a time (mutex), coroutine cancellation-aware
- 64 KB streaming buffers — never loads whole files in memory (supports >4 GB)
- Every copied file is **size-verified** before its source is removed on moves
- Conflicts suspend for a user decision (`ConflictRequest` → dialog → resume),
  with apply-to-all propagation
- A Room journal row (`file_operations`) tracks RUNNING/completed state and the
  current destination path; on next launch `recoverInterrupted()` marks stale
  rows INTERRUPTED and deletes only the **unverified partial destination** —
  sources are never touched, so recovery cannot cause data loss

### Recycle bin
Files move (rename) to `<volume>/.FileForgeTrash/ff_<uuid>_<name>` — same volume,
instant, no extra space, survives uninstall. Metadata (original path, dates) lives
in Room; retention purge runs at launch. `.nomedia` keeps media scanners out.

### Update trust chain
`UpdateVerifier` (ECDSA P-256 over `update.json`) + `ApkVerifier`
(package/version/minSdk/**installed signing certificate**) + SHA-256 + host
allowlist. Trust anchor for updates is the *installed app's certificate*, which
is exactly what Android would enforce on reinstall — no pinned-cert drift for
debug vs release builds.

### Threading
Hilt-provided `@IoDispatcher` / `@DefaultDispatcher`; Room and DataStore expose
Flows; no file I/O on the main thread. WorkManager handles periodic update checks
with network constraints and unique-work deduplication.

### Flavors
`github` manifest adds `MANAGE_EXTERNAL_STORAGE` + `REQUEST_INSTALL_PACKAGES` +
`InstallResultReceiver`; `play` omits them and binds `PlayUpdateInstaller`
(no self-update path is even compiled into the Play variant's manifest).

## Package map (future module split)

| Package | Future module |
|---|---|
| `core.common`, `core.datastore`, `core.database`, `core.filesystem`, `core.search`, `core.updater` | `core:*` |
| `feature.*` | `feature:*` |
| `ui.*`, `di`, `MainActivity` | `app` |

## Testing strategy

- **Unit (JVM, in CI):** signature/manifest verification, GitHub client HTTP
  semantics, search filters, sorting, name validation, hashing, formatting,
  file-tree utilities — see `app/src/test/`.
- **Instrumented (planned):** Room migrations (schema exported via kapt to
  `app/schemas/`), Compose UI smoke tests, SAF flows — emulator workflow planned
  (ROADMAP).
- **Release gates:** lint, CodeQL, dependency review, `apksigner verify`,
  byte-identity and URL checks in the release workflow.

## Known limitations (v1.0.0)

1. **R8 minification disabled** (`isMinifyEnabled = false`) — enabled only after
   device QA of a shrunk build; proguard rules are pre-staged.
2. **Play variant cannot browse shared storage yet** — SAF explorer lands in
   Phase 2; the variant currently surfaces the permission explanation screen.
3. **No background transfer service** — operations run while the app is open
   (journal makes them recoverable); a foreground service lands with Phase 2.
4. **Category scan is on-demand** (cached), not a background index — battery-friendly
   by design for 1.0.
5. **Instrumented tests** not yet in CI (no emulator job).
6. Multi-module split deferred (see above) — packages already isolated.
