# BroKotha Core — Part 1 Report (Clean-Room)

Boss order: licence/base code (tap, swipe, screen pora) oder code copy na kore,
sudhu reference rekhe amader nijer code. Advance + notun add, kharap quality na.
Current app v0.6.4 choya hoi nai — notun code alada jaygay, Boss approve na
korle purono app-e bosbe na.

## Ja hoiche (exact line, wc -l)

| File | Line | Ke likhlo |
|---|---|---|
| CLEAN-ROOM-PLAN.md | 228 | Agent 1 (plan + risk) |
| BroAccessibilityService.kt | 175 | Free Claude Code 169 line, Bro 6 line fix |
| CoreAction.kt | 105 | Agent 2 (action + safety gate) |
| ScreenModel.kt | 131 | Agent 3 (screen model) |
| GesturePlan.kt | 135 | Agent 4 (gesture planner) |
| CoreSelfTest.kt | 44 | Bro (12 check test) |

Mot Kotlin code: main 546 line + test 44 line = 590 line. Plan shoho 818 line.

Shotty: free Claude Code use hoiche (wrapper diye), real Claude na. Or code-e
4ta compile vul chilo (GestureDescription banano, callback type, node bounds,
abstract method nai) — Bro check kore fix koreche. Final check Bro-r.

## Reference theke ja bujhlam (code copy na)

Sudhu kajer dharona: accessibility service diye screen pora, gesture diye
tap/swipe/long press, type, back/home. Oder naam/package/file kichui neya hoi
nai — check: notun code-e purono naam 0. Amader naam BroKotha, package
com.brokotha.core, nijer design, nijer comment. Tai ei ongsho-te licence
credit lagbe na. Puro app credit-mukto hote hole baki ongsho-o evabe bodlate
hobe, ek part-e hobe na — shotty kotha.

## Amader advance / notun

- Bangla-first: prottek action-er Bangla bornona, safety gate Bangla+English
  word-e (pathao/taka/muche/confirm), password/OTP type user ha bolleo BLOCK.
- Screen summary AI-r jonno number-diye sajano ("3 number button"), password
  mask, 6000 char cap — low data.
- Screen fingerprint: kajer pore screen bodleche kina hash diye check.
- Gesture planner: screen size onujayi swipe hisab, baire point-e error,
  seed-diye human-like halka variation (test-e same result).
- Low-RAM cap: screen tree depth 40, node 300 — Vivo Y21-r jonno.

## Test / build check

- Machine-e Java/Kotlin compiler nai, tai compile run hoi nai — pass boli nai.
- Ja check hoiche: brace/paren balance sob file-e thik, purono naam nai,
  API naam test file-er sathe milano, Claude-er 4 vul fix.
- CoreSelfTest.kt-te 12 check ready (safety 5, screen 4, gesture 3) —
  GitHub Actions ba Android project-e bosale run hobe.

## Skills applied

- ponytail: lean code, extra abstraction nai, pure Kotlin core alada.
- egm-review: plan-e risk check section, Vivo service-kill + banking gate.
- kotlin: idiomatic data class/sealed interface, null safety.

## Baki kaj (porer part)

1. Android project skeleton: manifest, accessibility service XML, permission
   screen — GitHub Actions-e compile proof.
2. Agent loop: screen pora → AI decision → action → step check.
3. Bangla command parser + routine memory/replay nijer code-e.
4. Server key connect (Base44/Lovable) + login/trial nijer code-e.
5. UI/mach interface nijer code-e, tarpor Boss phone test + verdict.
6. Sob pass hole purono app bad diye BroKotha APK — Boss approve chara na.
