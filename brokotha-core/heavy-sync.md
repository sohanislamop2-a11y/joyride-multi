# Voxa Heavy Final 1 — Sync Report

Workspace `~/workspace/bangla-voice-agent/brokotha-core` (heavy asset/code) ar
repo `~/workspace/bangla-voice-agent/joyride-multi/brokotha-core` (local
train/intro worker) milano hoise. **Karo kaj haray nai** — union newa hoise,
kichu delete hoy nai (shudhu contact sheet asset theke preview-te soreche).

## Diff-e ja chilo

- **Shudhu workspace-e (heavy):** 48 fish frame (`src/main/assets/fish/`),
  icon/splash/mipmap res, `proguard-rules.pro`, `fish-assets-generator.py`,
  `intro-preview/`, heavy-*.md (8), INTRO-*.md (3), VOXA-REBRAND-REPORT.md,
  intro-restore-*.md (3).
- **Shudhu repo-te:** `src/main/assets/model/.gitignore` (94.4 MB offline
  model git-e na rakhar niyom; CI download+sha256 kore bosay).
- **Duitay-i chilo, alada version (4 file):** workspace version-i notun/boro,
  tai shetai rakha hoise —
  - `build.gradle.kts`: sherpa-onnx dependency, arm64-v8a abiFilter,
    noCompress onnx/wav/png, legacy jniLibs packaging, release minify+shrink.
  - `AndroidManifest.xml`: launcher icon + roundIcon.
  - `FishView.kt`: 48-frame animation + Canvas fallback (repo-te shudhu Canvas chilo).
  - `VoiceManager.kt`: online-age offline-fallback sherpa STT, partial/final
    alada (repo-te shudhu online SpeechRecognizer chilo).
- **Baki sob file** (BanglaCommand/local-train, IntroActivity, MainActivity,
  CommandEngine, test 3-ta, sound asset, report) duijaygay **hubohu ek** chilo —
  local train/intro worker-er kaj workspace-e age thekei chilo, tai haranor
  kichu chilo na.

## Ja kora hoise

1. Repo-r `assets/model/.gitignore` workspace-e copy.
2. `assets/fish/fish_contact_sheet.png` (614,608 B) APK asset theke soriye
   `intro-preview/fish_contact_sheet.png`-te rakha — APK ~0.6 MB halka.
   `fish-assets-generator.py` update: regen-e sheet ekhon preview folder-ei
   jay (asset-e ar dhukbe na), ar path script-relative (repo theke chalaleo
   repo-tei likhbe). heavy-fish-assets.md / heavy-build-config.md-er path
   reference-o update.
3. Workspace → repo full rsync (delete chara). **Verify: `diff -rq` empty —
   duita folder hubohu identical, 127 file, 9.0 MB kore.** Fish asset-e
   ekhon shudhu 48 frame.
4. Repo wiring (heavy code cholte lagbe, age baki chilo):
   - `joyride-multi/settings.gradle.kts`: JitPack maven repo jog
     (sherpa-onnx Maven Central-e nai — na hole dependency resolve fail).
   - `.github/workflows/brokotha-core.yml`: `settings.gradle.kts` push-eo
     CI trigger; `LocalCommandSelfTest` compile+run jog (local-train test
     age CI-te chilo na).

## Khola proshno / sotorko

- **sherpa-onnx version mismatch:** `build.gradle.kts`-e `v1.13.5`,
  `heavy-model-ci.md`-te `v2.0.4` bola. Konta thik, build worker-ke confirm
  korte hobe — sync-e ami bodlai nai.
- Build/APK ekhane chalano hoy nai (sync task); CI push holei prothom
  asol compile hobe. Repo-te brokotha-core ekhono untracked (`??`) —
  commit/push parent-er siddhanto.
