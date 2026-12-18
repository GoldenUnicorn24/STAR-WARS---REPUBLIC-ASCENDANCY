#!/usr/bin/env python3
"""Verify APK signature scheme and pinned permanent signing certificate SHA-256."""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CONTRACT_PATH = ROOT / "config" / "release-identity.json"


def find_apksigner() -> str:
    env_home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if env_home:
        bt_dir = Path(env_home) / "build-tools"
        if bt_dir.is_dir():
            for d in sorted(bt_dir.iterdir(), reverse=True):
                cand = d / "apksigner"
                if cand.is_file() and os.access(cand, os.X_OK):
                    return str(cand)
    found = shutil.which("apksigner")
    if found:
        return found
    raise FileNotFoundError("apksigner not found in ANDROID_HOME/build-tools or PATH")


def inspect_apk_signature(apk_path: Path) -> dict[str, object]:
    apksigner = find_apksigner()
    proc = subprocess.run(
        [apksigner, "verify", "--verbose", "--print-certs", str(apk_path)],
        capture_output=True,
        text=True,
    )
    if proc.returncode != 0:
        raise RuntimeError(f"apksigner verification failed for {apk_path}:\n{proc.stdout}\n{proc.stderr}")

    out = proc.stdout
    signer_count = re.search(r"^Number of signers:\s*(\d+)\s*$", out, re.MULTILINE)
    if not signer_count or signer_count.group(1) != "1":
        raise RuntimeError("Expected exactly one APK signer")
    sha_m = re.search(r"Signer #1 certificate SHA-256 digest:\s*([0-9a-fA-F]{64})", out)
    dn_m = re.search(r"Signer #1 certificate DN:\s*(.+)", out)
    v2 = "Verified using v2 scheme (APK Signature Scheme v2): true" in out
    v3 = "Verified using v3 scheme (APK Signature Scheme v3): true" in out
    if not sha_m:
        raise RuntimeError(f"Could not extract Signer #1 SHA-256 digest from apksigner output:\n{out}")

    return {
        "sha256": sha_m.group(1).lower(),
        "dn": dn_m.group(1).strip() if dn_m else "",
        "v2": v2,
        "v3": v3,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="Verify APK signature against permanent release certificate.")
    parser.add_argument("apk", type=Path, help="Path to signed APK")
    parser.add_argument("--expected-sha256", type=str, help="Override expected certificate SHA-256")
    parser.add_argument("--compare-with", type=Path, help="Previous APK whose signing certificate must match")
    parser.add_argument("--allow-debug", action="store_true", help="Skip contract pin check (for debug APKs)")
    args = parser.parse_args()

    info = inspect_apk_signature(args.apk)
    cert_sha = str(info["sha256"])
    print(f"APK: {args.apk.name}")
    print(f"  Signer DN:   {info['dn']}")
    print(f"  Cert SHA256: {cert_sha}")
    print(f"  Schemes:     v2={info['v2']} v3={info['v3']}")

    if not info["v2"]:
        print("ERROR: APK Signature Scheme v2 is required.", file=sys.stderr)
        return 1

    expected = args.expected_sha256
    if not expected and not args.allow_debug:
        contract = json.loads(CONTRACT_PATH.read_text(encoding="utf-8"))
        expected = contract.get("signingCertificateSha256")

    if expected:
        norm = expected.replace(":", "").strip().lower()
        if cert_sha != norm:
            print(f"ERROR: Certificate SHA-256 mismatch! got={cert_sha} expected={norm}", file=sys.stderr)
            return 1

    if args.compare_with:
        prev_info = inspect_apk_signature(args.compare_with)
        if cert_sha != str(prev_info["sha256"]):
            print(
                f"ERROR: Signature changed vs previous APK ({args.compare_with.name}): "
                f"new={cert_sha} != old={prev_info['sha256']}",
                file=sys.stderr,
            )
            return 1
        print(f"  Matches previous APK signature ({args.compare_with.name})")

    print("SIGNATURE OK")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
