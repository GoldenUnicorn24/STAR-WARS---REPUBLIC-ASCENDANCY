# Master-Asset-Bedarfsliste (ChatGPT-Grafikproduktion)

Stand: 2026-12-14 | Version 0.2.1 (`antigravity/v0.2.1-republic-identity`)

> **Stand 0.8.0 · Porträts bekannter Figuren (BLOCKED, Freigabe fehlt).** Benötigt werden 24 Bilder, quadratisch, mindestens 512 × 512, Kopf und Schultern, dunkler Hintergrund, nur eigene oder ausdrücklich freigegebene Bilder. Dateiname `portrait.canon.<Kürzel>.png`, Einbau wie unten mit `scripts/import_art_pack.py`, danach das Kürzel in `PortraitAssignments.kt` freischalten. Kürzel: `obi-wan`, `anakin`, `ahsoka`, `yoda`, `mace-windu`, `plo-koon`, `kit-fisto`, `shaak-ti`, `luminara-unduli`, `barriss-offee`, `aayla-secura`, `jocasta-nu`, `rex`, `cody`, `wolffe`, `yularen`, `padme`, `bail-organa`, `palpatine`, `dooku`, `grievous`, `nute-gunray`, `poggle-the-lesser`, `wat-tambor`. Bis dahin zeigen diese Figuren Initialen.

Diese Liste fasst **sämtliche extern zu produzierenden Grafiken** (Charakterporträts, Portrait-Pool, Organisationswappen & Banner, Prioritäts-Planeten sowie V0.3-Militäreinheiten) in einem einheitlichen Format für den **Zero-Code-Change-Import** zusammen.

## 1. Ein-Befehl-Import ohne Quellcodeänderungen

1. Lege die von ChatGPT erzeugten PNG/JPG/WebP-Dateien mit den untenstehenden **exakten Dateinamen** in einen lokalen Ordner (z. B. `./incoming-art/`).
2. Prüfe Dateinamen und Mindestauflösungen im Trockenlauf:
   ```bash
   python3 scripts/import_art_pack.py --inbox ./incoming-art --dry-run
   ```
3. Importiere, konvertiere nach WebP, aktualisiere `app/src/main/assets/art/manifest.json`, erzeuge einen Kontaktbogen und verifiziere alle Prüfsummen automatisch:
   ```bash
   python3 scripts/import_art_pack.py \
     --inbox ./incoming-art \
     --review \
     --contact-sheet docs/qa/v0.2.1/import-contact-sheet.png
   ```
4. **Keine Kotlin-Änderung erforderlich**:
   - **Charakterporträts** (`portrait.<slug>`) und **NPC-Pool** (`portrait.pool.<track>.<gender>.<nn>`) werden automatisch von `ArtCatalog.resolvePortrait()` aufgelöst.
   - **Organisationswappen & Banner** (`org.<slug>`) werden automatisch von `OrganizationEmblem` und `OrganizationBanner` geladen.
   - **Planeten** (`system.<slug>`) erscheinen automatisch in Systemakten, Galaxisverzeichnis und Startauswahl.
   - **Schiffe & Einheiten** (`ship.*`, `unit.*`) sind bereits im `manifest.json` vorregistriert.

---

## 2. Priorität 1 — Sofortiger Maximalgewinn für V0.2.1 (22 Assets)

### 2.1 Kern-Charaktere (8 Porträts · 1:1 · min. 1024×1024 nativ -> 512×512 WebP)
Zielverzeichnis: `app/src/main/assets/art/portraits/`

| Dateiname (Inbox) | Asset-ID | Variante | Charakterdaten & Visuelle Vorgabe |
|---|---|---|---|
| `portrait.vey.png` | `portrait.vey` | `thumbnail` | **Ilyra Vey**, 42, sie/ihr, Kuat, Republik — Kommandantin RS Vigilanz; Navy-Offiziersuniform, Venator-Brücke. |
| `portrait.tal.png` | `portrait.tal` | `thumbnail` | **Dara Tal**, 51, sie/ihr, Kuat, Republik — Werftleitung KDY; graue Strähnen, Direktorenkleidung, Orbitalwerft. |
| `portrait.keth.png` | `portrait.keth` | `thumbnail` | **Arun Keth**, 57, er/ihm, Anaxes, Republik — Sektoradmiral; ergrauter Flaggoffizier, hohe Rangplakette. |
| `portrait.supreme.png` | `portrait.supreme` | `thumbnail` | **Selan Voss**, 55, they/them, Coruscant, Republik — Oberbefehl; androgyne Führungspersönlichkeit, Oberkommando-Uniform. |
| `portrait.mon-mothma.png` | `portrait.mon-mothma` | `thumbnail` | **Mon Mothma** *(Kanon)*, 26, sie/ihr, Chandrila, Republik — Senatorin (22 VSY); rotes Haar, schlichte weiße Senatsrobe. |
| `portrait.bex.png` | `portrait.bex` | `thumbnail` | **Nolan Bex**, 47, er/ihm, Vulpter, Neutral — Korridoraufsicht; zivile Stationsjacke, ernster Blick. |
| `portrait.oss.png` | `portrait.oss` | `thumbnail` | **Mira Oss**, 44, sie/ihr, Naboo, Republik — Verbindungsoffizierin; gepflegte Navy-Verbindungsuniform. |
| `portrait.sarn.png` | `portrait.sarn` | `thumbnail` | **Sela Sarn**, 32, sie/ihr, Coruscant, Republik — HoloNet-Korrespondentin; zivile dunkelblaue Garderobe. |

### 2.2 Kern-Organisationswappen (9 Wappen · 1:1 · RGBA transparent · min. 1024×1024 nativ -> 512×512 WebP)
Zielverzeichnis: `app/src/main/assets/art/organizations/`

| Dateiname (Inbox) | Asset-ID | Variante | Organisation & Motiv |
|---|---|---|---|
| `org.republic-emblem.png` | `org.republic` | `emblem` | Galaktische Republik — achtspeichiges Hoheitswappen in gebürstetem Titan/Silber, freigestellt. |
| `org.high-command-emblem.png` | `org.high-command` | `emblem` | Republikanisches Oberkommando — Hoheitswappen mit vergoldetem Kommandokranz, freigestellt. |
| `org.navy-emblem.png` | `org.navy` | `emblem` | Republic Navy — Flotteninsignie in Stahlblau & Silber, freigestellt. |
| `org.gar-emblem.png` | `org.gar` | `emblem` | Grand Army of the Republic — Armeeschild mit Karminrot-Akzent, freigestellt. |
| `org.jedi-emblem.png` | `org.jedi` | `emblem` | Jedi-Orden — geflügeltes Ordenswappen in Silber/Smaragd, freigestellt. |
| `org.intelligence-emblem.png` | `org.intelligence` | `emblem` | Republikanischer Nachrichtendienst — Sensor-/Auge-Insignium in Schieferblau, freigestellt. |
| `org.kdy-emblem.png` | `org.kdy` | `emblem` | Kuat Drive Yards — Orbitalring-Emblem in Bronze/Anthrazit, freigestellt. |
| `org.confederacy-emblem.png` | `org.confederacy` | `emblem` | Konföderation unabhängiger Systeme — sechseckiges KUS-Wappen in Stahl/Dunkelrot, freigestellt. |
| `org.first-emblem.png` | `org.first` | `emblem` | 1. Einsatzverband — Flottenverbands-Wappen mit Keil-Silhouette, freigestellt. |

### 2.3 Priorität-1-Planeten (5 Orbitalrenderings · 16:9 · min. 1600×900 nativ -> 1600×900 WebP)
Zielverzeichnis: `app/src/main/assets/art/systems/`

| Dateiname (Inbox) | Asset-ID | Variante | Planet & Visuelle Charakteristik |
|---|---|---|---|
| `system.kamino-hero.png` | `system.kamino` | `hero` | **Kamino** (Wilder Raum, Republik) — Sturmozeanwelt mit dichten Gewitterwolken, silbrig-blauer Atmosphäre und angedeuteten weißen Plattformstrukturen (Tipoca City). |
| `system.anaxes-hero.png` | `system.anaxes` | `hero` | **Anaxes** (Kernwelten, Republik) — Festungswelt der Marine, grüne/felsige Kontinente, militärische Orbitalstationen im Gegenlicht. |
| `system.corellia-hero.png` | `system.corellia` | `hero` | **Corellia** (Kernwelten, Republik) — Blaue Ozeane, goldene Städte an der Nachtseite, sichtbare Werft- und Handelsverkehrsringe im Orbit. |
| `system.christophsis-hero.png` | `system.christophsis` | `hero` | **Christophsis** (Äußerer Rand, Republik) — Türkis-kristalline Welt mit leuchtenden Kristallstrukturen in der Atmosphäre. |
| `system.mandalore-hero.png` | `system.mandalore` | `hero` | **Mandalore** (Äußerer Rand, Neutral) — Karge ockerfarbene Wüstenwelt mit schimmernden kuppelförmigen Städten an der Oberfläche. |

---

## 3. Priorität 2 — Breite Abdeckung der lebendigen Galaxis (36 Assets)

### 3.1 Weitere benannte Charaktere (8 Porträts · 1:1 · 512×512 WebP)
Zielverzeichnis: `app/src/main/assets/art/portraits/`
- `portrait.sen.png` (Tavian Sen, 36, er/ihm, Anaxes, Kommandant RS Lanze)
- `portrait.mere.png` (Neris Mere, 34, sie/ihr, Corellia, Kommandantin RS Meridian)
- `portrait.rin.png` (Vel Rin, 39, er/ihm, Coruscant, Flottenlogistik)
- `portrait.patrol.png` (Jessa Neral, 41, sie/ihr, Corellia, Patrouillenkommando)
- `portrait.reserve.png` (Oren Dar, 43, er/ihm, Kuat, Flottenstab)
- `portrait.thae.png` (Levia Thae, 31, sie/ihr, Bothawui, Neutral, Relaisbetrieb)
- `portrait.orr.png` (Caro Orr, 48, er/ihm, Muunilinst, KUS, Handelsdelegierter)
- `portrait.vekk.png` (Shev Vekk, 46, er/ihm, Geonosis, KUS, Industrielogistik)

### 3.2 Generischer NPC-Portrait-Pool (12 Porträts · 1:1 · 512×512 WebP)
Zielverzeichnis: `app/src/main/assets/art/portraits/pool/`
- `portrait.pool.navy.female.01.png` bis `.03.png`
- `portrait.pool.navy.male.01.png` bis `.03.png`
- `portrait.pool.army.female.01.png`, `portrait.pool.army.male.01.png`
- `portrait.pool.civil.female.01.png`, `portrait.pool.civil.male.01.png`
- `portrait.pool.cis.female.01.png`, `portrait.pool.cis.male.01.png`

### 3.3 Verbleibende Organisationswappen & Hauptbanner (5 Wappen + 7 Banner)
Zielverzeichnis: `app/src/main/assets/art/organizations/`
- Wappen (512×512 RGBA): `org.sector-command-emblem.png`, `org.patrol-emblem.png`, `org.kamino-training-emblem.png`, `org.techno-union-emblem.png`, `org.trade-emblem.png`, `org.pool.01-emblem.png`, `org.pool.02-emblem.png`
- Banner (1600×900 RGB): `org.republic-hero.png`, `org.high-command-hero.png`, `org.navy-hero.png`, `org.gar-hero.png`, `org.jedi-hero.png`, `org.kdy-hero.png`, `org.confederacy-hero.png`

### 3.4 Priorität-2-Planeten (11 Orbitalrenderings · 16:9 · 1600×900 WebP)
Zielverzeichnis: `app/src/main/assets/art/systems/`
- `system.geonosis-hero.png` (Rote Felswüste + charakteristischer Asteroidengürtel)
- `system.mon-cala-hero.png` (Tiefblaue Ozeanwelt mit hellen Wolkenwirbeln & Orbitalwerften)
- `system.ryloth-hero.png` (Aride rotbraune Welt mit scharfer Tag-/Nachtgrenze)
- `system.kashyyyk-hero.png` (Smaragdgrüne Waldwelt mit blauen Meeren)
- `system.tatooine-hero.png` (Ockerfarbene Wüstenwelt im Licht der Zwillingssonnen)
- `system.naboo-hero.png` (Grüne Ebenen, azurblaue Ozeane, sanfte Atmosphäre)
- `system.umbara-hero.png` (Dunkle Schattenwelt mit dezentem biolumineszentem Nebelschimmer)
- `system.mygeeto-hero.png` (Eis- und Kristall-Industriewelt mit feinen Lichtadern)
- `system.ilum-hero.png` (Arktische weiße Eiswelt mit kühlem blauem Horizont)
- `system.muunilinst-hero.png` (Gemäßigte Finanzwelt mit hellen Kontinenten und klarem Orbit)
- `system.bothawui-hero.png` (Kosmopolitische Mittelrandwelt mit urbanen Lichtclustern)

---

## 4. Priorität 3 — Militär-Vorbereitung für V0.3

Vollständige Details zu allen 23 Schiffen, Jägern und Bodeneinheiten siehe [`docs/MILITARY_ASSET_HANDOVER.md`](MILITARY_ASSET_HANDOVER.md).
- **Republik**: `ship.acclamator`, `ship.consular`, `ship.cr90`, `ship.arc-170`, `ship.v-19`, `ship.v-wing`, `ship.laat-i`, `ship.laat-c`
- **Separatisten**: `ship.providence`, `ship.munificent`, `ship.recusant`, `ship.lucrehulk`, `ship.vulture`, `ship.hyena`
- **Bodeneinheiten**: `unit.at-te`, `unit.at-rt`, `unit.clone-p1`, `unit.clone-p2`, `unit.arc-trooper`, `unit.b1`, `unit.b2`, `unit.aat`, `unit.droideka`

## Offen nach 0.6.0 (BLOCKED: freigegebene Bilder fehlen)

Bis dahin zeigt das Spiel einen neutralen Platzhalter, kein fremdes Gesicht.

| Datei | Motiv | Format |
| --- | --- | --- |
| `portraits/obi-wan-hero.webp` | Jedi-Meister um 22 VSY, ruhiger Blick, helle Robe, neutraler dunkler Hintergrund | 1024×1024 |
| `portraits/anakin-hero.webp` | Junger Jedi um 22 VSY, dunkle Robe | 1024×1024 |
| `portraits/ahsoka-hero.webp` | Togruta-Padawan, 14 bis 16 Jahre, altersgerecht, Dienstkleidung | 1024×1024 |
| `portraits/rex-hero.webp` | Klon-Captain mit abgenommenem Helm, blaue Markierungen | 1024×1024 |
| `portraits/yularen-hero.webp` | Admiral in grauer Flottenuniform | 1024×1024 |
| `portraits/padme-hero.webp` | Senatorin in förmlicher Kleidung | 1024×1024 |
| `organizations/jedi-council-dispatch-hero.webp` | Leerer runder Ratssaal bei Tageslicht, ohne Personen und Schrift | 1600×900 |
| `organizations/republic-command-dispatch-hero.webp` | Leerer Lageraum des Flottenkommandos, ohne Personen und Schrift | 1600×900 |
