package com.brokotha.core

// Feature 9+10 self-test: voice note save + Bangla-English translate.
// Plain check, JUnit nai (OfflineVoiceSelfTest pattern).
// Chalano: java -cp <jar> com.brokotha.core.FeatureVoiceNoteTranslateSelfTest
object FeatureVoiceNoteTranslateSelfTest {

    @JvmStatic
    fun main(args: Array<String>) {
        var pass = 0
        fun check(name: String, ok: Boolean) {
            check(ok) { "FAIL: $name" }
            pass++
            println("PASS: $name")
        }

        // ---- note command parse ----
        check(
            "note likho X = Save(X)",
            VoiceNoteParser.parse("note likho kalke bazar jabo") ==
                NoteCommand.Save("kalke bazar jabo"),
        )
        check(
            "Bangla note likho = Save",
            VoiceNoteParser.parse("নোট লিখো কালকে বাজার যাবো") ==
                NoteCommand.Save("কালকে বাজার যাবো"),
        )
        check(
            "likhe rakho X = Save, case thake",
            VoiceNoteParser.parse("likhe rakho Rahim er number") ==
                NoteCommand.Save("Rahim er number"),
        )
        check(
            "note e likho = Save",
            VoiceNoteParser.parse("note e likho oshudh kinte hobe") ==
                NoteCommand.Save("oshudh kinte hobe"),
        )
        check("note gulo dekhao = ListAll",
            VoiceNoteParser.parse("note gulo dekhao") == NoteCommand.ListAll)
        check("shesh note poro = Read(null)",
            VoiceNoteParser.parse("shesh note poro") == NoteCommand.Read(null))
        check("2 number note poro = Read(2)",
            VoiceNoteParser.parse("2 number note poro") == NoteCommand.Read(2))
        check("dui number note muche felo = Delete(2)",
            VoiceNoteParser.parse("dui number note muche felo") == NoteCommand.Delete(2))
        check("Bangla digit index",
            VoiceNoteParser.parse("২ নম্বর নোট পড়ো") == NoteCommand.Read(2))
        check("onno command = null", VoiceNoteParser.parse("youtube kholo") == null)
        check("khali = null", VoiceNoteParser.parse("   ") == null)

        // ---- note save / list / read / delete ----
        val store = VoiceNoteStore()
        val saved = store.save("kalke bazar jabo", 1000L)
        check("save hoy", saved is NoteSaveResult.Saved)
        store.save("oshudh kinte hobe", 2000L)
        check("list-e 2 note", store.list().size == 2)
        check("read(1) prothom", store.read(1)?.text == "kalke bazar jabo")
        check("read(null) shesh", store.read(null)?.text == "oshudh kinte hobe")
        check("read(9) nai", store.read(9) == null)
        check("list message-e number ache",
            store.listMessageBangla().contains("1. kalke bazar jabo"))
        check("delete(1) hoy", store.delete(1)?.text == "kalke bazar jabo")
        check("delete por list 1", store.list().size == 1)
        check("delete(9) nai", store.delete(9) == null)

        // ---- safety: secret note save na ----
        val secretStore = VoiceNoteStore()
        for (secret in listOf(
            "amar password 123456",
            "otp 482910",
            "pin 1234",
            "bkash pin code 9999",
            "আমার পাসওয়ার্ড abc123",
            "ওটিপি ৪৮২৯১০",
            "gopon code 7788",
            "code 482910",
            "482910",
            "১২৩৪",
            "verification code is 112233",
        )) {
            val r = secretStore.save(secret, 1L)
            check(
                "secret save na: ${secret.take(18)}",
                r is NoteSaveResult.Rejected && r.reason == NoteReject.SECRET,
            )
        }
        check("secret store khali-i thake", secretStore.list().isEmpty())
        val rejectedMsg = (secretStore.save("password xyz99", 1L)
            as NoteSaveResult.Rejected).messageBangla
        check("reject message-e secret lekha nai", "xyz99" !in rejectedMsg)

        // Sadharon digit-ala note secret na.
        check("dam-er note save hoy",
            secretStore.save("chaal 500 taka diye kinlam", 2L) is NoteSaveResult.Saved)
        check("phone number note save hoy",
            secretStore.save("Rahim er number 01712345678", 3L) is NoteSaveResult.Saved)
        check("shipping shobdo secret na",
            !SecretGuard.isSecret("shipping address likhe rakho"))

        // ---- khali / boro note ----
        check("khali note reject",
            (store.save("   ", 1L) as NoteSaveResult.Rejected).reason == NoteReject.EMPTY)
        check("boro note reject",
            (store.save("a".repeat(2001), 1L) as NoteSaveResult.Rejected)
                .reason == NoteReject.TOO_LONG)

        // ---- serialize / deserialize ----
        val s2 = VoiceNoteStore()
        s2.save("prothom note", 111L)
        s2.save("tab\tnewline\nbackslash\\ note", 222L)
        val blob = s2.serialize()
        val s3 = VoiceNoteStore()
        check("deserialize 2 note", s3.deserialize(blob) == 2)
        check("roundtrip text thik",
            s3.list().map { it.text } == s2.list().map { it.text })
        check("roundtrip somoy thik", s3.list()[1].createdAtMs == 222L)
        check("noshto blob = 0 note", VoiceNoteStore().deserialize("garbage\nx\ty") == 0)
        // File bodle secret line dhukaleo load hobe na.
        val tampered = blob + "99\t333\tpassword hack123\n"
        val s4 = VoiceNoteStore()
        check("tampered secret line load na", s4.deserialize(tampered) == 2)
        check("secret lekha store-e nai",
            s4.list().none { "hack123" in it.text })

        // ---- translate offline ----
        val t = BanglaEnglishTranslator
        check("phrase count 70+", t.phraseCount() >= 70)
        fun offlineText(r: TranslateResult): String? =
            (r as? TranslateResult.Offline)?.translated
        check("Bangla script -> English",
            offlineText(t.translate("ধন্যবাদ")) == "thank you")
        check("Roman Bangla -> English",
            offlineText(t.translate("dhonnobad")) == "thank you")
        check("English -> Bangla",
            offlineText(t.translate("thank you")) == "ধন্যবাদ")
        check("case/punct normalize",
            offlineText(t.translate("  Thank You! ")) == "ধন্যবাদ")
        check("kemon achen -> how are you",
            offlineText(t.translate("kemon achen")) == "how are you")
        check("how are you -> Bangla",
            offlineText(t.translate("how are you")) == "কেমন আছেন")
        check("explicit EN_TO_BN hospital",
            offlineText(t.translate("hospital", TranslateDirection.EN_TO_BN)) == "হাসপাতাল")
        check("explicit BN_TO_EN pani",
            offlineText(t.translate("pani", TranslateDirection.BN_TO_EN)) == "water")
        check("direction thik moto ashe",
            (t.translate("ধন্যবাদ") as TranslateResult.Offline).direction ==
                TranslateDirection.BN_TO_EN)

        // ---- translate server fallback plan ----
        val unknown = t.translate("amar gram er nodi ta khub sundor")
        check("unknown = NeedsServerAi", unknown is TranslateResult.NeedsServerAi)
        val plan = (unknown as TranslateResult.NeedsServerAi).plan
        check("plan prompt-e asol lekha ache",
            "amar gram er nodi" in plan.prompt)
        check("plan-e offline fallback Bangla ache",
            plan.offlineFallbackBangla.contains("অফলাইন"))
        val unknownBn = t.translate("আমাদের গ্রামের নদীটা খুব সুন্দর")
        check("unknown Bangla dik BN_TO_EN",
            (unknownBn as TranslateResult.NeedsServerAi).plan.direction ==
                TranslateDirection.BN_TO_EN)
        check("khali translate = Empty",
            t.translate("  ") is TranslateResult.Empty)

        // ---- safety: secret translate / server plan-e na ----
        check("secret translate blocked",
            t.translate("amar password 123456") is TranslateResult.BlockedSecret)
        check("otp translate blocked",
            t.translate("otp 482910") is TranslateResult.BlockedSecret)

        // ---- translate command parse ----
        check("translate koro X",
            t.parseCommand("translate koro dhonnobad") ==
                TranslateCommand("dhonnobad", null))
        check("X er english ki",
            t.parseCommand("dhonnobad er english ki") ==
                TranslateCommand("dhonnobad", TranslateDirection.BN_TO_EN))
        check("X er bangla ki",
            t.parseCommand("thank you er bangla ki") ==
                TranslateCommand("thank you", TranslateDirection.EN_TO_BN))
        check("english e bolo X",
            t.parseCommand("english e bolo kemon achen") ==
                TranslateCommand("kemon achen", TranslateDirection.BN_TO_EN))
        check("banglay bolo X",
            t.parseCommand("banglay bolo thank you") ==
                TranslateCommand("thank you", TranslateDirection.EN_TO_BN))
        check("onno command translate na",
            t.parseCommand("youtube kholo") == null)

        println("ALL PASS: $pass checks")
    }
}
