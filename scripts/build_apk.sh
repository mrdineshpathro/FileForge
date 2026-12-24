#!/usr/bin/env bash
# FileForge local build helper — produces a debug APK you can sideload.
set -euo pipefail

if [ -t 1 ]; then
  cat <<'BANNER'
============================================================
  FileForge Build Helper  ·  v1.0.0
  Developer : Dinesh Pathro  (github.com/mrdineshpathro)
  Support   : buymeacoffee.com/mrdineshpathro
============================================================
BANNER
fi

FLAVOR="${1:-github}"
case "$FLAVOR" in
  github|play) ;;
  *) echo "usage: $0 [github|play]"; exit 1 ;;
esac

chmod +x gradlew
./gradlew --no-daemon "assemble${FLAVOR^}Debug"

echo
echo "APK output:"
ls -la "app/build/outputs/apk/$FLAVOR/debug/"*.apk
