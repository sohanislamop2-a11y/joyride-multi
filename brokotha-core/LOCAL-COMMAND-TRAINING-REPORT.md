# Voxa Local Command Training Report

Boss order: local command train koro. 4 agent alada vag-e design koreche
(phrase list, Bangla number/time parse, Android intent spec, test case),
file integration ekjon koreche jate conflict na hoy. Voxa rename done
chilo, token-bad/intro kaj onno worker-der file-e cholche — segulo
choya hoi nai. Amar file-gulo root copy + repo copy
(`joyride-multi/brokotha-core/`) duijaygay sync kora ache.

## Exact count

- **Phrase variant mot: 345** (`BanglaCommandParser.phraseVariantCount()`
  diye gona, test print-e proof)
- **Command category: 21** — app khola, dial/call, alarm, timer, torch,
  volume, settings page, YouTube search, back, home, stop, recents,
  notifications, info (somoy/tarikh/battery = 3), routine
  save/run/list/delete/finish/cancel (= 6)
- **Chena app: 26** (YouTube, Facebook, WhatsApp, bKash, Nagad, Rocket,
  Settings, Camera, Chrome, Gmail, Maps, Play Store, Messenger,
  Instagram, TikTok, Telegram, imo, Gallery, Clock, Calculator,
  Calendar, Files, Phone, Messages, Contacts, Drive) — Bangla + Roman naam
- **Settings page: 10** (Wi-Fi, Bluetooth, Display, Battery, Data,
  Airplane, Location, Sound, Apps, Language)
- **Number shobdo:** Bangla + Roman (ek–eksho), Bangla digit ০–৯ normalize

## Ki ki bujhe (example)

- App: "ইউটিউব খোলো", "chrome kholo", "whatsapp chalu koro", "facebook e jao",
  sudhu "youtube" bolleo khulbe
- Call: "রহিমকে কল দাও", "Ma ke call dao", "01700000000 number-e call dao",
  Bangla digit number — **dial screen khule, call button Boss chapbe**
  (auto call na). Naam-er number contact theke khuje (READ_CONTACTS
  permission thakle), na pele contacts app khule dey
- Alarm: "সকাল ৭টায় অ্যালার্ম দাও", "রাত ১০টা ৩০", "sokal sat tay",
  "সাড়ে সাতটা" (7:30), "সোয়া সাতটা" (7:15), "পৌনে আটটা" (7:45),
  "দেড়টা" (1:30), label ("school-er alarm"). Din-er ongsho na thakle
  (sokal/rat) 12-ghonta somoy ambiguous bole AI-ke dey, vul alarm na
- Timer: "১০ মিনিটের টাইমার", "1 ghonta 30 minute", "আধা ঘণ্টা", "30 second"
- Torch: "টর্চ জ্বালাও/নিভাও", "torch on/off", "flashlight bondho koro"
- Volume: "আওয়াজ বাড়াও/কমাও", "volume 50 percent", "ভলিউম ৮০%",
  mute/unmute, silent, vibrate, ring chalu
- Settings: "wifi settings kholo", "ব্লুটুথ সেটিংস", "wifi on koro"
  (page khule dey, toggle Boss chapbe — Android niyom)
- YouTube search: "ইউটিউবে বাংলা গান খুঁজো", "youtube-e Messi goal search koro"
- Back/home/stop/recents/notifications, "কয়টা বাজে", "আজকে তারিখ কত",
  "battery koto percent" — soja Bangla uttor
- Routine: shekhao/chalao/talika/muche felo + naam age
  ("sokal routine chalao", "আমার সকাল রুটিনটা চালাও"), save/batil phrase.
  Notun local kaj routine-e record + replay hobe (serialize round-trip test)

## Safety

- Send / pay / delete / password / OTP / PIN / factory reset phrase
  thakle **local kokhonoi na** — safety scan sob local match-er age,
  soja AI-te jay (yes-gate shoho). "youtube khule comment pathao",
  "settings khule sob data muche felo" — eguloo AI
- Routine delete local (nijer banano routine) — ager behaviour-i rakha
- Vul/ambiguous ("eta kholo", "alo jalao", "youtube kholo na",
  duita command eksathe) — AI-te jay, guess kore na

## Test proof

- Notun `LocalCommandSelfTest`: **124/124 PASS** (phrase variant 345 print)
- Ager test: Part2 **45/45 PASS**, Core **12/12 PASS** — mot **181/181**
- Android compile: edited file-gulo android.jar diye compile OK
  (MainActivity/FishView/intro file bad diye, segulo onno worker-er)
- Phone test Boss korbe — pass bola hoi nai. Gallery/Clock/Camera
  package Vivo-te na mille app khulbe na, tokhon package bodlate hobe.
  Silent mode-e DND permission lagte pare.

## File

- `BanglaCommand.kt` 778 line (parser rewrite)
- `CoreAction.kt` 184 line (Dial/SetAlarm/SetTimer/Torch/Volume/
  OpenSettings/YouTubeSearch/Recents/Notifications)
- `ServiceAdapter.kt` 302 line (intent/system service runner)
- `CommandEngine.kt` 394 line (info uttor, service chara local kaj)
- `Routine.kt` (notun action serialize/decode)
- `BroAccessibilityService.kt` (recents/notifications global action)
- `AndroidManifest.xml` (SET_ALARM + READ_CONTACTS permission)
- `LocalCommandSelfTest.kt` 249 line

Final APK ek sathe: token-bad + intro worker-der kaj sesh hole tader
build-e ei file-gulo already sync ache, alada APK banano hoi nai
(conflict erate).
