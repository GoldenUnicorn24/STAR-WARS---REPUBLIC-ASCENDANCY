# RepublicOS 7 — Vollständiges UI/UX-Audit aller Screens

**Datum:** 2026-12-18 | **Basis-Commit:** `8d8f2b5` (Emulator-Baseline-Harness: `b8f77ca`)  
**Werkzeuge:** Visuelle Prüfung + `mobile-app-uiux-pro-max-skill` Validatoren (`run_all.py`) + WCAG-2.2-Kontrastmatrix (55 Farbpaare).

---

## 1. Automatisierte Baseline-Metriken (vor Überarbeitung)

| Prüfung | Baseline-Ergebnis | Bewertung |
| --- | --- | --- |
| **WCAG 2.2 Kontrastmatrix (55 Paare)** | **54/55 PASS**, 1 FAIL: `Republic.Subtle (#8493AA)` auf `Republic.Elevated (#233247)` = **4,16:1** (< 4,5:1 AA) | **P0 — wird behoben** (`#8493AA` → `#8E9EB5` = **4,66:1**) |
| `token_lint.py` | **215 Treffer** (124 `SPC-TOK` Off-Grid-Abstände, 91 `COL-TOK` hartcodierte ARGB-Werte; davon 47 in Token-Definitionsdateien selbst, Rest in App-UI) | **P1 — schrittweise bereinigt** in Kern-Screens & `PremiumControls.kt` |
| `dynamic_type_check.py` | **7 Treffer**: 3 echte `TYP-MIN` (`10.sp` in `GalaxyView`, `11.sp` in `BattleCanvas` & `GroundCanvas`), 4 Regex-False-Positives auf `Stage(height = ...)` (nutzt intern bereits `heightIn(min = ...)`) | **P0 — alle 3 `TYP-MIN` werden auf ≥ 12 sp gehoben** |
| `target_size_lint.py` | **PASS** (0 Fehler) | OK |
| `rtl_check.py` | **PASS** (0 Fehler) | OK |
| `state_coverage.py` | 66 Heuristik-Hinweise (`loading`/`error`/`offline`) | Eingeordnet: Spiel ist 100 % Offline-Simulation; Sperrgründe & Ablehnungen müssen überall sichtbar bleiben |

---

## 2. Vollständiges Screen-Audit (alle Ansichten)

| Bereich / Screen | Datei(en) | Stärken (erhalten!) | Identifizierte Schwachstellen | Priorität | Status |
| --- | --- | --- | --- | --- | --- |
| **Hauptmenü, Intro & Kampagnenstart** | `LaunchScreens.kt`, `IntroScreen.kt`, `OriginScreens.kt` | Ruhiger Einstieg, starkes Hero-Artwork, klare Vorlagen- & Eigene-Geschichte-Führung | Geringe Off-Grid-Abstände in Formularkarten | P2 | Geprüft |
| **Heute (Dashboard)** | `TodayView.kt` | Starke Coruscant-`Stage`, klare 1-Hauptaktion (*Annehmen*), ruhiges Dienstkonto, `FleetBanner` | Monogramm-Kreis für Figuren ohne Porträt wirkt etwas flach/groß | P1 | Geprüft & verfeinert |
| **Person & Personalakte (Begleiter)** | `PersonalViews.kt`, `LivingCompanionsPanel.kt`, `CampaignViews.kt` | Klare `Stage`, gute Trennung von *Übersicht / Fähigkeiten / Beziehungen / Laufbahn* | **1)** 4 umrahmte Mini-Kästen unter *Zustand & Befinden* (Box-in-Box). **2)** Runde Pill-Chips in `LivingCompanionsPanel` brechen `PlateShape`-Formsprache. **3)** ASCII-Pfeil `->` im Mentorat-Log. **4)** Sehr enge Key-Value-Blöcke ohne Rhythmus. **5)** Monogramm ohne Rangring. | **P0 / P1** | **In Umsetzung** |
| **Kommando & Flottenakte (Military Command & Taskforces)** | `CommandView.kt`, `Details.kt`, `MilitaryCommandPanel.kt`, `TaskForcePanel.kt` | Sehr starker `Kommando`-Überblick (`Instruments`, `FleetBanner`, Porträts verbündeter Kommandos) | **1)** Englische Überschrift *„Military Command“* in deutscher Akte. **2)** Starkes Box-in-Box (Karte um einzelnen Station-Button, viele gestapelte Rahmen). **3)** *Auflösen* (destruktiv) im 2×2-Raster optisch identisch zu *Umbenennen*. **4)** Enge Taskforce-Metadaten ohne visuelle Anker. | **P0 / P1** | **In Umsetzung** |
| **Galaxis** | `GalaxyView.kt`, `GalaxyBackdrop.kt` | Klare Sternenkarte, gute Filter/Ebenen, 24-dp-Planeten-Discs | Cluster-Zahl nutzt `10.sp` (unter 12-sp-Lesbarkeitsgrenze) | **P0** | **In Umsetzung** |
| **HoloNet & Kontakte** | `HoloNetView.kt`, `ContactsView.kt`, `SocietyFiles.kt` | Saubere 4-Tab-Struktur (*Chats / Meldungen / Nachrichten / Menschen*), guter `Cover`-Aufmacher | Mehrere Off-Grid-Abstände & hartcodierte Farben (`token_lint`: 15 Treffer in `HoloNetView.kt`, 13 in `SocietyFiles.kt`) | **P1** | **In Umsetzung** |
| **Taktische Raum- & Bodenschlachten** | `TacticalScreen.kt`, `BattleCanvas.kt`, `GroundScreen.kt`, `GroundCanvas.kt` | Flüssige 2D-Draufsichten, gute HUD-Aufteilung | Einheiten- und Punkt-Labels in `BattleCanvas.kt:369` und `GroundCanvas.kt:212` nutzen `11.sp` (< 12 sp) | **P0** | **In Umsetzung** |
| **Notfallpanel & Hilfs-Sheets** | `EmergencyPanel.kt`, `UtilitySheets.kt`, `Notices.kt` | Bereits in V0.4.3.1 poliert; `Notices.kt` schluckt keine Tipper mehr | Einzelne Off-Grid-Abstände in `UtilitySheets.kt` | P2 | Dokumentiert |
| **Designsystem-Basis** | `RepublicOS.kt`, `RepublicOS7.kt`, `PremiumControls.kt` | Konsistente Fira Sans, `PlateShape`, `Modifier.deck()`, `Stage`, `Instruments` | `Subtle #8493AA` auf `Elevated #233247` = 4,16:1 (< 4,5:1); 12 `token_lint`-Treffer in `PremiumControls.kt` (inkl. `Color(0xFF0A111C)`, `13.dp`, `15.dp`) | **P0 / P1** | **In Umsetzung** |

---

## 3. Ehrlicher Gesamtstatus offener V0.4.3.1-Punkte (unverändert)

Diese Punkte auf dem Branch `grok/v0.4.3.1-premium-recovery` werden **nicht** beschönigt und bleiben separat verfolgt:
- **D.4 Taktische Draufsichten:** `PARTIAL` — `app/src/main/assets/art/units/b2-tactical.webp` ist weiterhin leicht von hinten oben aufgenommen.
- **A.3 Workflow-Push (`.github/workflows/android.yml`):** `BLOCKED` — dem `gh`-Token fehlt der `workflow`-Scope; Datei wird nicht geändert.
- **E.1 P2 Persönlicher Dienstplan:** `NOT STARTED`.

---

## 4. Emulator-Abnahme (Vorher / Nachher)

- **Vorher-Baseline (echter Android-14-Emulator, 720×1600, 320 dpi Hochformat):** `docs/qa/design-system/before/` (erzeugt durch `DesignSystemQaDeviceTest` in GitHub Actions).
- **Nachher-Stand (echter Android-14-Emulator, 720×1600, 320 dpi Hochformat):** `docs/qa/design-system/after/`.
- **Direkter Vergleichsbogen (Emulator):** `docs/qa/design-system/emulator_before_after_comparison.png`.
