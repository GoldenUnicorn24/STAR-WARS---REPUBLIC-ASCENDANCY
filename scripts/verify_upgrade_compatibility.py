#!/usr/bin/env python3
"""Verify in-place APK upgrade compatibility (static + optional live Android emulator via adb)."""
from __future__ import annotations

import argparse
import json
import re
import subprocess
import sys
from pathlib import Path

from generate_release_checksums import sha256_file
from verify_apk_signature import inspect_apk_signature
from verify_release_identity import CONTRACT_PATH, find_tool, parse_apk_badging

EXPECTED_APP_ID = "com.goldenunicorn24.republicascendancy"


def run_adb(adb: str, serial: str, *args: str, check: bool = True) -> subprocess.CompletedProcess[str]:
    return subprocess.run([adb, "-s", serial, *args], capture_output=True, text=True, check=check)


def main() -> int:
    parser = argparse.ArgumentParser(description="Verify APK upgrade compatibility between old and new release APKs.")
    parser.add_argument("--old-apk", type=Path, required=True, help="Previous release APK")
    parser.add_argument("--new-apk", type=Path, required=True, help="New release APK")
    parser.add_argument("--emulator", help="Serial of an isolated emulator already running the old APK and seeded test saves")
    parser.add_argument("--wrong-signature-apk", type=Path, help="Higher-code QA APK with the same applicationId and a different existing QA signer")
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
    expected_cert = json.loads(CONTRACT_PATH.read_text(encoding="utf-8"))["signingCertificateSha256"]
    if new_sig["sha256"] != expected_cert:
        errors.append("New APK is not signed with the registered release certificate")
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
        "saveRetentionVerified": False,
    }

    if errors:
        for e in errors:
            print(f"ERROR: {e}", file=sys.stderr)
        return 1

    print(f"STATIC UPGRADE CHECK OK: {old_id} v{old_name} (b{old_code}) -> v{new_name} (b{new_code}), matching cert {new_sig['sha256'][:16]}...")

    if args.emulator:
        serial = args.emulator
        if not re.fullmatch(r"emulator-\d+", serial):
            parser.error("--emulator must identify an isolated Android emulator")
        adb = find_tool("adb")
        if run_adb(adb, serial, "shell", "getprop", "ro.kernel.qemu").stdout.strip() != "1":
            parser.error("Selected device is not an emulator")
        args.evidence_dir.mkdir(parents=True, exist_ok=True)
        log = args.evidence_dir / "upgrade-adb.log"

        def step(*command: str) -> subprocess.CompletedProcess[str]:
            result = run_adb(adb, serial, *command, check=False)
            with log.open("a", encoding="utf-8") as file:
                file.write(f"$ adb -s {serial} {' '.join(command)} (rc={result.returncode})\n{result.stdout}{result.stderr}\n")
            return result

        def check_installed(apk: Path, code: int) -> None:
            package = step("shell", "dumpsys", "package", EXPECTED_APP_ID)
            if package.returncode or not re.search(rf"\bversionCode={code}\b", package.stdout):
                raise RuntimeError(f"Expected build {code} already installed on {serial}")
            path = step("shell", "pm", "path", EXPECTED_APP_ID)
            paths = [line.removeprefix("package:") for line in path.stdout.splitlines() if line.startswith("package:")]
            if path.returncode or len(paths) != 1:
                raise RuntimeError("Could not identify the installed standalone APK")
            pulled = args.evidence_dir / ".installed.apk"
            try:
                pulled.unlink(missing_ok=True)
                step("pull", paths[0], str(pulled)).check_returncode()
                if sha256_file(pulled) != sha256_file(apk):
                    raise RuntimeError("Installed APK bytes differ from the verified input APK")
            finally:
                pulled.unlink(missing_ok=True)

        def screenshot(name: str) -> None:
            with (args.evidence_dir / name).open("wb") as image:
                subprocess.run([adb, "-s", serial, "exec-out", "screencap", "-p"], stdout=image, check=True)

        if args.wrong_signature_apk:
            wrong_id, wrong_code, _ = parse_apk_badging(args.wrong_signature_apk)
            wrong_sig = inspect_apk_signature(args.wrong_signature_apk)
            if wrong_id != new_id or wrong_code <= new_code or wrong_sig["sha256"] == expected_cert:
                parser.error("Wrong-signer QA APK must have the same package, a higher code and an independent QA signer")

        check_installed(args.old_apk, old_code)
        screenshot("01-before-upgrade.png")
        step("install", "-r", str(args.new_apk.resolve())).check_returncode()
        check_installed(args.new_apk, new_code)
        for apk, reason in [(args.old_apk, "INSTALL_FAILED_VERSION_DOWNGRADE"),
                            (args.wrong_signature_apk, "INSTALL_FAILED_UPDATE_INCOMPATIBLE")]:
            if apk is None:
                continue
            rejected = step("install", "-r", str(apk.resolve()))
            if not rejected.returncode or reason not in (rejected.stdout + rejected.stderr):
                raise RuntimeError(f"Expected Android to reject {apk.name} with {reason}")
            check_installed(args.new_apk, new_code)
            report[reason] = True
        step("shell", "am", "start", "-W", "-n", f"{EXPECTED_APP_ID}/ascendancy.app.MainActivity").check_returncode()
        screenshot("02-after-upgrade.png")
        report["emulatorExecuted"] = True
        report["emulatorApiLevel"] = step("shell", "getprop", "ro.build.version.sdk").stdout.strip()
        print("Package upgrade verified. Compare the seeded save data and gameplay in the emulator before accepting the build.")

    args.evidence_dir.mkdir(parents=True, exist_ok=True)
    (args.evidence_dir / "upgrade-report.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
