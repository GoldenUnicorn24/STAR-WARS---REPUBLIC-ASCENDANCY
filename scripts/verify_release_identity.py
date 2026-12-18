#!/usr/bin/env python3
"""Verify immutable applicationId, strictly monotonic versionCode, and versionName."""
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
GRADLE_PATH = ROOT / "app" / "build.gradle.kts"


def find_tool(name: str) -> str:
    env_home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    candidates = []
    if env_home:
        bt_dir = Path(env_home) / "build-tools"
        if bt_dir.is_dir():
            for d in sorted(bt_dir.iterdir(), reverse=True):
                candidates.append(d / name)
        candidates.append(Path(env_home) / "platform-tools" / name)
    for c in candidates:
        if c.is_file() and os.access(c, os.X_OK):
            return str(c)
    found = shutil.which(name)
    if found:
        return found
    raise FileNotFoundError(f"Required Android tool '{name}' not found in PATH or ANDROID_HOME")


def parse_gradle_identity(gradle_text: str) -> tuple[str, int, str]:
    app_id_m = re.search(r'applicationId\s*=\s*"([^"]+)"', gradle_text)
    code_m = re.search(r"versionCode\s*=\s*(\d+)", gradle_text)
    name_m = re.search(r'versionName\s*=\s*"([^"]+)"', gradle_text)
    if not (app_id_m and code_m and name_m):
        raise ValueError("Could not parse applicationId, versionCode, and versionName from app/build.gradle.kts")
    return app_id_m.group(1), int(code_m.group(1)), name_m.group(1)


def parse_apk_badging(apk_path: Path) -> tuple[str, int, str]:
    aapt2 = find_tool("aapt2")
    proc = subprocess.run([aapt2, "dump", "badging", str(apk_path)], capture_output=True, text=True, check=True)
    first_line = proc.stdout.splitlines()[0] if proc.stdout else ""
    pkg_m = re.search(r"name='([^']+)'", first_line)
    code_m = re.search(r"versionCode='(\d+)'", first_line)
    name_m = re.search(r"versionName='([^']+)'", first_line)
    if not (pkg_m and code_m and name_m):
        raise ValueError(f"Could not parse package badging from {apk_path}: {first_line}")
    return pkg_m.group(1), int(code_m.group(1)), name_m.group(1)


def main() -> int:
    parser = argparse.ArgumentParser(description="Verify Republic Ascendancy permanent app identity.")
    parser.add_argument("--apk", type=Path, help="Optional APK to verify against gradle & contract")
    parser.add_argument("--previous-version-code", type=int, help="Optional previous published versionCode")
    parser.add_argument("--previous-apk", type=Path, help="Optional previous release APK to check monotonic increase")
    parser.add_argument("--expected-version-name", type=str, help="Optional exact expected versionName (e.g. from release tag)")
    args = parser.parse_args()

    contract = json.loads(CONTRACT_PATH.read_text(encoding="utf-8"))
    expected_app_id = contract["applicationId"]
    min_version_code = int(contract["minVersionCode"])
    version_regex = re.compile(contract["versionNameRegex"])

    app_id, version_code, version_name = parse_gradle_identity(GRADLE_PATH.read_text(encoding="utf-8"))
    errors: list[str] = []

    if app_id != expected_app_id:
        errors.append(f"IMMUTABLE applicationId mismatch: gradle='{app_id}' != contract='{expected_app_id}'")
    if version_code < min_version_code:
        errors.append(f"MONOTONIC versionCode violation: gradle={version_code} < minVersionCode={min_version_code}")
    if not version_regex.match(version_name):
        errors.append(f"INVALID versionName format: '{version_name}' does not match {version_regex.pattern}")
    if args.expected_version_name:
        normalized = args.expected_version_name.lstrip("v")
        if version_name != normalized:
            errors.append(f"RELEASE versionName mismatch: gradle='{version_name}' != expected='{normalized}'")

    prev_code = args.previous_version_code
    if args.previous_apk:
        p_id, p_code, p_name = parse_apk_badging(args.previous_apk)
        if p_id != expected_app_id:
            errors.append(f"Previous APK applicationId mismatch: '{p_id}' != '{expected_app_id}'")
        prev_code = max(prev_code or 0, p_code)
        print(f"Previous APK: package={p_id} versionCode={p_code} versionName={p_name}")

    if prev_code is not None and version_code <= prev_code:
        errors.append(f"STRICT MONOTONIC violation: new versionCode={version_code} <= previous={prev_code}")

    if args.apk:
        a_id, a_code, a_name = parse_apk_badging(args.apk)
        if a_id != expected_app_id:
            errors.append(f"APK applicationId mismatch: '{a_id}' != '{expected_app_id}'")
        if a_code != version_code:
            errors.append(f"APK versionCode mismatch: apk={a_code} != gradle={version_code}")
        if a_name != version_name:
            errors.append(f"APK versionName mismatch: apk='{a_name}' != gradle='{version_name}'")
        print(f"Built APK:    package={a_id} versionCode={a_code} versionName={a_name}")

    if errors:
        for e in errors:
            print(f"ERROR: {e}", file=sys.stderr)
        return 1

    print(f"IDENTITY OK: applicationId={app_id} versionCode={version_code} versionName={version_name}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
