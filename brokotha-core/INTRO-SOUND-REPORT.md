# Voxa Intro + Sound Report (2027-01-01)

## Intro — exact 3 minute 30 second
- `IntroActivity.kt` 510 line, LAUNCHER ekhon IntroActivity.
- 14 scene x 15 sec = **210 sec exact**. Auto-advance, pause hole timer pause.
- Proti scene alada gradient, FishView mach, Bangla title/body, progress bar,
  Bangla onke baki somoy, boro Skip ("বাদ দাও ⏭") sobsomoy, Back/Next.
- Skip ba sesh hole `intro_seen=true` — porer bar intro ar ashe na, soja MainActivity.
- Scene: স্বাগতম, বাংলায় বললেই হবে, মাছটা তোমাকে বোঝাবে, লোকাল কমান্ড,
  স্মার্ট সাহায্য, রুটিন, স্ক্রিন দেখে কাজ, অ্যাক্সেসিবিলিটি, নিরাপত্তা,
  STOP, লগইন/ট্রায়াল, প্রাইভেসি, টিপস, শুরু করি।

## Sound — jore suna jabe
- `SoundFx.kt` 205 line rewrite: MediaPlayer asset wav full volume (1.0),
  tap/listen/success/error alada file (peak -1.1 dBFS, nijei loud).
- Asset na pele ToneGenerator fallback volume 70 -> **100**.
- `introMusicStart/Stop`: intro_music loop full + ambient pani loop 0.25.
- build.gradle.kts-e `androidResources { noCompress += "wav" }` add
  (openFd kaj korar jonno), dui copy-tei.

## Preview (design mock, phone screenshot na)
- intro-preview/scene1-welcome.png, scene2-voice-command.png, scene3-start.png
  (720x1280, fish asset frame use kore PIL diye banano).

## Sync / APK
- IntroActivity + SoundFx + AndroidManifest + sound assets baire copy theke
  `joyride-multi/brokotha-core/`-e sync kora hoiche.
- Version ready: app 0.6.9 (69), Voxa 0.2.0 (3), asset `voxa-0.2.0.apk`.
- Final APK link token-bad/local-train/heavy worker-der release-er sathe jabe;
  ei report lekhar somoy release push hoi nai, tai link invent kora hoi nai.
- Compile proof CI build-e pawa jabe (local-e kotlinc/android.jar nai);
  manual syntax/XML/scene-count check pass.
