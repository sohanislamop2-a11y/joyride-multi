package com.brokotha.core

// Local command training self-test: Bangla + Roman phrase, safety negative,
// routine round-trip notun action diye. Plain check, JUnit nai.
// Chalano: java -cp <jar> com.brokotha.core.LocalCommandSelfTest
object LocalCommandSelfTest {

    @JvmStatic
    fun main(args: Array<String>) {
        var pass = 0
        fun check(name: String, ok: Boolean) {
            check(ok) { "FAIL: $name" }
            pass++
            println("PASS: $name")
        }
        fun local(raw: String): CoreAction? =
            (BanglaCommandParser.parse(raw) as? ParsedCommand.Local)?.action
        fun isAi(raw: String): Boolean =
            BanglaCommandParser.parse(raw) is ParsedCommand.NeedsAi
        fun openAppName(raw: String): String? =
            (local(raw) as? CoreAction.OpenApp)?.appName

        // ---- app khola ----
        check("chrome roman", openAppName("chrome kholo") == "Chrome")
        check("gmail bangla", openAppName("জিমেইল খোলো") == "Gmail")
        check("maps", openAppName("google maps kholo") == "Maps")
        check("play store bangla", openAppName("প্লে স্টোর খুলুন") == "Play Store")
        check("gallery", openAppName("gallery kholo") == "Gallery")
        check("clock bangla", openAppName("ঘড়ি খোলো") == "Clock")
        check("calculator", openAppName("calculator open koro") == "Calculator")
        check("calendar bangla", openAppName("ক্যালেন্ডার খোলো") == "Calendar")
        check("messenger", openAppName("messenger kholo") == "Messenger")
        check("instagram bangla", openAppName("ইনস্টাগ্রাম খোলো") == "Instagram")
        check("nagad bangla", openAppName("নগদ খোলো") == "Nagad")
        check("whatsapp chalu", openAppName("whatsapp chalu koro") == "WhatsApp")
        check("facebook e jao", openAppName("facebook e jao") == "Facebook")
        check("bare youtube", openAppName("youtube") == "YouTube")
        check("please chrome", openAppName("please chrome kholo") == "Chrome")
        check("phone app", openAppName("phone kholo") == "Phone")
        check("dialer bangla", openAppName("ডায়ালার খোলো") == "Phone")
        check("unknown app ai", isAi("facebok kholo"))
        check("negation ai", isAi("youtube kholo na"))
        check("eta kholo ai", isAi("eta kholo"))

        // ---- call / dial ----
        check("dial number", local("01700000000 number-e call dao") ==
            CoreAction.Dial("01700000000"))
        check("dial bangla digit", local("০১৭০০০০০০০০ নম্বরে কল দাও") ==
            CoreAction.Dial("01700000000"))
        check("dial spaced", local("dial koro 01700 000 000") ==
            CoreAction.Dial("01700000000"))
        check("dial plus", local("+8801700000000 call koro") ==
            CoreAction.Dial("+8801700000000"))
        check("dial name roman", local("Rahim ke call dao") == CoreAction.Dial("Rahim"))
        check("dial name bangla", local("রহিমকে কল দাও") == CoreAction.Dial("রহিম"))
        check("dial ma", local("Ma ke call dao") == CoreAction.Dial("Ma"))
        check("call no target ai", isAi("call dao"))

        // ---- alarm ----
        check("alarm sokal 7", local("sokal 7tay alarm dao") ==
            CoreAction.SetAlarm(7, 0, null))
        check("alarm rat bangla", local("রাত ১০টা ৩০ মিনিটে অ্যালার্ম দাও") ==
            CoreAction.SetAlarm(22, 30, null))
        check("alarm bikal", local("bikal 5ta 15 minute-e alarm set koro") ==
            CoreAction.SetAlarm(17, 15, null))
        check("alarm dupur 1", local("dupur 1tay alarm dao") ==
            CoreAction.SetAlarm(13, 0, null))
        check("alarm bhor bangla", local("ভোর ৫টায় অ্যালার্ম বাজাও") ==
            CoreAction.SetAlarm(5, 0, null))
        check("alarm rat 12", local("rat 12tay alarm dao") ==
            CoreAction.SetAlarm(0, 0, null))
        check("alarm label", local("sokal 7ta 45-e school-er alarm dao") ==
            CoreAction.SetAlarm(7, 45, "school"))
        check("alarm share sat", local("sokal share sat tay alarm dao") ==
            CoreAction.SetAlarm(7, 30, null))
        check("alarm sare bangla", local("সকালে সাড়ে সাতটায় অ্যালার্ম দাও") ==
            CoreAction.SetAlarm(7, 30, null))
        check("alarm poune", local("sokal poune aat tay alarm dao") ==
            CoreAction.SetAlarm(7, 45, null))
        check("alarm shoa", local("সকালে সোয়া সাতটায় অ্যালার্ম দাও") ==
            CoreAction.SetAlarm(7, 15, null))
        check("alarm derta", local("রাতে দেড়টায় অ্যালার্ম দাও") ==
            CoreAction.SetAlarm(1, 30, null))
        check("alarm word number", local("sokal sat tay alarm dao") ==
            CoreAction.SetAlarm(7, 0, null))
        check("alarm 24h", local("19tay alarm dao") == CoreAction.SetAlarm(19, 0, null))
        check("alarm ambiguous ai", isAi("7tay alarm dao"))
        check("alarm no time ai", isAi("alarm dao"))

        // ---- timer ----
        check("timer 5 min", local("5 minute timer dao") == CoreAction.SetTimer(300))
        check("timer bangla", local("১০ মিনিটের টাইমার চালাও") == CoreAction.SetTimer(600))
        check("timer second", local("30 second timer set koro") == CoreAction.SetTimer(30))
        check("timer hour", local("1 ghonta timer dao") == CoreAction.SetTimer(3600))
        check("timer word", local("pach minute timer dao") == CoreAction.SetTimer(300))
        check("timer mixed bangla", local("২ মিনিট ৩০ সেকেন্ড টাইমার দাও") ==
            CoreAction.SetTimer(150))
        check("timer half hour", local("adha ghonta timer dao") == CoreAction.SetTimer(1800))
        check("timer hour minute", local("1 ghonta 30 minute timer dao") ==
            CoreAction.SetTimer(5400))
        check("timer no duration ai", isAi("timer dao"))

        // ---- torch ----
        check("torch on", local("torch on koro") == CoreAction.Torch(true))
        check("torch bangla on", local("টর্চ জ্বালাও") == CoreAction.Torch(true))
        check("torch off", local("torch off koro") == CoreAction.Torch(false))
        check("torch bangla off", local("টর্চ নিভাও") == CoreAction.Torch(false))
        check("flashlight off", local("flashlight bondho koro") == CoreAction.Torch(false))
        check("alo ambiguous ai", isAi("alo jalao"))

        // ---- volume ----
        check("volume up", local("volume baraw") == CoreAction.Volume(VolumeMode.UP))
        check("awaz down bangla", local("আওয়াজ কমাও") == CoreAction.Volume(VolumeMode.DOWN))
        check("awaz up", local("awaz baraw") == CoreAction.Volume(VolumeMode.UP))
        check("volume 50", local("volume 50 percent koro") ==
            CoreAction.Volume(VolumeMode.SET, 50))
        check("volume 80 bangla", local("ভলিউম ৮০% করো") ==
            CoreAction.Volume(VolumeMode.SET, 80))
        check("volume mute", local("volume mute koro") == CoreAction.Volume(VolumeMode.MUTE))
        check("awaz chalu bangla", local("আওয়াজ চালু করো") ==
            CoreAction.Volume(VolumeMode.UNMUTE))
        check("volume full", local("volume full koro") ==
            CoreAction.Volume(VolumeMode.SET, 100))
        check("silent", local("phone silent koro") == CoreAction.Volume(VolumeMode.SILENT))
        check("vibrate bangla", local("ভাইব্রেট মোড দাও") ==
            CoreAction.Volume(VolumeMode.VIBRATE))

        // ---- settings page ----
        check("wifi settings", local("wifi settings kholo") ==
            CoreAction.OpenSettings(SettingsPage.WIFI))
        check("bluetooth bangla", local("ব্লুটুথ সেটিংস খোলো") ==
            CoreAction.OpenSettings(SettingsPage.BLUETOOTH))
        check("display settings", local("display settings kholo") ==
            CoreAction.OpenSettings(SettingsPage.DISPLAY))
        check("sound settings bangla", local("সাউন্ড সেটিংসে যাও") ==
            CoreAction.OpenSettings(SettingsPage.SOUND))
        check("battery settings", local("battery settings dekhao") ==
            CoreAction.OpenSettings(SettingsPage.BATTERY))
        check("language bangla", local("ভাষা সেটিংস খোলো") ==
            CoreAction.OpenSettings(SettingsPage.LANGUAGE))
        check("location settings", local("location settings kholo") ==
            CoreAction.OpenSettings(SettingsPage.LOCATION))
        check("apps settings bangla", local("অ্যাপ সেটিংস খোলো") ==
            CoreAction.OpenSettings(SettingsPage.APPS))
        check("wifi on page", local("wifi on koro") ==
            CoreAction.OpenSettings(SettingsPage.WIFI))

        // ---- youtube search ----
        check("yt search roman", local("youtube-e Messi goal search koro") ==
            CoreAction.YouTubeSearch("Messi goal"))
        check("yt search bangla", local("ইউটিউবে বাংলা গান খুঁজো") ==
            CoreAction.YouTubeSearch("বাংলা গান"))
        check("yt search colon", local("youtube search ranna recipe") ==
            CoreAction.YouTubeSearch("ranna recipe"))
        check("yt search bangla recipe", local("ইউটিউবে রান্নার রেসিপি সার্চ করো") ==
            CoreAction.YouTubeSearch("রান্নার রেসিপি"))
        check("yt watch", local("youtube-e cricket live dekhao") ==
            CoreAction.YouTubeSearch("cricket live"))
        check("yt search no query ai", isAi("youtube search koro"))

        // ---- back / home / stop / recents / notification / info ----
        check("back dhap", local("ek dhap pechone jao") == CoreAction.Back)
        check("back bangla", local("ব্যাক দাও") == CoreAction.Back)
        check("home screen", local("home screen-e jao") == CoreAction.Home)
        check("home bangla", local("হোম স্ক্রিনে ফিরে যাও") == CoreAction.Home)
        check("stop thamun", local("thamun") == CoreAction.Stop())
        check("stop kaj", local("kaj bondho koro") == CoreAction.Stop())
        check("recents", local("recent apps dekhao") == CoreAction.Recents)
        check("recents bangla", local("রিসেন্ট অ্যাপগুলো দেখাও") == CoreAction.Recents)
        check("notification", local("notification dekhao") == CoreAction.Notifications)
        check("info time bangla",
            BanglaCommandParser.parse("কয়টা বাজে") == ParsedCommand.Info(InfoKind.TIME))
        check("info time roman",
            BanglaCommandParser.parse("koyta baje") == ParsedCommand.Info(InfoKind.TIME))
        check("info date",
            BanglaCommandParser.parse("আজকে তারিখ কত") == ParsedCommand.Info(InfoKind.DATE))
        check("info battery",
            BanglaCommandParser.parse("battery koto percent") ==
                ParsedCommand.Info(InfoKind.BATTERY))
        check("two commands ai", isAi("home jao ar youtube kholo"))

        // ---- routine variant ----
        check("routine save multiword",
            BanglaCommandParser.parse("routine shekhao school jawar") ==
                ParsedCommand.RoutineSave("school jawar"))
        check("routine save bangla colon",
            BanglaCommandParser.parse("রুটিন শেখাও: রাতের পড়া") ==
                ParsedCommand.RoutineSave("রাতের পড়া"))
        check("routine run name first",
            BanglaCommandParser.parse("sokal routine chalao") ==
                ParsedCommand.RoutineRun("sokal"))
        check("routine run bangla name first",
            BanglaCommandParser.parse("আমার সকাল রুটিনটা চালাও") ==
                ParsedCommand.RoutineRun("সকাল"))
        check("routine list variant",
            BanglaCommandParser.parse("routine gulo dekhao") == ParsedCommand.RoutineList)
        check("routine list bangla",
            BanglaCommandParser.parse("কী কী রুটিন আছে বলো") == ParsedCommand.RoutineList)
        check("routine delete name first",
            BanglaCommandParser.parse("sokal routine muche felo") ==
                ParsedCommand.RoutineDelete("sokal"))
        check("routine finish",
            BanglaCommandParser.parse("রুটিন সেভ করো") == ParsedCommand.RoutineFinish)
        check("routine cancel",
            BanglaCommandParser.parse("routine batil koro") == ParsedCommand.RoutineCancel)

        // ---- safety negative: sob AI, local kokhonoi na ----
        check("safety send", isAi("whatsapp-e Ma ke message pathao"))
        check("safety send bangla", isAi("মেসেজ পাঠিয়ে দাও"))
        check("safety bkash pay", isAi("bkash-e 500 taka pathao"))
        check("safety payment bangla", isAi("পেমেন্ট কনফার্ম করো"))
        check("safety payment", isAi("payment kore dao"))
        check("safety delete photo", isAi("sob photo delete koro"))
        check("safety delete bangla", isAi("এই ফাইলটা মুছে ফেলো"))
        check("safety account delete", isAi("account delete kore dao"))
        check("safety password", isAi("amar password likhe dao"))
        check("safety password bangla", isAi("পাসওয়ার্ডটা বসাও 1234"))
        check("safety otp", isAi("otp code ta boshao"))
        check("safety otp bangla", isAi("ওটিপি টাইপ করো"))
        check("safety pin", isAi("pin code dao"))
        check("safety youtube comment send", isAi("youtube khule comment pathao"))
        check("safety settings delete", isAi("settings khule sob data muche felo"))
        check("safety factory reset", isAi("factory reset koro"))

        // ---- routine round-trip notun action diye ----
        val routine = Routine(
            name = "sokal-local",
            steps = listOf(
                RoutineStep(CoreAction.Torch(true)),
                RoutineStep(CoreAction.Volume(VolumeMode.SET, 50)),
                RoutineStep(CoreAction.SetAlarm(7, 30, "school")),
                RoutineStep(CoreAction.SetTimer(600)),
                RoutineStep(CoreAction.Dial("Rahim")),
                RoutineStep(CoreAction.OpenSettings(SettingsPage.WIFI)),
                RoutineStep(CoreAction.YouTubeSearch("বাংলা গান")),
                RoutineStep(CoreAction.Recents),
                RoutineStep(CoreAction.Notifications),
                RoutineStep(CoreAction.Torch(null)),
            ),
        )
        val store = RoutineStore()
        store.save(routine)
        val restored = RoutineStore.deserialize(store.serialize()).get("sokal-local")
        check("routine new actions round-trip", restored == routine)

        println("PHRASE VARIANT MOT: ${BanglaCommandParser.phraseVariantCount()}")
        println("LOCAL COMMAND MOT PASS: $pass")
    }
}
