# Modellkarte · ASCENDANCY AI 0.2

**fine-tuned from [Boldt/Boldt-1B-IT-Preview](https://huggingface.co/Boldt/Boldt-1B-IT-Preview), Revision `5140b1e10303518cefaec8750f31f4398a80f74d`** (Apache-2.0)

Ein deutsches Sprachmodell für Gespräche mit erfundenen Figuren in „Republic Ascendancy“. Bauart, Vokabular und Deutsch stammen von Boldt. Von uns stammen die Trainingsdaten und die Änderung der Gewichte.

| | |
| --- | --- |
| Datei | `ASCENDANCY-AI-0.2.gguf`, 519.263.456 Bytes |
| SHA-256 | `b48a1862d03321bc5d5f2e15ef947a776b3e0d9f4953ade13998e25f6114657e` |
| Bauart | Llama, 16 Schichten, Breite 2048, 1,2 Milliarden Gewichte, 32.064 Wortteile |
| Quantisierung | Q3_K_S mit Wichtigkeitsmessung, Ein- und Ausgabeschicht in Q3_K, llama.cpp `3829b077cece59f7c68d2a09f4f2897e6a678c6a` |
| Laufzeit im Spiel | Fenster 1.024 Wortteile, bis zu drei Entwürfe in sechs Sekunden, je höchstens 60 Wortteile, Temperatur 0,5 |
| Lizenz | Apache-2.0 wie das Grundmodell. Trainingsfragen aus Tatoeba stehen unter CC BY 2.0 |
| Weitergabe | Nur privat. Die Gewichte liegen weder im Repository noch in der App |

## Wofür es gedacht ist

Für das persönliche Gespräch zwischen Spieler und Figur. Es bekommt einen Steckbrief, höchstens sechs Zeilen Verlauf und die Nachricht. Es löst nichts aus: Sein Text wird nur angezeigt.

**Nicht gedacht** für Auskünfte über die Kampagne, Rechnen, Befehle, Hilfe in echten Notlagen oder irgendetwas außerhalb des Spiels.

## Was es kann und was nicht

Bewertet hat Claude, also derselbe Verfasser wie bei den Daten. Einen menschlichen Prüfer gab es nicht.

- Im Spiel passten 48 von 100 Antworten auf fremde Sätze, 5 waren Unsinn.
- Fragen nach sich selbst beantwortete es bei nie gesehenen Angaben in 57 von 70 Fällen richtig.
- In kurzen Gesprächen passte die letzte Antwort in 5 von 25 Fällen.
- **Schwach:** Rechnen und Vergleichen, Sätze über unbekannte Dritte, der zweite Satz einer Antwort, die Stimmung zerstrittener Figuren.
- Was nicht im Steckbrief steht, erfindet es. Es lernt im Spiel nichts dazu.
- Das Dialogtraining des Grundmodells enthält Ausgaben von Qwen (Apache-2.0).

Einzelheiten stehen im [Bericht](../../docs/ASCENDANCY_AI_0.2_REPORT.md), die Daten in der [Datensatzkarte](DATASET_CARD.md).
