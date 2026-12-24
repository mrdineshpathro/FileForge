#!/usr/bin/env python3
"""Generate FileForge's signed-release update manifest (update.json).

All values are derived from the real build artifact — never placeholders.
"""
import argparse
import datetime
import hashlib
import json
import pathlib
import sys

BANNER = """
============================================================
  FileForge Update Manifest Generator  ·  v1.0.0
  Developer : Dinesh Pathro  (github.com/mrdineshpathro)
  Support   : buymeacoffee.com/mrdineshpathro
============================================================
"""


def sha256_file(path: pathlib.Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as fh:
        for chunk in iter(lambda: fh.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def main() -> int:
    if sys.stdout.isatty():
        print(BANNER)

    parser = argparse.ArgumentParser(description="Generate FileForge update.json")
    parser.add_argument("--apk", required=True, type=pathlib.Path)
    parser.add_argument("--tag", required=True, help="release tag, e.g. v1.1.0")
    parser.add_argument("--version-name", required=True)
    parser.add_argument("--version-code", required=True, type=int)
    parser.add_argument("--repo", default="mrdineshpathro/FileForge")
    parser.add_argument("--channel", default="stable", choices=["stable", "beta"])
    parser.add_argument("--output", required=True, type=pathlib.Path)
    parser.add_argument("--notes-file", type=pathlib.Path, default=None)
    args = parser.parse_args()

    if not args.apk.is_file():
        print(f"ERROR: APK not found: {args.apk}", file=sys.stderr)
        return 1
    if not args.tag.startswith("v"):
        print(f"ERROR: tag must start with 'v': {args.tag}", file=sys.stderr)
        return 1

    apk_name = args.apk.name
    download_url = f"https://github.com/{args.repo}/releases/download/{args.tag}/{apk_name}"
    notes = []
    if args.notes_file and args.notes_file.is_file():
        notes = [
            line.strip("-* ").strip()
            for line in args.notes_file.read_text(encoding="utf-8").splitlines()
            if line.strip().startswith(("-", "*"))
        ]
    if not notes:
        notes = [f"FileForge {args.version_name} release"]

    manifest = {
        "schemaVersion": 1,
        "applicationId": "com.mrdineshpathro.fileforge",
        "versionName": args.version_name,
        "versionCode": args.version_code,
        "channel": args.channel,
        "minimumSdk": 26,
        "releaseDate": datetime.date.today().isoformat(),
        "releaseNotes": notes,
        "assets": [
            {
                "name": apk_name,
                "architecture": "universal",
                "downloadUrl": download_url,
                "sizeBytes": args.apk.stat().st_size,
                "sha256": sha256_file(args.apk),
            }
        ],
    }

    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    print(f"Wrote {args.output} (sha256={manifest['assets'][0]['sha256'][:16]}…)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
