"""Synthesises sfx.wav for the Artivity reveal (48 kHz stereo, 6.5 s), synced to index.html's timeline."""
import os, wave
import numpy as np
from scipy.signal import butter, sosfilt

SR, DUR = 48000, 6.5
n = int(SR * DUR)
out = np.zeros((n, 2))
rng = np.random.default_rng(5)


def bp(x, lo, hi, order=2):
    return sosfilt(butter(order, [lo, hi], 'bandpass', fs=SR, output='sos'), x)


def lp(x, f, order=2):
    return sosfilt(butter(order, f, 'lowpass', fs=SR, output='sos'), x)


def add(start, sig, pan=0.0, gain=1.0):
    i = int(start * SR); sig = sig[: max(0, n - i)] * gain
    out[i:i + len(sig), 0] += sig * np.sqrt((1 - pan) / 2) * 1.41
    out[i:i + len(sig), 1] += sig * np.sqrt((1 + pan) / 2) * 1.41


def T(length):
    return np.arange(int(length * SR)) / SR


def scribble(length, rate=8.0):
    """Pencil on paper: band-passed grain, chopped into irregular strokes."""
    t = T(length); m = len(t)
    grain = bp(rng.standard_normal(m), 1800, 7000) + 0.5 * bp(rng.standard_normal(m), 400, 1200)
    f = rate * (1 + 0.25 * np.sin(2 * np.pi * 0.9 * t + rng.random() * 6))
    strokes = np.abs(np.sin(np.pi * np.cumsum(f) / SR)) ** 0.7
    rough = 0.7 + 0.3 * lp(rng.standard_normal(m), 30) / 0.2
    env = np.minimum(1, t / 0.05) * np.minimum(1, (length - t) / 0.08)
    return grain * strokes * np.clip(rough, 0.3, 1.3) * env * 0.5


def whoosh(length, peak=0.85):
    t = T(length); m = len(t); k = t / length
    env = np.where(k < peak, (k / peak) ** 2.2, ((1 - k) / (1 - peak)) ** 1.3)
    centre = 300 + 2500 * env                       # brighter as it passes
    noise = rng.standard_normal(m)
    lo, hi = lp(noise, 900), bp(noise, 1500, 6000)
    mix = env * (lo * 1.6 + hi * (centre / 2800) * 0.8)
    return mix


def wood_tick():
    t = T(0.5)
    click = bp(rng.standard_normal(len(t)), 2500, 9000) * np.exp(-t * 180)
    body = (np.sin(2 * np.pi * 1850 * t) * 0.6 + np.sin(2 * np.pi * 960 * t)) * np.exp(-t * 38)
    thump = np.sin(2 * np.pi * (70 + 60 * np.exp(-t * 30)) * t) * np.exp(-t * 9)
    return click * 1.2 + body * 0.45 + thump * 0.9


def soft_thump():
    t = T(0.6)
    return np.sin(2 * np.pi * (55 + 70 * np.exp(-t * 25)) * t) * np.exp(-t * 7) + \
        lp(rng.standard_normal(len(t)), 400) * np.exp(-t * 20) * 0.5


def pop(f0):
    t = T(0.18)
    f = f0 * (0.55 + 0.45 * np.exp(-t * 40)); ph = 2 * np.pi * np.cumsum(f) / SR
    return np.sin(ph) * np.exp(-t * 32) * np.minimum(1, t / 0.002)


def swish(length=0.6):
    t = T(length); k = t / length
    return bp(rng.standard_normal(len(t)), 2500, 9000) * np.sin(np.pi * k) ** 3 * 0.6


def popper():
    t = T(0.7)
    burst = bp(rng.standard_normal(len(t)), 600, 8000) * np.exp(-t * 14)
    crack = bp(rng.standard_normal(len(t)), 3000, 12000) * np.exp(-t * 90)
    return burst * 0.8 + crack


def bell(f, length=2.4):
    t = T(length)
    parts = [(1, 1, 3), (2.0, .45, 4.5), (3.01, .25, 6), (4.2, .12, 8)]
    s = sum(a * np.sin(2 * np.pi * f * r * t) * np.exp(-t * d) for r, a, d in parts)
    return s * np.minimum(1, t / 0.004) * 0.3


def sparkle(length=1.0):
    t = T(length); m = len(t); s = np.zeros(m)
    for _ in range(26):
        i = int(rng.random() * (m - 4000)); f = 3000 + rng.random() * 5000
        tt = np.arange(4000) / SR
        s[i:i + 4000] += np.sin(2 * np.pi * f * tt) * np.exp(-tt * 60) * (0.5 + rng.random() * 0.5)
    return s * np.sin(np.pi * t / length) * 0.12


# ---------------- timeline (matches index.html) ----------------
add(0.20, scribble(1.15, 7), pan=0.0, gain=0.30)          # sketch guide being drawn
add(1.00, whoosh(0.85), pan=-0.55, gain=0.55)              # left pencil flies in
add(1.10, whoosh(0.75), pan=0.55, gain=0.55)               # right pencil flies in
add(1.85, wood_tick(), gain=0.95)                          # tips meet
add(2.00, scribble(0.72, 11), pan=-0.1, gain=0.65)         # crossbar drawn
add(2.70, soft_thump(), gain=0.55)                         # A settles
notes = [392, 440, 494, 523, 587, 659, 698, 784]           # rising pops for A-R-T-I-V-I-T-Y
for i, f in enumerate(notes):
    add(2.92 + i * 0.09, pop(f * 1.5), pan=-0.5 + i / 7, gain=0.42)
add(3.72, swish(0.7), gain=0.5)                            # "Arts & Crafts"
add(4.28, popper(), gain=0.7)                              # confetti burst
for i, f in enumerate([523.25, 659.25, 783.99, 1046.5]):   # C-major chime
    add(4.32 + i * 0.07, bell(f), pan=(i - 1.5) * 0.25, gain=0.55)
add(4.35, sparkle(1.0), gain=1.0)                          # light sweep

# ruler: a soft tick each time the crossbar reveal passes a cm mark (same easing as index.html)
def ease_in_out(k):
    return 4 * k ** 3 if k < .5 else 1 - (-2 * k + 2) ** 3 / 2


def ruler_tick(f):
    t = T(0.08)
    return (bp(rng.standard_normal(len(t)), 3000, 10000) * 0.6 + np.sin(2 * np.pi * f * t)) * np.exp(-t * 90)


for j, x in enumerate(522 + 65 * np.arange(5)):
    k = (x - 430) / (866 - 430); lo, hi = 0.0, 1.0
    for _ in range(40):                                   # invert the easing
        mid = (lo + hi) / 2; lo, hi = (mid, hi) if ease_in_out(mid) < k else (lo, mid)
    add(2.0 + 0.7 * lo, ruler_tick(2200 + 180 * j), pan=-0.4 + 0.2 * j, gain=0.35)

# warm pad under the end card
t = np.arange(n) / SR
pad = sum(np.sin(2 * np.pi * f * t + i) for i, f in enumerate((130.8, 196.0, 261.6, 329.6))) * 0.035
pad *= np.clip((t - 2.7) / 1.0, 0, 1) * np.clip((DUR - t) / 1.3, 0, 1)
out += pad[:, None]

out = out / np.max(np.abs(out)) * 0.89                    # ≈ -1 dBFS peak
out[-int(0.05 * SR):] *= np.linspace(1, 0, int(0.05 * SR))[:, None]
with wave.open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'sfx.wav'), 'wb') as w:
    w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR)
    w.writeframes((out * 32767).astype('<i2').tobytes())
print('sfx.wav written')
