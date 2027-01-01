#!/usr/bin/env python3
"""Voxa GL3D premium sound generator — CI-friendly, pure stdlib.

Synthesizes three original UI sounds (no samples / external audio):

  tear.wav         0.7s  foil tear: swept band-passed noise + crackle grains
  reveal.wav       1.2s  rising chime arpeggio + high sparkle pings
  start_press.wav  0.6s  deep pitch-drop thock + two-note confirm chime

All output: 44,100 Hz, mono, 16-bit PCM WAV, peak-normalized to
-1 dBFS. Deterministic (fixed seeds), so CI regenerates byte-identical
files and the binaries never need to be pushed by hand.

Usage:
  python3 gl-sound-generator.py [output_dir ...]

With no arguments it writes to <script_dir>/src/main/assets/sound and,
when present (local workspace layout), also to the sibling
../joyride-multi/brokotha-core/src/main/assets/sound. Existing sound
files are never touched; only the three files above are (re)written.
Each written file is read back and verified (rate / channels / width /
frames / exact peak) before the script reports success.
"""
import math
import os
import random
import struct
import sys
import wave

SR = 44100
TARGET_PEAK_DBFS = -1.0
TARGET_PEAK = 10.0 ** (TARGET_PEAK_DBFS / 20.0)  # 0.891250938...
ROOT = os.path.dirname(os.path.abspath(__file__))


# ---------------------------------------------------------------- helpers

def buf(seconds):
    return [0.0] * int(round(seconds * SR))


def add_tone(b, start, dur, freq, amp, harmonics=((1.0, 1.0),),
             attack=0.004, decay=None, freq_end=None):
    """Add a decaying harmonic/inharmonic tone.

    harmonics: ((ratio, amp), ...) partials; higher partials decay
    faster (rate scales with sqrt(ratio)), like a real struck chime.
    freq_end gives an exponential pitch glide (for the thock).
    """
    n0 = int(round(start * SR))
    n = int(round(dur * SR))
    decay = dur if decay is None else decay
    phase = 0.0
    for i in range(n):
        idx = n0 + i
        if idx >= len(b):
            break
        t = i / SR
        f = freq if freq_end is None else freq * (freq_end / freq) ** (t / dur)
        phase += 2.0 * math.pi * f / SR
        env_attack = min(1.0, t / attack)
        s = 0.0
        for ratio, h_amp in harmonics:
            env = env_attack * math.exp(-3.0 * t * math.sqrt(ratio) / decay)
            s += h_amp * env * math.sin(ratio * phase)
        b[idx] += amp * s


class Biquad:
    """RBJ biquad; kind in {'lowpass', 'highpass', 'bandpass'}."""

    def __init__(self, kind, freq, q=0.7071):
        self.kind = kind
        self.set(freq, q)
        self.x1 = self.x2 = self.y1 = self.y2 = 0.0

    def set(self, freq, q=0.7071):
        w = 2.0 * math.pi * freq / SR
        alpha = math.sin(w) / (2.0 * q)
        cw = math.cos(w)
        if self.kind == "lowpass":
            b0, b1, b2 = (1 - cw) / 2, 1 - cw, (1 - cw) / 2
        elif self.kind == "highpass":
            b0, b1, b2 = (1 + cw) / 2, -(1 + cw), (1 + cw) / 2
        else:  # bandpass, constant 0 dB peak gain
            b0, b1, b2 = alpha, 0.0, -alpha
        a0 = 1 + alpha
        self.b0, self.b1, self.b2 = b0 / a0, b1 / a0, b2 / a0
        self.a1, self.a2 = -2 * cw / a0, (1 - alpha) / a0

    def step(self, x):
        y = (self.b0 * x + self.b1 * self.x1 + self.b2 * self.x2
             - self.a1 * self.y1 - self.a2 * self.y2)
        self.x2, self.x1 = self.x1, x
        self.y2, self.y1 = self.y1, y
        return y


def fade_edges(b, fade_in_s=0.002, fade_out_s=0.015):
    """Short raised-cosine edge fades so playback never clicks."""
    ni = int(fade_in_s * SR)
    no = int(fade_out_s * SR)
    for i in range(min(ni, len(b))):
        b[i] *= 0.5 - 0.5 * math.cos(math.pi * i / ni)
    for i in range(min(no, len(b))):
        j = len(b) - 1 - i
        b[j] *= 0.5 - 0.5 * math.cos(math.pi * i / no)
    return b


def normalize(b):
    peak = max(abs(x) for x in b) or 1.0
    scale = TARGET_PEAK / peak
    return [x * scale for x in b]


# ---------------------------------------------------------------- recipes

def make_tear():
    """Foil tear (0.7s): a rip that opens, tears, then crinkles shut.

    Recipe: white noise through a resonant band-pass whose centre
    sweeps 1.6k -> 5.2k -> 2.4k Hz (the tearing edge brightens as the
    foil opens), amplitude-shaped in three phases, plus ~110 seeded
    crackle grains (1-6ms high-passed noise bursts) whose density
    follows the tear, plus a few short metallic foil pings.
    """
    dur = 0.7
    b = buf(dur)
    rng = random.Random(20270101)
    bp = Biquad("bandpass", 1600.0, q=1.1)
    hp = Biquad("highpass", 900.0, q=0.7071)
    lp_state = 0.0
    for i in range(len(b)):
        t = i / SR
        u = t / dur
        # centre-frequency sweep: brighten through the rip, settle after
        if u < 0.55:
            centre = 1600.0 * (5200.0 / 1600.0) ** (u / 0.55)
        else:
            centre = 5200.0 * (2400.0 / 5200.0) ** ((u - 0.55) / 0.45)
        if i % 64 == 0:
            bp.set(centre, q=1.1)
        # envelope: quick bite, main tear, crinkle tail
        if t < 0.05:
            env = (t / 0.05) ** 0.7
        elif t < 0.42:
            env = 1.0 - 0.35 * (t - 0.05) / 0.37
        else:
            env = 0.65 * math.exp(-(t - 0.42) / 0.11)
        # ragged amplitude: slow random walk makes the rip uneven
        lp_state += 0.012 * (rng.uniform(0.35, 1.0) - lp_state)
        noise = rng.uniform(-1.0, 1.0)
        b[i] += env * (0.85 * bp.step(noise) + 0.30 * hp.step(noise)) \
            * (0.45 + 0.75 * lp_state)

    # crackle grains: density peaks mid-tear
    for _ in range(110):
        # bias grain times toward the main tear (0.04-0.48s)
        start = 0.02 + 0.62 * (rng.random() ** 1.35)
        grain_dur = rng.uniform(0.001, 0.006)
        amp = rng.uniform(0.10, 0.42) * math.exp(-max(0.0, start - 0.45) / 0.12)
        n0 = int(start * SR)
        g_hp = Biquad("highpass", rng.uniform(2500.0, 6000.0))
        for i in range(int(grain_dur * SR)):
            idx = n0 + i
            if idx >= len(b):
                break
            t = i / SR
            b[idx] += amp * math.exp(-t / (grain_dur / 3.0)) \
                * g_hp.step(rng.uniform(-1.0, 1.0))

    # short metallic foil pings scattered through the crinkle
    for start, freq in ((0.10, 4230.0), (0.23, 5170.0), (0.36, 3710.0),
                        (0.49, 6080.0), (0.58, 4490.0)):
        add_tone(b, start, 0.09, freq, 0.045,
                 harmonics=((1.0, 1.0), (2.71, 0.35), (4.95, 0.12)),
                 attack=0.001, decay=0.045)
    return normalize(fade_edges(b, fade_in_s=0.0015, fade_out_s=0.02))


def make_reveal():
    """Reveal (1.2s): rising chime arpeggio + sparkle bloom.

    Recipe: E-major arpeggio (E5 G#5 B5 E6 G#6 B6, final E7 bloom)
    struck as inharmonic chimes (partials 1 / 2.76 / 5.40 / 8.93,
    higher partials decaying faster), a soft rising sine sheen under
    it, and seeded sparkle pings (3.2-6.5kHz, 60-140ms) that gather
    toward the final note.
    """
    dur = 1.2
    b = buf(dur)
    rng = random.Random(20270102)
    chime = ((1.0, 1.0), (2.76, 0.42), (5.40, 0.16), (8.93, 0.05))
    notes = (  # (start_s, freq_hz, amp, decay_s)
        (0.00, 659.25, 0.34, 0.55),    # E5
        (0.11, 830.61, 0.34, 0.55),    # G#5
        (0.22, 987.77, 0.36, 0.60),    # B5
        (0.34, 1318.51, 0.38, 0.65),   # E6
        (0.47, 1661.22, 0.34, 0.60),   # G#6
        (0.61, 1975.53, 0.30, 0.55),   # B6
        (0.76, 2637.02, 0.26, 0.42),   # E7 bloom
    )
    for start, freq, amp, decay in notes:
        add_tone(b, start, dur - start, freq, amp, harmonics=chime,
                 attack=0.003, decay=decay)

    # soft rising sheen under the arpeggio (one octave glide, quiet)
    add_tone(b, 0.0, 0.85, 659.25, 0.045,
             harmonics=((1.0, 1.0), (2.0, 0.25)),
             attack=0.06, decay=1.4, freq_end=1318.51)

    # sparkle pings, denser/brighter toward the bloom
    for _ in range(26):
        start = 0.08 + 0.92 * (rng.random() ** 0.75)
        freq = rng.uniform(3200.0, 6500.0)
        amp = rng.uniform(0.015, 0.05)
        add_tone(b, start, 0.16, freq, amp,
                 harmonics=((1.0, 1.0), (2.76, 0.25)),
                 attack=0.002, decay=rng.uniform(0.05, 0.11))
    return normalize(fade_edges(b, fade_in_s=0.002, fade_out_s=0.03))


def make_start_press():
    """Start press (0.6s): deep thock, then a two-note confirm chime.

    Recipe: sine body pitch-dropping 185 -> 60Hz with a fast decay
    (the thock), a low-passed noise click for the finger contact, a
    quiet 92Hz resonance for weight, then B5 -> E6 confirm chimes
    (same inharmonic partial recipe as reveal.wav, shorter decay).
    """
    dur = 0.6
    b = buf(dur)
    rng = random.Random(20270103)

    # deep thock: pitch-drop body + harmonic knock
    add_tone(b, 0.0, 0.30, 185.0, 0.85,
             harmonics=((1.0, 1.0), (2.0, 0.28), (3.01, 0.08)),
             attack=0.002, decay=0.16, freq_end=60.0)
    # weight resonance that outlives the knock slightly
    add_tone(b, 0.0, 0.38, 92.0, 0.22,
             harmonics=((1.0, 1.0),), attack=0.004, decay=0.24)
    # finger-contact click: short low-passed noise
    lp = Biquad("lowpass", 950.0)
    for i in range(int(0.018 * SR)):
        t = i / SR
        b[i] += 0.5 * math.exp(-t / 0.004) * lp.step(rng.uniform(-1.0, 1.0))

    # confirm chime: B5 -> E6
    chime = ((1.0, 1.0), (2.76, 0.40), (5.40, 0.14), (8.93, 0.04))
    add_tone(b, 0.15, 0.45, 987.77, 0.30, harmonics=chime,
             attack=0.003, decay=0.30)
    add_tone(b, 0.26, 0.34, 1318.51, 0.34, harmonics=chime,
             attack=0.003, decay=0.30)
    return normalize(fade_edges(b, fade_in_s=0.0015, fade_out_s=0.025))


SOUNDS = (
    ("tear.wav", 0.7, make_tear),
    ("reveal.wav", 1.2, make_reveal),
    ("start_press.wav", 0.6, make_start_press),
)


# ---------------------------------------------------------------- output

def write_wav(path, samples):
    frames = b"".join(
        struct.pack("<h", max(-32768, min(32767, int(round(x * 32767)))))
        for x in samples)
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(frames)


def verify(path, expected_seconds):
    """Read a written file back; return (frames, peak_int, peak_dbfs)."""
    with wave.open(path, "rb") as w:
        assert w.getframerate() == SR, (path, w.getframerate())
        assert w.getnchannels() == 1, (path, w.getnchannels())
        assert w.getsampwidth() == 2, (path, w.getsampwidth())
        frames = w.getnframes()
        raw = w.readframes(frames)
    assert frames == int(round(expected_seconds * SR)), (path, frames)
    peak_int = max(abs(s) for s in struct.unpack("<%dh" % frames, raw))
    peak_dbfs = 20.0 * math.log10(peak_int / 32767.0)
    assert abs(peak_dbfs - TARGET_PEAK_DBFS) < 0.01, (path, peak_dbfs)
    return frames, peak_int, peak_dbfs


def default_output_dirs():
    dirs = [os.path.join(ROOT, "src", "main", "assets", "sound")]
    sibling = os.path.join(ROOT, "..", "joyride-multi", "brokotha-core",
                           "src", "main", "assets", "sound")
    if os.path.isdir(sibling):
        dirs.append(os.path.normpath(sibling))
    return dirs


def main(argv):
    out_dirs = argv[1:] or default_output_dirs()
    rendered = [(name, seconds, maker()) for name, seconds, maker in SOUNDS]
    for out_dir in out_dirs:
        os.makedirs(out_dir, exist_ok=True)
        for name, seconds, samples in rendered:
            path = os.path.join(out_dir, name)
            write_wav(path, samples)
            frames, peak_int, peak_dbfs = verify(path, seconds)
            print("%s  frames=%d  duration=%.4fs  peak=%d/32767  "
                  "peak_dbfs=%.4f  %dHz mono 16-bit"
                  % (path, frames, frames / SR, peak_int, peak_dbfs, SR))
    print("OK: %d sound(s) x %d dir(s), peak target %.1f dBFS"
          % (len(rendered), len(out_dirs), TARGET_PEAK_DBFS))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
