# Security Policy

## Reporting a vulnerability

Please **do not** open a public issue for security vulnerabilities. Instead:

1. Use GitHub's private vulnerability reporting for this repository
   (Security → Report a vulnerability), or
2. Contact the developer directly: [github.com/mrdineshpathro](https://github.com/mrdineshpathro)

Include: affected version/build variant, reproduction steps, impact, and any
suggested fix. You will receive an acknowledgement within 72 hours and a status
update within 7 days.

## Supported versions

| Version | Supported |
|---|---|
| 1.0.x | ✅ |
| < 1.0 | ❌ (pre-release) |

## Security design notes

- **Update integrity:** release metadata (`update.json`) is signed with an
  ECDSA P-256 key; the public key is embedded in the app. The APK itself is
  additionally verified by SHA-256, package name, version code, minimum SDK and
  by matching the **installed application's signing certificate** before the
  install prompt. Untrusted download hosts are rejected (HTTPS + GitHub
  allowlist). Corrupted/invalid downloads are deleted.
- **No silent installs:** FileForge always goes through Android's PackageInstaller
  confirmation UI. No `REQUEST_INSTALL_PACKAGES` abuse, no signature bypasses.
- **No custom cryptography:** standard JCA primitives only (AES-GCM for the future
  vault, ECDSA P-256 for update manifests, SHA-256 for integrity).
- **Credentials:** the update-signing private key and release keystore exist only
  as GitHub Actions secrets (or locally in git-ignored `release-keys/`). CI fails
  if secrets are missing; logs never echo them. Fork/PR workflows have no access
  to secrets (`permissions` are minimal, workflows are tag/push-gated).
- **No plaintext secrets** in the database, preferences or logs.
- **File operations** never delete a source before the destination copy is
  verified; interrupted operations are detected at startup and partial
  destinations removed.

## Dependency policy

- Only actively maintained libraries with Apache-2.0/MIT-compatible licenses.
- The `Security` workflow runs dependency review (high+ severity fails) and
  CodeQL on every push/PR plus a weekly schedule.
