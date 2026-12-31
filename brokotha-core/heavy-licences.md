# Voxa Heavy Final 3 — Licence file report

Date: 2027-01-01 (Asia/Dhaka)

## Ki banano holo

1. **`src/main/assets/LICENSES.txt`** (app assets-e, APK-r bhetore jabe) —
   exact attribution + full licence text shoho.
2. **Ei report** (`heavy-licences.md`).

## LICENSES.txt-e ja ache (exact attribution)

| # | Component | Copyright holder | Licence | Source |
|---|---|---|---|---|
| 1 | `vosk-model-small-streaming-bn` v0.60 (Bengali Zipformer ONNX: encoder/decoder/joiner/tokens) | Alpha Cephei Inc. (Vosk) | **Apache-2.0** | huggingface.co/alphacep/vosk-model-small-streaming-bn, pinned revision `501097ae5257e5859d7956b50e4ba53a3f2be106` |
| 2 | sherpa-onnx runtime (JNI/C/CXX native libs) | k2-fsa / Next-gen Kaldi team | **Apache-2.0** | github.com/k2-fsa/sherpa-onnx |
| 3 | ONNX Runtime (`libonnxruntime.so`, sherpa AAR-er bhetore bundled) | Microsoft Corporation | **MIT** | github.com/microsoft/onnxruntime |
| 4 | Fish frames (48), icon, splash, sound (6 WAV) | Voxa project (Md Sohan Islam) — nijer original kaj | All rights reserved (open-source na) | Nijer code: `fish-assets-generator.py` (PIL drawing), sound Python synthesis (wave/math) — bahirer chobi/sample nai |

- Apache-2.0-r **full text** (Section 1–9 + Appendix) ar MIT-r full text
  LICENSES.txt-er sheshe bosano ache — Apache 4(a) onujayi licence copy
  deowa badhyotamulok, tai shudhu naam/URL diye rakha hoyni.
- **Modification notice** (Apache 4(b)): model ekhon unmodified
  redistributed; bhabishyate int8-quantized encoder ele seta modified file
  hisebe notice-e age thekei bola ache. sherpa-onnx unmodified use.
- Model card preserve: CI `MODEL-README.md` assets/model-e rakhe
  (`heavy-model-ci.md`), LICENSES.txt-e setar ullekh ache.
- JUnit (testImplementation) APK-te jay na, tai LICENSES.txt-e nai.

## Jachai

- Model licence/revision: `heavy-model-ci.md` theke (HF cardData
  `apache-2.0` confirm kora, pinned revision + sha256 shoho).
- sherpa-onnx Apache-2.0 + ONNX Runtime MIT: `heavy-research-voice.md`
  Section 4 + Recommendation 3 theke (research nijei ei licence file
  APK-te rakhte bolechilo).
- Fish/sound nijer: `heavy-fish-assets.md` (PIL drawing, bahirer asset
  nai) + `heavy-sound-assets.md` (original synthesis, no samples) theke.
- File disk-e ache, size mepe report-er niche deowa holo.

## Sotorkota / parent-er sidhanto lagbe

1. ⚠️ **sherpa-onnx version mismatch:** `build.gradle.kts`-e
   `v1.13.5`, kintu `heavy-model-ci.md` verify koreche latest **v2.0.4**
   (AAR sha256 shoho). LICENSES.txt-e tai version pin kora hoyni
   (bhul version attribution-e bosano thik hoto na) — gradle version
   thik hole chaile LICENSES.txt-e version line jog kora jabe.
2. `assets/model/` ekhono disk-e nai (CI download kore) — LICENSES.txt
   assets root-e ache bole model thakuk na thakuk APK-te jabei.
3. Piper TTS ekhon nai, tai tar CC BY-SA 4.0 + CMU notice ekhono
   jog kora hoyni. Piper ele LICENSES.txt-e notun section lagbei
   (research Section 3-r sotorkota) — na dile licence bhongo hobe.
4. App-er bhetore LICENSES.txt dekhanor UI (Settings-e "Licences"
   button) ekhono nai — file APK-te thaka-i licence-er shorto puron
   kore, kintu user-ke dekhano bhalo practice; parent chaile pore.
