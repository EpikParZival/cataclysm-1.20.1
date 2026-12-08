"""Synthesises the Illager RTS's own sounds (2026-12-08: "the sounds need a compete custom rework") into
src/main/resources/assets/cataclysm/sounds/illager/, the files sounds.json's illager.* events name.

Mono 44.1 kHz OGG Vorbis, so Minecraft places them in the world. Needs numpy and soundfile (pip install numpy
soundfile); no scipy: every filter is numpy's FFT, as scipy's compiled parts can be blocked on Windows.

    python tools/sounds/illager_sounds.py                 every sound, into the mod's folder
    python tools/sounds/illager_sounds.py <dir>           every sound, into <dir>
    python tools/sounds/illager_sounds.py <dir> war_drum  only those named (war_drum all three, war_drum2 one)

Each sound is seeded, so the script writes the same sounds every time (only the OGG stream serial differs).
"""
import os
import sys
from pathlib import Path

import numpy as np
import soundfile as sf

SR = 44100
DEFAULT_OUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/cataclysm/sounds/illager"
OUT = sys.argv[1] if len(sys.argv) > 1 else str(DEFAULT_OUT)
os.makedirs(OUT, exist_ok=True)


# ---------------------------------------------------------------------------
# Tools
# ---------------------------------------------------------------------------

def tt(d):
    return np.arange(int(d * SR)) / SR


def silence(d):
    return np.zeros(int(d * SR))


def rng(seed):
    return np.random.default_rng(seed)


def noise(d, seed=0):
    return rng(seed).standard_normal(int(d * SR))


def _bins(n):
    return np.fft.rfftfreq(n, 1 / SR)


def _resp(kind, fc, f, order):
    f = np.maximum(f, 1e-3)
    if kind == 'lowpass':
        return 1 / np.sqrt(1 + (f / fc) ** (2 * order))
    if kind == 'highpass':
        return 1 / np.sqrt(1 + (fc / f) ** (2 * order))
    lo, hi = fc
    return _resp('highpass', lo, f, order) * _resp('lowpass', hi, f, order)


def filt(x, kind, fc, order=2):
    """Zero-phase Butterworth-shaped filter, by FFT."""
    n = 1 << int(np.ceil(np.log2(len(x) + SR // 2)))
    X = np.fft.rfft(x, n)
    y = np.fft.irfft(X * _resp(kind, fc, _bins(n), order), n)
    return y[:len(x)]


def lp(x, fc, order=2):
    return filt(x, 'lowpass', fc, order)


def hp(x, fc, order=2):
    return filt(x, 'highpass', fc, order)


def bp(x, lo, hi, order=2):
    return filt(x, 'bandpass', (lo, hi), order)


def brown(d, seed=0):
    x = np.cumsum(noise(d, seed))
    x = hp(x, 20, 1)
    x = x - np.mean(x)
    return x / (np.max(np.abs(x)) + 1e-9)


def _stft_filter(x, response):
    """Time-varying filter: `response(f, centre_time)` per frame, overlap-added."""
    size, hop = 1024, 256
    win = np.hanning(size)
    pad = np.concatenate([np.zeros(size), x, np.zeros(size)])
    out = np.zeros_like(pad)
    norm = np.zeros_like(pad)
    f = _bins(size)
    for i in range(0, len(pad) - size, hop):
        frame = pad[i:i + size] * win
        centre = min(max(i - size + size // 2, 0), len(x) - 1)
        y = np.fft.irfft(np.fft.rfft(frame) * response(f, centre), size)
        out[i:i + size] += y * win
        norm[i:i + size] += win ** 2
    out = out / np.maximum(norm, 1e-6)
    return out[size:size + len(x)]


def sweep_bp(x, centres, q=1.2):
    """A band-pass whose centre follows `centres` (one per sample)."""
    def resp(f, i):
        c = float(np.clip(centres[min(i, len(centres) - 1)], 40, SR / 2 - 2000))
        return _resp('bandpass', (c / (1 + 0.5 / q), c * (1 + 0.5 / q)), f, 1)
    return _stft_filter(x, resp)


def sweep_lp(x, cut):
    def resp(f, i):
        c = float(np.clip(cut[min(i, len(cut) - 1)], 60, SR / 2 - 1000))
        return _resp('lowpass', c, f, 2)
    return _stft_filter(x, resp)


def fftconvolve(a, b):
    n = len(a) + len(b) - 1
    m = 1 << int(np.ceil(np.log2(n)))
    return np.fft.irfft(np.fft.rfft(a, m) * np.fft.rfft(b, m), m)[:n]


def phase(freq):
    return 2 * np.pi * np.cumsum(freq) / SR


def sine(freq, d=None):
    if np.isscalar(freq):
        freq = np.full(int(d * SR), float(freq))
    return np.sin(phase(freq))


def saw(freq, d=None, bright=1.0):
    """Band-limited saw by harmonics, up to ~8 kHz scaled by `bright`."""
    if np.isscalar(freq):
        freq = np.full(int(d * SR), float(freq))
    ph = phase(freq)
    top = max(2, int(8000 * bright / max(30.0, float(np.min(freq)))))
    out = np.zeros_like(ph)
    for k in range(1, min(top, 60) + 1):
        out += np.sin(k * ph) / k
    return out * 0.6


def decay(d, tau, attack=0.002):
    t = tt(d)
    e = np.exp(-t / tau)
    if attack > 0:
        e *= np.clip(t / attack, 0, 1)
    return e


def adsr(d, a, dcy, s, r):
    t = tt(d)
    e = np.ones_like(t) * s
    e[t < a] = t[t < a] / a
    m = (t >= a) & (t < a + dcy)
    e[m] = 1 - (1 - s) * (t[m] - a) / dcy
    rel = t > d - r
    e[rel] *= np.clip((d - t[rel]) / r, 0, 1)
    return e


def at(total, x, start):
    """`x` placed into a buffer `total` seconds long at `start` seconds."""
    out = silence(total)
    i = int(start * SR)
    n = min(len(x), len(out) - i)
    if n > 0:
        out[i:i + n] += x[:n]
    return out


def mix(*parts):
    n = max(len(p) for p in parts)
    out = np.zeros(n)
    for p in parts:
        out[:len(p)] += p
    return out


def reverb(x, size=1.4, wet=0.3, tone=4500, seed=7, predelay=0.012):
    """Convolution with decaying, darkening noise: a room of `size` seconds."""
    n = int(size * SR)
    t = np.arange(n) / SR
    ir = rng(seed).standard_normal(n) * np.exp(-t * 6.9 / size)
    # Darker as it goes: blend a dull copy in over time.
    dull = lp(ir, tone * 0.35)
    blend = np.clip(t / size, 0, 1)
    ir = lp(ir, tone) * (1 - blend) + dull * blend
    ir = np.concatenate([np.zeros(int(predelay * SR)), ir])
    ir /= np.sqrt(np.sum(ir ** 2)) + 1e-9
    w = fftconvolve(x, ir)[:len(x) + len(ir)]
    dry = np.concatenate([x, np.zeros(len(w) - len(x))])
    return dry * (1 - wet * 0.5) + w * wet


def fade(x, fin=0.002, fout=0.05):
    x = x.copy()
    a, b = int(fin * SR), int(fout * SR)
    if a > 0:
        x[:a] *= np.linspace(0, 1, a)
    if b > 0:
        x[-b:] *= np.linspace(1, 0, b) ** 2
    return x


def trim(x, floor=0.002):
    """Cut the tail once it stays under `floor` of the peak (-54 dB)."""
    idx = np.where(np.abs(x) > floor * (np.max(np.abs(x)) + 1e-12))[0]
    if len(idx) == 0:
        return x
    return x[:min(len(x), idx[-1] + int(0.02 * SR))]


def soft(x, drive=1.0):
    return np.tanh(x * drive) / np.tanh(drive)


def write(name, x, peak=0.89):
    x = trim(x - np.mean(x))
    x = fade(x, 0.002, min(0.25, len(x) / SR * 0.2))
    x = x / (np.max(np.abs(x)) + 1e-9) * peak
    path = os.path.join(OUT, name + ".ogg")
    sf.write(path, x.astype(np.float32), SR, format='OGG', subtype='VORBIS')
    print(f"{name}: {len(x) / SR:.2f}s")


def partials(d, base, ratios, taus, amps=None, seed=0, jitter=0.0):
    r = rng(seed)
    out = np.zeros(int(d * SR))
    for i, (k, tau) in enumerate(zip(ratios, taus)):
        f = base * k * (1 + jitter * r.uniform(-1, 1))
        a = 1.0 if amps is None else amps[i]
        out += a * sine(f, d) * decay(d, tau, 0.001)
    return out


# ---------------------------------------------------------------------------
# The raid: drums, horns, orders
# ---------------------------------------------------------------------------

def war_drum(seed, f0=60.0):
    d = 1.8
    t = tt(d)
    r = rng(seed)
    f0 *= 1 + r.uniform(-0.04, 0.04)
    body = sine(f0 * (1 + 1.1 * np.exp(-t / 0.025)), None) * decay(d, 0.42)
    mode = sine(f0 * 1.59 * (1 + 0.6 * np.exp(-t / 0.02)), None) * decay(d, 0.16) * 0.45
    mode2 = sine(f0 * 2.14, d) * decay(d, 0.09) * 0.25
    slap = lp(noise(d, seed), 1100) * decay(d, 0.028) * 0.9
    skin = bp(noise(d, seed + 1), 180, 600) * decay(d, 0.12) * 0.5
    x = soft(body + mode + mode2 + slap + skin, 1.6)
    return reverb(x, 1.3, 0.28, 3500, seed)


def snare(seed):
    d = 0.9
    tone = sine(188, d) * decay(d, 0.05) * 0.5 + sine(333, d) * decay(d, 0.035) * 0.3
    crack = bp(noise(d, seed), 1500, 8000) * decay(d, 0.11) * 0.9
    rattle = hp(noise(d, seed + 3), 3200) * decay(d, 0.22, 0.01) * 0.35
    return reverb(tone + crack + rattle, 0.9, 0.22, 6000, seed)


def horn_note(f, d, seed=0, bend=0.06, fall=0.0, bright=1.0):
    t = tt(d)
    vib = 1 + (0.005 * np.clip(t / 0.6, 0, 1)) * np.sin(2 * np.pi * 5.3 * t)
    drop = 1 - fall * np.clip((t - (d - 0.45)) / 0.45, 0, 1)
    freq = f * (1 - bend * np.exp(-t / 0.07)) * vib * drop
    env = adsr(d, 0.11, 0.25, 0.82, 0.32)
    raw = saw(freq, None, bright)
    # Brassy: it opens as it swells.
    cut = 450 + 2400 * env * bright
    tone = sweep_lp(raw, cut)
    formant = bp(raw, 480, 1100) * 0.35
    breath = bp(noise(d, seed), 700, 2200) * 0.05
    return (tone + formant + breath) * env


def horn_call():
    d = 2.6
    a = at(d, horn_note(98.0, 0.55, 1, 0.07), 0.0)
    b = at(d, horn_note(146.83, 1.7, 2, 0.05, fall=0.012), 0.42)
    sub = at(d, horn_note(49.0, 0.55, 3, 0.05, bright=0.5) * 0.45, 0.0) + at(d, horn_note(73.4, 1.7, 4, 0.04, bright=0.5) * 0.45, 0.42)
    return reverb(soft(a + b + sub, 1.3), 2.4, 0.38, 3800, 11)


def horn_low():
    d = 2.2
    x = horn_note(73.42, 1.9, 5, 0.05, fall=0.09) + horn_note(36.71, 1.9, 6, 0.03, fall=0.09, bright=0.4) * 0.5
    return reverb(soft(at(d, x, 0), 1.2), 2.2, 0.36, 3200, 12)


def victory():
    d = 4.2
    notes = [(146.83, 0.0, 0.32), (174.61, 0.28, 0.32), (220.0, 0.56, 0.32), (293.66, 0.84, 2.4)]
    x = silence(d)
    for i, (f, s, l) in enumerate(notes):
        x += at(d, horn_note(f, l, 20 + i, 0.05, bright=1.1), s)
        x += at(d, horn_note(f / 2, l, 30 + i, 0.04, bright=0.5) * 0.4, s)
        x += at(d, war_drum(40 + i, 66) * 0.55, s)
    x += at(d, horn_note(220.0, 2.3, 50, 0.03) * 0.6, 0.86)
    roll = silence(d)
    for k in range(14):
        roll += at(d, snare(60 + k) * (0.18 + 0.03 * k), 1.1 + k * 0.055)
    crash = hp(noise(2.8, 70), 2500) * decay(2.8, 0.9, 0.02) * 0.25
    x += roll + at(d, crash, 1.9) + at(d, war_drum(80, 52), 1.9)
    return reverb(soft(x, 1.2), 2.6, 0.32, 4200, 13)


def order():
    d = 0.55
    t = tt(d)
    jitter = np.abs(np.sin(2 * np.pi * 37 * t + 3 * np.sin(2 * np.pi * 11 * t)))
    scratch = bp(noise(d, 90), 2800, 7000) * jitter * adsr(d, 0.01, 0.05, 0.6, 0.12) * 0.35
    scratch[int(0.2 * SR):] *= 0
    knock = at(d, sine(410, 0.2) * decay(0.2, 0.028) + sine(770, 0.2) * decay(0.2, 0.012) * 0.6
               + bp(noise(0.2, 91), 600, 3000) * decay(0.2, 0.006) * 0.7, 0.21)
    return reverb(scratch + knock, 0.6, 0.18, 5000, 14)


def build_done():
    d = 2.6
    clank = partials(0.9, 520, [1, 2.76, 5.4, 8.93, 13.3], [0.35, 0.22, 0.12, 0.07, 0.04], [1, 0.7, 0.5, 0.35, 0.2], 15)
    clank += hp(noise(0.9, 16), 2000) * decay(0.9, 0.006) * 0.8
    bell = partials(2.4, 196, [0.5, 1, 1.19, 1.56, 2.0, 2.51, 3.0], [1.6, 1.3, 0.9, 0.7, 0.55, 0.4, 0.3], [0.5, 1, 0.5, 0.35, 0.4, 0.2, 0.15], 17)
    x = at(d, clank * 0.8, 0) + at(d, bell * 0.7, 0.14) + at(d, clank * 0.45, 0.22)
    return reverb(x, 1.6, 0.3, 5000, 15)


def chain_rattle(d, seed, count=18):
    r = rng(seed)
    x = silence(d)
    for i in range(count):
        s = r.uniform(0, d * 0.55) ** 1.3 / (d * 0.55) ** 0.3
        f = r.uniform(2400, 6200)
        link = partials(0.06, f, [1, 1.47, 2.09], [0.012, 0.008, 0.005], [1, 0.6, 0.3], seed + i)
        link += hp(noise(0.06, seed + 100 + i), 3000) * decay(0.06, 0.003)
        x += at(d, link * r.uniform(0.3, 1.0), s)
    return x


def guard_summon():
    d = 1.8
    x = chain_rattle(d, 200) * 0.5 + at(d, war_drum(210, 54) * 0.9, 0.0) + at(d, horn_note(73.4, 0.6, 211, 0.06) * 0.5, 0.18)
    return reverb(x, 1.4, 0.26, 4500, 16)


def pluck(f, d, seed, damp=0.996):
    """Karplus-Strong."""
    n = int(SR / f)
    buf = rng(seed).uniform(-1, 1, n)
    out = np.zeros(int(d * SR))
    for i in range(len(out)):
        out[i] = buf[i % n]
        buf[i % n] = damp * 0.5 * (buf[i % n] + buf[(i + 1) % n])
    return out


def bowstring(seed):
    d = 0.7
    t = tt(d)
    string = lp(pluck(118 + seed * 7, d, seed, 0.993), 2500) * decay(d, 0.22, 0.001)
    whoosh = sweep_bp(noise(d, seed + 5), 2400 * np.exp(-t / 0.12) + 500, 1.0) * decay(d, 0.09, 0.004) * 0.7
    thump = sine(95, d) * decay(d, 0.04) * 0.4
    return reverb(string + whoosh + thump, 0.7, 0.18, 5000, seed)


def fire_whoosh(seed):
    d = 1.1
    t = tt(d)
    r = rng(seed)
    centre = 380 + 1500 * np.clip(t / 0.25, 0, 1) * np.exp(-np.clip(t - 0.25, 0, None) / 0.5)
    body = sweep_bp(noise(d, seed), centre, 0.8) * adsr(d, 0.07, 0.25, 0.45, 0.55)
    roar = lp(noise(d, seed + 1), 220) * adsr(d, 0.05, 0.2, 0.4, 0.6) * 0.6
    crackle = np.zeros(int(d * SR))
    for _ in range(40):
        i = int(r.uniform(0.03, d * 0.85) * SR)
        crackle[i:i + 40] += r.uniform(-1, 1) * np.exp(-np.arange(min(40, len(crackle) - i)) / 6)
    crackle = hp(crackle, 1500) * 0.32
    return reverb(soft(body + roar + crackle, 1.4), 0.8, 0.2, 5000, seed)


def bellow():
    d = 2.4
    t = tt(d)
    f = 62 - 18 * np.clip(t / d, 0, 1)
    rough = 1 + 0.6 * np.sin(2 * np.pi * 27 * t)
    growl = lp(saw(f, None, 0.8) * rough, 950) * adsr(d, 0.16, 0.4, 0.7, 0.8)
    throat = bp(noise(d, 300), 120, 600) * adsr(d, 0.1, 0.3, 0.6, 0.8) * 0.5
    sub = sine(f * 0.5, None) * adsr(d, 0.2, 0.4, 0.6, 0.8) * 0.3
    return reverb(soft(growl + throat + sub, 2.0), 2.6, 0.4, 2500, 17)


# ---------------------------------------------------------------------------
# The Duskbinder: the glass ward, dusk magic, the fangs
# ---------------------------------------------------------------------------

def glass_tone(d, f, seed=0):
    return partials(d, f, [1, 2.0, 3.01, 4.17, 5.43], [d * 0.7, d * 0.38, d * 0.22, d * 0.13, d * 0.08], [1, 0.45, 0.3, 0.18, 0.1], seed, 0.002)


def ward_raise():
    d = 2.4
    t = tt(d)
    swell = np.clip(t / 1.25, 0, 1) ** 2
    drone = sine(49, d) * swell * 0.6 + sine(98.5, d) * swell * 0.25
    shimmer = silence(d)
    for i, f in enumerate([1318.5, 1975.5, 2637.0, 3520.0]):
        trem = 0.6 + 0.4 * np.sin(2 * np.pi * (3.1 + i * 0.7) * t + i)
        shimmer += sine(f * (1 + 0.003 * np.sin(2 * np.pi * 0.8 * t)), None) * trem * swell * (0.22 / (i + 1))
    rush = hp(noise(d, 400), 1800) * np.where(t < 1.25, swell, np.exp(-(t - 1.25) / 0.08)) * 0.35
    ping = at(d, glass_tone(1.1, 1760, 401) * 0.8, 1.25)
    return reverb(drone + shimmer + rush + ping, 2.2, 0.4, 6000, 18)


def ward_crack(seed):
    d = 0.8
    r = rng(seed)
    click = hp(noise(0.01, seed), 2500) * decay(0.01, 0.002)
    shards = silence(d)
    for i in range(7):
        f = r.uniform(2200, 7200)
        shards += partials(d, f, [1, 1.53], [r.uniform(0.03, 0.12), 0.02], [1, 0.4], seed + i) * r.uniform(0.3, 1)
    thud = sine(92, d) * decay(d, 0.05) * 0.6 + lp(noise(d, seed + 9), 700) * decay(d, 0.02) * 0.5
    return reverb(at(d, click, 0) + shards * 0.5 + thud, 0.9, 0.25, 7000, seed)


def ward_shatter():
    d = 3.6
    t = tt(d)
    r = rng(500)
    x = silence(d)
    for k in range(9):
        x += at(d, ward_crack(510 + k) * r.uniform(0.4, 0.9), r.uniform(0, 0.25))
    boom = sine(42 * (1 + 1.2 * np.exp(-t / 0.05)), None) * decay(d, 0.6) * 1.2
    burst = lp(noise(d, 520), 2500) * decay(d, 0.35, 0.003) * 0.7
    tinkle = silence(d)
    for i in range(46):
        s = 0.12 + r.exponential(0.5)
        if s > d - 0.3:
            continue
        tinkle += at(d, glass_tone(0.5, r.uniform(1800, 5200), 530 + i) * r.uniform(0.05, 0.22) * np.exp(-s / 1.2), s)
    return reverb(soft(x + boom + burst + tinkle, 1.5), 2.8, 0.42, 6000, 19)


def ward_note():
    d = 2.6
    x = glass_tone(2.4, 880, 600) + sine(440, 2.4) * decay(2.4, 0.9, 0.02) * 0.25
    return reverb(at(d, x, 0), 2.4, 0.42, 6500, 20)


def dusk_cast():
    d = 1.25
    t = tt(d)
    up = np.clip(t / 0.7, 0, 1) ** 2.5
    up[t > 0.7] = np.exp(-(t[t > 0.7] - 0.7) / 0.05)
    rush = sweep_bp(noise(d, 700), 300 + 1100 * np.clip(t / 0.7, 0, 1), 1.0) * up
    breath = (bp(noise(d, 701), 220, 300) + bp(noise(d, 702), 650, 760) * 0.6) * up * 1.2
    thump = at(d, sine(55, 0.5) * decay(0.5, 0.15) * 1.1 + lp(noise(0.5, 703), 400) * decay(0.5, 0.04) * 0.6, 0.7)
    tail = at(d, glass_tone(0.5, 659, 704) * 0.15, 0.7)
    return reverb(rush + breath + thump + tail, 1.6, 0.38, 3500, 21)


def fang_snap():
    d = 0.75
    one = lambda s: (lp(noise(0.1, s), 2600) * decay(0.1, 0.012) + sine(610, 0.1) * decay(0.1, 0.018) * 0.5
                     + hp(noise(0.1, s + 1), 4000) * decay(0.1, 0.004) * 0.8)
    x = at(d, one(800) * 0.7, 0) + at(d, one(802), 0.045)
    x += sine(68, d) * decay(d, 0.08) * 0.8
    return reverb(x, 0.8, 0.22, 4000, 22)


# ---------------------------------------------------------------------------
# The Illusioner: his beam, his bow, his stars (Sorcery's, in his blue)
# ---------------------------------------------------------------------------

def captain_ready():
    d = 1.15
    t = tt(d)
    glide = 220 * 3 ** np.clip(t / 0.95, 0, 1)
    mod = sine(glide * 1.5, None) * glide * 0.8 * np.clip(t / 0.95, 0, 1)
    carrier = np.sin(phase(glide + mod))
    env = np.clip(t / 0.9, 0, 1) ** 1.6
    env[t > 0.95] = np.exp(-(t[t > 0.95] - 0.95) / 0.04)
    shimmer = sine(glide * 4.01, None) * 0.18 + sine(glide * 6.02, None) * 0.08
    rush = hp(noise(d, 900), 2200) * env * 0.25
    return reverb((carrier * 0.6 + shimmer) * env + rush, 1.4, 0.35, 7000, 23)


def captain_answer():
    d = 2.4
    t = tt(d)
    chord = silence(d)
    for f in [110.0, 164.81, 220.0, 329.63, 440.0]:
        chord += saw(f * (1 + 0.004 * np.sin(2 * np.pi * 4.7 * t)), None, 0.9)
    env = decay(d, 0.7, 0.006)
    chord = sweep_lp(chord, 600 + 5200 * np.exp(-t / 0.18)) * env * 0.5
    sub = sine(55 * (1 + 0.8 * np.exp(-t / 0.04)), None) * decay(d, 0.5) * 1.0
    ping = glass_tone(1.6, 1318.5, 901) * 0.35
    hit = lp(noise(d, 902), 4000) * decay(d, 0.05, 0.002) * 0.7
    return reverb(soft(chord + sub + at(d, ping, 0) + hit, 1.4), 2.4, 0.42, 6500, 24)


def starbow_draw():
    d = 1.5
    t = tt(d)
    rate = 26 + 44 * np.clip(t / 1.2, 0, 1)
    pulses = (np.sin(phase(rate)) > 0.93).astype(float)
    creak = bp(pulses + noise(d, 950) * 0.02, 300, 1800) * adsr(d, 0.05, 0.3, 0.8, 0.2) * 2.0
    rise = sine(600 * 2 ** np.clip(t / 1.3, 0, 1), None) * np.clip(t / 1.3, 0, 1) ** 2 * 0.25
    rise += sine(1200 * 2 ** np.clip(t / 1.3, 0, 1), None) * np.clip(t / 1.3, 0, 1) ** 2 * 0.1
    return reverb(creak + rise, 1.2, 0.3, 6000, 25)


def star_arrow(seed):
    d = 0.9
    t = tt(d)
    zip_ = sine(800 + 2600 * np.exp(-t / 0.08), None) * decay(d, 0.16, 0.002) * 0.6
    whoosh = sweep_bp(noise(d, seed), 3000 * np.exp(-t / 0.1) + 500, 1.0) * decay(d, 0.12, 0.003) * 0.6
    chime = at(d, glass_tone(0.7, 1760 * (1 + 0.06 * seed), seed + 1) * 0.3, 0.05)
    return reverb(zip_ + whoosh + chime, 1.0, 0.28, 7000, seed)


def star_burst():
    d = 2.6
    t = tt(d)
    boom = sine(40 * (1 + 1.4 * np.exp(-t / 0.04)), None) * decay(d, 0.55) * 1.2
    burst = lp(noise(d, 1000), 3200) * decay(d, 0.3, 0.002) * 0.8
    shards = ward_crack(1001) * 0.6
    shimmer = silence(d)
    for i, f in enumerate([1318.5, 1760.0, 2217.5, 2637.0]):
        shimmer += at(d, glass_tone(1.8, f, 1010 + i) * (0.18 / (i + 1)), 0.03 * i)
    return reverb(soft(boom + burst + at(d, shards, 0) + shimmer, 1.6), 2.4, 0.4, 6000, 26)


# ---------------------------------------------------------------------------
# Starfall's fissures
# ---------------------------------------------------------------------------

def fissure_crack():
    d = 2.2
    t = tt(d)
    r = rng(1100)
    rumble = lp(brown(d, 1101), 180) * adsr(d, 0.08, 0.5, 0.6, 1.0) * 1.2
    groan = sine(38 * (1 + 0.04 * np.sin(2 * np.pi * 3.3 * t)), None) * adsr(d, 0.3, 0.6, 0.5, 0.9) * 0.6
    rocks = np.zeros(int(d * SR))
    for _ in range(90):
        i = int(r.uniform(0, d * 0.7) ** 1.2 * SR)
        n = min(300, len(rocks) - i)
        rocks[i:i + n] += r.uniform(-1, 1) * np.exp(-np.arange(n) / r.uniform(20, 80))
    rocks = lp(rocks, 1600) * 0.5
    split = at(d, ward_crack(1102) * 0.25, 0.0)
    return reverb(soft(rumble + groan + rocks + split, 1.6), 2.0, 0.35, 2500, 27)


def fissure_erupt():
    d = 2.8
    t = tt(d)
    r = rng(1200)
    boom = sine(36 * (1 + 1.6 * np.exp(-t / 0.05)), None) * decay(d, 0.7) * 0.9
    blast = lp(noise(d, 1201), 1800) * decay(d, 0.45, 0.004)
    debris = np.zeros(int(d * SR))
    for _ in range(140):
        i = int((0.1 + r.exponential(0.5)) * SR)
        if i >= len(debris) - 400:
            continue
        n = 400
        debris[i:i + n] += r.uniform(-1, 1) * np.exp(-np.arange(n) / r.uniform(15, 90))
    debris = bp(debris, 300, 3500) * 0.45
    hiss = hp(noise(d, 1202), 2500) * decay(d, 0.6, 0.02) * 0.2
    return reverb(soft(boom + blast + debris + hiss, 1.8), 2.4, 0.38, 3000, 28)


SOUNDS = {
    "war_drum1": lambda: war_drum(1, 60),
    "war_drum2": lambda: war_drum(2, 57),
    "war_drum3": lambda: war_drum(3, 63),
    "snare1": lambda: snare(4),
    "snare2": lambda: snare(5),
    "horn_call": horn_call,
    "horn_low": horn_low,
    "victory": victory,
    "order": order,
    "build_done": build_done,
    "guard_summon": guard_summon,
    "bowstring1": lambda: bowstring(1),
    "bowstring2": lambda: bowstring(2),
    "fire_whoosh1": lambda: fire_whoosh(6),
    "fire_whoosh2": lambda: fire_whoosh(7),
    "bellow": bellow,
    "ward_raise": ward_raise,
    "ward_crack1": lambda: ward_crack(31),
    "ward_crack2": lambda: ward_crack(32),
    "ward_crack3": lambda: ward_crack(33),
    "ward_shatter": ward_shatter,
    "ward_note": ward_note,
    "dusk_cast": dusk_cast,
    "fang_snap": fang_snap,
    "captain_ready": captain_ready,
    "captain_answer": captain_answer,
    "starbow_draw": starbow_draw,
    "star_arrow1": lambda: star_arrow(41),
    "star_arrow2": lambda: star_arrow(42),
    "star_burst": star_burst,
    "fissure_crack": fissure_crack,
    "fissure_erupt": fissure_erupt,
}

if __name__ == "__main__":
    only = set(sys.argv[2:])
    for name, make in SOUNDS.items():
        # war_drum names all three drums; war_drum2 only the second.
        if only and name not in only and name.rstrip("0123456789") not in only:
            continue
        write(name, make())
