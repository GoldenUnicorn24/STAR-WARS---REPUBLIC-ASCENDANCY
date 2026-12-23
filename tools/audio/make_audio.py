#!/usr/bin/env python3
"""Synthesises every sound and both pieces of music of the game. Nothing is sampled, recorded or taken from elsewhere.

Usage: python3 tools/audio/make_audio.py app/src/main/assets/audio   (needs numpy, scipy and ffmpeg with libvorbis)
"""
import subprocess, sys, wave, os, tempfile
import numpy as np

from scipy.signal import resample_poly

# Everything is calculated at 32 kHz and written at 48 kHz, the rate of the output of today's phones. Until 1.0 the files had 32 kHz and
# the mixer of the phone had to convert every sound while it played. Now that step is done once, here, with a proper filter.
SR = 32000
OUT = 48000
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
def singing(x, f, q):
    """A resonant filter that follows [f]. What comes in as noise leaves as a breathy tone: air that sings instead of hiss."""
    f = np.broadcast_to(np.asarray(f, float), x.shape); y = np.empty_like(x); lo = bd = 0.0
    for i in range(len(x)):
        k = 2 * np.sin(np.pi * min(f[i], SR / 7) / SR); lo += k * bd; hi = x[i] - lo - bd / q; bd += k * hi; y[i] = bd
    return y / np.abs(y).max()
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
    s['heavy'] = level(shot(760, 92, 0.52, 1.5, 0.7, 3.4), 0.62)
    s['turbolaser'] = level(shot(1180, 190, 0.34, 0.9, 0.5, 4.2), 0.68)
    s['laser'] = level(shot(1750, 520, 0.15, 0.2, 0.4, 4.5), 0.6)
    s['fighter'] = level(mix(shot(2300, 780, 0.11, 0, 0.3), late(shot(2180, 720, 0.11, 0, 0.3) * 0.85, 0.075)), 0.55)
    x = t(0.6); ph = sweep(540, 130, 0.6, 2.2)
    s['ion'] = level(soft(np.sin(ph + 3 * np.sin(2 * np.pi * 34 * x)) * np.sin(2 * np.pi * 71 * x + 1) * env(0.6, 0.01, 4) + band(noise(0.6), 2500, 7000) * env(0.6, 0.002, 9) * 0.25), 0.7)
    x = t(0.85) / 0.85
    # Since 1.1 the drive of the torpedo sings and hisses no more: three of four moments of the old one were plain noise.
    air = noise(0.85); f = 210 + 620 * np.sin(np.pi * x) ** 1.4; ph = 2 * np.pi * np.cumsum(f) / SR
    s['torpedo'] = level((singing(air, f * 1.5, 9) * .55 + np.sin(ph + .8 * np.sin(ph * .5)) * .5 + .22 * np.sin(ph * 2.01)) * np.sin(np.pi * np.minimum(x * 1.5, 1)) ** 0.6 * (1 - x) ** 0.7 + 0.35 * np.sin(sweep(95, 210, 0.85, -0.6)) * (1 - x), 0.62)
    x = t(0.45)
    s['shield'] = level(sum(np.sin(2 * np.pi * f * x + i) * np.exp(-x * d) * g for i, (f, d, g) in enumerate([(612, 9, 1), (1043, 12, .7), (1667, 15, .5), (2481, 20, .35), (3390, 26, .25)])) * np.minimum(x / .003, 1) * (1 + .4 * np.sin(2 * np.pi * 27 * x)) + band(noise(0.45), 1800, 6500) * env(0.45, .001, 13) * .6, 0.55)
    x = t(0.5); crack = (rng.random(len(x)) > .9965) * rng.uniform(.3, 1, len(x))
    s['hull'] = level(soft(lowpass(lowpass(noise(0.5), 900 * np.exp(-7 * x) + 90), 1400) * env(0.5, .002, 7) * 7 + np.sin(sweep(130, 38, 0.5, 6)) * env(0.5, .002, 7) + sum(np.sin(2 * np.pi * f * x) * np.exp(-x * d) * g for f, d, g in ((311, 14, .4), (487, 18, .3), (842, 26, .18))) + lowpass(crack, 2200) * np.exp(-9 * x) * 1.2), 0.52)
    x = t(1.1); crackle = band(noise(1.1), 900, 7500) * (np.sin(2 * np.pi * (46 - 26 * x) * x) > .25) * np.exp(-2.6 * x)
    # The discharge crackles in pitches instead of noise.
    s['overload'] = level(soft(np.sin(sweep(980, 48, 1.1, 2.6)) * env(1.1, .004, 3.2) + singing(crackle, 1500 - 700 * x, 7) * np.exp(-2.2 * x) * .7 + np.sin(2 * np.pi * 137 * x + 3 * np.sin(2 * np.pi * 61 * x)) * np.exp(-3.4 * x) * .35), 0.56)
    x = t(2.4)
    s['explosion'] = level(soft(lowpass(lowpass(noise(2.4), 2600 * np.exp(-4.5 * x) + 60), 3200 * np.exp(-5 * x) + 90) * np.exp(-2.1 * x) * 6 * np.minimum(x / .006, 1) + np.sin(sweep(96, 26, 2.4, 5)) * np.exp(-2.4 * x) * 1.1 + lowpass(band(noise(2.4), 60, 260), 260) * np.exp(-1.6 * x) * 2.6) * np.minimum((2.4 - x) / .3, 1), 0.48)
    x = t(1.3); k = x / 1.3
    s['jump'] = level(mix(singing(noise(1.3), 180 + 1900 * k ** 3, 8) * k ** 2 * (k < .62) * 2.0 + np.sin(sweep(70, 520, 1.3, -1.5)) * k ** 2 * (k < .62) * 1.1, late(shot(420, 40, 0.48, 1.6, .25), .8) * .8), 0.8)
    x = t(0.6) / 0.6
    # A catapult and two engines that wind up, no longer only rushing air.
    ph = 2 * np.pi * np.cumsum(120 + 210 * x) / SR
    s['launch'] = level((singing(noise(0.6), 420 + 900 * x, 8) * .5 + .45 * np.sin(ph) + .3 * np.sin(ph * 1.503) + .16 * np.sin(ph * 3.01)) * np.sin(np.pi * x) ** 1.3 + .25 * np.sin(sweep(180, 420, .6, -1)) * np.sin(np.pi * x), 0.36)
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
    """The drives of a fleet as beating low tones. Heard only while the clock of a battle in orbit is running."""
    x = t(24)
    hum = sum(g * np.sin(2 * np.pi * f * x + f) for f, g in ((48, .5), (48.5, .3), (72, .34), (96, .30), (96.75, .2), (144, .16), (192.5, .07)))
    return level(breathing(hum * (.8 + .2 * np.sin(2 * np.pi * x / 6)), .6, .8), 0.27)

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
        out += np.roll(x, int(SR * d)) * g * wet * 2
    return out

def campaign():
    """Calm, wide chords in D minor with a few single notes above them."""
    total = 84.0; length = 80.0; bar = 10.0
    chords = [[38, 50, 57, 62, 65, 72], [34, 46, 53, 62, 65, 69], [41, 48, 57, 60, 67, 69], [36, 48, 55, 62, 64, 67], [38, 50, 57, 60, 65, 69], [43, 50, 55, 58, 62, 69], [34, 46, 58, 62, 65, 72], [33, 45, 52, 57, 61, 64]]
    x = sum(pad(c, i * bar, bar + 4.0, total) for i, c in enumerate(chords))
    tune = [(4, 69), (7, 74), (14, 72), (17.5, 65), (25, 76), (28, 72), (35, 67), (44, 77), (47, 76), (50.5, 74), (56, 70), (64, 74), (67.5, 77), (74, 73)]
    x = x + sum(bell(n, s, total, .16) for s, n in tune)
    return level(breathing(hall(looped(np.concatenate([x, np.zeros(SR)]), length, 4.0)), .8, 2.4), 0.6)

def battle():
    """A low pulse, drums and slow brass-like chords. 96 beats per minute."""
    beat = 60 / 96; bars = 16; length = bars * 4 * beat; total = length + 3
    out = np.zeros(int(SR * total))
    def put(v, at, g=1.0):
        i = int(SR * at); seg = v[:max(0, len(out) - i)]; out[i:i + len(seg)] += seg * g
    roots = [38, 38, 34, 36, 38, 41, 34, 33] * 2
    drum = np.sin(sweep(120, 44, .5, 7)) * env(.5, .002, 6) + lowpass(noise(.5), 420) * env(.5, .001, 12) * 1.6
    noise(.09)  # keeps the random numbers of everything behind it
    # The only thing that hissed all through a battle. Now a small tuned click.
    tick = sum(np.sin(2 * np.pi * f * t(.09) + f) * g for f, g in ((1864, .5), (2489, .3), (3136, .2))) * env(.09, .002, 14) * .5
    for b, root in enumerate(roots):
        at = b * 4 * beat
        for s in range(16):
            f = midi(root + (12 if s % 8 in (3, 6) else 0)); x = t(beat / 4 * 1.5)
            v = np.sign(np.sin(2 * np.pi * f * x)) * .35 + np.sin(2 * np.pi * f * x)
            put(lowpass(v * np.exp(-7 * x / x[-1]) * np.minimum(x / .004, 1), 520), at + s * beat / 4, .34 if s % 4 else .5)
        for s, g in ((0, 1), (1.5, .55), (2.5, .75), (3.5, .4)): put(drum, at + s * beat, g * .75)
        if b >= 4:
            for s in range(8): put(tick, at + s * beat / 2, .06 if s % 2 else .10)
        if b % 2 == 0: out[:] += pad([root + 12, root + 19, root + 24, root + 27 if root in (38, 33) else root + 28], at, 8 * beat + 1.5, total, .75, 1500)[:len(out)]
    # No offset, and a few milliseconds of rest at the seam: too short to hear, long enough not to click.
    return level(breathing(soft(hall(looped(out, length, 1.0), .2), 1.3), .006, .03), 0.62)

def breathing(x, lead, tail):
    """A loop that comes out of silence and returns to it. A player that leaves a gap between two rounds then leaves it where nothing sounds."""
    a, b = int(SR * lead), int(SR * tail); out = x - x.mean()
    out[:a] *= .5 - .5 * np.cos(np.pi * np.arange(a) / a)
    out[-b:] *= .5 + .5 * np.cos(np.pi * np.arange(1, b + 1) / b)
    return out

def swell(sec, period, shift, low=.25):
    """Slow rise and fall between [low] and 1."""
    return low + (1 - low) * (.5 - .5 * np.cos(2 * np.pi * (t(sec) / period + shift)))

def voices(sec, parts):
    """Held tones, each with its own slow swell and a slightly detuned twin. Pure sums of sines: there is no noise in it."""
    x = t(sec); out = np.zeros(len(x))
    for f, g, period, shift in parts:
        out += g * swell(sec, period, shift) * (np.sin(2 * np.pi * f * x + f) + .55 * np.sin(2 * np.pi * f * 1.0023 * x + 2 * f) + .18 * np.sin(2 * np.pi * f * 2 * x + 3 * f)) / 1.73
    return out

def signals(out, notes):
    """Single soft tones (second, midi note, gain, decay) with a rounded beginning."""
    for at, n, g, long in notes:
        x = t(long); f = midi(n)
        v = (np.sin(2 * np.pi * f * x) + .22 * np.sin(2 * np.pi * f * 2.003 * x) * np.exp(-3 * x)) * np.exp(-4.2 * x / long) * np.minimum(x / .05, 1) * np.minimum((long - x) / .1, 1) * g
        i = int(SR * at); v = v[:max(0, len(out) - i)]; out[i:i + len(v)] += v
    return out

# The rooms. Until 0.5.0 they were filtered noise, which a phone plays as hiss. Now every room is a chord that breathes, with long rests.
def bridge():
    """On board: a low fifth far below and two quiet consoles."""
    x = voices(48, [(55, .30, 24, 0), (82.4, .26, 16, .3), (110, .34, 48, .1), (164.8, .20, 24, .55), (220, .10, 16, .8)])
    return level(breathing(signals(x, [(7.5, 81, .05, 1.6), (8.0, 84, .035, 1.4), (22.0, 76, .05, 1.8), (35.5, 81, .045, 1.6), (36.1, 79, .03, 1.4)]), 5, 6), .24)

def temple():
    """Coruscant, the temple: single bowls over a very soft open chord."""
    x = voices(54, [(146.8, .16, 27, .1), (220, .12, 18, .45), (293.7, .07, 27, .7)])
    return level(breathing(signals(x, [(4, 62, .26, 9), (13, 69, .20, 8), (21, 64, .22, 9), (31, 74, .13, 7), (37, 57, .26, 10)]), 4, 6), .24)

def station():
    """Staff rooms on a planet: a warm fifth and a distant call signal now and then."""
    x = voices(48, [(98, .30, 24, .2), (146.8, .28, 48, .0), (196, .17, 16, .5), (246.9, .08, 24, .8)])
    return level(breathing(signals(x, [(11, 74, .06, 1.6), (11.5, 79, .05, 1.8), (30, 71, .06, 2.0)]), 5, 6), .22)

def quarters():
    """Own quarters: the quietest room, one slow warm chord."""
    x = voices(48, [(110, .28, 48, 0), (164.8, .24, 24, .25), (220, .16, 48, .5), (277.2, .09, 24, .6)])
    return level(breathing(x, 7, 8), .18)

def field():
    """Open ground: a wide, hollow sound that glides like wind would, but made of tones."""
    sec = 50; x = t(sec); out = voices(sec, [(73.4, .30, 25, .1), (110, .26, 50, .3)])
    for f, g, wide, period, shift in ((311, .12, .035, 12.5, .1), (415, .09, .045, 16.7, .4), (523, .05, .05, 10, .75)):
        glide = f * (1 + wide * np.sin(2 * np.pi * (x / (period * 2) + shift)))
        out += g * swell(sec, period, shift, 0) ** 2 * np.sin(2 * np.pi * np.cumsum(glide) / SR)
    return level(breathing(out, 4, 6), .24)

def save(name, data, folder, rate):
    with tempfile.NamedTemporaryFile(suffix='.wav') as f:
        with wave.open(f.name, 'wb') as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(OUT); w.writeframes((np.clip(resample_poly(data, OUT // 1000, SR // 1000), -1, 1) * 32767).astype('<i2').tobytes())
        subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', f.name, '-c:a', 'libvorbis', '-q:a', rate, '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact', os.path.join(folder, name + '.ogg')], check=True)

if __name__ == '__main__':
    folder = sys.argv[1]; os.makedirs(folder, exist_ok=True)
    # Further names write only these files. Everything is still computed in the same order, so the random numbers stay the same.
    only = set(sys.argv[2:])
    def write(name, data, rate):
        if not only or name in only: save(name, data, folder, rate)
    for name, data in effects().items(): write(name, data, '4')
    write('engines', engines(), '4')
    write('music_campaign', campaign(), '5')
    write('music_battle', battle(), '4')
    for name, room in (('ambience_bridge', bridge), ('ambience_field', field), ('ambience_temple', temple), ('ambience_station', station), ('ambience_quarters', quarters)):
        write(name, room(), '4')
