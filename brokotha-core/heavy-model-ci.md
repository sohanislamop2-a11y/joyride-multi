# Voxa Heavy Part A — Offline Bangla Model + sherpa-onnx + CI Step

Date: 2027-01-01 (Asia/Dhaka)
Pora hoiche: `heavy-research-voice.md`. Model download kore /tmp-te verify
kora hoiche, **git-e push kora hoyni** (verify sheshe /tmp theke mucheo
deya hoiche). Onno worker-er (token/train/intro) kono file choya hoyni.

## 1. Model — `alphacep/vosk-model-small-streaming-bn` (Apache-2.0)

- Pinned revision: `501097ae5257e5859d7956b50e4ba53a3f2be106`
  (HF API `lastModified` 2026-02-07). Licence HF cardData-te `apache-2.0`
  confirm kora. Official WER (model card, unverified): FLEURS bn 20.6%,
  Common Voice bn 17.9%, Kathbath 19.3%.
- HF repo total **94,367,063 B = 94.4 MB** — research-er hishab mileche.
  Download kore prottek file-er size API listing-er sathe exact miliye
  sha256 neya hoiche:

| File (repo path) | Size (B) | sha256 |
|---|---|---|
| `am-onnx/encoder.onnx` | 90,994,145 | `779f2412d6fa56f76be9fe71349cdf3edd10434ae9b1fc5e49834fb904320516` |
| `am-onnx/decoder.onnx` | 2,093,080 | `fc03e8ca154593b95748198a56de115d4e6048d97c41692f93dfefb05f3693b4` |
| `am-onnx/joiner.onnx` | 1,026,462 | `1df7319f4f9c36d7130cacaf629e1d52e904070e7a14bca9d4f209edeb162da6` |
| `lang/tokens.txt` | 6,252 (500 token) | `6f3a4d64d7da07e7dd7f3fd679e07607be3ec149d1b807726dbb8bbcc80a9fe1` |
| `lang/bpe.model` | 8,485 | `c0581bb51956c647018fc6c0d6b625e203ca7b6460ea054d76582dc8aee0c8ad` |
| `lang/unigram_500.vocab` | 8,780 | `b580649f4edb7f23581a0531db5c95eebf82c7185eabcf3e1f8439204577ad5f` |
| `README.md` | 2,421 | `345822b8a857633df1d73eab322e05fa074bec4eb769c2e624053d949665922e` |
| `decode.py`, `am-onnx/opt.py`, `test.wav`, `.gitattributes` | 227,859 | APK-te lagbe na, download-o kora hoyni |

- APK-te jabe: encoder+decoder+joiner+tokens = **94,119,939 B (94.1 MB)**;
  sathe bpe/vocab/README (licence/attribution) jog korle 94,139,625 B.
- Download URL pattern (pinned):
  `https://huggingface.co/alphacep/vosk-model-small-streaming-bn/resolve/501097ae5257e5859d7956b50e4ba53a3f2be106/<path>`

## 2. Runtime — sherpa-onnx Android AAR (Apache-2.0)

- **Exact version: v2.0.4** (2027-01-01 porjonto latest; v2.0.5-er asset
  404 diye confirm kora). GitHub API rate-limit-e chilo, tai release asset
  URL HEAD kore version jachai kora hoiche.
- AAR (JitPack, official coordinate `com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v2.0.4`):
  `https://jitpack.io/com/github/k2-fsa/sherpa-onnx/sherpa-onnx/v2.0.4/sherpa-onnx-v2.0.4.aar`
  - Size: **58,117,176 B (58.1 MB)** — shob ABI (arm64-v8a + armeabi-v7a +
    x86 + x86_64) shoho.
  - sha256: `1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc`
    (download kore mepe neya).
- Android tarball (GitHub release):
  `https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-v2.0.4-android.tar.bz2`
  — **53,205,675 B** (HEAD content-length).
- AAR khule verify: `classes.jar`-e `OnlineRecognizer`,
  `OnlineTransducerModelConfig`, `OnlineStream` ache — streaming Zipformer
  transducer chalano jabe. arm64-v8a `.so` (raw / zip-compressed):
  `libonnxruntime.so` 22,249,560 / 7,960,089; `libsherpa-onnx-jni.so`
  6,957,408 / 2,779,976; `libsherpa-onnx-c-api.so` 6,535,656 / 2,672,985;
  `libsherpa-onnx-cxx-api.so` 1,490,296 / 489,668.
  **arm64 total raw 37,232,920 B (37.2 MB)**, compressed 13,902,718 B.
  Research-er "~19 MB" purono hishab — v2.0.4-e asol raw 37.2 MB.
  `abiFilters = arm64-v8a` na dile 4 ABI-te AAR-er puro 58 MB dhukbe.
- Gradle-e bosanor poth (ekhono bosano hoyni — build.gradle.kts onno
  kajer file, choya hoyni): JitPack repo + 
  `implementation("com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v2.0.4")`,
  othoba CI-te AAR download kore `libs/`-e. JitPack poth shohoj, kintu
  `settings.gradle.kts`-e jitpack maven repo jog korte hobe.

## 3. CI step — `.github/workflows/brokotha-core.yml` (joyride-multi)

Checkout-er pore 2 step jog kora hoiche (YAML parse kore verify kora):

1. **Cache offline Bangla model** — `actions/cache@v4`,
   path `brokotha-core/src/main/assets/model`,
   key `vosk-bn-501097ae5257e5859d7956b50e4ba53a3f2be106`.
2. **Download + verify** — pinned revision theke 7 file
   `brokotha-core/src/main/assets/model/`-e flat bosay
   (`encoder.onnx`, `decoder.onnx`, `joiner.onnx`, `tokens.txt`,
   `bpe.model`, `unigram_500.vocab`, `MODEL-README.md`), prottektar
   sha256 `sha256sum -c` diye miliye tobei `mv` kore; cache thakle
   download skip, checksum tobuo protibar mile. Fail hole step fail —
   bhul/ordhek model niye build egobe na.
   Script-ta local-e /tmp-te 2 bar chaliye test kora: 1st run download +
   7/7 checksum OK, 2nd run 7/7 "cached OK".
3. `brokotha-core/src/main/assets/model/.gitignore` (`*` + `!.gitignore`)
   bosano — model bhuleo git-e uthbe na, folder-ta tracked thakbe.

Commit/push kora hoyni — workflow file ar `brokotha-core/` ekhono
untracked (`??`), push-er sidhanto parent-er.

## 4. Sotorkota (shotto hishab)

- **Full fp32 model + runtime = 100 MB target miss.** Model 94.1 MB +
  arm64 `.so` raw 37.2 MB + app/fish/sound ≈ **135 MB APK** (`.so`
  uncompressed thakle; legacy packaging-e compress hole ~112 MB).
  Research-er int8 poth (encoder quantize → model ~29 MB) nile
  ~70 MB-te nama sombhob — kintu ei task-e full model-i order chilo,
  tai full-i bosano hoiche. Size komano lagle int8 alada task.
- ⚠️ **APK asole `build.yml`-te bane** (`assembleRelease` shob module),
  kintu model step shudhu `brokotha-core.yml`-te bosano hoiche (task onujayi).
  Tai `build.yml` diye release APK banale tate **model thakbe na**.
  Release-er age ek-i step `build.yml`-teo bosate hobe — oi file ei
  task-e choya hoyni.
- Model assets-e thakle sherpa-ke path dite first-run copy
  (`assets.open` → `filesDir/model/`) lagbe; phone-e jayga double
  (~94 MB APK + ~94 MB copy). `noCompress += "onnx"` gradle-e ekhono
  nai (shudhu `wav` ache) — copy poth-e lagbe na, mmap chaile lagbe.
- VoiceManager-e sherpa wire kora, `abiFilters`, JitPack repo — egulo
  porer integration task; ei part-e shudhu model verify + CI step.
