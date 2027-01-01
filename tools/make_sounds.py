"""Synthesises the original ambient loops in app/src/main/res/raw. Run: python tools/make_sounds.py"""
import os
import wave
import numpy as np

RATE = 22050
SECONDS = 20
FADE = RATE  # 1 s crossfade so the loop has no click
N = RATE * SECONDS + FADE
rng = np.random.default_rng(7)
t = np.arange(N) / RATE


def noise():
    return rng.standard_normal(N)


def band(x, low, high, slope=0.0):
    spec = np.fft.rfft(x)
    f = np.fft.rfftfreq(len(x), 1 / RATE)
    gain = 1 / (1 + (low / np.maximum(f, 1)) ** 4) / (1 + (f / high) ** 4)
    gain *= (np.maximum(f, 40) / 1000) ** slope
    return np.fft.irfft(spec * gain, len(x))


def unit(x):
    return x / np.sqrt(np.mean(x ** 2))


def swell(period, phase=0.0):
    return 0.5 - 0.5 * np.cos(2 * np.pi * t / period + phase)


def rain():
    x = unit(band(noise(), 400, 7000, -0.3))
    drops = np.zeros(N)
    for i in rng.integers(0, N - 400, 900):
        size = rng.uniform(2, 7)
        drops[i:i + 400] += size * rng.standard_normal(400) * np.exp(-np.arange(400) / 45)
    return x + 0.5 * band(drops, 1000, 8000)


def ocean():
    low = unit(band(noise(), 60, 600, -0.5))
    foam = unit(band(noise(), 800, 5000, -0.3))
    return low * (0.25 + swell(10)) + 0.5 * foam * swell(10, -0.8) ** 3


def forest():
    x = 0.4 * unit(band(noise(), 200, 2500, -0.5)) * (0.7 + 0.3 * swell(SECONDS / 3))
    for start in rng.uniform(0, SECONDS - 1, 22):
        f0 = rng.uniform(2200, 4500)
        loud = rng.uniform(0.25, 0.9)
        for k in range(rng.integers(2, 6)):
            i = int((start + k * 0.13) * RATE)
            n = int(0.09 * RATE)
            if i + n >= N:
                break
            u = np.arange(n) / RATE
            x[i:i + n] += loud * np.sin(2 * np.pi * (f0 * u + 6000 * u * u)) * np.hanning(n)
    return x


def wind():
    a = unit(band(noise(), 100, 450))
    b = unit(band(noise(), 350, 900))
    return a * (0.4 + swell(SECONDS / 3)) + 0.6 * b * swell(SECONDS / 2, 1.0) ** 2


def white():
    return band(noise(), 30, 9000)


def save(name, x):
    ramp = np.linspace(0, 1, FADE)
    body = x[:RATE * SECONDS].copy()
    tail = x[RATE * SECONDS:]
    body[:FADE] = body[:FADE] * np.sqrt(ramp) + tail * np.sqrt(1 - ramp)
    body = body / np.max(np.abs(body)) * 0.7
    out = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw", name + ".wav")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with wave.open(out, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes((body * 32767).astype("<i2").tobytes())


for fn in (rain, ocean, forest, wind, white):
    save(fn.__name__, fn())
