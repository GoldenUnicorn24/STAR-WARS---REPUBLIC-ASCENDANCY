# Architektur · V0.2.3

| Modul | Verantwortung |
| --- | --- |
| `:core:model` | Serialisierbarer `WorldState`, IDs, abgeleitete Entity-Indizes, Berechtigungsprüfung, Szenario, Kalender und Chronik |
| `:core:simulation` | Zentrale `Simulation.dispatch` für Spieler und NPCs, Flug- und Bauangebote, Karriere- und Organisationsaktionen, zeitgesteuerte Zustandsübergänge |
| `:core:data` | Formatversionen, Integritäts- und Referenzprüfung, SQLite, Export und Import, Porträt-Import |
| `:core:designsystem` und `:app` | RepublicOS-Tokens und Komponenten, Compose-Akten, Karte, Suche und Präsentation der Welt |

`CampaignRepository` serialisiert Änderungen über einen Mutex. Die Simulation läuft auf `Dispatchers.Default`, SQLite und Dateivorgänge auf `Dispatchers.IO`. Akten, Suchergebnisse und HoloNet lesen dieselben Objekte per stabiler ID. Ein Schiff referenziert genau einen Verband. Detachements übernehmen dessen Organisationszuordnung und behalten die Schiffs-ID.

## Befehle und Zeit

Ein Command wird vollständig geprüft, bevor er einen neuen Weltzustand liefert. Autorität folgt einem aktiven Dienstposten mit Mitgliedschaft, Rang, Organisationsbereich und zugehöriger Rolle. Abgeleitete Rechte aus Vollmachten gelten während der Laufzeit und hängen weiter vom Amt der ausstellenden Person ab. Der Empfang derselben Command-ID verändert den Zustand höchstens einmal. NPCs verwenden tagesgebundene IDs mit begrenzter Aufbewahrung.

`Simulation.advance` springt bis zur nächsten relevanten Stunde. Ankünfte, Bauabschlüsse, Korridorereignisse, Geburtstage, Amtsfristen und Monatsübergänge werden beim Überschreiten ihrer Termine in gleichbleibender Reihenfolge verarbeitet. Ein tägliches Budget begrenzt NPC-Entscheidungen. Uhr und Ereignisregeln verwenden Spielstunden, Autospeicher verwenden zusätzlich eine monotone Laufzeituhr.

## Speicherformate

SQLite-Schema 1, Speicherformat 4 und Szenario 2 werden unabhängig geführt. Der JSON-Umschlag trägt weiterhin SHA-256 und ein 16-MiB-Limit. Beim Laden der Formate 1 und 2 wird zuerst der alte Weltzustand geprüft. Die Migration ergänzt Orte, Personen, Mitgliedschaften, Zuständigkeiten und einen Karriere-Regelsatz. Bestehende IDs und aktive Aufträge bleiben erhalten. SQLite schreibt Sicherung der Originalbytes und neuen Autospeicher zusammen in einer Transaktion. Manuelle Altstände werden beim Wiederherstellen migriert. Beschädigte Stände bleiben für Wiederherstellung und Diagnose erhalten.

Spielerbefehle und bedeutende Zeitereignisse schreiben einen unmittelbaren Autospeicher. Ruhige Zeitschritte werden in der App spätestens nach sechs Sekunden laufender Simulation sowie bei Pause und Hintergrundwechsel gespeichert. Ein abrupter Prozessverlust kann Fortschritt seit dem letzten Checkpoint kosten. Drei gültige Autospeicher rotieren weiterhin. Werft, Flotte, Person und Chronik erhalten Indizes im Bedarf ihrer jeweiligen Abfragen. Vollständige JSON-Snapshots bleiben das Austausch- und Checkpointformat.

Historie wird schrittweise verdichtet. Die jüngsten 512 Weltereignisse behalten Details. Bis zu 384 ausgewählte Meilensteine bleiben als durchsuchbare Einzelereignisse erhalten. Jahreszähler fassen ältere Ereignisse zusammen. Handel und tägliche Buchungen haben eigene Fenster. Archivierte Ledger-Beträge bleiben in einer fortgeführten Summe nachvollziehbar.

## 0.2.3 · Identität und Sicherung

[Personenidentität](CHARACTER_IDENTITY_ARCHITECTURE.md) beschreibt den einzigen Auflösungspfad. Der Codec meldet auch Änderungen innerhalb von Format 4 über `needsBackup`. Die Slot-Vorschau liest ohne Veröffentlichung oder Speichervorgang. Die bestehende Migration und Sicherung bleiben vom SQLite-Schema unabhängig.

Format 4 speichert Systeme je Schiff, Verbandsebene, beteiligte Schiffs-IDs neuer Meldungen und das optionale Reparaturziel eines Werftauftrags. Beim Lesen von Format 1–3 ergänzt der Codec fehlende Klassendefinitionen. Er übernimmt den Rumpfzustand als Startwert für anwendbare Systeme. Die Besatzung startet auf Sollstärke, der Vorrat bei 100. Laufende Reisen sind bereits bezahlt. Es erfolgt keine rückwirkende Abbuchung. Originale bleiben im Wiederherstellungsslot. Der ältere Client kann nur die alte Datei öffnen.
