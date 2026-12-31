# BroKotha Core — Part 3 Report (Clean-Room Android App)

Boss order: baki gulo koro. Oder code copy na, sudhu kaj reference.
Current Joyride app-e BroKotha module jog hoiche, alada app hisebe
install hobe (com.brokotha.app), purono app muche felbe na.

## APK (GitHub Actions build SUCCESS)

- BroKotha APK: https://github.com/sohanislamop2-a11y/joyride-multi/releases/download/v0.6.7/brokotha-0.1.0.apk
  (733,514 bytes, ~0.7 MB, Android 8+, debug-key signed)
- Release: https://github.com/sohanislamop2-a11y/joyride-multi/releases/tag/v0.6.7
  (ekhane joyride-multi-0.6.7.apk-o ache — version bump sudhu release-er jonno)
- Actions run: https://github.com/sohanislamop2-a11y/joyride-multi/actions/runs/53011902878
  APK job SUCCESS. Tests-and-lint job Unit tests step-e fail — log
  auth-gated, exact karon jana jay nai; ager run gulo-teo ei job fail chilo.
- Commit: 2486558 (part3), 4638b04 (build fix), a3a6dbc (fix 2), aa64cc4 (compile fix)

Phone test Boss korbe — pass bola hoi nai. Install: Play Protect asle
More details → Install anyway. Prothom kaj: app khule login ba 30 min
trial, Accessibility on, mic permission, tarpor Bangla command.

## Ja ja add hoiche (exact line, wc -l)

| File | Line |
|---|---|
| build.gradle.kts (module) | 62 |
| AndroidManifest.xml | 50 |
| accessibility_service_config.xml | 10 |
| strings.xml + themes.xml | 5 + 14 |
| MainActivity.kt (UI, STOP, confirmer dialog) | 496 |
| FishView.kt (mach animation, nijer aka) | 239 |
| SoundFx.kt (tap/listen/success/error) | 79 |
| VoiceManager.kt (bn-BD STT + TTS) | 199 |
| AccountManager.kt (login PIN hash + 30min trial) | 118 |
| ServerClient.kt (ServerDecisionMaker) | 357 |
| SettingsStore.kt (endpoint + KeyStore token) | 122 |
| ServiceAdapter.kt (screen/action wiring) | 134 |
| CommandEngine.kt (local/routine/AI) | 330 |

Part3 notun: Kotlin 2074 line + build/manifest/res 141 line.
Mot BroKotha: main Kotlin 3343 + test 438 + build/res 141 = 3922 line.
(Part1+2 chilo 1707.)

## Kajer obostha

- Android skeleton: manifest, accessibility config, permission
  (INTERNET, RECORD_AUDIO), queries STT/TTS. Kono runtime dependency na.
- Asol accessibility service jora: screen pora (password mask), tap/
  long press/swipe/back/home/type, AgentLoop step-check + safety gate.
- Server AI: default endpoint https://bro-ai.brokotha.workers.dev/
  (Cloudflare deploy hoiche, secret bosano baki — secret na bosale
  server 503 dibe, local command + routine cholbe). Device token
  Settings-e Boss bosabe, AndroidKeyStore AES-GCM encrypted, code-e
  key/token nai. Enter/send nije chape na, ask/done Banglay bole.
- Bangla voice bn-BD STT + TTS, voice na thakle Bangla error.
- Login email+PIN (SHA-256 salt hash, plain na) + 30 min trial,
  trial sesh hole login chara command block. Local account ekhon,
  cloud login na.
- UI: dark gradient, mach animation (shatar, bubble, chokh pitpit),
  boro mic + lal STOP, sound toggle, endpoint/token field.
- Routine recording: "রুটিন শেখাও X" → local command gulo dhap →
  "রুটিন সেভ করো" → file-e save, replay-te screen na mille theme.

## Free Claude Code (shotty)

5 agent file vag kore likheche, keu draft-e free Claude use kore nai.
Pore Bro free Claude Code diye CommandEngine.kt review koriye-che:
"NONE compile error" (inspection). Boro review try timeout hoiche.
Shotty: free Claude, real Claude na. Final check Bro-r.

## Build fail → fix (3 round)

1. kotlin-android plugin AGP9-e cholbe na — bad.
2. tasks.named("assembleRelease") configuration fail →
   matching/configureEach; lint block; GestureDescription import;
   ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE; voice lint literal.
3. Local android.jar (API 35) compile-e dhora: onServiceDisconnected
   nai → onUnbind; Path.quadraticTo nai → quadTo. Local compile OK,
   pure core test 57/57 PASS, tarpor CI APK job SUCCESS.

## Baki / sotorko

- Boss phone test (Vivo Y21): install, mach/sound, voice bn-BD,
  accessibility tap, routine, trial sesh block — verdict Boss-er.
- Cloudflare 4 secret dashboard-e bosano + same DEVICE_TOKEN app
  Settings-e — na hole AI kaj cholbe na, local cholbe.
- Camera/Clock package Vivo-te nao milte pare, test-e bujha jabe.
- Interface 3-4 min long intro ekhono hoi nai (mach animation ache,
  lomba intro na). Cloud login/database train ekhono na.
- Tests job fail-er exact karon log pele jana jabe.
