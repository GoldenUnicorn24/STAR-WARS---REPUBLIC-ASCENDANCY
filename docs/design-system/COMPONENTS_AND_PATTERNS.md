# RepublicOS 7 — Komponenten, Screen-Archetypen & Anti-Patterns

---

## 1. Kernkomponenten (`core/designsystem`)

| Komponente | Datei | Wann verwenden | Wann NICHT verwenden |
| --- | --- | --- | --- |
| `Stage` | `RepublicOS7.kt` | Eröffnung jeder Hauptansicht und Akte (Ort, Figur, Schiff, Flotte, Bericht) | Nicht für Unterabschnitte innerhalb einer Seite |
| `RepublicSectionHeader` + `SectionMark` | `RepublicOS.kt` / `RepublicOS7.kt` | Beginn jedes logischen Abschnitts (mit Messingstrich und optionaler Kleinzeile) | Nicht doppelt verschachteln; keine englischen Titel |
| `Overline` | `RepublicOS7.kt` | Einzige Stelle für Großbuchstaben (Systemname, Datum, Kategorie) | Nicht für ganze Sätze |
| `Instruments` / `KeyFigures` | `RepublicOS7.kt` / `RepublicOS.kt` | 2–4 Kennzahlen nebeneinander **ohne** Kästen, mit feinen vertikalen Trennstrichen | Nicht durch 4 einzelne umrahmte Mini-Karten ersetzen |
| `Gauge` / `GaugeLine` | `RepublicOS7.kt` | Zustand, Bereitschaft, Moral, Gesundheit, Vorrat mit Wort + Zahl + feiner Linie | Nicht in verschachtelte Mini-Rahmen stecken |
| `RepublicPanel` / `Modifier.plate()` | `RepublicOS.kt` / `RepublicOS7.kt` | Ruhige Gruppierung zusammengehöriger Daten oder eines Formulars | **Nie** eine Karte in einer Karte; **nie** eine Karte nur um einen einzelnen Button |
| `PremiumPrimaryButton` | `PremiumControls.kt` | **Genau eine** Hauptaktion je Ansicht oder Formular | Niemals 2+ gefüllte Hauptknöpfe direkt nebeneinander |
| `PremiumSecondaryButton` | `PremiumControls.kt` | Sekundäre Aktionen, Auswahl, Filter | Nicht für destruktive Befehle wie *Auflösen* oder *Entfernen* |
| `PremiumDestructiveButton` | `PremiumControls.kt` | Unumkehrbare / destruktive Aktionen (*Auflösen*, *Entfernen*) | Nicht ohne Bestätigung bei Daten- oder Verbandsverlust |
| `FleetBanner` | `RepublicOS7.kt` | Einsatzverband / Flotte mit Bild, Ort, Status und 3 kompakten Balken | — |
| `Focus` (1.1.0) | `Frames.kt` | Die **eine** Sache, um die es auf einer Seite geht: Bild bis zum Rand, leichte Überschrift, ein gefüllter Knopf. Das Bild nimmt höchstens ein Drittel des Bildschirms. Was oben im Bild steht, liegt nie unter der Überschrift | Nur einmal je Seite |
| `Waiting` (1.1.0) | `Frames.kt` | Was hinter der Hauptsache wartet, nur mit einem Strich in der Farbe seiner Bedeutung | Nicht für Listen |
| `DayLine` / `Slot` (1.1.0) | `Frames.kt` | Zeitlicher Ablauf: Uhrzeit links, Linie, Sache rechts. Tag, Vorschau des ersten Tages, Bauaufträge, Chronik | Nicht für Dinge ohne Zeit |
| `Deeds` (1.1.0) | `Frames.kt` | Bis zu vier häufige Wege gleich unter der Hauptsache, ab Schrift 145 % zwei je Reihe | Kein Ersatz für die Hauptaktion |
| `Word` (1.1.0) | `Frames.kt` | Ein Zustand als Wort mit fünf Strichen (Vertrauen, Klassenvergleich). Die Zahl bleibt in der Simulation | Nicht für Vorräte und Geld, dort zählt die Zahl |
| `Path` (1.1.0) | `Frames.kt` | Eine Wahl, von der der Rest der Seite abhängt. Nur die gewählte zeigt ihr Bild | Nicht für Filter, dafür `FilterLine` |
| `Presence` (1.1.0) | `Frames.kt` | Kleiner Punkt und Wort: was jemand gerade tut | — |
| `Cover` & `Story` | `RepublicOS7.kt` | HoloNet-Aufmacher und Nachrichtenmeldungen | — |

---

## 2. Vier Design-Säulen für ASCENDANCY

1. **Apple-artige Klarheit (kein iOS-Klon):** Große typografische Ruhe, klare Abstände, eine Hauptaktion pro Bildschirm, sofort lesbare Hierarchie ohne Deko-Rauschen.
2. **Authentische Star-Wars-Atmosphäre:** Graphit und Sand, warmes Messing (`Republic.Metal`), geschnittene `PlateShape`-Kanten, echte Planeten- und Flotten-Backdrops.
3. **Star-Citizen-inspirierte Kommandodisziplin (ohne Neon-Kitsch):** Präzise Instrumentenzeilen (`Instruments`, `GaugeLine`), tabellarische Zahlen, klare Statusmarken und direkte operative Befehle ohne überladene Glow-Filter.
4. **Mass-Effect-Niveau für Charaktere & Begleiter:** Personalakten öffnen mit Präsenz (Porträt/Rangring, Herkunft, Fraktion, Charakterbeschreibung), zeigen Befinden ruhig als offene Instrumente statt Datenkästen, trennen Dienststatus/Mentorat klar von freiwilligen persönlichen Begegnungen und machen Beziehungen greifbar.

---

## 3. Verbindliche Anti-Patterns (strikt verboten)

| Anti-Pattern | Beispiel aus dem Audit | Korrekte RepublicOS-7-Lösung |
| --- | --- | --- |
| **Box-in-Box (Karte in Karte)** | `MilitaryCommandPanel`: Umrahmte Karte um einen einzigen umrahmten Knopf (*Station & Schilde instand setzen*); 4 umrahmte Mini-Kästen für *Gesundheit / Moral / Stress / Zufriedenheit* in `PersonalViews`. | Eine ruhige Oberfläche mit feinen `HorizontalDivider(color = Republic.Hairline)`-Trennlinien oder offene `Gauge`-Zeilen direkt im 2×2-Raster ohne Einzelkästen. |
| **Formbruch (Pill-Bubbles in Plate-Karten)** | `LivingCompanionsPanel`: Runde `CircleShape`-Pillen für Trainingsfokus innerhalb einer abgeschrägten `PlateShape`-Karte. | Einheitliche `PlateShape(cut = 6.dp, radius = 4.dp)`-Auswahlchips mit `48.dp` Mindesthöhe und klarer Akzent-Umrandung. |
| **Undifferenzierte destruktive Aktionen** | `TaskForcePanel`: *Auflösen* sah im 2×2-Raster identisch aus wie *Umbenennen* und *Unterstellen*. | Destruktive Aktion klar mit `Republic.Red`-Ton / `PremiumDestructiveButton` absetzen und räumlich vom Bearbeiten trennen. |
| **Englische Überschriften in deutscher UI** | `MilitaryCommandPanel`: `"Military Command"` neben deutschen Begriffen. | Konsequent Deutsch: `"Militärisches Kommando"`. |
| **ASCII-Pfeile & Roh-Syntax** | `LivingCompanionsPanel`: `"Meisterin Sera Lin -> Kira Sol"`. | Typografisch korrekt: `"Meisterin Sera Lin → Kira Sol"`. |
| **Sub-12sp-Mikroschrift** | `GalaxyView` (`10.sp`), `BattleCanvas` (`11.sp`), `GroundCanvas` (`11.sp`). | Mindestgröße `12.sp` für alle sichtbaren Beschriftungen. |
| **Generisches KI-Dashboard** | Gleichrangige 30-Karten-Raster, bunte Verlaufs-Badges, Neon-Glows, Emojis als Icons. | Kontextabhängige Module, ein Akzent, ein Metall, Vektor-`Glyphs`. |
