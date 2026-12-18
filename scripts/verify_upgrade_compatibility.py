#!/usr/bin/env python3
"""Verify in-place APK upgrade compatibility (static + optional live Android emulator via adb)."""
from __future__ import annotations

import argparse
import json
import subprocess
import sys
import time
from pathlib import Path

from verify_apk_signature import inspect_apk_signature
from verify_release_identity import find_tool, parse_apk_badging

EXPECTED_APP_ID = "com.goldenunicorn24.republicascendancy"


def run_adb(adb: str, *args: str, check: bool = True) -> subprocess.CompletedProcess[str]:
    return subprocess.run([adb, *args], capture_output=True, text=True, check=check)


def main() -> int:
    parser = argparse.ArgumentParser(description="Verify APK upgrade compatibility between old and new release APKs.")
    parser.add_argument("--old-apk", type=Path, required=True, help="Previous release APK")
    parser.add_argument("--new-apk", type=Path, required=True, help="New release APK")
    parser.add_argument("--adb", action="store_true", help="Run live in-place upgrade test on connected emulator/device")
    parser.add_argument("--evidence-dir", type=Path, default=Path("build/release-upgrade-qa"), help="Directory for logs/screenshots")
    args = parser.parse_args()

    old_id, old_code, old_name = parse_apk_badging(args.old_apk)
    new_id, new_code, new_name = parse_apk_badging(args.new_apk)
    old_sig = inspect_apk_signature(args.old_apk)
    new_sig = inspect_apk_signature(args.new_apk)

    errors: list[str] = []
    if old_id != EXPECTED_APP_ID or new_id != EXPECTED_APP_ID:
        errors.append(f"applicationId mismatch: old={old_id}, new={new_id}, expected={EXPECTED_APP_ID}")
    if old_id != new_id:
        errors.append(f"applicationId changed: {old_id} -> {new_id}")
    if old_sig["sha256"] != new_sig["sha256"]:
        errors.append(f"Signing certificate changed: {old_sig['sha256']} -> {new_sig['sha256']}")
    if new_code <= old_code:
        errors.append(f"versionCode did not strictly increase: old={old_code} -> new={new_code}")

    report = {
        "old": {"apk": args.old_apk.name, "applicationId": old_id, "versionCode": old_code, "versionName": old_name, "certSha256": old_sig["sha256"]},
        "new": {"apk": args.new_apk.name, "applicationId": new_id, "versionCode": new_code, "versionName": new_name, "certSha256": new_sig["sha256"]},
        "staticChecksPassed": len(errors) == 0,
        "errors": errors,
        "emulatorExecuted": False,
    }

    if errors:
        for e in errors:
            print(f"ERROR: {e}", file=sys.stderr)
        return 1

    print(f"STATIC UPGRADE CHECK OK: {old_id} v{old_name} (b{old_code}) -> v{new_name} (b{new_code}), matching cert {new_sig['sha256'][:16]}...")

    if args.adb:
        adb = find_tool("adb")
        args.evidence_dir.mkdir(parents=True, exist_ok=True)
        logs: list[str] = []

        def log_step(title: str, proc: subprocess.CompletedProcess[str]) -> None:
            logs.append(f"=== {title} (rc={proc.returncode}) ===\n{proc.stdout}{proc.stderr}")

        # 1. Clean install of old APK
        run_adb(adb, "uninstall", EXPECTED_APP_ID, check=False)
        p_old = run_adb(adb, "install", str(args.old_apk))
        log_step("Install OLD APK", p_old)

        # 2. Launch old APK to initialize DB & create baseline state
        p_launch_old = run_adb(adb, "shell", "am", "start", "-W", "-n", f"{EXPECTED_APP_ID}/ascendancy.app.MainActivity")
        log_step("Launch OLD APK", p_launch_old)
        time.sleep(5)
        with (args.evidence_dir / "01-before-upgrade.png").open("wb") as f:
            subprocess.run([adb, "exec-out", "screencap", "-p"], stdout=f, check=True)

        # 3. Install NEW APK as in-place update WITHOUT uninstall
        p_new = run_adb(adb, "install", "-r", str(args.new_apk))
        log_step("In-place upgrade install NEW APK (-r)", p_new)

        # 4. Verify installed package versionCode matches new APK
        p_dump = run_adb(adb, "shell", "dumpsys", "package", EXPECTED_APP_ID)
        log_step("dumpsys package after upgrade", p_dump)
        if f"versionCode={new_code}" not in p_dump.stdout:
            raise RuntimeError(f"Expected versionCode={new_code} in dumpsys package output")

        # 5. Launch upgraded app and confirm no crash
        run_adb(adb, "logcat", "-c", check=False)
        p_launch_new = run_adb(adb, "shell", "am", "start", "-W", "-n", f"{EXPECTED_APP_ID}/ascendancy.app.MainActivity")
        log_step("Launch NEW APK after upgrade", p_launch_new)
        time.sleep(6)
        with (args.evidence_dir / "02-after-upgrade.png").open("wb") as f:
            subprocess.run([adb, "exec-out", "screencap", "-p"], stdout=f, check=True)

        p_pid = run_adb(adb, "shell", "pidof", EXPECTED_APP_ID, check=False)
        log_step("pidof after upgrade", p_pid)
        if p_pid.returncode != 0 or not p_pid.stdout.strip():
            raise RuntimeError("App process is not running after upgrade launch (possible crash).")

        (args.evidence_dir / "upgrade-adb.log").write_text("\n".join(logs), encoding="utf-8")
        report["emulatorExecuted"] = True
        print(f"EMULATOR IN-PLACE UPGRADE OK! Evidence written to {args.evidence_dir}")

    args.evidence_dir.mkdir(parents=True, exist_ok=True)
    (args.evidence_dir / "upgrade-report.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
