# Character Art Bible — STAR WARS: REPUBLIC ASCENDANCY (V0.2.1)

Stand: 2026-12-14 | Gültig für externe ChatGPT-Grafikproduktion & Zero-Code-Change-Import (`scripts/import_art_pack.py`)

## 1. Visuelle Leitlinie (Filmische Klonkriegsära · 22 VSY)

- **Look & Beleuchtung**: Photorealistischer Kinofilm-Stil (entsprechend Live-Action-Klonkriegsära), natürliche Hauttexturen mit feinen Poren, realistische Haare und Augenreflexionen, filmisches Drei-Punkt-Licht mit kühler Key-Beleuchtung und leichtem Rim-Light. Kein glatter KI-Plastik-Look, keine Comic-/Anime-Stilisierung, keine Bildtexte oder Wasserzeichen.
- **Hintergrund**: Ruhiger, leicht unscharfer atmosphärischer Hintergrund (dunkle Venator-Brücke, Senats-Korridor, Orbitalwerft-Aussicht oder neutrales dunkles Schieferblau `#0E1522`), sodass runde Avatar-Zuschnitte und Aktenköpfe stets hohen Kontrast behalten.
- **Uniformen & Abzeichen**:
  - **Republic Navy**: Dunkelolivgraue bis anthrazitfarbene Offiziersuniformen der Galaktischen Republik (22 VSY), metallische Rangplakette links auf der Brust, sauberer Stehkragen.
  - **Grand Army / Kamino**: Taktische Ausbilder- oder Offiziersuniformen mit dezenter karminroter Akzentuierung.
  - **Senat / Zivildienst / HoloNet**: Elegante, seriöse republikanische Diplomaten- oder Korrespondentenkleidung (Cremeweiß, Tiefblau, gedecktes Gold).
  - **Kuat Drive Yards / Wirtschaft**: Technisch-industrielle Direktorenkleidung in Anthrazit/Bronze.
  - **Neutral / Korridoraufsicht**: Praktische zivile Raumfahrt- oder Stationsleitungskleidung.
  - **KUS / Separatisten**: Kühle, geometrische Konzern- und Delegiertenroben (Stahlblau, Silber, Dunkelrot).
- **Kanon-Grenze**: Bekannte Figuren orientieren sich ausschließlich an der Klonkriegsära (22 VSY) und real im `WorldState` existierenden Personen (derzeit ausschließlich **Mon Mothma**, `person.mon-mothma`, `knownCharacter = true`). Keine zusätzlichen kanonischen Figuren durch Grafiken vortäuschen.
- **Rechtehinweis**: Keine realen Schauspielerfotos oder unverifizierten Fremdassets. Vor öffentlicher oder kommerzieller Veröffentlichung ist eine eigenständige Star-Wars-IP- und Nutzungsrechtsprüfung zwingend erforderlich.

## 2. Technische Spezifikationen & Zielverzeichnisse

| Variante | Dateiname-Schema (Inbox) | Laufzeit-Zielpfad | Auflösung | Seitenverhältnis | Format |
|---|---|---|---|---|---|
| **Thumbnail / Akten-Avatar** | `<asset-id>.png` oder `<asset-id>-thumbnail.png` | `app/src/main/assets/art/portraits/<slug>-thumbnail.webp` | **512 × 512 px** (mind. 512 px nativ, empfohlen 1024 × 1024 px) | 1:1 | WebP (RGB, Q86–90, EXIF entfernt) |
| **Hero-Porträt (optional)** | `<asset-id>-hero.png` | `app/src/main/assets/art/portraits/<slug>-hero.webp` | **768 × 1024 px** (mind. 512 px kurze Seite) | 3:4 | WebP (RGB, Q86–90, EXIF entfernt) |
| **Generischer NPC-Pool** | `portrait.pool.<track>.<gender>.<nn>.png` | `app/src/main/assets/art/portraits/pool/<track>.<gender>.<nn>-thumbnail.webp` | **512 × 512 px** (empfohlen 1024 × 1024 px nativ) | 1:1 | WebP (RGB, Q86–90) |

> **Zero-Code-Change-Integration**: `ArtCatalog.resolvePortrait()` erkennt automatisch jede über `scripts/import_art_pack.py` importierte Datei. Bei fehlender `hero`-Variante nutzt die Personalakte automatisch `thumbnail` und umgekehrt.

## 3. Benannte Charaktere im aktuellen WorldState (16 Personen)

Alle Angaben stammen exakt aus `OpeningScenario.kt` und `SocietyScenario.kt` (Stand V0.2.0 / V0.2.1):

| Prio | Asset-ID | Dateiname (Inbox) | Name | Alter | Pronomen | Herkunft | Fraktion | Dienstposten / Rolle | Visuelle Anforderungen |
|---|---|---|---|---:|---|---|---|---|---|
| **P1** | `portrait.vey` | `portrait.vey.png` | **Ilyra Vey** | 42 | sie/ihr | Kuat | Republik | Kommandantin · RS Vigilanz | Souveräne Republic-Navy-Kapitänin, dunkelgraue Flottenuniform, metallische Rangplakette, fokussierter Blick auf Venator-Brücke. |
| **P1** | `portrait.tal` | `portrait.tal.png` | **Dara Tal** | 51 | sie/ihr | Kuat | Republik | Werftleitung · Kuat (KDY) | Erfahrene Werftdirektorin, silbergraue Strähnen, dunkle technische Direktorenkleidung mit dezenten KDY-Bronze-Akzenten, Orbitalwerft im Unschärfe-Hintergrund. |
| **P1** | `portrait.keth` | `portrait.keth.png` | **Arun Keth** | 57 | er/ihm | Anaxes | Republik | Sektoradmiral | Ergrauter republikanischer Flaggoffizier, hohe Admiral-Rangplakette, markante Gesichtszüge, ruhige Autorität vor Sternenkarten-Hintergrund. |
| **P1** | `portrait.supreme` | `portrait.supreme.png` | **Selan Voss** | 55 | they/them | Coruscant | Republik | Oberbefehl | Androgyne, würdevolle Führungspersönlichkeit des Oberkommandos, dunkle Zeremonial-/Kommandouniform mit Gold-Akzenten, Oberkommando-Zentrale. |
| **P1** | `portrait.mon-mothma` | `portrait.mon-mothma.png` | **Mon Mothma** *(Kanon)* | 26 | sie/ihr | Chandrila | Republik | Senatorin für Chandrila | Junge chandrilaanische Senatorin (22 VSY), kurz geschnittenes kupferrotes Haar, schlichte weiße Senatsrobe mit dezentem Kragen, Coruscant-Senatslicht. |
| **P1** | `portrait.bex` | `portrait.bex.png` | **Nolan Bex** | 47 | er/ihm | Vulpter | Neutral | Korridoraufsicht | Wettergegerbter ziviler Stations- und Korridorleiter, funktionale dunkelgraue Jacke, ernster Blick, leicht bernsteinfarbenes Stationslicht. |
| **P1** | `portrait.oss` | `portrait.oss.png` | **Mira Oss** | 44 | sie/ihr | Naboo | Republik | Verbindungsoffizierin | Diplomatisch-militärische Offizierin aus Naboo, gepflegte Navy-Verbindungsuniform, ruhiger aufmerksamer Ausdruck. |
| **P1** | `portrait.sarn` | `portrait.sarn.png` | **Sela Sarn** | 32 | sie/ihr | Coruscant | Republik | HoloNet-Korrespondentin | Professionelle republikanische Nachrichtenkorrespondentin, moderne schlichte zivile Kleidung in Dunkelblau/Anthrazit, Coruscant-Abendlicht. |
| **P2** | `portrait.sen` | `portrait.sen.png` | **Tavian Sen** | 36 | er/ihm | Anaxes | Republik | Kommandant · RS Lanze | Disziplinierter junger Kreuzerkommandant (Arquitens), Anaxes-Militärtradition, Navy-Uniform. |
| **P2** | `portrait.mere` | `portrait.mere.png` | **Neris Mere** | 34 | sie/ihr | Corellia | Republik | Kommandantin · RS Meridian | Entschlossene corellianische Fregattenkommandantin (Pelta), pragmatische Ausstrahlung, Navy-Uniform. |
| **P2** | `portrait.rin` | `portrait.rin.png` | **Vel Rin** | 39 | er/ihm | Coruscant | Republik | Flottenlogistik / Navy-Stab | Präziser Stabsoffizier der Flottenlogistik, ruhige analytische Mimik, Navy-Uniform. |
| **P2** | `portrait.patrol` | `portrait.patrol.png` | **Jessa Neral** | 41 | sie/ihr | Corellia | Republik | Patrouillenkommando | Erfahrene Verbandsführerin der Kernpatrouille, selbstsichere Haltung, Navy-Uniform. |
| **P2** | `portrait.reserve` | `portrait.reserve.png` | **Oren Dar** | 43 | er/ihm | Kuat | Republik | Flottenstab | Strategischer Stabsoffizier im Sektorkommando, sachlicher Blick, Navy-Uniform. |
| **P2** | `portrait.thae` | `portrait.thae.png` | **Levia Thae** | 31 | sie/ihr | Bothawui | Neutral | Relaisbetrieb | Kompetente Kommunikations- und Relaisleiterin, neutrale technische Uniform, kühles blaues Konsolenlicht. |
| **P2** | `portrait.orr` | `portrait.orr.png` | **Caro Orr** | 48 | er/ihm | Muunilinst | KUS | Handelsdelegierter | Kühle, kalkulierende Finanz- und Handelsfigur der Separatisten, dunkle hochgeschlossene Delegiertenrobe. |
| **P2** | `portrait.vekk` | `portrait.vekk.png` | **Shev Vekk** | 46 | er/ihm | Geonosis | KUS | Industrielogistik | Technokratischer KUS-Industrielogistiker, sachliche dunkle Uniform mit stahlblauen/roten Akzenten. |

## 4. Deterministischer Portrait-Pool für 120 Hintergrund-NPCs (`person.roster-1` … `person.roster-120`)

Hintergrund-NPCs erhalten über `ArtCatalog.resolvePortrait()` eine **dauerhafte, per FNV-1a-Hash gebundene Zuordnung** nach Fraktion, Laufbahn (`navy`, `army`, `civil`, `cis`) und Geschlecht (`female`, `male`, `neutral`). Ein Gesicht wechselt nie beim erneuten Öffnen einer Akte. Sobald die folgenden Pool-Bilder importiert werden, erhalten alle 120 Roster-NPCs sofort konsistente Gesichter:

| Prio | Asset-ID | Dateiname (Inbox) | Zielgruppe | Zielverzeichnis |
|---|---|---|---|---|
| **P2** | `portrait.pool.navy.female.01` … `.03` | `portrait.pool.navy.female.01.png` (bis `.03.png`) | Republic Navy Offizierinnen (unterschiedliche Altersgruppen 26–48) | `app/src/main/assets/art/portraits/pool/` |
| **P2** | `portrait.pool.navy.male.01` … `.03` | `portrait.pool.navy.male.01.png` (bis `.03.png`) | Republic Navy Offiziere (unterschiedliche Altersgruppen 28–52) | `app/src/main/assets/art/portraits/pool/` |
| **P2** | `portrait.pool.army.female.01` | `portrait.pool.army.female.01.png` | GAR / Kamino Ausbilderin & Stab | `app/src/main/assets/art/portraits/pool/` |
| **P2** | `portrait.pool.army.male.01` | `portrait.pool.army.male.01.png` | GAR / Taktikoffizier | `app/src/main/assets/art/portraits/pool/` |
| **P2** | `portrait.pool.civil.female.01` | `portrait.pool.civil.female.01.png` | Zivildienst / Senat / KDY (weiblich) | `app/src/main/assets/art/portraits/pool/` |
| **P2** | `portrait.pool.civil.male.01` | `portrait.pool.civil.male.01.png` | Zivildienst / Senat / KDY (männlich) | `app/src/main/assets/art/portraits/pool/` |
| **P2** | `portrait.pool.cis.female.01` | `portrait.pool.cis.female.01.png` | KUS / Techno-Union (weiblich) | `app/src/main/assets/art/portraits/pool/` |
| **P2** | `portrait.pool.cis.male.01` | `portrait.pool.cis.male.01.png` | KUS / Techno-Union (männlich) | `app/src/main/assets/art/portraits/pool/` |

> Erweiterbar auf beliebige Anzahl (`.04`, `.05`, …) ohne jede Codeänderung: `ArtCatalog.idsWithPrefix()` erkennt neue Pool-Nummern automatisch.
