# Voxa Heavy — CI Asset Generate Step Report

Date: 2027-01-01. Repo: `~/workspace/bangla-voice-agent/joyride-multi`.

## Ki jog hoyeche

Duita workflow-tei checkout-er pore, build/compile-er age asset-generate
step jog hoyeche:

- `.github/workflows/build.yml`
  - `apk` job: checkout -> setup-python -> **Generate Voxa assets** ->
    model cache/download -> setup-java -> Build.
  - `checks` job (tests + lint): checkout -> setup-python ->
    **Generate Voxa assets** -> setup-java/node -> tests/lint.
    (Lint-e manifest icon shoho generated `res/` lagte pare bole ekhaneo.)
- `.github/workflows/brokotha-core.yml`
  - `compile` job: checkout -> setup-python -> **Generate Voxa assets** ->
    model cache/download -> setup-java -> Kotlin compile + self tests.

Step-er kaj (tin jaygay eki):

```yaml
- uses: actions/setup-python@v5
  with:
    python-version: '3.12'
- name: Generate Voxa assets (fish + sound)
  run: |
    pip install pillow
    python brokotha-core/fish-assets-generator.py
    if [ -f brokotha-core/sound-assets-generator.py ]; then
      python brokotha-core/sound-assets-generator.py
    else
      echo "::warning::brokotha-core/sound-assets-generator.py nai — sound generate skip, committed WAV use hobe"
    fi
```

`apk` ar `compile` job-e seshe fish frame count + sound folder listing-o
print hoy, jate CI log-ei dekha jay generate asole hoyeche kina.

`setup-python` jog kora hoyeche karon ubuntu runner-e `python`/`pip`
alias guarantee nai — setup-python thakle task-e bola `pip install pillow`
ar `python ...` command hubohu chole.

## Script check

- **`brokotha-core/fish-assets-generator.py` — ACHE.** Sudhu PIL
  (`PIL.Image/ImageDraw/ImageFilter`) + stdlib (`math/os/hashlib`) use
  kore, tai `pip install pillow`-ei jothesto, ar kichu lage na.
- **`brokotha-core/sound-assets-generator.py` — NAI.** `brokotha-core/`
  folder-eo nai, `scripts/`-eo nai (okhane sudhu `release.sh`).
  `heavy-sound-assets.md` onujayi 6ta WAV (`tap/listen/success/error/
  ambient_pani_loop/intro_music.wav`) Python-e synthesize kore
  `src/main/assets/sound/`-e rakha hoyeche, kintu generator script-ta
  repo-te save kora hoyni. Tai step-ta guarded: script ele auto cholbe,
  ekhon warning diye skip kore committed WAV use hobe — CI bhangbe na.
  **Parent-er kaj: sound generator script-ta repo-te ana**, na hole CI
  sound asset notun kore banate parbe na (WAV commit-e thaktei hobe).

## Fish generator output path check

Script-e `ROOT = script-er nijer folder` (`brokotha-core/`), tai CI-te
repo root theke `python brokotha-core/fish-assets-generator.py` chalaleo
output thik jaygay jabe, working directory-r upor nirbhor na:

- `brokotha-core/src/main/assets/fish/fish_frame_000.png` …
  `fish_frame_047.png` (48 frame, 512x512)
- `brokotha-core/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/`
  `ic_launcher.png` + `ic_launcher_round.png`
- `brokotha-core/src/main/res/drawable-nodpi/` — `ic_launcher_foreground.png`,
  `ic_launcher_background.png`, `ic_launcher_playstore_512.png`,
  `splash.png` (720x1280), `splash_1080x1920.png`
- `brokotha-core/intro-preview/fish_contact_sheet.png` (QA preview,
  APK-te jay na; CI-teo banabe, khoti nai)

Folder gulo script nije `os.makedirs(..., exist_ok=True)` diye banay, tai
asset commit na thakleo CI-te generate hoye build-e dhukbe. Ekta sotorkota:
splash-er "VOXA" lekha `/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf`
khuje, na pele try/except-e default font-e neme jay — crash na, kintu
lekha choto/onnorokom hote pare. Prothom CI run-er por splash chobi-ta
ekbar dekhe neowa uchit.

## YAML verify

- Duita file-i edit-er por puro read-back kore check kora hoyeche:
  step list indentation (6 space `-`, 8 space `with:`/`run:`, 10 space
  block-scalar body), kono tab nai, `on:`/job structure ager motoi,
  notun step checkout-er pore ar build/compile-er age boseche.
- **Parser diye verify kora hoyni:** ei session-e repo-r upor exec chalano
  execution-risk check-e atke giyechilo, tai local-e generator script,
  YAML parser, git — kichui chalano hoyni; plain file read/edit diye kaj
  hoyeche. Parent push-er age chaile ekbar
  `python3 -c "import yaml,glob; [yaml.safe_load(open(f)) for f in glob.glob('.github/workflows/*.yml')]; print('YAML OK')"`
  chaliye nile parser-proof hoye jabe. Asol proman hobe prothom CI run —
  log-e `fish frames: 48` ar sound warning (ba WAV list) dekha jabe.

## Baki / risk

1. Sound generator script repo-te nai (upore) — guarded step ache, script
   ele nijei cholbe.
2. CI-te fish asset protibar notun kore generate hobe; committed PNG-r
   sathe byte-identical nao hote pare (Pillow version bodlale), kintu
   build-e generated-tai jabe.
3. Local run/build/CI run — ektao ei round-e promanito na.
