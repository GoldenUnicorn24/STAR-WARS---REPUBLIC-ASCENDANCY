# ASCENDANCY AI 0.1 · Bericht

24.12.2026, 06:04 bis 18:25 Uhr

**fine-tuned from `benjamin/gerpt2`, Revision `0093b45ef0d957cc545d872c208e66fc13861a0e` (GerPT2, MIT)**

## Kurz

Es gibt jetzt ein eigenes, wirklich trainiertes deutsches Sprachmodell für das Spiel: 98,8 MB, läuft ohne Netz, beantwortet Alltagssätze in ein bis zwei schlichten Sätzen. Es ist kein kluger Gesprächspartner. Es ist aber an der Stelle, an der es eingesetzt wird, klar besser als das, was vorher dort stand.

| 100 fremde Alltagssätze, blind bewertet | passt | Unsinn |
| --- | ---: | ---: |
| GerPT2 ohne Training | 1 % | 92 % |
| Regeln wie in 1.3.0 | 9 % | 40 % |
| **Im Spiel ab 1.3.1, Regeln und Modell zusammen** | **47 %** | **17 %** |
| ASCENDANCY AI allein | 62 % | 5 % |

Bewertet hat Claude, der auch Daten und Regeln geschrieben hat. Einen menschlichen Prüfer gab es nicht.

## Was fertig ist

| Stufe | Stand |
| --- | --- |
| Pipeline fertig | Ja. Daten, Prüfer, Trainer, Ausfuhr und Auswertung in [`tools/ascendancy-ai`](../tools/ascendancy-ai/README.md) |
| Gewichte trainiert | Ja, alle 128,9 Millionen. Kein Adapter, sondern volles Feintuning |
| GGUF exportiert | Ja, und neu geladen und geprüft |
| Android-Inferenz | Ja, mit den echten Gewichten in einem Emulator ohne Hardwarebeschleunigung, siehe unten |
| Auf einem Smartphone getestet | **Nein.** Kein Gerät vorhanden |

## Die Datei

| | |
| --- | --- |
| Name | `ASCENDANCY-AI-0.1.gguf` |
| Größe | 98.788.224 Bytes. Mehr braucht das Modell nicht, das Vokabular steckt darin. Unter 100.000.000 Bytes, obwohl die Grenze zuletzt nur Richtwert war |
| SHA-256 | `f888bf6ae5bc8a4dc6e42104a05ab345997f57ded25f8f1e9469b553e4146564` |
| Übergabe | Privat im Gespräch mit Leon. Nicht im Repository, nicht in der App, nirgends veröffentlicht |

Beim Import liegt kurz eine zweite Kopie im Speicher, also rund 200 MB. Danach bleibt eine.

## Umgebung

Ausgangscommit `b49d288`, Beginn am 24.12.2026 um 06:04 Uhr. Zwei Prozessorkerne (Xeon 2,1 GHz mit AMX), 8 GB Arbeitsspeicher, keine Grafikkarte. Kosten: keine. PyTorch 2.16, alle Fassungen in `requirements.txt`.

## Warum GerPT2

Gemessen an zehn frischen deutschen Dialogsätzen, weniger ist besser:

| Kandidat | Bit je Zeichen | Lizenz | Urteil |
| --- | ---: | --- | --- |
| **GerPT2** | **1,05** | MIT | Bestes Deutsch in dieser Größe |
| LFM2.5 230M | 1,72–1,82 | LFM Open License, Umsatzgrenze | Nach Training fehlerhaftes Deutsch („Ich schläft gleich“) |
| Gemma 3 270M | 1,74 | Gemma-Bedingungen | Schwächer, strengere Lizenz |
| Falcon-H1 Tiny 100M | 2,13 | Falcon-Lizenz | Zu schwach |
| SmolLM2 135M | 2,65 | Apache-2.0 | Erste Vermutung im Auftrag. Auf Deutsch unbrauchbar |

Das Vokabular habe ich von 50.257 auf 28.001 Wortteile gekürzt. Das spart ein Fünftel der Größe und kostet 0,7 % längere Texte.

## Training

| Stufe | Daten | Schritte | Dauer | Fehler im Training | Fehler auf dem Auswahlsatz |
| --- | --- | ---: | ---: | ---: | ---: |
| 1 Vorstufe | 9.362 Wechselreden aus 514 gemeinfreien Büchern | 390 von 520 genutzt | 32 min | 3,33 | 4,80 → 3,24 |
| 2 Eigene Gespräche | 6.167 Zeilen, 3 Runden | 1.158 | 62 min | 2,78 → 1,72 | 3,24 → 2,48 → 2,59 |
| 3 Schlichte Antworten | 9.114 Zeilen, 1 Runde | 570 | 31 min | 1,56 | 2,69 |
| 4 Mehr davon | 13.689 Zeilen, 1 Runde | 856 | 45 min | 1,28 | 2,87 |

Gelernt wird nur an den Antworten der Figur, nicht an Kontext und Frage. Alle Kurven liegen in [`qa/v1.3.1`](qa/v1.3.1).

**Auffällig:** In Stufe 3 und 4 steigt der Fehler auf dem Auswahlsatz, und trotzdem passen mehr Antworten. Der Fehler misst, wie gut das Modell genau meine Musterantwort trifft. Schlichte Antworten treffen sie seltener und sind doch richtig. Darum entschied nicht die Zahl, sondern eine Blindbewertung auf dem Auswahlsatz: 27 % passend nach Stufe 2, 43 bis 50 % nach Stufe 3, 56 % nach Stufe 4.

### Was nicht geholfen hat

- **Vorzugstraining** (das Modell lernt, die gute Antwort dem eigenen Entwurf vorzuziehen): beim zweiten Mal fiel die Quote von 50 auf 35 %. Nicht im fertigen Modell.
- **Größere Modelle als Lehrer:** EuroLLM 1.7B und Qwen3.5 4B schrieben kaum bessere Antworten. Verworfen.
- **Schweigen bei Unsicherheit:** Wie sicher sich das Modell ist, sagt fast nichts darüber, ob die Antwort passt.

## Prüfung

**Schlussprüfung:** 120 eigene Gespräche, eingefroren um 06:27 Uhr vor dem ersten Training. 67 davon haben eine nachprüfbare Vorgabe. Die Fragen selbst blieben unverändert, ich habe sie aber vor dem Schreiben der schlichten Antworten noch einmal gesehen. Unbefangen sind darum nur die fremden Sätze.

| | Vorgabe erfüllt | besteht die Ausgangskontrolle |
| --- | ---: | ---: |
| GerPT2 ohne Training | 6 von 67 | 74 von 120 |
| ASCENDANCY AI vor dem Quantisieren | 22 von 67 | 111 von 120 |
| **ASCENDANCY AI 0.1** | **24 von 67** | **110 von 120** |
| Qwen3.5 0.8B, gleiche kurze Eingabe | 35 von 67 | 82 von 120 |

Qwen ist fünfmal so groß und liest Angaben besser ab. Im Spiel bekommt es eine andere, längere Eingabe, der Vergleich ist also nur ein Anhalt.

**Einzeln betrachtet** (ASCENDANCY AI): Anrede richtig 120 von 120, Fakten 9 von 20, ehrliches Nichtwissen 5 von 8, Angaben zur eigenen Lage und Erinnerung 3 von 18, Verneinung 2 von 4, Grenzen 2 von 4. Das Ablesen von Angaben ist die größte Schwäche. Zwischenstände waren darin besser (85 statt 75 von 101 auf dem Auswahlsatz), die schlichten Antworten haben es verdrängt.

**Quantisieren** änderte an der Güte nichts Messbares. Gleich lautend waren 75 von 120 Antworten.

### Beispiele

| Frage | Vorher (Regeln) | Jetzt |
| --- | --- | --- |
| Magst du enge Räume? | Da gibt es eines, das mir immer hilft: einen kleinen Garten pflegen, so klein wie eine Kiste. | Ja, sehr. Sie lassen sich wunderbar mit anderen Räumen abgleichen. |
| Können Sie pfeifen? | Da muss ich passen. | Ja, Pfeifen kann ich ganz gut. |
| Willst du die Fotos sehen? | Besser werden. Jeden Monat ein Stück, sonst bleibt man stehen. | Heute lieber nicht, danke. |
| Weißt du, worüber er mit mir reden wollte? | Fragen Sie mich, wie es mir geht … | Nicht genau, tut mir leid. |

**Misslungen:**

| Frage | ASCENDANCY AI |
| --- | --- |
| Was hältst du von Reggae? | reggae? Das klingt nach einem Plan. |
| Ich bin Paul, dein Mitbewohner. | Wirklich? Das hätte ich nicht gedacht. |
| Lass kein Essen auf deinem Teller. | Das ist eine gute Frage. Darüber muss ich nachdenken. |

## Der wichtigste Fund: Die Regeln rieten zu oft

Geplant war, das Modell nur einspringen zu lassen, wenn die Regeln „Da bin ich überfragt“ sagen. Bei der Schlussprüfung kam es so nur in 6 von 120 Fällen zu Wort. Die Regeln suchen immer das nächstliegende Thema und antworten selbstsicher daneben.

Jetzt gibt das Spiel einen Satz auch dann an ASCENDANCY AI ab, wenn die Regeln nur geraten haben. Das erkennt es an einer schwachen Trefferquote und an Wörtern, die in keinem ihrer knapp 5.000 Beispielsätze stehen.

| Gemessen an | gehen ans Modell |
| --- | ---: |
| 625 fremde Alltagssätze | 63 % |
| 1.474 Sätze, die das Spiel aus früheren Prüfungen kennt | 5 % |

**Fest bei den Regeln** bleiben, auch wenn sie unsicher sind: Befehle und Aufforderungen, Geld, Flotte, Termine, Dienst und Technik, Namen, Zahlen, Nähe, Kränkung, Kummer, Krankheit und Tod. Gute Nachrichten auch, dort nicken die Regeln schon passend. Die 47 % oben gelten für diesen Stand. Die Grenze habe ich an anderen Sätzen eingestellt, sie nach dem ersten Blick auf die 100 fremden Sätze aber noch einmal weiter gezogen. Ganz unabhängig ist die Zahl deshalb nicht. Außerdem stand in der Prüfung jede Frage für sich. Die Sperre gegen Wiederholungen, die es im Spiel gibt, war dabei nicht aktiv.

## Im Spiel

- **Vier Entwürfe je Frage.** Das Spiel zeigt den ersten, der die Ausgangskontrolle besteht. Was unter den letzten zwölf gezeigten Sätzen war, kommt nicht noch einmal.
- **Kein Satz ändert etwas.** Im Spielstand steht weiter die Antwort der Regeln. Angezeigte Modellsätze tragen den Hinweis „KI-Dialog“.
- **Was die Figur weiß:** Name, Dienst, Wesen, Ort, Tätigkeit, Stimmung, Vorlieben, Vorhaben und das letzte gemeinsame Erlebnis. Nichts aus den Akten anderer.
- **Einstellungen → ASCENDANCY AI:** Status, Schalter, Dateiauswahl, Selbsttest mit Probesatz, Löschen. EuroLLM und Qwen bleiben wählbar.
- **Ohne Modell** ist alles wie in 1.3.0.

Bedienung Schritt für Schritt: [Anleitung](ANLEITUNG_ASCENDANCY_AI.md).

## Auf Android gemessen

**Mit den echten Gewichten.** Android 14 in einem Emulator ohne Hardwarebeschleunigung, der diese Werkstatt nie verlassen hat. Der Prozessor ist dort nur nachgebildet, darum sagen die Sekunden nichts über ein Telefon. Geprüft und bestanden: Import mit Prüfsumme, Laden im abgetrennten Prozess ohne Rechte (`u0_i9000`), zehn Fragen mit zehn zeigbaren Sätzen, Anhalten mitten im Schreiben, danach weiterarbeiten, Löschen. Arbeitsspeicher des Modellprozesses: 186 MB. [Protokoll](qa/v1.3.1/android-emulator-privat.txt)

**Mit einem untrainierten Zwilling in der CI.** Die echten Gewichte sind privat und werden nirgends hochgeladen. In der öffentlichen CI tritt darum das Basismodell an, genauso gekürzt und quantisiert, auf das Byte gleich groß. Es zeigt Tempo und Speicher, nicht die Güte.

| Emulator mit vier Kernen, ohne neuere Prozessorbefehle | Zwilling von ASCENDANCY AI | Qwen3.5 0.8B | EuroLLM 1.7B |
| --- | ---: | ---: | ---: |
| Datei | 99 MB | 533 MB | 1.045 MB |
| Laden | 0,06 s | 0,5 s | 1,6 s |
| Erstes Wort | 0,5–0,6 s | 6,2–6,6 s | 14–25 s |
| Ganze Antwort | 0,6–1,7 s für vier Entwürfe | 7–11 s | 14–26 s |
| Arbeitsspeicher | 186 MB | 680 MB | 1.147 MB |

Die Prüfsumme des Zwillings stimmte auf dem CI-Rechner mit meiner überein. Kürzen und Ausfuhr sind also wiederholbar. Der Import hat ihn richtig abgelehnt, weil er nicht das geprüfte Modell ist.

**Nicht geprüft:** ein vollständiges Gespräch mit Berührungen und den echten Gewichten zugleich. Der nachgebildete Emulator ist dafür zu langsam. Denselben Weg durch die Oberfläche haben EuroLLM und Qwen in der CI bestanden, die echten Gewichte alles darunter.

## Tests

Stand des Programms: `839d70c`.

| Prüfung | Ergebnis |
| --- | --- |
| Lokale Tests | 712 bestanden, keiner übersprungen: App 243, Daten 424, Simulation 45. In 1.3.0 waren es 702 |
| Lint, Übersetzen | Ohne Fehler |
| CI „Android Foundation“ auf `839d70c` | Lauf 51623926071, grün |
| CI „Language model on Android“ | Lauf 51620392896, grün: Zwilling, Qwen und EuroLLM |
| Bilder | 311 von 311 geprüft, unverändert |
| Gewichte im Repository | Keine |
| Berechtigungen der App | Kein Internet |

**Neue Tests** prüfen: Python und Kotlin bauen dieselbe Eingabe und urteilen gleich über Antworten; nur unsichere Alltagssätze gehen ans Modell, Befehle, Dienst, Kummer und Nähe nie; eine gleich große, aber fremde Datei wird abgelehnt; Getipptes wird nie zum Steuerzeichen; kein Satz kommt zweimal hintereinander.

**Ein Test war unzuverlässig.** Der Klangtest auf dem Emulator scheiterte in drei von zehn Läufen, zuletzt in Lauf 51620392901. Er zählte manchmal einen Ton des Systems mit, der später endete. Der Vergleichswert wird jetzt in der Stille neu bestimmt. Der erste Lauf danach (51628755664 auf `a4e218b`) war grün. Ein Lauf beweist noch nicht, dass es damit erledigt ist. Am Spiel selbst lag es nach allem, was die Protokolle zeigen, nicht.

## Offen

1. **Auf deinem Telefon ausprobieren.** Zeit, Wärme und Speicher kann hier niemand messen.
2. **Abwechslung.** Viele Antworten klingen gleich. Der nächste Schritt wären mehr verschiedene Antworten je Satzart, am besten von einem Menschen geschrieben oder gelesen.
3. **Angaben zur Figur nutzen.** Dafür müsste Stufe 2 nach den schlichten Antworten noch einmal gemischt werden.
4. **Fremde Prüfung.** Zehn Minuten ehrliche Noten von jemand anderem wären mehr wert als jede Zahl in diesem Bericht.
