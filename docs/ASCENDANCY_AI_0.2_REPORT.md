# ASCENDANCY AI 0.2 · Bericht

28.12.2026, 13:45 bis 29.12.2026

**fine-tuned from `Boldt/Boldt-1B-IT-Preview`, Revision `5140b1e10303518cefaec8750f31f4398a80f74d` (Apache-2.0)**

## Anlass

„Die KI ist schlecht verbessere sie.“ Gestört hatten drei Dinge: Die Antwort passt nicht zur Frage, die Figur weiß nichts über sich, und die KI kommt kaum zu Wort. Erlaubt waren etwa 500 MB.

## Ergebnis

| 100 fremde Alltagssätze, was im Spiel zu lesen ist | Note 1–5 | passt | Unsinn |
| --- | ---: | ---: | ---: |
| 1.3.1 mit ASCENDANCY AI 0.1 (Ziehung 3) | 2,72 | 34 % | 22 % |
| 1.3.2 mit ASCENDANCY AI 0.2, vor den letzten Korrekturen (Ziehung 3) | 3,22 | 49 % | 11 % |
| **1.3.2 mit ASCENDANCY AI 0.2, ausgelieferte Datei (Ziehung 4, neu)** | **3,41** | **48 %** | **5 %** |

- **Bewertet hat Claude**, der auch Daten und Regeln geschrieben hat. Einen menschlichen Prüfer gab es nicht. In Ziehung 3 war verdeckt, welche Antwort von welcher Fassung stammt. In Ziehung 4 war nichts verdeckt.
- **Zeile 1 und 3 sind verschiedene Sätze.** Direkt vergleichbar sind nur Zeile 1 und 2. Ziehung 3 hatte Fehler gezeigt und taugte danach nicht mehr als Prüfung, darum die neue Ziehung.
- **Der Maßstab war strenger als bei 0.1.** Damals standen für das Zusammenspiel 47 % im Bericht, dieselbe Fassung kommt hier auf 34 %. Es waren andere Sätze und ein anderer Vergleich daneben.

| Kennt die Figur sich selbst? 70 Fragen mit Angaben, die im Training nicht vorkamen | richtig |
| --- | ---: |
| ASCENDANCY AI 0.2, ausgelieferte Datei | 57 von 70 |

Gezählt hat ein Programm nach vorher festgelegten Wörtern. 0.1 hatte bei Fragen zur Lage 3 von 18 richtig.

| Hört sie zu? 25 kurze Gespräche, bewertet wird die letzte Antwort | passt | Unsinn |
| --- | ---: | ---: |
| ASCENDANCY AI 0.2, ausgelieferte Datei | 5 von 25 | 0 |
| Dasselbe Modell in der größeren Datei, siehe unten | 11 von 25 | 0 |

| Wer antwortet? | Regeln | KI |
| --- | ---: | ---: |
| 1.3.1, 100 fremde Sätze | 39 | 61 |
| 1.3.2, 100 fremde Sätze | 8 | 92 |

## Was sich geändert hat

1. **Größeres Grundmodell.** 1,2 Milliarden Gewichte statt 129 Millionen. Es wurde an der Humboldt-Universität zu Berlin auf Deutsch trainiert und versteht Zusammenhänge schon von Haus aus.
2. **Jede Figur hat einen Lebenslauf.** Familie, Werdegang, Lieblingsessen, Abneigung, Angst, Wunsch und Eigenheit folgen fest aus der Person (`NpcLife.kt`). Nichts davon steht im Spielstand, und es bleibt immer gleich. Bekannte Figuren bekommen nichts angedichtet, und wer Verwandte in der Kampagne hat, bekommt keine zweite Familie.
3. **Das Modell weiß mehr.** Es liest außerdem Alter, Heimat, Tageszeit, Name und Rang des Spielers, wie beide zueinander stehen, und die letzten sechs statt zwei Zeilen.
4. **Die KI führt das persönliche Gespräch.** Früher sprang sie nur ein, wo die Regeln rieten. Jetzt behalten die Regeln, was Folgen hat: Befehle, Termine, Berichte, Laufbahn, Beziehung, dazu Kummer, Gewalt und Nähe.
5. **Tatsachen werden geprüft.** Fragt man nach Name, Alter, Ort oder Heimat, muss die Antwort die richtige Angabe enthalten. Sonst antworten die Regeln.
6. **Weniger Fehlgriffe der Regeln, auch ohne Modell.** „Trinken Sie normalerweise Tee?“ löst keinen Terminvorschlag mehr aus.
7. **Schneller im Verlauf.** Was das Modell von der Figur schon gelesen hat, liest es bei der nächsten Nachricht nicht noch einmal.
8. **Ruhigere Anzeige.** Während das Modell schreibt, steht „… schreibt“. Vorher erschien erst die Regel und wurde dann ausgetauscht.

## Die Datei

| | |
| --- | --- |
| Name | `ASCENDANCY-AI-0.2.gguf` |
| Größe | 519.263.456 Bytes. Die Stufe IQ3_XS wäre gleich groß, schrieb auf dem Prüfrechner aber nur halb so schnell |
| SHA-256 | `b48a1862d03321bc5d5f2e15ef947a776b3e0d9f4953ade13998e25f6114657e` |
| Quantisierung | Q3_K_S mit Wichtigkeitsmessung, Ein- und Ausgabeschicht in Q3_K, llama.cpp `3829b077cece59f7c68d2a09f4f2897e6a678c6a` |
| Übergabe | Privat, in zwei Teilen zu je 259.631.728 Bytes. Die App fügt sie beim Import zusammen. Nicht im Repository, nicht in der App, nirgends veröffentlicht |

Beim Import liegt kurz eine zweite Kopie auf dem Telefon, also rund 1,1 GB. Das Modell 0.1 kennt die App nicht mehr und löscht ihre Kopie davon.

### Warum diese Größe

Zuerst war die Datei 545 MB groß. So große Dateien lassen sich hier nicht übergeben, darum sind Ein- und Ausgabeschicht jetzt gröber gerundet. Danach liefen die Schlussprüfungen noch einmal.

| Vergleich | 545 MB | 519 MB |
| --- | ---: | ---: |
| Ziehung 4: passt / Unsinn (nicht verdeckt, an zwei Terminen bewertet) | 59 % / 5 % | 48 % / 5 % |
| Ziehung 3: passt / Unsinn (verdeckt, gemischt, ein Termin) | 49 % / 5 % | 49 % / 6 % |
| Selbstkenntnis | 56 von 70 | 57 von 70 |
| Verwirrung auf Auswahltext, weniger ist besser | 31,69 | 32,01 |

Verdeckt bewertet war jede der beiden Dateien 26-mal die bessere, sonst standen sie gleich. Der Abstand in Ziehung 4 kommt also wohl aus Zufall und strengerer Bewertung beim zweiten Mal. Beweisen lässt sich das nicht, darum stehen oben die schwächeren Werte.

## Auswahl des Grundmodells

Bit je Zeichen auf zehn deutschen Dialogsätzen, weniger ist besser. Dazu ein Blick auf untrainierte Antworten.

| Kandidat | Bit je Zeichen | Urteil |
| --- | ---: | --- |
| GerPT2 large, 774 Mio. | 0,96 | Flüssig, geht aber nicht auf die Frage ein |
| Boldt DC 350M | 1,04 | Nur Textfortsetzung |
| **Boldt 1B IT Preview, 1,2 Mrd.** | 1,16 | **Fehlerfreies Deutsch, nutzt den Zusammenhang** |
| Qwen3.5 0.8B | 1,70 | Versteht gut, fehlerhaftes Deutsch |
| LFM2.5 350M | 1,88 | Schwächer, eigene Lizenz |
| EuroLLM | – | Zugang nur nach Freigabe, darum nicht genommen |

Boldts eigenes Dialogtraining enthält Ausgaben von Qwen (Apache-2.0). Das gilt damit auch für dieses Modell.

## Training

Zwei Prozessorkerne mit AMX, 8 GB Speicher, keine Grafikkarte, keine Kosten. Gelernt werden Zusätze zu den Gewichten (LoRA), die danach fest eingerechnet sind.

| Lauf | Zeilen | Dauer | Fehler auf Auswahl | Ergebnis |
| --- | ---: | ---: | --- | --- |
| Probelauf 1 | 4.075 | 111 min | 2,94 → 1,94 | **Verworfen.** Lernte Lebensläufe auswendig: 13 von 24 Übungsfragen bei neuen Angaben |
| Stufe 1 | 3.155 | 94 min | 2,92 → 1,77 | Weniger Wiederholung, 700 Leseübungen mit ständig neuen Angaben: 16 von 24 |
| Stufe 2 | 1.168 | 35 min | 1,77 → 1,89 | Reagieren auf Erzähltes. Besser in der Blindbewertung, darum Mittel aus Stufe 1 und 2 |
| Stufe 3 | 842 | 23 min | 1,80 → 1,86 | Grüße, kurze Einwürfe, Themen der Spielwelt |

In Stufe 2 und 3 stieg der gemessene Fehler. Die Auswahl besteht aus älteren Texten mit anderem Ton, darum entschied hier die Bewertung der Antworten. Das ist ein Urteil und kein Beweis. Der erste Start von Probelauf 1 ging in einer Unterbrechung verloren, seitdem sichert der Trainer alle 20 Schritte.

## Was nicht gut ist

- **Rund die Hälfte der Antworten auf fremde Sätze passt nur halb oder gar nicht.** Häufig stimmt die Richtung, aber der zweite Satz entgleist.
- **Zuhören über mehrere Zeilen** ist die größte Schwäche: Nur in 5 von 25 kurzen Gesprächen passte die letzte Antwort wirklich.
- **Die Regeln schlagen noch zu oft einen Termin vor.** „Kommst du da ran?“ und „Schwarz oder mit Sahne?“ wurden als Einladung gelesen. Das fiel erst in der Schlussprüfung auf und ist nicht geändert.
- **Erfundene Kleinigkeiten.** Fragt man nach etwas, das nicht im Steckbrief steht, denkt sich die Figur etwas aus („Ja, einen guten Freund“). Beim nächsten Mal kann sie etwas anderes sagen.
- **Rechnen kann es nicht.** „Bist du schon dreißig?“ beantwortete eine 24-Jährige mit Ja.
- **Zerstrittene Figuren** klingen oft zu freundlich.
- **Es lernt im Spiel nichts dazu** und ist kein menschlicher Gesprächspartner.
- Die Meinungen einer Figur zu Orden, Krieg oder Kanzler sind erfunden und ändern im Spiel nichts.

## Prüfung

- Schlussprüfungen eingefroren vor dem ersten Trainingslauf (`pruefung/eingefroren.txt`), Ziehung 4 vor ihrer ersten Verwendung. Nach den Schlussprüfungen wurde weder trainiert noch an den Regeln geändert, nur die Datei wurde kleiner.
- Das Prüfprogramm für die Selbstkenntnis wurde vor der Schlussprüfung an Übungsfragen berichtigt, weil es „Lokführerin“ für „Lok“ nicht gelten ließ.
- Python und Kotlin bauen denselben Steckbrief und lassen dieselben Sätze durch (30 und 222 Vergleiche).
- 12.000 Texte zerlegt die Laufzeit im Spiel genauso wie das Training.

## Tests

| Prüfung, alle auf `be550ea` | Ergebnis |
| --- | --- |
| App, Daten, Simulation, lokal | 248 + 424 + 48 = 720 Tests, kein Fehler, Lint ohne Fehler. Einer davon braucht die echten Modellteile und wurde im Gesamtlauf übersprungen. Er lief einzeln mit genau den übergebenen Dateien und bestand |
| [Language model on Android](https://github.com/GoldenUnicorn24/STAR-WARS---REPUBLIC-ASCENDANCY/actions/runs/52427807143) | Bestanden, mit einem untrainierten Doppel gleicher Größe |
| [Android Foundation](https://github.com/GoldenUnicorn24/STAR-WARS---REPUBLIC-ASCENDANCY/actions/runs/52427807080) | Bestanden |
| Test-APK, Build 33 | 311 Bilder geprüft, keine Internetberechtigung, keine Modelldatei enthalten |

Im Emulator wurde das Doppel in zwei Hälften und in falscher Reihenfolge ausgewählt, zusammengesetzt und wegen der fremden Prüfsumme abgelehnt. Von Hand eingesetzt, war es in 0,1 s geladen und brauchte 703 MB Speicher. Drei Entwürfe dauerten beim ersten Satz 21 s, danach 8 bis 9 s. Damit ein langsames Telefon nicht hängt, beginnt nach sechs Sekunden kein neuer Entwurf mehr, und nach 20 Sekunden antworten die Regeln.

**Nicht geprüft:** Die echten Gewichte liefen nur auf dem Prüfrechner mit derselben llama.cpp, nicht unter Android. Auf einem Telefon lief nichts davon, auch nicht auf einem Galaxy S26 Ultra.
