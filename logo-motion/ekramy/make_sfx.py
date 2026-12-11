"""Sound design for the Ekramy Farouk reveal. Reads timeline.json (dumped from index.html) and writes sfx.wav.

Each kufic stroke gets a pen swipe panned to where it is drawn and a soft landing note;
the notes walk a D-minor pentatonic scale, so the build plays a small melody.
"""
import json, os, wave
import numpy as np
from scipy.signal import butter, sosfilt

HERE = os.path.dirname(os.path.abspath(__file__))
TL = json.load(open(os.path.join(HERE, 'timeline.json')))
SR, DUR = 48000, 6.5
n = int(SR * DUR)
out = np.zeros((n, 2))
rng = np.random.default_rng(9)


def bp(x, lo, hi, order=2):
    return sosfilt(butter(order, [lo, hi], 'bandpass', fs=SR, output='sos'), x)


def lp(x, f, order=2):
    return sosfilt(butter(order, f, 'lowpass', fs=SR, output='sos'), x)


def hp(x, f, order=2):
    return sosfilt(butter(order, f, 'highpass', fs=SR, output='sos'), x)


def T(length):
    return np.arange(int(length * SR)) / SR


def add(start, sig, pan=0.0, gain=1.0):
    i = int(max(0, start) * SR); sig = sig[: max(0, n - i)] * gain
    out[i:i + len(sig), 0] += sig * np.sqrt((1 - pan) / 2) * 1.41
    out[i:i + len(sig), 1] += sig * np.sqrt((1 + pan) / 2) * 1.41


def swipe(length, bright):
    """Pen/brush swipe: air that swells with the pen speed and brightens as it moves."""
    t = T(length); k = t / length
    speed = np.sin(np.pi * k) ** 1.5                        # quad in-out pen → speed peaks mid-stroke
    noise = rng.standard_normal(len(t))
    body = bp(noise, 500, 2200) * 0.9 + bp(noise, 2500 + 2500 * bright, 9000) * (0.4 + 0.5 * bright)
    return body * speed


def land(f):
    """Soft block landing: a muted, marimba-like note with a little thump."""
    t = T(0.9)
    tone = (np.sin(2 * np.pi * f * t) + 0.28 * np.sin(2 * np.pi * f * 3.98 * t) * np.exp(-t * 18)) * np.exp(-t * 6.5)
    thump = np.sin(2 * np.pi * (90 + 80 * np.exp(-t * 40)) * t) * np.exp(-t * 22)
    click = hp(rng.standard_normal(len(t)), 3000) * np.exp(-t * 250) * 0.3
    return (tone * 0.55 + thump * 0.5 + click) * np.minimum(1, t / 0.002)


def riser(length):
    t = T(length); k = t / length
    noise = rng.standard_normal(len(t))
    return (lp(noise, 1200) * 1.2 + hp(noise, 4000) * 0.25) * k ** 2.5


def boom():
    t = T(2.5)
    f = 42 + 70 * np.exp(-t * 9); ph = 2 * np.pi * np.cumsum(f) / SR
    tail = lp(rng.standard_normal(len(t)), 300) * np.exp(-t * 2.2)
    return np.sin(ph) * np.exp(-t * 1.9) * 1.1 + tail * 1.2 + hp(rng.standard_normal(len(t)), 2000) * np.exp(-t * 40) * 0.25


def tick(f):
    t = T(0.12)
    return (np.sin(2 * np.pi * f * t) * 0.6 + bp(rng.standard_normal(len(t)), 2500, 8000) * 0.5) * np.exp(-t * 70)


def shimmer(length):
    t = T(length); s = np.zeros(len(t))
    for _ in range(36):
        i = int(rng.random() * (len(t) - 5000)); f = 2500 + rng.random() * 5500; tt = np.arange(5000) / SR
        s[i:i + 5000] += np.sin(2 * np.pi * f * tt) * np.exp(-tt * 45) * (0.4 + 0.6 * rng.random())
    return s * np.sin(np.pi * t / length) * 0.12


# ---------------- timeline ----------------
add(0.0, riser(0.6), gain=0.25)                                   # air as the grid appears
add(0.15, shimmer(0.9), gain=0.6)

scale = [146.83, 174.61, 196.00, 220.00, 261.63]                  # D F G A C
melody = [4, 3, 2, 3, 1, 0, 4, 3, 2, 1, 0, 1, 3, 2, 0, 2, 1, 2, 0]  # one note per stroke
for i, s in enumerate(TL['strokes']):
    pan = (s['cx'] * 2 - 1) * 0.8
    bright = min(1, s['len'] / 1300)
    add(s['t0'], swipe(s['dur'], bright), pan=pan, gain=0.22 + 0.18 * bright)
    note = scale[melody[i % len(melody)]] * (2 if i % 2 == 0 else 1)
    add(s['t0'] + s['dur'] - 0.03, land(note), pan=pan, gain=0.42)

end = TL['buildEnd']
add(end - 0.55, riser(0.55), gain=0.45)                           # swell into the hit
add(end, boom(), gain=1.0)                                        # logo complete
for i in range(TL['letters']):                                    # name rising letter by letter
    add(TL['nameT'] + i * 0.055 + 0.12, tick(1900 + 60 * i), pan=-0.3 + 0.6 * i / TL['letters'], gain=0.28)
add(TL['shine'], shimmer(0.9), gain=1.0)                          # light sweep

t = np.arange(n) / SR                                             # warm D-minor drone under the end card
pad = sum(a * np.sin(2 * np.pi * f * t + i) for i, (f, a) in enumerate([(73.42, 1), (110, .7), (146.83, .6), (174.61, .35), (220, .3)]))
pad *= 0.04 * (1 + 0.15 * np.sin(2 * np.pi * 0.3 * t))
pad *= np.clip((t - end + 0.2) / 1.0, 0, 1) * np.clip((DUR - t) / 1.3, 0, 1)
out += pad[:, None]

out = out / np.max(np.abs(out)) * 0.89
out[-int(0.05 * SR):] *= np.linspace(1, 0, int(0.05 * SR))[:, None]
with wave.open(os.path.join(HERE, 'sfx.wav'), 'wb') as w:
    w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR)
    w.writeframes((out * 32767).astype('<i2').tobytes())
print('sfx.wav written')
