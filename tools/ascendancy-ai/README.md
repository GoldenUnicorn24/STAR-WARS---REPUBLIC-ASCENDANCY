# ASCENDANCY AI 0.1 · Werkstatt

Hier entsteht das kleine deutsche Sprachmodell für die Gespräche im Spiel. Es ist ein Feintuning von [GerPT2](https://huggingface.co/benjamin/gerpt2) (MIT-Lizenz), kein von Grund auf eigenes Modell. Gewichte liegen nie in diesem Repository.

- [Bericht mit allen Messungen](../../docs/ASCENDANCY_AI_0.1_REPORT.md)
- [Modellkarte](MODEL_CARD.md) · [Datensatzkarte](DATASET_CARD.md)

## Was du brauchst

Ein Rechner mit 8 GB Arbeitsspeicher und rund 10 GB Platz genügt, eine Grafikkarte ist nicht nötig. Auf zwei Kernen mit AMX dauert der ganze Weg etwa zwei Stunden. Ohne AMX oder AVX-512 dauert er ein Vielfaches. Alles ist kostenlos und braucht kein Konto.

```bash
python3 -m venv env && . env/bin/activate
pip install torch==2.16.0 --index-url https://download.pytorch.org/whl/cpu
pip install -r requirements.txt
```

## Der ganze Weg

Die Pfade in `konfig/*.json` zeigen auf `/home/claude/ai`. Passe sie an, die Ausgabe darf nicht im Repository liegen.

```bash
# 1. Daten bauen und prüfen. Der Prüfer endet mit 1, sobald er einen Fehler findet.
python datensatz.py && python pruefer.py

# 2. Basismodell in fester Fassung, dann Vokabular kürzen
hf download benjamin/gerpt2 --revision 0093b45ef0d957cc545d872c208e66fc13861a0e --local-dir base/gerpt2 --exclude "*.bin" --exclude "*.h5" --exclude "*.msgpack"
curl -LO https://downloads.tatoeba.org/exports/per_language/deu/deu_sentences.tsv.bz2
python kuerzen.py --basis base/gerpt2 --saetze deu_sentences.tsv.bz2 --groesse 28000 --aus base/gerpt2-28k

# 3. Vorstufe: Rede und Gegenrede aus gemeinfreien Büchern
#    Texte: huggingface.co/datasets/manu/project_gutenberg, Dateien data/de-*.parquet
#    Katalog: gutenberg.org/cache/epub/feeds/pg_catalog.csv
python vorstufe.py --texte guten --katalog guten/pg_catalog.csv --lexikon deu_sentences.tsv.bz2 --aus guten/vorstufe.jsonl
./lauf.sh --config konfig/gerpt2-1-vorstufe.json --aus lauf/v1

# 4. Feintuning auf den eigenen Gesprächen
./lauf.sh --config konfig/gerpt2-2-eigene.json --aus lauf/g3

# 5. Ausfuhr und Auswertung mit derselben Laufzeit wie im Spiel
LLAMA=llama.cpp HOST=llama.cpp/build/bin python export.py --modell lauf/g3/best --art Q5_K_M --aus ASCENDANCY-AI-0.1.gguf
python eval.py --modell ASCENDANCY-AI-0.1.gguf --satz val --zeigen 20
```

- **Kurzer Probelauf:** `./lauf.sh --config konfig/gerpt2-2-eigene.json --aus /tmp/probe --schritte 12`
- **Mit Grafikkarte:** Der Trainer rechnet bewusst auf dem Prozessor. Für eine Grafikkarte sind `torch.autocast("cpu", …)` und die Geräteangabe zu ändern, das ist hier nicht erprobt.
- **Abbrechen und fortsetzen:** `--minuten 9` hält nach neun Minuten an, derselbe Aufruf setzt fort.

## Dateien

| Datei | Aufgabe |
| --- | --- |
| `daten/*.txt` | Von Hand geschriebene Gespräche und Lagen |
| `fakten.py`, `muster.py` | Erzeugen Gespräche mit wechselnden Angaben und Themen |
| `daten/aufteilung.json` | Welches Thema in welchen Teil gehört. Steht fest |
| `datensatz.py`, `pruefer.py` | Bauen und prüfen `daten/fertig/*.jsonl` |
| `pruefung/` | Schlussprüfung und 60 fremde Sätze, nie fürs Training |
| `schleuse.py`, `gleichlauf.py` | Ausgangskontrolle des Spiels in Python und der Vergleich mit Kotlin |
| `kuerzen.py`, `vorstufe.py`, `train.py`, `export.py`, `eval.py` | Die Schritte oben |
| `host.cpp`, `gguf_lauf.py` | Führt die fertige Datei am Rechner mit den Einstellungen des Spiels aus |
