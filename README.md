# Republic Ascendancy · V0.1.1 Premium Visual Experience

Native, vollständig offline spielbare Android-Grand-Strategy-Simulation in deutscher Sprache. Der Entwicklungsbuild startet 22 VSY mit zehn Systemen, drei Fraktionen, zwölf NPCs, der Orbitalwerft Kuat und dem 1. Einsatzverband der Republik (`RS Vigilanz`, `RS Lanze`, `RS Meridian`).

V0.1.1 überarbeitet sämtliche Oberflächen auf **RepublicOS 2.0**, integriert 16 visuell geprüfte 3D-Rendering-Assets (`scene.orbital-dawn`, `ship.venator`, `ship.arquitens`, `ship.pelta` in Hero/Cutout/Thumbnail/Tactical sowie `system.kuat`, `system.vulpter`, `system.coruscant`), eine taktische Galaxiskarte, einen interaktiven Pan-/Zoom-Porträtzuschnitt, Vollbild-Akten ohne verschachtelte Bottom Sheets sowie adaptive Hoch- und Querformat-Layouts.

## Build und Tests

JDK Temurin 21, Android SDK 35, Build Tools 35.0.0 und Platform Tools installieren (`ANDROID_HOME` setzen). Gradle 8.10.2 wird über den Wrapper geprüft geladen.

```sh
python3 scripts/verify_assets.py
./gradlew :core:simulation:test :core:data:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest :core:data:assembleDebugAndroidTest
```

Mit `-DcaptureQa=true` erstellt `:app:testDebugUnitTest` zusätzlich gerenderte Robolectric-Native-Graphics-Screenshots sämtlicher Haupt- und Detailansichten (Hochformat 360 dp, Querformat 840 dp und große Schrift 1,35×) in `docs/qa/`.

Die Debug-APK liegt nach dem Build unter `app/build/outputs/apk/debug/app-debug.apk`.

Für physische Geräte oder hardwarebeschleunigte Emulatoren:

```sh
./gradlew :core:data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
```

## Spielablauf

1. Neues Spiel öffnen, Stammdaten eingeben, optional ein lokales Porträt mit Pan & Zoom zuschneiden und den Dienst antreten.
2. Auf **Heute** oder unter **Verwalten** den 1. Einsatzverband öffnen, Schiffsakten (inkl. 16:9-Hero und taktischer Draufsicht) prüfen und einen Kurs nach Vulpter setzen.
3. In der **Orbitalwerft Kuat** Schiffsklassen vergleichen, Kosten und Restbudget prüfen und einen Bauauftrag bestätigen.
4. Über die Zeitsteuerung (`Pause`, `1×`, `5×`, `20×`, `100×`) die Simulation beschleunigen und Meldungen in **HoloNet** lesen.
5. Auf der **Galaxiskarte** Systeme filtern, zoomen, zentrieren und Flottenbewegungen in Echtzeit verfolgen.
6. Unter **Profil** manuelle Spielstände anlegen, exportieren oder importieren und im Hauptmenü über die Kampagnenvorschau fortsetzen.

[Implementierungsstand](docs/IMPLEMENTATION_STATUS.md) · [Premium UI Review](docs/PREMIUM_UI_REVIEW.md) · [Asset-Dokumentation](docs/ASSETS.md) · [Architektur](docs/ARCHITECTURE.md) · [QA-Screenshots](docs/qa/README.md)
