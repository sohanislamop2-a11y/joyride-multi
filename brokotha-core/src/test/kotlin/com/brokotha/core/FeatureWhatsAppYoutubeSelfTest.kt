package com.brokotha.core

// Feature 1+2 self-test: WhatsApp yes-gate message + YouTube khuje chalano.
// Plain check, JUnit nai — onno SelfTest file-gulor eki style.
// Chalano: CoreAction.kt + FeatureWhatsAppYoutube.kt + ei file kotlinc diye
// compile kore: java -cp <jar> com.brokotha.core.FeatureWhatsAppYoutubeSelfTest
object FeatureWhatsAppYoutubeSelfTest {

    @JvmStatic
    fun main(args: Array<String>) {
        var pass = 0
        fun check(name: String, ok: Boolean) {
            check(ok) { "FAIL: $name" }
            pass++
            println("PASS: $name")
        }
        fun wa(raw: String) =
            FeatureWhatsAppYoutube.parse(raw) as? WhatsAppYoutubeResult.WhatsAppPlan
        fun yt(raw: String) =
            FeatureWhatsAppYoutube.parse(raw) as? WhatsAppYoutubeResult.YouTubePlan
        fun isBlocked(raw: String) =
            FeatureWhatsAppYoutube.parse(raw) is WhatsAppYoutubeResult.Blocked
        fun isAsk(raw: String) =
            FeatureWhatsAppYoutube.parse(raw) is WhatsAppYoutubeResult.Ask
        fun isNotMine(raw: String) =
            FeatureWhatsAppYoutube.parse(raw) is WhatsAppYoutubeResult.NotMine

        // ---- WhatsApp: sadharon form (Roman + Bangla) ----
        val p1 = wa("Rahim ke whatsapp e bolo ami aschi")
        check("wa roman contact/message", p1?.contact == "Rahim" && p1?.message == "ami aschi")
        check("wa app age form", wa("whatsapp e Karim ke bolo ami deri korbo")
            ?.let { it.contact == "Karim" && it.message == "ami deri korbo" } == true)
        check("wa message pathao form", wa("whatsapp e Rahim ke message pathao kalke dekha hobe")
            ?.message == "kalke dekha hobe")
        check("wa bangla form", wa("রহিমকে হোয়াটসঅ্যাপে বলো আমি আসছি")
            ?.let { it.contact == "রহিম" && it.message == "আমি আসছি" } == true)
        check("wa bangla message pathao", wa("হোয়াটসঅ্যাপে রহিমকে মেসেজ পাঠাও কালকে দেখা হবে")
            ?.let { it.contact == "রহিম" && it.message == "কালকে দেখা হবে" } == true)
        check("wa dui shobdo naam", wa("Abdul Karim ke whatsapp e bolo bashay aso")
            ?.contact == "Abdul Karim")
        check("wa quoted message hubuhu", wa("Rahim ke whatsapp e bolo \"ami 5:30 e asbo!\"")
            ?.message == "ami 5:30 e asbo!")
        check("wa message-e na thakle negation na", wa("Rahim ke whatsapp e bolo ami asbo na")
            ?.message == "ami asbo na")
        check("wa message-e bolo shobdo thake", wa("Rahim ke whatsapp e bolo take bolo ami aschi")
            ?.message == "take bolo ami aschi")
        check("wa shipping/pineapple block na",
            wa("Rahim ke whatsapp e bolo shipping hoye geche pineapple anis") != null)
        check("wa taka peyechi block na",
            wa("Rahim ke whatsapp e bolo taka peyechi dhonnobad") != null)
        check("wa polite shuru", wa("bro Rahim ke whatsapp e bolo ami aschi")
            ?.contact == "Rahim")

        // ---- WhatsApp: YES-GATE plan structure ----
        check("wa plan dhap sonkhya", p1?.steps?.size == 6)
        check("wa plan prothom dhap app khola", p1?.steps?.firstOrNull() ==
            FeaturePlanStep.Core(CoreAction.OpenApp("com.whatsapp", "WhatsApp")))
        check("wa plan chat khuje", p1?.steps?.getOrNull(2) ==
            FeaturePlanStep.FindWhatsAppChat("Rahim"))
        check("wa plan type dhap", p1?.steps?.getOrNull(3) ==
            FeaturePlanStep.Core(CoreAction.TypeText("ami aschi", "WhatsApp message")))
        val confirm = p1?.steps?.getOrNull(4) as? FeaturePlanStep.ConfirmWhatsAppSend
        check("wa yes-gate send-er thik age", confirm != null &&
            p1?.steps?.getOrNull(5) == FeaturePlanStep.TapWhatsAppSend)
        check("wa yes-gate prompt-e contact+message",
            confirm?.promptBangla?.contains("Rahim") == true &&
                confirm?.promptBangla?.contains("ami aschi") == true)
        check("wa boss ha bolle send allowed",
            p1 != null && FeatureWhatsAppYoutube.whatsAppSendAllowed(p1, bossSaidYes = true))
        check("wa boss ha na bolle send kokhonoi na",
            p1 != null && !FeatureWhatsAppYoutube.whatsAppSendAllowed(p1, bossSaidYes = false))
        val gateCharPlan = WhatsAppYoutubeResult.WhatsAppPlan(
            "Rahim", "hi",
            listOf(FeaturePlanStep.TapWhatsAppSend),
        )
        check("wa gate chara plan-e ha bolleo send na",
            !FeatureWhatsAppYoutube.whatsAppSendAllowed(gateCharPlan, bossSaidYes = true))

        // ---- WhatsApp: safety block (password/OTP/PIN/pay) ----
        check("wa password block", isBlocked("Rahim ke whatsapp e bolo password 1234"))
        check("wa otp block", isBlocked("Rahim ke whatsapp e bolo otp ta pathao"))
        check("wa pin block", isBlocked("Rahim ke whatsapp e bolo pin number 4321"))
        check("wa bangla otp block", isBlocked("রহিমকে হোয়াটসঅ্যাপে বলো ওটিপি ৪৮২৯১৩"))
        check("wa taka pathao block", isBlocked("Rahim ke whatsapp e bolo 500 taka pathao"))
        check("wa payment block", isBlocked("Rahim ke whatsapp e bolo payment kore dao"))
        check("wa bkash block", isBlocked("Rahim ke whatsapp e bolo bkash e pathao"))
        check("wa quoted password-o block",
            isBlocked("Rahim ke whatsapp e bolo \"amar password holo xyz\""))

        // ---- WhatsApp: Ask / NotMine ----
        check("wa contact nai ask", isAsk("whatsapp e bolo ami aschi"))
        check("wa message nai ask", isAsk("Rahim ke whatsapp e bolo"))
        check("wa nijeke message ask", isAsk("amake whatsapp e bolo ami aschi"))
        check("wa pathao na negation notmine", isNotMine("Rahim ke whatsapp e pathao na"))
        check("wa app khola notmine", isNotMine("whatsapp kholo"))
        check("wa block koro notmine", isNotMine("whatsapp e Rahim ke block koro"))
        check("wa chara onno kotha notmine", isNotMine("torch on koro"))

        // ---- YouTube: khuje chalano ----
        val y1 = yt("youtube e Messi goal video chalao")
        check("yt play query", y1?.query == "Messi goal" && y1?.playFirst == true)
        check("yt play plan search+tap", y1?.steps?.firstOrNull() ==
            FeaturePlanStep.Core(CoreAction.YouTubeSearch("Messi goal")) &&
            y1?.steps?.lastOrNull() == FeaturePlanStep.TapFirstYouTubeResult)
        check("yt bangla chalao", yt("ইউটিউবে বাংলা গান চালাও")
            ?.let { it.query == "বাংলা গান" && it.playFirst } == true)
        check("yt search shudhu khuje", yt("youtube e funny cat search koro")
            ?.let { it.query == "funny cat" && !it.playFirst && it.steps.size == 1 } == true)
        check("yt yt short play", yt("yt e Messi goal play koro")?.playFirst == true)
        check("yt query age form", yt("Messi goal youtube e chalao")?.query == "Messi goal")
        check("yt verb chara search plan", yt("youtube e Messi goal")
            ?.let { it.query == "Messi goal" && !it.playFirst } == true)
        check("yt shonao play", yt("youtube e Rabindra sangeet shonao")?.playFirst == true)
        check("yt query nai ask", isAsk("youtube chalao"))
        check("yt app khola notmine", isNotMine("youtube kholo"))
        check("yt chalao na notmine", isNotMine("youtube e gaan chalao na"))
        check("khali kotha notmine", isNotMine(""))

        println("FEATURE WHATSAPP+YOUTUBE MOT PASS: $pass")
    }
}
