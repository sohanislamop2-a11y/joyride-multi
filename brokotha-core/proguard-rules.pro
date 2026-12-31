# Voxa (brokotha-core) release ProGuard/R8 rules.
# Minify on korar por JNI class rename hole native side class khuje pabe na,
# release APK crash korbe (debug thik thakbe) — tai sherpa-onnx pura keep.

# sherpa-onnx Kotlin/Java API: JNI diye native code ei class/method naam
# dhore dake, tai naam bodlano jabe na. Package duita spelling-i rakha
# holo (version onujayi com.k2fsa / org.k2fsa dutai dekha geche).
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keep class org.k2fsa.sherpa.onnx.** { *; }
-dontwarn com.k2fsa.sherpa.onnx.**
-dontwarn org.k2fsa.sherpa.onnx.**

# Jekono class-e native method thakle tar naam + signature keep.
-keepclasseswithmembernames class * {
    native <methods>;
}

# Crash report pora jay emon rakho (size khoroch pray nai).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
