# Implementierungsstand · V0.2.0 The Living Galaxy

Arbeitsbranch `codex/v0.2-living-galaxy`, Basis `antigravity/v0.1.1-premium` bei `bce051332ccee39287a0164341800d309ddf9a6a`. Version `0.2.0`, VersionCode `3`, Application-ID `com.goldenunicorn24.republicascendancy`.

## Umgesetzt

- Eine gemeinsame Spielwelt mit politischen Fraktionen, Organisationen, Mitgliedschaften, Personen, Posten und Mandaten. Start mit vier Rollen, Karriere, Sandbox-Reserven und separatem Kreativ-Regelprofil.
- 71 Systeme, 143 Himmelskörper, 136 NPCs, neun Kartensektoren und zwei getrennt geführte Verbände und Werften. Lokale Vorräte und Produktionsprofile, dynamische Engpässe, Szenario-Kalender und Abstufung der Kartenbeschriftung.
- Scopes für Flotten und Werften, Stellvertretung mit befristeten Vollmachten, Ausbildung, Bewerbung, Empfehlung, Ernennung, Beförderung, Versetzung und Austritt aus einem Amt. Eigene Organisationen mit Gründungskosten, Mitgliedern und Leitungsstellen. Kreativmodus mit gezielter Bearbeitung von Stammdaten und Organisationsnamen.
- Charakter- und Organisationsakten in RepublicOS, gerichtete Beziehungen mit Voraussetzungen und Wartezeiten, Offline-Utility-KI mit Tagesbudget und gemeinsame, validierte Befehle. Chronik, Ereignisse und Erinnerungen, Personal- und Lagekanäle im HoloNet.
- Eigenständige Vollbildkarte, Systemakte neben der Karte im Querformat, Systemverzeichnis, Regions- und Routeneinstellungen, gemessene Labelkollisionen und fraktionsbezogene Filter. Globale Suche mit neuen Typen, Favoriten und zuletzt geöffneten Akten.
- Formatmigration für V0.1.0/0.1.1 mit transaktionaler Sicherung der Originalbytes. Alte Reisen, Fertigung, Flotten, Schiffe, Zeit, Konten, Personenname, Porträt und HoloNet-Berichte bleiben erhalten. Die geprüften WebP-Assets und ihr Manifest wurden übernommen.

## Teilumfang und Folgeausbau

- Regionale Grenzen, namentlich belegte Hyperraumrouten, die vollständige Lore-Prüfung aller Katalogeinträge und kriegsbedingte Veränderungen der politischen Kontrolle bleiben offen. Die spielbare Karte verwendet eine schematische Geografie und klar deklarierte Szenariowerte.
- Granulare Organisationsbeziehungen, Handel zwischen Organisationen, Projekte über den vorhandenen Werftablauf hinaus und Vertragsabschluss haben noch keinen vollständigen Spielablauf. Vertragsfristen und organisatorische Konten liegen im Weltmodell.
- Die Karriere unterstützt Wechsel über Dienstposten. Zusätzliche Karrierepfade, Auszeichnungen, Ehe, Nachfolge und ein tieferes ziviles Privatleben bleiben offen. Das erste NPC-Verhalten ist auf Bewerbungen, Ernennungen, Training und Kontaktpflege begrenzt.
- Die Historie hat feste Detailfenster und ein Jahresarchiv. Historische Karten, erweiterte im Hintergrund fortlaufende Konflikte, UI-Frameprofiling und Ressourcenmessung auf Android-Hardware bleiben ausstehend.

## Build und Verifikation

```sh
python3 scripts/verify_assets.py
./gradlew lintDebug testDebugUnitTest :core:simulation:test \
  :app:assembleDebug :app:assembleDebugAndroidTest :core:data:assembleDebugAndroidTest -DcaptureQa=true
```

Der JVM- und Android-Build verwendet JDK 21, SDK 35 und Build Tools 35.0.0. Details zur Messung stehen im [Performancebericht](PERFORMANCE_REPORT.md). Das [QA-Protokoll](qa/README.md) verlinkt die gerenderten Ansichten. Die Debug-APK wird als lokaler Entwicklungsbuild und als CI-Artefakt ausgeliefert.
