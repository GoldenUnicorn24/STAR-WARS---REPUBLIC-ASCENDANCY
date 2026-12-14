# Personenidentität in 0.2.3

Eine Personenansicht ruft `PersonPortrait(world, personId, size)` auf. Der Resolver sucht die ID ausschließlich in `world.peopleById`. Ein unbekannter Verweis liefert keine Person. Der ungespeicherte Entwurf hat eine eigene Vorschau. Die Slot-Vorschau liest die ausgewählten Originalbytes unter der Repository-Sperre, ohne die aktive Welt zu wechseln.

| Fall | Quelle | Bei Ausfall |
| --- | --- | --- |
| ID entspricht `playerId` | ausschließlich `world.portrait` | Initialen |
| NPC mit gespeicherter ID | geprüfte Portraitvariante derselben Asset-ID | Initialen |
| Neuer NPC oder Altstand ohne Zuordnung | einmalige Initialisierung über `PortraitAssignments` | Initialen bei unbekannter Kategorie |

Die 16 individuellen IDs und die 12 Pool-IDs des Szenarios sind fest definiert. Bei der Initialisierung entscheidet zunächst eine explizite ID, dann die individuelle Personen-ID, sonst Geschlecht und Dienstbereich. Für die drei Navy-Varianten je Geschlecht wird einmalig FNV-1a auf die Personen-ID angewendet. Ein fehlendes Asset löst keine Neuwahl aus. Für bisher ungespeicherte Zuordnungen kann sich das alte, situationsabhängige Gesicht einmal ändern. NPC-Einzeluploads sind im Datenmodell nicht vorhanden.

Die bestehende Serialisierung von `Person.portrait` genügt für NPCs. Format 4 kommt wegen der zusätzlichen Schiffs- und Auftragsdaten zum Einsatz. Nach der Prüfung der SHA-256-Summe und ggf. der Migration von Format 1/2 ergänzt der Codec fehlende IDs. Defektes Base64, falsche JPEG-Kennung oder übergroße Portraitstrings werden bei intaktem Umschlag entfernt. Die Datenbank sichert beim Laden geänderter Daten den Originalstand zusammen mit dem neuen Autosave in einer Transaktion. Bei beschädigter Prüfsumme gilt weiterhin die normale Recovery. Ein gültiger JPEG-Anfang garantiert kein dekodierbares Bild. Die Anzeige prüft Format und Abmessungen vor der Pixeldetaildekodierung und fällt auf Initialen zurück.

Import bis 12 MiB, 64 bis 16.384 Pixel pro Achse, Arbeitsbild mit Sampling, EXIF-Orientierung vor dem Zuschnitt. Vorschau und Encoder verwenden dasselbe Quellrechteck. Erst Bestätigung schreibt ein neu kodiertes JPEG bis 512 × 512 Pixel und 288.000 Byte. Die App speichert keine Quelldatei. Exporte enthalten das Bild und sollten privat bleiben.

Der private LRU hält maximal drei Bilder. Der Schlüssel kombiniert Personen-ID und Referenz des unveränderlichen Uploadobjekts. Simulationstakte teilen die Referenz. Ein Ladevorgang oder Ersetzen erzeugt eine neue Instanz, auch bei gleichem Seed und gleicher Spieler-ID. Compose verwirft den Bildzustand beim Schlüsselwechsel. Öffentliche Assets bleiben im separaten, größenbeschränkten Pfadcache.
