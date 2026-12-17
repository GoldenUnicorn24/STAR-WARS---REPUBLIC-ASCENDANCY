#!/usr/bin/env python3
"""Zero-code-change external art pack importer for STAR WARS - REPUBLIC: ASCENDANCY.

Drops externally rendered/generated assets (e.g., from ChatGPT) straight into
app/src/main/assets/art/ as optimized WebP files, updates manifest.json with exact
dimensions, byte sizes, and SHA-256 checksums, optionally renders a QA contact sheet,
and verifies everything with verify_assets.py.

Filename conventions inside --inbox (PNG / JPG / WEBP):
  portrait.vey.png                  -> id=portrait.vey, variant=thumbnail (512x512)
  portrait.vey-hero.png             -> id=portrait.vey, variant=hero (768x1024)
  portrait.pool.navy.female.01.png  -> id=portrait.pool.navy.female.01, variant=thumbnail (512x512)
  org.navy-emblem.png               -> id=org.navy, variant=emblem (512x512, alpha)
  org.navy-hero.png                 -> id=org.navy, variant=hero (1600x900)
  system.kamino-hero.png            -> id=system.kamino, variant=hero (1600x900)
  system.kamino.png                 -> id=system.kamino, variant=hero (1600x900)
  ship.acclamator-hero.png          -> id=ship.acclamator, variant=hero (1600x900)
  ship.acclamator-cutout.png        -> id=ship.acclamator, variant=cutout (1024x576, alpha)
  ship.acclamator-thumbnail.png     -> id=ship.acclamator, variant=thumbnail (512x288, alpha)
  ship.acclamator-tactical.png      -> id=ship.acclamator, variant=tactical (512x512, alpha)
  unit.at-te-hero.png               -> id=unit.at-te, variant=hero (1600x900)
  unit.clone-p1-thumbnail.png       -> id=unit.clone-p1, variant=thumbnail (512x512)

Examples:
  python3 scripts/import_art_pack.py --inbox ./incoming-art --dry-run
  python3 scripts/import_art_pack.py --inbox ./incoming-art --review --contact-sheet docs/qa/v0.2.1/import-contact-sheet.png
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import re
import subprocess
import sys
from pathlib import Path
from typing import Dict, List, Optional, Tuple

from PIL import Image, ImageDraw, ImageOps

REPO_ROOT = Path(__file__).resolve().parents[1]
ART_ROOT = REPO_ROOT / "app/src/main/assets/art"
MANIFEST_PATH = ART_ROOT / "manifest.json"
IMAGE_EXTENSIONS = {".png", ".jpg", ".jpeg", ".webp"}

PREFIX_TO_TYPE = {
    "scene": "scene",
    "ship": "ship",
    "system": "planet",
    "body": "planet",
    "portrait": "portrait",
    "org": "organization",
    "unit": "unit",
    "facility": "facility",
    "rank": "rank",
}

DEFAULT_VARIANT_BY_TYPE = {
    "scene": "hero",
    "ship": "hero",
    "planet": "hero",
    "portrait": "thumbnail",
    "organization": "emblem",
    "unit": "hero",
    "facility": "hero",
    "rank": "emblem",
}

# Target runtime dimensions (width, height), alpha flag, and minimum acceptable native short side
VARIANT_SPECS: Dict[Tuple[str, str], Tuple[Tuple[int, int], bool, int]] = {
    ("scene", "hero"): ((1600, 900), False, 720),
    ("planet", "hero"): ((1600, 900), False, 720),
    ("planet", "thumbnail"): ((512, 288), False, 256),
    ("ship", "hero"): ((1600, 900), False, 720),
    ("ship", "cutout"): ((1024, 576), True, 480),
    ("ship", "thumbnail"): ((512, 288), True, 256),
    ("ship", "tactical"): ((512, 512), True, 384),
    ("portrait", "thumbnail"): ((512, 512), False, 384),
    ("portrait", "hero"): ((768, 1024), False, 512),
    ("organization", "emblem"): ((512, 512), True, 384),
    ("organization", "thumbnail"): ((512, 512), True, 256),
    ("organization", "hero"): ((1600, 900), False, 720),
    ("unit", "hero"): ((1600, 900), False, 720),
    ("unit", "cutout"): ((1024, 576), True, 480),
    ("unit", "thumbnail"): ((512, 512), False, 384),
    ("unit", "tactical"): ((512, 512), True, 384),
    ("facility", "hero"): ((1600, 900), False, 720),
    ("rank", "emblem"): ((512, 256), True, 192),
}

KNOWN_VARIANTS = ("hero", "cutout", "thumbnail", "tactical", "emblem")
ID_PATTERN = re.compile(r"^[a-z]+\.[a-z0-9.-]+$")


def parse_filename(path: Path) -> Tuple[str, str, str]:
    """Parse '<asset_id>[-<variant>].<ext>' into (asset_id, asset_type, variant)."""
    stem = path.stem.lower().replace("_", "-")
    variant: Optional[str] = None
    for candidate in KNOWN_VARIANTS:
        # 'system.sullust-hero.png' and 'system.sullust.hero.png' mean the same picture.
        suffix = next((s + candidate for s in "-." if stem.endswith(s + candidate)), None)
        if suffix:
            variant = candidate
            stem = stem[: -len(suffix)]
            break
    if not ID_PATTERN.fullmatch(stem):
        raise ValueError(
            f"Unsupported filename '{path.name}'. Expected '<prefix>.<slug>[-<variant>].<ext>', "
            f"e.g. 'portrait.vey.png', 'org.navy-emblem.png', or 'system.kamino-hero.png'."
        )
    prefix = stem.split(".", 1)[0]
    if prefix not in PREFIX_TO_TYPE:
        raise ValueError(f"Unknown asset prefix '{prefix}' in '{path.name}'. Supported: {sorted(PREFIX_TO_TYPE)}")
    asset_type = PREFIX_TO_TYPE[prefix]
    resolved_variant = variant or DEFAULT_VARIANT_BY_TYPE[asset_type]
    return stem, asset_type, resolved_variant


def target_relative_path(asset_id: str, asset_type: str, variant: str) -> str:
    """Compute canonical runtime WebP path inside app/src/main/assets/art/."""
    slug = asset_id.split(".", 1)[1]
    if asset_type == "portrait":
        if slug.startswith("pool."):
            return f"portraits/pool/{slug.removeprefix('pool.')}-{variant}.webp"
        return f"portraits/{slug}-{variant}.webp"
    folder = {
        "scene": "scenes",
        "ship": "ships",
        "planet": "systems",
        "organization": "organizations",
        "unit": "units",
        "facility": "facilities",
        "rank": "ranks",
    }[asset_type]
    return f"{folder}/{slug}-{variant}.webp"


def process_image(
    src_path: Path,
    target_size: Tuple[int, int],
    keep_alpha: bool,
    min_short_side: int,
    allow_upscale: bool,
    fit_mode: bool,
) -> Tuple[bytes, Tuple[int, int], Tuple[int, int]]:
    """Strip EXIF, normalize orientation, resize/crop cleanly, and encode optimized WebP."""
    with Image.open(src_path) as raw:
        oriented = ImageOps.exif_transpose(raw)
        native_size = oriented.size
        short_side = min(native_size)
        if short_side < min_short_side and not allow_upscale:
            raise ValueError(
                f"Native resolution {native_size[0]}x{native_size[1]} for '{src_path.name}' is below "
                f"minimum short side {min_short_side}px. Provide higher-resolution artwork or pass --allow-upscale."
            )
        img = oriented.convert("RGBA" if keep_alpha else "RGB")
        if fit_mode:
            img.thumbnail(target_size, Image.Resampling.LANCZOS)
            canvas = Image.new("RGBA" if keep_alpha else "RGB", target_size, (0, 0, 0, 0) if keep_alpha else (8, 11, 17))
            offset = ((target_size[0] - img.width) // 2, (target_size[1] - img.height) // 2)
            canvas.paste(img, offset, img if keep_alpha else None)
            final = canvas
        else:
            final = ImageOps.fit(img, target_size, method=Image.Resampling.LANCZOS, centering=(0.5, 0.35 if target_size[1] >= target_size[0] else 0.5))

        from io import BytesIO

        for quality in (90, 86, 82, 76):
            buf = BytesIO()
            final.save(buf, format="WEBP", quality=quality, method=6)
            payload = buf.getvalue()
            if len(payload) <= 2 * 1024 * 1024:
                return payload, final.size, native_size
        raise ValueError(f"Encoded WebP for '{src_path.name}' exceeded 2 MB ceiling even at quality 76.")


def render_contact_sheet(items: List[Tuple[str, str, Path, Tuple[int, int], int]], output_path: Path) -> None:
    """Create a dark RepublicOS QA contact sheet for visual review of imported assets."""
    if not items:
        return
    cols = min(4, len(items))
    rows = math.ceil(len(items) / cols)
    tile_w, tile_h = 360, 260
    pad = 18
    sheet = Image.new("RGB", (cols * tile_w + (cols + 1) * pad, rows * tile_h + (rows + 1) * pad + 44), (8, 11, 17))
    draw = ImageDraw.Draw(sheet)
    draw.text((pad, 14), f"REPUBLIC: ASCENDANCY — ART IMPORT QA SHEET ({len(items)} ASSETS)", fill=(242, 245, 250))

    for index, (asset_id, variant, webp_path, dims, size_bytes) in enumerate(items):
        r, c = divmod(index, cols)
        x = pad + c * (tile_w + pad)
        y = 44 + pad + r * (tile_h + pad)
        draw.rounded_rectangle([x, y, x + tile_w, y + tile_h], radius=12, fill=(16, 22, 32), outline=(44, 57, 76))
        with Image.open(webp_path) as thumb:
            preview = thumb.convert("RGBA")
            preview.thumbnail((tile_w - 20, tile_h - 62), Image.Resampling.LANCZOS)
            px = x + (tile_w - preview.width) // 2
            py = y + 10 + (tile_h - 62 - preview.height) // 2
            sheet.paste(preview, (px, py), preview)
        draw.text((x + 12, y + tile_h - 44), f"{asset_id} [{variant}]", fill=(242, 245, 250))
        draw.text((x + 12, y + tile_h - 24), f"{dims[0]}x{dims[1]} · {size_bytes // 1024} KB", fill=(170, 183, 202))

    output_path.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(output_path, format="PNG")


def import_pack(
    inbox: Path,
    manifest_path: Path,
    art_root: Path,
    source_label: str,
    license_label: str,
    mark_reviewed: bool,
    allow_upscale: bool,
    dry_run: bool,
    contact_sheet: Optional[Path],
) -> List[Dict[str, object]]:
    files = sorted(p for p in inbox.rglob("*") if p.is_file() and p.suffix.lower() in IMAGE_EXTENSIONS)
    if not files:
        raise FileNotFoundError(f"No supported image files found in '{inbox}'.")

    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    entries: List[Dict[str, object]] = manifest["entries"]
    index_by_key = {(e["id"], e["variant"]): idx for idx, e in enumerate(entries)}
    imported_records: List[Dict[str, object]] = []
    sheet_items: List[Tuple[str, str, Path, Tuple[int, int], int]] = []

    for src in files:
        asset_id, asset_type, variant = parse_filename(src)
        spec_key = (asset_type, variant)
        if spec_key not in VARIANT_SPECS:
            raise ValueError(f"Unsupported type/variant combination {spec_key} for '{src.name}'.")
        target_size, keep_alpha, min_short_side = VARIANT_SPECS[spec_key]
        fit_mode = variant in {"cutout", "tactical", "emblem"}
        payload, runtime_size, native_size = process_image(
            src_path=src,
            target_size=target_size,
            keep_alpha=keep_alpha,
            min_short_side=min_short_side,
            allow_upscale=allow_upscale,
            fit_mode=fit_mode,
        )
        rel_path = target_relative_path(asset_id, asset_type, variant)
        dest_path = art_root / rel_path
        digest = hashlib.sha256(payload).hexdigest()
        status = "reviewed" if mark_reviewed else "development"
        if status == "development" and asset_type == "ship":
            raise ValueError(
                f"Ship asset '{asset_id}' cannot be marked 'development' (verify_assets.py forbids ship dev assets). "
                "Visually verify first and pass --review."
            )
        record: Dict[str, object] = {
            "id": asset_id,
            "type": asset_type,
            "variant": variant,
            "path": rel_path,
            "width": runtime_size[0],
            "height": runtime_size[1],
            "bytes": len(payload),
            "sha256": digest,
            "source": f"{source_label} (nativ {native_size[0]}x{native_size[1]} -> {runtime_size[0]}x{runtime_size[1]} WebP, Import: {src.name}).",
            "license": license_label,
            "status": status,
        }
        imported_records.append(record)
        if not dry_run:
            dest_path.parent.mkdir(parents=True, exist_ok=True)
            dest_path.write_bytes(payload)
            key = (asset_id, variant)
            if key in index_by_key:
                entries[index_by_key[key]] = record
            else:
                index_by_key[key] = len(entries)
                entries.append(record)
            sheet_items.append((asset_id, variant, dest_path, runtime_size, len(payload)))

    if not dry_run:
        manifest_path.write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        if contact_sheet is not None:
            render_contact_sheet(sheet_items, contact_sheet)

    return imported_records


def main() -> int:
    parser = argparse.ArgumentParser(description="Import external art assets into Republic: Ascendancy without code changes.")
    parser.add_argument("--inbox", type=Path, required=True, help="Directory containing PNG/JPG/WEBP artwork named by Asset-ID.")
    parser.add_argument("--source", default="Externes Grafikpaket (ChatGPT-Produktion)", help="Provenance description stored in manifest.json.")
    parser.add_argument(
        "--license",
        default="Privates, nicht-kommerzielles Entwicklungsasset (extern generiert). Vor öffentlicher oder kommerzieller Verbreitung ist eine eigenständige Rechte- und Star-Wars-IP-Klärung erforderlich.",
        help="License/clearance note stored in manifest.json.",
    )
    parser.add_argument("--review", action="store_true", help="Mark imported assets as 'reviewed' after visual QA.")
    parser.add_argument("--allow-upscale", action="store_true", help="Permit inputs smaller than recommended native minimum.")
    parser.add_argument("--dry-run", action="store_true", help="Validate filenames and resolutions without writing files.")
    parser.add_argument("--contact-sheet", type=Path, default=None, help="Optional PNG output path for a visual QA contact sheet.")
    parser.add_argument("--skip-verify", action="store_true", help="Skip running verify_assets.py after import.")
    args = parser.parse_args()

    records = import_pack(
        inbox=args.inbox,
        manifest_path=MANIFEST_PATH,
        art_root=ART_ROOT,
        source_label=args.source,
        license_label=args.license,
        mark_reviewed=args.review,
        allow_upscale=args.allow_upscale,
        dry_run=args.dry_run,
        contact_sheet=args.contact_sheet,
    )
    mode = "DRY-RUN" if args.dry_run else "IMPORTED"
    for r in records:
        print(f"[{mode}] {r['id']} ({r['variant']}) -> {r['path']} [{r['width']}x{r['height']}, {int(r['bytes']) // 1024} KB]")

    if not args.dry_run and not args.skip_verify:
        subprocess.run([sys.executable, str(REPO_ROOT / "scripts/verify_assets.py")], check=True)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
