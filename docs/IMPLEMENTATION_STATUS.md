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

- Build-Commit `bfc0f33c7d37fc70312a2212bcf425b2d2b40ee9`. Der separate saubere Checkout von `83f169e026e5c3f26c4ba2bc29a88706023a3936` baute App und beide Android-Testpakete mit Temurin 21.0.5+11, SDK 35 und Build Tools 35.0.0. Der anschließende Build mit Kontrast-, Splashscreen- und Überlaufkorrektur bestand erneut Lint und JVM-Tests.
- 16 JVM-Tests bestanden. Sie prüfen Kosten, Bestände, Ämter, doppelte Commands, Reisezeiten, Flottenzuordnung, Krisenfolgen, deterministische Ticks, 1/5/20 simulierte Jahre mit drei Seeds, Zahlenüberlauf, JSON-Roundtrip und Altformat.
- Lint meldet null Fehler. Die verbleibenden Warnungen betreffen verfügbare neuere Abhängigkeiten, das API-33-Attribut für Predictive Back und den Hinweis auf Backup-Regeln für Android 11 und älter. Automatische Backups sind über `allowBackup=false` deaktiviert.
- Die Asset-Prüfung bestätigte 14 Manifest-Einträge und ein eingebundenes Entwicklungsbild.
- Die APK ist mit Androids v2-Schema debug-signiert. SHA-256 `49fe2bd895429ec9c8f38b99cdc5b1dfb0f9e888023c133722e8022465b91c7f`.
- GitHub Actions startete den Runner wegen der Zahlungs- oder Ausgabeneinstellungen des Kontos nicht. Der alternative Upload eines privaten Release-Assets wurde mit HTTP 401 abgewiesen. Die signierte APK und die Prüfsumme stehen als lokale Download-Dateien bereit. [CI-Lauf](https://github.com/GoldenUnicorn24/STAR-WARS---REPUBLIC-ASCENDANCY/actions/runs/49172376609)

### Geräteabnahme

Der Android-15-Emulator war im Flugmodus. Der Entwicklungsbuild aus dem sauberen Checkout wurde installiert und bis zum sichtbaren Hauptmenü gestartet. Auf dieser Basis wurden der Startbildschirm und die Textkontraste korrigiert. Die korrigierte APK wurde installiert. [Aufnahme und Prüfprotokoll](qa/README.md)

Beide Instrumentierungsläufe endeten mit `Process crashed`. Die Android-Systemprotokolle zeigten wiederholte Startzeitüberschreitungen in Systemdiensten und im instrumentierten Prozess. Daher sind die vollständige Geräte-Spielschleife, Rotation und Wiederherstellung nach Prozessende weiterhin offen. Die Simulations-, Format- und Integritätsprüfungen liefen auf der JVM.
