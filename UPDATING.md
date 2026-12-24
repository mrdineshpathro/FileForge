# Updating FileForge

FileForge's update system is fully documented here so every step can be audited.

## Design goals

- Works without accounts, tokens or paid services (public GitHub Releases API only)
- Never trusts unsigned or tampered metadata
- Never installs silently — Android always shows its confirmation
- Never blocks app startup
- Never reports "up to date" when a check failed

## Flow

```
startup / WorkManager (24 h, network required) / manual "Check"
        │
        ▼
GET api.github.com/repos/mrdinedhpathro/FileForge/releases/latest   (stable)
GET api.github.com/repos/mrdinedhpathro/FileForge/releases           (beta)
  · If-None-Match ETag caching  → 304 uses cached metadata
  · 403/429 → surfaced as rate-limited with retry hint (backoff via WorkManager)
  · 404 → "no releases published"
        │
        ▼
release assets: update.json  +  update.json.sig
        │
        ▼
ECDSA P-256 (SHA-256) signature verified against the public key embedded
in the APK  ── invalid → rejected, nothing downloaded
        │
        ▼
manifest validated: schemaVersion, applicationId, minimumSdk, versionCode>0,
versionName, APK asset present
        │
        ▼
versionCode(manifest) > versionCode(installed)  ── else "up to date"
        │ (also: skip-version, remind-later, channel & interval rules)
        ▼
DOWNLOAD (user taps Download, or auto-download when enabled)
  · HTTPS + GitHub host allowlist
  · Range resume for interrupted downloads
  · live progress: bytes, total, speed, cancel
        │
        ▼
VERIFICATION (all must pass, else file is deleted)
  1. size == asset.sizeBytes
  2. SHA-256 == asset.sha256  (checked while streaming and again after)
  3. package name == com.mrdineshpathro.fileforge
  4. versionCode == manifest.versionCode
  5. minSdk of APK ≤ device
  6. signing certificate == certificate of the INSTALLED FileForge
        │
        ▼
PackageInstaller session → Android's standard confirmation dialog
  · "install unknown apps" not granted → Settings screen opened after your tap
  · success/failure reported via broadcast + notification
```

## The signed manifest

Every release ships `update.json`:

```json
{
  "schemaVersion": 1,
  "applicationId": "com.mrdineshpathro.fileforge",
  "versionName": "1.1.0",
  "versionCode": 2,
  "channel": "stable",
  "minimumSdk": 26,
  "releaseDate": "2026-01-01",
  "releaseNotes": ["Improved file explorer"],
  "assets": [{
    "name": "FileForge-v1.1.0-universal.apk",
    "architecture": "universal",
    "downloadUrl": "https://github.com/mrdineshpathro/FileForge/releases/download/v1.1.0/FileForge-v1.1.0-universal.apk",
    "sizeBytes": 12345678,
    "sha256": "…"
  }]
}
```

plus the detached signature `update.json.sig` (raw ECDSA-SHA256 DER; base64 also
accepted). The private key lives only in the GitHub Actions secret
`UPDATE_SIGNING_PRIVATE_KEY` (or git-ignored `release-keys/` locally).

## Version comparison rules

- **versionCode is authoritative** — `1.9.0 (code 3)` never downgrades to a
  higher versionName with a lower code; string comparison of version names is
  not used for decisions.
- Draft releases are never returned by `releases/latest`.
- Pre-releases are excluded from the stable channel; the beta channel picks the
  newest non-draft pre-release.
- Downgrade attempts are rejected by Android itself; FileForge also refuses to
  offer versions ≤ installed code.

## User controls (Settings → Software update)

Auto-check on/off · interval 6/12/24/168 h · auto-download · Wi-Fi-only ·
notifications · stable/beta · Check-now button · Skip this version ·
Remind me tomorrow · Discard download · full status (installed, latest, last
check, errors).

## Error handling

| Condition | Behaviour |
|---|---|
| No network / DNS failure | "Update check failed: …" — app fully usable; WorkManager retries with exponential backoff |
| GitHub API down / 5xx | recorded as ERROR in update history; never "up to date" |
| Rate limited (403/429) | message with retry window; backoff |
| No releases yet | "no published releases" |
| Bad/missing signature | download of metadata rejected |
| Manifest invalid | rejected |
| Checksum/size mismatch | APK deleted automatically; Retry offered |
| Package/cert/version mismatch | APK deleted; rejected |
| Insufficient storage | download fails with message; partial file removed |
| User cancels install | Android's dialog; FileForge stays ready to retry |
| Play build | shows "updates via Google Play" (no self-install code linked) |

## Key rotation

The embedded public key is rotated only via a signed trust update documented in
RELEASE.md: publish the new key in an app update signed with the *current*
certificate chain, then cut over. The signing certificate itself rotates only
through Android's documented migration tooling — never by editing this app.
