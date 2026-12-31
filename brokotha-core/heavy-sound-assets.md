# Voxa — Heavy Sound Assets Report

All sounds **originally synthesized in Python (wave/math/struct, sine harmonics + envelopes + filtered noise)** — no samples, no external audio, no third-party licence. Licence: nijer (own/original work, free to use in Voxa).

Format (all files, verified by re-reading with Python `wave`): **44,100 Hz, stereo (2ch), 16-bit PCM WAV**, peak-normalized (0.88; ambient 0.55), genuine L/R difference (panning/detune/decorrelated noise — not mono duplicated).

Folder: `src/main/assets/sound/`

| File | Exact size (bytes) | Size (KB) | Duration (s) | Frames | Peak | RMS | SHA-256 (first 16) | Sound |
|---|---:|---:|---:|---:|---:|---:|---|---|
| `tap.wav` | 35324 | 34.50 | 0.200 | 8820 | 0.880 | 0.1525 | `11657a03e6543993` | Short woody UI tap — 1250→620 Hz pitch-drop sine + harmonics + 12ms click transient, fast decay |
| `listen.wav` | 132344 | 129.24 | 0.750 | 33075 | 0.880 | 0.2290 | `6b57ec423fd782ee` | Listening-start cue — soft rising E5→B5 two-note chime over 440→880 Hz airy sweep, stereo ping-pong delay |
| `success.wav` | 194084 | 189.54 | 1.100 | 48510 | 0.880 | 0.1988 | `2e31ad3b80156783` | Success — bright C5-E5-G5-C6 major arpeggio panned L→R, stereo delay |
| `error.wav` | 141164 | 137.86 | 0.800 | 35280 | 0.880 | 0.2277 | `54f491b1f311cb41` | Error — low descending Bb3→F3→Eb3 harmonic buzz, clearly negative |
| `ambient_pani_loop.wav` | 1411244 | 1378.17 | 8.000 | 352800 | 0.550 | 0.1112 | `d2ee1c6bb14cd68e` | Ambient pani (water) seamless 8s loop — circular low-passed noise (decorrelated L/R), periodic swells (integer cycles), 90 wrap-added bubble chirps 380→~1700 Hz; peak held at 0.55 for background level |
| `intro_music.wav` | 882044 | 861.37 | 5.000 | 220500 | 0.880 | 0.2082 | `183ad284eb2d8357` | Intro music 5s original — warm pad chords C→Am→F→G with detuned stereo twins, pentatonic melody, soft bass roots, stereo delay, 0.4s fade-out |

**Total: 2796204 bytes (2730.67 KB / 2.667 MB), 6 files.**

## Verification

- 6/6 files distinct: 6 unique SHA-256 hashes — no duplicates.
- Ambient loop seam: last→first sample jump 0.00864 (near-zero = seamless loop; circular filtering + wrap-added bubbles + integer-cycle swells).
- Every file re-opened and checked: channels=2, rate=44100, sampwidth=2 bytes, non-silent RMS, peak ≤0.88 (no clipping).
- Note: quality judged by synthesis parameters/metrics only — no listening test on phone yet; Sohan verdict pending.
