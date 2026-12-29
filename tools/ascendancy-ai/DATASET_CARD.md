# Datensatzkarte · ASCENDANCY AI 0.2

Deutsche Gespräche zwischen einer spielenden Person und einer erfundenen Figur. Jede Zeile ist ein ganzes Gespräch: ein Steckbrief und zwei bis sechs Wortwechsel.

| Teil | Zeilen | Aufgabe |
| --- | ---: | --- |
| `train` | 3.155 | Stufe 1: Gespräche, Selbstkenntnis, Lesen des Steckbriefs |
| `weiter` | 1.168 | Stufe 2: Reagieren, wenn jemand erzählt statt fragt |
| `schluss` | 842 | Stufe 3: Grüße, Einwürfe und Fragen, wie man sie im Spiel tippt |
| `val` | 148 | Auswahl, nie gelernt |
| `pruefung/uebung.txt` | 24 | Selbstkenntnis beim Entwickeln |
| `pruefung/selbst.txt`, `verlauf.txt`, `fremd3.jsonl` | 70, 25, 100 | Schlussprüfung, eingefroren vor dem ersten Training |
| `pruefung/fremd4.jsonl` | 100 | Neue Ziehung nach den letzten Korrekturen, einmal benutzt |

Die Themengruppen von `val` kommen in Stufe 1 nicht vor. Stufe 2 und 3 mischen Beiwerk aus dem ganzen Vorrat, darunter auch einzelne Antworten aus `val`. Deren Fehlerwert ist dort also nicht mehr ganz unabhängig. Die Schlussprüfungen sind davon nicht betroffen, `pruefer.py` sucht nach Überschneidungen.

## Herkunft

| Quelle | Rechte |
| --- | --- |
| `daten/gespraeche1–4.txt`: 226 zusammenhängende Gespräche | Für dieses Projekt von Claude (Anthropic) im Auftrag geschrieben |
| `daten/leben.txt`: 92 Lebensläufe mit Antworten | Wie oben |
| `daten/spielnah.txt`, `erzaehlt.txt`, `alltag*.txt`, `dienst.txt`, `lage*.txt` | Wie oben |
| `daten/tatoeba.txt`, `tatoeba_erzaehlt.txt`: Satz aus [Tatoeba](https://tatoeba.org), Antwort eigens geschrieben | Sätze CC BY 2.0, Satznummer an jeder Zeile |
| `lesen.py`: Leseübungen mit wechselnden Angaben | Eigener Code, Bausteine wie oben |
| `daten/passung.json`: wie gut jede Antwort zu ihrer Frage gehört | Mit dem untrainierten Boldt gemessen, siehe `passung.py` |

Es gibt keine Chats echter Personen, keine Texte aus Filmen oder Spielen und keine Massen von Ausgaben eines fremden Dienstes. „Von Claude geschrieben“ heißt offen gesagt: Die Antworten stammen von einem Sprachmodell, das auch dieses Spiel programmiert, nicht von einem Menschen.

## Grenzen

- **Kein unabhängiger Prüfer.** Nur die Tatoeba-Sätze stammen von anderen, und auch deren Antworten bewertet hier kein Mensch.
- **Kurze Antworten.** Im Mittel neun Wörter.
- **Trost, Liebe und Gewalt** kommen nur vorsichtig vor. Im Spiel antworten dort die Regeln.
