# Voxa Intro — Prothom Version Look Restore (2027-01-01)

Boss: notun colorful intro design chai na, prothom version look chai, lomba 3-4 minute.

## Ki bodlano hoiche
- `IntroActivity.kt` (dui copy-tei same): proti scene-er alada rong gradient bad.
- Sthir kalo background `rgb(5,5,5)`, majhe mach (FishView), sada lekha
  `rgb(230,230,230)`, halka grey detail `rgb(161,161,166)` — prothom version-er rong.
- Button: sada pill, kalo lekha "পরের ধাপ" / "শুরু করি"; Skip/Back dark pill `rgb(38,38,38)`.
- Side padding 30dp, title 24sp, body 15sp — prothom version-er map.

## Somoy
- 14 scene x 15 second = **210 second = 3 minute 30 second** exact, auto-advance.
- Skip sobsomoy ache, ekbar dekhle abar ashe na.

## Sound
- Full volume thakbe: intro music 1.0, tap/listen/success/error 1.0,
  fallback tone 100. Check: intro-restore-sound-check.md.

## Preview
- intro-preview/prothom-look-preview.png (design mock, phone screenshot na).

## Baki
- Final APK onno kajer (heavy/token) release-er sathe coordination-e asbe.
- Compile proof CI build-e, phone test Boss-er verdict.
