#!/usr/bin/env python3
"""Measures every sound of the game as the phone decodes it, and the mixes that really play together.

Usage: python3 tools/audio/analyze_audio.py app/src/main/assets/audio [--json out.json] [--check]
Needs numpy, scipy and ffmpeg. --check ends with an error if a sound breaks one of the limits below.

"Rauschanteil" is the share of the energy that lies in the broadband floor instead of in tones: the running median over
frequency of a finely resolved spectrum, summed and divided by the whole. White noise reaches about 0.7, a clean chord stays below 0.02.
"Zischen" is the level of everything above 2 kHz, "Boden" the level of the floor alone.
A measurement is not a listening test. It says nothing about how a sound is perceived on a certain phone.
"""
import argparse, json, os, subprocess, sys
import numpy as np
from scipy.ndimage import median_filter

SR = 48000
LOOPS = ('music_campaign', 'music_battle', 'ambience_', 'engines')
# The same formulas as in GameAudio.kt: percent of the channel and of the whole, both squared, times the headroom of the player.
def gain(channel, master=100): return (channel / 100) ** 2 * (master / 100) ** 2
PRESENCE = 1.8  # CueMix.PRESENCE, 1.0 until version 1.0
MIX = {'music': 0.46 * PRESENCE, 'ambience': 0.35 * PRESENCE, 'engines': 0.16 * PRESENCE}
LIMITS = {'peak': 0.985, 'dc': 0.002, 'loop_jump': 0.01, 'loop_noise': 0.05}

def decode(path):
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', path, '-ac', '1', '-ar', str(SR), '-f', 'f32le', '-'], capture_output=True, check=True).stdout
    return np.frombuffer(raw, '<f4').astype(float)

def db(x): return float(20 * np.log10(max(x, 1e-9)))

def spectrum(x):
    n = min(len(x), 1 << 15)
    w = np.hanning(n); hop = max(1, n // 2)
    frames = [x[i:i + n] for i in range(0, max(1, len(x) - n + 1), hop)]
    p = np.mean([np.abs(np.fft.rfft(f * w)) ** 2 for f in frames], axis=0) / (np.sum(w ** 2) * n / 2)
    return np.fft.rfftfreq(n, 1 / SR), p

def measure(x):
    f, p = spectrum(x)
    audible = (f >= 20) & (f <= 16000)
    floor = np.minimum(median_filter(p, 61) / np.log(2), p + 1e-20)
    total = p[audible].sum() + 1e-20
    floor_power = floor[audible].sum()
    top = f[audible][np.argsort(p[audible])[-1]]
    return dict(sekunden=round(len(x) / SR, 2), peak=round(float(np.abs(x).max()), 4), rms_db=round(db(np.sqrt(np.mean(x ** 2))), 1),
        ueber_voll=int((np.abs(x) > 1).sum()), dc=round(float(x.mean()), 5), rauschanteil=round(float(floor_power / total), 3),
        boden_db=round(db(np.sqrt(floor_power)), 1), zischen_db=round(db(np.sqrt(p[f > 2000].sum())), 1), staerkste_hz=round(float(top), 1))

def seam(x):
    """What a loop does where its end meets its beginning, and what remains if the player leaves a short gap there."""
    k = SR // 100
    return dict(sprung=round(float(abs(x[0] - x[-1])), 5), pegel_ende=round(float(np.abs(x[-k:]).max()), 5), pegel_anfang=round(float(np.abs(x[:k]).max()), 5))

def tile(x, n): return np.tile(x, n // len(x) + 1)[:n]

def mixes(sounds, settings):
    n = 60 * SR; out = {}
    def part(name, kind, channel): return tile(sounds[name], n) * gain(channel) * MIX[kind] if name in sounds and channel else np.zeros(n)
    m, a, e = settings['musik'], settings['atmosphaere'], settings['gefecht']
    out['Kampagne'] = part('music_campaign', 'music', m)
    for room in sorted(s for s in sounds if s.startswith('ambience_')):
        out['Kampagne + ' + room] = part('music_campaign', 'music', m) + part(room, 'ambience', a)
        out['nur ' + room] = part(room, 'ambience', a)
    out['Raumkampf (Musik + Triebwerke)'] = part('music_battle', 'music', m) + part('engines', 'engines', e)
    full = part('music_battle', 'music', 100) + part('engines', 'engines', 100)
    shots = np.zeros(n); rng = np.random.default_rng(5)
    # Five voices at most, every one limited to 0.075 as in GameAudio.play.
    for i in range(0, n - 3 * SR, int(SR * 0.12)):
        v = sounds[('explosion', 'heavy', 'turbolaser', 'hull')[rng.integers(4)]] * 0.075 * PRESENCE
        shots[i:i + len(v)] += v
    out['Raumkampf, alle Regler 100, dichtes Feuer'] = full + shots
    return {k: v for k, v in out.items() if np.abs(v).max() > 0}

def main():
    a = argparse.ArgumentParser(); a.add_argument('folder'); a.add_argument('--json'); a.add_argument('--check', action='store_true')
    for k, v in (('musik', 35), ('atmosphaere', 30), ('gefecht', 70)): a.add_argument('--' + k, type=int, default=v)
    o = a.parse_args()
    sounds = {n[:-4]: decode(os.path.join(o.folder, n)) for n in sorted(os.listdir(o.folder)) if n.endswith('.ogg')}
    rows, bad = {}, []
    for name, x in sounds.items():
        r = measure(x); loop = name.startswith(LOOPS)
        if loop: r['schleife'] = seam(x)
        rows[name] = r
        if r['peak'] > LIMITS['peak'] or r['ueber_voll']: bad.append(f'{name}: Spitze {r["peak"]}')
        if loop and abs(r['dc']) > LIMITS['dc']: bad.append(f'{name}: Gleichanteil {r["dc"]}')
        if loop and max(r['schleife'].values()) > LIMITS['loop_jump'] and not name.startswith('music_battle'): bad.append(f'{name}: Schleifengrenze {r["schleife"]}')
        if loop and r['rauschanteil'] > LIMITS['loop_noise'] and not name.startswith('music_battle'): bad.append(f'{name}: Rauschanteil {r["rauschanteil"]}')
    mixed = {k: measure(v) for k, v in mixes(sounds, vars(o)).items()}
    for k, r in mixed.items():
        if r['peak'] > LIMITS['peak']: bad.append(f'Mix {k}: Spitze {r["peak"]}')
    head = ['sekunden', 'peak', 'rms_db', 'ueber_voll', 'dc', 'rauschanteil', 'boden_db', 'zischen_db', 'staerkste_hz']
    print('| Signal | ' + ' | '.join(head) + ' |\n|' + ' --- |' * (len(head) + 1))
    for part in (rows, mixed):
        for name, r in part.items(): print(f'| {name} | ' + ' | '.join(str(r[h]) for h in head) + ' |')
    for name, r in rows.items():
        if 'schleife' in r: print(f'Schleife {name}: {r["schleife"]}')
    if o.json: json.dump(dict(regler={k: vars(o)[k] for k in ('musik', 'atmosphaere', 'gefecht')}, dateien=rows, mischungen=mixed), open(o.json, 'w'), indent=1, ensure_ascii=False)
    print('\nGrenzen eingehalten' if not bad else '\nVERLETZT:\n' + '\n'.join(bad))
    if o.check and bad: sys.exit(1)

if __name__ == '__main__': main()
