# Voxa GL3D — QA Checklist (Vivo Y21 Phone Test Gate)

**Uddessho:** Voxa-r GL3D intro/home experience Vivo Y21-e shotti kore cholche kina,
seta chokh-kan-haat diye mepe PASS/FAIL deya. Code compile hoiche ba preview
valo dekhacche — egulo PASS na. **Phone-e pass na hole gate pass na.**

**Niyom:**
- Prottek test-e **Expected / Pass / Fail** age theke lekha ache. Test cholar
  somoy nijer moto kore pass deya jabe na.
- Ekta test **3 bar** chalate hobe (jekhane onno songkhya lekha nai). 3 bar-er
  moddhe 1 bar fail manei oi test **FAIL** — "majhe majhe hoy" bole pass na.
- Ja mapa jay na (toggle nai, tool nai) seta **BLOCKED** likhte hobe, PASS na.
- Screen recording ba screenshot chara visual fail/pass-er proman hobe na.

---

## 0. Test Shurur Age — Setup Record

Test shurur age niche-r table puron koro. Ekta ghor khali thakle test shuru na.

| Jinish | Likhte hobe |
|---|---|
| APK version / build number | |
| APK file size (MB) | |
| Install date + time | |
| Phone | Vivo Y21 |
| Android version (Settings → About phone) | |
| RAM / storage free (Settings → Storage) | |
| Battery % shurute | |
| Charger lagano kina | Na (battery test-er jonno khule rakho) |
| Brightness | 50% fixed, auto-brightness OFF |
| Volume | Media volume 50% (sound test-e alada bola ache) |
| Network | Wi-Fi ON / OFF — konta, likho |
| Tester-er naam | |
| Test date | |

**Setup step:**
1. Phone restart dao. Restart-er por 2 minute opekkha koro.
2. Background-e chola boro app (game, camera, browser) sob bondho koro.
3. Voxa app data clear koro (Settings → Apps → Voxa → Storage → Clear data),
   jate intro prothom theke ashe. **Note:** data clear korle login/trial state
   muche jete pare — seta test-er ongsho hole age likhe rakho.
4. Screen recording chalu koro (quick settings theke). Prottek section-e
   alada recording, file-er naam: `voxa-qa-<section>-<try>.mp4`
5. Stopwatch haate rakho (onno phone ba ghori). Ek phone-ei stopwatch
   chalale app background-e jabe — somoy mapa vul hobe.

**P0 blocker (ekta holei puro gate FAIL, baki test thamiye age fix):**
crash, kalo screen (black screen) 2 second-er beshi, Skip kaj na kora,
Start puck chaple kichu na howa, background theke fire character hariye
jawa, TalkBack-e atke jawa (ber howar poth nai).

---

## 1. Packet Tear — Drag Diye Khola + Auto Khola

### 1A. Drag diye tear

**Step:**
1. App kholo. Packet screen ashle 3 second kichu chhube na — packet sthir
   ache kina dekho.
2. Angul packet-er tear line / handle-er upor rekhe **aste aste** (pray
   2 second dhore) dan dike ba design onujayi nirdishto dike tano.
3. Tana-r somoy kheyal koro: tear line angul-er pichone pichone khulche
   kina, foil/kinara chhire asche kina, sound hocche kina.
4. Puro tene chhere dao. Character ber hoy kina dekho.
5. App data clear kore abar kholo. Ebar **druto** (0.3 second-er moddhe)
   ek tana diye kholo.
6. Abar data clear kore kholo. Ebar **ordhek** (pray 30% poth) tene
   chhere dao.
7. Abar kholo. Ebar **vul dike** (ulto dike / upor-nich) tano.
8. Abar kholo. Ebar packet-er **baire** faka jaygay tano.
9. Abar kholo. Dui angul diye ekshathe tano (multi-touch).

**PASS jodi:**
- Aste tana ar druto tana — duitotei tear angul-er shathe shathe egoy,
  angul chharar agei packet khule jay ba chharar shathe shathe baki-ta
  nije khule character ber hoy.
- Tear-er goti angul-er gotir shathe mile — angul theme gele tear-o theme,
  angul egole tear egoy. (Angul chhara-i animation cholte thakle seta
  drag na, seta button — FAIL.)
- Ordhek tene chharle packet hoy puro khule jay, noy mosrin vabe ager
  jaygay fire jay. **Majhkhane atke thaka, ordhek-chhera obosthay jhule
  thaka = FAIL.**
- Vul dike tana ba baire tana-te packet khule na, crash-o kore na.
- Dui angul-e tana-te packet laf dey na, ulta-palta ghore na.
- Tear sound tana-r shathe shuru hoy, chharle theme ba shesh hoy —
  sound age shesh hoye tear pore howa, ba ulta-ta, FAIL.
- Character ber howar por packet-er tukra screen-e pore thake na.

**FAIL jodi:** tear angul theke pichiye thake (lag bujha jay), tear line
kete kete (step-step) egoy, packet khulte 2 bar tana lage, ordhek obosthay
atke jay, ba jekono try-te crash/kalo screen hoy.

**Mapo:** 3 bar aste + 3 bar druto tana — 6 bar-er 6 bar-i khulte hobe.
Recording-e tear shuru theke character puropuri ber howa porjonto somoy
likho: `____ second`.

### 1B. Auto tear (na tanle nije khola)

**Step:**
1. Data clear kore app kholo. Packet screen-e **kichui chhube na**.
2. Stopwatch chalu koro packet dekha deyar muhurto theke.
3. Packet nije nije khula shuru kore kina, korle koto second-e, dekho.
4. Character ber howa porjonto opekkha koro. Mot somoy likho.
5. Mot 3 bar koro.

**PASS jodi:**
- Design-e auto-kholar somoy jodi thik kora thake (jemon 5 second por),
  prottek bar sei somoy-er ±1 second-er moddhe khula shuru hoy.
- Auto kholar somoy tear animation drag-er motoi mosrin, sound shoho.
- Auto khola shuru howar por angul diye chhule animation venge jay na,
  double khole na, character duibar ber hoy na.

**FAIL jodi:** 15 second-eo packet na khole ar screen-e "tano" bojhanor
kono ingit (arrow, lekha, norachora) na thake — user bujhbe na ki korte
hobe. Ba auto khola prottek bar alada alada somoye hoy (ekbar 3s, ekbar
12s) bina karone.

**Note:** Auto-kholar nirdishto somoy design-e thik kora na thakle age
seta thik kore ei checklist-e likho: `Auto tear somoy: ____ second`.
Somoy thik na kore ei test PASS deya jabe na — **BLOCKED**.

---

## 2. Character — Blink (Chokh Pitpit) + Breathing (Shash)

**Step:**
1. Intro shesh kore ba Skip kore character screen-e asho.
2. Character-ke 60 second ekdom na chhuye takiye dekho. Screen recording
   chalu rakho.
3. Recording dekhe blink gono: 60 second-e koto bar chokh bondho holo.
4. Breathing dekho: buk/shorir halka otha-nama ba boro-chhoto hocche kina.
   Ekta puro shash-chokro (otha + nama) koto second, stopwatch-e mapo,
   5 bar.
5. Character-er dike takiye thaka obosthay ekta voice command dao ba
   Start chapo — shonar somoy chokh/mukh bodlay kina dekho.
6. 5 minute character screen khula rekhe dao, majhe majhe takao.

**PASS jodi:**
- Blink 60 second-e **10–25 bar**-er moddhe hoy. (0 bar = murti, FAIL.
  40+ bar = oshustho lagbe, FAIL.)
- Dui chokh ekshathe bondho hoy, ekshathe khole. Ek chokh age, ek chokh
  pore = FAIL.
- Blink mosrin: chokh bondho-howar majher frame dekha jay. Ek frame-e
  khula, porer frame-e bondho, abar khula — emon laf (pop) hole FAIL.
- Blink-er majher biroti soman na — majhe majhe porpor 2 bar, majhe lomba
  biroti, emon hole jibonto lage. Ghori-r kata-r moto thik proti 3.0
  second-e blink hole robot lagbe — FAIL na, kintu note likhte hobe.
- Breathing chokro **3–5 second**-er moddhe, 5 bar maplei pray eki somoy.
- Breathing halka: mon diye takale bujha jay, kintu character fule
  othe na, matha dole na, paa matir niche dube jay na.
- 5 minute por-o blink/breathing cholche, theme jay ni, goti bere/kome
  jay ni.

**FAIL jodi:** blink nai, breathing nai, character kape (jitter), chokh
ordhek bondho obosthay atke jay, ba shorir-er ongsho alada hoye jay
(gola theke matha sore jawa type).

**Mapo:** Blink/min: `____` | Breathing chokro: `____ s, ____ s, ____ s,
____ s, ____ s`

---

## 3. Start Puck — Chap Deya

**Step:**
1. Start puck (boro nil gol button) screen-e ashle, majhkhane ekbar chapo.
   Chap deyar muhurto theke "shunchi" obostha (dheu/animation/lekha)
   asha porjonto somoy kheyal koro.
2. Puck-er **kinaray** (ekdom dhare) chapo.
3. Puck-er **baire**, kintu kache (1 cm dure) chapo.
4. Puck **druto porpor 5 bar** chapo (double-tap shoho).
5. Puck **chepe dhore rakho** 3 second, tarpor chharo.
6. Intro/packet animation cholar **majhkhane** puck jekhane ashar kotha
   sekhane chapo.
7. Chap deyar somoy puck chhoto hoy / rong bodlay / sound hoy kina dekho.
   Phone kapche kina (haptic) kheyal koro.

**PASS jodi:**
- Majhkhane chap dile **0.5 second-er moddhe** puck-er protikriya dekha
  jay (chhoto howa, rong, dheu, ba sound) — chap kheye chup kore thaka
  FAIL.
- "Shunchi" obostha **1 second-er moddhe** porishkar bujha jay.
- Kinaray chapleo kaj kore. Baire chaple kaj kore na (vul chap-e shuru
  howa FAIL).
- Porpor 5 chap-e app **ekbar-i** shuru hoy — 5 bar shuru, 5 ta sound
  ekshathe, ba crash = FAIL.
- Chepe dhore rakhle puck atke jay na; chharle hoy shuru hoy, noy ager
  obosthay fire — jhule thaka FAIL.
- Animation-er majhe chap dile hoy chap kaj kore na (animation shesh
  hole puck ashe), noy kaj kore — kintu ordhek obosthay atke jawa ba
  crash FAIL.
- Chap-er sound ar drishyo ekshathe hoy (sound age/pore 0.2 second-er
  beshi tofat hole FAIL).

**FAIL jodi:** chap bujha jay na, 2 bar chap lage, double chap-e double
shuru hoy, ba puck chaple character/screen laf dey.

**Mapo:** Chap → protikriya: `____ s` | Chap → shunchi obostha: `____ s`
(3 bar mepe gar likho)

---

## 4. Sound — Premium Shonay Kina

**Setup:** Age phone speaker-e, pore headphone/earphone-e eki test.
Media volume 50%-e rekhe shuru, pore 100%-e ekbar.

**Step:**
1. Packet tear-er sound shono (drag + auto, duitai).
2. Character ber howar sound shono.
3. Start puck chap-er sound shono.
4. Intro-r voice/music purota shono (Section 6-er shathe ekshathe hobe).
5. Volume 100% kore tear + Start sound abar shono.
6. Phone silent/vibrate mode-e rekhe app kholo, tear + Start chapo.
7. Do Not Disturb (DND) ON kore eki kaj koro.
8. Sound cholar majhkhane Home chapo, abar app-e firo (Section 8-er
   shatheo mile).
9. Ekta gaan onno app-e chaliye rekhe Voxa kholo — gaan theme jay,
   aste hoy (duck), na ekshathe bajte thake, dekho.

**PASS jodi:**
- Kono sound-e **khoskhos / crackle / fete jawa** nai, 100% volume-eo na.
- Sound gulo ek poribar-er mone hoy: tear, character, Start — eki
  man-er, eki jore. Ekta khub jore, ekta khub aste = FAIL.
- Loop sound thakle (background hum/music) loop-er jora bujha jay na —
  "click" ba kata shona gele FAIL.
- Sound ar drishyo mile: tear-er awaz tear-er shathe, Start-er awaz
  chap-er shathe. Age-pore hole FAIL.
- Intro voice porishkar bujha jay 50% volume-e, speaker-eo. Music
  voice-ke dheke dey na.
- Silent mode-e app jor kore sound bajay na (ba bajale seta design-er
  siddhanto kina likhe rakhte hobe — bina likhe bajle FAIL).
- Background theke fire ele sound **duibar ekshathe** baje na, atke
  thaka sound (ek note bajtei thaka) hoy na.
- Onno app-er gaan-er bepar-e achoron prottek bar eki: hoy theme, hoy
  aste hoy — ekbar theme ekbar na themle FAIL.

**FAIL jodi:** sosta beep-er moto shonay, sound kete kete ashe, echo
hoy, ba ek-i sound duibar baje.

**Note:** "Premium shonay kina" shesh bichar Boss-er kan-er. Tester sudhu
uporer map-gulo likhbe; Boss shune FAIL bolle ei section FAIL.

---

## 5. FPS / Gorom / Battery — 10 Minute-er Chapa

**Setup:** Charger khola, battery % likho, brightness 50%, phone haate
niye gorom kina bujhe nao (shuru-te thanda/thikthak thaka chai).

**Step:**
1. Battery % ar somoy likho: `Shuru: ____% , ____:____`
2. App khule intro purota chalao (Skip na kore, 3m30s).
3. Intro shesh hole character screen-e 5 minute rekhe dao. Majhe 3 bar
   Start chapo, 3 ta command dao.
4. Packet screen-e ferot jawa gele aro 2 bar tear koro.
5. Mot **10 minute** por battery % abar likho.
6. Phone-er pichon dik haat diye dekho: gorom kemon. Screen-e haat
   rekhe dekho.
7. Puro somoy animation mosrin chilo kina kheyal koro: tear, blink,
   breathing, puck — kothao kete kete (stutter) cholche kina.

**FPS mapa (joto-ta sombhob):**
- Phone-e FPS dekhanor upay thakle (developer options / GPUWatch type
  kichu thakle) chalu kore gar FPS likho.
- Na thakle screen recording 60fps-e kore pore frame gune ba chokhe
  dekhe stutter-er jayga-gulo somoy shoho likho.
- Computer theke ADB thakle: `adb shell dumpsys gfxinfo <package> framestats`
  — package naam build onujayi boshao. Janky frame % likho.

**PASS jodi:**
- Animation sadharonoto **mosrin** — tear/blink/breathing-e chokhe porar
  moto stutter nai. FPS mapte parle gar **50 FPS ba beshi**; majhe majhe
  1–2 frame-er dip cholbe, kintu tana kete chola FAIL.
- 10 minute-e battery khoroch **4% ba kom**. (Intro 3m30s + 5 min idle +
  command shoho.)
- Phone **halka gorom** hote pare, kintu haate dhore rakha koshto hoy
  emon gorom na. Screen gorom hoye angul-e tap lagle FAIL.
- Gorom howar por animation aste hoye jay na (thermal throttle): 10
  minute-er sheshe tear/blink shurur motoi mosrin.
- App nije theke bondho hoy na, "app not responding" ashe na.

**FAIL jodi:** battery 10 minute-e 6%-er beshi kome, phone beshi gorom
hoy, ba 5 minute por thekei animation kete kete chole.

**Mapo:** Battery: `____% → ____%` (10 min) | Gar FPS (mapte parle):
`____` | Gorom: `thanda / halka / beshi` | Stutter-er jayga: `________`

---

## 6. Intro — 3 Minute 30 Second + Skip

**Step:**
1. Data clear kore app kholo. Intro shuru howar muhurte stopwatch chalu.
2. Skip **na chepe** purota dekho. Shesh howar somoy likho.
3. Proti scene-e kheyal koro: scene bodlano mosrin kina, voice ar
   drishyo mile kina, lekha pora jay kina, mach (fish) kothao ache kina
   — **fish thakle sathe sathe FAIL, screenshot nao.**
4. Abar data clear kore kholo. Intro shurur **5 second-e** Skip chapo.
   Skip chap theke porer screen asha porjonto somoy mapo.
5. Abar kholo. Intro-r **majhkhane (pray 1m30s-e)** Skip chapo.
6. Abar kholo. Intro-r **shesh dike (pray 3m20s-e)** Skip chapo.
7. Skip chap deyar por voice/music theme jay kina shono.
8. Intro shesh/skip-er por app bondho kore abar kholo — intro abar
   ashe kina dekho.
9. Intro cholar majhe Back button chapo.
10. Intro cholar majhe phone lock kore 10 second por unlock koro.

**PASS jodi:**
- Puro intro **3m20s – 3m40s**-er moddhe shesh hoy (3m30s lokkho).
  Er beshi lomba hole FAIL.
- Skip button prothom thekei dekha jay, khujte hoy na. Chap dile
  **0.5 second-er moddhe** intro theme porer screen ashe — 5s, 1m30s,
  3m20s, tin jaygatei.
- Skip-er por intro-r voice/music **sathe sathe** theme. Porder screen-e
  intro-r awaz bajte thakle FAIL.
- Skip korar por packet/character/Start — jekhane jaoar kotha sekhanei
  jay, majhkhane atke na.
- Ditiyo bar app khulle intro abar puro ashe na (design onujayi: hoy
  ashe na, noy chhoto version). Proti bar 3m30s intro dekhte hole FAIL,
  jodi na design-e setai lekha thake.
- Back chaple hoy intro theme, noy app theke ber hoy — kalo screen ba
  atke jawa FAIL.
- Lock/unlock-er por intro hoy jekhane chilo sekhan theke chole, noy
  porishkar vabe abar shuru hoy — ordhek voice, kalo screen, double
  sound FAIL.
- Kono scene-e fish nai, ager interface-er look (packet → sada character
  → nil Start) bojay ache.

**FAIL jodi:** Skip kaj kore na, Skip chaple-o voice baje, intro 3m40s
periye jay, ba majhkhane atke jay.

**Mapo:** Puro intro: `____m ____s` | Skip response (3 jaygay):
`____ s / ____ s / ____ s`

---

## 7. OpenGL ES3 Fallback (ES3 Na Thakle ES2 Poth)

**Age bujho:** Vivo Y21-te ES3 chole, tai sudhu ei phone diye fallback
poth test hobe na. Fallback test korte hole hoy app-e debug toggle thakte
hobe (ES3 jor kore bondho kora), noy ES2-only phone/emulator lagbe.

**Step:**
1. App-e ES3 bondho korar debug/settings toggle ache kina khujo. Thakle
   bondho kore app puropuri bondho kore abar kholo.
2. Packet tear, character blink/breathing, Start puck — tin-tai chalao.
3. Drishyo ES3-r shathe miliye dekho: rong, alo, chhaya, mosrin vab.
4. Toggle na thakle: ES2-only device/emulator-e eki APK chaliye eki
   tin kaj koro.
5. Dui-tai na thakle ei section **BLOCKED** likho, karon shoho.

**PASS jodi:**
- ES2 potheo packet khole, character blink/breathing kore, Start kaj
  kore — kono kalo screen, ulta rong, ba hariye jawa ongsho nai.
- Drishyo ektu kom sundor hote pare, kintu **vanga** na: character-er
  gaa-e kalo dag, packet ordhek gayeb, lekha ulta — egulo FAIL.
- FPS ES2 potheo cholar moto (Section 5-er maper kachakachi, stutter
  chara).
- App crash kore na, "device not supported" bole ber kore dey na —
  jodi na setai design-er siddhanto hoy (hole likhe rakhte hobe).

**FAIL jodi:** ES2-te kalo screen, crash, ba character/packet gayeb.
**BLOCKED jodi:** toggle-o nai, ES2 device/emulator-o nai. BLOCKED
mane gate-e ei section-er pass dhora hobe na — Boss-ke janate hobe.

**Mapo:** Test-er poth: `debug toggle / ES2 device / emulator / BLOCKED`
| Fol: `PASS / FAIL / BLOCKED`

---

## 8. Context Loss — Background / Foreground

GL context hariye gele (app background-e gele, screen lock hole, onno
boro app memory nile) fire eshe drishyo abar toiri hote hoy. Ekhanei
kalo screen-er voy sobcheye beshi.

**Step (prottek-ta alada kore, character screen theke shuru):**
1. **Home chapo.** 30 second opekkha kore app-e firo.
2. **Home chapo.** 5 minute onno app (browser/video) chaliye firo.
3. **Screen lock** kore 1 minute por unlock kore app-e firo.
4. **Recent apps** theke onno app-e giye abar Voxa-te firo.
5. **Call ashar moto obostha:** onno phone theke call dao (ba call
   screen ano), call kete app-e firo.
6. **Split screen** (jodi phone-e chole): Voxa ordhek screen-e rekhe
   abar puro screen koro.
7. **Phone ghorano (rotate):** auto-rotate ON kore phone kata kore
   dhoro, abar soja koro.
8. **Memory chapa:** camera khule chhobi tolo, boro game/browser kholo,
   tarpor Voxa-te firo.
9. Packet tear-er **majhkhane** Home chepe fire asho.
10. Intro cholar **majhkhane** Home chepe fire asho.
11. Start chepe "shunchi" obosthay Home chepe fire asho.

**PASS jodi (prottek khetre):**
- Fire ashar **2 second-er moddhe** character/packet puropuri dekha jay.
  Kalo screen, sada screen, ba ordhek drishyo 2 second-er beshi thakle
  FAIL.
- Character blink/breathing abar shuru hoy — murti hoye theme thake na.
- Obostha mone thake: packet khola chilo to kholai thake, "shunchi"
  chilo to hoy shunchi thake noy porishkar vabe theme jay. Packet abar
  bondho hoye intro theke shuru hole FAIL (jodi na design-e lekha thake).
- Sound duibar baje na, atke thaka sound baje na, mic atke thake na
  (Start abar chaple kaj kore).
- Rotate/split-e drishyo vange na: character kata pore na, puck screen-er
  baire chole jay na.
- Kono khetrei crash na. Recent theke swipe kore app mere felle seta
  alada — tokhon notun kore khula-i savabik, seta FAIL na.

**FAIL jodi:** jekono ekta khetre kalo screen atke jay, character
hariye jay, ba app bondho hoye jay. Kon step-e holo likhe screenshot/
recording rakho.

**Mapo:** 11 ta step-er prottek-tay `PASS/FAIL` + fire ashte somoy
`____ s`.

---

## 9. Accessibility — TalkBack

**Setup:** Settings → Accessibility → TalkBack ON koro. Age TalkBack-er
moulik chalano shikhe nao: ek angul swipe = porer jinish, double-tap =
chap deya. Test shesh hole TalkBack OFF korte vulbe na.

**Step:**
1. TalkBack ON kore Voxa kholo. Packet screen-e swipe kore kore sob
   jinish ghure asho. Prottek-ta ki bole shono.
2. Packet kholar upay TalkBack diye khujo: drag chara onno upay (button)
   ache kina dekho. Thakle double-tap kore kholo.
3. Character screen-e swipe kore ghoro. Character ki bole, na chup thake
   (sajano jinish hishebe bad), shono.
4. Start puck-e focus ano. Ki bole shono. Double-tap kore shuru koro.
5. "Shunchi" obostha TalkBack bole kina shono.
6. Intro chaliye Skip button-e focus ano. Koy swipe-e Skip-e pouchano
   jay gono. Double-tap kore skip koro.
7. Boro font (Settings → Display → Font size sobcheye boro) kore app
   kholo. Lekha kata pore kina, button screen-er baire jay kina dekho.

**PASS jodi:**
- Prottek chap-deyar jinish-er **Bangla naam** TalkBack bole: packet
  khola, Start, Skip — "button, unlabeled" ba English-e ulta-palta
  bolle FAIL.
- Packet **drag charai** TalkBack diye khola jay (button ba double-tap).
  Sudhu drag hole TalkBack user atke jabe — FAIL (P0).
- Swipe-er krom jukti-shongoto: age prodhan jinish (packet/Start/Skip),
  pore baki. Skip-e pouchate **5 swipe-er beshi** lagle FAIL.
- Character hoy ekbar porichoy dey ("Voxa"), noy chup thake. Barbar
  eki kotha bola ba ajgubi naam bola FAIL.
- "Shunchi" / "theme geche" obostha TalkBack-e shona jay.
- Focus-er chouko dag (highlight) dekha jay, kothay achi bujha jay.
- Boro font-e lekha kata pore na, Start/Skip screen-er moddhei thake,
  chap deya jay.

**FAIL jodi:** unlabeled button, drag chara packet khola jay na, Skip
khuje paoa jay na, ba TalkBack-e atke giye ber howa jay na.

**Mapo:** Skip-e pouchate swipe: `____` | Unlabeled jinish: `____ ta`

---

## Gate-er Shesh Bichar

| Section | Kaj | Fol (PASS/FAIL/BLOCKED) | Proman (recording/screenshot naam) |
|---|---|---|---|
| 1A | Packet tear drag | | |
| 1B | Packet auto tear | | |
| 2 | Blink + breathing | | |
| 3 | Start puck press | | |
| 4 | Sound premium | | |
| 5 | FPS / gorom / battery | | |
| 6 | Intro 3m30s + Skip | | |
| 7 | ES3 fallback | | |
| 8 | Context loss (bg/fg) | | |
| 9 | TalkBack accessibility | | |

**Gate PASS hobe jodi:**
- P0 blocker ektao nai (crash, kalo screen, Skip/Start na chola,
  background theke fire character hariye jawa, TalkBack-e atke jawa).
- Section 1–6, 8, 9 sob PASS.
- Section 7 PASS, ba BLOCKED hole Boss-ke janiye tar siddhanto neya
  hoiche (BLOCKED lukiye gate PASS bola jabe na).
- Sound (Section 4) Boss nije shune PASS bolechen.
- Phone-e dekhe Boss-er verdict: **valo** — verdict chara gate shesh na.

**Gate FAIL hole:** kon section, kon step, ki holo, recording/screenshot
shoho report. Fix-er por sudhu fail section na — fail section + Section 8
(context loss) abar chalate hobe, karon fix-e onno jayga vangte pare.

### Bug report-er chhanch (prottek fail-e ekta kore)

```
Section/step: 
Ki korte giye holo: 
Ki howar kotha chilo: 
Ki holo: 
Koy bar try, koy bar holo: __ / __
Recording/screenshot: 
Battery % / gorom chilo kina: 
```

### Sign-off

```
Tester: ________________  Date: ____________
Build: _________________  Gate fol: PASS / FAIL / BLOCKED shoho PASS
Boss-er phone verdict: ______________________
```
