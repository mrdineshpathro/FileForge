#!/usr/bin/env bash
# FileForge release pipeline: tests, lint, signed build, verification,
# checksums and signed update manifest generation.
set -euo pipefail

if [ -t 1 ]; then
  cat <<'BANNER'
============================================================
  FileForge Release Pipeline  ·  v1.0.0
  Developer : Dinesh Pathro  (github.com/mrdineshpathro)
  Support   : buymeacoffee.com/mrdineshpathro
============================================================
BANNER
fi

REPO="mrdineshpathro/FileForge"
TAG="${1:?usage: release.sh vX.Y.Z}"
VERSION_NAME="${TAG#v}"
DIST="dist"
KEY_FILE="${UPDATE_SIGNING_KEY_FILE:-$RUNNER_TEMP/update-signing.pem}"

command -v openssl >/dev/null || { echo "openssl is required"; exit 1; }
mkdir -p "$DIST"

# 1. Validate tag ↔ gradle version
GRADLE_VERSION_NAME=$(grep -m1 'versionName' app/build.gradle.kts | sed 's/.*"\(.*\)".*/\1/')
GRADLE_VERSION_CODE=$(grep -m1 'versionCode' app/build.gradle.kts | grep -o '[0-9]\+' | head -1)
if [ "$TAG" != "v$GRADLE_VERSION_NAME" ]; then
  echo "ERROR: tag $TAG != gradle versionName v$GRADLE_VERSION_NAME"
  exit 1
fi
echo "Releasing FileForge $GRADLE_VERSION_NAME (versionCode $GRADLE_VERSION_CODE)"

# 2. Tests + lint
./gradlew --no-daemon testGithubDebugUnitTest lintGithubDebug

# 3. Signed release build (requires ANDROID_KEYSTORE_* environment)
if [ -z "${ANDROID_KEYSTORE_PATH:-}" ]; then
  echo "ERROR: ANDROID_KEYSTORE_PATH is not set (and ANDROID_KEYSTORE_* secrets missing)"
  exit 1
fi
./gradlew --no-daemon assembleGithubRelease

APK=$(ls app/build/outputs/apk/github/release/*-release.apk | head -1)
[ -f "$APK" ] || { echo "ERROR: release APK not found"; exit 1; }

# 4. Verify APK signature
APKSIGNER=$(find "$ANDROID_HOME/build-tools" -name apksigner -type f | sort | tail -1)
"$APKSIGNER" verify --print-certs "$APK" | tee "$DIST/apk-certs.txt"
if grep -qi "CN=Android Debug" "$DIST/apk-certs.txt"; then
  echo "ERROR: APK signed with the debug certificate"
  exit 1
fi

# 5. Package artifacts
mkdir -p "$DIST"
VERSIONED_APK="$DIST/FileForge-${TAG}-universal.apk"
cp "$APK" "$VERSIONED_APK"
cp "$APK" "$DIST/FileForge.apk"          # byte-identical stable URL
(
  cd "$DIST"
  sha256sum FileForge.apk "FileForge-${TAG}-universal.apk" > SHA256SUMS.txt
)

# 6. Generate signed update manifest (section 21)
NOTES_ARGS=()
[ -f dist/RELEASE_NOTES.md ] && NOTES_ARGS+=(--notes-file dist/RELEASE_NOTES.md)
python3 scripts/generate_update_manifest.py \
  --apk "$VERSIONED_APK" \
  --tag "$TAG" \
  --version-name "$GRADLE_VERSION_NAME" \
  --version-code "$GRADLE_VERSION_CODE" \
  --repo "$REPO" \
  --output "$DIST/update.json" \
  "${NOTES_ARGS[@]}"

# 7. Detached signature (ECDSA P-256 / SHA-256)
if [ -n "${UPDATE_SIGNING_PRIVATE_KEY:-}" ]; then
  printf '%s' "$UPDATE_SIGNING_PRIVATE_KEY" > "$KEY_FILE"
  chmod 600 "$KEY_FILE"
elif [ -f release-keys/update-signing-private.pem ]; then
  KEY_FILE="release-keys/update-signing-private.pem"
else
  echo "ERROR: no update signing key (set UPDATE_SIGNING_PRIVATE_KEY or provide release-keys/update-signing-private.pem)"
  exit 1
fi
openssl dgst -sha256 -sign "$KEY_FILE" -out "$DIST/update.json.sig" "$DIST/update.json"
rm -f "$KEY_FILE"

echo "Artifacts ready in $DIST/:"
ls -la "$DIST"
