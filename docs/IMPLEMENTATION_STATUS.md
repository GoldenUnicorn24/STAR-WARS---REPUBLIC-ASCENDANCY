# Implementierungsstand · V0.1 Foundation

Arbeitsbranch `codex/v0.1-foundation`, ausgehend von `b6f92949cfec08dd21708cd9d31510c87b1b432f`. Privater Entwicklungsbuild für die Abnahme von P01.

## Done

- Native, offline Kotlin-App mit Jetpack Compose, Android SDK 35 und minSdk 26. Fünf Hauptbereiche, Startmenü, Karriere-Start, native Auftrags- und Speicher-Sheets, direkte Aktenlinks, Suche, Favoriten und zuletzt aufgerufene Objekte.
- Kampagne im Jahr 22 VSY mit zehn Systemen, drei Fraktionen, zwölf NPCs, einer freien republikanischen Werft und einem Verband mit drei individuell identifizierten Schiffen.
- Flugbefehle für Verbände und einzelne Schiffe. Routing, Treibstoff, Reisezeit, Indienststellung, Zustandsprojektionen und HoloNet-Berichte sind an dieselbe Welt gekoppelt. Die Störung von Vulpter und die Reaktion eines stationierten republikanischen Verbands verändern Bestand und Budget.
- Pausierte Spielzeit beim Start und Wiederöffnen. 1×, 5×, 20× und 100×. Optionale automatische Krisenpause. Rechteprüfung, deterministische Ticks und atomare Commands mit Schutz vor mehrfacher Ausführung.
- SQLite mit rotierenden Autospeichern, manuellen Slots, Formatversion, Prüfsummen, Wiederherstellung und Dateiimport/-export. Optionales Porträt über die Android-Bildauswahl, lokaler Mittelausschnitt mit Vorschau und JPEG-Neukodierung.
- Manifest und Build-Prüfung für die Asset-Übergabe. Der eigene Exoplaneten-Hintergrund ist als Entwicklungsasset registriert. Die freigegebenen Klassenbilder werden über ihre stabilen IDs ergänzt.

## Partial

- RepublicOS in Hoch- und Querformat mit Navigation Rail, Master-Detail, Kartenfiltern, Zoom, Pan und Clustering. Der Umfang der Geräteabnahme steht unten. Die Produktfreigabe erfordert noch TalkBack, größere Displays, aktuelle physische High-End- und Mittelklassegeräte sowie Bildraten- und Startzeitmessungen.
- Charakterstart mit einer freigegebenen Rolle. Der optionale Porträtimport nutzt einen festen Mittelausschnitt. Individuelle Portraits aus einem generischen Bildpool und ein verschiebbarer Zuschnitt sind ausstehend.
- Deutsche Oberfläche und deutsche Szenariodaten. Vollständige Auslagerung der deutschen UI-Texte für eine englische Lokalisierung ist ausstehend.
- P01-Ökonomie mit Bestandsbuchungen für das Dienstkonto. Bilanzierte Mehrkontenbuchhaltung, langfristige Archivierung und Laufzeitprofiling bei größeren Welten sind Folgeaufgaben.
- Speicherformat 1 → 2 mit künstlichem Altformat-Testfixture. Es gibt noch keine ältere veröffentlichte App und daher keine Migration einer realen Vorgänger-Datenbank. Das Datenbankschema beginnt bei 1.
- HoloNet enthält Berichte aus echten Ereignissen und Aktenverweise. Chats, Anträge und weitergehende Chronikfilter folgen später.

## Not started

Sandbox, Kreativmodus, Karriereentwicklung, Beziehungs- und Organisationssimulation, vertiefte Militärlogistik, taktische Schlachten, Politik, Diplomatie, Markt, Börse, Forschung, Geheimdienst, Jedi und Delegations-KI. Ihre vorgesehenen Anschlüsse an die gemeinsame Welt stehen in [ARCHITECTURE.md](ARCHITECTURE.md).

## Blockers

Die Pilotrenderings und die zugehörigen Rechtefreigaben fehlen. P02 (Gemini) ergänzt die freigegebenen Assets nach [ASSETS.md](ASSETS.md). P03 prüft die resultierende Oberfläche und Barrierefreiheit auf Geräten. Eine öffentliche Verbreitung setzt die Klärung der verwendeten IP und Assets voraus.

## Build und Verifikation

```sh
python3 scripts/verify_assets.py
./gradlew lintDebug testDebugUnitTest :core:simulation:test :app:assembleDebug \
  :app:assembleDebugAndroidTest :core:data:assembleDebugAndroidTest
```

Der Gradle-Wrapper prüft die Distribution per SHA-256. Der Workflow pinnt Actions, Temurin und die Build-Tools. Debug-Schlüssel entstehen pro Build-Umgebung, daher können die signierten APK-Dateien trotz gleicher Quellen unterschiedliche Hashes haben.

Die Ergebnisse der finalen Abnahme werden hier nachgeführt.
