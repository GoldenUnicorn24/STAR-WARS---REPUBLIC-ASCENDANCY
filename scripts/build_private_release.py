#!/usr/bin/env python3
"""Build and stage a verified APK in a private local directory."""

import argparse
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

from generate_release_checksums import sha256_file
from verify_apk_signature import inspect_apk_signature
from verify_release_identity import CONTRACT_PATH, GRADLE_PATH, ROOT, find_tool, parse_apk_badging, parse_gradle_identity


def build(output: Path, highest_distributed_code: int) -> None:
    if os.environ.get("GITHUB_ACTIONS") == "true":
        raise ValueError("Build this APK locally in the protected signing environment.")
    variables = ("ANDROID_KEYSTORE_PATH", "ANDROID_KEYSTORE_PASSWORD", "ANDROID_KEY_ALIAS", "ANDROID_KEY_PASSWORD")
    if not all(os.environ.get(name, "").strip() for name in variables):
        raise ValueError("SIGNING BLOCKED: release signing credentials are missing from the protected environment.")
    keystore = Path(os.environ["ANDROID_KEYSTORE_PATH"]).resolve()
    if not keystore.is_file() or keystore.is_relative_to(ROOT):
        raise ValueError("SIGNING BLOCKED: the existing PKCS12 must be available outside the source checkout.")
    if output.is_relative_to(ROOT) or output.exists() or not output.parent.is_dir():
        raise ValueError("Choose a new private output directory outside the checkout with an existing parent.")
    if subprocess.check_output(["git", "status", "--porcelain"], cwd=ROOT, text=True).strip():
        raise ValueError("Build from a clean checkout of the reviewed commit.")
    commit = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip()
    app_id, code, version = parse_gradle_identity(GRADLE_PATH.read_text(encoding="utf-8"))
    if not 0 <= highest_distributed_code < code:
        raise ValueError("The Gradle versionCode must exceed the confirmed highest distributed build code.")

    contract = json.loads(CONTRACT_PATH.read_text(encoding="utf-8"))
    if (app_id != contract["applicationId"] or code < contract["minVersionCode"]
            or not re.fullmatch(contract["versionNameRegex"], version)):
        raise ValueError("Gradle metadata does not satisfy the release identity contract.")
    os.umask(0o077)
    env = dict(os.environ, REQUIRE_RELEASE_SIGNING="true", ANDROID_KEYSTORE_PATH=str(keystore))
    subprocess.run(["./gradlew", "--no-daemon", ":app:assembleRelease"], cwd=ROOT, env=env, check=True)
    apk = ROOT / "app/build/outputs/apk/release/app-release.apk"
    if parse_apk_badging(apk) != (app_id, code, version):
        raise ValueError("Final APK metadata differs from the Gradle values.")
    signature = inspect_apk_signature(apk)
    if not signature["v2"] or signature["sha256"] != contract["signingCertificateSha256"]:
        raise ValueError("Final APK signature differs from the release identity.")
    badging = subprocess.check_output([find_tool("aapt2"), "dump", "badging", str(apk)], text=True)
    if ("application-debuggable" in badging or "application-icon-" not in badging
            or "android.permission.REQUEST_INSTALL_PACKAGES" in badging):
        raise ValueError("Final APK has unexpected debug, icon or installer settings.")
    subprocess.run([sys.executable, "verify_v03_art.py", "--apk", str(apk)], cwd=ROOT, check=True)

    with tempfile.TemporaryDirectory(dir=output.parent) as temp:
        staged = Path(temp) / "verified"
        staged.mkdir(mode=0o700)
        name = f"republic-ascendancy-v{version}-b{code}-{commit[:7]}-signed.apk"
        delivered = staged / name
        shutil.copyfile(apk, delivered)
        digest = sha256_file(delivered)
        (staged / f"{name}.sha256").write_text(f"{digest}  {name}\n", encoding="utf-8")
        report = {
            "applicationId": app_id, "versionName": version, "versionCode": code,
            "highestPreviouslyDistributedVersionCode": highest_distributed_code,
            "commit": commit, "apkFileName": name, "apkSizeBytes": delivered.stat().st_size,
            "sha256": digest, "signingCertificateSha256": signature["sha256"],
            "upgradeAcceptance": "pending",
        }
        (staged / "release-manifest.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        staged.rename(output)
    print(f"Verified APK staged privately at {output / name}. Upgrade acceptance pending.")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--highest-distributed-code", required=True, type=int)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    try:
        build(args.output.resolve(), args.highest_distributed_code)
    except (OSError, ValueError, RuntimeError, subprocess.SubprocessError) as error:
        print(f"Build blocked: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
