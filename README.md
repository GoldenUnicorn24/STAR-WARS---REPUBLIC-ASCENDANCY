# Republic Ascendancy · 0.3.3

**Spielbare Alpha in Entwicklung** · versionCode 10 · Save-Format 7

Unter **Neues Spiel** beginnt eine eigene Geschichte mit sieben Kapiteln oder eine von zehn vorbereiteten Biografien. Das Dienstjournal unter **Heute** führt durch Aufträge, Zeitfortschritt und Qualifikationen.

[Implementierungsstand](docs/V0.3.3_IMPLEMENTATION_STATUS.md) · [Spielbericht und Grenzen](docs/V0.3.3_PLAYABILITY_REPORT.md) · [Testbericht](docs/V0.3.3_TEST_REPORT.md)

Das Debug-Artefakt heißt `republic-ascendancy-v0.3.3-debug`. Vor einem Wechsel des Signaturschlüssels Spielstände außerhalb der App sichern.

## Bisheriger Stand 0.3.2

Native, vollständig offline spielbare Android-Grand-Strategy- und Lebenssimulation der Galaktischen Republik in deutscher Sprache (Start 22 VSY).

Version **0.3.2** (`versionCode = 9`, Save-Format `6`) baut direkt auf der geprüften Fix-Basis (`codex/fix-shipyard-squadron-preview`, `1b010680`) auf und verbindet **P0-Militär-/Produktionshärtung**, den **interaktiven 4-Kapitel-Prolog (Origins)** mit 5 spielbaren Laufbahnen, den **vollständigen 22-VSY-Galaxisdemografie-Katalog** (71 Systeme / 145 Himmelskörper, Coruscant `1 Bio.`) sowie alle **194 / 203 verifizierten Premium-WebP-Laufzeitgrafiken** (`INTERIM ONLY` bis zur Nachlieferung der letzten 9 Planeten-/Mondmotive).

## Highlights in V0.3.2

1. **Origins — Interaktiver Prolog („Meine Geschichte beginnen“)** (`docs/V0.3.2_ORIGINS.md`):
   - Vier Kapitel (**A Kindheit**, **B Jugend**, **C Berufseinstieg**, **D Dienstantritt 22 VSY**) parallel zum unveränderten **Schnellstart**.
   - Fünf spielbare Laufbahnen: **Lokale Miliz** (ohne kostenlose Flotte), **Republic Navy** (Leutnant/Wachoffizier, kein automatischer Admiral), **GAR-Klon** (Kamino mit getrennter Anzeige von chronologischem Alter `10 J.` und biologischem Alter `20 J.`), **Jedi-Orden** (Padawan unter Meisterin Talia Orin mit spielbarer Ausbildung, Mentor-Interaktionen und Ritter-Aufstieg) sowie **CIS / Regional & Zivil** (KUS-Sektorflotte, neutrale Korridoraufsicht Vulpter oder Kuat Drive Yards).
   - Deterministische Auswertung ohne Doppel-Deltas, keine pauschalen Geschlechts-/Speziesboni, getrennte Entwurfsspeicherung (`origin_draft_v1`), sichtbarer Lebenslauf in Personalakte und Chronik.
2. **22-VSY-Galaxisdemografie & Lore** (`docs/GALAXY_DEMOGRAPHICS.md`, `app/src/main/assets/data/galaxy_demographics.json`):
   - Einzeln recherchierte 64-Bit-Demografiedaten für alle **71 Sternensysteme** und **145 Himmelskörper** (69 Sterne = `0`, 69 Planeten, 5 Monde, `body.roche-asteroids`, `body.polis-massa-station`).
   - Coruscant = **1 Bio. (`1.000.000.000.000`)** (Legends-Referenz), Nal Hutta + Nar Shaddaa = `92 Mrd.`, Gasriesen Yavin & Endor strikt von ihren Monden getrennt, Tython = `Unbekannt` (`null`, niemals `0`), vollständig entkoppelt von Ressourcen- und Kampfbalance.
3. **P0-Bug-Audit, Militär-Refinement & Save-Format 6** (`docs/V0.3.2_BUG_AUDIT.md`):
   - Codex' `ShipyardOrderDisplay.kt` und `ShipyardOrderDisplayTest.kt` vollständig erhalten und in `ShipyardFile` wiederverwendet.
   - Zentrale Absicherung gegen unzulässige Produktion, Kontrollverlust über Werften/Akademien, feindlichen Feldnachschub/Crew-Ersatz/Staffelauffüllung, Kapazitätsverlust bei `DETACH`/`SPLIT`/`TRANSFER` und Trägerverlust mit eingeschifften Bodenverbänden.
   - Save-Format `6` mit abwärtskompatibler, idempotenter Migration der Formate 1–5 inkl. automatischer Originalsicherung und Bereinigung ungültiger Legacy-Aufträge.
4. **194 / 203 Verifizierte Laufzeitgrafiken** (`docs/V0.3.2_ASSET_AUDIT.md`):
   - Alle 194 Baseline-WebPs unverändert in Quelle, Manifest und APK verifiziert; 9 noch offene Hero-Motive ehrlich als offen ausgewiesen.

> **Update-Hinweis**: Vor einem App-Update oder Wechsel der Debug-Signatur immer zuerst einen externen Spielstand-Export sichern. Eine ältere App kann Save-Format 6 nicht lesen.

## Build und Verifikation

JDK 21, Android SDK 35, Build Tools 35.0.0 und Platform Tools installieren. Gradle 8.10.2 wird über den Wrapper bezogen.

```sh
python3 scripts/verify_assets.py
python3 verify_v03_art.py --source . --allow-incomplete
./gradlew --no-daemon lintDebug testDebugUnitTest :core:simulation:test \
  :app:assembleDebug :app:assembleDebugAndroidTest :core:data:assembleDebugAndroidTest -DcaptureQa=true
python3 verify_v03_art.py --apk app/build/outputs/apk/debug/app-debug.apk --allow-incomplete
```

Die Debug-APK liegt unter `app/build/outputs/apk/debug/app-debug.apk` (`versionName 0.3.2`, `versionCode 9`) und wird in GitHub Actions als `republic-ascendancy-v0.3.2-debug` bereitgestellt.

```sh
./gradlew :core:data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
```

## Dokumentation

- [V0.3.2 Implementierungsstand](docs/V0.3.2_IMPLEMENTATION_STATUS.md) · [V0.3.2 Bug-Audit](docs/V0.3.2_BUG_AUDIT.md) · [V0.3.2 Origins](docs/V0.3.2_ORIGINS.md) · [Galaxisdemografie 22 VSY](docs/GALAXY_DEMOGRAPHICS.md)
- [V0.3.2 Testbericht](docs/V0.3.2_TEST_REPORT.md) · [V0.3.2 Asset-Audit (194/203)](docs/V0.3.2_ASSET_AUDIT.md) · [Changelog](CHANGELOG.md)
- [V0.3 Militärregeln (C1–C4)](docs/V0.3_MILITARY_RULES.md) · [RepublicOS 5 Designsystem](docs/REPUBLIC_OS_5_DESIGN_SYSTEM.md) · [Architektur](docs/ARCHITECTURE.md)
