# Voxa OpenGL ES 3.0 Real 3D Interface — Report

Date: 2027-01-01 · Boss yes peye banano · Phone-verified NA, Boss verdict baki
Preview: `intro-preview/voxa-gl3d-final-preview.png` (design mock, phone screenshot na)

## Ja banano hoiche (nijer code, asset copy na)

- `VoxaGLView.kt` **1087 line** — GLSurfaceView ES 3.0 + procedural mesh +
  nijer GLSL ES 3.00 shader. Kono model file/Lottie/video/onno asset nai.
- **Packet:** puffed foil pouch mesh (88x72 grid, front/back sheet, fold +
  seal flat), vertex shader-e tear bend/curl (strip hinge ghore, body mukh
  khole), fragment-e procedural studio reflection + thin-film iridescence +
  seal rib + perforation dash. Nil tear dot seam borabor sore pulse kore.
  Drag kore chhera jay, na tanle auto 12s (IntroActivity ager motoi).
- **Sada character:** inflated rounded-triangle prism, pearl material,
  blink (double blink shoho), breathing squash, gaze wander, haat wave,
  blush, hasi mukh, mathay nil dot (listening-e pulse). Packet khulle
  spring overshoot-e beriye ashe, "হাই, আমি Voxa!" + HAPPY expression.
- **Nil Start puck:** lathe mesh cylinder, chap dile physically niche name,
  pulse ring baire chhoray, character upore bob + spinDeg ghore.
  Listening/Thinking expression mic/command state-e bosano.
- Background navy gradient + vignette + glow + floor shadow + sparkle
  particle (260 point, 1 draw call). Mot draw call/frame < 20.
- **30 fps cap** Vivo Y21 battery/gorom bachate. ES 3.0 na thakle purono
  2D VoxaCharacterView fallback — crash na.
- Intro **3m30s** (14 scene x 15s) + Skip sobsomoy — ager hisab-i, bodlay nai.
- Fish interface-e nai.

## Premium sound (nijer synthesis, peak -1.00 dBFS verified)

- `tear.wav` 0.70s foil tear+crackle · `reveal.wav` 1.20s rising chime ·
  `start_press.wav` 0.60s deep thock+chime. 44.1kHz mono 16-bit.
- SoundFx-e `tear()/reveal()/startPress()` jog, preload list-e ache,
  tone fallback-o ache. Generator: `gl-sound-generator.py`.

## Version

- Voxa **0.4.0 / versionCode 5** (dist `voxa-0.4.0.apk`)
- Joyride app 0.7.1 / vc70 (v0.7.0 release tag agei ache, conflict erate)
- Manifest-e `glEsVersion 0x00030000 required=false`

## Build proof — BAKI (shotty kotha)

- Local machine-e Java/Android SDK nai, tai local APK build/compile
  proof ekhono hoy nai. Brace/paren balance + code review check hoiche,
  kintu seta compile proof na.
- Final APK GitHub Actions-e hobe push-er pore. Local commit `f84991c`
  shoho ahead commit + ei GL3D change push korte **Boss-er approval card
  lagbe** — approval dile push + Actions build + exact APK size/link
  proof deoa hobe.
- Phone test (Phase 6) Boss-er Vivo Y21-te baki: `GL3D-QA-CHECKLIST.md`.

## Skill apply

- unslop-ui: ek screen-e ek ujjol jinis (packet/character/puck), ek nil
  accent, quiet chrome — glow sob jaygay chhorano na.
- ponytail: ek file-e puro GL (mesh+shader+renderer), engine/dependency nai.
