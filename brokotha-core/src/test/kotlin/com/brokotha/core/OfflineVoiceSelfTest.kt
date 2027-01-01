package com.brokotha.core

// Offline voice fallback self-test: route sidhanto, error fallback,
// Bangla offline message. Plain check, JUnit nai (LocalCommandSelfTest
// pattern). Chalano: java -cp <jar> com.brokotha.core.OfflineVoiceSelfTest
object OfflineVoiceSelfTest {

    @JvmStatic
    fun main(args: Array<String>) {
        var pass = 0
        fun check(name: String, ok: Boolean) {
            check(ok) { "FAIL: $name" }
            pass++
            println("PASS: $name")
        }
        val p = OfflineVoicePolicy
        val r = OfflineVoicePolicy.Route::class

        // ---- start route ----
        check(
            "no internet + model = soja offline",
            p.decideStart(false, true, true) ==
                OfflineVoicePolicy.Route.OFFLINE_NO_INTERNET,
        )
        check(
            "no internet + model + no recognizer = offline",
            p.decideStart(false, true, false) ==
                OfflineVoicePolicy.Route.OFFLINE_NO_INTERNET,
        )
        check(
            "internet + recognizer = online age",
            p.decideStart(true, true, true) ==
                OfflineVoicePolicy.Route.ONLINE,
        )
        check(
            "internet, model nai, recognizer ache = online",
            p.decideStart(true, false, true) ==
                OfflineVoicePolicy.Route.ONLINE,
        )
        check(
            "no internet + model nai = online try (error-e Bangla message)",
            p.decideStart(false, false, true) ==
                OfflineVoicePolicy.Route.ONLINE,
        )
        check(
            "recognizer nai = offline try",
            p.decideStart(true, true, false) ==
                OfflineVoicePolicy.Route.OFFLINE_NO_RECOGNIZER,
        )
        check(
            "recognizer nai + model nai = offline try (Bangla error jabe)",
            p.decideStart(true, false, false) ==
                OfflineVoicePolicy.Route.OFFLINE_NO_RECOGNIZER,
        )

        // ---- online error fallback ----
        // 1 NETWORK_TIMEOUT, 2 NETWORK, 4 SERVER, 12/13 language
        for (code in listOf(1, 2, 4, 12, 13)) {
            check("error $code = offline fallback", p.shouldFallbackOnError(code))
        }
        // 3 AUDIO, 5 CLIENT, 6 SPEECH_TIMEOUT, 7 NO_MATCH,
        // 8 RECOGNIZER_BUSY, 9 INSUFFICIENT_PERMISSIONS
        for (code in listOf(3, 5, 6, 7, 8, 9)) {
            check("error $code = fallback na", !p.shouldFallbackOnError(code))
        }

        // ---- Bangla message ----
        check(
            "network karon Bangla",
            p.fallbackReason(2) == "ইন্টারনেট সংযোগ নেই।",
        )
        check(
            "language karon Bangla",
            p.fallbackReason(12).contains("বাংলা"),
        )
        val msg = p.offlineUnavailableMessage("ইন্টারনেট সংযোগ নেই।")
        check("offline message-e karon ache", msg.startsWith("ইন্টারনেট"))
        check("offline message-e model nai bola", msg.contains("অফলাইন বাংলা মডেল"))
        check(
            "offline message-e likhe local command-er poth",
            msg.contains("লিখে কমান্ড") && msg.contains("ইন্টারনেট ছাড়াই চলবে"),
        )
        check(
            "karon charao message purno",
            p.offlineUnavailableMessage(null).contains("অফলাইন বাংলা মডেল"),
        )
        check("route enum 3ta", r.java.enumConstants.size == 3)

        // ---- fallback karon alada alada (server/timeout-e "internet nai" na) ----
        check("timeout karon alada", p.fallbackReason(1).contains("দেরি"))
        check("server karon alada", p.fallbackReason(4).contains("সার্ভারে সমস্যা"))
        check(
            "khali karon-e message age faka jayga nai",
            p.offlineUnavailableMessage("  ").startsWith("অফলাইন"),
        )

        // ---- TrialPolicy: ghori pichiye dile trial barbe na ----
        val dur = 30L * 60L * 1000L
        check(
            "trial shuru na hole puro somoy",
            TrialPolicy.remainingMs(0L, 999L, 999L, dur) == dur,
        )
        check(
            "10 min gele 20 min baki",
            TrialPolicy.remainingMs(1_000L, 1_000L + 10 * 60_000L, 0L, dur) == 20 * 60_000L,
        )
        check(
            "ghori pichiye dileo baki bare na (lastSeen dhore hisab)",
            TrialPolicy.remainingMs(
                1_000L, 1_000L, 1_000L + 10 * 60_000L, dur,
            ) == 20 * 60_000L,
        )
        check(
            "meyad sesh hole 0",
            TrialPolicy.remainingMs(1_000L, 1_000L + dur + 1L, 0L, dur) == 0L,
        )

        // ---- AccountInputPolicy: email/PIN ----
        check("thik email chole", AccountInputPolicy.isValidEmail("sohan@example.com"))
        check("duto @ hole batil", !AccountInputPolicy.isValidEmail("a@b@c.com"))
        check("domain-e dot na thakle batil", !AccountInputPolicy.isValidEmail("a@localhost"))
        check("sheshe dot hole batil", !AccountInputPolicy.isValidEmail("a@example.com."))
        check("faka jayga thakle batil", !AccountInputPolicy.isValidEmail("a b@example.com"))
        check("cloud PIN 6 digit chole", AccountInputPolicy.isValidPin("123456", 6, 12))
        check("cloud PIN 5 digit batil", !AccountInputPolicy.isValidPin("12345", 6, 12))
        check("PIN-e okkhor batil", !AccountInputPolicy.isValidPin("12345a", 6, 12))

        // ---- LoginLockPolicy: 5 bar bhul = 5 min lock ----
        check("lock na thakle khula", !LoginLockPolicy.isLocked(0L, 1_000L))
        check("lock somoy baki thakle bondho", LoginLockPolicy.isLocked(2_000L, 1_000L))
        val (c4, l4) = LoginLockPolicy.afterFailure(3, 10_000L)
        check("4th bhul-e lock na", c4 == 4 && l4 == 0L)
        val (c5, l5) = LoginLockPolicy.afterFailure(4, 10_000L)
        check("5th bhul-e 5 min lock, count reset", c5 == 0 && l5 == 10_000L + LoginLockPolicy.LOCK_MS)

        // ---- ServerPolicy: retry/Bangla bhul/meyad/token muchha ----
        check("503 transient retry", ServerPolicy.isTransientHttp(503))
        check("429 transient na", !ServerPolicy.isTransientHttp(429))
        check("401 transient na", !ServerPolicy.isTransientHttp(401))
        check("429 Bangla karon", ServerPolicy.httpErrorBangla(429).contains("অনেক বেশি"))
        check("500 Bangla karon", ServerPolicy.httpErrorBangla(500).contains("সার্ভারে সমস্যা"))
        check("404 thikana karon", ServerPolicy.httpErrorBangla(404).contains("ঠিকানা"))
        val now = 1_700_000_000_000L
        check(
            "ISO meyad parse",
            ServerPolicy.expiryMs("2023-11-15T00:00:00Z", 0L, now) == 1_700_006_400_000L,
        )
        check(
            "ISO na thakle expiresIn diye hisab",
            ServerPolicy.expiryMs("", 3600L, now) == now + 3_600_000L,
        )
        check(
            "baatil ISO hole expiresIn fallback",
            ServerPolicy.expiryMs("kalke", 60L, now) == now + 60_000L,
        )
        check(
            "dutoi na thakle null (andaje meyad na)",
            ServerPolicy.expiryMs("", 0L, now) == null,
        )
        check(
            "lekha theke token muche jay",
            ServerPolicy.cleanToken("bhul abc123 hoiche", "abc123") == "bhul ••• hoiche",
        )
        check(
            "token na thakle lekha ek-i",
            ServerPolicy.cleanToken("thik ache", "abc123") == "thik ache",
        )

        // ---- UpdateChecker pure ongsho ----
        check(
            "boro version ongsho overflow na",
            UpdateChecker.compareVersions("9999999999.0.0", "1.0.0") > 0,
        )
        check("0.10.0 > 0.9.0", UpdateChecker.compareVersions("0.10.0", "0.9.0") > 0)
        check(
            "thik digest chole",
            UpdateChecker.validDigest("sha256:" + "a".repeat(64)) ==
                "sha256:" + "a".repeat(64),
        )
        check("choto digest batil", UpdateChecker.validDigest("sha256:abc") == null)
        check("digest chara null", UpdateChecker.validDigest("") == null)
        check(
            "github link chole",
            UpdateChecker.isGithubDownloadUrl("https://github.com/a/b/releases/x.apk"),
        )
        check(
            "onno site-er link batil",
            !UpdateChecker.isGithubDownloadUrl("https://evil.example/x.apk"),
        )
        check("update 404 Bangla", UpdateChecker.httpErrorBangla(404).contains("পাওয়া যায়নি"))
        check("update 429 Bangla", UpdateChecker.httpErrorBangla(429).contains("অনেকবার"))

        println("OfflineVoiceSelfTest: $pass PASS")
    }
}
