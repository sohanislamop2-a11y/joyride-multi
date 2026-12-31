# BroKotha Core — Part 2 Report (Clean-Room)

Boss order: clean-room continue, pore aro valo kora jabe. Oder code copy na,
sudhu kaj reference. Current app v0.6.5 choya hoi nai — notun code alada
`brokotha-core/`-e, GitHub fork repo-teo push hoiche (commit a6ee696).

## Ja hoiche (exact line, wc -l)

| File | Line | Ke likhlo |
|---|---|---|
| AgentLoop.kt | 161 | Free Claude Code draft 126 line, agent check/fix kore final |
| BanglaCommand.kt | 155 | Agent (Bangla parser) |
| Routine.kt | 407 | Agent (routine memory/replay) |
| Part2SelfTest.kt | 394 | Agent (45 check test) |

Part2 notun Kotlin: main 723 line + test 394 line = 1117 line.
Mot BroKotha core ekhon: main 1269 line + test 438 line = 1707 line.

Shotty: free Claude Code use hoiche AgentLoop draft-e, real Claude na.
Or draft-e 5+ vul chilo, check kore fix hoiche. Final check Bro-r.

## Ki ki kaj kore ekhon (pure core)

- **Agent loop:** screen pora → summary → decision → safety gate → action →
  step check (fingerprint). Screen atke gele (stuckLimit) theme jay,
  password/OTP BLOCK, send/pay/delete-e yes chara theme, STOP kaj kore,
  max 60 step, screen na pele NO_SCREEN. Bangla message sob outcome-e.
- **Bangla command parser:** back/home/stop, app khola (YouTube, Facebook,
  WhatsApp, bKash, Settings, Camera — Bangla + Roman), routine
  shekhao/chalao/talika/muche felo. Baki kaj NeedsAi hisebe jay.
- **Routine memory:** save/get/list/delete, nijer serialize format
  (BROKOTHA-ROUTINE-V1, escape shoho, 9 action type round-trip),
  replay-te safety gate + expectText screen mismatch-e theme jay,
  blind tap na. Max 60 step.

## Compile + test proof (shotty)

- GitHub Actions workflow push try hoiche, kintu GitHub App-er workflows
  permission nai — 403. Tai workflow file repo-te jay nai.
- Poriborte machine-e Temurin JRE 17 + Kotlin compiler 2.0.20 download kore
  pure core compile korechi: **COMPILE_OK**.
- Test run: CoreSelfTest **12/12 PASS**, Part2SelfTest **45/45 PASS**.
  Mot 57 check pass.
- Compile-e 1ta vul dhora pore fix hoiche: Routine.kt-te `$stepsRunটি`
  template vul → `${stepsRun}টি`.
- BroAccessibilityService.kt (Android) ei compile-e chilo na — Android
  SDK lagbe, seta ekhono proof hoi nai.

## Baki kaj

1. Android project skeleton + APK compile proof (manifest, accessibility
   XML, permission screen, GitHub Actions).
2. Agent loop-ke asol service + server AI decision-er sathe jora.
3. Bangla voice (STT/TTS) + login/trial + server key nijer code-e.
4. UI/mach interface nijer code-e, Boss phone test + verdict.
5. Sob pass hole purono app bad diye BroKotha APK — Boss approve chara na.
