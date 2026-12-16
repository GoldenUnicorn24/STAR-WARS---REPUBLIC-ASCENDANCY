# RepublicOS 6

Ruhige, klare Bedienung in der Welt der Klonkriege. Bilder dort, wo sie Stimmung geben (Hauptmenü, Geschichte, Schiffsakte, Bericht), kompakte Zeilen dort, wo verwaltet wird.

## Regeln

1. **Eine Hauptaktion je Ansicht.** Nur sie ist gefüllt. Sie folgt der Lage: Bei einem Verband im Gefecht heißt sie „Gefecht öffnen“, sonst „Kurs setzen“.
2. **Eine Unternavigation je Bereich.** Was in der Reihe oben steht, erscheint nicht noch einmal als Kachel.
3. **Listen sind Zeilen mit Haarlinie.** Karten nur für einzelne Dinge, die für sich stehen.
4. **Erst das Ergebnis, dann der nächste Schritt, dann Einzelheiten.** Einzelheiten klappen an Ort und Stelle auf.
5. **Ein gesperrter Knopf nennt den Grund.** Bei fehlenden Mitteln: Preis, Bestand, Fehlbetrag und frühester Zeitpunkt.
6. **Farbe nie allein.** Immer steht ein Wort, eine Zahl oder eine Form dabei. Im Gefecht: Punkt für eigene, Raute für gegnerische Schiffe.
7. **Keine Deko-Beschriftung.** Großbuchstaben nur für die kleine Zeile über einem Titel.

## Bedeutungen (`Os`, `RepublicOS6.kt`)

| Name | Bedeutung |
| --- | --- |
| `ground`, `panel`, `raised`, `line` | Ebenen von hinten nach vorn |
| `text`, `quiet`, `faint` | Haupttext, Erklärung, Randnotiz |
| `action` | antippbar oder in Arbeit |
| `good`, `warning`, `danger`, `locked` | in Ordnung, beachten, gefährdet, nicht verfügbar |
| `condition(wert)` | ab 70 gut, ab 40 beachten, darunter gefährdet |
| `xs s m l xl` | 4, 8, 12, 16, 24 dp. Seitenrand 18 dp |
| `touch` | 48 dp, kleinste Berührungsfläche |
| `QUICK`, `NORMAL`, `CALM` | 120, 180, 240 ms |

Bewegung läuft über `republicMotion`. Die Einstellung im Spiel und die des Systems schalten sie ab.

## Bausteine

| Baustein | Zweck | Beispiel |
| --- | --- | --- |
| `SubNavigation` | Register eines Bereichs | Kommando: Übersicht, Flotten, Truppen, Produktion, Einsätze |
| `OsSection` | Abschnitt mit höchstens einer Aktion | „Deine Verbände · Alle Flotten“ |
| `KeyFigures` | drei oder vier Werte ohne Kästen, bei großer Schrift untereinander | Bereitschaft, Schiffe, Soldaten, Credits |
| `OsRow` | Zeile mit Bild, zwei Textzeilen, Wert und Zustand, auch auswählbar | Schiffsliste, Werftkatalog |
| `Disclosure` | Einzelheiten auf Wunsch | Wirkung der Waffen im Bericht |
| `ListTools` | Suche, Filter und Sortierung in einem Block | Flotten, Truppen, Kontakte |
| `FactLine` | Bezeichnung links, Wert rechts | Standort, Besatzung |
| `StateMark` | Zustand mit Symbol und Wort | „Werftplatz frei“ |
| `BarType` | feste Leisten wachsen bis 1,25-fache Schrift, Inhalte ohne Grenze | Hauptnavigation, Kopfzeile |
| `SeriesSheet` | Mengenbestellung mit echter Vorschau | Schiffe, Staffeln, Ausbildung |

Die Farbwerte selbst stehen weiter in `Republic`. Ältere Bausteine (`Premium…`, `Republic…`) bleiben gültig, neue Ansichten nutzen die Liste oben.

## Zustand

Jeder Bereich und jedes Register behält Suche, Filter, Auswahl und Stelle. Akten behalten Reiter und Stelle, solange sie im Stapel liegen. Die Karte behält Ausschnitt und Zoom zwischen Karte, Liste und Vollbild.

## Schreibweise

Zahlen deutsch gruppiert (14.000), Zeit als Tage und Stunden, Datum in VSY. Knöpfe nennen die Handlung („Für alle anordnen“), nicht „OK“.
