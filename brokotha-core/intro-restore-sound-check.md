# Voxa Sound Check — Intro + Tap/Success/Error/Listen Full Volume

**Verdict: PASS — ha, sob kota-i full volume-e ache.**
Code edit kora hoi nai; shudhu `SoundFx.kt` pore verify kora hoyeche.

Source: `brokotha-core/src/main/kotlin/com/brokotha/core/SoundFx.kt`

## Check result

| Sound | Asset | Volume | Kivabe |
|---|---|---|---|
| Intro music | `intro_music.wav` | **1.0f (full)** | `introMusicStart()` line 143: `loopPlayer("intro_music.wav", 1.0f)`; `loopPlayer()` line 171: `player.setVolume(volume, volume)`, looping on (line 170) |
| Tap | `tap.wav` | **1.0f (full)** | `tap()` line 107 → `play()` → `playAsset()` line 57: `player.setVolume(1.0f, 1.0f)` |
| Listen | `listen.wav` | **1.0f (full)** | `listen()` line 112 → eki `playAsset()` path, line 57 |
| Success | `success.wav` | **1.0f (full)** | `success()` line 118 → eki `playAsset()` path, line 57 |
| Error | `error.wav` | **1.0f (full)** | `error()` line 124 → eki `playAsset()` path, line 57 |

## Fallback-o full volume

Asset na pele / bajte na parle ToneGenerator fallback baje, setao max-e:
`TONE_VOLUME = 100` (line 202), `ToneGenerator(AudioManager.STREAM_MUSIC, TONE_VOLUME)` (line 82).
Tap/listen/success/error — 4-tar-i fallback ei generator diye jay.

## Asset file ache kina (extra check)

`brokotha-core/src/main/assets/sound/`-e sob kota present:
`intro_music.wav` (882,044 B), `tap.wav` (35,324 B), `listen.wav` (132,344 B),
`success.wav` (194,084 B), `error.wav` (141,164 B). Tai normal case-e wav-i bajbe, fallback lagbe na.

## Note (full volume na, iccha korei)

- **Ambient pani** (`ambient_pani_loop.wav`) intro-r sathe halka mishe thake:
  `AMBIENT_VOLUME = 0.25f` (line 203, use line 146). Ata intro music na, background layer — design onujayi kom.
- **Enabled gate:** `enabled=false` thakle intro shoho kono sound-i bajbe na
  (`play()` line 100, `introMusicStart()` line 141). Default `true` (prefs `sound_enabled`).
- **Phone-er media volume:** `setVolume(1.0f, 1.0f)` holo player-er max; final shona
  phone-er media/stream volume-er upor nirbhor kore — code system volume jor kore baray na.
  AudioAttributes: choto sound `USAGE_MEDIA` + `CONTENT_TYPE_SONIFICATION` (line 51–52),
  intro `USAGE_MEDIA` + `CONTENT_TYPE_MUSIC` (line 164–165).
