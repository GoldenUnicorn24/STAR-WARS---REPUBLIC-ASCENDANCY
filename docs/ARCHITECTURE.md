# Architektur der Foundation

## Autorität und Abhängigkeiten

`:core:model` hält serialisierbare Entitäten, Referenzen, Version und Startdaten. `:core:simulation` ist ein reines JVM-Modul mit Vorschauen, Commands und diskreten Stundenticks. `:core:data` serialisiert Änderungen über einen Mutex. Die Simulation läuft auf dem Default-Dispatcher, SQLite und Dateioperationen auf IO. `:app` projiziert den zuletzt bestätigten Snapshot und hält Navigationszustand. `:core:designsystem` definiert Farben, Typografie, Komponenten, Symbole und Bewegung. Es besitzt keine Spielregeln.

```mermaid
flowchart LR
    UI[Compose und ViewModel] -->|Command mit ID| Daten[CampaignRepository]
    Daten -->|prüfen und auswerten| Engine[Regeln und Stundenticks]
    Engine --> Welt[WorldState]
    Daten -->|Transaktion| SQLite[(SQLite)]
    Daten -->|StateFlow nach Commit| UI
    Art[Asset-Katalog] -->|Asset-ID| UI
```

Ein Command prüft Mandat, Zustand, Verfügbarkeit und Bestände gegen den aktuellen Snapshot. Der Flugauftrag kann zusätzlich den bestätigten Routenvorschlag vergleichen. Erfolg erzeugt einen neuen Snapshot mit Auftrag, Buchung, Meldung und verbrauchter Command-ID. SQLite veröffentlicht diesen Stand erst nach erfolgreicher Transaktion. Gleichzeitige Aktionen und Ticks sehen eine konsistente Reihenfolge. Gebuchte Ressourcen sind ganzzahlig. Jedes Schiff referenziert exakt einen Verband. Reise und Fertigung haben feste Stundenmarken. Routen über separatistisch kontrollierte Systeme sind für republikanische Flüge gesperrt.

Der Scheduler führt pro Impuls bis zu 100 Stundenticks in fester Reihenfolge aus. Die aktive Kampagne und der Vordergrund steuern Impulse. Ein Kampagnenstart, ein Laden und ein Prozessneustart starten pausiert. Das Vorspulen wird bei einer weiter akuten Vulpter-Störung unterbrochen, sofern die Einstellung aktiv ist. Derselbe Startzustand und dieselbe Folge von Befehlen und Ticks ergeben denselben Spielstand. Die wöchentliche Handelsmeldung zieht ihr System aus Seed und Kalenderwoche.

## Speicherung

SQLite-Schema 1, Speicherformat 2 und Szenarioversion 1 entwickeln sich unabhängig. Ein exportierbarer Umschlag enthält die Version, den JSON-Zustand und dessen SHA-256-Prüfsumme. Der Decoder prüft Größenlimit, Integrität, IDs, Referenzen und zentrale Invarianten. Vor dem Umschreiben eines lesbaren Formats 1 wird eine Sicherung der Originalbytes gespeichert. Das Format-1-Testfixture repräsentiert ein Dokument ohne Porträtfeld. V0.1 ist der erste ausgelieferte Stand.

Drei gültige Autospeicher rotieren. Manuelle Sicherungen und erhaltene beschädigte Dateien greifen auf getrennte Zeilen zu. Beim Wiederöffnen wird der jüngste intakte Autospeicher gesucht. Laden eines manuellen Slots erzeugt eine neue aktive Autosicherung. Ein neues Spiel sichert zuvor den letzten aktiven Stand. Import und Export laufen über Androids Dateiauswahl. Der Porträtimport schreibt den bestätigten Mittelausschnitt als JPEG neu und speichert ihn mit dem Spielstand. Dadurch bleiben Orientierung und Ausschnitt beim Export erhalten, während ursprüngliche Metadaten entfallen.

## Erweiterung ab P04

| System | Vorgesehener Anschluss an dieselbe Welt |
| --- | --- |
| Charaktere, Karriere, Beziehungen | Personen und Ämter um Fähigkeiten, Akten, Beziehungsentitäten und Bewerbungskommandos erweitern. Rechte an Amt, Mandat und Eigentum binden. |
| Galaxis und Planeten | Systeme, Besitz und Kontrolle beibehalten. Himmelskörper, Sektoren, Versorgung und Fraktionswissen über eigene IDs referenzieren. Graph und Kalender bei größerer Karte indexieren. |
| Militär und Schlachten | Verbände, einzelne Schiffe, Werften und Reiseaufträge vertiefen. Taktische Instanzen referenzieren dieselben Einheiten. Ein validiertes Ergebnis übernimmt Verluste und Folgen atomar in die Welt. |
| Wirtschaft, Firmen und Börse | Das Dienstkonto und seine Bewegungen in bilanzierte Mehrkontenbuchhaltung migrieren. Markt, Lager, Verträge und Orderbuch mit festen Geldeinheiten modellieren. |
| Politik, Recht und Diplomatie | Organisationen, Gesetze, Mandate, Abstimmungen und Verträge liefern Eingaben für die vorhandene Rechteprüfung. Verträge ändern dieselbe Fraktions- und Systemlage. |
| Forschung | Projekte, Voraussetzungen und Forschungskosten mit Anlagen, Personen, Klassen und Konten per ID verbinden. |
| Jedi und Geheimdienst | Ausbildung, Aufträge und Informationsqualität referenzieren die Personalakte und dieselben Systeme. Aussagen aus beobachtetem Wissen ableiten. |
| Delegation und NPC-KI | Zeitlich begrenzte Planungsbudgets. Empfehlungen und Aktionen aus jeweils bekanntem Zustand ableiten. Delegierte Commands durchlaufen dieselbe Validierung mit einer expliziten Vollmacht. |
| HoloNet und Chronik | Meldungen, Akten und Ursachen über IDs verbinden. Antworten als validierte Commands. Ältere Buchungen und Meldungen bei größerem Umfang indexieren und archivieren. |
| Szenario-Studio | Versionierte Inhalte gegen Referenzen, Rollen, Kosten und Effekte prüfen. Vorschau in einem separaten Slot. Karriere, Sandbox und Kreativmodus erhalten explizite Regelprofile. |

Kanonische Namen und der zeitliche Rahmen dienen der Orientierung. Kartenkoordinaten, Routen, Startwerte, der Vulpter-Vorfall und die Personen sind Spielannahmen dieser Kampagne. Die beschriebenen Erweiterungen sind spätere Entwurfsentscheidungen. Die Foundation speichert vollständige Snapshots und verwendet lineare Sammlungen für die kleine Startwelt. Archivierung, segmentierte Simulation und Richtwerte für große Welten erfordern eigene Messungen.
