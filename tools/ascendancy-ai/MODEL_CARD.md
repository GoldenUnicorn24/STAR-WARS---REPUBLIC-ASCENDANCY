# Modellkarte · ASCENDANCY AI 0.1

**fine-tuned from [benjamin/gerpt2](https://huggingface.co/benjamin/gerpt2), Revision `0093b45ef0d957cc545d872c208e66fc13861a0e`** (GerPT2, MIT-Lizenz)

Ein kleines deutsches Sprachmodell für kurze Antworten erfundener Figuren in „Republic Ascendancy“. Die Bauart und das Grundwissen über die deutsche Sprache stammen von GerPT2. Von uns stammen das gekürzte Vokabular, die Trainingsdaten und die Gewichte nach dem Training.

| | |
| --- | --- |
| Datei | `ASCENDANCY-AI-0.1.gguf` |
| Größe | 98.788.224 Bytes, alles in einer Datei, auch das Vokabular |
| SHA-256 | `f888bf6ae5bc8a4dc6e42104a05ab345997f57ded25f8f1e9469b553e4146564` |
| Bauart | GPT-2, 12 Schichten, Breite 768, 128,9 Millionen Gewichte, 28.001 Wortteile |
| Quantisierung | Q5_K_M mit llama.cpp `3829b077cece59f7c68d2a09f4f2897e6a678c6a` |
| Laufzeit im Spiel | dieselbe Fassung von llama.cpp, Fenster 768 Wortteile, vier Entwürfe, je höchstens 60 Wortteile |
| Lizenz | MIT wie das Basismodell. Trainingsfragen aus Tatoeba stehen unter CC BY 2.0 |
| Weitergabe | Nur privat. Die Gewichte liegen weder im Repository noch in der App |

## Wofür es gedacht ist

Für beiläufige Sätze in Einzelgesprächen, auf die das Spiel keine sichere Antwort hat. Es bekommt eine Zeile über die Figur, höchstens zwei Zeilen Verlauf und die Frage. Es löst nichts aus: Sein Text wird nur angezeigt.

**Nicht gedacht** für Auskünfte, Rechnen, Befehle, Trost, Liebe oder irgendetwas außerhalb des Spiels.

## Was es kann und was nicht

Bewertet hat Claude, also derselbe Verfasser wie bei den Daten. Die Zuordnung zu den Systemen war dabei verdeckt. Einen menschlichen Prüfer gab es nicht.

| 100 fremde Sätze aus Tatoeba, frisch gezogen | Note 1–5 | passt | Unsinn |
| --- | ---: | ---: | ---: |
| GerPT2 ohne Training | 1,12 | 1 % | 92 % |
| ASCENDANCY AI 0.1 | 3,59 | 62 % | 5 % |

- **Stark:** Deutsch ohne grobe Fehler, richtige Anrede (238 von 238), kurze Antworten, die zur Satzart passen.
- **Schwach:** Es klingt oft gleich. „Ja. Warum fragst du?“ und „Das wusste ich gar nicht“ fallen häufig.
- **Schwach:** Angaben über die Figur nutzt es selten. In der Schlussprüfung stimmten 3 von 18 Fragen zur Lage und 9 von 20 zu Fakten. Darum beantwortet solche Fragen das Spiel.
- **Schwach:** Es denkt nicht nach. Auf „Hast du ihn auf dem Schwarzmarkt gekauft?“ sagt es unbekümmert „Ja“.
- Es lernt im Spiel nichts dazu.

## Training

Vier Stufen auf zwei Prozessorkernen, ohne Grafikkarte und ohne Kosten. Einzelheiten und Verlustwerte stehen im [Bericht](../../docs/ASCENDANCY_AI_0.1_REPORT.md), die Daten in der [Datensatzkarte](DATASET_CARD.md).
