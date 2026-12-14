#!/usr/bin/env python3
"""Check all runtime art before it enters the Android package."""
from pathlib import Path
import hashlib
import json
import re
import struct

ROOT = Path(__file__).resolve().parents[1] / "app/src/main/assets/art"


def webp_size(data):
    assert data[:4] == b"RIFF" and data[8:12] == b"WEBP", "Expected WebP"
    mode = data[12:16]
    if mode == b"VP8X":
        return tuple(1 + int.from_bytes(data[i:i + 3], "little") for i in (24, 27))
    if mode == b"VP8L":
        assert data[20] == 0x2F
        dimensions = int.from_bytes(data[21:25], "little")
        return (dimensions & 0x3FFF) + 1, (dimensions >> 14 & 0x3FFF) + 1
    assert mode == b"VP8 " and data[23:26] == b"\x9d\x01\x2a"
    return tuple(value & 0x3FFF for value in struct.unpack_from("<HH", data, 26))


VALID_VARIANTS = {"hero", "cutout", "thumbnail", "tactical", "emblem"}
VALID_TYPES = {"scene", "ship", "planet", "portrait", "organization", "unit", "facility", "rank"}


def main():
    manifest = json.loads((ROOT / "manifest.json").read_text())
    assert manifest["schema"] == 1
    keys = set()
    hashes = set()
    paths = set()
    reviewed = 0
    pending = 0
    for entry in manifest["entries"]:
        asset_id, variant = key = (entry["id"], entry["variant"])
        assert re.fullmatch(r"[a-z]+\.[a-z0-9.-]+", asset_id), key
        assert entry["type"] in VALID_TYPES, key
        assert variant in VALID_VARIANTS, key
        assert key not in keys and entry["source"] and entry["license"], key
        keys.add(key)
        status = entry["status"]
        if status == "pending":
            assert not {"path", "sha256", "width", "height", "bytes"} & entry.keys(), key
            pending += 1
            continue
        assert status in {"reviewed", "development"}, key
        assert status != "development" or entry["type"] != "ship", key
        path = (ROOT / entry["path"]).resolve()
        assert path.is_relative_to(ROOT) and path.suffix == ".webp", key
        data = path.read_bytes()
        digest = hashlib.sha256(data).hexdigest()
        assert digest == entry["sha256"] and digest not in hashes, key
        assert 0 < len(data) == entry["bytes"] <= 2 * 1024 * 1024, key
        assert webp_size(data) == (entry["width"], entry["height"]), key
        hashes.add(digest)
        paths.add(path)
        if status == "reviewed":
            reviewed += 1
    assert paths == set(ROOT.rglob("*.webp")), "Unregistered runtime art"
    print(f"{len(keys)} manifest entries ({reviewed} reviewed, {pending} pending), {len(paths)} verified WebP file(s)")


if __name__ == "__main__":
    main()
