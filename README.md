# Republic Ascendancy · V0.2.1 The Face of the Republic (RepublicOS 3.0)

Native, vollständig offline spielbare Android-Grand-Strategy- und Lebenssimulation der Galaktischen Republik in deutscher Sprache (Start 22 VSY). Version **0.2.1** erweitert die lebende Galaxis aus V0.2.0 (71 Sternensysteme, 143 Himmelskörper, 136 NPCs, 14 Organisationen) um **RepublicOS 3.0** — eine grundlegend überarbeitete, rollenadaptive Premium-Benutzeroberfläche mit interaktiver Organisationshierarchie, visuellen Fähigkeits- und Beziehungsakten, Dienstgrad-Plaketten, Galaxiskarte 3.0 und einer Zero-Code-Change-Importpipeline für externe Grafikpakete.

## Spielen

1. **Neues Spiel** öffnen und *Marineoffizier*, *Flottenkommandant*, *Sektoradmiral* oder *Oberbefehlshaber* wählen. Karriere, Sandbox und Kreativmodus (mit Schaltern für freie Ernennungen und unbegrenzte Ressourcen) sowie lokaler Porträt-Upload mit interaktivem Zuschnitt stehen bereit.
2. Unter **Heute** passt sich die Kommandozentrale dynamisch an deine tatsächliche Rolle, Dienstposten, Organisationen, Verbände, Werften und Bewerbungen an.
3. In **Galaxis** bietet die **Galaxiskarte 3.0** eine kompakte Vollbildansicht mit >90 % Kartenfläche, schwebenden Zoom-/Zentrierungsreglern, Systemvorschau und Querformat-Master-Detail. Systemakten zeigen Eigentümer vs. Kontrolle, Infrastruktur, lokale Himmelskörper und Hyperraumrouten.
4. Über **Verwalten → Organisationen** navigierst du durch die aufklappbare Befehlshierarchie vom republikanischen Oberkommando bis zum einzelnen Flottenverband, prüfst offene Dienstposten, Führungspositionen und Mitgliedschaften.
5. In **Profil** und **Personalakten** stehen Kompetenzbalken mit Spieler-Vergleich, getrennte Persönlichkeits- und Zustandsanzeigen, gerichtete Beziehungen inkl. Partnerschaften, kontextuelle Interaktionen, Dienstgrad-Plaketten, Beförderungs-Checklisten und die **Chronik-Zeitleiste** zur Verfügung.

## Externe Grafikpakete ohne Codeänderung importieren

Die komplette Produktionsliste für Charakterporträts, NPC-Pool, Organisationswappen, Planeten und V0.3-Militäreinheiten steht in [`docs/ASSET_PRODUCTION_LIST.md`](docs/ASSET_PRODUCTION_LIST.md). Neue Grafiken lassen sich mit einem Befehl prüfen, nach WebP konvertieren und im Manifest registrieren:

```sh
python3 scripts/import_art_pack.py --inbox ./incoming-art --review --contact-sheet docs/qa/v0.2.1/import-contact-sheet.png
```

## Build und QA

JDK 21, Android SDK 35, Build Tools 35.0.0 und Platform Tools installieren. Gradle 8.10.2 wird über den Wrapper bezogen.

```sh
python3 scripts/verify_assets.py
./gradlew lintDebug testDebugUnitTest :core:simulation:test \
  :app:assembleDebug :app:assembleDebugAndroidTest :core:data:assembleDebugAndroidTest
```

Die Debug-APK liegt unter `app/build/outputs/apk/debug/app-debug.apk` (`versionName 0.2.1`, `versionCode 4`) und wird in GitHub Actions als `republic-ascendancy-v0.2.1-debug` bereitgestellt. Mit `-DcaptureQa=true` rendert die App-Test-Suite 27 aktuelle Aufnahmen in `docs/qa/v0.2.1/`.

```sh
./gradlew :core:data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
```

[Implementierungsstand](docs/IMPLEMENTATION_STATUS.md) · [V0.2.1 Visual Review](docs/V0.2.1_VISUAL_REVIEW.md) · [Asset-Bedarfsliste](docs/ASSET_PRODUCTION_LIST.md) · [Character Art Bible](docs/CHARACTER_ART_BIBLE.md) · [Organization Art Bible](docs/ORGANIZATION_ART_BIBLE.md) · [V0.3 Militär-Übergabe](docs/MILITARY_ASSET_HANDOVER.md) · [Grafik-Pipeline](docs/ASSETS.md) · [QA-Screenshots](docs/qa/README.md) · [Architektur](docs/ARCHITECTURE.md)
