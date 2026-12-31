# Voxa Intro Restore Audit — Prothom Version Look

Tarikh: 2027-01-01
Scope: sudhu audit/report. Ei file-e kono code edit kora hoy nai.
Boss-er order: notun colorful 3.5-minute intro design na — prothom version-er moto
mach, kalo/dark background, majhe mach, sada lekha, sada pill button, minimal.

Pora file:
- `joyride-multi/app/src/main/java/inc/fun/joyride/art/SetupViews.kt` (`WelcomeView`, `pill()`, `title()`, `label()`)
- `joyride-multi/app/src/main/res/values/styles.xml` (`App` theme) + `art/SetupTokens.java`
- `brokotha-core/src/main/kotlin/com/brokotha/core/IntroActivity.kt` (notun intro)
- `brokotha-core/src/main/kotlin/com/brokotha/core/MainActivity.kt` (intro-r pore je screen ashe)
- `brokotha-core/src/main/res/values/themes.xml` (`Theme.BroKotha`), `FishView.kt` (mach-er rong)

---

## 1. Prothom look — exact spec (WelcomeView)

### 1.1 Background / theme
- Puro **kalo `#000000`** — `App` theme-er `windowBackground #000000`.
  WelcomeView nije kono background set kore na, gradient-o nai, card-o nai.
- Status/navigation bar dark (light-bar flag false), tai bar-er icon sada.
- Font: system `sans`. Kono decorative font nai.
- Ekmatro accent rong: tear-dot nil `#007AFF` (`SetupTokens.COLOR_TEAR_DOT`),
  sudhu chhoto dot + description-er highlight shobdo-te glow hishebe.
  Baki puro screen kalo-sada-grey.

### 1.2 Rong palette (exact)
| Kaj | Rong |
|---|---|
| Background | `#000000` (pure black) |
| Prodhan lekha `ink` | `#E6E6E6` (norom sada, pure white na) |
| Halka lekha `muted` | `#A1A1A6` (grey) |
| Primary button background | `#FFFFFF` (pure white) |
| Primary button lekha | `#000000` (kalo) |
| Secondary button background | `#262626` (dark grey), lekha `#E6E6E6` |
| Accent (khub kom) | `#007AFF` (nil dot/glow) |

### 1.3 Layout (upor theke niche)
1. **Stage** (screen-er beshir bhag, weight 1, kompokkhe 180dp):
   - Mach/art **majhe (centered)**, lekhar **upore**.
   - Art-er size: `min(179dp, screen-width/2, lekha porjonto jayga)` — boro na,
     screen jure chorano na. X position exact center.
   - Art-er niche gap: `min(stage-height/10, 37dp)`.
   - Lekha block pray screen-er majh borabor boshe (greeting line-height dhore center hisab).
2. **Lekha block** (center-aligned, dui pashe 20dp padding):
   - Greeting: `"হাই, আমি Joy।"` — 24sp, weight 500, `#E6E6E6`,
     letter-spacing −0.008, line-spacing +2dp, font-padding off.
   - Greeting-er 24dp niche description — etao 24sp / weight 500 / `#E6E6E6`,
     sudhu sesh ongsho (`"really, really fast."`) nil `#007AFF` theke
     38% porjonto sadar dike breathing glow kore (1600ms reverse pulse + halka shadow).
   - Mane: **matro 2 tukro lekha**, dutoi boro, dutoi sada, majhe sajano.
3. **Footer** (dui pashe 30dp, niche 24dp padding — `setPagePadding`):
   - Reveal-er age hint: `"নীল ডটটা টানো — না টানলেও নিজে খুলবে"`,
     15sp, weight 500, `#A1A1A6`, center, min-height 48dp.
   - Reveal hole hint gayeb, tar jaygay **ekta matro button** full-width.

### 1.4 Button — sada pill (exact `pill()`)
- Background pure white `#FFFFFF`, lekha kalo `#000000`.
- **Corner radius 100dp** — puropuri gol pill, halka rounded rectangle na.
- Min-height **60dp**, full-width (MATCH_PARENT), padding 16dp pashe / 12dp upore-niche.
- Lekha 17sp, weight 600, all-caps off, center.
- Lekha: `"পরের ধাপ"`.
- Chap dile: scale 0.97 + alpha 0.85 (80ms), chharle overshoot diye fire ashe (200ms).
- Secondary variant (setup screen-e): background `#262626`, lekha `#E6E6E6`, baki sob ek.

### 1.5 Minimal bhab-ta kotha theke ashe
- Top bar nai, scene number nai, progress bar nai, emoji nai, card/border/shadow nai.
- Screen-e mot jinish: **1 mach/art + 2 line lekha + 1 sada pill button** (age hint).
- Reveal: greeting → description → button, protita 420ms fade (`REVEAL_MS`).
  Boss patch onujayi drag na korleo 1.8s / 3.2s-e nije egoy, **5 second-e button
  jor kore ashe** — mane prothom experience-ta chhoto, atke thaka na.
- Stage-e tap korleo egono jay (ready hole next).

### 1.6 Mach niye sotorkota
Prothom WelcomeView-r art holo SkyView (Joy/cursor pouch animation), FishView na.
Voxa-te mach-i thakbe — kintu **boshanor dhoron** prothom-tar moto hote hobe:
majhe, lekhar upore, simito size-e. FishView-r nijer rong (komla shorir
`rgb(255,150,60)`, halka pet `rgb(255,205,140)`, pakhna `rgb(230,90,40)`,
teal dag `rgb(20,140,150)`) kalo background-e ekmatro rongin jinish hobe —
setai thik, mach-tai screen-er pran, background na.

---

## 2. Notun intro (IntroActivity) — prothom look theke kothay kothay sore geche

### 2.1 Background: 14-ta alada rongin gradient
Proti scene-e top→bottom gradient, 600ms transition diye bodlay. Rong gulo:
nil `rgb(8,90,130)→(10,45,85)`, teal `(0,120,110)→(6,60,75)`,
nil `(20,110,160)→(15,55,110)`, beguni `(70,60,160)→(35,30,95)`,
beguni `(110,45,150)→(55,25,95)`, golapi `(165,60,110)→(90,30,75)`,
komla `(185,85,35)→(105,45,30)`, holud-badami `(150,105,20)→(85,60,15)`,
sobuj `(25,130,80)→(12,70,55)`, lal `(180,40,45)→(95,20,35)`,
nil `(45,85,175)→(25,45,105)`, beguni `(60,60,130)→(30,30,75)`,
teal `(0,140,140)→(8,75,85)`, komla-lal `(230,120,30)→(150,55,60)`.
→ Prothom look-e background kokhono bodlay na, kalo-i thake.

### 2.2 Uporer sari (prothom-e chhiloi na)
- Baame scene number `"দৃশ্য ১ / ১৪"` — 15sp **bold**, alpha-220 sada.
- Dane **boro komla Skip button** `"বাদ দাও ⏭"` — 150×56dp, radius 28dp,
  background `argb(235,230,90,40)`, sada 2dp stroke, 18sp bold sada lekha.
  Screen-er sobcheye chokhe-pora jinish ekhon ei komla button, mach na.

### 2.3 Mach-er obosthan
- FishView full-width (MATCH_PARENT) × 210dp, top row-r thik niche.
- Mach puro width jure shatar kate, seaweed + bubble shoho — majhe bosha
  hero na, uporer ekta band.
- Title/body tar niche, tai mach ar lekha ekshathe majher composition banay na.

### 2.4 Lekha
- Title 27sp **bold** pure white, protita title-e emoji (🐠🎙️🐟📱🧠🔁👀♿🛡️🛑🔑🔒💡🚀).
- Body 17sp, alpha-242 sada, line-spacing 1.25, lomba multi-paragraph,
  ScrollView-te (weight 1) — prothom-tar 2-line lekhar bodole ekhon
  pray ek page kore lekha proti scene-e.
- Root padding 20dp pashe / 16dp upore-niche (prothom: footer 30/24, lekha 20).

### 2.5 Progress + baki somoy (prothom-e chhiloi na)
- Horizontal ProgressBar 10dp unchu + niche 13sp alpha-215 lekha:
  `"আর বাকি ৩:৩০ মিনিট • চাইলে উপরের “বাদ দাও” চেপে এখনই শুরু করতে পারো"`.
- Mane screen-e sobsomoy "aro koto baki" chinta-ta dekhano hocche.

### 2.6 Nicher button sari
- Back `"◀ আগেরটা"`: translucent sada `argb(70,255,255,255)` + stroke,
  radius 24dp, height 54dp, weight 1.
- Next `"পরেরটা ▶"` / `"শুরু করি ▶"`: sada background kintu lekha
  `rgb(20,60,80)` (garo nil-teal), radius 24dp, height 54dp, weight 1.4.
- Prothom pill-er sathe parthokko: radius 100dp na (24dp), height 60dp na (54dp),
  lekha kalo na (nil-teal), full-width ekta button na (dui button-er sari, majhe 16dp gap),
  press scale/overshoot animation nai.

### 2.7 MainActivity-r sathe somporko
Intro sesh hole MainActivity ashe, setao rongin: gradient
`rgb(6,24,48)→(8,52,74)→(10,84,92)`, mach 170dp full-width, "Voxa" 34sp bold sada,
tagline `rgb(170,215,225)`, account lekha holud `rgb(255,214,140)`,
status card translucent sada radius 14dp, button gulo teal `rgb(16,140,160)` /
sobuj `rgb(34,150,90)` / lal `rgb(200,40,40)` / nil `rgb(70,90,160)` /
komla `rgb(200,130,30)`, sob radius 16dp.
- Kintu `Theme.BroKotha` nijei dark: window `#121212`, lekha `#F5F5F5`,
  accent `#4FC3F7` — intro-r gradient-i theme-take override kore.
- Tai intro kalo korle MainActivity-te gele hothat teal gradient asbe.
  Eta alada siddhanto: boss sudhu intro-r kotha boleche; main screen ekhon
  bodlano ei audit-er scope-e na, kintu visual jump-ta Boss-ke janano uchit.
  Intro-ke main-er gradient-er sathe miliye rongin rakha jabena — order ulta.

---

## 3. Ki ki bodlate hobe (implementer-er checklist)

### 3.1 Background
- [ ] 14 scene-er `topColor/bottomColor` gradient bad. Root background
      **ekta sthir kalo `#000000`** (prothom exact), scene bodlaleo bodlabe na.
      Gradient TransitionDrawable-o lagbe na.
- [ ] Status/navigation bar kalo rakha (theme ekhon `#121212`; root `#000000`
      hole bar-eo `#000000` na dile halka band dekhabe — intro-te set kore dite hobe).

### 3.2 Layout — mach majhe
- [ ] Top row (scene number + komla skip) sorano / shanto kora (3.4 dekho).
- [ ] Mach stage-er majhe, lekhar upore: container centered, size simito
      (prothom map: ~179dp, beshi hole 204dp porjonto), niche 24–37dp gap,
      tarpor title, tarpor body, sob center-aligned.
- [ ] **Sotorkota:** sudhu FishView-ke center-e bosalei mach majhe asbe na —
      FishView nijer puro width jure shatar kate (`cx` margin theke margin).
      Tai hoy FishView-r width simito kore center-e rakhte hobe (jemom ~280dp
      chaora × ~179dp unchu box), noy FishView-te "center mode" lagbe jekhane
      mach majher elakay-i ghore. Konta, implementer thik korbe; audit-er
      dabi sudhu: mach jeno screen-er majhe thake, prante prante na jay.
- [ ] Root/footer padding prothom map-e: pashe 30dp, niche 24dp;
      lekha block-e pashe 20dp.

### 3.3 Lekha
- [ ] Title: emoji bad, 24sp, weight 500 (bold na), rong `#E6E6E6`,
      letter-spacing −0.008, center.
- [ ] Body: lomba paragraph kalo screen-e bhari lagbe. Dui poth:
      (a) body chhoto kore 2–4 line-e ana (prothom bhab-er kachakachi), ba
      (b) body rekhe 17sp kintu rong `#A1A1A6` (muted) + line-spacing 1.25,
      jate title-tai prodhan thake. (a) beshi minimal; Boss-er siddhanto lagbe
      karon body-te tothyo ache (accessibility, STOP, privacy ityadi).
- [ ] Scene bodlale sudhu lekha 420ms fade (prothom `REVEAL_MS` map);
      ekhonkar 450ms fade kachakachi-i ache, rekhe dileo chole.

### 3.4 Button — sada pill ferano
- [ ] Next/Start: **sada pill exact prothom map-e** — background `#FFFFFF`,
      lekha `#000000`, radius 100dp, min-height 60dp, 17sp weight 600,
      full-width, footer-e (30dp pashe / 24dp niche).
      Lekha `"পরের ধাপ"` ba sesh scene-e `"শুরু করি"` (emoji/▶ chara).
- [ ] Skip: komla boro button bad. Shanto rup: upore dane chhoto muted
      text-button `"বাদ দাও"` 15sp `#A1A1A6`, ba secondary pill `#262626`
      background + `#E6E6E6` lekha. Kintu skip jeno ek chap-e paowa jay —
      lukano jabena (3.5 minute atke thakar bhoy-i Boss-er apotti).
- [ ] Back: secondary pill `#262626`/`#E6E6E6` ba muted text-button.
      Sajano prostab: niche full-width sada pill (Next), tar upore ek sari-te
      baame Back, dane Skip — dutoi muted text, 48dp touch height.
      (Bikalpo: Back+Next dui pill pasapashi, dutoi 60dp/radius 100dp —
      kintu prothom look-e button chhilo ektai, tai prothom prostab-tai kachakachi.)
- [ ] Press feedback: scale 0.97 + alpha 0.85, chharle overshoot (prothom `pill()` map).
- [ ] Scene number: rakhle 13–15sp muted `#A1A1A6`, bold na, upore baame/center-e.
- [ ] Progress bar + "baki somoy" lekha: bad deowa-i minimal. Rakhtei hole
      2–3dp patla track `#262626`, fill sada, ar baki-somoy lekha bad
      (scene number-i jothesto).

### 3.5 Ja bodlabe na (function thakbe)
- 14 scene / proti scene 15s / mot 210s timer, auto-advance, Back/Next-e
  scene timer restart, `intro_seen` prefs, skip-e soja MainActivity,
  sesh scene-e mach `excited`, tap sound, intro music — egulo design na,
  egulo thakbe jodi Boss onno order na dey.

### 3.6 Boss-er siddhanto lagbe — somoy/scope
"Prothom version moto" bolte duto jinis bojha jete pare:
1. **Sudhu look** kalo/minimal, kintu 14 scene × 15s = 3.5 minute-i thakbe
   (uporer checklist-ei hoye jabe), ba
2. **Puro experience** prothom-tar moto: ek screen, mach + 2 line lekha +
   sada pill, ~5 second-e button, ek chap-e sesh.
WelcomeView-r asol achoron 2 number-ta (5s-e force reveal). Boss "3.5min intro
design chai na" boleche — design shobdo-ta ache, tai 1 number dhore egono
nirapod, kintu implement korar age Boss-ke ekbar jiggesh kore newa uchit
scene/somoy kombe kina. Body chhoto kora (3.3a) niyew eki proshno.

---

## 4. Ek line-e sar
Prothom look = kalo `#000000` + majhe mach + `#E6E6E6` boro sada lekha +
full-width sada pill (radius 100dp, 60dp, kalo lekha) + ar kichu na.
Notun intro-te gradient, komla skip, emoji title, progress/baki-somoy,
24dp-radius button — sob soriye oi ek composition-e firlei Boss-er chawa look asbe;
mach-tai hobe ekmatro rongin jinish.
