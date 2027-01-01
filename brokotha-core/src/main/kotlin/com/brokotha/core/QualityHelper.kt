package com.brokotha.core

// Voxa quality feature: command history + suggestion helper.
// User je command bar bar bole, segulo mone rekhe "abar bolo" suggestion
// deya hoy — notun user-er jonno starter suggestion-o ache.
// Pure Kotlin, Android dependency nai, existing code-e haat deya hoy nai:
// MainActivity/CommandEngine chaile pore record()/suggest() call korbe,
// na korleo app-er kichu vange na.
//
// Safety/privacy (BanglaCommand-er niyom-er sathe mil rekhe):
// - Password / OTP / PIN / taka pathano / delete jatiyo command kokhonoi
//   history-te rakha hoy na — record() segulo fele dey (false return).
// - Lombha digit-er sari (phone number / OTP code) thakleo rakha hoy na.
// - History shudhu memory-te thake, disk/SharedPreferences-e lekha hoy na;
//   app bondho hole history muche jay. clearHistory() diyeo muchha jay.

object QualityHelper {

    /** Memory-te sorbochcho kotogulo command thakbe. */
    const val MAX_ENTRIES = 50

    /** Ekta command sorbochcho koto lombha hole history-te rakha hobe. */
    const val MAX_COMMAND_LENGTH = 120

    // Notun user-er jonno starter suggestion (history khali thakle dekhabe).
    // Sobgulo-i safe local command, sensitive kichu nai.
    private val starters = listOf(
        "ইউটিউব খোলো",
        "এখন কয়টা বাজে",
        "আজকের তারিখ কত",
        "ব্যাটারি কত আছে",
        "ফেসবুক খোলো",
        "হোয়াটসঅ্যাপ খোলো",
    )

    // Je kotha thakle command history-te rakha hobe na.
    // Bangla script + Roman + English — user jevabei boluk dhora porbe.
    private val sensitiveWords = listOf(
        "পাসওয়ার্ড", "password", "otp", "ওটিপি", "এটিপি", "pin", "পিন",
        "পাঠাও", "pathao", "send", "পেমেন্ট", "payment", "pay",
        "টাকা পাঠা", "taka patha", "বিকাশ", "bkash", "নগদ", "nagad",
        "ডিলিট", "delete", "মুছে ফেল", "muche fel", "remove",
    )

    // Newest first. synchronized diye guard kora, karon voice callback
    // onno thread theke aste pare.
    private val history = mutableListOf<String>()

    /**
     * Ekta sofol command history-te rakho.
     * Return true = rakha hoyeche, false = khali/sensitive/otirikto lombha
     * bole fele deya hoyeche (kichui store hoy nai).
     * Ek-i command abar bolle duplicate na hoye seta sobar age chole ashe.
     */
    @Synchronized
    fun record(command: String): Boolean {
        val clean = command.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty() || clean.length > MAX_COMMAND_LENGTH) return false
        if (isSensitive(clean)) return false
        history.removeAll { normalize(it) == normalize(clean) }
        history.add(0, clean)
        while (history.size > MAX_ENTRIES) history.removeAt(history.lastIndex)
        return true
    }

    /**
     * Suggestion list: age prefix match, tarpor majhkhane match,
     * prottek group-e newest first. Prefix khali hole puro history,
     * history-o khali hole starter suggestion.
     */
    @Synchronized
    fun suggest(prefix: String = "", limit: Int = 6): List<String> {
        if (limit <= 0) return emptyList()
        val needle = normalize(prefix)
        if (needle.isEmpty()) {
            val source = if (history.isEmpty()) starters else history
            return source.take(limit)
        }
        val prefixMatches = history.filter { normalize(it).startsWith(needle) }
        val containsMatches = history.filter {
            val n = normalize(it)
            !n.startsWith(needle) && needle in n
        }
        val fromHistory = (prefixMatches + containsMatches).take(limit)
        if (fromHistory.isNotEmpty()) return fromHistory
        // History-te na mille starter theke match khujo (notun user-er jonno).
        return starters.filter { normalize(it).startsWith(needle) }.take(limit)
    }

    /** History-te ekhon kotogulo command ache. */
    @Synchronized
    fun size(): Int = history.size

    /** Sob history muche felo. Return = kotogulo muchha holo. */
    @Synchronized
    fun clearHistory(): Int {
        val removed = history.size
        history.clear()
        return removed
    }

    /**
     * Command-ta sensitive kina: password/OTP/payment/delete jatiyo kotha,
     * ba 7+ digit-er sari (phone/OTP code) thakle true.
     * Bangla digit (০-৯) age English digit-e bodle neya hoy.
     */
    fun isSensitive(command: String): Boolean {
        val text = normalize(command)
        // Bangla kotha substring-ei dhora jay; English choto kotha
        // (pin/pay/send) word hisebe milte hobe, na hole "shopping"
        // ba "upay" jatiyo nirdosh command-o vul kore bad pore jabe.
        val hit = sensitiveWords.any { word ->
            if (word.all { it.code < 128 }) {
                Regex("(?<![a-z])" + Regex.escape(word) + "(?![a-z])")
                    .containsMatchIn(text)
            } else {
                word in text
            }
        }
        if (hit) return true
        val digitsOnly = text.map { ch ->
            when (ch) {
                in '০'..'৯' -> '0' + (ch - '০')
                else -> ch
            }
        }.joinToString("")
        return Regex("\\d{7,}").containsMatchIn(digitsOnly)
    }

    // Tulonar jonno normalize: choto haater okkhor, extra space bad,
    // shesh-er biroti chinno (। . ! ?) bad — "ইউটিউব খোলো।" ar
    // "ইউটিউব খোলো" ek-i command hisebe dhora hobe.
    private fun normalize(text: String): String =
        text.trim().lowercase()
            .replace(Regex("\\s+"), " ")
            .trimEnd('।', '.', '!', '?', ' ')
}
