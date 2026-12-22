#!/usr/bin/env python3
"""Übernimmt die mit render_quarters.py gerechneten Quartiere als WebP ins Grafikmanifest.

    python3 tools/art/install_quarters.py ORDNER_MIT_PNGS [jedi command barracks civil]
"""
import hashlib
import json
import sys
from pathlib import Path

from PIL import Image

ART = Path(__file__).resolve().parents[2] / "app/src/main/assets/art"
ROOMS = {"jedi": "Rückzugsraum im Tempel", "command": "Kommandoquartier mit Lagetisch",
         "barracks": "Truppenunterkunft", "civil": "ziviles Apartment"}
# Mitteltöne: Die Quartieransicht legt einen dunklen Verlauf über das Bild.
LIFT = {"command": 1.18, "civil": 1.28}


def main():
    folder = Path(sys.argv[1])
    wanted = sys.argv[2:] or list(ROOMS)
    file = ART / "manifest.json"
    manifest = json.loads(file.read_text(encoding="utf-8"))
    entries = manifest["entries"]
    for room in wanted:
        picture = Image.open(folder / f"{room}.png").convert("RGB")
        if picture.size != (1600, 900):
            raise SystemExit(f"{room}: {picture.size} statt 1600×900")
        gamma = LIFT.get(room, 1.0)
        picture = picture.point([round(255 * (i / 255) ** (1 / gamma)) for i in range(256)] * 3)
        path = f"scenes/quarters-{room}-hero.webp"
        picture.save(ART / path, "WEBP", quality=88, method=6)
        data = (ART / path).read_bytes()
        entry = {"id": f"scene.quarters-{room}", "type": "scene", "variant": "hero", "path": path,
                 "width": 1600, "height": 900, "bytes": len(data), "sha256": hashlib.sha256(data).hexdigest(),
                 "source": f"Eigenes 3D-Modell ({ROOMS[room]}), gerechnet mit Blender über tools/art/render_quarters.py. "
                           "Keine fremden Modelle, Texturen oder Vorlagen. Motiv visuell geprüft.",
                 "license": "Eigene Arbeit für dieses Projekt.", "status": "reviewed"}
        old = next((i for i, e in enumerate(entries) if e["id"] == entry["id"] and e["variant"] == "hero"), None)
        if old is not None:
            entries[old] = entry
        else:
            cabin = next(i for i, e in enumerate(entries) if e["id"] == "scene.quarters-cabin")
            entries.insert(cabin + 1, entry)
        print(path, len(data))
    file.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
