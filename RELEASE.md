# Release Process

Maintainer-only. Publishing requires repository authorization — never publish
from forks or CI runs on untrusted code.

## 1. One-time secrets (GitHub → Settings → Secrets → Actions)

| Secret | Contents |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | `base64 -w0 release-keys/release.jks` |
| `ANDROID_KEYSTORE_PASSWORD` | keystore password |
| `ANDROID_KEY_ALIAS` | key alias |
| `ANDROID_KEY_PASSWORD` | key password |
| `UPDATE_SIGNING_PRIVATE_KEY` | full PEM of the update-signing private key |

Generate the update keypair with OpenSSL (or `scripts/generate_update_key.py`):

```bash
mkdir -p release-keys && chmod 700 release-keys
openssl genpkey -algorithm EC -pkeyopt ec_paramgen_curve:P-256 \
  -out release-keys/update-signing-private.pem
chmod 600 release-keys/update-signing-private.pem
```

> `release-keys/` is git-ignored. The matching **public** key must be embedded
> in `core/updater/UpdateVerifier.kt` (`TRUSTED_PUBLIC_KEY_BASE64`).

Create the Android keystore locally (kept offline, never in git):

```bash
keytool -genkeypair -v -keystore release-keys/release.jks \
  -alias fileforge -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 release-keys/release.jks   # → ANDROID_KEYSTORE_BASE64
```

## 2. Prepare the release

1. Update `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Update `CHANGELOG.md` (and optionally `dist/RELEASE_NOTES.md` for the body).
3. Ensure CI is green on `main` (`testGithubDebugUnitTest`, `lintGithubDebug`).
4. Commit and merge.

## 3. Tag & push

```bash
git tag -a v1.0.0 -m "FileForge 1.0.0"
git push origin v1.0.0
```

The `Release` workflow then:

1. Fails fast if any signing secret is missing (unsigned production builds are
   never published).
2. Verifies the tag equals `v<versionName>` from Gradle.
3. Runs tests and lint.
4. Builds `assembleGithubRelease` with the decoded keystore.
5. Verifies the APK signature with `apksigner` and rejects debug-signed output.
6. Produces **byte-identical** `FileForge.apk` and `FileForge-vX.Y.Z-universal.apk`.
7. Generates `SHA256SUMS.txt` from the real artifacts.
8. Generates `update.json` from the real APK (size + SHA-256 computed) via
   `scripts/generate_update_manifest.py`.
9. Signs it → `update.json.sig` (ECDSA P-256, `openssl dgst -sha256 -sign`).
10. Creates the GitHub Release with all five assets and notes.
11. Verifies: every asset exists, `FileForge.apk` is byte-identical
    (`cmp`), and the permanent URL
    `https://github.com/mrdineshpathro/FileForge/releases/latest/download/FileForge.apk`
    returns HTTP 200.

## 4. After the release

- Spot-check the URL above in a browser.
- On a test device: Settings → Software update → **Check for updates** —
  the new version must appear, download, verify and open Android's install dialog.
- Never reuse or rewrite a published tag; ship a new patch release instead.

## Local dry-run

```bash
export ANDROID_KEYSTORE_PATH=... ANDROID_KEYSTORE_PASSWORD=... \
       ANDROID_KEY_ALIAS=... ANDROID_KEY_PASSWORD=...
./scripts/release.sh v1.0.0     # everything except gh release create/upload
```

## Rules

- No secrets in git, logs or workflow output (base64 decoding uses `$RUNNER_TEMP`,
  scripts `rm` key material after use).
- No unsigned production builds; no placeholder hashes or URLs.
- Third-party actions are pinned to full commit SHAs (see workflows).
- Tag pushes by unauthorized users cannot access secrets (workflows only run
  with the repository's own token; fork PRs never receive secrets).
