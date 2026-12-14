# Republic Ascendancy · V0.2.0 The Living Galaxy

Native, offline spielbare Android-Strategie- und Lebenssimulation in deutscher Sprache. Der Entwicklungsbuild setzt 22 VSY ein und erweitert die Kampagne um Organisationshierarchien, Dienstposten, individuelle Personalakten und eine autonom fortlaufende Galaxis. Die RepublicOS-Oberfläche und die 16 Laufzeit-Renderings stammen aus der Premium-Version.

## Spielen

1. **Neues Spiel** öffnen und Marineoffizier, Flottenkommandant, Sektoradmiral oder Oberbefehl auswählen. Charakterdaten und ein optionales Porträt werden lokal gespeichert. Karriere verwendet die Standardregeln. In Sandbox sind zusätzliche Startreserven verfügbar. Der Kreativmodus bietet eigene Schalter für freie Ernennungen und unbegrenzte Ressourcen.
2. Unter **Heute** die zugewiesenen Verbände und Werften öffnen. Der Flottenkommandant beginnt mit dem 1. Einsatzverband und der Orbitalwerft Kuat. Sektoradmiral und Oberbefehl haben zusätzlich Zugriff auf die Kernpatrouille und ihre Werft.
3. In **Galaxis** Systeme filtern, suchen und zoomen. **Vollbildkarte** nutzt die gesamte Fläche. Im Querformat öffnet sich die Systemakte daneben.
4. Über **Verwalten → Organisationen** freie Stellen, Mitglieder und Zuständigkeiten prüfen. In der eigenen **Personalakte → Werte** ausbilden, anschließend auf einen passenden Posten bewerben. Zuständige Leitungen entscheiden über Bewerbungen.
5. Über **Profil → Personalverzeichnis** Personen und ihre Beziehungen öffnen. **HoloNet** zeigt Einsatzberichte und neue Personal- und Lagemeldungen. Die **Chronik** lässt sich nach Personen, Orten und Ereignissen durchsuchen.

## Build und QA

JDK 21, Android SDK 35, Build Tools 35.0.0 und Platform Tools installieren. Gradle 8.10.2 wird über den Wrapper bezogen.

```sh
python3 scripts/verify_assets.py
./gradlew lintDebug testDebugUnitTest :core:simulation:test \
  :app:assembleDebug :app:assembleDebugAndroidTest :core:data:assembleDebugAndroidTest
```

Die Debug-APK liegt unter `app/build/outputs/apk/debug/app-debug.apk` und wird in GitHub Actions als `republic-ascendancy-v0.2.0-debug` bereitgestellt. Ein Android-Update über eine vorhandene Installation benötigt denselben Signaturschlüssel. Bei unterschiedlich signierten Entwicklungsbuilds lassen sich Spielstände über den Export und Import übertragen. Mit `-DcaptureQa=true` rendert die App-Test-Suite zusätzliche Aufnahmen in `docs/qa/v0.2.0/`.

```sh
./gradlew :core:data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
```

[Implementierungsstand](docs/IMPLEMENTATION_STATUS.md) · [Architektur](docs/ARCHITECTURE.md) · [Weltsimulation](docs/WORLD_SIMULATION.md) · [Charaktere](docs/CHARACTER_SYSTEM.md) · [Organisationen](docs/ORGANIZATION_SYSTEM.md) · [Performance](docs/PERFORMANCE_REPORT.md) · [Grafik](docs/ASSETS.md) · [QA](docs/qa/README.md)
