package com.brokotha.core

// Voxa notun feature: CommandCoach — user vul / adha command bolle
// kachakachi thik command suggestion dey, ar Bangla help text banay
// ("ki ki bolte pari"). Catalogue-e shudhu sei command-i ache jegulo
// BanglaCommandParser asole local-e bujhe — je kaj Voxa pare na,
// setar suggestion diye user-ke vul asha deya hobe na.
// Pure Kotlin, Android dependency nai, existing code-e haat deya hoy nai:
// MainActivity/CommandEngine chaile pore didYouMean()/coachReply()/
// helpText() call korbe, na korleo app-er kichu vange na. Wiring baki.
//
// Safety (QualityHelper + BanglaCommand-er niyom-er sathe mil rekhe):
// - Catalogue-e password / OTP / PIN / taka pathano / payment / delete
//   jatiyo kono command nai, kokhonoi suggestion-e asbe na.
// - User sensitive kotha bolle didYouMean() khali list dey —
//   QualityHelper.isSensitive() diye check, tar upor bare "টাকা/taka"
//   o bad (taka niye suggestion na).
// - Coach shudhu text banay, kono command nije chalaye na, history-o
//   rakhe na (history QualityHelper-er kaj).

object CommandCoach {

    enum class Category(val banglaLabel: String) {
        APP("অ্যাপ খোলা"),
        INFO("সময়, তারিখ, ব্যাটারি"),
        TORCH("টর্চ"),
        VOLUME("শব্দ"),
        ALARM("অ্যালার্ম ও টাইমার"),
        ROUTINE("রুটিন"),
        NAVIGATION("পেছনে / হোমে যাওয়া"),
        SETTINGS("সেটিংস"),
    }

    /**
     * Ekta example command: Bangla script-e bola rup, Roman Bangla rup,
     * category, ar ek line-er Bangla help (bolle ki hobe).
     */
    data class Example(
        val bangla: String,
        val roman: String,
        val category: Category,
        val help: String,
    )

    // Shudhu safe, parser-supported command. Notun command parser-e
    // jog hole ekhaneo jog korte hobe, na hole coach seta suggest
    // korbe na (vul suggestion-er cheye na deya valo).
    private val catalogue = listOf(
        Example("ইউটিউব খোলো", "youtube kholo", Category.APP, "YouTube অ্যাপ খুলবে"),
        Example("ফেসবুক খোলো", "facebook kholo", Category.APP, "Facebook অ্যাপ খুলবে"),
        Example("হোয়াটসঅ্যাপ খোলো", "whatsapp kholo", Category.APP, "WhatsApp অ্যাপ খুলবে"),
        Example("ক্যামেরা খোলো", "camera kholo", Category.APP, "ক্যামেরা খুলবে"),
        Example("সেটিংস খোলো", "settings kholo", Category.APP, "ফোনের সেটিংস খুলবে"),
        Example("এখন কয়টা বাজে", "ekhon koyta baje", Category.INFO, "এখনকার সময় বলবে"),
        Example("আজকের তারিখ কত", "ajker tarikh koto", Category.INFO, "আজকের তারিখ বলবে"),
        Example("ব্যাটারি কত আছে", "battery koto ache", Category.INFO, "ব্যাটারি কত পারসেন্ট আছে বলবে"),
        Example("টর্চ জ্বালাও", "torch jalao", Category.TORCH, "মোবাইলের টর্চ জ্বলবে"),
        Example("টর্চ নিভাও", "torch nibhao", Category.TORCH, "টর্চ বন্ধ হবে"),
        Example("ভলিউম বাড়াও", "volume baraw", Category.VOLUME, "শব্দ বাড়বে"),
        Example("ভলিউম কমাও", "volume komaw", Category.VOLUME, "শব্দ কমবে"),
        Example("ফোন সাইলেন্ট করো", "phone silent koro", Category.VOLUME, "ফোন সাইলেন্ট হবে"),
        Example("সকাল সাতটায় অ্যালার্ম দাও", "sokal sat tay alarm dao", Category.ALARM, "সকাল ৭টায় অ্যালার্ম বাজবে"),
        Example("দশ মিনিটের টাইমার দাও", "dosh minute timer dao", Category.ALARM, "১০ মিনিট পর টাইমার বাজবে"),
        Example("রুটিনের তালিকা দেখাও", "routiner talika dekhao", Category.ROUTINE, "শেখানো রুটিনগুলোর নাম দেখাবে"),
        Example("রুটিন শেখাও সকাল", "routine shekhao sokal", Category.ROUTINE, "“সকাল” নামে নতুন রুটিন শেখা শুরু হবে"),
        Example("হোমে যাও", "home jao", Category.NAVIGATION, "হোম স্ক্রিনে যাবে"),
        Example("পেছনে যাও", "pechone jao", Category.NAVIGATION, "আগের পেজে ফিরবে"),
        Example("ওয়াইফাই সেটিংস খোলো", "wifi settings kholo", Category.SETTINGS, "Wi-Fi সেটিংস পেজ খুলবে"),
        Example("স্ক্রিনের আলো বাড়াও", "screen er alo baraw", Category.SETTINGS, "ডিসপ্লে সেটিংস খুলবে, আলো বাড়ানো যাবে"),
    )

    // QualityHelper.isSensitive()-er upor extra: bare taka kotha thakleo
    // suggestion na (taka pathano to durer kotha, taka niye kichui na).
    private val extraSensitiveWords = listOf("টাকা", "taka")

    // Ulta kaj-er jora: user "volume komaw" bolle "volume baraw"
    // suggestion-e age asbe na — score komiye deya hoy.
    private val oppositePairs = listOf(
        "বাড়াও" to "কমাও", "baraw" to "komaw",
        "জ্বালাও" to "নিভাও", "jalao" to "nibhao",
        "খোলো" to "বন্ধ", "kholo" to "bondho",
        "on" to "off", "up" to "down",
    )

    /** Er niche score hole suggestion deya hobe na (vul suggestion kharap). */
    private const val MIN_SCORE = 0.55

    /** Catalogue-er example list; category dile shudhu oi category. */
    fun examples(category: Category? = null): List<Example> =
        if (category == null) catalogue else catalogue.filter { it.category == category }

    /**
     * Vul / adha command-er kachakachi thik command, best age, sorbochcho
     * [limit] ta (1..5-e atkano). Exact thik command bolle setai ekta
     * return kore. Khali input, sensitive input, ba kachakachi kichu na
     * mille khali list.
     */
    fun didYouMean(input: String, limit: Int = 3): List<Example> {
        if (limit <= 0) return emptyList()
        val query = normalize(input)
        if (query.isEmpty() || isSensitiveInput(input)) return emptyList()

        catalogue.firstOrNull {
            normalize(it.bangla) == query || normalize(it.roman) == query
        }?.let { return listOf(it) }

        val queryTokens = query.split(' ')
        return catalogue
            .map { example ->
                val best = listOf(example.bangla, example.roman)
                    .maxOf { form -> similarity(query, queryTokens, normalize(form)) }
                example to best
            }
            .filter { it.second >= MIN_SCORE }
            .sortedByDescending { it.second }
            .take(limit.coerceAtMost(5))
            .map { it.first }
    }

    /**
     * User-ke dekhano / shonano Bangla uttor: kachakachi command thakle
     * "tumi ki bolte chaiso?", sensitive hole suggestion chara sorasori
     * na, kichu na mille help-er dike ishaara + 3 ta example.
     */
    fun coachReply(input: String): String {
        if (input.isNotBlank() && isSensitiveInput(input)) {
            return "এই ধরনের কাজ নিয়ে আমি সাজেশন দিই না। " +
                "অন্য কিছু বলো, যেমন: “ইউটিউব খোলো” বা “এখন কয়টা বাজে”।"
        }
        val matches = didYouMean(input)
        if (matches.isNotEmpty()) {
            val lines = matches.joinToString("\n") { "• “${it.bangla}” — ${it.help}" }
            return "ঠিক বুঝলাম না। তুমি কি এগুলোর একটা বলতে চাইছো?\n$lines"
        }
        val starters = examples().take(3)
            .joinToString("\n") { "• “${it.bangla}” — ${it.help}" }
        return "ঠিক বুঝলাম না। এভাবে বলতে পারো:\n$starters\n" +
            "সব কমান্ড দেখতে “সাহায্য” বলো।"
    }

    /**
     * Bangla help text: category na dile sob category group kore,
     * category dile shudhu oi category-r example.
     */
    fun helpText(category: Category? = null): String {
        val groups = if (category == null) {
            Category.entries.map { it to examples(it) }.filter { it.second.isNotEmpty() }
        } else {
            listOf(category to examples(category))
        }
        if (groups.all { it.second.isEmpty() }) {
            return "এই ভাগে এখনো কোনো উদাহরণ নেই।"
        }
        val body = groups.joinToString("\n\n") { (cat, items) ->
            buildString {
                appendLine(cat.banglaLabel)
                items.forEach { appendLine("• “${it.bangla}” — ${it.help}") }
            }.trimEnd()
        }
        return if (category == null) {
            "আমাকে এভাবে বলতে পারো:\n\n$body"
        } else {
            "${category.banglaLabel} — এভাবে বলতে পারো:\n\n$body"
        }
    }

    // ---- vitore helper ----

    private fun isSensitiveInput(input: String): Boolean {
        if (QualityHelper.isSensitive(input)) return true
        val text = normalize(input)
        return extraSensitiveWords.any { word ->
            if (word.all { it.code < 128 }) {
                Regex("(?<![a-z])" + Regex.escape(word) + "(?![a-z])")
                    .containsMatchIn(text)
            } else {
                word in text
            }
        }
    }

    // Tulonar jonno normalize: choto haater okkhor, extra space bad,
    // shesh-er biroti chinno bad — QualityHelper-er normalize-er motoi.
    private fun normalize(text: String): String =
        text.trim().lowercase()
            .replace(Regex("\\s+"), " ")
            .trimEnd('।', '.', '!', '?', ' ')

    /**
     * Query ar candidate form-er mil 0..1: token-e token-e fuzzy mil
     * (vul banan-eo dhora pore) + puro bakko-r edit distance mil,
     * ulta kaj hole penalty.
     */
    private fun similarity(query: String, queryTokens: List<String>, candidate: String): Double {
        val candidateTokens = candidate.split(' ')
        val tokenScore = (
            queryTokens.sumOf { q -> candidateTokens.maxOf { c -> tokenSimilarity(q, c) } } +
                candidateTokens.sumOf { c -> queryTokens.maxOf { q -> tokenSimilarity(q, c) } }
            ) / (queryTokens.size + candidateTokens.size)
        val maxLength = maxOf(query.length, candidate.length)
        val editScore = if (maxLength == 0) 1.0
        else 1.0 - levenshtein(query, candidate).toDouble() / maxLength
        val base = 0.55 * tokenScore + 0.45 * editScore
        return (base - oppositePenalty(queryTokens, candidateTokens)).coerceAtLeast(0.0)
    }

    private fun tokenSimilarity(a: String, b: String): Double {
        if (a == b) return 1.0
        // Ekta arektar shuru hole ("jala" / "jalao") kachakachi dhora hoy.
        if (a.length >= 3 && b.startsWith(a)) return 0.85
        if (b.length >= 3 && a.startsWith(b)) return 0.85
        val maxLength = maxOf(a.length, b.length)
        return 1.0 - levenshtein(a, b).toDouble() / maxLength
    }

    private fun oppositePenalty(queryTokens: List<String>, candidateTokens: List<String>): Double {
        for ((first, second) in oppositePairs) {
            if (first in queryTokens && second in candidateTokens && first !in candidateTokens) {
                return 0.35
            }
            if (second in queryTokens && first in candidateTokens && second !in candidateTokens) {
                return 0.35
            }
        }
        return 0.0
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(
                    previous[j] + 1,
                    current[j - 1] + 1,
                    previous[j - 1] + cost,
                )
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[b.length]
    }
}
