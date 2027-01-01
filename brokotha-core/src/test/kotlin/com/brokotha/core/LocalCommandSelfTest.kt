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

        // ---- FIX-A: H1/H2 polite prefix token index ----
        check("fixA dial bro polite", local("bro Rahim ke call dao") ==
            CoreAction.Dial("Rahim"))
        check("fixA dial please polite", local("please call Rahim") ==
            CoreAction.Dial("Rahim"))
        check("fixA dial daya kore polite", local("দয়া করে রহিমকে কল দাও") ==
            CoreAction.Dial("রহিম"))
        check("fixA yt bro polite", local("bro youtube e messi search koro") ==
            CoreAction.YouTubeSearch("messi"))
        check("fixA yt please polite case", local("please youtube e Messi goal search koro") ==
            CoreAction.YouTubeSearch("Messi goal"))
        check("fixA yt colon token", local("youtube : Messi search koro") ==
            CoreAction.YouTubeSearch("Messi"))
        check("fixA dial bro comma polite", local("bro, Rahim ke call dao") ==
            CoreAction.Dial("Rahim"))
        check("fixA yt bro comma polite", local("bro, youtube e messi search koro") ==
            CoreAction.YouTubeSearch("messi"))

        // ---- FIX-A: H6 silent/vibrate media context-e na ----
        check("fixA yt silent video not silent",
            local("youtube e silent video chalao") ==
                CoreAction.YouTubeSearch("silent video"))
        check("fixA vibration video ai", isAi("vibration niye video dekhao"))
        check("fixA silent koro still", local("silent koro") ==
            CoreAction.Volume(VolumeMode.SILENT))
        check("fixA vibrate mode still", local("vibrate mode dao") ==
            CoreAction.Volume(VolumeMode.VIBRATE))

        // ---- FIX-A: routine naam case-insensitive ----
        check("fixA routine save case",
            BanglaCommandParser.parse("routine shekhao Sokal") ==
                ParsedCommand.RoutineSave("sokal"))
        check("fixA routine run prefix case",
            BanglaCommandParser.parse("routine chalao Sokal") ==
                ParsedCommand.RoutineRun("sokal"))
        check("fixA routine run name-first case",
            BanglaCommandParser.parse("Sokal routine chalao") ==
                ParsedCommand.RoutineRun("sokal"))
        check("fixA routine delete case",
            BanglaCommandParser.parse("routine muche felo Sokal") ==
                ParsedCommand.RoutineDelete("sokal"))
        check("fixA routine save multiword case",
            BanglaCommandParser.parse("routine shekhao School Jawar") ==
                ParsedCommand.RoutineSave("school jawar"))
        check("fixA routine run multiword case",
            BanglaCommandParser.parse("School Jawar routine chalao") ==
                ParsedCommand.RoutineRun("school jawar"))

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

        // ---- notun: flashlight variant ----
        check("bati jalao", local("bati jalao") == CoreAction.Torch(true))
        check("bati bangla nibhao", local("বাতি নিভাও") == CoreAction.Torch(false))
        check("light on", local("light on koro") == CoreAction.Torch(true))
        check("flash light off", local("flash light off koro") == CoreAction.Torch(false))
        check("led jaliye dao", local("led jaliye dao") == CoreAction.Torch(true))
        check("torch nibhiye dao", local("torch nibhiye dao") == CoreAction.Torch(false))
        check("phone er bati", local("phone er bati jalao") == CoreAction.Torch(true))
        check("ghorer bati ai", isAi("ghorer bati jalao"))
        check("ghorer light bangla ai", isAi("ঘরের লাইট জ্বালাও"))

        // ---- notun: brightness -> Display settings page ----
        check("brightness baraw", local("brightness baraw") ==
            CoreAction.OpenSettings(SettingsPage.DISPLAY))
        check("brightness bangla komaw", local("ব্রাইটনেস কমাও") ==
            CoreAction.OpenSettings(SettingsPage.DISPLAY))
        check("screen er alo baraw", local("screen er alo baraw") ==
            CoreAction.OpenSettings(SettingsPage.DISPLAY))
        check("alo komaw brightness", local("alo komaw") ==
            CoreAction.OpenSettings(SettingsPage.DISPLAY))
        check("alo bangla baraw", local("আলো বাড়াও") ==
            CoreAction.OpenSettings(SettingsPage.DISPLAY))
        check("brightness percent page", local("brightness 50 percent koro") ==
            CoreAction.OpenSettings(SettingsPage.DISPLAY))
        check("alo jalao still ai", isAi("alo jalao"))

        // ---- notun: reminder -> alarm label / timer ----
        check("reminder alarm label",
            local("sokal 7tay oshudh khete mone koriye dio") ==
                CoreAction.SetAlarm(7, 0, "oshudh khete"))
        check("reminder bangla",
            local("রাত ১০টায় ওষুধ খেতে মনে করিয়ে দিও") ==
                CoreAction.SetAlarm(22, 0, "ওষুধ খেতে"))
        check("reminder no label", local("rat 10tay reminder dao") ==
            CoreAction.SetAlarm(22, 0, null))
        check("reminder relative timer", local("10 minute por mone koriye dio") ==
            CoreAction.SetTimer(600))
        check("reminder relative word", local("pach minute por mone koriye dio") ==
            CoreAction.SetTimer(300))
        check("reminder no time ai", isAi("oshudh khete mone koriye dio"))
        check("reminder porso ai", isAi("porso sokal 7tay mone koriye dio"))
        check("reminder send ai", isAi("sokal 7tay Ma ke message pathao mone koriye dio"))

        // ---- notun: note / calculator app, lekha-hisab AI ----
        check("note kholo", openAppName("note kholo") == "Notes")
        check("note bangla kholo", openAppName("নোট খোলো") == "Notes")
        check("google keep kholo", openAppName("google keep kholo") == "Notes")
        check("note likho ai", isAi("note likho bazar list"))
        check("likhe rakho ai", isAi("likhe rakho kal school jete hobe"))
        check("hisab app kholo", openAppName("hisab kholo") == "Calculator")
        check("calc kholo", openAppName("calc kholo") == "Calculator")
        check("hisab jog ai", isAi("50 jog 30 koto"))
        check("hisab symbol ai", isAi("৫০+৩০ কত"))
        check("hisab bhag ai", isAi("hisab koro 100 bhag 4"))

        // ---- notun: screenshot / lock / share local na, AI ----
        check("screenshot ai", isAi("screenshot nao"))
        check("screenshot bangla ai", isAi("স্ক্রিনশট নাও"))
        check("screenshot share ai", isAi("screenshot share koro"))
        check("screenshot pathao ai", isAi("screenshot ta pathiye dao"))
        check("screen lock ai", isAi("screen lock koro"))
        check("phone lock not dial ai", isAi("phone lock koro"))
        check("lock bangla ai", isAi("ফোন লক করো"))
        check("unlock ai", isAi("unlock koro"))
        check("share ai", isAi("ei video ta share koro"))

        // ---- notun: date/time/battery variant ----
        check("info time ekhon",
            BanglaCommandParser.parse("ekhon koyta baje") == ParsedCommand.Info(InfoKind.TIME))
        check("info time bolo bangla",
            BanglaCommandParser.parse("সময় বলো") == ParsedCommand.Info(InfoKind.TIME))
        check("info time ghorite",
            BanglaCommandParser.parse("ghorite koyta baje") == ParsedCommand.Info(InfoKind.TIME))
        check("info date ajker",
            BanglaCommandParser.parse("ajker tarikh ki") == ParsedCommand.Info(InfoKind.DATE))
        check("info date bolo bangla",
            BanglaCommandParser.parse("আজকের তারিখ বলো") == ParsedCommand.Info(InfoKind.DATE))
        check("info battery charge ache",
            BanglaCommandParser.parse("charge koto ache") == ParsedCommand.Info(InfoKind.BATTERY))
        check("info battery bangla ache",
            BanglaCommandParser.parse("ব্যাটারি কত আছে") == ParsedCommand.Info(InfoKind.BATTERY))
        check("kalke tarikh ai", isAi("kalke tarikh koto"))
        check("aj ki bar ai", isAi("aj ki bar"))

        // ---- FIX-B (Claude review + verify): negation sob local-e ----
        check("fixB alarm na ai", isAi("sokal 7tay alarm dao na"))
        check("fixB torch na ai", isAi("torch on koro na"))
        check("fixB volume na ai", isAi("volume baraw na"))
        check("fixB home na ai", isAi("home jao na"))
        check("fixB youtube nahin ai", isAi("youtube kholo nahin"))
        check("fixB stop na ai", isAi("bondho koro na"))

        // ---- FIX-B: duita command connector shoho local na ----
        check("fixB two apps ai", isAi("facebook kholo ar instagram kholo"))
        check("fixB torch volume ai", isAi("torch on koro ar volume baraw"))
        check("fixB wifi bluetooth ai", isAi("wifi ar bluetooth settings kholo"))
        check("fixB yt query ar ok",
            local("youtube e gaan ar kobita search koro") ==
                CoreAction.YouTubeSearch("gaan ar kobita"))

        // ---- FIX-B: routine polite prefix ----
        check("fixB routine save polite",
            BanglaCommandParser.parse("please routine shekhao school") ==
                ParsedCommand.RoutineSave("school"))
        check("fixB routine run polite",
            BanglaCommandParser.parse("bro routine chalao sokal") ==
                ParsedCommand.RoutineRun("sokal"))
        check("fixB routine delete polite",
            BanglaCommandParser.parse("bro routine muche felo sokal") ==
                ParsedCommand.RoutineDelete("sokal"))

        // ---- FIX-B: battery proshno Info, settings na ----
        check("fixB battery koto koro info",
            BanglaCommandParser.parse("battery koto koro") ==
                ParsedCommand.Info(InfoKind.BATTERY))
        check("fixB battery koto dekhao info",
            BanglaCommandParser.parse("battery koto dekhao") ==
                ParsedCommand.Info(InfoKind.BATTERY))
        check("fixB battery settings still page",
            local("battery settings dekhao") ==
                CoreAction.OpenSettings(SettingsPage.BATTERY))

        // ---- FIX-B: dial filler / glued comma / history ----
        check("fixB dial to filler", local("Rahim to call dao") ==
            CoreAction.Dial("Rahim"))
        check("fixB dial glued comma", local("bro,Rahim call dao") ==
            CoreAction.Dial("Rahim"))
        check("fixB missed call ai", isAi("missed call dekhao"))
        check("fixB call history ai", isAi("call history kholo"))
        check("fixB hey voxa dial", local("hey voxa Rahim ke call dao") ==
            CoreAction.Dial("Rahim"))

        // ---- FIX-B: araita-y, period suffix, alarm relative, timer porso ----
        check("fixB araita bangla", local("রাতে আড়াইটায় অ্যালার্ম দাও") ==
            CoreAction.SetAlarm(2, 30, null))
        check("fixB sokale alarm", local("sokale 7tay alarm dao") ==
            CoreAction.SetAlarm(7, 0, null))
        check("fixB rate alarm", local("rate 10tay alarm dao") ==
            CoreAction.SetAlarm(22, 0, null))
        check("fixB dupure alarm", local("dupure 1tay alarm dao") ==
            CoreAction.SetAlarm(13, 0, null))
        check("fixB alarm relative timer", local("5 minute por alarm dao") ==
            CoreAction.SetTimer(300))
        check("fixB timer porso ai", isAi("porso 10 minute timer dao"))
        check("fixB timer attached unit", local("10minute timer dao") ==
            CoreAction.SetTimer(600))

        // ---- FIX-B: volume bondho / bare mute / normal / silent rakho ----
        check("fixB volume bondho mute", local("volume bondho koro") ==
            CoreAction.Volume(VolumeMode.MUTE))
        check("fixB mute bare", local("mute koro") ==
            CoreAction.Volume(VolumeMode.MUTE))
        check("fixB unmute bare", local("unmute koro") ==
            CoreAction.Volume(VolumeMode.UNMUTE))
        check("fixB ringtone chalu", local("ringtone chalu koro") ==
            CoreAction.Volume(VolumeMode.NORMAL))
        check("fixB sound normal", local("sound normal koro") ==
            CoreAction.Volume(VolumeMode.NORMAL))
        check("fixB silent rakho", local("phone ta silent rakho") ==
            CoreAction.Volume(VolumeMode.SILENT))

        // ---- FIX-B: light/screen baraw brightness, torch toggle na ----
        check("fixB light baraw brightness", local("light baraw") ==
            CoreAction.OpenSettings(SettingsPage.DISPLAY))
        check("fixB screen baraw brightness", local("screen baraw") ==
            CoreAction.OpenSettings(SettingsPage.DISPLAY))
        check("fixB light on torch still", local("light on koro") ==
            CoreAction.Torch(true))

        // ---- FIX-B: suffix app naam + chalao/dekhao verb ----
        check("fixB facebook chalao", openAppName("facebook chalao") == "Facebook")
        check("fixB youtube chalao", openAppName("youtube chalao") == "YouTube")
        check("fixB facebook dekhao", openAppName("facebook dekhao") == "Facebook")
        check("fixB youtube ta bangla", openAppName("ইউটিউবটা খোলো") == "YouTube")
        check("fixB facebook-e jao", openAppName("facebook-e jao") == "Facebook")
        check("fixB chrome-ta kholo", openAppName("chrome-ta kholo") == "Chrome")
        check("fixB whatsapp-e kholo", openAppName("whatsapp-e kholo") == "WhatsApp")
        check("fixB photo dekhao gallery", openAppName("photo dekhao") == "Gallery")

        // ---- FIX-B: notun app ----
        check("fixB daraz", openAppName("daraz kholo") == "Daraz")
        check("fixB spotify bangla", openAppName("স্পটিফাই খোলো") == "Spotify")
        check("fixB netflix", openAppName("netflix chalao") == "Netflix")
        check("fixB capcut", openAppName("capcut kholo") == "CapCut")
        check("fixB chatgpt", openAppName("chatgpt kholo") == "ChatGPT")
        check("fixB gemini", openAppName("gemini kholo") == "Gemini")
        check("fixB weather kholo", openAppName("weather kholo") == "Weather")
        check("fixB weather koto ai", isAi("weather koto"))
        check("fixB prothom alo", openAppName("prothom alo kholo") == "Prothom Alo")

        // ---- FIX-B: number variant / info variant / nav variant ----
        check("fixB timer shat", local("shat minute timer dao") ==
            CoreAction.SetTimer(3600))
        check("fixB volume pachash", local("volume pachash percent koro") ==
            CoreAction.Volume(VolumeMode.SET, 50))
        check("fixB info baje koyta",
            BanglaCommandParser.parse("baje koyta") == ParsedCommand.Info(InfoKind.TIME))
        check("fixB info battery level",
            BanglaCommandParser.parse("battery level koto") ==
                ParsedCommand.Info(InfoKind.BATTERY))
        check("fixB info kotokhon ai", isAi("somoy kotokhon lagbe"))
        check("fixB main screen home", local("main screen e jao") == CoreAction.Home)
        check("fixB khola apps recents", local("khola app gulo dekhao") ==
            CoreAction.Recents)
        check("fixB thamao stop", local("thamao") == CoreAction.Stop())

        // ---- FIX-B: safety notun danger phrase ----
        check("fixB pay kore ai", isAi("youtube kholo pay kore dao"))
        check("fixB order ai", isAi("daraz khule order koro"))
        check("fixB confirm ai", isAi("confirm koro"))
        check("fixB muchhe ai", isAi("muchhe dao"))
        check("fixB pass word ai", isAi("pass word dao"))

        // Phrase count exact: ager 481 + openVerb 5 + app alias 44 +
        // number 13 + back 2 + home 3 + stop 3 + recents 3 +
        // notification 2 + routineList 3 + brightness 3 + time 4 +
        // date 3 + battery 5 + settings 6 + lock 2 + calc 3 +
        // noteWrite 2 + negation 6 = 593.
        println("PHRASE VARIANT COUNT CHECK: ${BanglaCommandParser.phraseVariantCount()}")
        check("phrase variant exact 593",
            BanglaCommandParser.phraseVariantCount() == 593)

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
