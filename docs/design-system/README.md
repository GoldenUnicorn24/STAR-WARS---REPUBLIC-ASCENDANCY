# RepublicOS 7 — Verbindliches Premium Design-System (ASCENDANCY)

**Gilt verbindlich für alle Entwicklungsagenten:** Codex, Claude, Grok und Antigravity.  
**Zielplattform:** Android (Hochformat primär, Querformat & Tablet adaptiv), **Kotlin + Jetpack Compose (Material 3)**.  
**Grundlage:** Aufbauend auf `docs/V0.4.0_REPUBLICOS_7_DESIGN_SYSTEM.md` und `AGENTS.md §2`, erweitert um geprüfte Mobile-UI/UX-Regeln aus `ui-ux-pro-max-skill` (MIT) und `mobile-app-uiux-pro-max-skill` (Apache-2.0).

---

## Dokumentenstruktur

| Datei | Zweck |
| --- | --- |
| `README.md` | Einstiegspunkt, verpflichtendes Vorab-Protokoll und Qualitätsgate für alle Agenten |
| `SKILL_INTEGRATION_AND_LICENSES.md` | Prüfung der externen Design-Skills, geladene Dateien/Tools, Lizenz- & NOTICE-Nachweise |
| `TOKENS_AND_FOUNDATIONS.md` | Verbindliche Tokens (Farben, WCAG-2.2-Kontrastmatrix, Fira Sans, 4/8-dp-Raster, `PlateShape`, Bewegung, Hochformat-Ergonomie, Artwork-Regeln) |
| `COMPONENTS_AND_PATTERNS.md` | Compose-Komponentenkatalog (`core/designsystem`), Screen-Archetypen (Apple-Ruhe, Star-Wars-Atmosphäre, Star-Citizen-HUD-Disziplin, Mass-Effect-Personalakten) & Anti-Patterns |
| `SCREEN_AUDIT.md` | Vollständiges, priorisiertes UI/UX-Audit aller Screens inkl. Validator-Metriken, Vorher/Nachher-Nachweisen und ehrlicher Restpunkte-Liste |

---

## Verpflichtendes 10-Punkte-Protokoll vor jeder UI-Änderung

Jeder Agent (Codex, Claude, Grok, Antigravity) prüft vor dem Schreiben oder Ändern eines Composables:

1. **Ziel des Screens** — Eine klare Hauptaufgabe, **genau eine** gefüllte Hauptaktion (`PremiumPrimaryButton`) je Ansicht.
2. **Kein Redesign von RepublicOS 7** — Bestehende Spielmechaniken, Navigation, `Stage`/`PlateShape`/`Metal`-Sprache und vorhandene Premium-Grafiken (218+ WebP-Assets) bleiben erhalten und werden verfeinert, nicht ersetzt.
3. **Tokens statt Rohwerte** — Keine hartcodierten `Color(0x...)`-Werte in App-Screens; ausschließlich `Republic.*` / `Os.*` / `MaterialTheme.colorScheme`. Keine Off-Grid-Abstände: nur 4 / 8 / 12 / 16 / 24 dp (Seitenrand `Republic.Inset = 18.dp`).
4. **WCAG 2.2 AA Kontrast** — Jeder normale Text ≥ 4,5:1, großer Text / UI-Grafiken ≥ 3,0:1 auf allen fünf Ebenen (`Oled`, `Ground`, `Base`, `Raised`, `Elevated`).
5. **Android-Hochformat & Daumenreichweite** — Touchflächen ≥ `48.dp`, Abstand zwischen Interaktionen ≥ `8.dp`. Destruktive Aktionen (z. B. *Auflösen*, *Entfernen*) visuell eindeutig getrennt (`Republic.Red`-Ton oder `PremiumDestructiveButton`) und mit Bestätigung.
6. **Typografie & Dynamic Type** — Ausschließlich `RepublicFont` (Fira Sans) mit tabellarischen Zahlen (`tnum`). Keine Schriftgröße unter `12.sp`. Texttragende Container nutzen `heightIn(min = ...)` statt fester `height(...)`.
7. **Kein Box-in-Box / kein KI-Standardlayout** — Keine verschachtelten Karten in Karten, keine umrahmten Mini-Karten für reine Messwerte (`Instruments` / `Gauge` statt Kästen), keine runden Pill-Bubbles innerhalb geschnittener `PlateShape`-Platten, keine Neon- oder Vollflächen-Verläufe.
8. **Zustände & Ehrlichkeit** — Gesperrte Aktionen nennen den Grund direkt am Knopf. Leerzustände, Ablehnungen und Fehler sind sichtbar. Offline-Betrieb ist der Normalzustand (keine vorgetäuschten Online- oder Cloud-Zustände).
9. **Sprach- und Zeichenhygiene** — Konsequentes Deutsch in der Oberfläche (keine englischen Überschriften wie *Military Command* in deutschen Akten), typografische Pfeile (`→` statt `->`), keine Emojis als Funktionssymbole.
10. **Echter Darstellungsnachweis** — Eine UI-Überarbeitung gilt erst als abgenommen, wenn **echte Android-Emulator-Screenshots** (über GitHub Actions `android.yml`) Vorher und Nachher belegen. Robolectric-Screenshots sind nützliche Zusatzprüfungen, müssen aber immer ausdrücklich als **Robolectric** gekennzeichnet werden und ersetzen den Emulator-Nachweis nicht.

---

## Qualitätsgate vor Commit & Push

```bash
# 1. Lokale Tests & Lint
./gradlew --no-daemon :core:designsystem:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug

# 2. AndroidTest-Kompilierung inkl. Emulator-Screenshot-Harness
./gradlew --no-daemon :app:assembleDebugAndroidTest

# 3. CI + echter Android-14-Emulator (720x1600, 320dpi Hochformat)
gh workflow run android.yml --ref <branch>
```
