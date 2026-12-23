# RepublicOS 7 — Tokens & Grundlagen

**Quellcode der Wahrheit:** `core/designsystem/src/main/kotlin/ascendancy/designsystem/RepublicOS.kt` und `RepublicOS7.kt`.  
Kein Screen unter `app/src/main/kotlin/ascendancy/app/ui/` darf diese Werte erneut hart codieren.

---

## 1. Farbsystem & Ebenen (Graphit und Sand, seit 1.1.0)

RepublicOS 7 ist ein ruhiges, dienstliches Sternenterminal. Bis 1.0.0 war der Grund Marineblau, seit 1.1.0 ist er Graphit mit warmem Licht von rechts oben, und die Republik bedient man in Sand statt in Hellblau. Messing steht für Rang und Abschnitte, **keine** Neon-Effekte, **keine** lila/cyanfarbenen KI-Verläufe.

### Oberflächen (von hinten nach vorn)

| Token | Hex | Rolle |
| --- | --- | --- |
| `Republic.Oled` | `#0B0D10` | Tiefster Grund (Karten-/Kampf-Canvas, Deck-Unterkante) |
| `Republic.Ground` | `#101318` | Seitenhintergrund (`Modifier.deck()`) |
| `Republic.Base` | `#181C22` | Standard-Platte (`Modifier.plate()`) |
| `Republic.Raised` | `#22272F` | Gehobene Platte, aktive Felder, Hervorhebungen |
| `Republic.Elevated` | `#303741` | Höchste Ebene (Sheets, Popovers, Dialoge) |
| `Republic.Hairline` | `#272D36` | Feine 0,75–1 dp Trennlinie |
| `Republic.Line` | `#3D4550` | Strukturelle Kontur / Fokuslinie |
| `Republic.Edge` | `#48515D` | Beleuchtete Oberkante einer `PlateShape` |

### Text- & Statustokens (WCAG 2.2 AA verifiziert)

| Token | Hex | Bedeutung | Min. Kontrast (auf `Elevated #303741`) | Status |
| --- | --- | --- | --- | --- |
| `Republic.Paper` | `#F5F2EB` | Haupttext, Zahlen, Titel | **10,74:1** | AAA |
| `Republic.Muted` | `#BFC0BD` | Sekundärtext, Erklärungen | **6,57:1** | AA |
| `Republic.Subtle` | `#A0A4A6` | Randnotizen, Zeitstempel, Metadaten | **4,78:1** | AA |
| `Republic.Metal` | `#B99D74` | Messing für Rang, Amt, `SectionMark`, `Overline`. **Nie ein Zustand!** | **4,65:1** | AA |
| `Republic.Navy` | `#86B2E6` | Republik & eigene Einheiten im Gefecht | **5,45:1** | AA |
| `Republic.Mint` | `#93CFA9` | Positiv / Einsatzbereit / In Ordnung | **6,71:1** | AA |
| `Republic.Amber` | `#F29C5E` | Warnung / Beachten / Im Bau / Eingeschränkt | **5,54:1** | AA |
| `Republic.Red` | `#F2A2A2` | Gefahr / Verlust / Destruktive Aktion | **5,99:1** | AA |

### Rollenabhängiger Interaktionsakzent (`Accent`)

Färbt ausschließlich bedienbare Elemente und Auswahlzustände — **niemals** Statusfarben:
- `REPUBLIC`: `#E3BE8A` (Dim `#362B1C`) — Republikanische Flotte, Armee, Ämter
- `SEPARATIST`: `#9DBBD4` (Dim `#1F2C38`) — Konföderation
- `JEDI`: `#95CDBB` (Dim `#1B302B`) — Jedi-Orden ohne Militärkommando
- `CIVIL`: `#D3C8B3` (Dim `#2E2A22`) — Zivil, Senat, Miliz

> **Farbenblindheits-Regel:** Jeder Zustand trägt neben Farbe immer mindestens ein Wort, eine Zahl oder ein Symbol.

---

## 2. Typografie (Fira Sans + Tabular Figures)

Schriftfamilie: `RepublicFont` (Fira Sans, 5 Schnitte, SIL OFL 1.1).  
**Pflicht:** Alle Zahlenwerte verwenden `fontFeatureSettings = "tnum"` (tabellarische Ziffern).

| Material-3-Rolle | Größe / Zeilenhöhe | Schnitt | Einsatz |
| --- | --- | --- | --- |
| `displayLarge` | 46 / 48 sp | Light | Nur Hauptmenü-Titel |
| `headlineLarge` | 28 / 33 sp | SemiBold | `Stage`-Seitentitel |
| `headlineMedium` | 24 / 29 sp | SemiBold | Große Kennzahlen / Kapitel |
| `headlineSmall` | 20 / 25 sp | SemiBold | Abschnittsüberschriften (`RepublicSectionHeader`) |
| `titleLarge` | 19 / 24 sp | SemiBold | Karten- und Aktentitel |
| `titleMedium` | 16 / 22 sp | SemiBold | Zeilentitel, Primäraktion |
| `titleSmall` | 14 / 19 sp | SemiBold | Kompakte Überschriften, Tabs |
| `bodyLarge` | 16 / 24 sp | Regular | Fließtext, Berichte, Dialoge |
| `bodyMedium` | 14 / 20 sp | Regular | Standardbeschreibung, Metadaten |
| `bodySmall` | 12 / 18 sp | Regular | Hilfstext, Sperrgründe |
| `labelLarge` | 14 / 19 sp | Medium | Knöpfe, Segmente |
| `labelMedium` | 12 / 16 sp | Medium | Statusmarken, Chips |
| `labelSmall` | 12 / 15 sp *(Untergrenze!)* | Medium | `Overline` (einzige Stelle mit Großbuchstaben, `letterSpacing = 1.4.sp`) |

**Dynamic-Type-Regeln:**
- Keine Schriftgröße unter `12.sp` — auch nicht auf Karten-Clustern oder Gefechts-Overlays.
- Keine starren `Modifier.height(...)` auf texttragenden Containern; immer `heightIn(min = ...)`.
- Bei großer Schrift (1,3x+) weicht zuerst dekorativer Leerraum, niemals eine Zahl oder ein Knopf.

---

## 3. Raum, Raster & Formsprache

- **Abstandsraster:** Streng `4 / 8 / 12 / 16 / 24 dp` (`Os.xs = 4.dp`, `Os.s = 8.dp`, `Os.m = 12.dp`, `Os.l = 16.dp`, `Os.xl = 24.dp`). Keine ungeraden Off-Grid-Werte wie `3.dp`, `10.dp`, `13.dp`, `15.dp`.
- **Außenrand (Hochformat):** `Republic.Inset = 18.dp` (konsistent für alle Listen, Akten und `Stage`-Texte).
- **Eine Form (`PlateShape`):** Rechteck mit weichem 5-dp-Radius an drei Ecken und einer 12-dp-geschnittenen Ecke unten rechts.
  - `Modifier.plate()` verleiht der Platte sanftes Oberlicht und eine feine 0,75-dp-Kante.
  - `Modifier.cut(shape)` schneidet nur visuell; die Berührungsfläche bleibt rechteckig (kein verlorener Tipp auf der abgeschrägten Ecke).
  - **Verbot:** Keine runden Pill-Chips (`CircleShape`) als Standard-Auswahltasten innerhalb geschnittener `PlateShape`-Karten; für Auswahlchips wird `PlateShape(cut = 6.dp, radius = 4.dp)` oder ein klarer `4.dp`-Radius verwendet.

---

## 4. Android-Hochformat, Touch-Ergonomie & Bewegung

- **Touchflächen:** Mindestens `48.dp × 48.dp` für jede anklickbare Fläche; mindestens `8.dp` Abstand zwischen benachbarten Zielen.
- **Daumenreichweite:** Hauptnavigation liegt unten (5 klare Ziele: *Heute*, *Person*, *Galaxis*, *Kommando/Dienst*, *Kontakte*). Primäre Aktionen stehen gut erreichbar unterhalb der Information; destruktive Aktionen liegen abseits der Haupt-Tippzone und fordern Bestätigung.
- **Edge-to-Edge & Insets:** Systemleisten transparent, Inhalte respektieren `statusBarsPadding()` und `navigationBarsPadding()`.
- **Bewegung:** Dezent, 120–240 ms (`FastOutSlowInEasing`), keine Daueranimationen, kein Blockieren von Eingaben, respektiert Systemeinstellung *Animationen reduzieren* und In-App-Option. Doppelklick-Schutz: 300 ms.

---

## 5. Integration bestehender Premium-Grafiken

Das Spiel verfügt über 218+ kuratierte WebP-Assets (9 Hero-Planeten, Schiffs-Backdrops, taktische Draufsichten, Charakterporträts, Fraktionswappen).
- **Regel:** Grafiken werden über `Stage`, `PlaceBackdrop`, `ShipBackdrop` und `PersonPortrait` eingebunden — niemals ungeschützt unter weißem Text.
- **Kontrast-Schleier (`Modifier.veil()`):** Verdunkelt obere Marken und die untere Textzone weich in `Republic.Ground`, sodass der Mittelteil der Kunst ungestört atmet und Text stets ≥ 4,5:1 Kontrast behält.
- **Monogramm-Fallback:** Charaktere ohne eigenes Porträt-Asset erhalten ein ruhiges Initialen-Emblem mit feinem Messing-/Fraktionsring — niemals einen leeren grauen Platzhalter.
