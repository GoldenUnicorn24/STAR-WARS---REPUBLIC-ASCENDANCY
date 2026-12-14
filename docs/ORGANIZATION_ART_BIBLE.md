# Organization Art Bible — STAR WARS: REPUBLIC ASCENDANCY (V0.2.1)

Stand: 2026-12-14 | Gültig für alle 14 Organisationen im WorldState sowie Spielereigengründungen (`org.pool.*`)

## 1. Gestaltungsprinzipien

- **Keine simplen Buchstabenlogos**: Jede Organisation besitzt eine unverwechselbare visuelle Identität aus hochwertigem, freigestelltem Metall-/Heraldik-Wappen (`emblem`), organisationsspezifischer Akzentfarbe (in `IdentityArtwork.kt` hinterlegt) und optionalem cinematischem Führungsbanner (`hero`).
- **Stil für Wappen (`emblem`)**: Präzise gerenderte, leicht metallisch gebürstete Insignien (Titan, mattes Silber, Republik-Blau, Karminrot oder KDY-Bronze) auf **vollständig transparentem Hintergrund (Alpha)**, zentriert mit 12 % Schutzrand, lesbar sowohl bei 34 dp in der Organisationshierarchie als auch bei 56 dp im Aktenkopf.
- **Stil für Banner (`hero`)**: Atmosphärische Architektur- oder Kommando-Aufnahme (16:9, mindestens 1600 × 900 px) mit ruhiger dunkler unterer Bildhälfte für hohe Textlesbarkeit im RepublicOS-Scrim.
- **Zero-Code-Change-Integration**: `OrganizationEmblem` und `OrganizationBanner` laden importierte WebPs automatisch über `ArtCatalog.resolveOrganization()`. Bis zum Import zeigen alle Organisationen farblich und ikonographisch getrennte RepublicOS-Siegel.

## 2. Technische Spezifikationen

| Variante | Dateiname-Schema (Inbox) | Laufzeit-Zielpfad | Auflösung | Seitenverhältnis | Transparenz |
|---|---|---|---|---|---|
| **Wappen (`emblem`)** | `<asset-id>-emblem.png` | `app/src/main/assets/art/organizations/<slug>-emblem.webp` | **512 × 512 px** (nativ mind. 512 px, empfohlen 1024 × 1024 px) | 1:1 | **Ja (RGBA)** |
| **Banner (`hero`)** | `<asset-id>-hero.png` | `app/src/main/assets/art/organizations/<slug>-hero.webp` | **1600 × 900 px** (nativ mind. 1280 × 720 px) | 16:9 | Nein (RGB) |

## 3. Vollständige Organisationsliste (14 Organisationen + Eigengründungs-Pool)

| Prio | Asset-ID | Dateinamen (Inbox) | Organisation | Varianten | Akzentfarbe (UI) | Visuelle Anforderungen |
|---|---|---|---|---|---|---|
| **P1** | `org.republic` | `org.republic-emblem.png`, `org.republic-hero.png` | **Galaktische Republik** | `emblem`, `hero` | `#79A9E9` | Achtspeichiges republikanisches Hoheitswappen in gebürstetem Titan/Silber; Hero: Galaktischer Senat Coruscant im Abendlicht. |
| **P1** | `org.high-command` | `org.high-command-emblem.png`, `org.high-command-hero.png` | **Republikanisches Oberkommando** | `emblem`, `hero` | `#E6C27A` | Republikanisches Wappen mit vergoldetem Kommandokranz; Hero: Strategische Kommandozentrale auf Coruscant mit Holotisch. |
| **P1** | `org.navy` | `org.navy-emblem.png`, `org.navy-hero.png` | **Republic Navy** | `emblem`, `hero` | `#79A9E9` | Flotteninsignie mit stilisiertem Sternenrad und Flügeln in Stahlblau/Silber; Hero: Venator-Verband im hohen Orbit. |
| **P1** | `org.gar` | `org.gar-emblem.png`, `org.gar-hero.png` | **Grand Army of the Republic** | `emblem`, `hero` | `#D97078` | Republikanisches Armee-Wappen mit Karminrot-Akzent und Schildform; Hero: Aufmarschplattform mit Acclamator-Transportern. |
| **P1** | `org.jedi` | `org.jedi-emblem.png`, `org.jedi-hero.png` | **Jedi-Orden** | `emblem`, `hero` | `#8FD2B1` | Geflügeltes Ordens-Emblem in mattem Silber/Smaragd; Hero: Jedi-Tempel auf Coruscant in ruhiger Dämmerung. |
| **P1** | `org.intelligence` | `org.intelligence-emblem.png` | **Republikanischer Nachrichtendienst** | `emblem` | `#93A8E8` | Geometrisches Sensor-/Auge-Insignium in kühlem Schieferblau und Silber. |
| **P1** | `org.kdy` | `org.kdy-emblem.png`, `org.kdy-hero.png` | **Kuat Drive Yards** | `emblem`, `hero` | `#F1BC80` | Industrielles Orbitalring-Emblem in Bronze und Anthrazit; Hero: Kuat-Orbitalwerftring mit Schiff im Trockendock. |
| **P1** | `org.confederacy` | `org.confederacy-emblem.png`, `org.confederacy-hero.png` | **Konföderation unabhängiger Systeme** | `emblem`, `hero` | `#F2A2A2` | Sechseckiges KUS-Separatistenwappen in kaltem Stahl und dunklem Rot; Hero: Separatistische Flotte im tiefen Raum. |
| **P1** | `org.first` | `org.first-emblem.png` | **1. Einsatzverband** | `emblem` | `#79A9E9` | Taktisches Verbandsabzeichen der Republic Navy (Keil-Silhouette + „I“-Markierung, Republik-Blau & Karmin). |
| **P2** | `org.sector-command` | `org.sector-command-emblem.png` | **Sektorkommando Kernkorridor** | `emblem` | `#79A9E9` | Sektor-Kommandoabzeichen mit Kernwelten-Kompassring und Navy-Stern. |
| **P2** | `org.patrol` | `org.patrol-emblem.png` | **Kernpatrouille** | `emblem` | `#79A9E9` | Kompaktes Aufklärungs- und Geleitschutz-Wappen (Pfeilspitze im Schutzschild). |
| **P2** | `org.kamino-training` | `org.kamino-training-emblem.png` | **Ausbildungskommando Kamino** | `emblem` | `#D97078` | Kaminoanisch inspiriertes Ausbildungsabzeichen in Weiß, Silber und Karminrot. |
| **P2** | `org.techno-union` | `org.techno-union-emblem.png` | **Techno-Union** | `emblem` | `#C5A3E8` | Technisch-geometrisches Konzernemblem in Chrom und kühlem Violett-Silber. |
| **P2** | `org.trade` | `org.trade-emblem.png` | **Korridoraufsicht Vulpter** | `emblem` | `#CBBCA7` | Neutrales Handels- und Navigationswappen in Sandgold und Anthrazit. |
| **P2** | `org.pool.01` … `.02` | `org.pool.01-emblem.png`, `org.pool.02-emblem.png` | **Spieler-Eigengründungen (Pool)** | `emblem` | Dynamisch | Neutrale, hochwertige republikanische/zivile Kommandowappen ohne Text für neu gegründete Organisationen (`org.custom.*`). |
