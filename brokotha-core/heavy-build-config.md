# Voxa Heavy Integration Part D — Build Config Report

Date: 2027-01-01. Bodlano file shudhu 2ta: `build.gradle.kts` + notun
`proguard-rules.pro` (duitar-i workspace copy; `joyride-multi/brokotha-core/`
copy-te sync/push integration-er somoy korte hobe). Build chalano hoyni —
niche karon ache.

## Ja kora holo

| Kaj | Obostha |
|---|---|
| sherpa-onnx dependency | ✅ `implementation("com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v1.13.5")` |
| abiFilters | ✅ shudhu `arm64-v8a` (v7a-r hisab niche) |
| noCompress | ✅ `onnx` (model) + `wav` + `png` |
| version | ✅ age thekei `0.2.0` / versionCode 3 chilo, dist copy naam `voxa-0.2.0.apk`-o mile — bodlano lage nai |
| minify/proguard | ✅ `isMinifyEnabled=true`, `isShrinkResources=true`, optimize default + `proguard-rules.pro` |
| JNI keep | ✅ sherpa package duita spelling-i (`com.k2fsa…` + `org.k2fsa…`) pura keep, native method-wala class keep, crash line-number keep |
| bonus | `packaging.jniLibs.useLegacyPackaging=true` — .so APK-te compressed thake, download choto hoy |

## ⚠️ Build-er age must: JitPack repo (ei part-er scope-er baire)

k2-fsa sherpa-onnx Maven Central-e publish kore na — coordinate-ta JitPack-er.
`joyride-multi/settings.gradle.kts`-e `FAIL_ON_PROJECT_REPOS` ache ar
repositories-e shudhu mavenCentral/google, tai **ekhon build chalale
dependency resolve fail korbe.** Integration-e settings-e ek line jog korte hobe:

```kotlin
dependencyResolutionManagement {
    repositories {
        mavenCentral(); google()
        maven { url = uri("https://jitpack.io") }
    }
}
```

Scope "sudhu build.gradle.kts + proguard" bole ami settings bodlai nai;
build.gradle.kts-er dependency comment-eo sotorkota likhe deya ache.
Coordinate/version web search-e duita alada jaygay ek-i paoa geche
(`v1.13.5`), kintu download kore verify kora hoyni — prothom CI build-ei
asol proman hobe. JitPack fail hole fallback: GitHub release theke
arm64 AAR niye `implementation(files("libs/sherpa-onnx.aar"))` (heavy-build-plan §4).

## armeabi-v7a sidhanto: ekhon na

Size-e thik thakleo (niche hisab) bad deya holo karon: target Vivo Y21
arm64, v7a-te tar kono labh nai; install-e +15–17 MB jayga khabe; ar
Piper TTS pore jog hole 100 MB budget-er matha kome jabe. 32-bit phone
support chaile `abiFilters`-e `"armeabi-v7a"` jog korlei hobe, ek line.

## APK size estimate (hisab shoho)

Mapa ongsho (disk theke): fish PNG asset 4,199,010 B ≈ **4.2 MB**,
sound WAV 2,796,204 B ≈ **2.8 MB**, res 625,075 B ≈ 0.6 MB.
Research theke: sherpa native arm64 ~19 MB raw (ORT ~15 + JNI ~3.7,
notun version-e beshi hote pare — 19–33 MB budget sotorkota chilo),
Vosk Bangla int8 model ~29 MB.

| Ongsho | APK-te jayga |
|---|---|
| App code (minified dex + Kotlin runtime) | ~1.0–1.5 MB |
| res (shrink/compress-er por) | ~0.5 MB |
| fish PNG (48 frame, noCompress) | 4.2 MB |
| sound WAV (noCompress) | 2.8 MB |
| sherpa-onnx native .so arm64 (legacy packaging-e compressed, raw ~19) | ~9–11 MB |
| sherpa Java/Kotlin API dex | ~0.3 MB |
| Vosk bn int8 model .onnx (noCompress) | ~29 MB |
| **Mot APK (ASR + system TTS)** | **~47–50 MB** ✅ 100 MB target-er bhetore |

Variant hisab:
- **+ armeabi-v7a:** APK ~56–59 MB, install-e aro +15–17 MB.
- **Legacy packaging off hole:** .so raw thakbe, APK ~56–58 MB
  (install-e extraction nai, kintu download boro — tai on rakha).
- **+ Piper TTS full (76.8 MB):** ~124–127 MB ❌ budget miss
  (research-er sidhanto motoi: int8 experiment ~22 MB hole ~70 MB ✅,
  na hole first-run download).
- **Model ekhono assets-e na thakle** (ekhonkar obostha): APK ~18–21 MB
  (code+asset+native, model chara) — model wire holei uporer ~48 MB.

Phone-e install size APK-r cheye boro hobe: .so extract ~19 MB +
model first-run copy hole aro ~29 MB (mmap/openFd hole copy lage na,
noCompress sei poth khula rakhe).

## Choto flag (onno part-er kaj, ekhane bodlano hoyni)

- `intro-preview/fish_contact_sheet.png` (614,608 B) asset-e ache — eta
  preview sheet, APK-te ship howa uchit na, sorale ~0.6 MB bachbe.
- Fish PNG 4.2 MB + WAV 2.8 MB: WebP/OGG hole ~1 MB-te namto
  (heavy-build-plan §1), kintu asset part ja baniyeche tai rakha holo.
- Release ekhono debug key diye sign — Play Store-er jonno na,
  direct APK-r jonno thik ache.
