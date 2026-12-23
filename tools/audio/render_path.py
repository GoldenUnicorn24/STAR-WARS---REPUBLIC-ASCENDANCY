#!/usr/bin/env python3
"""Renders what the game sends to the output, step by step the way GameAudio and CueMix do it, and measures the result.

Usage: python3 tools/audio/render_path.py SOUNDS LIST.csv [--music music_battle] [--engines] [--presence 1.8] [--loud 1.0] [--limit 5] [--resample linear|good] [--wav out.wav]
LIST.csv comes from SoundPathV110Test (-DcaptureQa=true, app/build/sound): every sound a real battle asked for, with time, side, level, speed and priority.

A 100 ms window counts as noise if its spectrum between 300 Hz and 10 kHz is flat (more than 0.25, white noise reaches 0.56 with this method)
and it is louder than -62 dB. The longest stretch says whether single hits melt into a carpet of noise.
This is a calculation of the signal, not a listening test, and says nothing about the loudspeaker of a certain phone.
"""
import argparse, csv, os, subprocess, wave
import numpy as np
from scipy.signal import resample_poly

OUT = 48000
def db(x): return float(20 * np.log10(max(x, 1e-9)))

def decode(path):
    """In the rate of the file itself, so that the step to the rate of the device can be looked at."""
    rate = int(subprocess.run(['ffprobe', '-v', 'error', '-show_entries', 'stream=sample_rate', '-of', 'csv=p=0', path], capture_output=True, text=True, check=True).stdout.strip())
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', path, '-ac', '1', '-f', 'f32le', '-'], capture_output=True, check=True).stdout
    return np.frombuffer(raw, '<f4').astype(float), rate

def to_device(x, rate, speed=1.0, how='good'):
    step = rate * speed / OUT
    if how == 'good' and speed == 1.0: return x if rate == OUT else resample_poly(x, OUT // 1000, rate // 1000)
    # What a simple mixer does: a straight line between two samples.
    at = np.arange(int(len(x) / step)) * step; return np.interp(at, np.arange(len(x)), x)

def flatness(w):
    s = np.abs(np.fft.rfft(w * np.hanning(len(w)))) ** 2; f = np.fft.rfftfreq(len(w), 1 / OUT); b = s[(f > 300) & (f < 10000)] + 1e-18
    return float(np.exp(np.mean(np.log(b))) / np.mean(b))

def measure(name, x):
    n = OUT // 10; m = x.mean(1) if x.ndim == 2 else x; win = [m[i:i + n] for i in range(0, len(m) - n + 1, n)]
    noisy = [db(np.sqrt((w ** 2).mean())) > -62 and flatness(w) > 0.25 for w in win]; run = best = 0
    for y in noisy: run = run + 1 if y else 0; best = max(best, run)
    spec = np.abs(np.fft.rfft(m)) ** 2; f = np.fft.rfftfreq(len(m), 1 / OUT)
    return dict(signal=name, sekunden=round(len(m) / OUT, 1), spitze_db=round(db(np.abs(x).max()), 1), pegel_db=round(db(np.sqrt((x ** 2).mean())), 1), voll=int((np.abs(x) >= 1).sum()), versatz=round(float(np.abs(m.mean())), 6),
                rauschfenster_pct=round(100 * sum(noisy) / max(1, len(noisy)), 1), laengstes_rauschen_s=round(best / 10, 1), ueber_2khz_db=round(db(np.sqrt(2 * spec[f > 2000].sum()) / len(m)), 1), ueber_16khz_db=round(db(np.sqrt(2 * spec[f > 16000].sum()) / len(m)), 1))

def render(folder, rows, seconds, limit=5, how='linear', loud=1.0):
    """The pool: a new sound takes the place of the oldest with the lowest priority, if that is not higher than its own."""
    out = np.zeros((int(OUT * seconds), 2)); cache = {}; voices = []; dropped = 0
    def piece(name, speed):
        if name not in cache: cache[name] = decode(os.path.join(folder, name + '.ogg'))
        x, rate = cache[name]; return to_device(x, rate, speed, how)
    for r in rows:
        at = int(int(r['ms']) * OUT / 1000)
        if at >= len(out): break
        voices = [v for v in voices if v['end'] > at]
        if len(voices) >= limit:
            weakest = min(voices, key=lambda v: (v['priority'], v['start']))
            if weakest['priority'] > int(r['priority']): dropped += 1; continue
            out[at:weakest['end']] -= weakest['data'][at - weakest['start']:weakest['end'] - weakest['start']]; voices.remove(weakest)
        x = piece(r['file'], float(r['rate']))[:len(out) - at]; data = np.stack([x * float(r['left']) * loud, x * float(r['right']) * loud], 1)
        out[at:at + len(x)] += data; voices.append(dict(start=at, end=at + len(x), data=data, priority=int(r['priority'])))
    return out, dropped

if __name__ == '__main__':
    p = argparse.ArgumentParser(); p.add_argument('sounds'); p.add_argument('list'); p.add_argument('--music'); p.add_argument('--engines', action='store_true'); p.add_argument('--loud', type=float, default=1.0, help='for the short sounds, whose list already holds their level')
    p.add_argument('--presence', type=float, default=1.8, help='CueMix.PRESENCE, 1.0 for version 1.0')
    p.add_argument('--percent', type=int, default=35, help='slider of the music'); p.add_argument('--limit', type=int, default=5); p.add_argument('--resample', default='linear'); p.add_argument('--wav'); p.add_argument('--name', default='')
    a = p.parse_args(); rows = list(csv.DictReader(open(a.list), delimiter=';')); seconds = min(60, int(rows[-1]['ms']) / 1000 + 3)
    fx, dropped = render(a.sounds, rows, seconds, a.limit, a.resample, a.loud); beds = np.zeros(len(fx))
    def loop(name, gain):
        x, rate = decode(os.path.join(a.sounds, name + '.ogg')); return np.resize(to_device(x, rate, 1.0, a.resample), len(fx)) * gain * a.presence
    if a.music: beds = beds + loop(a.music, (a.percent / 100) ** 2 * 0.46)
    if a.engines: beds = beds + loop('engines', 0.7 ** 2 * 0.16)
    whole = fx + beds[:, None]; result = [measure(a.name + 'nur Klänge', fx), measure(a.name + 'nur Musik und Triebwerke', beds), measure(a.name + 'alles zusammen', whole)]
    print(';'.join(result[0].keys()) + ';verdraengt')
    for r in result: print(';'.join(str(v) for v in r.values()) + f';{dropped}')
    if a.wav:
        with wave.open(a.wav, 'wb') as w: w.setnchannels(2); w.setsampwidth(2); w.setframerate(OUT); w.writeframes((np.clip(whole, -1, 1) * 32767).astype('<i2').tobytes())
