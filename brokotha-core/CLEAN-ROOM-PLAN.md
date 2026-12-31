# BroKotha Core — Clean-Room Plan

**Boss order (2026-12-31):** Bangla Voice Agent-er base kaj (tap, swipe, screen pora ityadi)
onno karo MIT code copy na kore, sudhu kaj/behavior bujhe amader nijer code likhte hobe,
jate licence credit na lage. Advance + notun jinish add hobe, kharap quality hobe na.

**Ei plan sudhu behavior list theke banano.** Oder code pora hoi nai, copy hobe na.

---

## 1. Clean-Room Niyom (sobsomoy manbo)

1. **Behavior theke design, code theke na.** "Tap korte pare, screen porte pare" — ei
   kaj-gulo jana ache; kivabe likhbo seta amader nijer design.
2. **Naam alada:** Amader naam `BroKotha`, package `com.brokotha.agent`. Class/function-er
   naam oder naam-er moto hobe na (jemon `ScreenReaderService` na, amader `ChokhService`
   ba `DrishtiBridge` type nijer naam).
3. **API shape alada:** Amader internal command format nijer (Section 4 dekho). Oder
   JSON/protocol shape copy hobe na.
4. **Comment + doc nijer bhashay:** Sob comment amader lekha, Roman Bangla/English mix.
   Oder comment, README line, UI text — kichui copy na.
5. **File structure nijer:** Folder/module vag amader plan moto (Section 3), oder
   project layout follow na.
6. **Public Android API-i vitti:** AccessibilityService, GestureDescription,
   AccessibilityNodeInfo — egulo Google-er public API, sobai use korte pare.
   Kajer dhoron mile geleo implementation amader.
7. **Son-deho hole:** Kono ongsho niye mone hole "eta oder moto hoye gelo" — sei ongsho
   notun kore onno vabe likhbo, review-te dhora porbe (Section 8).

---

## 2. Behavior List (ki ki kaj lagbe)

| # | Kaj | Details |
|---|-----|---------|
| B1 | Accessibility service | User permission diye chalu, bondho hole jana jay |
| B2 | Tap | Screen-er nirdisto jaygay / text-er upore tap |
| B3 | Swipe / scroll | Upore-niche, dane-bame swipe |
| B4 | Long press | Dhore rakha |
| B5 | Screen text pora | Screen-e ki lekha ache, button/list item soho |
| B6 | Type kora | Input box-e text lekha |
| B7 | Back / Home | System navigation |
| B8 | Safety yes-gate | Send / Pay / Delete type kajer age user-er "ha" lagbe |
| B9 | Password/OTP block | Password field, OTP screen-e kaj bondho, text pora na |
| B10 | Routine replay | Ekbar sekha kaj abar chalano (jemon: "ma-ke call") |
| B11 | Step check | Prottek step-er pore screen miliye dekha, vul hole thama |
| B12 | Low-data text-first | Screenshot na pathiye text diye kaj, data kom lage |

---

## 3. Phase Vag + File List

### Phase 0 — Skeleton + Permission (vitti)
Goal: App khule, accessibility permission ney, service chalu/bondho bujhte pare.

Files:
- `app/src/main/java/com/brokotha/agent/MainActivity.kt` — home screen, permission button
- `app/src/main/java/com/brokotha/agent/drishti/DrishtiBridge.kt` — AccessibilityService (amader naam)
- `app/src/main/res/xml/drishti_config.xml` — accessibility config
- `app/src/main/AndroidManifest.xml` — service declaration
- `app/src/main/java/com/brokotha/agent/Obostha.kt` — service on/off state

Test: Vivo Y21-e install, permission on/off, app-e status thik dekhay kina.
Risk: Play Protect warning (Section 7).

### Phase 1 — Screen Pora (B5, B12)
Goal: Screen-er text tree pora, choto kore sajano, password field bad diye.

Files:
- `drishti/PordaPathok.kt` — node tree ghure text/button/list ber kore
- `drishti/PordaSajano.kt` — text choto/porishkar kore (duplicate bad, limit)
- `nirapotta/GoponChena.kt` — password/OTP field chinhe bad dey (B9-er prothom ongsho)

Test: WhatsApp, Settings, dialer screen pore text thik ashe kina; password field-er
text ashe na kina verify.
Risk: Kichu app node tree dey na (WebView/game) — tokhon "pora jay nai" bolbe, vul bolbe na.

### Phase 2 — Haat: Tap / Swipe / Long Press / Type / Back-Home (B2, B3, B4, B6, B7)
Goal: Command pele gesture kore, type kore, back/home jay.

Files:
- `haat/HaatChalok.kt` — tap, long press, swipe (GestureDescription diye)
- `haat/LekhaBosano.kt` — input field-e text bosano
- `haat/Navigation.kt` — back, home, recents
- `haat/JaygaKhonja.kt` — text dhore element-er jayga (bounds) ber kore

Test: Settings-e tap/swipe, note app-e type, back/home — prottekta 10 bar kore,
koybar success count.
Risk: Gesture timing device-vhede alada; Vivo-r animation speed-e miss hote pare.

### Phase 3 — Matha: Command Buja + Step Check (B11)
Goal: Bangla command theke step plan, prottek step-er pore screen check.

Files:
- `matha/HukumBuja.kt` — Bangla kotha → step list (amader nijer format, Section 4)
- `matha/KajChalok.kt` — step ek ek kore chalano, majhe screen check
- `matha/VulDhora.kt` — expected text na mille thama + user-ke jana

Test: "Settings kholo, Wi-Fi te jao" type 2-3 step kaj; majhe screen bodle dile thame kina.
Risk: Screen bodle gele vul jaygay tap — step check chara chalano jabe na.

### Phase 4 — Safety Gate (B8, B9 full)
Goal: Send/Pay/Delete age user-er ha; password/OTP screen-e full stop.

Files:
- `nirapotta/HaGate.kt` — risky kaj chinhe confirmation chay (voice + screen button)
- `nirapotta/RiskyKajList.kt` — send/pay/delete/transfer keyword list (Bangla + English)
- `nirapotta/GoponScreen.kt` — OTP/password screen chinle sob kaj bondho

Test: Message send-er age gate ashe kina; OTP screen-e gele thame kina; "na" bolle
kaj hoy na kina.
Risk: Keyword miss hole gate asbe na — tai risky app (banking/payment) list-e thakle
sob somoy gate.

### Phase 5 — Routine Memory + Replay (B10)
Goal: Sekha kaj save, ek kothay abar chalano.

Files:
- `smriti/RoutineKhata.kt` — routine save/load (local file, JSON amader format-e)
- `smriti/RoutineChalano.kt` — replay + step check (Phase 3-er check reuse)
- `smriti/RoutineSikhano.kt` — user step bolle/korle routine banano

Test: Ekta routine baniye 5 bar replay, screen ektu bodle geleo check dhore kina.
Risk: App update-e button-er jayga bodle gele routine vangbe — text-dhore khonja
(B2) use korle kom vangbe, coordinate-dhore na.

### Phase 6 — Server Key + Login/Trial (advance, Section 6)
Goal: AI matha server theke, key app-e na; login + trial system.

Files:
- `server/ServerJogajog.kt` — amader server-e text pathano/uttor ana (text-first, B12)
- `server/Login.kt` — account login, token save (encrypted)
- `server/TrialHisab.kt` — trial din/count hisab, server theke verify

Test: Key app-er vitore nai verify (APK khule check); trial sesh hole thik moto thame;
offline hole local kaj (tap/screen pora) chole kina.
Risk: Server bondho hole AI matha bondho — local basic command offline cholbe emon design.

---

## 4. Amader Nijer Command Format (oder theke alada)

Step ekta simple nijer shape-e thakbe, jemon:

```text
KAJ: tap_text "Wi-Fi"
KAJ: swipe up
KAJ: type "Assalamu alaikum"
KAJ: back
CHECK: screen-e "Wi-Fi" ache kina
GATE: send — user-er ha lagbe
```

- Prottek step-e `CHECK` thakbe (B11), risky step-e `GATE` (B8).
- Format amader banano, oder protocol-er sathe milano hobe na.

---

## 5. Low-Data Text-First Design (B12)

- Screenshot server-e pathano hobe na (data + privacy dui-i bache).
- Screen-er sajano text (Phase 1) sudhu pathano hobe, choto size-e.
- Ek kaj-e koybar server call hobe limit thakbe; routine replay-te server lagbe na
  (local, Phase 5) — data pray zero.

---

## 6. Advance + Notun Jinish (amader alada value)

1. **Bangla-first:** Command Bangla (Roman + Bangla script dui-i), uttor Bangla,
   UI Bangla. English pore.
2. **Routine memory:** "Prottek din sokale..." type sekha kaj, ek kothay replay (B10).
3. **Server key:** AI key app-e thakbe na, amader server-e thakbe — key churi hobe na,
   app free-te dileo khoroch control-e thakbe.
4. **Login/trial:** Account login, trial period, pore paid — server theke verify,
   phone bodlaleo account thakbe.
5. **Safety gate Bangla-te:** "Pathiye dibo? Ha bolen" — boyosko user-o bujhbe.
6. **Low-data mode:** Gramer slow net-eo text-first bole cholbe.

Quality rule: Advance mane ordhek kaj na — prottek phase test pass na hole porer
phase na. Kharap quality ship hobe na.

---

## 7. Risk List

| Risk | Details | Komano |
|------|---------|--------|
| Play Protect | Accessibility app-e warning/block aste pare, sideload-e beshi | Clear Bangla guide: ken permission lage, kivabe on kore; pore Play Store policy mene declaration |
| Android version | Purono Android-e gesture/node API kom; notun-e restriction beshi | Min version thik kore test; version onujayi fallback |
| Vivo Y21 low RAM | Background-e service mere felte pare (Vivo battery saver) | Halka service, battery-optimization off korar guide, service restart check |
| App node dey na | WebView/game/banking app screen porte dey na | "Pora jay nai" sotti bolbe, andaje tap na |
| Vul tap | Screen bodle gele vul jaygay tap | Step check (B11) + gate (B8) chara risky kaj na |
| OTP/password leak | Gopon text pore felle boro khoti | B9: field bad + screen-e full stop, log-eo na |
| Server khoroch | Beshi call-e bill barbe | Text-first, call limit, routine local replay |
| Licence son-deho | Keu bolte pare copy | Clean-room niyom (Section 1) + ei plan-i proman: behavior theke banano |

---

## 8. egm-review Style Risk Check

Plan review kore ja ja dhora porlo (build-er age fix):

1. **Gate miss risk:** Keyword list diye risky kaj dhora 100% na. Fix: banking/payment
   app list-e thakle sob kaj-ei gate. Phase 4-e eta must.
2. **Step check na thakle vul tap:** Phase 2 (haat) age, Phase 3 (check) pore — majher
   somoy haat eka chalano jabe na user-er phone-e, sudhu test device-e.
3. **Vivo service kill:** Phase 0-tei battery saver test na korle pore sob phase
   atke jabe. Tai Phase 0 test-e "1 ghonta pore service beche ache kina" add.
4. **OTP screen chena:** Sudhu field type diye hobe na, kichu app normal field-e OTP
   ney. Fix: screen text-e "OTP/code" thakleo stop (Phase 4).
5. **Routine vanga:** Coordinate save korle app update-e vangbe. Fix: text-dhore
   routine (Phase 5-e bola ache), coordinate sudhu fallback.
6. **Server na thakle app mora:** Phase 6 design-e offline basic command rakha must,
   na hole net na thakle user app fele dibe.
7. **Clean-room proman:** Ei plan file + nijer naam/format — pore keu prosno korle
   dekhano jabe kaj behavior theke, code theke na.

Review verdict: Plan cholbe, tobe Phase 0-te Vivo service-kill test ar Phase 4-e
banking-app gate — ei 2ta bad dewa jabe na.

---

## 9. Kajer Order (summary)

Phase 0 → 1 → 2 → 3 → 4 → 5 → 6. Prottek phase: code → Vivo Y21 test → count
report (koybar success / koybar fail) → boss verdict → porer phase.
Preview/test chara "hoye geche" bola hobe na.
