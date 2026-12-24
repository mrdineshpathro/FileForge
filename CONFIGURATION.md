# Configuration

## In-app settings

Settings → (sections below). All values persist in app-private DataStore.

### General
| Setting | Default | Notes |
|---|---|---|
| Show hidden files | off | Files/folders starting with `.` |
| Confirm before deleting | on | Extra confirmation before move-to-bin |
| Default view | list | list / grid |
| Default sort | name | name / size / extension / modified |

### Appearance
| Setting | Default | Notes |
|---|---|---|
| Theme | system | light / dark / AMOLED / system / dynamic (Material You, Android 12+) |
| Accent colour | green | green, blue, purple, orange, teal, red |
| Grid thumbnail size | medium | small / medium / large |
| Animations | on | disables navigation motion when off |

### File operations
| Setting | Default | Notes |
|---|---|---|
| Conflict policy | ask | ask / replace / skip / keep both — default for copy & move |
| Recycle bin retention | 30 days | 7 / 15 / 30 / 60 / never (auto-purge at launch) |

### Privacy & security
| Setting | Default | Notes |
|---|---|---|
| Screenshot protection | off | Applies `FLAG_SECURE` to FileForge windows |

### Software update
| Setting | Default | Notes |
|---|---|---|
| Check automatically | on | WorkManager periodic job |
| Check interval | 24 h | 6 / 12 / 24 / 168 (weekly) |
| Download automatically | off | After a verified check finds an update |
| Wi-Fi only downloads | on | Applies to automatic downloads |
| Notify when available | on | System notification (permission-dependent; in-app badge always) |
| Release channel | stable | stable / beta (pre-releases) |

## Build configuration

| Property | Location | Value |
|---|---|---|
| `applicationId` | `app/build.gradle.kts` | `com.mrdineshpathro.fileforge` |
| `versionName` / `versionCode` | `app/build.gradle.kts` | `1.0.0` / `1` |
| `minSdk` / `targetSdk` / `compileSdk` | `app/build.gradle.kts` | 26 / 35 / 35 |
| Flavors | `app/build.gradle.kts` | `github`, `play` (dimension `distribution`) |
| Dependency versions | `gradle/libs.versions.toml` | single source of truth |
| Room schema export | `app/build.gradle.kts` kapt args | `app/schemas/` (committed after CI produces them) |

## Release configuration (environment / secrets)

| Variable | Purpose |
|---|---|
| `ANDROID_KEYSTORE_PATH` | Path to the release keystore (set automatically by CI) |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | Key alias |
| `ANDROID_KEY_PASSWORD` | Key password |
| `UPDATE_SIGNING_PRIVATE_KEY` | PEM contents of the update-manifest signing key (ECDSA P-256) |

Release signing is only active when the keystore variables exist; debug builds
never need them. The update-manifest public key is embedded in
`core/updater/UpdateVerifier.kt`.

## Repository layout

```
app/src/main/java/com/mrdineshpathro/fileforge/
├── FileForgeApp.kt, MainActivity.kt
├── di/                    # Hilt modules
├── core/
│   ├── common/            # exceptions, enums, dispatcher qualifiers
│   ├── datastore/         # DataStore preferences + repository
│   ├── database/          # Room entities/DAOs/database
│   ├── filesystem/        # scanner, operations, trash, analyzer, volumes
│   ├── search/            # search engine + filters
│   └── updater/           # check, verify, download, install, worker
├── feature/               # dashboard, explorer, search, favorites, trash,
│                          # settings, about, update, onboarding (screen + VM)
└── ui/                    # theme, navigation, shared components
```
