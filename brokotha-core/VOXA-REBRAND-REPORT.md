# Voxa Rebrand Report

Boss order: app name Voxa, vitore Joy name bad.

## APK
- Voxa APK v0.1.1: https://github.com/sohanislamop2-a11y/joyride-multi/releases/download/v0.6.8/voxa-0.1.1.apk
- Release: https://github.com/sohanislamop2-a11y/joyride-multi/releases/tag/v0.6.8
- Size: 733,462 bytes (~0.7 MB), Android 8+
- Commit: 92b398b98e28584d6d7d71bb2be695c52caf472f
- GitHub Actions build success, release asset state: uploaded (GitHub API diye verify)
- Signing temporary debug key: ager build install thakle uninstall kore install korte hote pare
- Phone test Boss korbe, pass bola hoi nai

## Ki bodlano hoiche
- strings.xml: app_name ব্রোকথা → Voxa; accessibility description-e Voxa
- accessibility_service_config.xml: comment-e Voxa
- MainActivity.kt: UI title ব্রো কথা → Voxa; Accessibility status message-e Voxa
- CommandEngine.kt: Accessibility message-e Voxa
- brokotha-core/build.gradle.kts: versionCode 1→2, versionName 0.1.0→0.1.1, APK naam voxa-0.1.1.apk
- app/build.gradle.kts: versionCode 67→68, versionName 0.6.7→0.6.8 (release trigger)
- 4 agent alada file-e kaj koreche

## Ja bodlano hoi nai
- Package/applicationId: com.brokotha.app (update hobe)
- Mach character FishView untouched, or name Joy na; brokotha-core/src/main-e Joy/Joyride lekha nai (grep verify)
- Internal prefs/routine file/endpoint naam ager moto, data/token thakbe
- Release page-er title workflow theke ekhono "Joyride Multi 0.6.8" (workflow file edit permission nai), kintu app-er vitore Joy name nai
