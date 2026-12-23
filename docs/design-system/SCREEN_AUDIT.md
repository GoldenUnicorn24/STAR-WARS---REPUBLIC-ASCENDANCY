# RepublicOS 7 — UI/UX-Audit und Stand der Verfeinerungen

**Stand:** 2026-12-18 | **Ausgangsstand:** `8d8f2b5` | **Vorher-Baseline:** `5da8bd1` (unverändertes UI) | **Verfeinerungen:** `bf2d0df`, `81c9272`, `29c40af`, `bdd090a` | **Aktueller Nachher-Beleg:** `d6c5251` (CI 50382682930)
**Werkzeuge:** eigene Sichtprüfung der Emulator-Screenshots, Validatoren aus `mobile-app-uiux-pro-max-skill` (`run_all.py`), eigene WCAG-2.2-Kontrastrechnung.

Alle Screenshots unter `docs/qa/design-system/` sind **echte Android-Emulator-Aufnahmen** (GitHub Actions, Android 14, 720×1600, 320 dpi, Hochformat).
Es gibt hier keine Robolectric-Screenshots. Die Robolectric-Bilder aus V0.4.3.1 unter `docs/qa/v0.4.3.1/` sind dort als Robolectric gekennzeichnet und ersetzen keinen Emulator-Nachweis.

---

## 1. Automatisierte Metriken

| Prüfung | Vorher (`8d8f2b5`) | Nachher (`d6c5251`) | Bewertung |
| --- | --- | --- | --- |
| WCAG 2.2, `Subtle` auf `Elevated #233247` | `#8493AA` = 4,16:1 (unter 4,5:1) | `#8E9EB5` = 4,76:1 | behoben (rechnerisch) |
| `token_lint.py` (`core/designsystem` + `app/.../ui`) | 215 Treffer (124 SPC-TOK, 91 COL-TOK) | 198 Treffer gesamt; in `app/.../ui` 129 Treffer (32 COL-TOK, 97 SPC-TOK) | PARTIAL — verbleibende `COL-TOK` in `app/.../ui` liegen in `BattleCanvas.kt` (7) und `GroundFigures.kt` (25) als Zeichenfarben; in `core/designsystem` zählen die Token-Definitionen selbst (44) |
| `dynamic_type_check.py` | 7 Treffer, davon 3 echte unter 12 sp | 4 Treffer, alle `A11Y-DYN`-Hinweise auf `Stage(height = ...)`, das intern `heightIn(min = ...)` nutzt | 3 Unterschreitungen unter 12 sp behoben; Galaxis-Cluster und Raumschlacht-Labels im Emulator belegt, Bodenschlacht-Labels nicht eigens aufgenommen |
| `contrast_check.py`, `target_size_lint.py`, `rtl_check.py` | PASS | PASS | OK |
| `state_coverage.py` | 66 Hinweise | 66 Hinweise | eingeordnet: Offline-Spiel, keine Lade-/Offline-Zustände nötig; Sperrgründe bleiben sichtbar |

---

## 2. Screen-Audit und Umsetzungsstand

| Bereich / Screen | Schwachstellen (vorher) | Änderung (`bf2d0df` – `bdd090a`) | Emulator-Nachweis (CI 50382682930) | Status |
| --- | --- | --- | --- | --- |
| **Hauptmenü** | – | keine | `before/01`, `after/01` gleich (Artwork sichtbar) | geprüft, unverändert |
| **Heute** | Monogramm ohne inneren Ring | dezenter Messingring in Monogrammen ab 60 dp | `before/02` vs `after/02`: Ring sichtbar | DONE (kleine Politur) |
| **Person** | Monogramm ohne inneren Ring | wie oben | `before/03` vs `after/03`: Ring sichtbar | DONE (kleine Politur) |
| **Kommando** | „Bereitschaft“ wurde zu „Bereitsch…“ abgeschnitten (360 dp) | `Instruments`-Start-Padding 10 dp → 6 dp (`RepublicOS7.kt`), Wort ungekürzt „Bereitschaft“, Schrift bleibt 12 sp | `before/04` („Bereitsch…“) vs `after/04` („Bereitschaft“ vollständig einzeilig, Kennzahlenzeile sauber) | DONE |
| **Personalakte, Tabs** | Tab „Laufbahn“ am rechten Rand abgeschnitten („Laufba…“) | `ScrollableTabs(fit = true)` verteilt Breite proportional zur gemessenen Beschriftungsbreite + 4 dp Seiten-Padding (`RepublicOS.kt`, `SocietyFiles.kt`) | `before/07` („Laufba…“) vs `after/07` („Übersicht“, „Fähigkeiten“, „Beziehungen“, „Laufbahn“ alle vier vollständig lesbar) | DONE |
| **Personalakte, Zustand & Befinden** | vier einzeln umrahmte Mini-Kacheln | rahmenlose Anzeigen in einer gemeinsamen Platte mit Trennlinie | `before/07b` vs `after/07b`: deutlich sichtbar | DONE |
| **Personalakte, Training & Mentoring** | runde Pill-Chips in `PlateShape`-Karte | `FilterLine` nutzt `PlateShape(cut = 6.dp)` | `before/08` vs `after/08`: geschnittene Chips sichtbar | DONE |
| **Personalakte, Mentorat** | enge Abstände (5/6 dp), ASCII-Pfeil `->` | 8-dp-Abstand, `→` in der Anzeige | Mentorat-Log nicht im Bild; Abstände nicht im Emulator belegt | PARTIAL (Code geändert, nicht im Bild belegt) |
| **Verbandsakte, Militärisches Kommando** | englische Überschrift „Military Command“ | „Militärisches Kommando“ | `before/05` vs `after/05`: sichtbar | DONE |
| **Verbandsakte, Raumstationen** | Karte um Stationszeile und Knopf (Box-in-Box) | Stationszeile ohne eigene Karte, Hülle/Schild als `GaugeLine`, Status „IM BAU · h“ / „Schild aktiv“ / „Schild inaktiv“ | `after/09` (nur Nachher-Stand belegt): „Orbital-Verteidigungsplattform Kuat · IM BAU · 48 h“ mit rahmenlosen `GaugeLine`-Balken für Hülle und Schild | DONE (nur Nachher belegt) |
| **Einsatzverbände** | „Auflösen“ sah aus wie „Umbenennen“; „Zusammenführen“ brach neben dem Schloss-Icon in 2 Zeilen um | `PremiumDestructiveButton` für „Auflösen“, 8-dp-Abstände, Trennlinien; „Zusammenführen“ und „Auflösen“ jeweils über volle Breite gestapelt (`bdd090a`) | `after/10` (nur Nachher-Stand belegt): „Zusammenführen“ einzeilig mit Schloss-Icon und Sperrgrund, „Auflösen“ klar rot als destruktive Aktion | DONE (nur Nachher belegt) |
| **HoloNet** | Off-Grid-Abstände, Rohfarben | Suchfeld (`PremiumTextField`) auf Token `Republic.Ground` und 12-dp-Raster; Filter über `FilterLine` jetzt `PlateShape` | `after/06`: Suchfeld und Textfilter im Bild | PARTIAL |
| **Galaxis** | Cluster-Zahl 10 sp | 12 sp, Kreis 21 → 24 dp | `after/11` (nur Nachher-Stand belegt): 12-sp-Clusterzahlen gut lesbar; **offene Schwäche im Bild:** in der horizontal scrollbaren Filterleiste ist der rechte Rand-Tab „Flo…“ („Flotten“) am Bildschirmrand angeschnitten | PARTIAL (Cluster belegt; Filterleiste rechts angeschnitten) |
| **Raum- & Bodenschlacht** | Labels 11 sp | 12 sp | `after/12` (nur Nachher-Stand belegt): Raumschlacht über Umbara mit 12-sp-Schiffslabels „RS Lanze“ und „RS Vigilanz“ klar lesbar; Bodenschlacht-Labels nicht eigens aufgenommen | PARTIAL (Raumschlacht belegt, Bodenschlacht nicht im Bild) |
| **Designsystem-Basis** | `Subtle` zu schwach auf `Elevated`; Rohfarben in UI-Screens | `Subtle` aufgehellt; identische Farbwerte als Tokens in `RepublicOS.kt` (`Rose`, `Periwinkle`, `Violet`, `HighCommandBrass`, `JediTeal`, `Hardpoint*`) übernommen | indirekt; `token_lint` in `app/.../ui` auf 32 `COL-TOK` (nur noch Canvas/Figuren) und 97 `SPC-TOK` reduziert | PARTIAL |

Verbleibende offene Punkte:
- Galaxis-Filterleiste (`after/11`): Tab „Flotten“ ist am rechten Rand als „Flo“ angeschnitten (horizontal scrollbar ohne sichtbaren Auslauf-/Scrollhinweis).
- Bodenschlacht-Labels (12 sp) und Mentorat-Log sind im Code geändert, aber nicht per Emulator-Screenshot belegt.
- `token_lint.py`: 129 Treffer in `app/.../ui` (32 Zeichenfarben in `BattleCanvas.kt` / `GroundFigures.kt`, 97 `SPC-TOK` inkl. Größen wie 210/230/330 dp und bewusster 14-dp-Listenabstände).

---

## 3. Emulator- und CI-Läufe

| Commit | CI-Lauf | Verify | Emulator | Ergebnis / Befund |
| --- | --- | --- | --- | --- |
| `a96100e` | 50348409026 | grün | grün | `before-a96100e/`: 05 zeigt Verbandsübersicht, 08 = 07, 01 ohne Artwork |
| `afc85aa` | 50352586082 | grün | grün | `before-afc85aa/`: 05 weiter Übersicht, 07 zeigt Kontaktliste, 07b nur Überschrift |
| `5da8bd1` | 50354707338 | grün | grün | **`before/`**: gültige Baseline, 9 Bilder |
| `bf2d0df` | 50356394148, Versuch 1 | grün | **rot** | `CampaignFlowTest` scheiterte mit „Detected multithreaded access to SnapshotStateObserver“ (Compose-Laufzeit). 9 Bilder gezogen, `01` ohne Artwork |
| `bf2d0df` | 50356394148, Versuch 2 | grün | grün | erste `after/`-Serie (9 Bilder) |
| `998bc92` | 50360383011 | **rot** | grün | Nur Doku/Bilder geändert; `ExpandedTourTest.missingAndCapturedAreNamed` Timeout beim Warten auf `continue_campaign` (lokal 4/4 grün → Robolectric-Timing-Flake) |
| `81c9272` | 50362731922 | **rot** | **rot** | Verify: `CommandCenterTest.dailyTasksTakeFewSteps` mit `performMeasureAndLayout called during measure layout` (lokal 7/7 grün). Emulator: `capturePortraitBattleLabels` fand `SetText` unter `origins_name_input` nicht. Bilder zeigten „Bereitschaf / t“ und abgeschnittene Personalakte-Tabs („Fähigkeite“, „Beziehung“) |
| `29c40af` | 50372834464 | grün | **rot** | Emulator: `capturePortraitBattleLabels` `ComposeNotIdleException` (Pause-Taste startete laufendes Gefecht); `capturePortraitDesignSystemScreens` scrollte nur abwärts und fand `create_taskforce` oberhalb von 09-stations nicht. Bilder 04, 07, 09 waren bereits sauber |
| `f3a65da` | 50375220934 | grün | grün | Alle 13 Bilder gezogen; Sichtprüfung zeigte „Zusammenführe / n“ in 10 und die Lagebesprechung über dem Gefechtsfeld in 12 |
| `bdd090a` | 50378329427, Versuch 1 & 2 | **rot** | Versuch 1 **rot**, Versuch 2 grün | GitHub-Checkout-Netzwerkfehler (`Failed to connect to github.com port 443` / HTTP 503) in `actions/checkout`. Versuch 2: Emulator grün, 10 zeigte „Zusammenführen“ sauber einzeilig; 12 noch mit Lagebesprechung |
| `db1a26d` | 50380322172 | grün | **rot** | `CampaignFlowTest` scheiterte erneut mit „Detected multithreaded access to SnapshotStateObserver“; `DesignSystemQaDeviceTest` grün. 12 ohne Lagebesprechung, aber ohne Schiffsauswahl (keine Schiffslabels) |
| `d6c5251` | 50382682930 | **grün** | **grün** | **Aktuelles `after/`**: alle 10 Emulator-Tests grün, alle 13 Bilder geprüft und übernommen |

Vergleichsbogen: `docs/qa/design-system/emulator_before_after_comparison.png`.

**Gesamtstatus Designsystem-Verfeinerung: PARTIAL.** Alle dokumentierten P1-Kernpunkte (Kontrast `Subtle`, rahmenlose Zustandswerte, `PlateShape`-Chips, „Militärisches Kommando“, „Bereitschaft“ einzeilig, alle vier Personalakte-Tabs vollständig, rahmenlose Stationszeilen, „Zusammenführen“ einzeilig und destruktives „Auflösen“, 12-sp-Galaxis-Cluster und 12-sp-Raumschlacht-Labels) sind im Android-Emulator belegt. Offen bleiben die rechts angeschnittene Galaxis-Filterleiste („Flo…“), Emulator-Belege für Bodenschlacht-Labels und Mentorat-Log sowie verbleibende Token-Lint-Treffer.

Der Stand 1.1.0 mit allen Seiten, Bildern und Messwerten steht in [V1.1_UX_AUDIT.md](../V1.1_UX_AUDIT.md). Die Punkte unten gelten für die damalige Fassung.

---

## 4. Offene V0.4.3.1-Punkte (unverändert)

- **D.4 Taktische Draufsichten:** `PARTIAL` — `app/src/main/assets/art/units/b2-tactical.webp` ist weiterhin leicht von hinten oben aufgenommen.
- **A.3 Workflow-Push (`.github/workflows/android.yml`):** `BLOCKED` — dem `gh`-Token fehlt der `workflow`-Scope; Datei wurde nicht geändert.
- **E.1 P2 Persönlicher Dienstplan:** `NOT STARTED`.
