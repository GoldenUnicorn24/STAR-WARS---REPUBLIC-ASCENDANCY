# Art-Pipeline & Asset-Dokumentation · V0.2.1

Stand: 2026-12-14 | Manifest-Schema: `1` | Aktive Laufzeit-WebPs: **16 geprüft** (`1,57 MB`) | Vorregistrierte externe Produktions-Slots: **90 `pending`** (gesamt **106 Einträge**)

`app/src/main/assets/art/manifest.json` ist die verbindliche Laufzeitschnittstelle für sämtliche Spielgrafiken. `ArtCatalog` lädt geprüfte Einträge aus dem Manifest und löst neben Schiffen und Planeten ab V0.2.1 automatisch **individuelle Charakterporträts**, einen **deterministischen NPC-Portrait-Pool**, **Organisationswappen (`emblem`)** und **Organisationsbanner (`hero`)** ohne Quellcodeänderung auf. `Artwork` nutzt einen speicherbegrenzten `LruCache` (maximal 36 MB bzw. 1/8 Heap).

## 1. Zero-Code-Change-Import für externe Grafikpakete (ChatGPT-Produktion)

Aufgrund des begrenzten internen Bildgenerierungskontingents erfolgt die primäre Grafikproduktion extern (ChatGPT). Sämtliche benötigten Dateinamen, Asset-IDs, Charakterdaten, Auflösungen, Seitenverhältnisse und Zielverzeichnisse sind vollständig dokumentiert:

- **Master-Bedarfsliste (komplett)**: [`docs/ASSET_PRODUCTION_LIST.md`](ASSET_PRODUCTION_LIST.md)
- **Charaktere & deterministischer NPC-Pool**: [`docs/CHARACTER_ART_BIBLE.md`](CHARACTER_ART_BIBLE.md)
- **Organisationen & Wappen**: [`docs/ORGANIZATION_ART_BIBLE.md`](ORGANIZATION_ART_BIBLE.md)
- **V0.3 Schiffe, Jäger & Bodeneinheiten**: [`docs/MILITARY_ASSET_HANDOVER.md`](MILITARY_ASSET_HANDOVER.md)

### Ein-Befehl-Import (`scripts/import_art_pack.py`)

```bash
# 1. Trockenlauf: Dateinamen, Typen und Mindestauflösung prüfen
python3 scripts/import_art_pack.py --inbox ./incoming-art --dry-run

# 2. Importieren: EXIF entfernen, nach WebP konvertieren, manifest.json aktualisieren,
#    Kontaktbogen erzeugen und automatisch mit verify_assets.py prüfen
python3 scripts/import_art_pack.py \
  --inbox ./incoming-art \
  --review \
  --contact-sheet docs/qa/v0.2.1/import-contact-sheet.png
```

## 2. Schema & Integritätsprüfung (`scripts/verify_assets.py`)

| Feld | Bedeutung |
| --- | --- |
| `id`, `type`, `variant` | Stabile Asset-ID, Typ (`scene`, `ship`, `planet`, `portrait`, `organization`, `unit`, `facility`, `rank`) und Variante (`hero`, `cutout`, `thumbnail`, `tactical`, `emblem`). Jede `(id, variant)`-Kombination ist eindeutig. |
| `path`, `width`, `height`, `bytes`, `sha256` | Relativer Pfad zum Laufzeit-WebP, exakte Pixelabmessungen, Bytegröße (`<= 2 MB`) und SHA-256-Prüfsumme. |
| `source`, `license`, `status` | Erstellungsart inkl. nativer Ausgangsauflösung, Rechte-/IP-Hinweis und Prüfstatus (`reviewed`, `development`, `pending`). |

Validierung vor jedem Build:

```sh
python3 scripts/verify_assets.py
# Aktuelle Ausgabe: 106 manifest entries (16 reviewed, 90 pending), 16 verified WebP file(s)
```

## 3. Verifizierte aktive Laufzeit-Assets (16 WebP-Dateien · 1,57 MB gesamt)

Alle 16 bereits geprüften WebP-Dateien aus V0.1.1 bleiben unverändert aktiv und verifiziert:

- **Hauptmenü-Szene (1)**: `scene.orbital-dawn` (`hero`, 1600×900, 114 KB)
- **Pilot-Schiffsklassen (12)**: `ship.venator`, `ship.arquitens`, `ship.pelta` jeweils als `hero` (1600×900), `cutout` (1024×576 RGBA), `thumbnail` (512×288 RGBA) und `tactical` (512×512 RGBA) — Geometrie-Konsistenz in [`MILITARY_ASSET_HANDOVER.md`](MILITARY_ASSET_HANDOVER.md) bestätigt.
- **Kernwelten (3)**: `system.kuat`, `system.vulpter`, `system.coruscant` (`hero`, 1600×900)
- **Kontaktbögen**: [Schiffsklassen](qa/contact-sheet-ships.png) · [Szenen & Kernwelten](qa/contact-sheet-scenes-systems.png)

## 4. Deterministische Portrait- & Organisationsauflösung (ohne Platzhalter-Primitives)

- **Charaktere (`ArtCatalog.resolvePortrait`)**: Prüft zuerst das hochgeladene Spielerporträt (`CommanderPortrait`), dann individuelle Asset-IDs (`portrait.<slug>`), danach den nach Fraktion, Laufbahn (`ServiceTrack`) und Geschlecht gefilterten Pool (`portrait.pool.*`) über einen stabilen FNV-1a-Hash der `person.id` (Gesichter wechseln nie zwischen Aufrufen), und fällt bei noch nicht importierten Paketen sauber auf RepublicOS-Monogramm-Medaillons zurück.
- **Organisationen (`ArtCatalog.resolveOrganization`)**: Lädt importierte `emblem`-/`hero`-WebPs aus `art/organizations/`; für Spielereigengründungen (`org.custom.*`) steht der Pool `org.pool.*` bereit. Bis zum Import zeigt RepublicOS 3.0 farblich und ikonographisch klar getrennte Siegel (`OrganizationEmblem`).
- **Keine primitiven Ersatzgrafiken & Rechtehinweis**: Gemäß `AGENTS.md` werden fehlende Grafiken niemals durch einfache Zeichnungen ersetzt. Star-Wars-IP- und Nutzungsrechte müssen vor öffentlicher oder kommerzieller Verbreitung eigenständig geklärt werden.
