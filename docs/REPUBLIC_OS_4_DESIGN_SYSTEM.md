# RepublicOS 4.0 — Premium Design System Spezifikation (V0.2.2)

Stand: 2026-12-14 | Modul: `:core:designsystem` ([`RepublicOS.kt`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/RepublicOS.kt), [`PremiumControls.kt`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/PremiumControls.kt), [`Glyphs.kt`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/Glyphs.kt), [`MilitaryPrep.kt`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/MilitaryPrep.kt))

---

## 1. Designphilosophie

RepublicOS 4.0 kombiniert OLED-Tiefe, präzise Typografie mit tabellarischen Ziffern (`tnum`), zurückhaltende Oberflächenhierarchien und haptisch spürbare native Interaktionen. Ziel ist eine eigenständige republikanische Kommandooberfläche ohne Standard-Material3-Template-Anmutung, ohne Neon-Überladung und ohne verschachtelte Karten.

### Zentrale Farbtokens (`Republic`)

| Token | Hex | Rolle |
| --- | --- | --- |
| `Oled` | `#080B11` | Tiefes OLED-Schwarz (Canvas, Backdrop, Modal-Inlays) |
| `Base` | `#101620` | Primäre Oberfläche (Panels, Dock, Bottom Sheets) |
| `Raised` | `#182231` | Erhöhte Bedienelemente (Secondary Buttons, aktive Tabs) |
| `Elevated` | `#1F2D41` | Akzentuierte Bedienflächen (FAB, Fortschrittsspuren) |
| `Paper` | `#F2F5FA` | Primärtext (WCAG AAA auf OLED & Base) |
| `Muted` | `#AAB7CA` | Sekundärtext (WCAG AA) |
| `Subtle` | `#7B8BA3` | Metadaten, Zeitstempel, deaktive Hinweise |
| `Blue` | `#79A9E9` | Republikanischer Hauptakzent & Primär-CTAs |
| `Crimson` | `#D97078` | GAR- & Flotten-Akzentstreifen |
| `Mint` | `#8FD2B1` | Positivstatus, Transit, Kommando-Vollmacht |
| `Amber` | `#F1BC80` | Warnungen, Krisen, offene Stellen, Sperrgründe |
| `Red` | `#F2A2A2` | Separatisten, kritischer Zustand, destruktive Aktionen |

---

## 2. Vollständige Premium-Button-Familie (`PremiumControls.kt`)

Alle 10 Steuerelemente unterstützen konsistente Touchflächen (≥ 48 dp für Hauptaktionen), subtile Press-Scale-Animation (`0.972f`, respektiert Reduced Motion + In-App-Toggle), abschaltbare Systemhaptik (`LocalRepublicHapticsEnabled`) und optionalen Doppelklick-Schutz (`rememberDebouncedAction`).

| # | Komponente | Einsatzbereich | Zustände & Besonderheiten |
| --- | --- | --- | --- |
| 1 | [`PremiumPrimaryButton`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/PremiumControls.kt) | Haupt-CTA (Fortsetzen, Dienst antreten, Auftrag bestätigen) | `NORMAL`, `LOADING`, `SUCCESS`, `ERROR`, `disabledReason` mit Schloss-Icon, 320 ms Debounce |
| 2 | [`PremiumSecondaryButton`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/PremiumControls.kt) | Gleichrangige Sekundäraktionen | Ruhige Titanium-Oberfläche + 0,85 dp Hairline, `disabledReason` |
| 3 | [`PremiumTertiaryButton`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/PremiumControls.kt) | Unaufdringliche Links, Abbrechen, Zurücksetzen | Rahmenlos, klare Hierarchie ohne optische Konkurrenz |
| 4 | [`PremiumDestructiveButton`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/PremiumControls.kt) | Rücktritt, Entlassung, Porträt entfernen | Abgedunkelte Crimson-Obsidian-Fläche (`RedDim`) |
| 5 | [`PremiumIconButton`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/PremiumControls.kt) | Header- & Toolbar-Symbole (Suche, Steuerzentrale, Einstellungen) | 48 dp Touch-Fläche, optionaler Amber-Badge-Punkt |
| 6 | [`PremiumActionButton`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/PremiumControls.kt) | Kompakte Kontextaktionen (`Bestellen`, `Kurs setzen`) | Pill-Form, 40–44 dp Höhe, direkte Kontextbindung |
| 7 | [`PremiumSegmentedControl`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/PremiumControls.kt) | 2–4 exklusive Auswahlmodi | Animierte Kapsel mit Hairline-Akzent |
| 8 | [`PremiumFilterChip`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/PremiumControls.kt) | Einzeilige Filter-Chips mit optionalem Zähler | Kein Mehrzeilen-Umbruch, klare Auswahlkontur |
| 9 | [`PremiumNavigationItem`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/PremiumControls.kt) | Benutzerdefiniertes Bottom Dock & Landscape Rail | Animierte aktive Kapsel, ungelesene HoloNet-Markierung |
| 10 | [`PremiumFloatingAction`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/PremiumControls.kt) | Kontextuelle Schnellaktion | Schwebende Elevated-Pill mit 6 dp Tiefe |

---

## 3. Formulare, Entscheidungs-Sheets & Schnellaktionen

- **[`PremiumTextField`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/PremiumControls.kt)**: Ruhige OLED-Such- & Eingabefelder mit integriertem Clear-Button.
- **[`PremiumSwitchRow`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/PremiumControls.kt)** & **[`PremiumSliderRow`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/PremiumControls.kt)**: Einheitliche Einstellungs- und Zoom-Steuerung mit Haptik.
- **[`PremiumDecisionSheet`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/PremiumControls.kt)**: Einschichtiges natives `ModalBottomSheet` (strikte Regel: **keine verschachtelten Bottom Sheets!**) für verbindliche Entscheidungen:
  1. **Schiff bestellen** (`ShipyardFile` in [`Details.kt`](../app/src/main/kotlin/ascendancy/app/ui/Details.kt)) — Hero-Render, Bauzeit, Fertigstellungsdatum, Budget-Vorher/Nachher.
  2. **Person ernennen** (`PositionFile` in [`SocietyFiles.kt`](../app/src/main/kotlin/ascendancy/app/ui/SocietyFiles.kt)) — Echtes Porträt, Rangabzeichen, Schlüssel-Skills, neue Vollmachten.
  3. **Organisation gründen** (`OrganizationDirectory` in [`SocietyFiles.kt`](../app/src/main/kotlin/ascendancy/app/ui/SocietyFiles.kt)) — Gründungskosten, Restbudget, Trennung Eigentum vs. Führung.
  4. **Persönliche Interaktion** (`CharacterFile` in [`SocietyFiles.kt`](../app/src/main/kotlin/ascendancy/app/ui/SocietyFiles.kt)) — Porträt, Standortstatus, Auswahl mit Wartezeit- & Sperrgrund-Vorschau.
- **[`PremiumQuickActionSheet`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/PremiumControls.kt)** + **[`EntityQuickActionSheet`](../app/src/main/kotlin/ascendancy/app/ui/UtilitySheets.kt)**: Einheitliches Langdruck-Kontextmenü für Personen, Schiffe, Flotten, Organisationen und Sternensysteme.

---

## 4. Bewegung, Haptik & Barrierefreiheit

- Globale `CompositionLocal`s ([`LocalRepublicMotionEnabled`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/PremiumControls.kt), [`LocalRepublicHapticsEnabled`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/PremiumControls.kt)) verbinden die In-App-Schalter in **Einstellungen** und **Steuerzentrale** mit jeder Animation und jedem Tastendruck.
- [`republicMotion()`](../core/designsystem/src/main/kotlin/ascendancy/designsystem/RepublicOS.kt) prüft sowohl `ValueAnimator.areAnimatorsEnabled()` (Android Reduced Motion) als auch `LocalRepublicMotionEnabled.current`.
- Validierte Layouts: **360×800 dp** kompakt, **412×915 dp** Flagship-Hochformat (Galaxy-S26-Ultra-Klasse), **840×412 dp** Querformat Master-Detail mit scrollbarer Navigation Rail sowie **1,35× Systemschriftgröße**.
