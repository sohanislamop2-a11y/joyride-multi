// BroKotha core app module. Clean-room build file: plain Android + Kotlin,
// no third-party runtime dependencies. The Kotlin sources live in
// src/main/kotlin (package com.brokotha.core); unit tests in src/test/kotlin.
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
        versionCode = 1
        versionName = "0.1.0"
    }

    sourceSets.named("main") {
        kotlin.directories.add("src/main/kotlin")
    }
    sourceSets.named("test") {
        kotlin.directories.add("src/test/kotlin")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
    testImplementation("junit:junit:4.13.2")
}

// Copy the release APK to <root>/dist/brokotha-0.1.0.apk so the existing
// release workflow publishes it from dist/* alongside the other APK.
tasks.matching { it.name == "assembleRelease" }.configureEach {
    doLast {
        val apk = layout.buildDirectory
            .file("outputs/apk/release/brokotha-core-release.apk").get().asFile
        val distDir = rootProject.layout.projectDirectory.dir("dist").asFile
        distDir.mkdirs()
        apk.copyTo(distDir.resolve("brokotha-0.1.0.apk"), overwrite = true)
    }
}
