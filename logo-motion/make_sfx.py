"""Synthesises sfx.wav synced to the animation timeline (48 kHz stereo, 5.5 s)."""
import numpy as np, wave, os

SR, DUR = 48000, 5.5
n = int(SR * DUR)
out = np.zeros((n, 2))
rng = np.random.default_rng(3)
t_all = np.arange(n) / SR


def add(start, sig, pan=0.0, gain=1.0):
    i = int(start * SR); sig = sig[: n - i] * gain
    out[i:i + len(sig), 0] += sig * (1 - pan) ** 0.5
    out[i:i + len(sig), 1] += sig * (1 + pan) ** 0.5


def lowpass(x, a):  # one-pole, a in (0,1); smaller = darker
    y = np.zeros_like(x); acc = 0.0
    for k in range(len(x)):
        acc += a * (x[k] - acc); y[k] = acc
    return y


def whoosh(length, rise=0.7):
    m = int(length * SR); t = np.arange(m) / m
    env = np.where(t < rise, (t / rise) ** 2, ((1 - t) / (1 - rise)) ** 1.5)
    noise = rng.standard_normal(m)
    return lowpass(noise, 0.05) * env * 3


def rise_tone(length, f0, f1):
    m = int(length * SR); t = np.arange(m) / SR
    f = np.linspace(f0, f1, m); ph = 2 * np.pi * np.cumsum(f) / SR
    env = np.minimum(1, t / 0.05) * np.exp(-(length - t) * 0) * (1 - t / length) ** 0.5
    return np.sin(ph) * env * 0.35


def boom(length=1.6):
    m = int(length * SR); t = np.arange(m) / SR
    f = 38 + 90 * np.exp(-t * 14); ph = 2 * np.pi * np.cumsum(f) / SR
    body = np.sin(ph) * np.exp(-t * 2.6)
    click = lowpass(rng.standard_normal(m), 0.25) * np.exp(-t * 35) * 0.9
    tail = lowpass(rng.standard_normal(m), 0.02) * np.exp(-t * 3) * 1.5
    return body * 1.1 + click + tail


def ping(f, length=0.9, decay=5.5):
    m = int(length * SR); t = np.arange(m) / SR
    return (np.sin(2 * np.pi * f * t) + 0.35 * np.sin(2 * np.pi * f * 2.01 * t)) * np.exp(-t * decay) * 0.35


def shimmer(length=1.0):
    m = int(length * SR); t = np.arange(m) / SR
    s = sum(np.sin(2 * np.pi * f * t + rng.random() * 6) for f in (2637, 3136, 3951, 5274))
    env = np.sin(np.pi * np.clip(t / length, 0, 1)) ** 2
    return s * env * 0.06


add(0.25, rise_tone(0.8, 120, 420), gain=0.6)          # middle bar rising
add(0.70, whoosh(0.95), pan=-0.6, gain=0.8)             # left block
add(0.80, whoosh(0.85), pan=0.6, gain=0.8)              # right block
add(1.58, boom(), gain=1.0)                              # impact
add(2.05, ping(880, 0.6, 9), pan=0.4, gain=0.8)          # mic lands
add(2.35, ping(1320, 0.5, 11), pan=0.4, gain=0.35)       # small bounce
add(2.95, shimmer(1.0), gain=1.0)                        # shine sweep

# soft pad under the hold
pad = sum(np.sin(2 * np.pi * f * t_all) for f in (110, 164.8, 220)) * 0.05
pad *= np.clip((t_all - 1.6) / 0.6, 0, 1) * np.clip((DUR - t_all) / 1.2, 0, 1)
out += pad[:, None]

out /= np.max(np.abs(out)) / 0.89   # ≈ -1 dBFS peak
pcm = (out * 32767).astype('<i2')
with wave.open(os.path.join(os.path.dirname(__file__), 'sfx.wav'), 'wb') as w:
    w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR); w.writeframes(pcm.tobytes())
print('sfx.wav written')
