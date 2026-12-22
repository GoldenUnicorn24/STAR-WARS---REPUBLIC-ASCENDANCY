# Art-Pipeline & Asset-Dokumentation · V0.2.2

> **Stand 0.8.0:** 258 geprüfte WebP-Dateien. Neu sind 27 Symbolporträts (`tools/art/portraits.json`) und acht Szenen (`tools/art/render_scenes.py`), eingebaut mit `tools/art/install_art.py`. Vollständige Liste mit Quelle, Lizenz und Fundstelle: [ART_INVENTORY.csv](ART_INVENTORY.csv), erzeugt von `tools/art/inventory.py`.
>
> **Stand 0.6.0:** 223 geprüfte WebP-Dateien, 0 ausstehend. Neu sind `scene.quarters-jedi`, `-command`, `-barracks` und `-civil`, eigene 3D-Modelle aus `tools/art/render_quarters.py`, eingebaut mit `tools/art/install_quarters.py`. Der Text darunter beschreibt den Stand von 0.2.2.

Stand: 2026-12-14 | Manifest-Schema: `1` | Aktive Laufzeit-WebPs: **88 geprüft** (`5,6 MB`) | Vorregistrierte externe Slots: **50 `pending`** (gesamt **138 Einträge**)

`app/src/main/assets/art/manifest.json` ist die verbindliche Laufzeitschnittstelle für sämtliche Spielgrafiken. `ArtCatalog` lädt geprüfte Einträge aus dem Manifest, zählt Bestände nach Typ für die RepublicOS-4.0-Steuerzentrale und löst Schiffe, Planeten, **individuelle Charakterporträts**, den **deterministischen NPC-Portrait-Pool**, **Organisationswappen (`emblem`)** und **Organisationsbanner (`hero`)** ohne Quellcodeänderung auf. `Artwork` nutzt einen speicherbegrenzten `LruCache` (maximal 36 MB bzw. 1/8 Heap).

## 1. Aktiver Laufzeitbestand in V0.2.2 (88 WebP-Dateien · 5,6 MB gesamt)

| Kategorie | Anzahl WebP | Umfang & Nutzung in V0.2.2 |
| --- | ---: | --- |
| **Hauptmenü-Szene** | 1 | `scene.orbital-dawn` (`1600×900`, `hero`) |
| **Kernwelten / Planeten** | 3 | `system.coruscant`, `system.kuat`, `system.vulpter` (`1600×900`, `hero`) |
| **Benannte Charakterporträts** | 16 | `vey`, `tal`, `keth`, `supreme`, `mon-mothma`, `bex`, `oss`, `sarn`, `sen`, `mere`, `rin`, `patrol`, `reserve`, `thae`, `orr`, `vekk` (`512×512`, `thumbnail`) |
| **Deterministischer NPC-Pool** | 12 | `portrait.pool.{army,cis,civil}.{female,male}.01`, `portrait.pool.navy.{female,male}.{01..03}` (`512×512`, `thumbnail`) — versorgt alle übrigen der 136 NPCs dauerhaft und konsistent |
| **Aktive V0.2-Schiffsklassen (3)** | 12 | `ship.venator`, `ship.arquitens`, `ship.pelta` (`hero`, `cutout`, `thumbnail`, `tactical`) — aktiv in Werft, Flotte & Schiffsakten |
| **Vorbereitete V0.3-Schiffsklassen (12)** | 44 | `acclamator`, `arc-170`, `consular`, `cr90`, `lucrehulk`, `munificent`, `providence`, `recusant` (je 4 Varianten) sowie `laat-c`, `laat-i`, `v-19`, `v-wing` (je 3 Varianten) — **noch nicht als spielbar/baubar in V0.2.2 freigeschaltet**, bereit für Codex V0.3 (`docs/V0.3_HANDOVER.md`) |

- **Kontaktbögen**: [V0.2.2 Gesamt-Kontaktbogen (16 Porträts + 15 Schiffsklassen)](qa/v0.2.2/contact-sheet-v0.2.2-assets.png) · [Pilot-Schiffsklassen](qa/contact-sheet-ships.png) · [Szenen & Kernwelten](qa/contact-sheet-scenes-systems.png)

## 2. Fraktions- & Organisations-Embleme

Aufgrund der Star-Wars-IP-Rechtslage im öffentlichen Repository werden **keine urheberrechtlich geschützten Fremd-SVGs/PNGs** aus dem Internet eingecheckt. RepublicOS 4.0 rendert präzise, eigenständig gestaltete Klonkriegs-Vektor-Embleme (`Glyphs.EmblemRepublic` mit **8 Speichen**, `EmblemSeparatist`, `EmblemJedi`, `EmblemNavy`, `EmblemGar`, `EmblemHighCommand`, `EmblemIntelligence`, `EmblemKdy`, `EmblemTechnoUnion`, `EmblemKamino`, `EmblemNeutral`). Alle Quellen, Kanon-Regeln und lokalen Drop-in-Importpfade sind in [`docs/FACTION_LOGO_SOURCES.md`](FACTION_LOGO_SOURCES.md) dokumentiert.

## 3. Zero-Code-Change-Import (`scripts/import_art_pack.py`) & Integritätsprüfung

```bash
# 1. Trockenlauf: Dateinamen, Typen und Mindestauflösung prüfen
python3 scripts/import_art_pack.py --inbox ./incoming-art --dry-run

# 2. Importieren: EXIF entfernen, nach WebP konvertieren, manifest.json aktualisieren
python3 scripts/import_art_pack.py \
  --inbox ./incoming-art \
  --review \
  --contact-sheet docs/qa/v0.2.2/import-contact-sheet.png

# 3. Vollständige Manifest- & SHA-256-Prüfung
python3 scripts/verify_assets.py
# Ausgabe: 138 manifest entries (88 reviewed, 50 pending), 88 verified WebP file(s)
```

## 4. Rechte- & Lizenzhinweis

Jeder Eintrag in `app/src/main/assets/art/manifest.json` dokumentiert Herkunft, Auflösung, Bytegröße, SHA-256 und Lizenzstatus explizit. Für sämtliche KI-generierten bzw. extern gelieferten Star-Wars-Motive gilt: **Nur zur lokalen Entwicklungsprüfung; vor jeder öffentlichen oder kommerziellen Verbreitung ist eine eigenständige Star-Wars-IP- und Rechteklärung erforderlich.**

## 0.2.3 · Zuordnung

Unveränderter Bestand mit 88 geprüften WebPs. Die 28 Portraits sind 16 Einzelbilder und 12 Poolbilder. Der Katalog wechselt nur die Variante derselben gespeicherten ID. Private JPEGs bleiben außerhalb von Manifest und Repository. Der lokale Importweg und die Rechtehinweise oben gelten unverändert.

Zehn Klassen verwenden die bestehenden Schiffs-IDs. Acclamator, Consular, CR90, Providence, Munificent, Recusant und Lucrehulk folgen den [Werftregeln](V0.3_MILITARY_FOUNDATION.md). Die übrigen fünf Klassen bleiben für Gruppen reserviert. Eine taktische Ansicht erscheint nur bei vorhandener Variante.

## Bestand für v0.4.4

Das strikte Quellgate hat 218 WebPs bestätigt. Darunter sind 28 Porträts (16 individuelle und 12 Poolbilder), 76 Weltbilder und Varianten sowie 22 Einheitengrafiken. Die 15 zuletzt hinzugefügten taktischen Ansichten sind im aktuellen Manifest vorhanden. Die ältere Liste aus dem ersten 0.4.3.1-Grafikschritt beschreibt einen Zwischenstand. Für bekannte NPCs ohne eigenes freigegebenes Motiv gilt der bestehende Portrait-Fallback. Die Sichtprüfung am Kontaktbogen erfasst B2 und Schiffsränder. Die Sichtprüfung in Kampfgröße bleibt offen. [Laufzeitmanifest](../app/src/main/assets/art/manifest.json) · [Inventar](V0.4.3.1_ASSET_INVENTORY.csv) · [Kontaktbögen](qa/v0.4.3.1/)

[Kontaktbögen und Befunde zu B2 und Schiffen](qa/v0.4.4/TACTICAL_ASSET_REVIEW.md)
