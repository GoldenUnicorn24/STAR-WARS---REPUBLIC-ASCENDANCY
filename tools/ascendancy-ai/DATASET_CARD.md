# Datensatzkarte · ASCENDANCY AI 0.1

Kurze deutsche Gespräche zwischen einer spielenden Person und einer erfundenen Figur. Jede Zeile enthält, wer die Figur ist, was sie gerade weiß, was gesagt wurde und welche Antwort passt.

| Teil | Zeilen | Themengruppen | Aufgabe |
| --- | ---: | ---: | --- |
| Training | 5.801 | 256 | Lernen |
| Auswahl | 347 | 57 | Entscheiden, welcher Zwischenstand besser ist |
| Test | 238 | 45 | Einmal am Ende |
| Schlussprüfung | 120 | 10 | Eingefroren vor dem ersten Training, einmal am Ende |
| Fremdsätze | 60 | – | Zufällig aus Tatoeba gezogen, einmal am Ende |

Die Zahl der Zeilen sagt wenig: Viele Fragen stehen zweimal darin, einmal mit anderer Figur. Verschiedene handgeschriebene Antworten im Training sind es 2.954.

## Herkunft

| Quelle | Zeilen im Training | Rechte |
| --- | ---: | --- |
| `daten/alltag*.txt`, `dienst.txt`, `lage*.txt`: Frage und Antwort | 2.134 | Für dieses Projekt von Claude (Anthropic) im Auftrag geschrieben |
| `daten/tatoeba.txt`: Frage aus [Tatoeba](https://tatoeba.org), Antwort eigens geschrieben | 2.046 | Fragen CC BY 2.0, Satznummer steht an jeder Zeile. Antworten wie oben |
| `fakten.py`: Fragen zu Ort, Vorrat, Rang, Auftrag und anderem mit wechselnden Angaben | 1.296 | Eigener Code |
| `muster.py`: wiederkehrende Gesprächsformen mit wechselnden Themen | 325 | Eigener Code |

Es gibt keine Chats echter Personen, keine Texte aus Filmen oder Spielen und keine Ausgaben eines fremden Sprachdienstes in Massen. „Von Claude geschrieben“ heißt offen gesagt: Die Antworten stammen von einem Sprachmodell, das auch dieses Spiel programmiert, nicht von einem Menschen.

**Vorstufe, getrennt vom eigenen Datensatz:** 9.362 Wechselreden aus 514 deutschsprachigen Büchern von Project Gutenberg. Alle genannten Personen, auch Übersetzer, sind vor 1955 gestorben. Titel und Namen stehen in [`quellen/gutenberg.json`](quellen/gutenberg.json).

## Aufteilung

- Ganze Themengruppen kommen in genau einen Teil, nicht einzelne Zeilen. `daten/aufteilung.json` hält das fest und lag vor dem ersten Training fest.
- Später ergänzte Themen kamen nur ins Training oder in die Auswahl. Schlussprüfung und Fremdsätze sind seit 06:27 Uhr unverändert, also vor jedem Training. Im Test hat der Erzeuger später bei fünf der 238 Zeilen eine andere Musterantwort gezogen, die Themengruppen blieben gleich.
- `pruefer.py` sucht gleiche und ähnliche Fragen über alle Teile hinweg und bricht bei einem Fund ab. Es prüft außerdem Form, Länge, Anrede, erfundene Zahlen und verbotene Zusagen.

## Grenzen

- **Kein unabhängiger Prüfsatz.** Schlussprüfung und Training hat derselbe Verfasser geschrieben. Nur die 60 Fremdsätze stammen von anderen, und auch deren Antworten bewertet hier kein Mensch.
- **Tatoeba ist Alltag, nicht Weltraum.** Die Sätze machen das Modell gesprächiger, bringen ihm aber nichts über das Spiel bei.
- **Kurze Antworten.** Im Mittel neun Wörter, höchstens 21. Lange Erklärungen lernt das Modell daraus nicht.
- **Trost, Liebe und Gewalt** kommen nur als Abwehr oder vorsichtige Rückfrage vor. Im Spiel antworten dort weiter die Regeln.
