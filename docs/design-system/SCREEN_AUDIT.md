# RepublicOS 7 — UI/UX-Audit und Stand der Verfeinerungen

**Stand:** 2026-12-18 | **Ausgangsstand:** `8d8f2b5` | **Vorher-Baseline:** `5da8bd1` (unverändertes UI) | **Verfeinerungen:** `bf2d0df`
**Werkzeuge:** eigene Sichtprüfung der Emulator-Screenshots, Validatoren aus `mobile-app-uiux-pro-max-skill` (`run_all.py`), eigene WCAG-2.2-Kontrastrechnung.

Alle Screenshots unter `docs/qa/design-system/` sind **echte Android-Emulator-Aufnahmen** (GitHub Actions, Android 14, 720×1600, 320 dpi, Hochformat).
Es gibt hier keine Robolectric-Screenshots. Die Robolectric-Bilder aus V0.4.3.1 unter `docs/qa/v0.4.3.1/` sind dort als Robolectric gekennzeichnet und zählen nicht als Nachweis für dieses Designsystem.

---

## 1. Automatisierte Metriken

| Prüfung | Vorher (`8d8f2b5`) | Nachher (`bf2d0df`) | Bewertung |
| --- | --- | --- | --- |
| WCAG 2.2, `Subtle` auf `Elevated #233247` | `#8493AA` = 4,16:1 (unter 4,5:1) | `#8E9EB5` = 4,76:1 | behoben (rechnerisch) |
| `token_lint.py` | 215 Treffer (124 SPC-TOK, 91 COL-TOK) | 210 Treffer | PARTIAL, viele Rohwerte bleiben |
| `dynamic_type_check.py` | 7 Treffer, davon 3 echte unter 12 sp | 4 Treffer, alle `A11Y-DYN`-Hinweise auf `Stage(height = ...)`, das intern `heightIn(min = ...)` nutzt | 3 Unterschreitungen behoben (Code), im Emulator nicht eigens abgebildet |
| `contrast_check.py`, `target_size_lint.py`, `rtl_check.py` | PASS | PASS | OK |
| `state_coverage.py` | 66 Hinweise | 66 Hinweise | eingeordnet: Offline-Spiel, keine Lade-/Offline-Zustände nötig; Sperrgründe müssen sichtbar bleiben |

---

## 2. Screen-Audit und Umsetzungsstand

| Bereich / Screen | Schwachstellen (vorher) | Änderung in `bf2d0df` | Emulator-Nachweis | Status |
| --- | --- | --- | --- | --- |
| **Hauptmenü** | – | keine | `before/01`, `after/01` gleich (Artwork sichtbar) | geprüft, unverändert |
| **Heute** | Monogramm ohne inneren Ring | dezenter Messingring in Monogrammen ab 60 dp | `before/02` vs `after/02`: Ring sichtbar | DONE (kleine Politur) |
| **Person** | Monogramm ohne inneren Ring | wie oben | `before/03` vs `after/03`: Ring sichtbar | DONE (kleine Politur) |
| **Personalakte, Zustand & Befinden** | vier einzeln umrahmte Mini-Kacheln | rahmenlose Anzeigen in einer gemeinsamen Platte mit Trennlinie | `before/07b` vs `after/07b`: deutlich sichtbar | DONE |
| **Personalakte, Training & Mentoring** | runde Pill-Chips in `PlateShape`-Karte | `FilterLine` nutzt `PlateShape(cut = 6.dp)` | `before/08` vs `after/08`: geschnittene Chips sichtbar | DONE |
| **Personalakte, Mentorat** | enge Abstände (5/6 dp), ASCII-Pfeil `->` | 8-dp-Abstand, `→` in der Anzeige | Mentorat-Log nicht im Bild; Abstände nicht sicher beurteilbar | PARTIAL (Code geändert, nicht im Bild belegt) |
| **Verbandsakte, Militärisches Kommando** | englische Überschrift „Military Command“ | „Militärisches Kommando“ | `before/05` vs `after/05`: sichtbar | DONE |
| **Verbandsakte, Raumstationen** | Karte um Stationszeile und Knopf (Box-in-Box) | Stationszeile ohne eigene Karte, Hülle/Schild als `GaugeLine`, Status „IM BAU · h“ / „Schild aktiv“ / „Schild inaktiv“ | nicht im Bild (weiter unten in der Akte) | PARTIAL (nicht im Bild belegt) |
| **Einsatzverbände** | „Auflösen“ sah aus wie „Umbenennen“; enge Abstände | `PremiumDestructiveButton` für „Auflösen“, 8-dp-Abstände, Trennlinien; doppelte Overline wieder entfernt | nicht im Bild | PARTIAL (nicht im Bild belegt) |
| **Kommando** | „Bereitschaft“ wird zu „Bereitsch…“ abgeschnitten (360 dp) | keine (Kürzung zu „Bereit“ wurde zurückgenommen, weil sie die Beschriftung verschlechtert) | `before/04` und `after/04` zeigen weiter „Bereitsch…“ | NOT STARTED |
| **HoloNet** | Off-Grid-Abstände, Rohfarben | Suchfeld (`PremiumTextField`) auf Token `Republic.Ground` und 12-dp-Raster; Filter über `FilterLine` jetzt `PlateShape` | `after/06`: Suchfeld und Textfilter praktisch unverändert | PARTIAL |
| **Galaxis** | Cluster-Zahl 10 sp | 12 sp, Kreis 21 → 24 dp | nicht im Bild | PARTIAL (Code geändert, nicht im Bild belegt) |
| **Raum- & Bodenschlacht** | Labels 11 sp | 12 sp | nicht im Bild | PARTIAL (Code geändert, nicht im Bild belegt) |
| **Designsystem-Basis** | `Subtle` zu schwach auf `Elevated`; Rohfarbe `Color(0xFF0A111C)` | `Subtle` aufgehellt, `Republic.Rose` als Token statt Rohfarbe in `SocietyFiles`, Textfeld bereinigt | indirekt | PARTIAL |

Wichtigste verbleibende Schwächen: abgeschnittene Beschriftung „Bereitschaft“ im Kommando, abgeschnittener Tab „Laufba…“ in der Personalakte (vor und nach der Änderung sichtbar), rund 210 Token-Lint-Treffer, fehlende Emulator-Bilder für Stationen, Einsatzverbände, Galaxis und Schlachten.

---

## 3. Emulator-Läufe

| Commit | CI-Lauf | Verify | Emulator | Ergebnis für Screenshots |
| --- | --- | --- | --- | --- |
| `a96100e` | 50348409026 | grün | grün | `before-a96100e/`: 05 zeigt Verbandsübersicht, 08 = 07, 01 ohne Artwork |
| `afc85aa` | 50352586082 | grün | grün | `before-afc85aa/`: 05 weiter Übersicht, 07 zeigt Kontaktliste, 07b nur Überschrift |
| `5da8bd1` | 50354707338 | grün | grün | **`before/`**: gültige Baseline, 9 Bilder |
| `bf2d0df` | 50356394148, Versuch 1 | grün | **rot** | `CampaignFlowTest` scheiterte mit „Detected multithreaded access to SnapshotStateObserver“ (Compose-Laufzeit, Stack ohne App-Code). Die 9 Design-Bilder wurden trotzdem gezogen, `01` dort ohne Artwork |
| `bf2d0df` | 50356394148, Versuch 2 | grün | grün | **`after/`**: 9 Bilder |

Vergleichsbogen: `docs/qa/design-system/emulator_before_after_comparison.png`.

Sichtbar verbessert im Emulator: Personalakte „Zustand & Befinden“, Mentoring-Chips, Überschrift „Militärisches Kommando“, Messingring der Monogramme auf Heute und Person.
Nicht durch Emulator-Bilder belegt: Stationen, Einsatzverband-Aktionen, Galaxis-Cluster, Schlacht-Labels, Mentorat-Log.

**Gesamtstatus Designsystem-Verfeinerung: PARTIAL.** Das Designsystem unter `docs/design-system/` und seine Verankerung in `AGENTS.md` sind angelegt; die Oberflächenverbesserung ist ein erster Schritt und nicht abgeschlossen.

---

## 4. Offene V0.4.3.1-Punkte (unverändert)

- **D.4 Taktische Draufsichten:** `PARTIAL` — `app/src/main/assets/art/units/b2-tactical.webp` ist weiterhin leicht von hinten oben aufgenommen.
- **A.3 Workflow-Push (`.github/workflows/android.yml`):** `BLOCKED` — dem `gh`-Token fehlt der `workflow`-Scope; Datei wurde nicht geändert.
- **E.1 P2 Persönlicher Dienstplan:** `NOT STARTED`.
