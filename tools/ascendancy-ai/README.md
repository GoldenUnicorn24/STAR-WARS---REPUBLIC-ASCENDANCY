# ASCENDANCY AI 0.2 · Werkstatt

Hier entsteht das deutsche Sprachmodell für die Gespräche im Spiel. Es ist ein Feintuning von [Boldt 1B IT Preview](https://huggingface.co/Boldt/Boldt-1B-IT-Preview) (Apache-2.0), kein von Grund auf eigenes Modell. Gewichte liegen nie in diesem Repository.

- [Bericht mit allen Messungen](../../docs/ASCENDANCY_AI_0.2_REPORT.md) · [Modellkarte](MODEL_CARD.md) · [Datensatzkarte](DATASET_CARD.md)
- Die Werkstatt von 0.1 (GerPT2) steht in der Git-Historie bei `4b37ef6`.

## Was du brauchst

8 GB Arbeitsspeicher und rund 15 GB Platz, keine Grafikkarte. Auf zwei Kernen mit AMX dauern die drei Stufen zusammen etwa zweieinhalb Stunden, ohne AMX ein Vielfaches. Alles ist kostenlos und braucht kein Konto.

```bash
python3 -m venv env && . env/bin/activate
pip install torch==2.16.0 --index-url https://download.pytorch.org/whl/cpu
pip install -r requirements.txt
hf download Boldt/Boldt-1B-IT-Preview --revision 5140b1e10303518cefaec8750f31f4398a80f74d --local-dir base/b1it
```

## Der ganze Weg

Die Pfade in `konfig/*.json` zeigen auf `/home/claude/ai`. Passe sie an, die Ausgabe darf nicht im Repository liegen.

```bash
python leben.py && python datensatz.py && python pruefer.py        # Lebensläufe fürs Spiel, Daten, Prüfung
./lauf.sh --config konfig/boldt-1.json --aus lauf/b2               # Stufe 1
./lauf.sh --config konfig/boldt-2.json --aus lauf/b3               # Stufe 2, beginnt mit lauf/b2/letzter
python mischen.py --stand lauf/b2/letzter --mit lauf/b3/letzter --aus voll23
./lauf.sh --config konfig/boldt-3.json --aus lauf/b4               # Stufe 3, beginnt mit voll23
python mischen.py --stand lauf/b4/letzter --aus voll4
LLAMA=llama.cpp HOST=llama.cpp/build/bin python export.py --modell voll4 --imatrix imatrix.txt --ausgabe q3_K --eingabe q3_K --aus ASCENDANCY-AI-0.2.gguf
python eval.py --modell ASCENDANCY-AI-0.2.gguf --satz uebung --entwuerfe 3 --temp .5 --zeigen 20
```

- **Unterbrechen und fortsetzen:** Alle 20 Schritte wird gesichert, derselbe Aufruf setzt fort.
- **`imatrix.txt`:** 110 zufällige Gespräche aus `train` und `schluss` in der Form des Modells.
- **Wiederholbarkeit:** Die Daten entstehen Zeile für Zeile gleich. Das Training hängt vom Prozessor ab, eine Wiederholung trifft nur ungefähr.

## Dateien

| Datei | Aufgabe |
| --- | --- |
| `daten/*.txt` | Von Hand geschriebene Gespräche, Lebensläufe und Antworten |
| `leben.py`, `lesen.py` | Steckbriefe und Fragen dazu; Leseübungen mit wechselnden Angaben |
| `datensatz.py`, `pruefer.py`, `passung.py` | Bauen und prüfen `daten/fertig`; messen, ob Antwort und Frage zusammengehören |
| `pruefung/` | Übungsfragen, Schlussprüfungen und ihre Prüfsummen |
| `schleuse.py`, `gleichlauf.py` | Ausgangskontrolle des Spiels in Python und der Vergleich mit Kotlin |
| `train.py`, `mischen.py`, `export.py`, `eval.py` | Die Schritte oben |
| `spiel.py`, `bewerten.py` | Was im Spiel zu lesen wäre; Blindbewertung mit verdeckter Zuordnung |
| `host.cpp`, `gguf_lauf.py` | Führt die fertige Datei am Rechner mit den Einstellungen des Spiels aus |
