# Voxa Heavy Integration Part C — Fish + Sound Wiring Report

Date: 2027-01-01. Sudhu 3 file chowa hoyeche (intro worker-er file-e haat poreni):
`FishView.kt`, `SoundFx.kt`, `AndroidManifest.xml`. Public API ekdom ager motoi
(`FishView.excited`, `SoundFx.tap/listen/success/error/stop/introMusicStart/
introMusicStop/enabled/release`) — MainActivity/IntroActivity-te kono change lagbe na.

## 1. FishView.kt — 48 frame animation + Canvas fallback

- `assets/fish/fish_frame_000.png` … `fish_frame_047.png` (48 frame, jachai korechi
  disk-e 48tai ache) ekhon asol animation hisebe chole.
- **Decode cache:** prothom FishView attach hole ekta background thread
  (`voxa-fish-frames`) 48 frame decode kore companion-object shared cache-e rakhe —
  Intro ar Main eki cache pay, ditiyobar decode hoy na. Decode sorbochcho **512px**
  (bigger chobi ele `inSampleSize` diye 512 ba niche namay; ekhonkar 512x512 source
  sample 1-ei decode hoy), ARGB_8888 (transparent frame-er jonno).
- **Canvas fallback:** cache ready na howa porjonto ager pura Canvas-e aka mach-tai
  dekha jay (faka screen nai). Kono frame miss / decode fail / OOM hole cache
  recycle kore FAILED mark hoy, sarajibon Canvas mach-i chole — crash na, bar bar
  retry kore RAM/battery khawa-o na. Ordhek cache kokhono publish hoy na.
- **Chola:** ager shatar-er poth-i thake (dan-bam ghure, prante mukh ultay —
  frame flip hoy). Frame goti: normal **12 fps**, `excited=true` hole **24 fps**
  (phase accumulate kore, tai excited on/off hole frame laf dey na).
- Frame chobir vitorei bubble + seaweed ache (contact sheet dekhe nischit), tai
  frame mode-e Canvas bubble/seaweed aka hoy na — double hobe na. Mach frame-er
  ~88% chaora bole draw size `fishLen/0.88`, kendro ektu upore offset.
- **RAM sotorkota (shotti kotha):** 48 frame × 512×512 × 4 byte ≈ **48 MiB** bitmap
  cache. Vivo Y21-class phone-e app heap-e eta boro ongsho; OOM hole Canvas
  fallback-e neme jabe, kintu phone-e asol test na kore "smooth cholbe" bola jabe
  na. Jodi parent chaay, porer round-e window-cache (8-12 frame) kore ~10 MiB-e
  namano jabe — ekhon spec onujayi full 512px cache-i rakha.

## 2. SoundFx.kt — SoundPool WAV + ToneGenerator fallback

- Choto sound **SoundPool**-e preload hoy init-ei: `tap.wav`, `listen.wav`,
  `success.wav`, `error.wav` (+ `stop.wav` ele setao; ekhon asset nai bole
  `stop()` tone fallback-ei ache). Max 6 stream, full volume 1.0,
  USAGE_MEDIA + CONTENT_TYPE_SONIFICATION (ager loudness-i).
- **Fallback niyom:** asset na thakle / load fail hole / load shesh howar agei
  chap porle / `play()` 0 ferot dile — purono ToneGenerator pattern volume 100-e
  baje. Mane prothom muhurte ekta tap tone bajte pare, tarpor theke WAV.
- `enabled=false` hole intro/ambient-er sathe bajte thaka SoundPool stream-o
  thame. `release()` ekhon idempotent (dubara call nirapod), release-er por
  play call crash kore na.
- **Lomba loop MediaPlayer-ei thaklo, karon shoho:** `intro_music.wav` (5s) ar
  `ambient_pani_loop.wav` (8s) SoundPool-e deowa jay na — SoundPool proti sound-e
  ~1MB decoded PCM porjonto rakhe, ei duita decoded 1.76MB / 2.82MB, kata pore
  jeto. Tai loop duita ager motoi MediaPlayer looping (intro 1.0, ambient 0.25).

## 3. AndroidManifest.xml — icon

`<application>`-e jog hoyeche:
`android:icon="@mipmap/ic_launcher"` ar
`android:roundIcon="@mipmap/ic_launcher_round"`.
5 density-tei (mdpi…xxxhdpi) duita PNG-i disk-e ache jachai korechi.
Manifest XML parse kore well-formed nischit korechi.

## Jachai / ja kora hoyni

- Kora: 48 frame + 6 WAV + 10 icon PNG disk-e ache kina, manifest XML parse,
  public API naam ager moto ache kina (grep), Main/Intro call-site miliye dekha.
- **Kora hoyni: compile/build ar phone test.** Ei folder-e gradle wrapper nai,
  build parent-er kaj; intro worker onno file-e kaj korche bole build chaliye
  conflict-o eriyechi. Tai "build pass / phone-e bajche-dekhche" ekhono promanito
  na — parent build + Sohan-er phone verdict baki.
