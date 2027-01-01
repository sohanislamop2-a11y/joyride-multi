package com.brokotha.core

// Feature 5+6 self-test: ScreenModel.kt + FeatureScreenCallNote.kt + ei
// file eksathe kotlinc diye compile kore main chalalei pass/fail bojha jabe.
// Onno SelfTest file-gulor eki style (alada main, tai eksathe compile na).
fun main() {
    var pass = 0
    fun check(name: String, ok: Boolean) {
        check(ok) { "FAIL: $name" }
        pass++
        println("PASS: $name")
    }

    fun node(
        text: String? = null,
        description: String? = null,
        clickable: Boolean = false,
        editable: Boolean = false,
        password: Boolean = false,
        children: List<ScreenNode> = emptyList(),
    ) = ScreenNode(text, description, clickable, editable, password, null, children)

    // ---- Feature 5: sadharon screen summary ----
    val home = node(
        children = listOf(
            node(text = "স্বাগতম"),
            node(text = "আজকের খবর"),
            node(text = "স্বাগতম"), // duplicate, ekbar-i asbe
            node(text = "খুঁজুন", clickable = true),
            node(clickable = true, children = listOf(node(text = "সেটিংস"))),
            node(description = "নাম লিখুন", editable = true, text = "Sohan"),
        ),
    )
    val summary = BanglaScreenReader.summarize(home)
    check("summary text ache", "স্বাগতম" in summary && "আজকের খবর" in summary)
    check("summary dedup", summary.split("স্বাগতম").size == 2)
    check("summary button", "খুঁজুন" in summary && "সেটিংস" in summary)
    check("summary button count bangla digit", "বাটন আছে ২টি" in summary)
    check("summary input hint", "নাম লিখুন" in summary)
    check("editable lekha pora hoy na", "Sohan" !in summary)
    check("khali screen", BanglaScreenReader.summarize(node()) ==
        "স্ক্রিনে পড়ার মতো কিছু পেলাম না।")

    // ---- Feature 5 safety: password / OTP kokhonoi na ----
    val login = node(
        children = listOf(
            node(text = "লগইন করুন"),
            node(text = "mySecret99", password = true, editable = true,
                children = listOf(node(text = "childSecret"))),
            node(text = "আপনার OTP হলো 482913, কাউকে বলবেন না"),
            node(text = "ওটিপি ৪৮২৯১৩"),
            node(text = "password: hunter2x"),
            node(text = "482913"),
            node(text = "কোড 1 2 3 4 5 6"),
            node(text = "otp998877"),
            node(description = "OTP লিখুন", editable = true, text = "112233"),
            node(text = "কল করুন 01712345678 নম্বরে"),
        ),
    )
    val loginSummary = BanglaScreenReader.summarize(login)
    check("password man nai", "mySecret99" !in loginSummary)
    check("password child nai", "childSecret" !in loginSummary)
    check("password jayga janano hoy", "পাসওয়ার্ডের জায়গা আছে" in loginSummary)
    check("otp digit nai", "482913" !in loginSummary)
    check("otp bangla digit nai", "৪৮২৯১৩" !in loginSummary)
    check("password plain text nai", "hunter2x" !in loginSummary)
    check("bare code nai", "1 2 3 4 5 6" !in loginSummary)
    check("attached otp nai", "998877" !in loginSummary)
    check("typed otp nai", "112233" !in loginSummary)
    check("phone number nai", "01712345678" !in loginSummary)
    check("sadharon lekha thake", "লগইন করুন" in loginSummary)
    check("otp sotorko kotha thake, man na",
        "কাউকে বলবেন না" in loginSummary && "•••" in loginSummary)

    // Dam/bochor vul kore mask hoy na.
    val shop = node(children = listOf(
        node(text = "দাম 15000 টাকা"),
        node(text = "সাল 2027"),
        node(text = "otp ekhono asheni"),
        node(text = "shopping 2027 sale"),
    ))
    val shopSummary = BanglaScreenReader.summarize(shop)
    check("dam pora jay", "15000" in shopSummary)
    check("bochor pora jay", "2027" in shopSummary)
    check("otp kotha man chara thake", "otp ekhono asheni" in shopSummary)

    // Lombha screen: cap + "aro ache".
    val many = node(children = (1..20).map { node(text = "খবর নম্বর $it") })
    val manySummary = BanglaScreenReader.summarize(many)
    check("cap aro ache", "আরো কিছু আছে" in manySummary)
    check("cap shesh item nai", "খবর নম্বর 20" !in manySummary)

    // ---- Feature 5: command chena ----
    check("cmd bangla", BanglaScreenReader.isScreenReadCommand("স্ক্রিনে কী আছে?"))
    check("cmd roman", BanglaScreenReader.isScreenReadCommand("screen e ki ache"))
    check("cmd poro", BanglaScreenReader.isScreenReadCommand("স্ক্রিনটা পড়ো"))
    check("cmd na hole false", !BanglaScreenReader.isScreenReadCommand("ইউটিউব খোলো"))
    check("cmd otp chaile false",
        !BanglaScreenReader.isScreenReadCommand("screen e otp ki ache"))
    check("cmd khali false", !BanglaScreenReader.isScreenReadCommand("  "))

    // ---- Feature 6: call note plan ----
    val longCall = CallEndInfo(
        direction = CallDirection.INCOMING,
        contactName = "Rahim",
        phoneNumber = "01712345678",
        durationSec = 125,
        endedAtMillis = 123456789L,
    )
    val plan = CallNotePlanner.plan(longCall)
    check("plan prompt hobe", plan.shouldPrompt)
    check("plan prompt-e naam", "Rahim" in plan.promptBangla)
    check("plan prompt-e somoy", "২ মিনিট ৫ সেকেন্ড" in plan.promptBangla)
    check("plan phone masked", plan.maskedPhone == "••••••5678")
    check("plan prompt-e puro number nai", "01712345678" !in plan.promptBangla)
    check("plan dhap ache", plan.stepsBangla.size == 4)

    val shortCall = longCall.copy(durationSec = 5)
    check("choto call-e prompt na", !CallNotePlanner.plan(shortCall).shouldPrompt)
    val missed = longCall.copy(direction = CallDirection.MISSED, durationSec = 0)
    val missedPlan = CallNotePlanner.plan(missed)
    check("missed call-e prompt", missedPlan.shouldPrompt &&
        "মিসড কল" in missedPlan.promptBangla)
    val unknown = CallEndInfo(CallDirection.OUTGOING, null, null, 60, 1L)
    check("ojana number label", CallNotePlanner.plan(unknown).whoLabel == "নম্বর নেই")
    check("bangla digit phone mask",
        CallNotePlanner.maskPhone("০১৭১২৩৪৫৬৭৮") == "••••••5678")
    check("choto number mask", CallNotePlanner.maskPhone("1234") == "•••")

    // ---- Feature 6: draft banano + safety ----
    val draft = CallNotePlanner.buildDraft(
        longCall, "নোট রাখো: কালকে সকালে টাকা ফেরত দেবে", "১ জানুয়ারি, রাত ৯টা",
    )
    check("draft hoy", draft != null)
    check("draft prefix bad", draft!!.noteText == "কালকে সকালে টাকা ফেরত দেবে")
    check("draft title", draft.titleBangla == "কল নোট — Rahim — ১ জানুয়ারি, রাত ৯টা")
    check("draft phone masked", draft.maskedPhone == "••••••5678")

    val secretDraft = CallNotePlanner.buildDraft(
        longCall, "se OTP 482913 bollo, password: hunter2x", "আজ",
    )
    check("note otp mask", secretDraft != null && "482913" !in secretDraft.noteText)
    check("note password mask", secretDraft != null && "hunter2x" !in secretDraft.noteText)

    check("na bolle draft na",
        CallNotePlanner.buildDraft(longCall, "না", "আজ") == null)
    check("bad dao draft na",
        CallNotePlanner.buildDraft(longCall, "বাদ দাও", "আজ") == null)
    check("khali draft na",
        CallNotePlanner.buildDraft(longCall, "   ", "আজ") == null)
    check("sudhu otp draft na",
        CallNotePlanner.buildDraft(longCall, "OTP 482913", "আজ") == null)
    check("na diye shuru asol note thake",
        CallNotePlanner.buildDraft(longCall, "না, কালকে আসতে বলেছে", "আজ") != null)

    // ---- Feature 6: serialize roundtrip ----
    val tricky = draft.copy(
        contactName = "Ra|him\nX",
        noteText = "line1\nline2 \\ tab\there",
    )
    val restored = CallNoteDraft.deserialize(tricky.serialize())
    check("roundtrip soman", restored == tricky)
    check("roundtrip ek line", '\n' !in tricky.serialize())
    check("noshto line null", CallNoteDraft.deserialize("ajaira") == null)
    check("vul version null",
        CallNoteDraft.deserialize(tricky.serialize().replaceFirst("CN1", "CN9")) == null)
    // File-e keu puro number/OTP bosiye dileo ferot anar somoy mask.
    val tampered = listOf(
        "CN1", "INCOMING", "V:Rahim", "01712345678", "60", "1", "আজ",
        "OTP 482913 mone rekho",
    ).joinToString("\u001F")
    val safeRestored = CallNoteDraft.deserialize(tampered)
    check("tamper phone mask", safeRestored?.maskedPhone == "••••••5678")
    check("tamper otp mask", safeRestored != null && "482913" !in safeRestored.noteText)

    println("ALL PASS: $pass checks")
}
