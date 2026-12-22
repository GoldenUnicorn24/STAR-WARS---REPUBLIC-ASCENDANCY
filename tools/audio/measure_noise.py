"""Measures every shipped sound: peak, level, offset, clipping, the join of a loop and how much of it is noise rather than tone.
Flatness 0 is a pure tone, 1 is white noise. Needs ffmpeg and numpy. Usage: python3 tools/audio/measure_noise.py > docs/V1.0_AUDIO_MEASUREMENTS.csv"""
import glob, json, os, subprocess
import numpy as np

def db(x): return 20 * np.log10(max(x, 1e-9))
print("datei;abtastrate;kanaele;sekunden;spitze_db;pegel_db;versatz;uebersteuert;leiseste_100ms_db;anteil_ueber_8khz_pct;rauschanteil_flatness;sprung_am_schleifenende")
for f in sorted(glob.glob(os.path.join(os.path.dirname(__file__), "../../app/src/main/assets/audio/*.ogg"))):
    s = json.loads(subprocess.run(["ffprobe", "-v", "error", "-show_streams", "-of", "json", f], capture_output=True, text=True).stdout)["streams"][0]
    ch, sr = int(s["channels"]), int(s["sample_rate"])
    a = np.frombuffer(subprocess.run(["ffmpeg", "-v", "error", "-i", f, "-f", "f32le", "-"], capture_output=True).stdout, dtype=np.float32).reshape(-1, ch).astype(np.float64)
    m = a.mean(1); n = sr // 10
    win = [np.sqrt((m[i:i + n] ** 2).mean()) for i in range(0, max(len(m) - n, 1), n)]
    k = 2048; frames = [m[i:i + k] * np.hanning(k) for i in range(0, max(len(m) - k, 1), k) if len(m[i:i + k]) == k]
    spectrum = np.mean([np.abs(np.fft.rfft(x)) ** 2 for x in frames], axis=0) if frames else np.abs(np.fft.rfft(m, k)) ** 2
    fr = np.fft.rfftfreq(k, 1 / sr); band = spectrum[(fr > 100) & (fr < 6000)] + 1e-15
    flat = float(np.exp(np.mean(np.log(band))) / np.mean(band))
    print(f"{os.path.basename(f)};{sr};{ch};{len(a)/sr:.2f};{db(np.abs(a).max()):.1f};{db(np.sqrt((a**2).mean())):.1f};{np.abs(a.mean(0)).max():.5f};{int((np.abs(a) >= 0.999).sum())};{db(min(win)):.1f};{100*spectrum[fr > 8000].sum()/spectrum.sum():.2f};{flat:.3f};{np.abs(a[0]-a[-1]).max():.4f}")
