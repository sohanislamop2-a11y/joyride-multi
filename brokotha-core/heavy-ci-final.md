# Voxa Heavy Final 2 — JitPack + Model Step build.yml-te

Date: 2027-01-01 (Asia/Dhaka)
Repo: `~/workspace/bangla-voice-agent/joyride-multi`
Bodlano file shudhu 2ta (repo-te). Commit/push kora hoyni.

## 1. `settings.gradle.kts` — JitPack jog

`dependencyResolutionManagement`-er repositories-e jog kora hoiche
(`FAIL_ON_PROJECT_REPOS` thakay ekhanei bosate hoy):

```kotlin
// JitPack: sherpa-onnx (com.github.k2-fsa.sherpa-onnx) Maven Central-e nai.
repositories { mavenCentral(); google(); maven { url = uri("https://jitpack.io") } }
```

Note: `include(":brokotha-core")` line-ta age thekei working tree-te
uncommitted chilo — ei task-e jog kora hoyni, git diff-e dekhabe.

## 2. `.github/workflows/build.yml` — model download+sha256 step

`brokotha-core.yml` theke 39 line **verbatim** (script diye extract kore,
haate type na) `apk` job-e checkout-er pore, setup-java/Build-er age
bosano hoiche:

1. **Cache offline Bangla model (Vosk bn)** — `actions/cache@v4`,
   path `brokotha-core/src/main/assets/model`,
   key `vosk-bn-501097ae5257e5859d7956b50e4ba53a3f2be106`.
2. **Download + verify offline Bangla model (Vosk bn, Apache-2.0)** —
   pinned revision `501097ae5257e5859d7956b50e4ba53a3f2be106` theke
   7 file `brokotha-core/src/main/assets/model/`-e (encoder/decoder/
   joiner.onnx, tokens.txt, bpe.model, unigram_500.vocab,
   MODEL-README.md), prottektar sha256 `sha256sum -c` miliye tobei mv;
   cache thakle download skip, checksum tobuo protibar mile.

`checks` job-e bosano hoyni — unit test/lint-e model lage na, shudhu
release APK (`apk` job, `assembleRelease`) tei model dhukbe. Etei
heavy-model-ci.md §4-er "release APK-te model thakbe na" sotorkota
shesh holo.

## 3. Verify (chaliye dekha)

- PyYAML parse: `build.yml` OK (jobs: apk, checks),
  `brokotha-core.yml` OK (jobs: compile).
- apk step order: checkout → Cache model → Download+verify model →
  setup-java → SDK licenses → signing key → Build → … (model Build-er age ✅).
- sha256 parity: build.yml-te 7ta hash, source brokotha-core.yml-teo 7ta,
  order shoho identical ✅.
- `DEST="brokotha-core/src/main/assets/model"` download script-e ache ✅.
- Scoped git diff: build.yml +40 line (shudhu model block),
  settings.gradle.kts-e shudhu JitPack line+comment (amar ongsho).

## Baki sotorkota (ei task-er baire)

- Repo-r `brokotha-core/build.gradle.kts`-e ekhono sherpa-onnx
  dependency/`noCompress onnx`/`abiFilters` nai (workspace copy-te ache,
  heavy-build-config.md) — sync na hole JitPack repo thakleo sherpa
  APK-te dhukbe na, ar model compressed asset hishebe jabe.
- Asol proman prothom CI build: JitPack theke sherpa resolve +
  model shoho APK size. Local gradle build chalano hoyni (scope: 2 file).
