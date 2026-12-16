# Taktisches 2D-Hardpoint- und Waffensystem

Quelle im Code:
- Datenmodell & Katalog: `core/model/src/main/kotlin/ascendancy/model/Weapons.kt` (`Hardpoint`, `HardpointCategory`, `MountPosition`, `TargetType`, `WarshipProfile`, `WeaponCatalog`)
- Gefechtslogik: `core/simulation/src/main/kotlin/ascendancy/simulation/BatteryEngine.kt`
- 2D-Visualisierung & Inspektor: `app/src/main/kotlin/ascendancy/app/ui/HardpointVisuals.kt`, `ShipArmament.kt`, `BattleCanvas.kt`, `TacticalScreen.kt`

Schiffsakte (Blaupause), Klassenvergleich, 2D-Taktikansicht und deterministische Gefechtssimulation greifen auf exakt dieselbe `Hardpoint`-Liste je Schiffsklasse zu.

---

## 1. Datenmodell (`Hardpoint`)

Jeder fest verbaute Geschützstand eines Schiffs oder Geschwaders wird als eigener `Hardpoint` modelliert:

| Feld | Typ | Bedeutung |
| --- | --- | --- |
| `id` | `String` | Stabile eindeutige Kennung pro Schiffsklasse (z. B. `heavy.1.port`, `pd.flank.starboard`). |
| `name` | `String` | Lesbare taktische Bezeichnung (z. B. `DBY-827 Zwillingsturm I Backbord`). |
| `weaponType` | `WeaponType` | Konkrete Waffengattung (`HEAVY_TURBOLASER`, `TURBOLASER`, `LIGHT_TURBOLASER`, `HEAVY_ION`, `ION`, `HEAVY_LASER`, `POINT_DEFENSE`, `TORPEDO`, `MISSILE`, `FIGHTER_LASER`). |
| `category` | `HardpointCategory` | Übergeordnete Kategorie für UI-Symbolik & Filter: `heavy_turbolaser`, `medium_turbolaser`, `point_defense`, `ion`, `torpedo`. |
| `mountPosition` | `MountPosition` | Strukturelle Rumpfposition: `dorsal`, `ventral`, `port`, `starboard`, `fore`, `aft`. |
| `normalizedX` / `normalizedY` | `Float` (`0.0..1.0`) | Normierte Koordinate direkt auf dem beschnittenen 2D-Draufsicht-Sprite (`0` = Backbord/Bug, `1` = Steuerbord/Heck). Alle 109 Hardpoints der 10 Schiffsklassen sind gegen die opake Alpha-Maske der `*-tactical.webp`-Sprites geprüft. |
| `arcStartDeg` / `arcEndDeg` | `Int` | Feuersektor im Uhrzeigersinn relativ zum Bug (`0°`), stets `arcEndDeg > arcStartDeg`. |
| `range` | `Int` | Effektive Reichweite in Gefechtsfeld-Einheiten. |
| `cooldown` | `Int` | Nachladezeit in Ticks (`10 Ticks = 1,0 s`). |
| `damage` | `Int` | Schaden je Projektil vor Schild-/Hüllenmodifikator, kalibriert auf die Klassenstärke (`NavalCatalog`). |
| `ammo` | `Int` | Munitionsvorrat bei 100 % Versorgung (`0` = unbegrenzte Energiewaffe). |
| `targetTypes` | `TargetType` | Verbindliche Zieldoktrin in der Gefechts-KI: `capital` (nur Großkampfschiffe), `fighter` (nur Staffeln & anfliegende Torpedos), `mixed` (Schiffe & Staffeln). |

---

## 2. Feuersektoren & Mündungsgeometrie

### Winkelkonvention
- `0°` = genau voraus (Bug)
- `+90°` = Steuerbord, `-90°` = Backbord
- `±180°` = genau achtern (Heck)

Jeder Sektor läuft im Uhrzeigersinn von `arcStartDeg` bis `arcEndDeg` mit Öffnung `arcSpanDeg = (arcEndDeg - arcStartDeg).coerceIn(1, 360)`.

```kotlin
fun bears(relativeDeg: Int): Boolean {
    if (arcSpanDeg >= 360) return true
    return Math.floorMod(relativeDeg - arcStartDeg, 360) <= arcSpanDeg
}
```

- **Wrap-Around-Sicherheit:** Auch Hecksektoren (z. B. `95°..265°`) oder Backbord-Achtern-Sektoren (`-215°..-65°`) funktionieren lückenlos über `±180°` hinweg.
- **Spiegelsymmetrie:** Über `WeaponCatalog.pair(...)` wird jeder Steuerbord-Sektor `[start, end]` exakt auf Backbord `[-end, -start]` und `(1f - x, y)` gespiegelt.
- **Sprite- & Welt-Synchronität:** Jedes `WarshipProfile` speichert das reale `aspect`-Verhältnis (`Breite / Höhe`) seines beschnittenen Top-Down-Sprites. Dadurch starten Lasersalven in `BatteryEngine` exakt an derselben Rumpfkoordinate `(along, across)`, an der der Hardpoint in der 2D-Ansicht gerendert wird.

---

## 3. Bewaffnung aller 10 Großkampfschiffsklassen

### Republikanische Flotte

| Klasse | Hardpoints | Schwere Batterien | Mittlere / Leichte Batterien | Torpedos / Ionen | Punktverteidigung | Taktisches Profil |
| --- | ---: | --- | --- | --- | --- | --- |
| **Venator** | **18** | 8× DBY-827 Zwillingstürme (4 Backbord, 4 Steuerbord auf der Brückenterrasse, Reichweite 8.500, 3,8–4,4 s) | 2× Mittlere Flankenturbolaser (vordere Rumpfflügel, 6.200) | 2× Schwere Protonentorpedowerfer (ventral am Hangar, je 32 Schuss, 9,2 s) | 6× Außenkanten-PD (Bug, Hangarflanke, Heckflügel; 52 Geschütze) | Schwerer Flottenträger & Sternenzerstörer mit mehrstufiger Flankenfeuerkraft; keine generische Mittelreihe. |
| **Acclamator** | **9** | Keine | 4× Vierlingsturbolaser an vorderen/mittleren Rumpfflanken (6.200, 3,2–3,4 s) | 2× Bug-Torpedorohre (je 24 Schuss, 8,4 s) | 3× Basis-PD (Flügelkanten + Heckbrücke; 24 Geschütze) | Deutlich reduzierter, klar erkennbarer Sturm- und Truppentransporter. |
| **Arquitens** | **8** | Keine | 4× Dorsale Zwillingsturbolaser (Bug-/Achtern-Deck, 4.800) + 2× Flanken-Vierlingslaser (2.900) | Keine | 2× Bugsporn-PD (auf geteiltem Bug, außerhalb der Mittelnut) | Schneller leichter Kreuzer mit sauberem Breitseiten-Profil. |
| **Pelta** | **5** | Keine | 2× Leichte Zwillingsturbolaser an vorderen Flanken (4.000) | Keine | 3× Abwehrlaser (Oberdeck + breite Stabilisatorflügel) | Leichte Unterstützungs- und Lazarettfregatte. |
| **Consular (Charger c70)** | **6** | Keine | 5× Leichte Zwillingsturbolaser (Bugturm, 2× Rumpf, 2× Achtern) | Keine | 1× Dorsaler 360°-Laserturm | Wendiges Eskort- und Kurierschiff mit Rundumabdeckung. |
| **CR90** | **7** | Keine | 2× H9-Zwillingsturbolaser (Dorsal & Ventral, 300°-Sektor) + 4× Seitliche Einzelturbolaser-Kuppeln | Keine | 1× Bug-Laserabwehr am Hammerkopf | Klassischer Blockadebrecher mit schwachem Hecksektor. |

### Separatistische Flotte

| Klasse | Hardpoints | Schwere Batterien | Mittlere / Leichte Batterien | Torpedos / Ionen | Punktverteidigung | Taktisches Profil |
| --- | ---: | --- | --- | --- | --- | --- |
| **Providence** | **16** | 6× Schwere Vierlingsturbolaser (3 Backbord, 3 Steuerbord, 8.330) | 2× Schwere Zwillingslaser (Nahbereichs-Flanke, 2.900) | 2× Schwere Bug-Ionenkanonen (7.500) + 2× Breitseiten-Torpedowerfer (je 44 Schuss) | 4× Ionen-Nahabwehr (Bug- & Heckflanken; fängt Torpedos ab) | Schwerer Breitseiten-Dreadnought mit starker Schildbrecher-Bugsalve. |
| **Munificent** | **11** | 2× Schwere Bugturbolaser auf den geteilten Bug-Auslegern (9.180, enger 44°-Sektor) | 4× Leichte Zwillingsturbolaser (2× Bugflügel, 2× Heckausleger — freie Gittermitte bleibt ausgespart) | 2× Schwere Bug-Ionenkanonen (7.875) | 3× PD (Brückendeck + Heckausleger) | Langstrecken-Artilleriefregatte mit gebündeltem Bugfeuer. |
| **Recusant** | **13** | 1× Schwere Bugkanone (9.010, 40°-Sektor) + 4× Vordere schwere Flankenturbolaser (7.650) | 2× Dorsale mittlere Turbolaser + 2× Zwillingslaser an Heckflügeln | Keine | 4× Dichte PD (Bugpanzerung & Triebwerksdeck; 60 Geschütze) | Aggressiver leichter Zerstörer für Vorwärtsangriffe. |
| **Lucrehulk** | **16** | Keine (Trägerdoktrin) | 8× Ring-Vierlingsturbolaser strikt auf dem äußeren Ring (7.316) + 4× Angriffslaser (Bugklauen & Heckring) | Keine | 4× PD auf Kernkugel und Heckbrücke (185 Geschütze) | Riesiger Ringträger — **keine** Hardpoints im hohlen Innenring-Spalt. |

### Staffeln (7 Typen)
Alle 7 Staffeltypen (`V-19`, `V-Wing`, `ARC-170`, `LAAT/i`, `LAAT/c`, `Vulture`, `Hyena`) nutzen dasselbe `Hardpoint`-Modell inkl. eigener `ARC-170`-Heckkanone (`120°..240°`, `TargetType.FIGHTER`) und begrenzter Torpedo-/Raketenmunition.

---

## 4. Kampfkopplung & Visuelle Sprache

- **Schwere Batterien** (`HEAVY_TURBOLASER`, goldene Raute): langsamer Feuertakt (3,8–4,6 s), hohe Durchschlagskraft, kurze dicke Star-Wars-Lasersalven mit weißem Kern und Mündungsblitz; zielen ausschließlich auf Großkampfschiffe (`CAPITAL`).
- **Mittlere/Leichte Turbolaser** (`MEDIUM_TURBOLASER`, kompakter Kupfer-Punkt): ausgewogener Feuertakt (1,3–3,4 s), `MIXED`-Zieldoktrin.
- **Punktverteidigung** (`POINT_DEFENSE`, grüner Ring): sehr schneller Feuertakt (0,7–1,0 s), kurze defensive Mikro-Salven; bekämpft gezielt feindliche Staffeln (`FIGHTER`) und fängt anfliegende Torpedos im eigenen Feuersektor ab.
- **Ionenkanonen** (`ION`, violetter Doppelring): hohe Schildwirkung (200–230 %), überlastet bei Treffern Antrieb und Feuerleitung.
- **Torpedos / Raketen** (`TORPEDO`, korallenrotes Quadrat): lange Nachladezeit (8,0–9,2 s), begrenzter Munitionsvorrat, werden gezielt bei geschwächten Schilden oder direktem Angriffsbefehl ausgelöst.
- **Interaktive Inspektion:** Ein Tipp auf einen Hardpoint (sowohl in der Schiffsakte als auch direkt auf dem gewählten Schiff in der 2D-Gefechtsansicht oder über das Hardpoint-Menü) blendet Feuersektor, Reichweitenbogen, Waffenname, Typ, Zieltyp, Munition und Live-Cooldown/Ausfallstatus ein.

---

## 5. Erweiterbarkeit für neue Schiffsklassen

Zum Hinzufügen einer neuen Schiffsklasse genügt ein Eintrag in `WeaponCatalog.ships` (`Weapons.kt`):
1. `aspect`-Wert der beschnittenen `*-tactical.webp`-Draufsicht eintragen.
2. Hardpoints per `pair(...)` (symmetrische Flanken) und `hp(...)` (Bug/Heck/Dorsal) mit normierten Koordinaten `(0..1, 0..1)` und Feuersektoren `[arcStartDeg, arcEndDeg]` definieren.
3. `HardpointSystemTest.everyShipHardpointLandsOnOpaqueHullPixels` und `WeaponRulesTest.everyClassHasAValidProfileOfItsOwn` prüfen automatisch Alpha-Maske, Symmetrie, Balance-Kalibrierung und Zielregeln.

---

## 6. Laufende Gefechte aus älteren Ständen (seit 0.3.5.1)

Format 10 gab es mit Batterien und mit Hardpoints. `HardpointMigration.kt` führt Gefechte mit alten Batterie-IDs weiter: Nachladezeiten laufen weiter, ausgefallene Waffen bleiben ausgefallen, verschossene Torpedos fehlen weiter, und fliegende Salven treffen genau einmal. Gefechte mit Hardpoints bleiben unverändert. Geprüft in `HardpointMigrationTest` und `MigrationAndRestartTest`.
