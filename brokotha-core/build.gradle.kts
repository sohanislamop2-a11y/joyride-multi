// BroKotha core app module (Voxa). Android + Kotlin, offline voice-er jonno
// sherpa-onnx runtime dependency ache (niche dependencies dekho).
// The Kotlin sources live in src/main/kotlin (package com.brokotha.core);
// unit tests in src/test/kotlin.
// AGP 9-e Kotlin built-in, alada kotlin-android plugin lagbe na
// (app module-o tai kore). Plugin dile configuration fail kore.
plugins {
    id("com.android.application")
}

android {
    namespace = "com.brokotha.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.brokotha.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 4
        versionName = "0.3.0"

        // Shudhu arm64-v8a: Vivo Y21 (Helio P35) arm64, tai etai target.
        // armeabi-v7a jog korle sherpa-onnx native .so abar ~15-17 MB raw
        // barbe (APK compressed-e ~48 MB theke ~57 MB, install-e puro
        // +15-17 MB), Y21-te kono labh nai, ar pore Piper TTS-er jonno
        // budget-er jayga kome jabe. Tai v7a ekhon na;
        // 32-bit phone support lagle niche line-e "armeabi-v7a" jog koro.
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    sourceSets.named("main") {
        kotlin.directories.add("src/main/kotlin")
    }
    sourceSets.named("test") {
        kotlin.directories.add("src/test/kotlin")
    }

    androidResources {
        // openFd()/mmap diye pora file APK-te uncompressed thakte hoy:
        //  - "onnx": offline voice model (assets/model/*.onnx)
        //  - "wav":  SoundFx assets.openFd() diye bajay
        //  - "png":  fish frame, decode-er somoy extra unzip khoroch nai
        // Model/PNG emnitei pray compress hoy na, tai size khoti kom.
        noCompress += listOf("onnx", "wav", "png")
    }

    packaging {
        jniLibs {
            // .so APK-te compressed thakbe, install-er somoy extract hobe:
            // sherpa-onnx native ~19 MB raw, compressed-e download ~9-11 MB.
            // Direct APK (GitHub release) distribution-e etai size bachay.
            useLegacyPackaging = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        release {
            // sherpa-onnx ashar por minify must: na hole obebharito code
            // shoho APK boro thake. JNI class keep-rule proguard-rules.pro-te
            // ache — na hole release crash, debug thik (chora faad).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // No release key yet: sign with the debug key so the APK installs.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    // CI lint alada job-e chole; compile howa APK lint-e atkabe na.
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    // sherpa-onnx offline voice runtime (Apache-2.0): Bangla streaming
    // ASR (Vosk Zipformer) + pore Piper TTS ek runtime-ei cholbe.
    // ⚠️ k2-fsa Maven Central-e artifact publish kore na, eta JitPack
    // coordinate. settings.gradle.kts-er dependencyResolutionManagement
    // repositories-e jitpack jog korte hobe (ei file-er baire, tai ekhane
    // kora jay nai):
    //     maven { url = uri("https://jitpack.io") }
    // Oita chara build dependency resolve-e fail korbe.
    implementation("com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v2.0.4")

    testImplementation("junit:junit:4.13.2")
}

// Copy the release APK to <root>/dist/voxa-0.3.0.apk so the existing
// release workflow publishes it from dist/* alongside the other APK.
tasks.matching { it.name == "assembleRelease" }.configureEach {
    doLast {
        val apk = layout.buildDirectory
            .file("outputs/apk/release/brokotha-core-release.apk").get().asFile
        val distDir = rootProject.layout.projectDirectory.dir("dist").asFile
        distDir.mkdirs()
        apk.copyTo(distDir.resolve("voxa-0.3.0.apk"), overwrite = true)
    }
}
