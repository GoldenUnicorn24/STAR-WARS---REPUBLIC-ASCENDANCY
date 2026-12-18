# RepublicOS 7 — Tokens & Grundlagen

**Quellcode der Wahrheit:** `core/designsystem/src/main/kotlin/ascendancy/designsystem/RepublicOS.kt` und `RepublicOS7.kt`.  
Kein Screen unter `app/src/main/kotlin/ascendancy/app/ui/` darf diese Werte erneut hart codieren.

---

## 1. Farbsystem & Ebenen (Dark-First Naval Slate)

RepublicOS 7 ist ein ruhiges, dienstliches Sternenterminal — tiefes Marineblau nach Graphit, warmes Messing für Rang und Abschnitte, **keine** Neon-Effekte, **keine** lila/cyanfarbenen KI-Verläufe.

### Oberflächen (von hinten nach vorn)

| Token | Hex | Rolle |
| --- | --- | --- |
| `Republic.Oled` | `#070B12` | Tiefster Grund (Karten-/Kampf-Canvas, Deck-Unterkante) |
| `Republic.Ground` | `#0B111C` | Seitenhintergrund (`Modifier.deck()`) |
| `Republic.Base` | `#111A28` | Standard-Platte (`Modifier.plate()`) |
| `Republic.Raised` | `#182436` | Gehobene Platte, aktive Felder, Hervorhebungen |
| `Republic.Elevated` | `#233247` | Höchste Ebene (Sheets, Popovers, Dialoge) |
| `Republic.Hairline` | `#202D3F` | Feine 0,75–1 dp Trennlinie |
| `Republic.Line` | `#33445C` | Strukturelle Kontur / Fokuslinie |
| `Republic.Edge` | `#3A4D68` | Beleuchtete Oberkante einer `PlateShape` |

### Text- & Statustokens (WCAG 2.2 AA verifiziert)

| Token | Hex | Bedeutung | Min. Kontrast (auf `Elevated #233247`) | Status |
| --- | --- | --- | --- | --- |
| `Republic.Paper` | `#F3F6FA` | Haupttext, Zahlen, Titel | **11,97:1** | AAA |
| `Republic.Muted` | `#AEBACB` | Sekundärtext, Erklärungen | **6,60:1** | AA / AAA |
| `Republic.Subtle` | `#8E9EB5` *(vorher `#8493AA` = 4,16:1)* | Randnotizen, Zeitstempel, Metadaten | **4,66:1** | **AA PASS** |
| `Republic.Metal` | `#CBAA78` | Messing für Rang, Amt, `SectionMark`, `Overline`. **Nie ein Zustand!** | **5,91:1** | AA |
| `Republic.Navy` | `#82B4F2` | Republik & eigene Einheiten im Gefecht | **6,03:1** | AA |
| `Republic.Mint` | `#8FD2B1` | Positiv / Einsatzbereit / In Ordnung | **7,43:1** | AAA |
| `Republic.Amber` | `#F1BC80` | Warnung / Beachten / Im Bau / Eingeschränkt | **7,56:1** | AAA |
| `Republic.Red` | `#F2A2A2` | Gefahr / Verlust / Destruktive Aktion | **6,47:1** | AA |

### Rollenabhängiger Interaktionsakzent (`Accent`)

Färbt ausschließlich bedienbare Elemente und Auswahlzustände — **niemals** Statusfarben:
- `REPUBLIC`: `#82B4F2` (Dim `#172B45`) — Republikanische Flotte, Armee, Ämter
- `SEPARATIST`: `#E3A07C` (Dim `#35231A`) — Konföderation
- `JEDI`: `#8ACDBE` (Dim `#16302D`) — Jedi-Orden ohne Militärkommando
- `CIVIL`: `#CDB98F` (Dim `#2C2719`) — Zivil, Senat, Miliz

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
