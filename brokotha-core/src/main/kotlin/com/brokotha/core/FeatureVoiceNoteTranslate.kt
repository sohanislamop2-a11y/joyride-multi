package com.brokotha.core

// Feature 9+10: (9) voice dictation note save, (10) Bangla-English translate.
// Pure Kotlin, Android dependency nai — CommandEngine pore eta dakbe,
// ekhane kono file/network kaj nai (serialize text caller file-e rakhbe).
//
// SAFETY (sobcheye boro niyom): password / OTP / PIN / passcode / gopon
// code note-e SAVE hobe na, translate-er server-AI plan-eo jabe na.
// Secret dhora porle kaj theme jabe, asol lekha ferot-o deoa hobe na.
// Translate: chena common phrase offline dictionary theke, na mille
// NeedsServerAi plan (prompt shoho) — server-e pathano caller-er kaj,
// ekhane network call nai. Server na thakle Bangla fallback message ache.

// ---------------------------------------------------------------- note ----

data class VoiceNote(val id: Long, val text: String, val createdAtMs: Long)

sealed interface NoteCommand {
    /** "note likho X" / "likhe rakho X" — X note hisebe save. */
    data class Save(val text: String) : NoteCommand

    /** "note gulo dekhao" — sob note-er talika. */
    data object ListAll : NoteCommand

    /** "shesh note poro" (index null) ba "2 number note poro" (index 2, 1-based). */
    data class Read(val index: Int?) : NoteCommand

    /** "2 number note muche felo" — index 1-based. Caller yes-gate chaile age nebe. */
    data class Delete(val index: Int) : NoteCommand
}

enum class NoteReject { EMPTY, TOO_LONG, SECRET, STORE_FULL }

sealed interface NoteSaveResult {
    data class Saved(val note: VoiceNote, val messageBangla: String) : NoteSaveResult
    data class Rejected(val reason: NoteReject, val messageBangla: String) : NoteSaveResult
}

/**
 * Secret kina: password/OTP/PIN/passcode/gopon-code shobdo thaklei secret,
 * "code" shobder pashe digit thakleo, ar sudhu 4-8 digit-er note-o
 * (OTA OTP/PIN hote pare). Sadharon bakke digit (dam, tarikh, phone
 * number shoho lomba digit) secret na.
 */
object SecretGuard {
    private val secretPhrases = listOf(
        "password", "pass word", "passcode", "pass code", "otp",
        "one time password", "one-time password", "verification code",
        "security code", "auth code", "pin code", "pin number",
        "secret code", "gopon code", "gopon pin",
        "পাসওয়ার্ড", "পাসকোড", "ওটিপি", "গোপন কোড", "পিন কোড",
        "ভেরিফিকেশন কোড",
    )
    // Ek-shobdo secret: alada token holei (jemon "pin 1234", "amar pin").
    private val secretTokens = setOf("pin", "otp", "পিন")

    fun isSecret(raw: String): Boolean {
        val text = raw.lowercase().replace(Regex("\\s+"), " ").trim()
        if (text.isEmpty()) return false
        if (secretPhrases.any { it in text }) return true
        val tokens = text.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        if (tokens.any { it in secretTokens }) return true
        // "code 482910" / "482910 code" — code-er pashe digit manei gopon code.
        if ("code" in tokens || "কোড" in tokens) {
            if (tokens.any { t -> t.any { it.isDigit() } }) return true
        }
        // Sudhu 4-8 digit (Bangla digit shoho) = OTP/PIN hote pare, save na.
        val digitsOnly = text.replace(" ", "")
            .map { ch -> if (ch in '০'..'৯') '0' + (ch - '০') else ch }
            .joinToString("")
        if (digitsOnly.length in 4..8 && digitsOnly.all { it.isDigit() }) return true
        return false
    }
}

object VoiceNoteParser {
    // Save prefix: lomba age, na hole choto prefix age kheye felbe.
    private val savePrefixes = listOf(
        "নোটে লিখে রাখো", "নোট লিখে রাখো", "note e likhe rakho", "note likhe rakho",
        "নোটে লিখো", "নোট লিখো", "নোটে লেখো", "নোট লেখো",
        "note e likho", "note likho", "note e lekho", "note lekho",
        "লিখে রাখো", "likhe rakho", "লিখে রাখ", "likhe rakh",
        "নোট করো", "note koro", "নোট সেভ করো", "note save koro",
        "মনে রাখো", "mone rakho",
    ).sortedByDescending { it.length }

    private val listPhrases = setOf(
        "নোটগুলো দেখাও", "নোটের তালিকা", "নোট তালিকা", "কী কী নোট আছে",
        "কি কি নোট আছে", "note gulo dekhao", "note list", "noter talika",
        "ki ki note ache", "sob note dekhao", "সব নোট দেখাও",
    )
    private val readLastPhrases = setOf(
        "শেষ নোট পড়ো", "শেষ নোটটা পড়ো", "নোট পড়ো", "নোটটা পড়ো",
        "shesh note poro", "shesh note ta poro", "note poro", "note ta poro",
        "last note poro",
    )

    private val numberWords = mapOf(
        "এক" to 1, "দুই" to 2, "তিন" to 3, "চার" to 4, "পাঁচ" to 5,
        "ek" to 1, "dui" to 2, "tin" to 3, "char" to 4, "pach" to 5, "panch" to 5,
        "prothom" to 1, "প্রথম" to 1, "ditiyo" to 2, "দ্বিতীয়" to 2,
        "tritiyo" to 3, "তৃতীয়" to 3,
    )

    /** Note command hole NoteCommand, na hole null (onno command / AI). */
    fun parse(raw: String): NoteCommand? {
        val trimmed = raw.trim().trimEnd('।', '.').trim()
        if (trimmed.isEmpty()) return null
        val norm = trimmed.lowercase().replace(Regex("\\s+"), " ")

        if (norm in listPhrases) return NoteCommand.ListAll
        if (norm in readLastPhrases) return NoteCommand.Read(null)

        // "2 number note poro/muche felo", "dui number note ta poro".
        indexedNote(norm)?.let { return it }

        for (prefix in savePrefixes) {
            if (norm == prefix) return NoteCommand.Save("")
            if (norm.startsWith("$prefix ") || norm.startsWith("$prefix:") ||
                norm.startsWith("$prefix,")
            ) {
                // Asol lekha original case-ei thakbe; prefix doirgho diye kata.
                // Roman/Bangla prefix-er doirgho original-eo ek-i (case bodlay na).
                val rest = trimmed.substring(prefix.length)
                    .trimStart(' ', ':', ',').trim()
                return NoteCommand.Save(rest)
            }
        }
        return null
    }

    private fun indexedNote(norm: String): NoteCommand? {
        val tokens = norm.split(' ')
        // Shape: <number> [number|নম্বর] note|নোট [ta|টা] poro|পড়ো / muche|মুছে ...
        if (tokens.size < 3) return null
        val index = parseIndex(tokens[0]) ?: return null
        var i = 1
        if (tokens[i] in setOf("number", "নম্বর", "no")) i++
        if (i >= tokens.size || tokens[i] !in setOf("note", "নোট")) return null
        i++
        if (i < tokens.size && tokens[i] in setOf("ta", "টা", "টি")) i++
        if (i >= tokens.size) return null
        val verb = tokens.subList(i, tokens.size).joinToString(" ")
        return when (verb) {
            "poro", "পড়ো", "poro to", "dekhao", "দেখাও" -> NoteCommand.Read(index)
            "muche felo", "muche dao", "মুছে ফেলো", "মুছে দাও",
            "delete koro", "ডিলিট করো" -> NoteCommand.Delete(index)
            else -> null
        }
    }

    private fun parseIndex(token: String): Int? {
        val cleaned = token.map { ch -> if (ch in '০'..'৯') '0' + (ch - '০') else ch }
            .joinToString("")
        cleaned.toIntOrNull()?.let { return if (it in 1..999) it else null }
        return numberWords[token]
    }
}

/**
 * Note joma rakhar jayga (memory-te). File-e rakhar jonno
 * serialize()/deserialize() — caller filesDir-e likhbe (RoutineStore pattern).
 */
class VoiceNoteStore {
    private val notes = mutableListOf<VoiceNote>()
    private var nextId = 1L

    fun save(text: String, nowMs: Long): NoteSaveResult {
        val clean = text.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) {
            return NoteSaveResult.Rejected(
                NoteReject.EMPTY,
                "নোটে লেখার কিছু পাইনি। “নোট লিখো” বলে তারপর কথাটা বলুন।",
            )
        }
        if (SecretGuard.isSecret(clean)) {
            // Asol lekha message-eo ferot na.
            return NoteSaveResult.Rejected(
                NoteReject.SECRET,
                "পাসওয়ার্ড, OTP বা গোপন কোড নোটে সেভ করি না — নিরাপত্তার জন্য।",
            )
        }
        if (clean.length > MAX_NOTE_CHARS) {
            return NoteSaveResult.Rejected(
                NoteReject.TOO_LONG,
                "নোটটা অনেক বড়। ছোট করে আবার বলুন।",
            )
        }
        if (notes.size >= MAX_NOTES) {
            return NoteSaveResult.Rejected(
                NoteReject.STORE_FULL,
                "নোট অনেক হয়ে গেছে। পুরনো নোট মুছে তারপর আবার বলুন।",
            )
        }
        val note = VoiceNote(nextId++, clean, nowMs)
        notes += note
        return NoteSaveResult.Saved(note, "নোট সেভ হয়ে গেছে: “$clean”।")
    }

    fun list(): List<VoiceNote> = notes.toList()

    /** index 1-based; null hole shesh note. Na thakle null. */
    fun read(index: Int?): VoiceNote? =
        if (index == null) notes.lastOrNull() else notes.getOrNull(index - 1)

    /** index 1-based. Muche gele sei note, na mille null. */
    fun delete(index: Int): VoiceNote? =
        if (index in 1..notes.size) notes.removeAt(index - 1) else null

    fun listMessageBangla(): String {
        if (notes.isEmpty()) return "এখনো কোনো নোট সেভ করা হয়নি। “নোট লিখো” বলে বলুন।"
        val lines = notes.mapIndexed { i, n -> "${i + 1}. ${n.text}" }
        return "মোট ${notes.size}টি নোট:\n" + lines.joinToString("\n")
    }

    /** Proti line: id<TAB>createdAtMs<TAB>escaped-text. Header v1. */
    fun serialize(): String = buildString {
        appendLine(HEADER)
        for (n in notes) {
            append(n.id).append('\t').append(n.createdAtMs).append('\t')
                .append(escape(n.text)).append('\n')
        }
    }

    /**
     * Serialize kora text theke load (ager note bodle jay).
     * Noshto line bad, secret line-o bad (file bodle secret dhukleo save na).
     * Ferot: koto note load holo.
     */
    fun deserialize(blob: String): Int {
        notes.clear()
        nextId = 1L
        var loaded = 0
        for (line in blob.lines()) {
            if (line.isBlank() || line == HEADER) continue
            if (notes.size >= MAX_NOTES) break
            val parts = line.split('\t', limit = 3)
            if (parts.size != 3) continue
            val id = parts[0].toLongOrNull() ?: continue
            val at = parts[1].toLongOrNull() ?: continue
            val text = unescape(parts[2]).trim()
            if (text.isEmpty() || text.length > MAX_NOTE_CHARS) continue
            if (SecretGuard.isSecret(text)) continue
            notes += VoiceNote(id, text, at)
            if (id >= nextId) nextId = id + 1
            loaded++
        }
        return loaded
    }

    private fun escape(text: String): String = text
        .replace("\\", "\\\\").replace("\t", "\\t")
        .replace("\n", "\\n").replace("\r", "\\r")

    private fun unescape(text: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            if (text[i] == '\\' && i + 1 < text.length) {
                when (text[i + 1]) {
                    't' -> out.append('\t')
                    'n' -> out.append('\n')
                    'r' -> out.append('\r')
                    '\\' -> out.append('\\')
                    else -> out.append(text[i + 1])
                }
                i += 2
            } else {
                out.append(text[i]); i++
            }
        }
        return out.toString()
    }

    companion object {
        const val MAX_NOTE_CHARS = 2000
        const val MAX_NOTES = 500
        private const val HEADER = "voxa-notes-v1"
    }
}

// ------------------------------------------------------------ translate ----

enum class TranslateDirection { BN_TO_EN, EN_TO_BN }

/**
 * Server AI fallback plan: offline-e na mille caller ei prompt server-e
 * pathabe. Ekhane network nai. Secret lekha plan-e kokhonoi thake na —
 * secret hole plan-i bane na (TranslateResult.BlockedSecret).
 */
data class ServerAiTranslatePlan(
    val sourceText: String,
    val direction: TranslateDirection,
    val prompt: String,
    /** Server/internet na thakle user-ke bolar Bangla kotha. */
    val offlineFallbackBangla: String,
)

sealed interface TranslateResult {
    /** Offline dictionary thekei pawa geche, server lagbe na. */
    data class Offline(
        val translated: String,
        val direction: TranslateDirection,
        val messageBangla: String,
    ) : TranslateResult

    /** Dictionary-te nai — server AI lagbe, plan ready. */
    data class NeedsServerAi(val plan: ServerAiTranslatePlan) : TranslateResult

    /** Password/OTP type lekha — translate-o na, server-eo na. */
    data class BlockedSecret(val messageBangla: String) : TranslateResult

    data class Empty(val messageBangla: String) : TranslateResult
}

data class TranslateCommand(val text: String, val direction: TranslateDirection?)

object BanglaEnglishTranslator {

    // Common phrase: Bangla script + Roman -> English.
    // Ulto dik (EN->BN) ek-i talika theke bane (Bangla script ferot).
    private data class Phrase(val bangla: String, val roman: String, val english: String)

    private val phrases = listOf(
        Phrase("আসসালামু আলাইকুম", "assalamu alaikum", "peace be upon you"),
        Phrase("ধন্যবাদ", "dhonnobad", "thank you"),
        Phrase("অনেক ধন্যবাদ", "onek dhonnobad", "thank you very much"),
        Phrase("স্বাগতম", "shagotom", "welcome"),
        Phrase("কেমন আছেন", "kemon achen", "how are you"),
        Phrase("কেমন আছো", "kemon acho", "how are you"),
        Phrase("আমি ভালো আছি", "ami valo achi", "i am fine"),
        Phrase("ভালো আছি", "valo achi", "i am fine"),
        Phrase("আপনার নাম কী", "apnar naam ki", "what is your name"),
        Phrase("আমার নাম", "amar naam", "my name is"),
        Phrase("দয়া করে", "doya kore", "please"),
        Phrase("ক্ষমা করুন", "khoma korun", "sorry"),
        Phrase("মাফ করবেন", "maf korben", "excuse me"),
        Phrase("হ্যাঁ", "hyaa", "yes"),
        Phrase("না", "na", "no"),
        Phrase("ঠিক আছে", "thik ache", "okay"),
        Phrase("আচ্ছা", "accha", "okay"),
        Phrase("সাহায্য করুন", "sahajjo korun", "please help me"),
        Phrase("আমাকে সাহায্য করুন", "amake sahajjo korun", "please help me"),
        Phrase("আবার বলুন", "abar bolun", "say it again"),
        Phrase("ধীরে বলুন", "dhire bolun", "speak slowly"),
        Phrase("বুঝতে পারিনি", "bujhte parini", "i did not understand"),
        Phrase("বুঝেছি", "bujhchi", "i understand"),
        Phrase("দাম কত", "dam koto", "how much is it"),
        Phrase("কত টাকা", "koto taka", "how much money"),
        Phrase("এটা কোথায়", "eta kothay", "where is this"),
        Phrase("কোথায়", "kothay", "where"),
        Phrase("কখন", "kokhon", "when"),
        Phrase("কে", "ke", "who"),
        Phrase("কী", "ki", "what"),
        Phrase("কেন", "keno", "why"),
        Phrase("কিভাবে", "kivabe", "how"),
        Phrase("আজকে", "ajke", "today"),
        Phrase("আগামীকাল", "agamikal", "tomorrow"),
        Phrase("কালকে", "kalke", "tomorrow"),
        Phrase("গতকাল", "gotokal", "yesterday"),
        Phrase("এখন", "ekhon", "now"),
        Phrase("পরে", "pore", "later"),
        Phrase("সকাল", "sokal", "morning"),
        Phrase("দুপুর", "dupur", "noon"),
        Phrase("বিকাল", "bikal", "afternoon"),
        Phrase("সন্ধ্যা", "sondha", "evening"),
        Phrase("রাত", "rat", "night"),
        Phrase("শুভ সকাল", "shubho sokal", "good morning"),
        Phrase("শুভ রাত্রি", "shubho ratri", "good night"),
        Phrase("পানি", "pani", "water"),
        Phrase("খাবার", "khabar", "food"),
        Phrase("ভাত", "vat", "rice"),
        Phrase("চা", "cha", "tea"),
        Phrase("ডাক্তার", "daktar", "doctor"),
        Phrase("হাসপাতাল", "hospital", "hospital"),
        Phrase("পুলিশ", "police", "police"),
        Phrase("বাজার", "bazar", "market"),
        Phrase("দোকান", "dokan", "shop"),
        Phrase("বাসা", "basa", "home"),
        Phrase("স্কুল", "school", "school"),
        Phrase("বন্ধু", "bondhu", "friend"),
        Phrase("মা", "ma", "mother"),
        Phrase("বাবা", "baba", "father"),
        Phrase("আমি যাচ্ছি", "ami jacchi", "i am going"),
        Phrase("আমি আসছি", "ami aschi", "i am coming"),
        Phrase("অপেক্ষা করুন", "opekkha korun", "please wait"),
        Phrase("তাড়াতাড়ি", "taratari", "quickly"),
        Phrase("সাবধানে", "sabdhan e", "carefully"),
        Phrase("আমি জানি না", "ami jani na", "i do not know"),
        Phrase("জানি না", "jani na", "i do not know"),
        Phrase("ভালোবাসি", "valobasi", "i love you"),
        Phrase("আল্লাহ হাফেজ", "allah hafez", "goodbye"),
        Phrase("বিদায়", "biday", "goodbye"),
        Phrase("শুভ জন্মদিন", "shubho jonmodin", "happy birthday"),
        Phrase("অভিনন্দন", "ovinondon", "congratulations"),
        Phrase("কয়টা বাজে", "koyta baje", "what time is it"),
        Phrase("আমি ক্ষুধার্ত", "ami khudarto", "i am hungry"),
        Phrase("আমি ক্লান্ত", "ami klanto", "i am tired"),
    )

    private val bnToEn: Map<String, String> = buildMap {
        for (p in phrases) {
            put(normalize(p.bangla), p.english)
            put(normalize(p.roman), p.english)
        }
    }
    private val enToBn: Map<String, String> = buildMap {
        for (p in phrases) putIfAbsent(normalize(p.english), p.bangla)
    }

    /** Offline dictionary-te koto phrase ache (report/QA exact count). */
    fun phraseCount(): Int = phrases.size

    /**
     * Translate koro. direction null hole nije bujhe ney: Bangla script
     * thakle BN->EN; na hole age Roman-Bangla dictionary, tarpor English.
     */
    fun translate(raw: String, direction: TranslateDirection? = null): TranslateResult {
        val text = raw.trim().replace(Regex("\\s+"), " ")
        if (text.isEmpty()) {
            return TranslateResult.Empty("কী অনুবাদ করবো, কথাটা বলুন।")
        }
        if (SecretGuard.isSecret(text)) {
            return TranslateResult.BlockedSecret(
                "পাসওয়ার্ড, OTP বা গোপন কোড অনুবাদ করি না, সার্ভারেও পাঠাই না।",
            )
        }
        val key = normalize(text)
        val hasBangla = text.any { it in 'ঀ'..'৿' }
        val dir = direction ?: if (hasBangla) TranslateDirection.BN_TO_EN else null

        if (dir == TranslateDirection.BN_TO_EN || dir == null) {
            bnToEn[key]?.let {
                return TranslateResult.Offline(
                    it, TranslateDirection.BN_TO_EN,
                    "ইংরেজিতে: $it",
                )
            }
            if (dir == TranslateDirection.BN_TO_EN) return needsServer(text, dir)
        }
        if (dir == TranslateDirection.EN_TO_BN || dir == null) {
            enToBn[key]?.let {
                return TranslateResult.Offline(
                    it, TranslateDirection.EN_TO_BN,
                    "বাংলায়: $it",
                )
            }
            if (dir == TranslateDirection.EN_TO_BN) return needsServer(text, dir)
        }
        // Auto: dictionary-te nai. Bangla script na thakle English dhore
        // BN-te, Roman-Bangla hole ulto hoto — server prompt-e duitai bola
        // thake jate AI thik dik bujhe ney.
        return needsServer(
            text,
            if (hasBangla) TranslateDirection.BN_TO_EN else TranslateDirection.EN_TO_BN,
        )
    }

    private fun needsServer(text: String, dir: TranslateDirection): TranslateResult {
        val target = if (dir == TranslateDirection.BN_TO_EN) "English" else "Bangla"
        val source = if (dir == TranslateDirection.BN_TO_EN) {
            "Bangla (script or Roman Bangla)"
        } else {
            "English (if the text is actually Roman Bangla, translate it to English instead)"
        }
        val plan = ServerAiTranslatePlan(
            sourceText = text,
            direction = dir,
            prompt = "Translate the following $source text to $target. " +
                "Reply with only the translation, nothing else. " +
                "Never output any password, OTP, PIN or secret code.\nText: $text",
            offlineFallbackBangla =
                "এই কথাটা আমার অফলাইন তালিকায় নেই। ইন্টারনেট থাকলে সার্ভার AI দিয়ে অনুবাদ করে দেবো।",
        )
        return TranslateResult.NeedsServerAi(plan)
    }

    /**
     * Translate command parse: "translate koro X", "X er english ki",
     * "english e bolo X", "banglay bolo X", "X mane ki".
     * Command na hole null.
     */
    fun parseCommand(raw: String): TranslateCommand? {
        val trimmed = raw.trim().trimEnd('।', '.').trim()
        if (trimmed.isEmpty()) return null
        val norm = trimmed.lowercase().replace(Regex("\\s+"), " ")

        // Suffix shape age: "dhonnobad er english ki", "thank you er bangla ki".
        for ((suffix, dir) in listOf(
            " এর ইংরেজি কী" to TranslateDirection.BN_TO_EN,
            " এর ইংরেজি কি" to TranslateDirection.BN_TO_EN,
            " er english ki" to TranslateDirection.BN_TO_EN,
            " english e ki hobe" to TranslateDirection.BN_TO_EN,
            " এর বাংলা কী" to TranslateDirection.EN_TO_BN,
            " এর বাংলা কি" to TranslateDirection.EN_TO_BN,
            " er bangla ki" to TranslateDirection.EN_TO_BN,
            " banglay ki hobe" to TranslateDirection.EN_TO_BN,
            " বাংলায় কী হবে" to TranslateDirection.EN_TO_BN,
            " ইংরেজিতে কী হবে" to TranslateDirection.BN_TO_EN,
        )) {
            if (norm.endsWith(suffix) && norm.length > suffix.length) {
                val text = trimmed.dropLast(suffix.length).trim().trimEnd(',', ':').trim()
                if (text.isNotEmpty()) return TranslateCommand(text, dir)
            }
        }
        // Prefix shape: "translate koro X", "english e bolo X", "banglay bolo X".
        for ((prefix, dir) in listOf(
            "translate koro" to null,
            "translate karo" to null,
            "অনুবাদ করো" to null,
            "onubad koro" to null,
            "english e bolo" to TranslateDirection.BN_TO_EN,
            "ইংরেজিতে বলো" to TranslateDirection.BN_TO_EN,
            "english e translate koro" to TranslateDirection.BN_TO_EN,
            "banglay bolo" to TranslateDirection.EN_TO_BN,
            "বাংলায় বলো" to TranslateDirection.EN_TO_BN,
            "bangla e bolo" to TranslateDirection.EN_TO_BN,
        ).sortedByDescending { it.first.length }) {
            if (norm.startsWith("$prefix ") || norm.startsWith("$prefix:")) {
                val text = trimmed.substring(prefix.length)
                    .trimStart(' ', ':', ',').trim()
                if (text.isNotEmpty()) return TranslateCommand(text, dir)
                return null
            }
        }
        return null
    }

    /** Matching key: choto case, punctuation bad, space ekta. */
    private fun normalize(text: String): String = text.lowercase()
        .replace(Regex("[।.!?,;:'\"()]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
}
