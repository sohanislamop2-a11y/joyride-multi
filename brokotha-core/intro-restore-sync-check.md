# Voxa Intro Restore — Sync / Build Plan Check

Date: 2027-01-01 00:43 Asia/Dhaka (check run)
Scope: read-only diff check. No code edited, nothing pushed.

## Dui copy

- A (standalone): `~/workspace/bangla-voice-agent/brokotha-core/`
- B (repo copy): `~/workspace/bangla-voice-agent/joyride-multi/brokotha-core/`

B is inside the git repo `joyride-multi/` (has `.git`); A is not in a git repo.
`joyride-multi/settings.gradle.kts:8` has `include(":brokotha-core")`, so the
buildable / pushable copy is B. A is the working copy where reports/previews land.

## IntroActivity.kt — SAME ✅

Path in both: `src/main/kotlin/com/brokotha/core/IntroActivity.kt`

| | A | B |
|---|---|---|
| Size | 26168 bytes | 26168 bytes |
| Lines | 510 | 510 |
| mtime | Dec 31 18:40 | Dec 31 18:41 |
| md5 | `4a4517bf1e8d256c8406f8a9d45b72dc` | `4a4517bf1e8d256c8406f8a9d45b72dc` |
| sha256 | `d7277eca9b14da674d992b77d5a2decbb93c0236922d6d82aa8f7ec8a2b381b8` | same |

- `diff -u A B` → exit 0, no output (identical)
- `cmp A B` → identical

Content head confirms Voxa intro: 14 scene × 15s = 210s, `intro_seen` prefs,
Skip → MainActivity, FishView. No restore/sync needed for this file — it is
already in sync in both copies.

## Version kothay ache

Both copies, identical file `build.gradle.kts` (diff exit 0):

- `build.gradle.kts:18` — `versionCode = 3`
- `build.gradle.kts:19` — `versionName = "0.2.0"`
- Also hardcoded in the same file's assembleRelease copy task:
  output APK name `voxa-0.2.0.apk` (copied to `<root>/dist/`).
  ⚠️ Version bump korle ei APK naam-tao haate bodlate hobe, na hole
  purono naam-e publish hobe.
- `applicationId = "com.brokotha.app"`, `namespace = "com.brokotha.app"`,
  compileSdk/targetSdk 37, minSdk 26, Java 17.
- AndroidManifest-e kono version nai (Gradle thekei ashe) — thik ache.

## Tree-level sync obostha (`diff -rq A B`)

Code/src sync ache; shudhu A-te extra ache (B-te nai):

- Reports: `INTRO-SOUND-REPORT.md`, `VOXA-REBRAND-REPORT.md`,
  `heavy-build-plan.md`, `heavy-research-voice.md`, `heavy-sound-assets.md`
- `intro-preview/` folder
- `src/main/assets/fish`
- `src/main/res/drawable-nodpi`
- `src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}`

⚠️ Build plan warning: fish assets + launcher mipmaps + drawable-nodpi
shudhu A-te ache, B (repo/build copy)-te nai. B theke build/push korle
oi assets chara APK hobe (icon/fish missing hote pare, ba resource
reference thakle build fail). Push-er age A → B sync lagbe oi
folders-gulor jonno. IntroActivity nije sync ache, tai intro-restore
bolte alada kaj nai — kaj holo asset sync.

Git obostha (B repo): `brokotha-core/` ekhono untracked (`?? brokotha-core/`),
`.github/workflows/brokotha-core.yml` untracked, `settings.gradle.kts` modified.
Mane B copy ekhono commit/push hoyni.

## Sidhanto / next step (parent-er jonno)

1. IntroActivity: dui jaygay identical — restore lagbe na.
2. Version: `build.gradle.kts` line 18-19, `versionCode 3 / versionName "0.2.0"`,
   dui copy-tei same. Bump korle `voxa-0.2.0.apk` naam-o bodlao.
3. Build/push-er age A theke B-te sync koro: `src/main/assets/fish`,
   `src/main/res/drawable-nodpi`, `src/main/res/mipmap-*`
   (reports/preview sync na korleo build-e problem nai).
4. Ei check-e code edit/push kora hoyni.
