# ASCENDANCY AI 0.1 · Werkstatt

Hier entsteht das kleine deutsche Sprachmodell für die Gespräche im Spiel. Es ist ein Feintuning von [GerPT2](https://huggingface.co/benjamin/gerpt2) (MIT-Lizenz), kein von Grund auf eigenes Modell. Gewichte liegen nie in diesem Repository.

- [Bericht mit allen Messungen](../../docs/ASCENDANCY_AI_0.1_REPORT.md)
- [Modellkarte](MODEL_CARD.md) · [Datensatzkarte](DATASET_CARD.md)

## Was du brauchst

Ein Rechner mit 8 GB Arbeitsspeicher und rund 10 GB Platz genügt, eine Grafikkarte ist nicht nötig. Auf zwei Kernen mit AMX dauert das Training des ausgelieferten Modells etwa drei Stunden. Ohne AMX oder AVX-512 dauert er ein Vielfaches. Alles ist kostenlos und braucht kein Konto.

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
python kuerzen.py --basis base/gerpt2 --liste konfig/wortteile.txt --aus base/gerpt2-28k   # genau das ausgelieferte Vokabular
#   neu zählen statt Liste: --saetze deu_sentences.tsv.bz2 --groesse 28000

# 3. Vorstufe: Rede und Gegenrede aus gemeinfreien Büchern
#    Texte: huggingface.co/datasets/manu/project_gutenberg, Dateien data/de-*.parquet
#    Katalog: gutenberg.org/cache/epub/feeds/pg_catalog.csv
python vorstufe.py --texte guten --katalog guten/pg_catalog.csv --lexikon deu_sentences.tsv.bz2 --aus guten/vorstufe.jsonl
./lauf.sh --config konfig/gerpt2-1-vorstufe.json --aus lauf/v1

# 4. Feintuning auf den eigenen Gesprächen, drei Stufen
./lauf.sh --config konfig/gerpt2-2-eigene.json  --aus lauf/g7    # Daten aus Commit 2748844,  6.167 Zeilen, 3 Runden
./lauf.sh --config konfig/gerpt2-3-schlicht.json --aus lauf/g8   # Daten aus Commit 59e4ddc,  9.114 Zeilen, 1 Runde
./lauf.sh --config konfig/gerpt2-4-schlicht.json --aus lauf/g9   # Daten aus Commit f1ac5dc, 13.689 Zeilen, 1 Runde

# 5. Ausfuhr und Auswertung mit derselben Laufzeit wie im Spiel
LLAMA=llama.cpp HOST=llama.cpp/build/bin python export.py --modell lauf/g9/letzter --art Q5_K_M --aus ASCENDANCY-AI-0.1.gguf
python eval.py --modell ASCENDANCY-AI-0.1.gguf --satz val --entwuerfe 4 --gewicht 0 --temp .5 --zeigen 20
```

- **Kurzer Probelauf:** `./lauf.sh --config konfig/gerpt2-2-eigene.json --aus /tmp/probe --schritte 12`
- **Mit Grafikkarte:** Der Trainer rechnet bewusst auf dem Prozessor. Für eine Grafikkarte sind `torch.autocast("cpu", …)` und die Geräteangabe zu ändern, das ist hier nicht erprobt.
- **Wiederholbarkeit:** Kürzen und Ausfuhr ergeben Bit für Bit dieselbe Datei, das hat ein fremder Rechner bestätigt (Prüfsumme des untrainierten Zwillings im CI-Lauf). Das Training selbst hängt vom Prozessor ab, eine Wiederholung trifft nur ungefähr.
- **Abbrechen und fortsetzen:** `--minuten 9` hält nach neun Minuten an, derselbe Aufruf setzt fort.

## Dateien

| Datei | Aufgabe |
| --- | --- |
| `daten/*.txt` | Von Hand geschriebene Gespräche und Lagen |
| `fakten.py`, `muster.py` | Erzeugen Gespräche mit wechselnden Angaben und Themen |
| `daten/aufteilung.json` | Welches Thema in welchen Teil gehört. Steht fest |
| `datensatz.py`, `pruefer.py` | Bauen und prüfen `daten/fertig/*.jsonl` |
| `schlicht.py`, `daten/schlicht.txt` | Schlichte Antworten je Satzart und die Sätze dazu |
| `pruefung/` | Schlussprüfung und zweimal fremde Sätze, nie fürs Training |
| `schleuse.py`, `gleichlauf.py` | Ausgangskontrolle des Spiels in Python und der Vergleich mit Kotlin |
| `kuerzen.py`, `vorstufe.py`, `train.py`, `export.py`, `eval.py` | Die Schritte oben |
| `host.cpp`, `gguf_lauf.py` | Führt die fertige Datei am Rechner mit den Einstellungen des Spiels aus |
| `hybrid.py`, `bewerten.py` | Setzt Regeln und Modell zusammen wie im Spiel; Blindbewertung mit verdeckter Zuordnung |
| `bevorzugen.py`, `richter.cpp`, `lehrer.cpp` | Versuche, die nicht im ausgelieferten Modell stecken: Vorzugstraining, größeres Modell als Richter und als Lehrer |
