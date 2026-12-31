# Voxa Heavy Build Plan — asset / offline model wire, APK size, Vivo Y21 risk, GitHub limit

Date: 2027-01-01. Code bodlano hoi nai — shudhu plan. Pora hoiche: `build.gradle.kts`,
`src/main/AndroidManifest.xml`, `MainActivity.kt`, `VoiceManager.kt`, `SoundFx.kt`, `FishView.kt`.
Sathe check: `joyride-multi/.github/workflows/build.yml` + `brokotha-core.yml`, `settings.gradle.kts`,
`.gitignore`, `.gitattributes`.

## 0. Ekhonkar obostha (shotto)

- **Kono `assets/` folder-i nai ekhono.** `src/main/`-e shudhu `AndroidManifest.xml`, `kotlin/`, `res/`.
- FishView = pura Canvas-e aka (kono chobi file nai), SoundFx = `ToneGenerator` beep (kono audio file nai),
  VoiceManager = phone-er `SpeechRecognizer` (bn-BD) + `TextToSpeech` (kono offline model nai).
- `build.gradle.kts`: dependency shudhu test-er junit. Native `.so` nai, `abiFilters` nai,
  `isMinifyEnabled = false`, `isShrinkResources` nai. namespace/applicationId `com.brokotha.app`,
  minSdk 26, target/compileSdk 37, versionName `0.2.0`, dist copy naam hardcode `voxa-0.2.0.apk`.
- Manifest-e INTERNET + RECORD_AUDIO + SET_ALARM + READ_CONTACTS ache. Asset jog korte
  sadharonoto manifest bodlate hobe na (niche exception gula chara).
- Disk-e kono toiri APK nai, tai ekhonkar size **estimate**: code+Kotlin runtime, dependency nai
  bole **~1.5–3 MB**.
- ⚠️ **Git obostha:** `joyride-multi/brokotha-core/` ekhono **untracked (`??`)**, ar
  `settings.gradle.kts`-e `:brokotha-core` include-ta unstaged modified. Push na hole
  GitHub Actions-e Voxa module-i thakbe na — heavy asset-er age ei push-ta must.
  (Workspace-er `brokotha-core/` ar `joyride-multi/brokotha-core/`-er moddhe koyekta file-e
  diff-o ache — konta final, sync kore nite hobe.)
- ⚠️ **Age thekei ekta bug:** `VoiceManager.onPartialResults` soja `onResult` dake, ar
  MainActivity `onResult`-e `runCommand()` chalai — mane kotha bolar majhe partial result
  ele ek-i command bar bar cholte pare. Offline model ashar age eta thik korte hobe
  (partial = shudhu lekha dekhao, final = command chalao).

## 1. Asset wire plan (exact)

Default niyom: `brokotha-core/src/main/assets/`-e file rakhlei AGP nije APK-te dhukiye dey —
`sourceSets`-e assets alada kore bolte hobe na (ekhon shudhu kotlin directory add kora ache,
assets default-tai thake). Code theke pora: `context.assets.open("fish/idle_01.webp")`.

### 1a. assets/fish (mach-er chobi/frame)

- Rakho: `src/main/assets/fish/` — WebP frame (512px, quality ~80) ba ekta sprite sheet.
  PNG rakhbe na (ek-i chobi PNG-te 5–10x boro).
- Bodlate hobe: **`FishView.kt` shudhu.** `init`/prothom attach-e `BitmapFactory.decodeStream(assets.open(...))`
  diye frame gula ekbar decode kore cache; `onDraw`-e `canvas.drawBitmap(...)`.
  **Prottek frame-e decode kora jabe na.** Decode fail hole ekhonkar Canvas mach-tai fallback thakbe.
- `MainActivity.kt`: bodlano lagbe na (FishView ek-i vabe bose, `excited` ek-i thake).
  Optional: screen bondho/background-e animation thamano (ekhon attached thaklei
  `postInvalidateOnAnimation()` choltei thake — battery/CPU khoroch).
- RAM hisab: 1024×1024 bitmap = 4 MB RAM. 12 frame = 48 MB — Vivo Y21-te model-er pashe
  eta chap. **512×512 (1 MB/frame), 6–8 frame** rakho, ba sprite sheet theke crop kore ako.

### 1b. assets/sound (asol sound file)

- Rakho: `src/main/assets/sound/` — choto **OGG** file (tap/listen/success/error/stop,
  prottekta 20–60 KB). WAV rakhbe na (10x boro, labh nai).
- Bodlate hobe: **`SoundFx.kt` shudhu.** `ToneGenerator`-er bodle `SoundPool`:
  load-er somoy `assets.openFd("sound/tap.ogg")` diye `soundPool.load(afd, 1)`,
  `tap()/listen()/success()/error()/stop()` ek-i naam thakbe bole MainActivity bodlabe na.
  Load async — load shesh na hole bajbe na, tai prothom tap-e miss hote pare;
  ToneGenerator fallback rekhe dile ei somossa thake na. `release()`-e `soundPool.release()` jog hobe.
- `openFd` kaj korte file APK-te **uncompressed** thakte hoy. OGG/MP3/WAV default-ei
  uncompressed thake, tobuo nischit hote gradle-e explicit likhe deya valo (1d dekho).

### 1c. Offline model (voice recognition / TTS) — sobcheye boro kaj

Ekhon VoiceManager phone-er SpeechRecognizer/TTS use kore. Offline model mane notun engine:
mic theke nije audio neya (`AudioRecord`, 16 kHz mono PCM) + model inference background thread-e.

- Rakho (jodi APK-te dhukao): `src/main/assets/model/` — model file (`.onnx`/`.bin`/`.tflite`)
  + tokens/config. Native library (`.so`) ashe dependency AAR theke, assets theke na.
- Bodlate hobe:
  - **`VoiceManager.kt` — pray notun kore.** AudioRecord loop, inference executor,
    partial/final result alada kora, model lazy-load (prothom mic chape, `onCreate`-e na),
    `shutdown()`-e model unload. Online SpeechRecognizer fallback hisebe thakbe —
    model na thakle/fail hole ekhonkar poth.
  - **`build.gradle.kts`** — engine dependency (sherpa-onnx / vosk / onnxruntime jeta-i hok),
    `abiFilters`, `noCompress`, minify (1d).
  - **`MainActivity.kt`** — model download/copy progress + error lekha dekhanor UI
    (jodi download-on-first-use poth nao), na hole pray bodlano lagbe na.
  - **`SettingsStore.kt`** (optional) — model version/download hoyeche kina mone rakha.
  - **`AndroidManifest.xml`** — sadharonoto na. Shudhu background-e shona chaile
    `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MICROPHONE` + notification lagbe.
    `android:largeHeap="true"` **debe na** — Y21-te eta ulto khoti kore (GC lomba hoy).
- Model file porar 2 poth:
  1. **mmap / openFd:** file APK-te uncompressed + aligned thakle copy charai pora jay
     (storage bache, load druto). Sob library eta pare na.
  2. **First-run copy:** `assets.open()` diye `filesDir/model/`-e copy kore library-ke path deya.
     Sohoj, kintu phone-e jayga **double** lage (APK-te model + copy kora model),
     prothom bar 40–140 MB copy-te Y21-er eMMC-te koyek second theke minute-o lagte pare,
     progress UI must. Copy shesh hole checksum/version miliye neya must, na hole
     ordhek copy howa model-e crash hobe.

### 1d. build.gradle.kts-e ja jog hobe

```kotlin
android {
    defaultConfig {
        ndk { abiFilters += listOf("arm64-v8a") }   // Y21 arm64; v7a jog korle .so size pray double
    }
    // mmap/openFd-r jonno model+sound uncompressed rakho
    androidResources { noCompress += listOf("onnx", "bin", "tflite", "ogg") }
    buildTypes { release {
        isMinifyEnabled = true        // ekhon false — dependency ashle must
        isShrinkResources = true
    } }
}
dependencies { implementation("<offline-engine-aar>") }
```

- `noCompress` mane APK-te file raw size-ei thakbe (compress hoye choto hobe na) —
  binimoye copy chara pora jay. Quantized model/WebP/OGG emnitei compress hoy na bollei
  chole (0–10% labh), tai khoti kom.
- Minify on korle ProGuard keep-rule lagte pare JNI class-er jonno — na hole release
  APK crash korbe, debug thik thakbe. Ei fande pora khub sohoj.
- Version barale dist copy task-er hardcode `voxa-0.2.0.apk` naam-o bodlate hobe,
  na hole purono naam-ei publish hobe.

### File bodlanor talika (summary)

| File | Fish | Sound | Offline model |
|---|---|---|---|
| `src/main/assets/**` (notun) | ✅ | ✅ | ✅ (ba download) |
| `FishView.kt` | ✅ | — | — |
| `SoundFx.kt` | — | ✅ | — |
| `VoiceManager.kt` | — | — | ✅ boro |
| `MainActivity.kt` | optional | — | ✅ progress UI |
| `build.gradle.kts` | — | noCompress | ✅ dependency/abi/minify |
| `AndroidManifest.xml` | — | — | shudhu background mic hole |
| `SettingsStore.kt` | — | — | optional |
| `.github/workflows/build.yml` | — | — | ✅ LFS/download step |
| `.gitattributes` / `.gitignore` | — | — | ✅ LFS nile |

## 2. APK size estimate

| Scenario | Hisab | APK |
|---|---|---|
| Ekhon (asset nai) | code only | **~1.5–3 MB** |
| + fish (8 WebP frame) + sound (5 OGG) | +0.5–1 MB | **~3–4 MB** |
| + fish PNG hole (vul poth) | +3–5 MB | ~6–8 MB |
| + choto offline ASR (model ~40 MB int8 + native .so arm64 ~15–30 MB) | | **~60–75 MB** |
| + boro model (Whisper base / Piper voice ~140 MB) | | **~165–180 MB** |
| **Download-on-first-use (recommended)** | APK-te shudhu engine .so, model pore download | **APK ~20–35 MB** + model alada |

- `armeabi-v7a` jog korle native ongsho pray double; x86_64 (emulator) jog korle aro.
  Y21-r jonno arm64-v8a-i jothesto.
- Phone-e asol jayga: APK size + first-run copy hole model size abar. 70 MB APK +
  40 MB copy = **110 MB** storage. Download poth-eo model storage lagbei, kintu
  APK download/install halka thake ar model update-e pura APK namate hoy na.

## 3. Vivo Y21 slow risk

Spec: Helio P35 (Cortex-A53, 12nm), **4 GB RAM**, 64/128 GB eMMC 5.1, Android 11.
minSdk 26 bole cholbe, kintu matha thanda rekhe design korte hobe:

- **Model inference-i asol risk.** A53 core durbol: boro model (Whisper base jatiyo)
  real-time-er cheye slow hobe — kotha shesh howar onek pore lekha asbe, phone gorom,
  battery khabe. **Choto int8/streaming model chara cholbe na.** Thread 2–4 rakho
  (8 thread dile ulto slow + gorom).
- **RAM:** model weights (mmap hole kom) + activation mile 200–600 MB jete pare.
  4 GB RAM-e onno app mere felbe, Voxa nijeo background theke mere felte pare
  (Accessibility service shoho). Tai: lazy-load, kaj shesh-e kichukhon pore unload,
  `onCreate`-e kokhonoi load na.
- **Fish animation:** ekhon-i `onDraw`-te prottek frame-e notun `Path`/`Paint` bane
  (GC chap) ar attached thaklei 60fps chole. Bitmap frame ele decode cache na korle
  ba boro frame hole jank nischit. Inference cholar somoy fish animation thamiye/
  komiye deya valo — CPU vagavagi hobe na.
- **First-run copy/download:** eMMC slow — 40 MB copy koyek second, 140 MB hole
  minute par. Progress na dekhale user vabbe app hang.
- **Install/update:** 165 MB APK download + install Y21-te somoy nebe; storage kom
  thakle install fail. Ei karoneo download-on-first-use poth valo.
- SoundPool/OGG niye risk nai — halka.

## 4. GitHub Actions + 100 MB limit

- **GitHub niyom:** ekta file **100 MiB-er boro hole push reject** (pura push-tai atke jay),
  50 MiB par hole warning, web upload-e 25 MiB limit. Release asset ekta file
  **2 GiB porjonto** hote pare. Git LFS Free-te file 2 GB porjonto, kintu storage/
  bandwidth quota ache (Free ~10 GiB kore) — prottek CI run LFS download korle
  bandwidth khoroch hoy.
- Mane: **140 MB model soja git-e push kora jabei na.** 40 MB model push hobe,
  kintu prottek clone/CI-te repo vari hobe, history-te chirodin theke jabe
  (pore sorate geleo history rewrite lagbe). Zip kete kete <100 MB tukra kore
  push kora ekta hack — korbe na, pore jhamela.
- Ekhonkar workflow: `build.yml` push-e `./gradlew assembleRelease` chaliye `dist/*`
  release-e publish kore (app + brokotha-core duita APK-i, settings-e duita module
  thakay). `brokotha-core.yml` shudhu pure Kotlin file kotlinc diye compile kore —
  FishView/SoundFx/VoiceManager/assets okhane nai, tai asset jog holeo oi job
  kichu dhorbe na. Timeout 60 min — boro asset-eo jothesto.
- **Recommended poth (model git-e na rekhe):**
  1. Model file GitHub **Release asset** hisebe rakho (2 GiB limit, quota nai) ba
     Hugging Face / R2-te rakho.
  2. `build.yml`-e gradle-er age ekta step: `curl` diye model namiye
     `brokotha-core/src/main/assets/model/`-e rakho + **sha256 checksum miliye nao**
     (na mille build fail). Private hole token secret theke.
  3. Ba aro valo: **APK-te model-i dhukio na** — app prothom bar nije download koruk
     (section 2-r recommended scenario). CI tokhon halka-i thake.
- LFS poth nile: `.gitattributes`-e `*.onnx filter=lfs diff=lfs merge=lfs -text` jatiyo
  line (ekhon shudhu `*.bat` line ache), ar `actions/checkout`-e `lfs: true` dite hobe —
  na hole CI pointer file peye build-e faka model dhuke jabe, error-o nao dite pare.
- `.gitignore`-e ekhon `*.apk` ache kintu model extension nai — download poth nile
  `brokotha-core/src/main/assets/model/` ignore kore deya valo, na hole keu vul kore
  boro file commit kore push atke felbe.

## 5. Sidhanto (recommended order)

1. Age `brokotha-core` sync + push (untracked obostha shesh koro), partial-result bug thik koro.
2. Fish WebP + Sound OGG — halka, APK ~3–4 MB, risk kom. Age eta kore phone-e dekho.
3. Offline model: **download-on-first-use + choto int8 streaming model + arm64-v8a only.**
   APK ~20–35 MB, model alada. Boro model APK-te dhukano Y21 + GitHub duitar jonnoi kharap.
4. Model file git-e kokhonoi na — Release asset / HF theke CI ba app namabe, checksum shoho.
