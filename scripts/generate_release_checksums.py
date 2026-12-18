#!/usr/bin/env python3
"""Generate SHA-256 checksum file and release-manifest.json for a signed release APK."""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path

from verify_apk_signature import inspect_apk_signature
from verify_release_identity import parse_apk_badging


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def main() -> int:
    parser = argparse.ArgumentParser(description="Generate .sha256 and release-manifest.json for a release APK.")
    parser.add_argument("apk", type=Path, help="Path to signed release APK")
    parser.add_argument("--out-dir", type=Path, help="Output directory (defaults to APK parent)")
    args = parser.parse_args()

    apk = args.apk.resolve()
    out_dir = (args.out_dir or apk.parent).resolve()
    out_dir.mkdir(parents=True, exist_ok=True)

    app_id, version_code, version_name = parse_apk_badging(apk)
    sig = inspect_apk_signature(apk)
    digest = sha256_file(apk)
    size_bytes = apk.stat().st_size

    sha_file = out_dir / f"{apk.name}.sha256"
    sha_file.write_text(f"{digest}  {apk.name}\n", encoding="utf-8")

    manifest = {
        "applicationId": app_id,
        "versionName": version_name,
        "versionCode": version_code,
        "apkFileName": apk.name,
        "apkSizeBytes": size_bytes,
        "sha256": digest,
        "signingCertificateSha256": sig["sha256"],
    }
    manifest_file = out_dir / "release-manifest.json"
    manifest_file.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")

    print(f"Wrote {sha_file}")
    print(f"Wrote {manifest_file}")
    print(f"SHA-256: {digest}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
