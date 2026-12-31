# Voxa — Offline Bangla Voice Model Research (Heavy Build)

Date: 2027-01-01 (Asia/Dhaka) · Research only, **kono file download kora hoyni**
Target: total APK ~100 MB, asol offline Bangla ASR + TTS, dummy na.

## TL;DR — Sidhanto

1. **Whisper tiny/base Bangla-r jonno batil.** Size thik ache, licence MIT, kintu
   Bangla quality ojoggo: FLEURS Bengali WER tiny **182.9%**, base **150.9%**,
   small-o 114.5% (100%-er beshi mane output-e reference-er cheye beshi bhul
   shobdo; model Latin/Devanagari akkhore lekhe, Bangla script-e na).
   APK-te dhukale seta asole dummy-i hobe.
2. **ASR winner: Vosk Bengali small streaming Zipformer (ONNX), sherpa-onnx
   diye chalate hobe.** Official fp32 pack 94.4 MB — boro; kintu encoder
   int8 quantize korle total **~29 MB**, measured WER 19.1% / CER 5.8%
   (30 FLEURS Bangla clip, community measurement). Streaming partial result
   dey — voice command agent-er jonno perfect.
3. **TTS: Piper `bn_BD-google-medium` 76.8 MB** — ekai budget-er 3/4 kheye
   fele. ASR + Piper + runtime eksathe bundle korle **~130–135 MB**, 100 MB
   target miss. Tai hoy (a) Android system TTS (0 MB, device-e Bangla voice
   ache kina test lagbe), noy (b) Piper first-run download (APK choto,
   install boro), noy (c) Piper int8 quantize experiment (~20–25 MB sombhob,
   quality unverified).
4. **Runtime ekta-i: sherpa-onnx (Apache-2.0).** ASR (Vosk Zipformer) ar
   TTS (Piper VITS) dutoi ek runtime-e chole, Android Kotlin/Java API ready,
   prebuilt arm64 `.so` ache. Alada whisper.cpp JNI + alada Piper engine
   bosanor dorkar nai.

**Recommended pack (~53 MB APK):** sherpa-onnx arm64 libs ~19 MB + Vosk bn
int8 ~29 MB + app code/assets ~5 MB + system TTS 0 MB. Piper pore optional
download hishebe jog hobe.

---

## 1. Whisper tiny / base (multilingual) — ASR

| Item | tiny | base |
|---|---|---|
| Params | 39 M | 74 M |
| ggml fp16 file | `ggml-tiny.bin` 77,691,713 B = **77.7 MB** (74.1 MiB) | `ggml-base.bin` 147,951,465 B = **148 MB** (141 MiB) |
| ggml q5_1 quantized | `ggml-tiny-q5_1.bin` **32.2 MB** (31 MiB) | `ggml-base-q5_1.bin` **59.7 MB** (57 MiB) |
| Licence | **MIT** (code + weights, OpenAI repo) | MIT |
| Bangla quality | **WER 182.9% FLEURS — ojoggo** | **WER 150.9% FLEURS — ojoggo** |
| Android integration | whisper.cpp: NDK/CMake/JNI nije likhte hoy, arm64-only practical, batch (streaming na, chunk kore dite hoy) — **medium-high kothin** | same |

- Bangla durbol karon: Whisper training data-te transcribed Bangla matro
  ~1.3 ghonta chilo (Hindi 12h, Urdu 104h-er tulonay). Tai choto model
  Bangla shune Latin/Devanagari script-e output dey, repeat kore.
  Ekta alada measurement-e-o (30 FLEURS clip) base ar small dujonei
  100%-er upore WER.
- English / code-switch command-er jonno tiny q5_1 (32 MB) kajer hote pare,
  kintu Voxa-r mul kaj Bangla — tai **reject**.
- Official source: OpenAI repo `github.com/openai/whisper` (MIT);
  ggml file official whisper.cpp HF repo-te:
  `https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base.bin`
  (same pattern-e `ggml-tiny-q5_1.bin`, `ggml-base-q5_1.bin` — file name
  repo listing-e verified, download-er age HEAD check kore nebe).

## 2. Vosk Bengali — ASR ⭐

**Guruttopurno trap:** Classic Vosk model list-e (alphacephei.com/vosk/models.html,
puro page check kora) **Bengali model nai** — Hindi, Gujarati, Telugu ache,
Bangla nai. Keu jodi "vosk-model-small-bn" Kaldi pack khuje, pabe na.
Asol Bangla model-ta notun: **streaming Zipformer ONNX**, Alpha Cephei-r
Hugging Face-e.

| Item | Detail |
|---|---|
| Model | `alphacep/vosk-model-small-streaming-bn`, version 0.60 |
| Official size | **94.4 MB** total (HF repo: `am-onnx/` encoder/decoder/joiner + `lang/tokens.txt`) |
| sherpa-onnx pack | `sherpa-onnx-streaming-zipformer-bn-vosk-2026-02-09.tar.bz2` **~83 MB** (82.6 MiB onno mirror-e) |
| int8 quantized | Encoder matrix int8 korle total **~29 MB** (community int8 repo-te file jog kore ~28.6 MB: encoder 26.2 + decoder 2.09 + baki choto) |
| Licence | **Apache-2.0** |
| Bangla quality | int8: **WER 19.1%, CER 5.8%**, 30 FLEURS Bangla clip, ~0.4 s/clip 2 thread-e (community measurement, official benchmark na). FLEURS = pora (read) speech; spontaneous/dialect-e WER aro beshi hobe, eta mathay rakhte hobe. |
| Streaming | Ha — partial result ashte thake, endpoint detection sherpa diye |
| Android integration | **Classic Vosk Kaldi AAR diye cholbe na** (eta ONNX Zipformer, Kaldi graph na). sherpa-onnx `OnlineRecognizer` (transducer) diye chalate hobe — **low-medium kothin**, ready Kotlin API ache |

- Official URL: `https://huggingface.co/alphacep/vosk-model-small-streaming-bn/tree/main`
- int8 nije banano bhalo: official encoder download kore ONNX Runtime
  `quantize_dynamic` diye int8 — community int8 repo-r upor bharosa na kore.
  Quantize-er por WER nije 20–30 clip-e mepe nite hobe (quality drop choto
  bola hoyeche, kintu Voxa-r nijer test-i final).
- Bonus alternative (research-e paoa): `SayedShaun/bangla-zipformer-onnx`
  int8 **71 MB**, test WER **14.4%** / CER 4.3%, licence CC BY-SA 4.0,
  kintu **non-streaming** (puro utterance shesh hole result). Quality beshi,
  size-o beshi; streaming command UX-er jonno Vosk-i egiye.

## 3. Piper Bengali TTS — `bn_BD-google-medium`

| Item | Detail |
|---|---|
| File | `bn/bn_BD/google/medium/bn_BD-google-medium.onnx` **76,782,515 B = 76.8 MB** (73.2 MiB) + `.onnx.json` 6,556 B |
| Voice | 16 speaker, medium quality, Google Bengali speech data (OpenSLR 37) + CMU Indic diye trained |
| Licence | ⚠️ Repo tag "MIT" dekhlei hobe na. Voice-er asol licence **CC BY-SA 4.0 + CMU Indic licence** (speaker `rm`-er jonno). Piper-er official commercial-use list-e ei voice ache (mane commercial use allowed), kintu **attribution + share-alike** mante hobe, MODEL_CARD-er copyright notice rakhte hobe. |
| Engine licence | Purono `rhasspy/piper` MIT (archived); notun `OHF-Voice/piper1-gpl` **GPL-3.0**. Phonemizer eSpeak NG-o **GPL-3.0**. Sherpa-onnx diye chalale engine Apache-2.0 thake, kintu `espeak-ng-data` lagbe — GPL data bundle korar age licence bhalo kore check korte hobe. |
| Bangla quality | Intelligible kintu robotic. CER 5.48% (FLORES-200) / 7.13% (held-out) — notun Indic Tiny TTS (2.10%)-er cheye sposhto pichiye. Command confirm / choto reply-r jonno cholbe, lomba porar jonno klanto korbe. |
| Android integration | sherpa-onnx VITS path-e chole, `tokens.txt` + `espeak-ng-data` lage. ⚠️ Sherpa-r ready tarball `vits-piper-bn_BD-google-medium.tar.bz2` ache kina search-e **verify hoyni** — download step-e check korte hobe; na thakle HF onnx-e sherpa metadata (`sample_rate` ityadi) nije bosiye convert korte hobe, na hole native crash kore bole report ache. **Medium kothin.** |

- Official source: `https://huggingface.co/rhasspy/piper-voices/tree/main`
  (path: `bn/bn_BD/google/medium/`).
- Size komanor poth: int8 dynamic quantize → anumanik 20–25 MB, kintu
  VITS-e quantize-e quality/speed kharap hote pare — **experiment kore
  shune verdict na niye bundle kora jabe na.**

## 4. sherpa-onnx — Runtime (model na)

| Item | Detail |
|---|---|
| Kaj | Ek runtime-e ASR (Zipformer/Whisper/Paraformer), TTS (Piper VITS/Matcha/Kokoro), VAD, keyword spotting — shob offline |
| Licence | **Apache-2.0** (k2-fsa / next-gen Kaldi team); ONNX Runtime **MIT** |
| Android size (arm64-v8a) | `libonnxruntime.so` ~15 MB + `libsherpa-onnx-jni.so` ~3.7 MB = **~19 MB** (purono docs-er hishab; notun version-e beshi hote pare, ek jaygay ORT arm64 download ~33 MB bola ache — **budget-e 19–33 MB dhore rakho**, build-er somoy asol AAR mepe confirm korte hobe) |
| Integration | Prebuilt Android tarball/AAR GitHub release-e, Kotlin/Java API + example app (`SherpaOnnx`, `SherpaOnnxTtsEngine`) ready. Model asset theke internal storage-e copy kore path dite hoy, AudioRecord 16 kHz PCM feed. **Low-medium kothin** — char option-er moddhe shohoj-tomo. |
| Sotorkota | Shudhu **arm64-v8a** ship koro; x86/x86_64/armeabi jog korlei proti ABI-te ~19 MB kore barbe. 16 KB page alignment notun release-e fixed. |

- Official: `https://github.com/k2-fsa/sherpa-onnx/releases`
  (Android: `sherpa-onnx-v<version>-android.tar.bz2`),
  docs `https://k2-fsa.github.io/sherpa/onnx/`

---

## APK Budget Hishab (~100 MB target)

Model asset pray uncompressed thake APK-te (onnx weight zip-e khub ekta
choto hoy na), tai jogfol-i pray asol size. Shob hishab arm64-only.

| Scenario | Hishab | Total | Verdict |
|---|---|---|---|
| **A. ASR only + system TTS** ⭐ | sherpa 19 + Vosk bn int8 29 + app 5 | **~53 MB** | ✅ Target-er bhetore, jayga bache |
| B. ASR + Piper bundle | 19 + 29 + 76.8 + espeak-data ~2 + app 5 | **~132 MB** | ❌ 100 MB miss |
| C. ASR bundle + Piper first-run download | APK ~53 MB, pore +76.8 MB download | APK ✅ / install ~130 MB | ⚠️ APK target met, storage na |
| D. ASR + Piper int8 (experiment) | 19 + 29 + ~22 + app 5 | **~75 MB** | ✅ Jodi quality pass kore |
| E. Whisper base q5_1 + Piper | 59.7 + 76.8 + runtime/app | **~145 MB** | ❌ Boro + Bangla ojoggo |
| F. SayedShaun Zipformer int8 ASR only | sherpa 19 + 71 + app 5 | **~95 MB** | ⚠️ Borderline, TTS-er jayga nai, non-streaming |

## Recommendation (build order)

1. **Phase 1:** sherpa-onnx + Vosk bn streaming int8 (nije quantize, nije
   WER test) + Android system TTS. Vivo Y21-e age test: (i) system TTS-e
   Bangla voice ache kina, (ii) ASR real-time factor, (iii) dialect/
   spontaneous kothay WER kemon.
2. **Phase 2:** Piper int8 experiment — shune quality pass korle bundle
   (~75 MB total), na korle optional first-run download hishebe rakho.
3. Licence file APK-te rakho: Apache-2.0 (sherpa, Vosk), MIT (ONNX
   Runtime), CC BY-SA 4.0 + CMU notice (Piper voice, jodi use hoy),
   GPL check (espeak-ng-data).
4. Whisper ekdom-i na Bangla-r jonno — size/licence bhalo holeo kajer na.

## Sources (verify kora)

- Whisper MIT + params: openai/whisper README (search result-e verified)
- ggml size: ggerganov/whisper.cpp HF listing (tiny 77.7 MB, base 148 MB,
  tiny-q5_1 32.2 MB, base-q5_1 59.7 MB)
- Whisper Bangla WER: TinyASR FLEURS benchmark table (tiny 182.9 / base
  150.9 / small 114.5); vocalis-labs issue 30-clip measurement (>100%)
- Vosk classic list-e Bangla nai: https://alphacephei.com/vosk/models.html
  (puro page pora)
- Vosk bn streaming: https://huggingface.co/alphacep/vosk-model-small-streaming-bn/tree/main
  (94.4 MB, v0.60); sherpa pack ~83 MB; int8 ~29 MB + WER 19.1% (vocalis)
- Piper bn size: rhasspy/piper-voices file listing, 76,782,515 B;
  licence: OHF-Voice piper1-gpl `docs/COMMERCIAL_USE.md`
  (CC BY-SA 4.0 + CMU Indic); CER: indic-tiny-tts-bengali model card
- sherpa-onnx: k2-fsa docs (arm64 .so size), Apache-2.0, Android example
- SayedShaun Bangla Zipformer: HF space/model card (int8 71 MB, WER 14.4%,
  CC BY-SA 4.0)

**Unverified / build step-e confirm korte hobe:** sherpa AAR-er bortoman
asol size, `vits-piper-bn_BD-google-medium` tarball ache kina, Piper int8
quality, Vivo Y21-e system Bangla TTS + ASR speed.
