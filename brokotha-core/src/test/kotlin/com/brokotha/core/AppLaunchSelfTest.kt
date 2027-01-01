package com.brokotha.core

// App khola bug self-test (Boss phone test 2027-01-01: WhatsApp/Facebook
// khulto na). Candidate order + parser package thik kina.
// Chalano: java -cp <jar> com.brokotha.core.AppLaunchSelfTest
object AppLaunchSelfTest {

    @JvmStatic
    fun main(args: Array<String>) {
        var pass = 0
        fun check(name: String, ok: Boolean) {
            check(ok) { "FAIL: $name" }
            pass++
            println("PASS: $name")
        }
        fun pkg(raw: String): String? =
            ((BanglaCommandParser.parse(raw) as? ParsedCommand.Local)?.action
                as? CoreAction.OpenApp)?.packageName

        check("whatsapp package", pkg("whatsapp kholo") == "com.whatsapp")
        check("whatsapp bangla", pkg("হোয়াটসঅ্যাপ খোলো") == "com.whatsapp")
        check("facebook package", pkg("facebook kholo") == "com.facebook.katana")
        check("facebook bangla", pkg("ফেসবুক খোলো") == "com.facebook.katana")
        check(
            "whatsapp candidate age asol",
            AppLaunch.candidates("com.whatsapp") ==
                listOf("com.whatsapp", "com.whatsapp.w4b"),
        )
        check(
            "facebook lite bikolpo",
            AppLaunch.candidates("com.facebook.katana") ==
                listOf("com.facebook.katana", "com.facebook.lite"),
        )
        check(
            "camera vivo bikolpo ache",
            "com.vivo.camera" in AppLaunch.candidates("com.android.camera"),
        )
        check("blank package khali", AppLaunch.candidates("  ").isEmpty())
        check(
            "unknown package ektai",
            AppLaunch.candidates("com.example.app") == listOf("com.example.app"),
        )
        check(
            "duplicate nai",
            AppLaunch.candidates("com.android.camera2").distinct().size ==
                AppLaunch.candidates("com.android.camera2").size,
        )
        println("AppLaunchSelfTest: $pass PASS")
    }
}
