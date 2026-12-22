"""Writes docs/ART_INVENTORY.csv: every picture of the manifest with size, source, rights and where the app uses it."""
import csv, json, pathlib, re, subprocess
root = pathlib.Path(__file__).resolve().parents[2]
entries = json.loads((root / "app/src/main/assets/art/manifest.json").read_text())["entries"]
code = {p.name: p.read_text() for d in ("app/src/main", "core") for p in (root / d).rglob("*.kt") if "/test/" not in str(p) and "/build/" not in str(p)}
old = json.loads(subprocess.run(["git", "show", "32d327e:app/src/main/assets/art/manifest.json"], cwd=root, capture_output=True, text=True, check=True).stdout)["entries"]
before = {(e["id"], e.get("variant")): e.get("sha256") for e in old}
def kind(i):
    return "Symbolporträt (mehrere Figuren)" if i.startswith("portrait.pool.") else "Porträt einer Figur" if i.startswith("portrait.") else "Schiff oder Staffel" if i.startswith("ship.") else "Bodeneinheit" if i.startswith("unit.") else "Welt" if i.startswith("system.") else "Szene" if i.startswith("scene.") else "Sonstiges"
def used(i):
    hits = sorted(n for n, t in code.items() if i in t)
    if hits: return " ".join(hits[:4])
    return {"portrait.pool.": "PortraitAssignments.kt", "portrait.": "CharacterIdentityResolver", "ship.": "NavalCatalog über Artwork.kt", "unit.": "GroundCatalog über Artwork.kt", "system.": "resolvePlanet"}.get(next((k for k in ("portrait.pool.", "portrait.", "ship.", "unit.", "system.") if i.startswith(k)), ""), "nicht gefunden")
with open(root / "docs/ART_INVENTORY.csv", "w", newline="") as f:
    w = csv.writer(f); w.writerow(["Art-ID", "Variante", "Art", "Pixel", "Bytes", "Seit 0.7.0", "Verwendet in", "Quelle", "Lizenz", "Status"])
    for e in entries:
        key = (e["id"], e.get("variant")); state = "neu" if key not in before else "unverändert" if before[key] == e.get("sha256") else "geändert"
        w.writerow([e["id"], e.get("variant"), kind(e["id"]), f'{e.get("width")}x{e.get("height")}', e.get("bytes"), state, used(e["id"]), e.get("source"), e.get("license"), e.get("status")])
