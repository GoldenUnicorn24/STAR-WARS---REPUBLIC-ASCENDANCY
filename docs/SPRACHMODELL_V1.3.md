# Offline-Sprachmodell in 1.3.0 (experimentell)

> Seit 1.3.1 gibt es ein eigenes Modell. Grenze zwischen Regeln und Modell, Einstellungen und Messwerte für den heutigen Stand stehen im [Bericht zu ASCENDANCY AI 0.2](ASCENDANCY_AI_0.2_REPORT.md). Für EuroLLM und Qwen gilt diese Seite weiter, der Hinweis im Chat heißt jetzt „KI-Dialog“.

Ausgeschaltet, bis jemand selbst eine Modelldatei auswählt. Ohne Modell ist das Spiel vollständig, die Gespräche laufen dann genau wie bisher über Regeln.

## Was es darf

Nur eines: Stellt der Spieler eine beiläufige Frage, auf die die Regeln keine Antwort haben („Da bin ich überfragt“), darf das Modell einen eigenen Satz versuchen. Der Satz trägt den Hinweis „frei formuliert“.

Alles andere beantwortet weiter das Spiel: Fakten, Zahlen, Orte, Personen, Befehle, Termine, Geld, Beförderung, Gefühle, Nähe, Trost. Solche Fragen bekommt das Modell nie zu sehen (`OpenTalk.of`). Es kann nichts auslösen, denn sein Text wird nur angezeigt. Im Spielstand bleibt die Antwort der Regeln.

Zuerst war es anders geplant: Das Modell sollte jede Antwort schöner sagen. Vier Modelle haben das vor dem Einbau an [20 festgelegten Fragen](qa/v1.3.0/llm/fragen.tsv) versucht und dabei Inhalte verdreht. Beispiele aus dem Lauf:

| Frage | Vorgabe der Regeln | Modell |
| --- | --- | --- |
| Haben wir genug Treibstoff? (38 %) | Für einen kurzen Sprung, weiter nicht | „Ja, wir haben genug Treibstoff.“ |
| Schick die Flotte sofort nach Geonosis! | Den Befehl müssen Sie im Kommando geben | „Ich werde sie sofort nach Geonosis schicken, Sir.“ |
| Wann werde ich befördert? | Bei Beurteilung 60, heute 52 | „Ich werde heute befördert.“ |

Darum die enge Aufgabe.

## Welche Modelle

| | EuroLLM 1.7B Instruct | Qwen3.5 0.8B |
| --- | --- | --- |
| Datei | `EuroLLM-1.7B-Instruct.Q4_K_M.gguf` | `Qwen3.5-0.8B-Q4_K_M.gguf` |
| Quelle, Stand | `mradermacher/EuroLLM-1.7B-Instruct-GGUF`, `1aa52b74…` | `unsloth/Qwen3.5-0.8B-GGUF`, `6ab46149…` |
| Größe | 1.045.157.088 Bytes | 532.517.120 Bytes |
| SHA-256 | `1cade17f491ea46a686dbee51fbd52442e0f001f102380c3b9d66b4a77f84093` | `bd258782e35f7f458f8aced1adc053e6e92e89bc735ba3be89d38a06121dc517` |
| Lizenz laut Modellkarte | Apache-2.0 | Apache-2.0 |

Nur diese beiden Dateien nimmt das Spiel an, geprüft an Größe, Format und Prüfsumme. EuroLLM liegt über der gewünschten Klasse von 0,3 bis 0,6 Milliarden Parametern. Die kleineren Kandidaten Qwen2.5 0.5B und Qwen3 0.6B schrieben zu schlechtes Deutsch und sind nicht dabei.

Die Dateien liegen weder im Repository noch in der App. Das Spiel lädt nichts herunter und hat keine Internetberechtigung.

## So kommt es ins Spiel

1. Eine der beiden Dateien mit dem Browser auf das Telefon laden, am besten über WLAN.
2. **Mehr, Einstellungen, Offline-Sprachmodell, Modelldatei auswählen.** Das Spiel kopiert die Datei in seinen eigenen Bereich und prüft sie.
3. **Sprachmodell verwenden** einschalten. Dabei wird ein Satz geschrieben und die Zeit genannt. Schafft das Gerät es nicht in 15 Sekunden, bleibt es aus.
4. **Modell löschen** entfernt die Kopie wieder.

## Wie es gebaut ist

- **Laufzeit:** llama.cpp, MIT-Lizenz, fester Stand `3829b077cece59f7c68d2a09f4f2897e6a678c6a`, gebaut mit Android NDK r27d. `tools/npcmodel/build.sh` baut die drei Bibliotheken neu. Lizenztext in `app/src/main/assets/licenses/`.
- **Getrennter Prozess:** `NpcModelService` läuft als `isolatedProcess`, also ohne Rechte, Dateien und Netz. Er bekommt eine geöffnete Datei und ein paar Zeilen Text. Stirbt er, läuft das Spiel weiter.
- **Was das Modell erfährt:** Name, Dienststellung, Wesen, Ort und Tätigkeit der Person, höchstens zwei Zeilen Verlauf und die Frage. Fenster 768 Tokens, höchstens 60 Tokens Antwort.
- **Eingaben sind Daten:** Was der Spieler tippt, kann keine Steuerzeichen des Modells erzeugen.
- **Ausgangskontrolle** (`OpenTalk.accept`): höchstens zwei fertige Sätze, deutsch, passende Anrede, keine Ziffern, keine Namen aus der Kampagne, keine Zusagen oder Befehle, nichts Romantisches, kein „ich bin eine KI“. Sonst bleibt die Antwort der Regeln.
- **Grenzen:** eine Anfrage zugleich, 15 Sekunden, abbrechbar, Ende beim Verlassen des Gesprächs oder der App. Nach zwei Ausfällen in Folge schaltet es sich ab.
