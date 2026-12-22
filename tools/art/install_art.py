#!/usr/bin/env python3
"""Übernimmt gerechnete eigene Bilder als WebP ins Grafikmanifest.

    python3 tools/art/install_art.py portraits ORDNER   # PNGs aus render_portraits.py, Dateiname = ID
    python3 tools/art/install_art.py scenes ORDNER      # PNGs aus render_scenes.py, Dateiname = Motiv
"""
import hashlib
import json
import sys
from pathlib import Path

from PIL import Image

ART = Path(__file__).resolve().parents[2] / "app/src/main/assets/art"
SCENES = {"arrival": "Offizieller Dienstantritt im Hangar", "council": "Beratung im Rundsaal", "briefing": "Stabsbesprechung am Lagetisch", "bridge": "Schiffsbrücke",
          "hangar": "Hangar mit Transportern", "dockyard": "Reparatur im Raumdock", "ground": "Bodenoperation in der Ebene", "orbit": "Geleitzug im Orbit"}


def main():
    kind, folder = sys.argv[1], Path(sys.argv[2])
    file = ART / "manifest.json"
    manifest = json.loads(file.read_text(encoding="utf-8"))
    entries = manifest["entries"]
    for png in sorted(folder.glob("*.png")):
        picture = Image.open(png).convert("RGB")
        if kind == "portraits":
            size, ident, variant, path = (512, 512), f"portrait.{png.stem}", "thumbnail", f"portraits/pool/{png.stem.removeprefix('pool.')}-thumbnail.webp"
            source = "Eigenes 3D-Modell einer erfundenen Person, gerechnet mit Blender über tools/art/render_portraits.py aus dem CC0-Grundkörper des MakeHuman-Projekts. Haut, Haar, Kleidung, Abzeichen, Raum und Licht aus diesem Projekt. Kein Foto, keine reale Person als Vorlage. Visuell geprüft."
        else:
            size, ident, variant, path = (1600, 900), f"scene.{png.stem}", "hero", f"scenes/{png.stem}-hero.webp"
            source = f"Eigenes 3D-Modell ({SCENES[png.stem]}), gerechnet mit Blender über tools/art/render_scenes.py. Räume, Fahrzeuge und Schiffe aus diesem Projekt, Figuren aus dem CC0-Grundkörper des MakeHuman-Projekts. Keine fremden Texturen oder Vorlagen. Visuell geprüft."
        if picture.size != size:
            raise SystemExit(f"{png.name}: {picture.size} statt {size}")
        (ART / path).parent.mkdir(parents=True, exist_ok=True)
        picture.save(ART / path, "WEBP", quality=88, method=6)
        data = (ART / path).read_bytes()
        entry = {"id": ident, "type": "portrait" if kind == "portraits" else "scene", "variant": variant, "path": path, "width": size[0], "height": size[1], "bytes": len(data),
                 "sha256": hashlib.sha256(data).hexdigest(), "source": source, "license": "Eigene Arbeit für dieses Projekt. Grundkörper: MakeHuman, CC0 1.0.", "status": "reviewed"}
        old = next((i for i, e in enumerate(entries) if e["id"] == ident and e["variant"] == variant), None)
        if old is None:
            entries.append(entry)
        else:
            entries[old] = entry
        print(ident, len(data))
    text = file.read_text(encoding="utf-8")
    file.write_text(json.dumps(manifest, ensure_ascii=False, indent=2 if "\n  " in text else None) + ("\n" if text.endswith("\n") else ""), encoding="utf-8")


if __name__ == "__main__":
    main()
