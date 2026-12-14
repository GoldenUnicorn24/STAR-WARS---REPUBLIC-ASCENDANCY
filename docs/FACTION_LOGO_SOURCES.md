# Fraktions- & Organisations-Embleme — Quellen, Kanon-Prüfung & Rechte (V0.2.2)

Stand: 2026-12-14 | Version: 0.2.2 (`antigravity/v0.2.2-premium-experience`)

## 1. Grundsatz: Historische Klonkriegs-Treue & Urheberrecht

Für **STAR WARS – REPUBLIC: ASCENDANCY** (Startjahr **22 VSY**, Klonkriege) gelten zwei verbindliche Regeln:

1. **Epochentreue (22 VSY – Klonkriege):**
   - Die **Galaktische Republik** verwendet das **8-speichige Republik-Wappen** (Bendu-Tradition, acht radiale Speichen im Doppelring).
   - Das **6-speichige Imperiale Zahnrad** (Galaktisches Imperium ab 19 VSY) darf **niemals** für die Galaktische Republik verwendet werden.
   - Die **Konföderation unabhängiger Systeme (CIS / Separatisten)** verwendet das **6-seitige geometrische Doppel-Hexagon-Symbol** (kühles Weiß/Stahlblau bzw. Signalrot im taktischen Kartenkontrast).
   - Der **Jedi-Orden** verwendet das **geflügelte vertikale Lichtschwert-/Sternenwappen**.
   - Die **Republic Navy / Open Circle Fleet** nutzt die charakteristische **geteilte Kreis-Insignie** (Open-Circle-Flottenabzeichen der Klonkriege).
2. **Urheberrecht & öffentliches GitHub-Repository:**
   - Originale Lucasfilm-/Disney-Vektorlogos (z. B. von Wookieepedia, Wikimedia Commons oder Fan-Repos) unterliegen dem Marken- und Urheberrecht von Lucasfilm Ltd.
   - Gemäß `AGENTS.md` Abschnitt 3 & 9 sowie V0.2.2-Auftrag Abschnitt 3 werden **keine fremden, urheberrechtlich geschützten Logo-Dateien aus dem Internet in das öffentliche Repository eingecheckt**.
   - Stattdessen rendert RepublicOS 4.0 **eigenständige, präzise Klonkriegs-inspirierte Vektor-Embleme** ([`Glyphs.kt`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/Glyphs.kt) und [`IdentityArtwork.kt`](../app/src/main/kotlin/ascendancy/app/ui/IdentityArtwork.kt)), die automatisch durch lokal importierte transparente WebP-Wappen ersetzt werden, sobald der Nutzer diese lokal über `manifest.json` hinterlegt.

---

## 2. Recherchierte Kanon-Referenzen & Rechte-Übersicht

| Asset-ID | Fraktion / Organisation | Kanonische Klonkriegs-Symbolik (22 VSY) | Referenzen (nur Doku) | Rechte-Status (öffentliches Repo) | RepublicOS 4.0 Umsetzung |
| --- | --- | --- | --- | --- | --- |
| `org.republic` | **Galaktische Republik** | **8-speichiger** Doppelring mit zentralem Kern (Bendu-Ursprung; strikt **nicht** 6-speichig) | Wookieepedia: *Galactic Republic* / *Galactic Roundel* | Lucasfilm IP — kein Fremd-SVG im Repo | [`Glyphs.EmblemRepublic`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/Glyphs.kt) + [`FactionEmblem`](../app/src/main/kotlin/ascendancy/app/ui/IdentityArtwork.kt) |
| `org.confederacy` | **Konföderation unabhängiger Systeme (CIS)** | **6-seitiges** geometrisches Doppel-Hexagon mit 6 Radialstegen | Wookieepedia: *Confederacy of Independent Systems* (Hex-Icon) | Lucasfilm IP — kein Fremd-SVG im Repo | [`Glyphs.EmblemSeparatist`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/Glyphs.kt) + [`FactionEmblem`](../app/src/main/kotlin/ascendancy/app/ui/IdentityArtwork.kt) |
| `org.jedi` | **Jedi-Orden** | Symmetrische Flügel links/rechts um zentrale vertikale Klinge & Sternenspitze | Wookieepedia: *Jedi Order* (Winged Lightsaber Crest) | Lucasfilm IP — kein Fremd-SVG im Repo | [`Glyphs.EmblemJedi`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/Glyphs.kt) |
| `org.navy` / `org.sector-command` / `org.first` / `org.patrol` | **Republic Navy & Einsatzverbände** | Geteilter offener Kreis (*Open Circle Fleet*) mit Delta-Flottenspitze | Wookieepedia: *Republic Navy* / *Open Circle Fleet* | Lucasfilm IP — kein Fremd-SVG im Repo | [`Glyphs.EmblemNavy`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/Glyphs.kt) |
| `org.gar` | **Grand Army of the Republic (GAR)** | Gepanzertes Klonkriegs-Schild mit vertikalem T-Visier & Doppelchevron | Wookieepedia: *Grand Army of the Republic* | Eigenständige Spielgestaltung (Klon-Ästhetik) | [`Glyphs.EmblemGar`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/Glyphs.kt) |
| `org.high-command` | **Republikanisches Oberkommando** | 8-speichiger Kommandokern gerahmt von oberen & unteren Strategiebögen (Gold-Akzent `#E6C27A`) | Spielannahme auf Basis Klonkriegs-Stabssymbolik | Eigenständige Spielgestaltung | [`Glyphs.EmblemHighCommand`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/Glyphs.kt) |
| `org.intelligence` | **Republikanischer Geheimdienst** | Dual-Apertur-Aufklärungsiris mit Fadenkreuz | Spielannahme (Klonkriegs-Aufklärung) | Eigenständige Spielgestaltung | [`Glyphs.EmblemIntelligence`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/Glyphs.kt) |
| `org.kdy` | **Kuat Drive Yards (KDY)** | Orbitalwerft-Ringgerüst um keilförmigen Großkampfschiff-Rumpf | Wookieepedia: *Kuat Drive Yards* | Eigenständige Spielgestaltung (nicht kopiert) | [`Glyphs.EmblemKdy`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/Glyphs.kt) |
| `org.techno-union` | **Techno-Union** | Industrielles 6-Eck-Turbinengehäuse mit 3-Punkt-Kern | Wookieepedia: *Techno Union* | Eigenständige Spielgestaltung (nicht kopiert) | [`Glyphs.EmblemTechnoUnion`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/Glyphs.kt) |
| `org.kamino-training` | **Kamino Ausbildungskommando** | Tipoca-Turmspitze über stilisierter Doppelwelle | Spielannahme (Kamino-Architektur) | Eigenständige Spielgestaltung | [`Glyphs.EmblemKamino`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/Glyphs.kt) |
| `org.trade` / Neutral | **Neutrale Systeme & Handelskorridore** | Ausbalancierter Astrogations-Sternkompass mit Doppelbogen | Eigenständige Spielgestaltung | Frei / Projektbesitz | [`Glyphs.EmblemNeutral`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/Glyphs.kt) |

---

## 3. Einsatzorte im UI (V0.2.2)

Die neuen Embleme (`FactionEmblem`, `FactionBadge`, `OrganizationEmblem`) sind durchgängig in allen Kernansichten verankert:

- **Hauptmenü**: 8-speichiges Republik-Wappen in der oberen Ära-Leiste (`22 VSY · GALAKTISCHE REPUBLIK`) und in der Kampagnenvorschau.
- **5-Schritte-Kampagnenstart**: Fraktions-Badge im Header, individuelle Organisations-Insignien auf jeder Startrollen-Karte (`Marineoffizier`, `Flottenkommandant`, `Sektoradmiral`, `Oberbefehlshaber`) sowie in der Zusammenfassung.
- **Kommandozentrale (`Heute`) & Kopfzeile (`CampaignBar`)**: Fraktions-Medaillon neben dem Spieldatum und im Kommandanten-Banner.
- **Galaxiskarte 4.0**: Authentische Fraktions-Symbole in der Legende (`Republik`, `Neutral`, `CIS`), in der System-Vorschaukarte (`SystemPreviewOverlay`) und in jeder Zeile des Systemverzeichnisses.
- **Systemakten**: Getrennte Fraktions-Embleme für **Politischer Eigentümer** vs. **Tatsächliche Kontrolle** sowie für direkte Hyperraum-Nachbarsysteme.
- **Organisationshierarchie & Organisationsakten**: Individuelle Wappen für alle 14 Organisationen inkl. `KOMMANDO`-Kennzeichnung.
- **Flotten- & Schiffsakten**: Fraktions-Medaillon im Header, `FactionBadge` auf Schiffs-Hero-Bannern.
- **Personalakten & HoloNet**: Fraktions-Emblem im Header jeder Personalakte sowie Mini-Organisations-Wappen direkt an jedem HoloNet-Absenderporträt.
- **Universale Suche 4.0**: Live-Embleme bei allen Fraktionen, Organisationen und Systemen.

---

## 4. Lokaler Drop-in-Import eigener / lizenzierter Wappen-Dateien

Sobald lokal freigegebene transparente PNG/WebP-Wappen vorliegen, lassen sie sich ohne Quellcodeänderung über das bestehende Import-Skript einbinden:

1. Transparente 512×512 PNG/WebP-Dateien nach den IDs in `app/src/main/assets/art/manifest.json` benennen (z. B. `org.republic.emblem.png`, `org.navy.emblem.png`, `org.confederacy.emblem.png`).
2. Import ausführen:
   ```bash
   python3 scripts/import_art_pack.py --input /pfad/zu/wappen --license "Lokale Nutzung / Rechte geklärt"
   python3 scripts/verify_assets.py
   ```
3. [`OrganizationEmblem`](../app/src/main/kotlin/ascendancy/app/ui/IdentityArtwork.kt) und [`FactionEmblem`](../app/src/main/kotlin/ascendancy/app/ui/IdentityArtwork.kt) prüfen zuerst `ArtCatalog.resolveOrganization(..., variant = "emblem")` und rendern die importierten WebP-Wappen sofort automatisch.
