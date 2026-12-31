#!/usr/bin/env python3
"""Voxa sound assets generator — CI-friendly, pure stdlib (no pip installs).

Synthesizes the 6 original Voxa sounds into src/main/assets/sound/ :
  tap.wav, listen.wav, success.wav, error.wav,
  ambient_pani_loop.wav (8s seamless loop), intro_music.wav (5s)

All output: 44,100 Hz, stereo, 16-bit PCM WAV, peak-normalized
(0.88; ambient 0.55). No samples / external audio — sine harmonics +
envelopes + filtered noise only, deterministic (fixed seed), so CI
regenerates byte-identical files and binaries never need to be pushed.

Usage:
  python3 sound-assets-generator.py [output_dir]
Default output_dir: <script_dir>/src/main/assets/sound
"""
import hashlib
import math
import os
import random
import struct
import sys
import wave

SR = 44100
ROOT = os.path.dirname(os.path.abspath(__file__))
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(
    ROOT, "src", "main", "assets", "sound")


def buf(seconds):
    return [[0.0, 0.0] for _ in range(int(round(seconds * SR)))]


def pan_gains(pan):
    """Equal-power pan, pan in [-1, 1]."""
    a = (pan + 1.0) * math.pi / 4.0
    return math.cos(a), math.sin(a)


def tone(b, start, dur, freq, amp=0.5, pan=0.0, harmonics=(1.0,),
         attack=0.005, decay=None, freq_end=None, detune_cents=0.0):
    """Add a harmonic tone. freq_end -> exponential pitch glide.
    detune_cents -> R channel detuned vs L (genuine stereo width)."""
    n0 = int(start * SR)
    n = int(dur * SR)
    gl, gr = pan_gains(pan)
    decay = dur if decay is None else decay
    det = 2.0 ** (detune_cents / 1200.0)
    phase_l = phase_r = 0.0
    for i in range(n):
        idx = n0 + i
        if idx >= len(b):
            break
        t = i / SR
        f = freq if freq_end is None else freq * (freq_end / freq) ** (t / dur)
        phase_l += 2.0 * math.pi * f / SR
        phase_r += 2.0 * math.pi * f * det / SR
        env = min(1.0, t / attack) * math.exp(-3.0 * t / decay)
        sl = sr_ = 0.0
        for h, ha in enumerate(harmonics, 1):
            sl += ha * math.sin(h * phase_l)
            sr_ += ha * math.sin(h * phase_r)
        b[idx][0] += amp * env * gl * sl
        b[idx][1] += amp * env * gr * sr_


def noise_burst(b, start, dur, amp, rng, pan=0.0):
    n0 = int(start * SR)
    gl, gr = pan_gains(pan)
    lp_l = lp_r = 0.0
    for i in range(int(dur * SR)):
        idx = n0 + i
        if idx >= len(b):
            break
        t = i / SR
        env = math.exp(-t / (dur / 3.0))
        lp_l += 0.35 * (rng.uniform(-1, 1) - lp_l)
        lp_r += 0.35 * (rng.uniform(-1, 1) - lp_r)
        b[idx][0] += amp * env * gl * lp_l
        b[idx][1] += amp * env * gr * lp_r


def ping_pong_delay(b, delay_s=0.14, feedback=0.35):
    """Stereo ping-pong echo: L feeds R, R feeds L, decaying by feedback."""
    d = int(delay_s * SR)
    coeff = feedback
    out = [row[:] for row in b]
    for i in range(d, len(b)):
        out[i][0] += coeff * out[i - d][1]
        out[i][1] += coeff * out[i - d][0]
    return out


def normalize(b, peak):
    m = max(max(abs(l), abs(r)) for l, r in b) or 1.0
    g = peak / m
    return [[l * g, r * g] for l, r in b]


def write_wav(path, b, peak):
    b = normalize(b, peak)
    frames = b"".join(
        struct.pack("<hh",
                    max(-32767, min(32767, int(round(l * 32767)))),
                    max(-32767, min(32767, int(round(r * 32767)))))
        for l, r in b)
    with wave.open(path, "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(frames)


# ---------------------------------------------------------------- sounds
def make_tap(rng):
    b = buf(0.200)
    tone(b, 0, 0.20, 1250, amp=0.9, freq_end=620,
         harmonics=(1.0, 0.45, 0.18), attack=0.001, decay=0.055,
         detune_cents=6)
    noise_burst(b, 0, 0.012, 0.8, rng)          # 12ms click transient
    return b, 0.88


def make_listen(rng):
    b = buf(0.750)
    tone(b, 0.00, 0.55, 440, amp=0.10, freq_end=880,          # airy sweep
         harmonics=(1.0, 0.3), attack=0.08, decay=0.6, detune_cents=9)
    tone(b, 0.05, 0.45, 659.25, amp=0.55, pan=-0.35,          # E5
         harmonics=(1.0, 0.35, 0.12), decay=0.30, detune_cents=5)
    tone(b, 0.30, 0.45, 987.77, amp=0.55, pan=0.35,           # B5
         harmonics=(1.0, 0.35, 0.12), decay=0.32, detune_cents=5)
    return ping_pong_delay(b), 0.88


def make_success(rng):
    b = buf(1.100)
    notes = [523.25, 659.25, 783.99, 1046.50]                 # C5 E5 G5 C6
    for i, f in enumerate(notes):
        tone(b, i * 0.13, 0.70, f, amp=0.55, pan=-0.6 + 0.4 * i,
             harmonics=(1.0, 0.4, 0.15), decay=0.38, detune_cents=5)
    return ping_pong_delay(b), 0.88


def make_error(rng):
    b = buf(0.800)
    for i, f in enumerate([233.08, 174.61, 155.56]):          # Bb3 F3 Eb3
        tone(b, i * 0.20, 0.42, f, amp=0.6, pan=0.0,
             harmonics=(1.0, 0.7, 0.5, 0.33, 0.22),          # harmonic buzz
             attack=0.008, decay=0.30, detune_cents=4)
    return b, 0.88


def make_ambient(rng):
    dur = 8.0
    n = int(dur * SR)
    # Decorrelated white noise, circularly low-passed -> seamless loop.
    chans = []
    for _ in range(2):
        x = [rng.uniform(-1, 1) for _ in range(n)]
        for _pass in range(3):                                # wrap-around
            y = [0.0] * n
            acc = x[-1]
            for i in range(n - 8192, n):                      # warm-up: reach
                acc += 0.045 * (x[i] - acc)                   # circular steady
            for i in range(n):                                # state -> no seam
                acc += 0.045 * (x[i] - acc)
                y[i] = acc
            x = y
        chans.append(x)
    b = [[0.0, 0.0] for _ in range(n)]
    for i in range(n):
        t = i / SR
        # Integer-cycle swells (2 + 3 cycles / 8s) keep the seam closed.
        swell = 0.75 + 0.18 * math.sin(2 * math.pi * 2 * t / dur) \
                      + 0.10 * math.sin(2 * math.pi * 3 * t / dur + 1.3)
        b[i][0] = chans[0][i] * swell * 6.0
        b[i][1] = chans[1][i] * swell * 6.0
    # 90 bubble chirps, wrap-added so none break the loop seam.
    for _ in range(90):
        start = rng.randrange(n)
        blen = int(rng.uniform(0.05, 0.11) * SR)
        f0 = rng.uniform(320, 520)
        f1 = f0 * rng.uniform(2.6, 4.2)                       # -> ~1700 Hz
        amp = rng.uniform(0.05, 0.16)
        gl, gr = pan_gains(rng.uniform(-0.8, 0.8))
        phase = 0.0
        for j in range(blen):
            t = j / SR
            f = f0 * (f1 / f0) ** (j / blen)
            phase += 2.0 * math.pi * f / SR
            env = math.sin(math.pi * j / blen) ** 2
            v = amp * env * math.sin(phase)
            idx = (start + j) % n
            b[idx][0] += v * gl
            b[idx][1] += v * gr
    return b, 0.55


def make_intro(rng):
    b = buf(5.0)
    chords = [  # C -> Am -> F -> G (pad triads + bass root)
        ([261.63, 329.63, 392.00], 130.81),
        ([220.00, 261.63, 329.63], 110.00),
        ([174.61, 220.00, 261.63], 87.31),
        ([196.00, 246.94, 293.66], 98.00),
    ]
    seg = 5.0 / 4
    for ci, (notes, bass) in enumerate(chords):
        for f in notes:                                       # detuned twins
            tone(b, ci * seg, seg + 0.15, f, amp=0.20, pan=-0.25,
                 harmonics=(1.0, 0.35, 0.12), attack=0.25, decay=2.2,
                 detune_cents=-7)
            tone(b, ci * seg, seg + 0.15, f, amp=0.20, pan=0.25,
                 harmonics=(1.0, 0.35, 0.12), attack=0.25, decay=2.2,
                 detune_cents=7)
        tone(b, ci * seg, seg, bass, amp=0.38,
             harmonics=(1.0, 0.25), attack=0.03, decay=1.4)
    melody = [523.25, 587.33, 659.25, 783.99,                 # C pentatonic
              659.25, 587.33, 523.25, 440.00, 523.25, 659.25]
    for i, f in enumerate(melody):
        tone(b, 0.25 + i * 0.45, 0.55, f, amp=0.34,
             pan=-0.4 + 0.8 * (i % 2), harmonics=(1.0, 0.3, 0.1),
             decay=0.42, detune_cents=4)
    b = ping_pong_delay(b, delay_s=0.22, feedback=0.30)
    fade = int(0.4 * SR)                                      # 0.4s fade-out
    for i in range(fade):
        g = 1.0 - i / fade
        b[len(b) - fade + i][0] *= g
        b[len(b) - fade + i][1] *= g
    return b, 0.88


SOUNDS = [
    ("tap.wav", make_tap),
    ("listen.wav", make_listen),
    ("success.wav", make_success),
    ("error.wav", make_error),
    ("ambient_pani_loop.wav", make_ambient),
    ("intro_music.wav", make_intro),
]


def main():
    os.makedirs(OUT, exist_ok=True)
    total = 0
    for name, fn in SOUNDS:
        rng = random.Random(20261231)                         # deterministic
        b, peak = fn(rng)
        path = os.path.join(OUT, name)
        write_wav(path, b, peak)
        size = os.path.getsize(path)
        total += size
        with open(path, "rb") as fh:
            sha = hashlib.sha256(fh.read()).hexdigest()[:16]
        print(f"{name}: {size} bytes, {len(b) / SR:.3f}s, "
              f"{len(b)} frames, sha256[:16]={sha}")
    print(f"total: {total} bytes ({total / 1024:.2f} KB), "
          f"{len(SOUNDS)} files -> {OUT}")


if __name__ == "__main__":
    main()
