# Republic Ascendancy · 0.3.1

Native, vollständig offline spielbare Android-Grand-Strategy- und Lebenssimulation der Galaktischen Republik in deutscher Sprache (Start 22 VSY).

Version **0.3.1** (`versionCode = 8`, Save-Format `5`) kombiniert den vollständigen militärischen V0.3-Kern (**C1–C4**) mit **RepublicOS 5** und allen **194 bisher gelieferten Premium-WebP-Laufzeitgrafiken** (`28 MB`, ehrlicher Zwischenstand **194 / 203** bis zur Nachlieferung der letzten 9 Planeten-/Mondmotive).

## Highlights in V0.3.1

1. **Vollständige Militärengine (C1–C4)**:
   - **C1**: Alle 10 Großkampfschiffsklassen (6 Republik, 4 Separatisten), Multi-Slot-Werften (`Kuat 2`, `Corellia 1`, `Geonosis 2`, `Muunilinst 1`), Warteschlangen, Priorisierung und Stornierung mit 100 %/60 %-Erstattung.
   - **C2**: Flottenhierarchie, Verbandsgründung/-transfer/-vereinigung, 8 simulierte Schiffssysteme, Sprungsperre bei schwerem Antriebs-/Hyperantriebsschaden, Nachbesetzung, Nachschub und Werftreparatur.
   - **C3**: 7 Staffelklassen mit Hangarlimits & Epochensperren (`V-19`, `LAAT/i`, `LAAT/c`, `ARC-170`, `V-Wing`, `Vulture`, `Hyena`), 9 strategische Einsatzbefehle, deterministische mehrphasige Raumschlachten mit Prognosekorridor, Gefechtsdirektiven, Rückzug, `BattleReport` sowie eine reguläre KUS-Flotten-KI auf eigenem Konto (`account.org.cis-fleet`) innerhalb des bestehenden `8/Tag`-NPC-Budgets.
   - **C4**: 9 Bodeneinheitentypen, GAR-Klonausbildung (Tipoca City, Kamino) vs. CIS-Droidenfertigung (Geonosis), Einschiffung mit realer Truppen- & Schwerlastkapazität (`LAAT/c`, `Acclamator`, `Lucrehulk`), mehrphasige Bodenoperationen mit Orbitalblockade-Prüfung und klarer Trennung von Eigentümer (`ownerId`) und militärischer Kontrolle/Besetzung (`controllerId`, `occupied`).
2. **194 / 203 Verifizierte Laufzeitgrafiken**: Alle 194 gelieferten WebP-Assets (`1` Szene, `62` Schiffe/Staffeln, `67` Planeten inkl. Mond `Yavin 4`, `28` Porträts, `23` transparente Organisationswappen/-banner, `13` Bodeneinheiten) sind in Quelle, Manifest, UI und APK verifiziert. Fehlende 9 Motive werden ehrlich als offen ausgewiesen (`docs/V0.3.1_ASSET_AUDIT.md`).
3. **RepublicOS 5 & Save-Format 5**: Fixierte `Verwalten`-Reiter (`Übersicht`, `Bodenkräfte`, `Staffeln`, `Gefechte`), neue Akten für Raumgefechte, Bodenverbände, Ausbildungsstätten und Bodenoperationen sowie abwärtskompatible Migration aller Spielstände der Formate 1 bis 4 auf Format 5 (mit automatischer Originalsicherung).

> **Update-Hinweis**: Vor einem App-Update immer einen externen Spielstand-Export sichern. Eine ältere App kann Save-Format 5 nicht lesen. Debug-APKs verschiedener Buildumgebungen können unterschiedliche Debug-Signaturen haben.

## Build und Verifikation

JDK 21, Android SDK 35, Build Tools 35.0.0 und Platform Tools installieren. Gradle 8.10.2 wird über den Wrapper bezogen.

```sh
python3 scripts/verify_assets.py
python3 verify_v03_art.py --source . --allow-incomplete
./gradlew --no-daemon lintDebug testDebugUnitTest :core:simulation:test \
  :app:assembleDebug :app:assembleDebugAndroidTest :core:data:assembleDebugAndroidTest -DcaptureQa=true
python3 verify_v03_art.py --apk app/build/outputs/apk/debug/app-debug.apk --allow-incomplete
```

Die Debug-APK liegt unter `app/build/outputs/apk/debug/app-debug.apk` (`versionName 0.3.1`, `versionCode 8`) und wird in GitHub Actions als `republic-ascendancy-v0.3.1-debug` bereitgestellt. Mit `-DcaptureQa=true` rendert die App-Test-Suite 48 echte QA-Aufnahmen in `docs/qa/v0.3.1/` (360 dp, 412×915 dp Flagship, 840×412 dp Querformat, 1,35× Schriftgröße).

```sh
./gradlew :core:data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
```

## Dokumentation

- [V0.3.1 Implementierungsstand](docs/V0.3.1_IMPLEMENTATION_STATUS.md) · [V0.3.1 Testbericht](docs/V0.3.1_TEST_REPORT.md) · [V0.3.1 Asset-Audit (194/203)](docs/V0.3.1_ASSET_AUDIT.md) · [V0.3 Militärregeln (C1–C4)](docs/V0.3_MILITARY_RULES.md)
- [RepublicOS 5 Designsystem](docs/REPUBLIC_OS_5_DESIGN_SYSTEM.md) · [Charakter-Identität](docs/CHARACTER_IDENTITY_ARCHITECTURE.md) · [Grafik-Pipeline](docs/ASSETS.md) · [Architektur](docs/ARCHITECTURE.md)
