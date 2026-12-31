pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    // JitPack: sherpa-onnx (com.github.k2-fsa.sherpa-onnx) Maven Central-e nai.
    repositories { mavenCentral(); google(); maven { url = uri("https://jitpack.io") } }
}
rootProject.name = "Joyride"
include(":app")
include(":brokotha-core")
