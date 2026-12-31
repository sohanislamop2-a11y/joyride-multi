# Voxa Heavy Fish Assets — Report

Date: 2027-01-01. Nijer code diye banano (PIL drawing, 2x supersampling + LANCZOS downscale). Bahirer kono chobi/asset neowa hoyni — licence pura nijer. Generator: `fish-assets-generator.py` (ei folder-e). Rong FishView.kt-r palette-r sathe milano: body (255,150,60), belly (255,205,140), fin (230,90,40), stripe teal (20,140,150).

## Animation frame sequence (app intro)
- Path: `src/main/assets/fish/fish_frame_000.png` … `fish_frame_047.png`
- **48 frame, prottekta 512x512 RGBA transparent PNG, 48/48 unique hash** — duplicate/padding na, prottek frame alada kore aka.
- Loop animation (frame 047 -> 000 smooth): lej wag 2 beat/loop, shorir bend, bob + tilt, pectoral/dorsal fin flap, mukh khola-bondho (3 puff/loop), chokh pitpit frame ~15 ar ~39-e, chokher moni nara, 9ta bubble upore utha (wrap-around), seaweed dol khawa.
- Suggested playback: 24 fps-e 2 second loop; 12 fps-e 4 second slow intro.
- `fish_contact_sheet.png` 1536x1024 — 24 frame-er preview grid (QA-r jonno).

## Icon
- `res/mipmap-mdpi|hdpi|xhdpi|xxhdpi|xxxhdpi/ic_launcher.png` + `ic_launcher_round.png`: 48/72/96/144/192 px.
- `res/drawable-nodpi/ic_launcher_foreground.png` 432x432 transparent + `ic_launcher_background.png` 432x432 (adaptive icon jora).
- `res/drawable-nodpi/ic_launcher_playstore_512.png` 512x512.

## Splash
- `res/drawable-nodpi/splash_1080x1920.png` 1080x1920, `splash.png` 720x1280. Mach + bubble + seaweed + balu + "VOXA / Bangla Voice Agent" lekha.

## Note
- AndroidManifest.xml / onno karo file chowa hoyni. Icon app-e lagate manifest-e `android:icon="@mipmap/ic_launcher"` ar `android:roundIcon="@mipmap/ic_launcher_round"` jog korte hobe (parent/integrator-r kaj).
- Frame gulo transparent, jekono background-er upore bosano jabe.

## Exact size table
| File | Dimensions | Mode | Bytes |
|---|---|---|---|
| `intro-preview/fish_contact_sheet.png` | 1536x1024 | RGB | 614608 |
| `src/main/assets/fish/fish_frame_000.png` | 512x512 | RGBA | 67862 |
| `src/main/assets/fish/fish_frame_001.png` | 512x512 | RGBA | 74187 |
| `src/main/assets/fish/fish_frame_002.png` | 512x512 | RGBA | 75333 |
| `src/main/assets/fish/fish_frame_003.png` | 512x512 | RGBA | 76455 |
| `src/main/assets/fish/fish_frame_004.png` | 512x512 | RGBA | 77528 |
| `src/main/assets/fish/fish_frame_005.png` | 512x512 | RGBA | 76920 |
| `src/main/assets/fish/fish_frame_006.png` | 512x512 | RGBA | 78068 |
| `src/main/assets/fish/fish_frame_007.png` | 512x512 | RGBA | 76507 |
| `src/main/assets/fish/fish_frame_008.png` | 512x512 | RGBA | 74577 |
| `src/main/assets/fish/fish_frame_009.png` | 512x512 | RGBA | 77592 |
| `src/main/assets/fish/fish_frame_010.png` | 512x512 | RGBA | 75828 |
| `src/main/assets/fish/fish_frame_011.png` | 512x512 | RGBA | 77863 |
| `src/main/assets/fish/fish_frame_012.png` | 512x512 | RGBA | 77055 |
| `src/main/assets/fish/fish_frame_013.png` | 512x512 | RGBA | 76810 |
| `src/main/assets/fish/fish_frame_014.png` | 512x512 | RGBA | 74795 |
| `src/main/assets/fish/fish_frame_015.png` | 512x512 | RGBA | 75901 |
| `src/main/assets/fish/fish_frame_016.png` | 512x512 | RGBA | 74340 |
| `src/main/assets/fish/fish_frame_017.png` | 512x512 | RGBA | 75866 |
| `src/main/assets/fish/fish_frame_018.png` | 512x512 | RGBA | 75234 |
| `src/main/assets/fish/fish_frame_019.png` | 512x512 | RGBA | 76768 |
| `src/main/assets/fish/fish_frame_020.png` | 512x512 | RGBA | 76922 |
| `src/main/assets/fish/fish_frame_021.png` | 512x512 | RGBA | 73348 |
| `src/main/assets/fish/fish_frame_022.png` | 512x512 | RGBA | 76226 |
| `src/main/assets/fish/fish_frame_023.png` | 512x512 | RGBA | 74134 |
| `src/main/assets/fish/fish_frame_024.png` | 512x512 | RGBA | 67868 |
| `src/main/assets/fish/fish_frame_025.png` | 512x512 | RGBA | 74452 |
| `src/main/assets/fish/fish_frame_026.png` | 512x512 | RGBA | 75813 |
| `src/main/assets/fish/fish_frame_027.png` | 512x512 | RGBA | 73068 |
| `src/main/assets/fish/fish_frame_028.png` | 512x512 | RGBA | 76173 |
| `src/main/assets/fish/fish_frame_029.png` | 512x512 | RGBA | 73285 |
| `src/main/assets/fish/fish_frame_030.png` | 512x512 | RGBA | 73815 |
| `src/main/assets/fish/fish_frame_031.png` | 512x512 | RGBA | 73283 |
| `src/main/assets/fish/fish_frame_032.png` | 512x512 | RGBA | 72775 |
| `src/main/assets/fish/fish_frame_033.png` | 512x512 | RGBA | 75994 |
| `src/main/assets/fish/fish_frame_034.png` | 512x512 | RGBA | 73305 |
| `src/main/assets/fish/fish_frame_035.png` | 512x512 | RGBA | 73731 |
| `src/main/assets/fish/fish_frame_036.png` | 512x512 | RGBA | 74640 |
| `src/main/assets/fish/fish_frame_037.png` | 512x512 | RGBA | 75131 |
| `src/main/assets/fish/fish_frame_038.png` | 512x512 | RGBA | 72706 |
| `src/main/assets/fish/fish_frame_039.png` | 512x512 | RGBA | 71935 |
| `src/main/assets/fish/fish_frame_040.png` | 512x512 | RGBA | 71736 |
| `src/main/assets/fish/fish_frame_041.png` | 512x512 | RGBA | 73540 |
| `src/main/assets/fish/fish_frame_042.png` | 512x512 | RGBA | 75620 |
| `src/main/assets/fish/fish_frame_043.png` | 512x512 | RGBA | 72983 |
| `src/main/assets/fish/fish_frame_044.png` | 512x512 | RGBA | 74945 |
| `src/main/assets/fish/fish_frame_045.png` | 512x512 | RGBA | 74186 |
| `src/main/assets/fish/fish_frame_046.png` | 512x512 | RGBA | 73131 |
| `src/main/assets/fish/fish_frame_047.png` | 512x512 | RGBA | 74168 |
| `src/main/res/mipmap-mdpi/ic_launcher.png` | 48x48 | RGBA | 4411 |
| `src/main/res/mipmap-mdpi/ic_launcher_round.png` | 48x48 | RGBA | 4411 |
| `src/main/res/mipmap-hdpi/ic_launcher.png` | 72x72 | RGBA | 9386 |
| `src/main/res/mipmap-hdpi/ic_launcher_round.png` | 72x72 | RGBA | 9386 |
| `src/main/res/mipmap-xhdpi/ic_launcher.png` | 96x96 | RGBA | 14544 |
| `src/main/res/mipmap-xhdpi/ic_launcher_round.png` | 96x96 | RGBA | 14544 |
| `src/main/res/mipmap-xxhdpi/ic_launcher.png` | 144x144 | RGBA | 25334 |
| `src/main/res/mipmap-xxhdpi/ic_launcher_round.png` | 144x144 | RGBA | 25334 |
| `src/main/res/mipmap-xxxhdpi/ic_launcher.png` | 192x192 | RGBA | 36747 |
| `src/main/res/mipmap-xxxhdpi/ic_launcher_round.png` | 192x192 | RGBA | 36747 |
| `src/main/res/drawable-nodpi/ic_launcher_background.png` | 432x432 | RGBA | 7047 |
| `src/main/res/drawable-nodpi/ic_launcher_foreground.png` | 432x432 | RGBA | 43159 |
| `src/main/res/drawable-nodpi/ic_launcher_playstore_512.png` | 512x512 | RGBA | 111451 |
| `src/main/res/drawable-nodpi/splash.png` | 720x1280 | RGB | 111368 |
| `src/main/res/drawable-nodpi/splash_1080x1920.png` | 1080x1920 | RGB | 169528 |

**TOTAL 64 files 4822407 bytes**
