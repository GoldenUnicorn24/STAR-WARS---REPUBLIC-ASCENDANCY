#!/usr/bin/env python3
"""Measures a recording of what the emulator really put out (.github/workflows/audio-record.yml).

listen.py DIR NAME... reads all.flac, sizes.txt, NAME.marks and result.txt and prints one line for every marked part: loudness, peak, clipped samples, the noise floor between the
sounds, how noise-like the spectrum is, the share above 16 kHz and the number of jumps no ordinary sound makes. It measures an emulator, not a loudspeaker, and it cannot say whether
something is pleasant.
"""
import re, subprocess, sys
from pathlib import Path
import numpy as np

RATE = 48000


def db(x): return -120.0 if x <= 1e-6 else 20 * np.log10(x)


def load(path):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-f", "s16le", "-ac", "2", "-ar", str(RATE), "-"], capture_output=True, check=True).stdout
    return np.frombuffer(raw, dtype="<i2").reshape(-1, 2)


def measure(x):
    mono = x.astype(np.float64).mean(axis=1) / 32768; block = RATE // 20
    short = np.sqrt((mono[: len(mono) // block * block].reshape(-1, block) ** 2).mean(axis=1)) if len(mono) >= block else np.array([0.0])
    size = 4096; frames = [mono[i:i + size] * np.hanning(size) for i in range(0, len(mono) - size, size)]
    if frames and db(np.sqrt((mono ** 2).mean())) > -90:
        power = np.mean([np.abs(np.fft.rfft(f)) ** 2 for f in frames], axis=0) + 1e-18; hz = np.fft.rfftfreq(size, 1 / RATE); band = (hz > 60) & (hz < 16000)
        flat = float(np.exp(np.log(power[band]).mean()) / power[band].mean()); high = float(power[hz > 16000].sum() / power.sum()); mid = float((power * hz).sum() / power.sum())
    else: flat = high = mid = 0.0
    step = np.abs(np.diff(mono)); local = np.convolve(step, np.ones(480) / 480, "same") + 1e-5; jumps = int(((step > 0.25) & (step > 14 * local)).sum())
    return dict(loud=db(float(np.sqrt((mono ** 2).mean()))), peak=db(float(np.abs(x).max()) / 32768 if len(x) else 0), clip=int((np.abs(x.astype(np.int32)) >= 32767).sum()), floor=db(float(np.percentile(short, 10))), flat=flat, high=high, mid=mid, jumps=jumps)


def main():
    folder = Path(sys.argv[1]); clocks = dict((m[0], int(m[1]) - int(m[2])) for m in re.findall(r"CLOCK \| (\S+) \| (\d+) \| (\d+)", (folder / "result.txt").read_text()))
    print("Version;Abschnitt;Sekunden;Anteil mit laufender Tonausgabe;Lautheit dBFS;Spitze dBFS;übersteuerte Werte;Grundpegel dBFS;Rauschähnlichkeit 0-1;Anteil über 16 kHz;Schwerpunkt Hz;Sprünge")
    x = load(folder / "all.flac"); noted = np.array([[int(v) for v in l.split()] for l in (folder / "sizes.txt").read_text().splitlines() if len(l.split()) == 2], dtype=np.float64)
    # The file only grows while the sound card runs. A moment in time is a place in the file, and a part in which it does not grow is silence.
    place = lambda ms: max(0, int((np.interp(ms, noted[:, 0], noted[:, 1]) - 44) / 4))
    for name in sys.argv[2:]:
        opened = {}
        for line in (folder / f"{name}.marks").read_text().splitlines():
            m = re.match(r"AUDIO_MARK (\d+) (.+) (an|aus)$", line)
            if not m: continue
            at = int(m[1]) + clocks.get(name, 0)
            if m[3] == "an": opened[m[2]] = at; continue
            a = opened.pop(m[2], None)
            if a is None: continue
            part = x[place(a):place(at)]; want = int((at - a) / 1000 * RATE); running = min(1.0, len(part) / max(1, want))
            r = measure(np.vstack([part, np.zeros((max(0, want - len(part)), 2), dtype=part.dtype)]))
            print(f"{name};{m[2]};{(at - a) / 1000:.1f};{running:.2f};{r['loud']:.1f};{r['peak']:.1f};{r['clip']};{r['floor']:.1f};{r['flat']:.3f};{r['high']:.4f};{r['mid']:.0f};{r['jumps']}")


if __name__ == "__main__": main()
