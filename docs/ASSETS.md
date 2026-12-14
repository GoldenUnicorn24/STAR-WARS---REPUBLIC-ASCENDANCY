# Art-Pipeline & Asset-Dokumentation · V0.1.1

`app/src/main/assets/art/manifest.json` ist die verbindliche Laufzeitschnittstelle für sämtliche Spielgrafiken. Weltobjekte referenzieren stabile Asset-IDs (`ship.venator`, `system.kuat`, `scene.orbital-dawn` usw.). `ArtCatalog` lädt geprüfte Einträge aus dem Manifest, während `Artwork` mit einem speicherbegrenzten `LruCache` (maximal 36 MB bzw. 1/8 Heap) flimmerfrei und ohne wiederholtes WebP-Decoding rendert.

## Schema & Integritätsprüfung

| Feld | Bedeutung |
| --- | --- |
| `id`, `type`, `variant` | Stabile Asset-ID, Typ (`scene`, `ship`, `planet`, `portrait`) und Variante (`hero`, `cutout`, `thumbnail`, `tactical`). Jede `(id, variant)`-Kombination ist eindeutig. |
| `path`, `width`, `height`, `bytes`, `sha256` | Relativer Pfad zum Laufzeit-WebP, exakte Pixelabmessungen, Bytegröße und SHA-256-Prüfsumme. |
| `source`, `license`, `status` | Erstellungsart, Rechte-/IP-Hinweis und Prüfstatus (`reviewed`, `development`, `pending`). |

Validierung vor jedem Build:

```sh
python3 scripts/verify_assets.py
```

Das Skript prüft Schema-Version, Namenskonventionen, WebP-Header, exakte Dimensionen, Dateigrößenlimit (`<= 2 MB`), SHA-256-Prüfsummen, Duplikate sowie Vollständigkeit aller `.webp`-Dateien im Asset-Ordner.

---

## Verifizierte Laufzeit-Assets in V0.1.1 (16 WebP-Dateien · 1,57 MB gesamt)

Alle 16 aktiven Laufzeit-WebP-Dateien wurden als fotorealistische 3D-Renderings im Klonkriegs-Stil (22 VSY) mit einheitlichem Dreiviertelwinkel (Bug diagonal nach links unten, kühles Schlüssellicht von links oben, konsistente republikanische Farbgebung) bzw. als exakte 90°-Draufsicht generiert, über Chroma-Key-Extraktion mit Despill-Verfahren freigestellt und im Kontaktbogen visuell geprüft.

### 1. Hauptmenü-Szene

| Asset-ID | Variante | Auflösung | Format / Größe | Verwendung | Status |
| --- | --- | --- | --- | --- | --- |
| `scene.orbital-dawn` | `hero` | 1600 × 900 | WebP · 114 KB | Cinematische Hauptmenü-Szene (Venator, Arquitens & Eskorte im Orbit) | `reviewed` |

### 2. Aktive Republikanische Schiffsklassen (Pilot-Batch 1 · vollständig)

| Asset-ID | Varianten | Auflösungen | Besonderheiten | Verwendung in der App | Status |
| --- | --- | --- | --- | --- | --- |
| `ship.venator` | `hero`, `cutout`, `thumbnail`, `tactical` | 1600×900 · 1024×576 (RGBA) · 512×288 · 512×512 (RGBA) | Doppelbrücke, roter Hangarstreifen, Republik-Markierungen, seitliche Rumpfeinschnitte | Schiffsakte (`RS Vigilanz`), Verbands-Hero (`cutout`), Werftkatalog, Schiffsregister, Taktik-Vorschau (`tactical`) | `reviewed` |
| `ship.arquitens` | `hero`, `cutout`, `thumbnail`, `tactical` | 1600×900 · 1024×576 (RGBA) · 512×288 · 512×512 (RGBA) | Gegabelter Bug, drei Hecktriebwerke, Republik-Streifen, Deckgeschütze | Schiffsakte (`RS Lanze`), Flottenliste, Werftkatalog, Bauauftrag, Taktik-Vorschau | `reviewed` |
| `ship.pelta` | `hero`, `cutout`, `thumbnail`, `tactical` | 1600×900 · 1024×576 (RGBA) · 512×288 · 512×512 (RGBA) | Kompakter abgerundeter Rumpf ohne hohen Brückenturm, geschwungene Stabilisatorflügel, drei Triebwerksgondeln | Schiffsakte (`RS Meridian`), Flottenliste, Werftkatalog, Bauauftrag, Taktik-Vorschau | `reviewed` |

### 3. Kernwelten & Einsatzsysteme

| Asset-ID | Variante | Auflösung | Motiv | Verwendung | Status |
| --- | --- | --- | --- | --- | --- |
| `system.kuat` | `hero` | 1600 × 900 | Kuat mit dem markanten Kuat-Drive-Yards-Orbitalwerftring | Systemakte Kuat, Orbitalwerft-Header, Lagebriefing Heute | `reviewed` |
| `system.vulpter` | `hero` | 1600 × 900 | Schwer industrialisierter Handelskorridor im Zwielicht | Systemakte Vulpter, Krisen-Lagebriefing Heute | `reviewed` |
| `system.coruscant` | `hero` | 1600 × 900 | Galaktische Hauptwelt (Ökumenopolis am Tag-Nacht-Terminator) | Systemakte Coruscant, Kampagnenstart-Banner | `reviewed` |

### Kontaktbögen zur visuellen Abnahme

- [Schiffsklassen-Kontaktbogen (Hero, Cutout, Tactical, Thumbnail)](qa/contact-sheet-ships.png)
- [Szenen- & Planetensysteme-Kontaktbogen](qa/contact-sheet-scenes-systems.png)

---

## Transparent dokumentierte offene Assets (`pending` im Manifest)

Das Bildgenerierungs-Kontingent (`gemini-nano-banana-3`) dieser Sitzung erlaubte 14 Generierungen, die vollständig und qualitätsgeprüft für die aktiv spielbaren V0.1.1-Kernklassen (`Venator`, `Arquitens`, `Pelta` in allen 4 Varianten), das neue Hauptmenü sowie die drei zentralen Kernwelten (`Kuat`, `Vulpter`, `Coruscant`) eingesetzt wurden.

Gemäß Projektvertrag (`AGENTS.md`, Abschnitt 3) wurden **keine** primitiven SVG-Zeichnungen, Stockbilder oder minderwertigen Platzhalter für die noch ausstehenden Klassen erzeugt. Folgende Einträge sind ehrlich als `pending` im Manifest registriert und für Batch 2+ vorgesehen:

- **NPC-Porträts:** `portrait.vey`, `portrait.tal` (sowie weitere generische Offiziersporträts). Bis zur Freigabe rendert RepublicOS 2.0 fraktionskodierte typografische Monogramm-Medaillons; Spieler können zudem jederzeit ein lokales Porträt per interaktivem Pan-/Zoom-Zuschnitt hochladen.
- **Weitere 7 Sternensysteme:** `system.anaxes`, `system.corellia`, `system.bothawui`, `system.naboo`, `system.ryloth`, `system.geonosis`, `system.muunilinst`.
- **Schiffsklassen Batch 2 (Republik & Separatisten):** `ship.acclamator`, `ship.consular`, `ship.cr90`, `ship.providence`, `ship.munificent`, `ship.recusant`, `ship.lucrehulk` sowie Jäger/Transporter und Bodeneinheiten für V0.3/V0.8.

---

## Herkunft, Auflösung & Nutzungsrechte

- **Erstellung:** Generiert mit Antigravity `generate_image` (`1344 × 756` nativ für 16:9, `1024 × 1024` nativ für 1:1) und über das reproduzierbare Python-Verarbeitungsskript (Lanczos-Resampling auf Zielauflösung `1600 × 900` bzw. Downscaling auf `1024 × 576` / `512 × 512` / `512 × 288`, Chroma-Key-Extraktion mit Kanten-Despill, WebP-Kompression) aufbereitet.
- **Rechte- & IP-Hinweis:** Sämtliche Grafiken sind KI-generierte Entwicklungsassets für diesen privaten, nicht-kommerziellen Meilenstein. Es wurden keine geschützten Fremddateien, gescrapten Medien oder Schauspielerfotos eingebunden. Vor einer öffentlichen oder kommerziellen Verbreitung von Star-Wars-Motiven ist eine eigenständige Rechte- und IP-Freigabe durch den Projekteigentümer zwingend erforderlich.

## Grafikauftrag für Antigravity nach V0.2.0

Die 16 freigegebenen Laufzeitdateien und ihre Manifest-Prüfsummen wurden übernommen. Neue Akten und Kartenmarker verwenden stabile IDs. Das nächste Grafikpaket soll die spielrelevanten neuen Standorte und Organisationsakten ergänzen.

| Priorität | Asset-IDs | Auftrag |
| --- | --- | --- |
| 1 | `system.kamino`, `system.anaxes`, `system.corellia`, `system.christophsis`, `system.mandalore` | Je ein 1600×900-Orbitalhero mit konsistenter Perspektive und textfreundlicher Lichtverteilung |
| 1 | `portrait.vey`, `portrait.tal`, `portrait.keth`, `portrait.patrol` | Offiziersporträts für die wichtigsten frühen Kontakte. Lesbar in Medaillon, Liste und Personalakte |
| 2 | `org.navy`, `org.gar`, `org.high-command`, `org.kdy`, `org.confederacy`, `org.jedi` | Eigenständige Organisationsgrafik oder Wappen, jeweils als freigestellte Variante und Aktenmotiv |
| 2 | `system.geonosis`, `system.mon-cala`, `system.ryloth`, `system.kashyyyk`, `system.tatooine` | Nächster Planetenbatch für die stark frequentierten Detailansichten |

Grafiken über das bestehende Manifest registrieren. Zusätzlich Kontaktbögen, mobile Zuschnitte, Quellen und Rechtefreigabe dokumentieren.
