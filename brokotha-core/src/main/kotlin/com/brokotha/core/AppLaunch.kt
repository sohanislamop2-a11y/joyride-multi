package com.brokotha.core

// App kholar package candidate: prothome chaowa package, na mille bikolpo
// (Lite/Business/OEM variant). Pure logic, Android import nai, test kora jay.
//
// Asol bug (Boss phone test 2027-01-01): WhatsApp/Facebook khulto na.
// Karon package naam vul na — Android 11+ package visibility: targetSdk 37
// app manifest <queries>-e na thaka app dekhte pay na, tai
// getLaunchIntentForPackage("com.whatsapp") null dito. Fix manifest-e
// MAIN/LAUNCHER query + chena package-gulo; ekhane bikolpo candidate.
object AppLaunch {

    private val alternates: Map<String, List<String>> = mapOf(
        "com.whatsapp" to listOf("com.whatsapp.w4b"),
        "com.facebook.katana" to listOf("com.facebook.lite"),
        "com.facebook.orca" to listOf("com.facebook.mlite"),
        "com.android.camera" to listOf(
            "com.vivo.camera", "com.android.camera2", "com.google.android.GoogleCamera",
        ),
        "com.android.camera2" to listOf("com.vivo.camera", "com.android.camera"),
        "com.android.deskclock" to listOf(
            "com.google.android.deskclock", "com.vivo.alarmclock",
        ),
        "com.google.android.deskclock" to listOf(
            "com.android.deskclock", "com.vivo.alarmclock",
        ),
        "com.vivo.gallery" to listOf(
            "com.google.android.apps.photos", "com.android.gallery3d",
        ),
        "com.android.calculator2" to listOf(
            "com.vivo.calculator", "com.google.android.calculator",
        ),
        "com.google.android.calendar" to listOf("com.vivo.calendar", "com.android.calendar"),
        "com.google.android.dialer" to listOf("com.android.dialer", "com.vivo.dialer"),
        "com.google.android.contacts" to listOf("com.android.contacts", "com.vivo.contacts"),
        "com.google.android.apps.messaging" to listOf("com.android.mms", "com.vivo.mms"),
        "com.android.soundrecorder" to listOf("com.vivo.soundrecorder"),
        "com.zhiliaoapp.musically" to listOf("com.ss.android.ugc.trill"),
        "org.telegram.messenger" to listOf("org.telegram.messenger.web"),
    )

    /** Chaowa package age, tarpor bikolpo; duplicate/blank bad. */
    fun candidates(packageName: String): List<String> {
        val first = packageName.trim()
        if (first.isEmpty()) return emptyList()
        return (listOf(first) + alternates[first].orEmpty()).distinct()
    }
}
