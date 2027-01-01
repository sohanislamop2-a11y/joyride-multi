package com.brokotha.core

// FeatureBatteryUpdate self-test: kotlinc diye chalalei bujha jabe
// battery/storage uttor + update check-er kotha thik ache kina.
// Android reader (readBattery/readStorage/checkUpdateNow) ekhane chole
// na — pure logic-i test hoy, status man BatteryManager-er asol man.
fun main() {
    var pass = 0
    fun check(name: String, ok: Boolean) {
        check(ok) { "FAIL: $name" }
        pass++
        println("PASS: $name")
    }
    val f = FeatureBatteryUpdate

    // ---- classify: battery ----
    check("battery bangla", f.classify("ব্যাটারি কত আছে") == BatteryUpdateKind.BATTERY)
    check("battery roman", f.classify("battery koto ache") == BatteryUpdateKind.BATTERY)
    check("charge percent", f.classify("charge koto percent") == BatteryUpdateKind.BATTERY)
    check("battery suffix", f.classify("ব্যাটারিটা কত") == BatteryUpdateKind.BATTERY)

    // ---- classify: storage ----
    check("storage bangla", f.classify("স্টোরেজ কত খালি আছে") == BatteryUpdateKind.STORAGE)
    check("jayga roman", f.classify("phone e jayga koto khali") == BatteryUpdateKind.STORAGE)
    check("memory roman", f.classify("memory koto baki ache") == BatteryUpdateKind.STORAGE)
    check("storage suffix", f.classify("storage-ta koto khali") == BatteryUpdateKind.STORAGE)

    // ---- classify: update check ----
    check("update bangla", f.classify("আপডেট আছে কিনা দেখো") == BatteryUpdateKind.UPDATE_CHECK)
    check("update roman", f.classify("update ache kina") == BatteryUpdateKind.UPDATE_CHECK)
    check("update check koro", f.classify("update check koro") == BatteryUpdateKind.UPDATE_CHECK)
    check("update check bangla", f.classify("আপডেট চেক করো") == BatteryUpdateKind.UPDATE_CHECK)
    check("notun version", f.classify("notun version esheche kina") == BatteryUpdateKind.UPDATE_CHECK)
    check("bare update", f.classify("update") == BatteryUpdateKind.UPDATE_CHECK)

    // ---- classify: null (ager parser/AI rasta) ----
    check("update koro action", f.classify("update koro") == null)
    check("install action", f.classify("notun update install koro") == null)
    check("download action", f.classify("update download koro") == null)
    check("battery settings", f.classify("ব্যাটারি সেটিংস খোলো") == null)
    check("storage settings", f.classify("storage settings kholo") == null)
    check("files open", f.classify("files kholo") == null)
    check("ram not storage", f.classify("ram koto khali ache") == null)
    check("version koto null", f.classify("version koto") == null)
    check("danger delete", f.classify("storage delete koro") == null)
    check("danger otp", f.classify("battery otp bolo") == null)
    check("negation", f.classify("battery koto na") == null)
    check("two commands", f.classify("battery ar storage koto") == null)
    check("two questions", f.classify("battery storage koto") == null)
    check("charge dao null", f.classify("phone charge dao") == null)
    check("empty null", f.classify("   ") == null)
    check("unrelated null", f.classify("youtube kholo") == null)

    // ---- batteryBangla ----
    check(
        "battery normal",
        f.batteryBangla(BatteryReading(80, 100, f.STATUS_DISCHARGING, 0)) ==
            "ব্যাটারি ৮০ শতাংশ আছে।",
    )
    check(
        "battery charging",
        f.batteryBangla(BatteryReading(45, 100, f.STATUS_CHARGING, 1))
            .contains("চার্জ হচ্ছে"),
    )
    check(
        "battery plugged not charging",
        f.batteryBangla(BatteryReading(45, 100, f.STATUS_NOT_CHARGING, 2))
            .contains("চার্জ হচ্ছে না"),
    )
    check(
        "battery full",
        f.batteryBangla(BatteryReading(100, 100, f.STATUS_FULL, 1))
            .contains("ফুল"),
    )
    check(
        "battery low warns",
        f.batteryBangla(BatteryReading(15, 100, f.STATUS_DISCHARGING, 0))
            .contains("চার্জার লাগালে"),
    )
    check(
        "battery low charging no warn",
        !f.batteryBangla(BatteryReading(15, 100, f.STATUS_CHARGING, 1))
            .contains("চার্জার লাগালে"),
    )
    check(
        "battery scale hisab",
        f.batteryBangla(BatteryReading(1, 3, f.STATUS_DISCHARGING, 0))
            .contains("৩৩ শতাংশ"),
    )
    check(
        "battery clamp 100",
        f.batteryBangla(BatteryReading(150, 100, f.STATUS_DISCHARGING, 0))
            .contains("১০০ শতাংশ"),
    )
    check("battery null", f.batteryBangla(null).contains("পেলাম না"))
    check(
        "battery invalid",
        f.batteryBangla(BatteryReading(-1, 100, f.STATUS_UNKNOWN, 0))
            .contains("পেলাম না"),
    )

    // ---- storageBangla / formatBytesBangla ----
    val gb = 1024L * 1024 * 1024
    check("format gb", f.formatBytesBangla(64 * gb) == "৬৪ জিবি")
    check("format gb decimal", f.formatBytesBangla(3 * gb / 2) == "১.৫ জিবি")
    check("format mb", f.formatBytesBangla(512L * 1024 * 1024) == "৫১২ এমবি")
    check("format kb", f.formatBytesBangla(1536) == "১.৫ কেবি")
    check("format byte", f.formatBytesBangla(500) == "৫০০ বাইট")
    check("format negative", f.formatBytesBangla(-1) == "জানা নেই")
    check(
        "storage normal",
        f.storageBangla(32 * gb, 64 * gb).contains("৫০ শতাংশ খালি"),
    )
    check(
        "storage low warns",
        f.storageBangla(gb / 2, 64 * gb).contains("জায়গা কম"),
    )
    check(
        "storage low percent warns",
        f.storageBangla(2 * gb, 64 * gb).contains("জায়গা কম"),
    )
    check(
        "storage free>total clamp",
        f.storageBangla(100 * gb, 64 * gb).contains("১০০ শতাংশ খালি"),
    )
    check("storage invalid", f.storageBangla(-1, -1).contains("পেলাম না"))
    check("storage zero total", f.storageBangla(0, 0).contains("পেলাম না"))

    // ---- updateBangla ----
    val available = f.updateBangla(
        UpdateCheckResult.UpdateAvailable(
            UpdateInfo(
                latestVersion = "0.5.0",
                downloadUrl = "https://github.com/sohanislamop2-a11y/joyride-multi/releases/download/v1/voxa-0.5.0.apk",
                releaseUrl = "https://github.com/sohanislamop2-a11y/joyride-multi/releases/tag/v1",
                digest = null,
            ),
        ),
        currentVersion = "0.4.0",
    )
    check("update available url", available.downloadUrl != null)
    check(
        "update available text",
        available.text.contains("0.5.0") && available.text.contains("0.4.0") &&
            available.text.contains("হ্যাঁ"),
    )
    val badUrl = f.updateBangla(
        UpdateCheckResult.UpdateAvailable(
            UpdateInfo("0.5.0", "https://example.com/voxa.apk", "", null),
        ),
        currentVersion = "0.4.0",
    )
    check("update bad url blocked", badUrl.downloadUrl == null)
    val upToDate = f.updateBangla(
        UpdateCheckResult.UpToDate("0.4.0"),
        currentVersion = "0.4.0",
    )
    check(
        "update up to date",
        upToDate.downloadUrl == null && upToDate.text.contains("0.4.0"),
    )
    val failed = f.updateBangla(
        UpdateCheckResult.Failed("ইন্টারনেটে আপডেট দেখা যাচ্ছে না।"),
        currentVersion = "0.4.0",
    )
    check(
        "update failed passthrough",
        failed.downloadUrl == null && failed.text.contains("ইন্টারনেটে"),
    )

    // ---- shouldCheckUpdate ----
    val hour = 60L * 60 * 1000
    check("throttle never checked", f.shouldCheckUpdate(0, 1000))
    check("throttle too soon", !f.shouldCheckUpdate(1000, 1000 + hour))
    check("throttle due", f.shouldCheckUpdate(1000, 1000 + 6 * hour))
    check("throttle clock back small", !f.shouldCheckUpdate(1000 + 6 * hour, 1000 + 5 * hour))
    check("throttle clock back huge", f.shouldCheckUpdate(1000 + 100 * hour, 1000))
    check("throttle zero interval", f.shouldCheckUpdate(1000, 1000, 0))

    println("ALL PASS: $pass")
}
