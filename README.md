# Republic Ascendancy · 0.2.3

Der Spieler verwendet ausschließlich das Bild der aktuellen Kampagne oder seine Initialen. NPCs speichern ihre Portrait-ID im Spielstand. Die [Architektur](docs/CHARACTER_IDENTITY_ARCHITECTURE.md), der [Fehlerbericht](docs/V0.2.3_BUG_AUDIT.md) und die [Testergebnisse](docs/V0.2.3_TEST_REPORT.md) beschreiben den Umfang dieses Arbeitsstands. Die [militärische Übergabe](docs/V0.3_REMAINING_HANDOVER.md) führt offene Entwicklungsschritte auf.

[RepublicOS 5](docs/REPUBLIC_OS_5_DESIGN_SYSTEM.md) verändert unter anderem Heute, Personalakten und Entscheidungsdialoge. Der [erste Flottenkreislauf](docs/V0.3_MILITARY_FOUNDATION.md) umfasst Gründung, Bau, Transfers, Reise, Versorgung und Reparatur. C1 und C2 sind teilweise umgesetzt. C3 und C4 sind offen.

Spielstände der Formate 1 bis 3 werden beim Laden auf Format 4 migriert. Vor dem Update einen externen Export sichern. Eine ältere App kann das neue Format nicht lesen. Debug-APKs verschiedener Buildumgebungen können unterschiedliche Signaturen haben.

## Ausgangsversion 0.2.2

Native, vollständig offline spielbare Android-Grand-Strategy- und Lebenssimulation der Galaktischen Republik in deutscher Sprache (Start 22 VSY). Version **0.2.2** verbindet die lebende Galaxis (71 Sternensysteme, 143 Himmelskörper, 136 NPCs, 14 Organisationen) mit **88 integrierten Laufzeit-WebP-Grafiken** (16 benannte Porträts, 12 deterministische NPC-Pool-Porträts, 15 Schiffsklassen, 3 Kernwelten, Orbitalszene), authentischer Klonkriegs-Symbolik (8-speichiges Republik-Emblem, 6-eckiges CIS-Symbol, Jedi-, Navy-, GAR- & KDY-Wappen) und **RepublicOS 4.0**.

## Highlights in V0.2.2

1. **88 aktive Laufzeit-Grafiken (`5,6 MB` WebP)**: Jeder der 136 NPCs erhält ein fotorealistisches, dauerhaftes Porträt (16 individuell benannt + 12 deterministischer Pool). Zusätzlich sind 12 weitere Schiffsklassen (44 WebPs) sauber für Codex V0.3 vorbereitet, ohne vorzeitig als baubar ausgegeben zu werden.
2. **Authentische Klonkriegs-Embleme**: Eigenständige RepublicOS-4.0-Vektor-Embleme für Galaktische Republik (**8 Speichen**, strikt kein 6-speichiges Imperiums-Zahnrad), CIS, Jedi-Orden, Republic Navy, GAR, Oberkommando, Geheimdienst, KDY, Techno-Union und Kamino — automatisch erweiterbar durch lokalen Wappen-Import (`docs/FACTION_LOGO_SOURCES.md`).
3. **RepublicOS 4.0 & 10-teilige Premium-Button-Familie**: Tastbare Press-Scale-Animationen, abschaltbare Haptik, Doppelklick-Schutz, Sperrgrund-Anzeigen, einschichtige **Entscheidungs-Sheets** (*Schiff bestellen*, *Person ernennen*, *Organisation gründen*, *Persönliche Interaktion*) und **Langdruck-Schnellaktionen** auf Personen, Schiffen, Flotten, Organisationen und Systemen.
4. **AAA-Hauptmenü & 5-Schritte-Kampagnenstart**: Parallaxe-Szene mit aktiver Kampagnenvorschau (Porträt, `RankPlaque`, Fraktions-Emblem) sowie geführter 5-Schritte-Assistent (*Modus → Startrolle → Stammdaten → Optionales Porträt → Zusammenfassung*).
5. **Kompakte Steuerzentrale & Universale Suche 4.0**: Ein-Tipp-Steuerzentrale mit Zeitsteuerung, echten Schnellschaltern (Krisenpause, Haptik, Animationen) und Live-Grafikstatus; universale Suche über alle 10 Kategorien mit Porträts, Wappen und Schiffs-Thumbnails.

## Externe Grafikpakete ohne Codeänderung importieren

```sh
python3 scripts/import_art_pack.py --inbox ./incoming-art --review --contact-sheet docs/qa/v0.2.2/import-contact-sheet.png
```

## Build und QA

JDK 21, Android SDK 35, Build Tools 35.0.0 und Platform Tools installieren. Gradle 8.10.2 wird über den Wrapper bezogen.

```sh
python3 scripts/verify_assets.py
./gradlew lintDebug testDebugUnitTest :core:simulation:test \
  :app:assembleDebug :app:assembleDebugAndroidTest :core:data:assembleDebugAndroidTest
```

Die Debug-APK liegt unter `app/build/outputs/apk/debug/app-debug.apk` (`versionName 0.2.3`, `versionCode 6`) und wird in GitHub Actions als `republic-ascendancy-v0.2.3-debug` bereitgestellt. Mit `-DcaptureQa=true` rendert die App-Test-Suite QA-Aufnahmen in `docs/qa/v0.2.3/` (360 dp, 412×915 dp Flagship, 840×412 dp Querformat, 1,35× Schriftgröße).

```sh
./gradlew :core:data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
```

[Implementierungsstand](docs/IMPLEMENTATION_STATUS.md) · [RepublicOS 4.0 Designsystem](docs/REPUBLIC_OS_4_DESIGN_SYSTEM.md) · [V0.2.2 UI-Audit](docs/V0.2.2_UI_AUDIT.md) · [Fraktions-Embleme & Rechte](docs/FACTION_LOGO_SOURCES.md) · [V0.3 Handover](docs/V0.3_HANDOVER.md) · [Grafik-Pipeline](docs/ASSETS.md) · [QA-Screenshots](docs/qa/README.md) · [Architektur](docs/ARCHITECTURE.md)
