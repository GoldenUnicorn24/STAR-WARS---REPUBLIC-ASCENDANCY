# Republic Ascendancy · V0.1 Foundation

Native Android-Strategiesimulation in deutscher Sprache. Der Entwicklungsbuild startet 22 VSY mit zehn Systemen, drei Fraktionen, zwölf NPCs und dem 1. Einsatzverband der Republik.

## Build und Tests

JDK Temurin 21.0.5+11, Android SDK 35, Build Tools 35.0.0 und Android Platform Tools installieren. `ANDROID_HOME` auf das SDK setzen. Gradle 8.10.2 wird über den Wrapper mit festgelegter Prüfsumme geladen.

```sh
python3 scripts/verify_assets.py
./gradlew lintDebug testDebugUnitTest :core:simulation:test :app:assembleDebug
```

Die Debug-APK liegt unter `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions stellt sie nach bestandenem Lauf als Artefakt bereit. Der Entwicklungsbuild verwendet die lokale Debug-Signatur.

Die Geräteprüfung benötigt ein angeschlossenes Testgerät oder einen Emulator.

```sh
./gradlew :core:data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
```

Der Kampagnen-Smoke-Test ist für eine frische Testinstallation ausgelegt und legt den Teststand »Ari Sol« an. Mit `-Pandroid.testInstrumentationRunnerArguments.captureQa=true` erstellt er zusätzlich Screenshots im externen app-spezifischen Testordner.

## Spielablauf

1. Neues Spiel öffnen, Namen eingeben und den Dienst antreten.
2. Den Einsatzverband öffnen, einen Kurs setzen und Kosten sowie Reisedauer bestätigen.
3. In der Orbitalwerft Kuat einen Bauauftrag erteilen. Zeit über die Kopfleiste fortsetzen oder beschleunigen.
4. Auf Flug-, Werft- und Korridormeldungen in HoloNet reagieren. Ein Verband vor Ort sichert Vulpter.
5. Im Profil einen manuellen Stand anlegen. Das Hauptmenü bietet Fortsetzen, Laden, Import und Export.

[Implementierungsstand](docs/IMPLEMENTATION_STATUS.md) · [Architektur](docs/ARCHITECTURE.md) · [Asset-Übergabe](docs/ASSETS.md)
