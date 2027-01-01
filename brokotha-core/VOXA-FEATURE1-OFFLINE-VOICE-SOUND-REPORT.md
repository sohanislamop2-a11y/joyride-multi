# Voxa Feature 1 — Offline Bangla Voice + Sound Pack Report
Date: 2027-01-01 (Asia/Dhaka). Interface bodlano hoi nai, notun fish add hoi nai
(FishView.kt choya hoi nai, 48 frame du copy-tei ache). Onno feature file choya hoi nai.

## Check ja pawa gelo
- Offline sherpa wiring age thekei chilo (heavy-voice-wiring): online bn-BD age,
  network/language error-e sherpa-onnx offline fallback, partial shudhu onPartial,
  final ekbar. Model local assets/model-e NAI (gitignore) — CI (brokotha-core.yml +
  build.yml duitai) pinned Vosk bn model download+sha256 verify kore bosay.
  Sherpa dep ekhon v2.0.4 (purono mismatch mite geche).
- Sound pack-e 2 gap: ambient_pani_loop.wav kokhonoi start hoto na (dead code),
  stop.wav asset chilo na (stop() tone fallback-e chilo).
- Manifest-e ACCESS_NETWORK_STATE ekhono nai (onno worker-er file, choya hoi nai):
  tai hasInternet() SecurityException-e true dhore online age try kore, network
  error ele tobei offline — kaj kore, kintu offline-e deri hoy. Jog korle soja offline.

## Ki kora holo (VoiceManager.kt, SoundFx.kt, stop.wav, test)
1. SoundFx: introMusicStart() ekhon ambient pani loop-o 0.25 volume-e chalai
   (intro 1.0 full), introMusicStop()/enabled=false duitai thamay.
2. stop.wav notun synthesize (original, Python sine-harmonic): 61,780 B, 0.350s,
   44.1kHz stereo 16-bit, peak 0.880, RMS 0.2735, sha da9de4f7d02448a6.
   Pack ekhon 7 WAV purno: tap/listen/success/error/stop/intro peak 0.88,
   ambient peak 0.55 (background). SoundPool play volume 1.0/1.0, tone fallback 100,
   intro MediaPlayer 1.0 — full volume verify grep+wave parse diye.
3. VoiceManager: route sidhanto pure OfflineVoicePolicy-te ber kora (decideStart,
   shouldFallbackOnError, fallbackReason, offlineUnavailableMessage) ar VoiceManager
   setai follow kore — behavior ager motoi. Additive isOfflineModelAvailable() API
   (UI badge-er jonno, interface bodol na). Network+model duitai na thakle Bangla
   message ekhon likhe local command-er poth bole: "লেখা লোকাল কমান্ড (যেমন
   ‘টর্চ জ্বালাও’) ইন্টারনেট ছাড়াই চলবে" — local command internet charai chole.

## Free Claude
Wrapper diye review chawa hoiche: 1st try 429 (free limit), retry ~5 min chole
faka output-e shesh — shotty review PAOA JAY NI. Nijer check/fix diye kaj hoiche.

## Test proof
- OfflineVoiceSelfTest.kt (notun, src/test): 23 check (7 route, 11 error code,
  5 Bangla message). Ei machine-e JDK/kotlinc nai bole Kotlin compile chalano
  jay ni — CI/local JDK-te chalate hobe.
- Python mirror proof chalano hoiche: policy table 18 PASS, source invariant
  14 PASS (partial/final guard, volume 1.0/100, ambient wired, brace balance),
  sound pack wave-verify 7/7 PASS du copy-tei (hash mile).
- Phone test hoi nai: offline-e asol kotha, ambient shona, stop.wav shona —
  Boss-er phone verdict baki. Compile PASS-o bola jabe na (JDK nai).

## Sync
VoiceManager.kt, SoundFx.kt, OfflineVoiceSelfTest.kt, stop.wav, ei report —
brokotha-core/ ar joyride-multi/brokotha-core/ du copy-tei. Diff-e amar file nai.
(Onno worker-er BanglaCommand.kt/LocalCommandSelfTest.kt diff ache — amar na, choya hoi nai.)

## Baki
1. Manifest-e ACCESS_NETWORK_STATE (parent/onno worker) — offline soja shuru hobe.
2. CI build-e Kotlin compile + OfflineVoiceSelfTest chalano.
3. Vivo Y21 phone test: airplane mode-e Bangla command, ambient+stop shona.
