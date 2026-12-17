#!/usr/bin/env python3
"""Synthesises every sound and both pieces of music of the game. Nothing is sampled, recorded or taken from elsewhere.

Usage: python3 tools/audio/make_audio.py app/src/main/assets/audio   (needs numpy and ffmpeg with libvorbis)
"""
import subprocess, sys, wave, os, tempfile
import numpy as np

SR = 32000
rng = np.random.default_rng(22)

def t(sec): return np.arange(int(SR * sec)) / SR
def sweep(a, b, sec, curve=3.0):
    x = t(sec) / sec
    f = b + (a - b) * np.exp(-curve * x)
    return 2 * np.pi * np.cumsum(f) / SR
def env(sec, attack=0.004, decay=5.0):
    x = t(sec)
    return np.minimum(x / attack, 1) * np.exp(-decay * x / sec) * np.minimum((sec - x) / 0.02, 1)
def noise(sec): return rng.standard_normal(int(SR * sec))
def lowpass(x, cut):
    """One pole, cut may change over time."""
    cut = np.broadcast_to(np.asarray(cut, float), x.shape)
    a = 1 - np.exp(-2 * np.pi * cut / SR)
    y = np.empty_like(x); s = 0.0
    for i in range(len(x)): s += a[i] * (x[i] - s); y[i] = s
    return y
def band(x, lo, hi): return lowpass(x, hi) - lowpass(x, lo)
def mix(*parts):
    out = np.zeros(max(len(p) for p in parts))
    for p in parts: out[:len(p)] += p
    return out
def late(x, sec): return np.concatenate([np.zeros(int(SR * sec)), x])
def level(x, peak): return x / max(1e-9, np.abs(x).max()) * peak
def soft(x, drive=1.6): return np.tanh(x * drive) / np.tanh(drive)

def shot(a, b, sec, body, grit, curve=4.0):
    ph = sweep(a, b, sec, curve)
    tone = np.sin(ph + 2.2 * np.exp(-9 * t(sec) / sec) * np.sin(ph * 1.51)) + 0.35 * np.sin(ph * 2.01)
    thump = np.sin(sweep(150, 42, sec, 7)) * np.exp(-9 * t(sec) / sec) * body
    return soft((tone * env(sec, 0.002, 5.5) + thump + band(noise(sec), 600, 5200) * env(sec, 0.001, 16) * grit))

def effects():
    s = {}
    s['heavy'] = level(shot(760, 92, 0.52, 1.5, 0.7, 3.4), 0.9)
    s['turbolaser'] = level(shot(1180, 190, 0.34, 0.9, 0.5, 4.2), 0.8)
    s['laser'] = level(shot(1750, 520, 0.15, 0.2, 0.4, 4.5), 0.6)
    s['fighter'] = level(mix(shot(2300, 780, 0.11, 0, 0.3), late(shot(2180, 720, 0.11, 0, 0.3) * 0.85, 0.075)), 0.55)
    x = t(0.6); ph = sweep(540, 130, 0.6, 2.2)
    s['ion'] = level(soft(np.sin(ph + 3 * np.sin(2 * np.pi * 34 * x)) * np.sin(2 * np.pi * 71 * x + 1) * env(0.6, 0.01, 4) + band(noise(0.6), 2500, 7000) * env(0.6, 0.002, 9) * 0.25), 0.7)
    x = t(0.85) / 0.85
    s['torpedo'] = level(band(noise(0.85), 160 + 380 * x, 700 + 2600 * np.sin(np.pi * x) ** 2) * np.sin(np.pi * np.minimum(x * 1.5, 1)) ** 0.6 * (1 - x) ** 0.7 + 0.16 * np.sin(sweep(95, 210, 0.85, -0.6)) * (1 - x), 0.75)
    x = t(0.45)
    s['shield'] = level(sum(np.sin(2 * np.pi * f * x + i) * np.exp(-x * d) * g for i, (f, d, g) in enumerate([(612, 9, 1), (1043, 12, .7), (1667, 15, .5), (2481, 20, .35), (3390, 26, .25)])) * np.minimum(x / .003, 1) * (1 + .4 * np.sin(2 * np.pi * 27 * x)) + band(noise(0.45), 1800, 6500) * env(0.45, .001, 13) * .6, 0.55)
    x = t(0.5); crack = (rng.random(len(x)) > .9965) * rng.uniform(.3, 1, len(x))
    s['hull'] = level(soft(lowpass(noise(0.5), 900 * np.exp(-7 * x) + 90) * env(0.5, .002, 7) * 6 + np.sin(sweep(130, 38, 0.5, 6)) * env(0.5, .002, 7) + lowpass(crack, 3500) * np.exp(-5 * x) * 2.5), 0.85)
    x = t(1.1); crackle = band(noise(1.1), 900, 7500) * (np.sin(2 * np.pi * (46 - 26 * x) * x) > .25) * np.exp(-2.6 * x)
    s['overload'] = level(soft(np.sin(sweep(980, 48, 1.1, 2.6)) * env(1.1, .004, 3.2) + crackle * .9), 0.8)
    x = t(2.4)
    s['explosion'] = level(soft(lowpass(noise(2.4), 2600 * np.exp(-4.5 * x) + 60) * np.exp(-2.1 * x) * 5 * np.minimum(x / .006, 1) + np.sin(sweep(96, 26, 2.4, 5)) * np.exp(-2.4 * x) * 1.1 + band(noise(2.4), 60, 260) * np.exp(-1.3 * x) * 2.2) * np.minimum((2.4 - x) / .3, 1), 0.98)
    x = t(1.3); k = x / 1.3
    s['jump'] = level(mix(band(noise(1.3), 120 + 900 * k ** 3, 500 + 6500 * k ** 3) * k ** 2 * (k < .62) * 2.4 + np.sin(sweep(70, 520, 1.3, -1.5)) * k ** 2 * (k < .62) * .8, late(shot(420, 40, 0.48, 1.6, .5), .8) * .8), 0.8)
    x = t(0.6) / 0.6
    s['launch'] = level(band(noise(0.6), 220, 900 + 1500 * x) * np.sin(np.pi * x) ** 1.3 + .12 * np.sin(sweep(180, 420, .6, -1)) * np.sin(np.pi * x), 0.45)
    s['tap'] = level(np.sin(2 * np.pi * 1320 * t(.045)) * env(.045, .001, 7) + band(noise(.045), 2500, 8000) * env(.045, .0006, 14) * .3, 0.3)
    s['confirm'] = level(mix(np.sin(2 * np.pi * 659 * t(.16)) * env(.16, .003, 5), late(np.sin(2 * np.pi * 988 * t(.22)) * env(.22, .003, 5), .075)), 0.35)
    s['alert'] = level(mix(*[late((np.sin(2 * np.pi * 523 * t(.17)) + .3 * np.sin(2 * np.pi * 1046 * t(.17))) * env(.17, .004, 4), i * .21) for i in range(2)]), 0.4)
    s['message'] = level(mix(*[late(np.sin(2 * np.pi * f * t(.3)) * env(.3, .004, 6), i * .09) for i, f in enumerate([784, 1175, 1568])]), 0.34)
    return s

def looped(x, sec, fade=1.5):
    """Folds the tail of a longer piece into its beginning, so the end meets the start."""
    n = int(SR * sec); f = int(SR * fade)
    out = x[:n].copy(); k = np.linspace(0, 1, f)
    out[:f] = out[:f] * np.sqrt(k) + x[n:n + f] * np.sqrt(1 - k)
    return out

def engines():
    n = noise(7)
    x = t(7)
    return level(looped(lowpass(n, 130) * 3 + band(n, 60, 95) * 2 + .10 * np.sin(2 * np.pi * 48 * x) * (1 + .3 * np.sin(2 * np.pi * .5 * x)), 5.0, 1.0), 0.5)

def midi(n): return 440 * 2 ** ((n - 69) / 12)

def pad(notes, start, sec, total, gain=1.0, bright=900):
    out = np.zeros(int(SR * total)); x = t(sec)
    e = np.minimum(x / 3.2, 1) * np.minimum((sec - x) / 3.6, 1)
    for i, n in enumerate(notes):
        f = midi(n)
        for d, g in ((-.0017, .5), (.0, .7), (.0021, .5)):
            ph = 2 * np.pi * f * (1 + d) * x + i + d * 900
            v = sum(np.sin(ph * h) * g / h ** 1.7 * np.exp(-f * h / bright / 3) for h in range(1, 6))
            i0 = int(SR * start); seg = (v * e * gain / len(notes))[:max(0, len(out) - i0)]
            out[i0:i0 + len(seg)] += seg
    return out

def bell(n, start, total, gain):
    out = np.zeros(int(SR * total)); x = t(4.5); f = midi(n)
    v = (np.sin(2 * np.pi * f * x) + .35 * np.sin(2 * np.pi * f * 2.005 * x) * np.exp(-2 * x) + .12 * np.sin(2 * np.pi * f * 3.01 * x) * np.exp(-4 * x)) * np.exp(-1.25 * x) * np.minimum(x / .02, 1) * gain
    i0 = int(SR * start); seg = v[:max(0, len(out) - i0)]; out[i0:i0 + len(seg)] += seg
    return out

def hall(x, wet=.32):
    out = x.copy()
    for d, g in ((.083, .5), (.137, .42), (.211, .34), (.347, .27), (.521, .2)):
        out[int(SR * d):] += x[:-int(SR * d)] * g * wet * 2
    return out

def campaign():
    """Calm, wide chords in D minor with a few single notes above them."""
    total = 84.0; length = 80.0; bar = 10.0
    chords = [[38, 50, 57, 62, 65, 72], [34, 46, 53, 62, 65, 69], [41, 48, 57, 60, 67, 69], [36, 48, 55, 62, 64, 67], [38, 50, 57, 60, 65, 69], [43, 50, 55, 58, 62, 69], [34, 46, 58, 62, 65, 72], [33, 45, 52, 57, 61, 64]]
    x = sum(pad(c, i * bar, bar + 4.0, total) for i, c in enumerate(chords))
    tune = [(4, 69), (7, 74), (14, 72), (17.5, 65), (25, 76), (28, 72), (35, 67), (44, 77), (47, 76), (50.5, 74), (56, 70), (64, 74), (67.5, 77), (74, 73)]
    x = x + sum(bell(n, s, total, .16) for s, n in tune)
    return level(hall(looped(np.concatenate([x, np.zeros(SR)]), length, 4.0)), 0.6)

def battle():
    """A low pulse, drums and slow brass-like chords. 96 beats per minute."""
    beat = 60 / 96; bars = 16; length = bars * 4 * beat; total = length + 3
    out = np.zeros(int(SR * total))
    def put(v, at, g=1.0):
        i = int(SR * at); seg = v[:max(0, len(out) - i)]; out[i:i + len(seg)] += seg * g
    roots = [38, 38, 34, 36, 38, 41, 34, 33] * 2
    drum = np.sin(sweep(120, 44, .5, 7)) * env(.5, .002, 6) + lowpass(noise(.5), 420) * env(.5, .001, 12) * 1.6
    tick = band(noise(.09), 3000, 9000) * env(.09, .001, 9)
    for b, root in enumerate(roots):
        at = b * 4 * beat
        for s in range(16):
            f = midi(root + (12 if s % 8 in (3, 6) else 0)); x = t(beat / 4 * 1.5)
            v = np.sign(np.sin(2 * np.pi * f * x)) * .35 + np.sin(2 * np.pi * f * x)
            put(lowpass(v * np.exp(-7 * x / x[-1]) * np.minimum(x / .004, 1), 520), at + s * beat / 4, .34 if s % 4 else .5)
        for s, g in ((0, 1), (1.5, .55), (2.5, .75), (3.5, .4)): put(drum, at + s * beat, g * .75)
        if b >= 4:
            for s in range(8): put(tick, at + s * beat / 2, .10 if s % 2 else .17)
        if b % 2 == 0: out[:] += pad([root + 12, root + 19, root + 24, root + 27 if root in (38, 33) else root + 28], at, 8 * beat + 1.5, total, .75, 1500)[:len(out)]
    return level(soft(hall(looped(out, length, 1.0), .2), 1.3), 0.62)

def bridge():
    """Room tone of a ship: air, a deep steady note far below, and now and then a soft signal from a console. 14 seconds, meets itself."""
    sec = 14.0; total = sec + 1.5; x = t(total)
    air = band(noise(total), 140, 700) * (1 + .25 * np.sin(2 * np.pi * x / 7)) * .55 + lowpass(noise(total), 90) * 2.6
    note = .16 * np.sin(2 * np.pi * 55 * x) + .10 * np.sin(2 * np.pi * 82.5 * x + .6) * (1 + .4 * np.sin(2 * np.pi * x / 14))
    out = looped(air + note, sec, 1.5)
    for at, f, g in ((2.1, 1046, .10), (2.28, 1318, .08), (6.4, 880, .07), (10.2, 1174, .09), (10.38, 1174, .05)):
        v = np.sin(2 * np.pi * f * t(.16)) * env(.16, .01, 5) * g; i = int(SR * at); out[i:i + len(v)] += lowpass(v, 1800) * 1.6
    return level(out, .42)

def field():
    """Open ground: wind in gusts and a far, low rumble. 14 seconds, meets itself."""
    sec = 14.0; total = sec + 2.0; x = t(total)
    gust = .55 + .3 * np.sin(2 * np.pi * x / 14) + .15 * np.sin(2 * np.pi * x * 3 / 14 + 1.1)
    wind = band(noise(total), 180 + 160 * gust, 420 + 900 * gust) * gust ** 1.6 * 1.5
    far = lowpass(noise(total), 70) * 3.2 * (.5 + .5 * np.sin(2 * np.pi * x * 2 / 14 + 2) ** 2)
    return level(looped(wind + far, sec, 2.0), .45)

def save(name, data, folder, rate):
    with tempfile.NamedTemporaryFile(suffix='.wav') as f:
        with wave.open(f.name, 'wb') as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((np.clip(data, -1, 1) * 32767).astype('<i2').tobytes())
        subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', f.name, '-c:a', 'libvorbis', '-q:a', rate, '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact', os.path.join(folder, name + '.ogg')], check=True)

if __name__ == '__main__':
    folder = sys.argv[1]; os.makedirs(folder, exist_ok=True)
    for name, data in effects().items(): save(name, data, folder, '4')
    save('engines', engines(), folder, '3')
    save('music_campaign', campaign(), folder, '2')
    save('music_battle', battle(), folder, '2')
    # Added in 0.4.0. They come last, so that the random numbers of everything above stay the same.
    save('ambience_bridge', bridge(), folder, '3')
    save('ambience_field', field(), folder, '3')
