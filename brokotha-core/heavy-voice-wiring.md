# Voxa Heavy Part B — VoiceManager offline wiring report

Date: 2027-01-01 (Asia/Dhaka)
Bodlano file: **shudhu** `src/main/kotlin/com/brokotha/core/VoiceManager.kt`
(+ ei report). MainActivity / gradle / manifest choya hoi nai.

## Ki kora holo

### 1. Online age, offline fallback
`startListening()`-er poth ekhon:
1. Internet na thakle **ebong** `assets/model`-e model thakle soja offline
   (online timeout-er opekkha nai).
2. Na hole phone-er `SpeechRecognizer` (bn-BD) age try hoy — ager motoi.
3. Online recognizer na thakle, shuru na hole, ba error
   `ERROR_NETWORK` / `ERROR_NETWORK_TIMEOUT` / `ERROR_SERVER` /
   language-not-supported (12) / language-unavailable (13) dile error
   na dekhiye **sherpa-onnx offline-e fallback** hoy.
4. `ERROR_NO_MATCH` / `ERROR_SPEECH_TIMEOUT` / mic permission error-e
   fallback hoy na (online kaj koreche, kotha-i shona jay ni / permission
   offline-eo lagbe) — Bangla error jay, ager motoi.
5. Offline-o na hole (model nai / load fail) karon shoho Bangla error:
   jemon "ইন্টারনেট সংযোগ নেই। অফলাইন বাংলা মডেল পাওয়া যায়নি। …"

Internet check `ConnectivityManager` diye; manifest-e
`ACCESS_NETWORK_STATE` na thakle `SecurityException` dhore online-age
poth-ei chole (error fallback tokhono kaj kore). Permission-ta jog korle
no-internet obosthay soja offline shuru hobe — manifest ei part-e bodlano
hoi nai, jog kora baki (optional, niche dekho).

### 2. sherpa-onnx offline STT (assets/model theke)
- `OnlineRecognizer(assetManager = assets, config)` — model APK-r
  `assets/model/` thekei load hoy, copy lage na.
- **Model filename exact dhora na:** `encoder*.onnx`, `decoder*.onnx`,
  `joiner*.onnx`, `tokens*.txt` khuje ney (`model/`-er bhetore ek level
  subfolder-e thakleo cholbe). `int8` file thakle setai age ney
  (Vivo Y21-te halka/druto). Tai Part A je naam-ei model rakhuk,
  ei pattern-e thaklei wiring cholbe.
- Config: transducer (Zipformer, `modelType = "zipformer"`),
  `numThreads = 2` (Vivo Y21 / Helio P35 — beshi thread ulto slow),
  `provider = "cpu"`, `debug = false`, `decodingMethod = "greedy_search"`,
  feature 16 kHz / dim 80.
- Endpoint: chup 2.4s (kotha na bolle) → shesh; kothar por 1.0s chup →
  final command; ek utterance max 20s.
- **Lazy load:** model app shuru-te load hoy na; prothom offline
  shona-te background thread-e load hoy, pore cache theke chole.
  Load fail hole (model/native lib somossa) oi process-e ar bar bar try
  kore na (`offlineModelFailed`), error diye dey.
- `AudioRecord`: MIC source, **16 kHz mono PCM16**, 100 ms chunk
  (1600 sample), Short→Float `/32768f`, streaming decode loop
  (`acceptWaveform` → `isReady`/`decode` → `getResult` → `isEndpoint`).
  Ekta-i single-thread executor — decode, model load, `shutdown()`-e
  model `release()` sob ek thread-e serial, race nai.
- Mic permission offline shurur age check hoy; na thakle Bangla error.

### 3. Partial result bug fix ✅
Age `onPartialResults` soja `onResult` dakto, ar MainActivity
`onResult`-e `runCommand()` chalai — kotha bolar majhe ek-i command
bar bar cholte parto.
Ekhon:
- Constructor-e notun **optional** `onPartial: ((String) -> Unit)? = null`
  parameter. Partial lekha (online + offline dutoi) shudhu ekhane jay.
- `onResult` shudhu final result-e, **ek session-e ekbar-i**
  (`finalDelivered` guard + session-id check; purono/stale callback
  result dite pare na).
- `lastPartialText` public read-only property-o ache.
- Existing caller (MainActivity) bodlano lage na — default `null` bole
  compile ager motoi; partial UI-te dekhate chaile MainActivity theke
  `onPartial = { ... }` pass korlei hobe (command chalabe na, shudhu
  lekha bosabe).
- Sathe `stopListening()` jog holo (additive API) ar double-tap guard:
  age thekei shunchhe hole notun `startListening()` ignore hoy.
- TTS ongsho ager motoi oporibortito.

## Compile check — jotota para gelo, shotto obostha
- ❌ **Asol Gradle compile chalano jay ni**, karon:
  1. Ei machine-e JDK/kotlinc PATH-e nai (`which kotlinc java` faka).
  2. Part A gradle-e `com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v1.13.5`
     jog koreche, kintu gradle file-er nijer comment onujayi
     `settings.gradle.kts`-e JitPack repo ekhono jog hoi nai — oita
     chara dependency resolve-i fail korbe.
  3. `assets/model/` ekhono ashe ni (fish/ + sound/ ache) — runtime
     test-o tai ekhon sombhob na.
- ✅ Ja check kora holo: sherpa-onnx Kotlin API-r naam/field official
  example + JNI source diye verify (`OnlineRecognizer(assetManager=,
  config=)`, `featConfig/modelConfig/endpointConfig/enableEndpoint`,
  `OnlineModelConfig(transducer/tokens/numThreads/debug/provider/
  modelType)`, `createStream/acceptWaveform/isReady/decode/getResult
  .text/isEndpoint/release`); brace/paren balance thik; `onResult(`
  call site ekta-i (`deliverFinal`-er bhetore), partial shudhu
  `onPartial`-e jay — grep diye confirm.
- ⚠️ Tai compile PASS bola jabe na. JitPack + model ashar por
  `./gradlew :brokotha-core:assembleDebug` chaliye confirm korte hobe;
  API naam vul thakle sekhanei dhora porbe.

## Baki kaj (ei part-er baire, onno part-e)
1. `settings.gradle.kts`-e JitPack repo jog (Part A-r note onujayi).
2. `assets/model/`-e Bangla Zipformer file rakha:
   `encoder*.onnx` (int8 hole valo), `decoder*.onnx`, `joiner*.onnx`,
   `tokens.txt`.
3. (Optional) Manifest-e `ACCESS_NETWORK_STATE` — no-internet-e soja
   offline shurur jonno; na thakleo error-fallback diye kaj chole.
4. (Optional) MainActivity-te `onPartial` pass kore partial lekha
   screen-e dekhano.
5. Vivo Y21-te asol test: offline-e kotha bole command chole kina,
   2 thread-e deri kemon, partial→final thikmoto ekbar command chalay
   kina. Phone test chara "kaj kore" bola jabe na.
