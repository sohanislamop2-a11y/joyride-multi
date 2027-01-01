package com.brokotha.core

// QualityHelper self-test: kotlinc thakle main chalalei bujha jabe
// history/suggestion thik ache kina. Existing test file-gulo choya hoy nai,
// tai alada file-e alada main (CoreSelfTest-er eki style).
fun main() {
    var pass = 0
    fun check(name: String, ok: Boolean) {
        check(ok) { "FAIL: $name" }
        pass++
        println("PASS: $name")
    }

    QualityHelper.clearHistory()

    // Notun user: history khali thakle starter suggestion ashe.
    check("starter suggestion", QualityHelper.suggest("").isNotEmpty())
    check("starter prefix match", QualityHelper.suggest("ইউটিউব").contains("ইউটিউব খোলো"))

    // Sadharon command record + prefix suggestion, newest first.
    check("record ok", QualityHelper.record("ব্যালান্স দেখাও"))
    check("record ok 2", QualityHelper.record("ইউটিউব খোলো"))
    check("suggest newest first", QualityHelper.suggest("").first() == "ইউটিউব খোলো")
    check("suggest prefix", QualityHelper.suggest("ব্যালান্স") == listOf("ব্যালান্স দেখাও"))
    check("suggest contains", QualityHelper.suggest("খোলো").contains("ইউটিউব খোলো"))
    check("suggest no match", QualityHelper.suggest("ক্রিকেট").isEmpty())
    check("suggest limit", QualityHelper.suggest("", limit = 1).size == 1)

    // Ek-i command abar bolle duplicate na, age chole ashe.
    QualityHelper.record("ব্যালান্স দেখাও।")
    check("dedup size", QualityHelper.size() == 2)
    check("dedup move to front", QualityHelper.suggest("").first().startsWith("ব্যালান্স"))

    // Khali / otirikto lombha command rakha hoy na.
    check("empty rejected", !QualityHelper.record("   "))
    check("too long rejected", !QualityHelper.record("ক".repeat(200)))

    // Sensitive command kokhonoi history-te jay na.
    check("otp rejected", !QualityHelper.record("ওটিপি 123456"))
    check("password rejected", !QualityHelper.record("password bolo"))
    check("payment rejected", !QualityHelper.record("৫০০ টাকা পাঠাও"))
    check("bkash rejected", !QualityHelper.record("বিকাশ খোলো"))
    check("delete rejected", !QualityHelper.record("অ্যাকাউন্ট ডিলিট করো"))
    check("phone number rejected", !QualityHelper.record("01712345678 number e call koro"))
    check("sensitive not suggested", QualityHelper.suggest("ওটিপি").isEmpty())

    // Nirdosh English kotha vul kore bad pore na ("shopping"-e "pin" ache).
    check("shopping allowed", QualityHelper.record("shopping app kholo"))

    // Cap: MAX_ENTRIES-er beshi thake na, purono bad pore.
    QualityHelper.clearHistory()
    repeat(QualityHelper.MAX_ENTRIES + 10) { QualityHelper.record("command number $it kholo") }
    check("cap respected", QualityHelper.size() == QualityHelper.MAX_ENTRIES)

    // Clear: kotogulo muchlo return kore, pore starter abar ashe.
    val cleared = QualityHelper.clearHistory()
    check("clear count", cleared == QualityHelper.MAX_ENTRIES)
    check("clear empty", QualityHelper.size() == 0)
    check("starter after clear", QualityHelper.suggest("").isNotEmpty())

    println("MOT PASS: $pass")
}
