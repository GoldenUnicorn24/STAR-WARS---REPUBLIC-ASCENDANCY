# Military Asset Handover — Vorbereitung für V0.3 (Militär, Flotten & Bodeneinheiten)

Stand: 2026-12-14 | Übergabedokument für externe ChatGPT-Grafikproduktion und Codex V0.3

## 1. Qualitätsprüfung der bestehenden Pilotklassen (V0.1.1 -> V0.2.1)

Die drei spielbaren Startklassen (`ship.venator`, `ship.arquitens`, `ship.pelta`) liegen in jeweils 4 geprüften Laufzeitvarianten (`hero`, `cutout`, `thumbnail`, `tactical`) als verifizierte WebP-Dateien vor (12 Schiffs-WebPs + 1 Orbitalszene + 3 Planeten = **16 geprüfte Assets**, `verify_assets.py` bestanden).

| Klasse | Hero (1600×900) | Cutout (1024×576) | Thumbnail (512×288) | Tactical (512×512) | Geometrie-Prüfung & Befund |
|---|---|---|---|---|---|
| **Venator-Klasse** (`ship.venator`) | 114 KB | 65 KB | 16 KB | 25 KB | **Bestanden** — Doppelbrücke, keilförmiger Rumpf, zentraler karminroter Hangarstreifen und Draufsicht sind zwischen Hero, Cutout und Tactical konsistent. Keine Änderung erforderlich. |
| **Arquitens-Klasse** (`ship.arquitens`) | 128 KB | 74 KB | 17 KB | 28 KB | **Bestanden** — Charakteristische gespaltene Bug-Gabel, kompakte Brücke und Triebwerkssektion stimmen über alle 4 Varianten überein. Keine Änderung erforderlich. |
| **Pelta-Klasse** (`ship.pelta`) | 124 KB | 79 KB | 18 KB | 36 KB | **Bestanden** — Gerundeter Versorgungsrumpf, seitliche Flossen und republikanische Farbgebung kohärent. Keine Änderung erforderlich. |

> **Wichtiger Grundsatz**: Neue Klassen aus Abschnitt 2 werden erst dann im Spiel als baubar oder spielbar angezeigt, wenn Codex in V0.3 die zugehörigen `Hull`-, Flotten- und Gefechtsmechaniken implementiert. Die Asset-IDs sind bereits im `manifest.json` als `pending` registriert und sofort per `scripts/import_art_pack.py` importierbar.

## 2. Standard-Varianten & Perspektive für Schiffe, Jäger und Bodeneinheiten

- **Perspektive (`hero` / `cutout` / `thumbnail`)**: Einheitlicher Dreiviertelwinkel von leicht schräg oben, Bug diagonal nach links-unten oder rechts-unten ausgerichtet, neutrales filmisches Schlüssellicht, realistische Panzerplatten, Wartungsmarkierungen und korrekte Fraktionslackierung (Republik: Grau/Karminrot; KUS: Blau-Grau/Hex-Muster/Metall).
- **Taktische Draufsicht (`tactical`, 512×512 RGBA)**: Orthografische 90°-Draufsicht, Bug exakt nach oben (12 Uhr), transparenter Hintergrund, sofort nutzbar für spätere 2D-Raumschlachten.
- **Keine Epochenvermischung**: Ausschließlich Klonkriegsära (22–19 VSY). Keine imperialen Sternenzerstörer, keine deformierten Geschütze, keine Beschriftungen.

## 3. Vollständige Produktionsliste für V0.3 (23 Klassen)

### A. Republikanische Schiffe, Jäger & Transporter

| Prio | Asset-ID | Dateinamen (Inbox) | Klasse | Varianten | Zielauflösungen | Zielverzeichnis |
|---|---|---|---|---|---|---|
| **P1** | `ship.acclamator` | `ship.acclamator-{hero,cutout,thumbnail,tactical}.png` | **Acclamator-Klasse** | hero, cutout, thumbnail, tactical | 1600×900 / 1024×576 / 512×288 / 512×512 | `app/src/main/assets/art/ships/` |
| **P1** | `ship.laat-i` | `ship.laat-i-{hero,cutout,thumbnail}.png` | **LAAT/i Kanonenboot** | hero, cutout, thumbnail | 1600×900 / 1024×576 / 512×288 | `app/src/main/assets/art/ships/` |
| **P2** | `ship.consular` | `ship.consular-{hero,cutout,thumbnail,tactical}.png` | **Consular-Klasse** | hero, cutout, thumbnail, tactical | 1600×900 / 1024×576 / 512×288 / 512×512 | `app/src/main/assets/art/ships/` |
| **P2** | `ship.cr90` | `ship.cr90-{hero,cutout,thumbnail,tactical}.png` | **CR90-Korvette** | hero, cutout, thumbnail, tactical | 1600×900 / 1024×576 / 512×288 / 512×512 | `app/src/main/assets/art/ships/` |
| **P2** | `ship.arc-170` | `ship.arc-170-{hero,cutout,thumbnail,tactical}.png` | **ARC-170 Sternenjäger** | hero, cutout, thumbnail, tactical | 1600×900 / 1024×576 / 512×288 / 512×512 | `app/src/main/assets/art/ships/` |
| **P2** | `ship.v-19` | `ship.v-19-{hero,cutout,thumbnail}.png` | **V-19 Torrent** | hero, cutout, thumbnail | 1600×900 / 1024×576 / 512×288 | `app/src/main/assets/art/ships/` |
| **P3** | `ship.v-wing` | `ship.v-wing-{hero,cutout,thumbnail}.png` | **V-Wing** | hero, cutout, thumbnail | 1600×900 / 1024×576 / 512×288 | `app/src/main/assets/art/ships/` |
| **P3** | `ship.laat-c` | `ship.laat-c-{hero,cutout,thumbnail}.png` | **LAAT/c Frachttransporter** | hero, cutout, thumbnail | 1600×900 / 1024×576 / 512×288 | `app/src/main/assets/art/ships/` |

### B. Separatistische Schiffe & Droidenjäger

| Prio | Asset-ID | Dateinamen (Inbox) | Klasse | Varianten | Zielauflösungen | Zielverzeichnis |
|---|---|---|---|---|---|---|
| **P1** | `ship.providence` | `ship.providence-{hero,cutout,thumbnail,tactical}.png` | **Providence-Klasse** | hero, cutout, thumbnail, tactical | 1600×900 / 1024×576 / 512×288 / 512×512 | `app/src/main/assets/art/ships/` |
| **P1** | `ship.munificent` | `ship.munificent-{hero,cutout,thumbnail,tactical}.png` | **Munificent-Klasse** | hero, cutout, thumbnail, tactical | 1600×900 / 1024×576 / 512×288 / 512×512 | `app/src/main/assets/art/ships/` |
| **P1** | `ship.lucrehulk` | `ship.lucrehulk-{hero,cutout,thumbnail,tactical}.png` | **Lucrehulk-Klasse** | hero, cutout, thumbnail, tactical | 1600×900 / 1024×576 / 512×288 / 512×512 | `app/src/main/assets/art/ships/` |
| **P2** | `ship.recusant` | `ship.recusant-{hero,cutout,thumbnail,tactical}.png` | **Recusant-Klasse** | hero, cutout, thumbnail, tactical | 1600×900 / 1024×576 / 512×288 / 512×512 | `app/src/main/assets/art/ships/` |
| **P2** | `ship.vulture` | `ship.vulture-{hero,cutout,thumbnail}.png` | **Vulture-Droide** | hero, cutout, thumbnail | 1600×900 / 1024×576 / 512×288 | `app/src/main/assets/art/ships/` |
| **P3** | `ship.hyena` | `ship.hyena-{hero,cutout,thumbnail}.png` | **Hyena-Bomber** | hero, cutout, thumbnail | 1600×900 / 1024×576 / 512×288 | `app/src/main/assets/art/ships/` |

### C. Bodenfahrzeuge & Infanterie-Einheiten

| Prio | Asset-ID | Dateinamen (Inbox) | Einheit | Varianten | Zielauflösungen | Zielverzeichnis |
|---|---|---|---|---|---|---|
| **P1** | `unit.at-te` | `unit.at-te-hero.png`, `unit.at-te-cutout.png` | **AT-TE Kampfläufer** | hero, cutout | 1600×900 / 1024×576 | `app/src/main/assets/art/units/` |
| **P1** | `unit.aat` | `unit.aat-hero.png`, `unit.aat-cutout.png` | **AAT Kampfpanzer** | hero, cutout | 1600×900 / 1024×576 | `app/src/main/assets/art/units/` |
| **P1** | `unit.clone-p1` | `unit.clone-p1-thumbnail.png`, `unit.clone-p1-hero.png` | **Klonsoldat Phase I** | thumbnail, hero | 512×512 / 1600×900 | `app/src/main/assets/art/units/` |
| **P1** | `unit.b1` | `unit.b1-thumbnail.png`, `unit.b1-hero.png` | **B1-Kampfdroide** | thumbnail, hero | 512×512 / 1600×900 | `app/src/main/assets/art/units/` |
| **P2** | `unit.at-rt` | `unit.at-rt-hero.png` | **AT-RT Aufklärungsläufer** | hero | 1600×900 | `app/src/main/assets/art/units/` |
| **P2** | `unit.clone-p2` | `unit.clone-p2-thumbnail.png` | **Klonsoldat Phase II** | thumbnail | 512×512 | `app/src/main/assets/art/units/` |
| **P2** | `unit.arc-trooper` | `unit.arc-trooper-thumbnail.png` | **ARC-Trooper** | thumbnail | 512×512 | `app/src/main/assets/art/units/` |
| **P2** | `unit.b2` | `unit.b2-thumbnail.png` | **B2-Superkampfdroide** | thumbnail | 512×512 | `app/src/main/assets/art/units/` |
| **P2** | `unit.droideka` | `unit.droideka-thumbnail.png` | **Droideka** | thumbnail | 512×512 | `app/src/main/assets/art/units/` |
