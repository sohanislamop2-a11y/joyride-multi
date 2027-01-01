package com.brokotha.core

// CommandCoach self-test: kotlinc thakle main chalalei bujha jabe
// suggestion/help/safety thik ache kina. QualityHelper.kt-o lagbe
// (sensitive check okhan theke ashe). Existing test file choya hoy nai,
// tai alada file-e alada main (QualityHelperSelfTest-er eki style).
fun main() {
    var pass = 0
    fun check(name: String, ok: Boolean) {
        check(ok) { "FAIL: $name" }
        pass++
        println("PASS: $name")
    }

    // Catalogue: sob category-te example ache, mot count thik.
    check("catalogue size", CommandCoach.examples().size == 21)
    check(
        "every category has examples",
        CommandCoach.Category.entries.all { CommandCoach.examples(it).isNotEmpty() },
    )
    check(
        "app category count",
        CommandCoach.examples(CommandCoach.Category.APP).size == 5,
    )

    // Catalogue-e sensitive command nai (password/OTP/PIN/taka/delete).
    check(
        "catalogue has no sensitive command",
        CommandCoach.examples().none {
            QualityHelper.isSensitive(it.bangla) || QualityHelper.isSensitive(it.roman) ||
                "টাকা" in it.bangla || "taka" in it.roman
        },
    )

    // Exact thik command bolle setai return kore.
    check(
        "exact bangla match",
        CommandCoach.didYouMean("ইউটিউব খোলো").map { it.bangla } == listOf("ইউটিউব খোলো"),
    )
    check(
        "exact roman match",
        CommandCoach.didYouMean("youtube kholo").first().bangla == "ইউটিউব খোলো",
    )

    // Vul banan / adha command-e kachakachi suggestion ashe, best age.
    check(
        "typo roman youtube",
        CommandCoach.didYouMean("yutub kholo").firstOrNull()?.bangla == "ইউটিউব খোলো",
    )
    check(
        "half torch command",
        CommandCoach.didYouMean("torch jala").firstOrNull()?.bangla == "টর্চ জ্বালাও",
    )
    check(
        "typo volume baraw",
        CommandCoach.didYouMean("volume barao").firstOrNull()?.bangla == "ভলিউম বাড়াও",
    )
    check(
        "short time question",
        CommandCoach.didYouMean("koyta baje").firstOrNull()?.bangla == "এখন কয়টা বাজে",
    )
    check(
        "bangla half command",
        CommandCoach.didYouMean("ব্যাটারি কত").firstOrNull()?.bangla == "ব্যাটারি কত আছে",
    )

    // Ulta kaj suggestion-e age ashe na: komaw bolle baraw prothom na.
    check(
        "opposite not first",
        CommandCoach.didYouMean("volume komaw").firstOrNull()?.bangla == "ভলিউম কমাও",
    )
    check(
        "torch off not on",
        CommandCoach.didYouMean("torch bondho koro").firstOrNull()?.bangla != "টর্চ জ্বালাও",
    )

    // Limit manaa hoy, limit 0 hole khali.
    check("limit respected", CommandCoach.didYouMean("kholo", limit = 2).size <= 2)
    check("limit zero empty", CommandCoach.didYouMean("kholo", limit = 0).isEmpty())
    check("default limit max 3", CommandCoach.didYouMean("kholo").size <= 3)

    // Khali / ajgubi input-e suggestion nai.
    check("empty input", CommandCoach.didYouMean("   ").isEmpty())
    check("gibberish input", CommandCoach.didYouMean("asdf qwer zxcv").isEmpty())

    // Sensitive input-e kokhonoi suggestion nai.
    check("otp no suggestion", CommandCoach.didYouMean("otp 123456 bolo").isEmpty())
    check("password no suggestion", CommandCoach.didYouMean("password kholo").isEmpty())
    check("pin no suggestion", CommandCoach.didYouMean("pin code dao").isEmpty())
    check("taka pathao no suggestion", CommandCoach.didYouMean("taka pathao").isEmpty())
    check("bangla taka no suggestion", CommandCoach.didYouMean("টাকা দাও").isEmpty())
    check("delete no suggestion", CommandCoach.didYouMean("account delete koro").isEmpty())
    check("bkash no suggestion", CommandCoach.didYouMean("bkash kholo").isEmpty())

    // coachReply: match thakle proshno + example, na thakle help ishaara,
    // sensitive hole suggestion chara na.
    val replyMatch = CommandCoach.coachReply("yutub kholo")
    check("coachReply match asks", "বলতে চাইছো" in replyMatch && "ইউটিউব খোলো" in replyMatch)
    val replyNone = CommandCoach.coachReply("asdf qwer zxcv")
    check("coachReply fallback help", "সাহায্য" in replyNone && "ইউটিউব খোলো" in replyNone)
    val replySensitive = CommandCoach.coachReply("otp bolo")
    check(
        "coachReply sensitive no suggestion",
        "সাজেশন দিই না" in replySensitive && "ওটিপি" !in replySensitive,
    )

    // helpText: sob category + ek category, Bangla label shoho.
    val helpAll = CommandCoach.helpText()
    check(
        "helpText all categories",
        CommandCoach.Category.entries.all { it.banglaLabel in helpAll },
    )
    check("helpText has examples", "ইউটিউব খোলো" in helpAll && "টর্চ জ্বালাও" in helpAll)
    val helpTorch = CommandCoach.helpText(CommandCoach.Category.TORCH)
    check(
        "helpText one category only",
        "টর্চ জ্বালাও" in helpTorch && "ইউটিউব খোলো" !in helpTorch,
    )
    check(
        "helpText no sensitive example",
        "পাসওয়ার্ড" !in helpAll && "ওটিপি" !in helpAll && "টাকা" !in helpAll,
    )

    println("MOT PASS: $pass")
}
