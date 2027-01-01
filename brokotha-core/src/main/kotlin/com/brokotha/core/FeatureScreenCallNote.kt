package com.brokotha.core

// Feature 5 + 6 (pure Kotlin, Android dependency nai — kotlinc diye test hoy):
//
// (5) Screen pore Bangla-te bojhano: ScreenModel-er ScreenNode gachh theke
//     TTS-e porar moto choto Bangla summary. Safety sobar age:
//     - password node ar tar bhitore ja ache, kichui summary-te jabe na;
//       sudhu bola hobe "password-er jayga ache, seta porbo na".
//     - plain text-e OTP / PIN / password-er man thakle mask (•••):
//       keyword-er pasher man, lomba digit-shringkhol (phone/account),
//       faka-jayga diye alada kora digit code — sob dhora pore.
//     - lekhar jayga (editable) field-er bhitore lekha pora hoy na,
//       sudhu hint/naam-ta bola hoy (typed OTP/password berobe na).
//
// (6) Call note: call shesh hole note rakhar plan. Ekhane sudhu plan +
//     draft banano hoy (kothay save hobe seta caller-er kaj, jemon
//     RoutineStore-er moto file). Draft serialize/deserialize hoy, jate
//     caller file-e rekhe dite pare. Phone number sudhu shesh 4 digit,
//     note-er bhitore OTP/password thakle mask korei save hobe.
//
// Free Claude draft theke shuru, pore nije check/fix kora (draft-e
// compile-vul, OTP typo, durbol prompt-logic chilo).

private const val MASK = "•••"
private const val FIELD_SEP = '\u001F'

// ---- gopon man mask kora (screen summary + call note duitar-i) ----

// "password: abc123" / "OTP=482913" — chinho thakle porer token-tai man.
private val SECRET_WITH_MARK = Regex(
    """(?i)(?<![A-Za-z0-9])(otp|ওটিপি|pin|পিন|password|পাসওয়ার্ড|passcode|পাসকোড|secret code|গোপন কোড|verification code)(?![A-Za-z])\s*[:=]\s*\S+"""
)

// "otp482913" — keyword-er sathe lege thaka man.
private val SECRET_ATTACHED = Regex(
    """(?i)(?<![A-Za-z0-9])(otp|pin|password|passcode)[0-9০-৯]{3,}"""
)

// "otp 482913" / "আপনার ওটিপি হলো ৪৮২৯১৩" / "code is 4821" — keyword-er
// pore digit-ache emon token thakle setai man. Digit na thakle
// ("otp asheni") sadharon kotha, mask hobe na.
private val SECRET_WITH_DIGIT_VALUE = Regex(
    """(?i)(?<![A-Za-z0-9])(otp|ওটিপি|pin|পিন|password|পাসওয়ার্ড|passcode|পাসকোড|code|কোড|গোপন কোড)(?![A-Za-z])""" +
        """(\s+(?:is|holo|হলো|হচ্ছে))?\s+([A-Za-z0-9০-৯]*[0-9০-৯][A-Za-z0-9০-৯-]*)"""
)

// Faka jayga / hyphen diye alada digit code: "1 2 3 4 5 6", "482-913".
private val SPACED_DIGIT_CODE = Regex("""[0-9০-৯](?:[ -][0-9০-৯]){3,}""")

// Ek-tana digit-shringkhol. 5+ digit hole OTP/phone/account hote pare bole
// mask; kintu taka/percent-er pashe thakle dam, seta pora jay.
// 4 digit (bochor 2027) sadharonoto rakha hoy, keyword thakle uporei mask.
private val DIGIT_RUN = Regex("""[0-9০-৯]{5,}""")
private val MONEY_AFTER = Regex("""^\s*(taka|টাকা|৳|%|percent|পারসেন্ট)""", RegexOption.IGNORE_CASE)
private val MONEY_BEFORE = Regex("""(৳|tk\.?|টাকা)\s*$""", RegexOption.IGNORE_CASE)

private val WHITESPACE = Regex("""\s+""")

/** Text-er bhitore gopon man thakle mask kore ferot. Baki lekha thake. */
internal fun maskSensitiveText(text: String): String {
    var out = SECRET_WITH_MARK.replace(text) { m -> "${m.groupValues[1]}: $MASK" }
    out = SECRET_ATTACHED.replace(out) { m -> "${m.groupValues[1]}: $MASK" }
    out = SECRET_WITH_DIGIT_VALUE.replace(out) { m ->
        "${m.groupValues[1]}: $MASK"
    }
    out = SPACED_DIGIT_CODE.replace(out, MASK)
    out = DIGIT_RUN.replace(out) { m ->
        val after = out.substring(m.range.last + 1)
        val before = out.substring(0, m.range.first)
        if (MONEY_AFTER.containsMatchIn(after) || MONEY_BEFORE.containsMatchIn(before)) {
            m.value
        } else {
            MASK
        }
    }
    return out
}

/** Puro label-tai sudhu digit code kina ("482913", "৪ ৮ ২ ৯") — pora jabe na. */
private fun isBareDigitCode(label: String): Boolean {
    val compact = label.replace(" ", "").replace("-", "")
    return compact.length in 4..10 && compact.all { it in '0'..'9' || it in '০'..'৯' }
}

/** Mask korar por sudhu keyword/chinho baki kina ("OTP: •••") — asol lekha nai. */
private fun isOnlySecretRemainder(masked: String): Boolean {
    val rest = masked.replace(MASK, "").replace(Regex("""[:=।,.!?-]"""), "").trim()
    return rest.isEmpty() || rest.lowercase() in setOf(
        "otp", "ওটিপি", "pin", "পিন", "password", "পাসওয়ার্ড",
        "passcode", "পাসকোড", "code", "কোড", "গোপন কোড",
    )
}

private fun banglaDigits(text: String): String =
    text.map { ch -> if (ch in '0'..'9') '০' + (ch - '0') else ch }.joinToString("")

private fun cleanLabel(raw: String, maxChars: Int = 80): String {
    val oneLine = WHITESPACE.replace(raw, " ").trim()
    return if (oneLine.length <= maxChars) oneLine
    else oneLine.take(maxChars - 1).trimEnd() + "…"
}

// ---- Feature 5: screen pore Bangla-te bojhano ----

object BanglaScreenReader {
    private const val MAX_TEXTS = 8
    private const val MAX_BUTTONS = 8
    private const val MAX_INPUTS = 4

    private val readPhrases = listOf(
        "স্ক্রিনে কী আছে", "স্ক্রিনে কি আছে", "কী আছে স্ক্রিনে", "স্ক্রিন পড়ো",
        "স্ক্রিনটা পড়ো", "স্ক্রিন পড়ে শোনাও", "পর্দায় কী আছে", "স্ক্রিনে কী কী আছে",
        "screen e ki ache", "screen e ki ki ache", "ki ache screen e",
        "screen poro", "screen ta poro", "screen pore shonao",
        "read the screen", "read screen", "what is on the screen",
        "what's on the screen",
    )

    /**
     * User screen porte bolche kina. OTP/password jante chaile false —
     * seta summary diyeo bola hobe na, safety gate/AI-er kache jabe.
     */
    fun isScreenReadCommand(command: String): Boolean {
        val normalized = WHITESPACE.replace(command.trim().lowercase(), " ")
            .trimEnd('।', '.', '!', '?').trim()
        if (normalized.isEmpty()) return false
        val secretWords = listOf("otp", "ওটিপি", "password", "পাসওয়ার্ড", "pin", "পিন কোড")
        if (secretWords.any { it in normalized }) return false
        return readPhrases.any { it in normalized }
    }

    /**
     * Screen-er Bangla summary, TTS-e porar moto.
     * Password/OTP-er man kokhonoi asbe na (uporer safety note dekho).
     */
    fun summarize(root: ScreenNode): String {
        val texts = LinkedHashSet<String>()
        val buttons = LinkedHashSet<String>()
        val inputs = LinkedHashSet<String>()
        var hasPasswordField = false
        var droppedTexts = 0
        var droppedButtons = 0

        fun addText(value: String) {
            if (texts.size < MAX_TEXTS) texts += value else droppedTexts++
        }
        fun addButton(value: String) {
            if (buttons.size < MAX_BUTTONS) buttons += value else droppedButtons++
        }

        fun safeLabel(raw: String): String? {
            val cleaned = cleanLabel(raw)
            if (cleaned.isEmpty() || isBareDigitCode(cleaned)) return null
            val masked = maskSensitiveText(cleaned)
            // Puro-tai gopon man hole ("OTP: 482913") porar kichu nai.
            return if (isOnlySecretRemainder(masked)) null else masked
        }

        fun walk(node: ScreenNode) {
            if (node.password) {
                // Password field + tar bhitore sob bad; sudhu uposthiti janano hoy.
                hasPasswordField = true
                return
            }
            when {
                node.editable -> {
                    // Bhitore lekha na, sudhu hint/naam (description).
                    val hint = node.description?.let { safeLabel(it) }
                    if (inputs.size < MAX_INPUTS) inputs += hint ?: "লেখার জায়গা"
                    // Editable-er child-e typed lekha thakte pare — jabo na.
                    return
                }
                node.clickable -> {
                    val label = safeLabel(ButtonMatcher.displayLabel(node))
                    if (label != null) addButton(label)
                    // Button-er bhitore lekha button-er-i ongsho, alada na.
                    return
                }
                else -> {
                    if (node.hasLabel) safeLabel(node.label)?.let { addText(it) }
                    node.children.forEach(::walk)
                }
            }
        }
        walk(root)

        val parts = mutableListOf<String>()
        if (texts.isNotEmpty()) parts += "স্ক্রিনে আছে: ${texts.joinToString(", ")}।"
        if (buttons.isNotEmpty()) {
            parts += "বাটন আছে ${banglaDigits(buttons.size.toString())}টি: " +
                "${buttons.joinToString(", ")}।"
        }
        if (inputs.isNotEmpty()) parts += "লেখার জায়গা: ${inputs.joinToString(", ")}।"
        if (droppedTexts > 0 || droppedButtons > 0) parts += "আরো কিছু আছে স্ক্রিনে।"
        if (hasPasswordField) parts += "পাসওয়ার্ডের জায়গা আছে — সেটা আমি পড়বো না।"

        return if (parts.isEmpty()) "স্ক্রিনে পড়ার মতো কিছু পেলাম না।"
        else parts.joinToString(" ")
    }
}

// ---- Feature 6: call note (call pore note save plan) ----

enum class CallDirection { INCOMING, OUTGOING, MISSED, UNKNOWN }

/** Call shesh howar khobor. Caller (telephony layer) eta baniye debe. */
data class CallEndInfo(
    val direction: CallDirection,
    val contactName: String? = null,
    val phoneNumber: String? = null,
    val durationSec: Int = 0,
    val endedAtMillis: Long = 0L,
)

/**
 * Note save-er plan: prompt dekhabe kina, ki bolbe, ar dhap-gulo ki.
 * Asol save caller kore (draft serialize kore file/notes-e rakhe).
 */
data class CallNoteSavePlan(
    val shouldPrompt: Boolean,
    val promptBangla: String,
    val whoLabel: String,
    val maskedPhone: String,
    val stepsBangla: List<String>,
)

/** Save korar moto note draft. Phone sudhu masked, note-e gopon man nai. */
data class CallNoteDraft(
    val direction: CallDirection,
    val contactName: String?,
    val maskedPhone: String,
    val durationSec: Int,
    val endedAtMillis: Long,
    val dateLabel: String,
    val noteText: String,
) {
    val titleBangla: String
        get() {
            val who = contactName?.takeIf { it.isNotBlank() } ?: maskedPhone
            return "কল নোট — $who — $dateLabel"
        }

    /** Ek line-e serialize (file-e rakhar jonno). */
    fun serialize(): String = listOf(
        "CN1",
        direction.name,
        contactName?.let { "V:" + escapeField(it) } ?: "N",
        escapeField(maskedPhone),
        durationSec.toString(),
        endedAtMillis.toString(),
        escapeField(dateLabel),
        escapeField(noteText),
    ).joinToString(FIELD_SEP.toString())

    companion object {
        /** Noshto/ajana line hole null. Ferot anar somoy-o gopon man mask hoy. */
        fun deserialize(raw: String): CallNoteDraft? {
            val parts = raw.trim().split(FIELD_SEP)
            if (parts.size != 8 || parts[0] != "CN1") return null
            val direction = CallDirection.entries.firstOrNull { it.name == parts[1] }
                ?: return null
            val contact = when {
                parts[2] == "N" -> null
                parts[2].startsWith("V:") ->
                    maskSensitiveText(unescapeField(parts[2].substring(2)))
                        .takeIf { it.isNotBlank() }
                else -> return null
            }
            val duration = parts[4].toIntOrNull()?.takeIf { it >= 0 } ?: return null
            val ended = parts[5].toLongOrNull() ?: return null
            val phoneRaw = unescapeField(parts[3])
            val phone = if ('•' in phoneRaw) phoneRaw.take(16)
            else CallNotePlanner.maskPhone(phoneRaw)
            val note = maskSensitiveText(unescapeField(parts[7])).trim()
            if (note.isEmpty()) return null
            return CallNoteDraft(
                direction = direction,
                contactName = contact,
                maskedPhone = phone,
                durationSec = duration,
                endedAtMillis = ended,
                dateLabel = unescapeField(parts[6]),
                noteText = note,
            )
        }
    }
}

object CallNotePlanner {
    /** Er cheye choto call-e note chaile birokto lagbe, tai prompt na. */
    const val MIN_PROMPT_DURATION_SEC = 15
    const val MAX_NOTE_CHARS = 500

    private val cancelReplies = setOf(
        "না", "na", "no", "বাদ দাও", "bad dao", "বাতিল", "batil", "cancel",
        "skip", "নোট লাগবে না", "note lagbe na", "এখন না", "ekhon na",
        "থাক", "thak", "লাগবে না", "lagbe na", "নোট রাখবো না", "note rakhbo na",
    )

    private val notePrefixes = listOf(
        "নোট রাখো", "নোট লিখো", "লিখে রাখো", "note rakho", "note likho",
        "likhe rakho", "নোট:", "note:",
    )

    /** Phone number-er sudhu shesh 4 digit; baki mask. */
    fun maskPhone(phone: String?): String {
        if (phone.isNullOrBlank()) return "নম্বর নেই"
        val digits = phone.map { ch ->
            when {
                ch in '0'..'9' -> ch
                ch in '০'..'৯' -> '0' + (ch - '০')
                else -> null
            }
        }.filterNotNull().joinToString("")
        return when {
            digits.isEmpty() -> "নম্বর নেই"
            digits.length <= 4 -> MASK
            else -> "••••••" + digits.takeLast(4)
        }
    }

    private fun whoLabel(info: CallEndInfo): String {
        val name = info.contactName
            ?.let { cleanLabel(maskSensitiveText(it), 40) }
            ?.takeIf { it.isNotBlank() }
        return name ?: maskPhone(info.phoneNumber)
    }

    private fun durationLabel(durationSec: Int): String {
        if (durationSec <= 0) return ""
        val minutes = durationSec / 60
        val seconds = durationSec % 60
        val parts = mutableListOf<String>()
        if (minutes > 0) parts += "${banglaDigits(minutes.toString())} মিনিট"
        if (seconds > 0 || minutes == 0) parts += "${banglaDigits(seconds.toString())} সেকেন্ড"
        return parts.joinToString(" ")
    }

    /** Call shesh-e note chaibe kina + ki bolbe + save-er dhap. */
    fun plan(info: CallEndInfo): CallNoteSavePlan {
        val who = whoLabel(info)
        val masked = maskPhone(info.phoneNumber)
        val shouldPrompt = when (info.direction) {
            // Missed call-e pore call korar note kajer.
            CallDirection.MISSED -> true
            else -> info.durationSec >= MIN_PROMPT_DURATION_SEC
        }
        if (!shouldPrompt) {
            return CallNoteSavePlan(
                shouldPrompt = false,
                promptBangla = "",
                whoLabel = who,
                maskedPhone = masked,
                stepsBangla = listOf("ছোট কল, নোট চাওয়া হবে না।"),
            )
        }
        val prompt = when (info.direction) {
            CallDirection.MISSED ->
                "$who-এর মিসড কল। পরে কল করার জন্য কোনো নোট রাখবেন? " +
                    "বলুন, না হলে বলুন “না”।"
            else -> {
                val dur = durationLabel(info.durationSec)
                val durPart = if (dur.isEmpty()) "" else " ($dur কথা হয়েছে)"
                "$who-এর সাথে কল শেষ$durPart। এই কলের কোনো নোট রাখবেন? " +
                    "বলুন, না হলে বলুন “না”।"
            }
        }
        return CallNoteSavePlan(
            shouldPrompt = true,
            promptBangla = prompt,
            whoLabel = who,
            maskedPhone = masked,
            stepsBangla = listOf(
                "কল শেষে নোট রাখতে চান কিনা জিজ্ঞেস করা হবে।",
                "আপনি নোট বললে OTP/পাসওয়ার্ড থাকলে তা লুকিয়ে সেভ হবে।",
                "নোটটা “কল নোট” হিসেবে তারিখসহ রাখা হবে, নম্বরের শুধু শেষ ৪ ডিজিট থাকবে।",
                "“না” বললে কিছুই সেভ হবে না।",
            ),
        )
    }

    /**
     * User-er bola note theke save-ready draft.
     * Khali / "না" type uttor / sudhu gopon man hole null (save hobe na).
     * [dateLabel] caller baniye dey (jemon "১ জানুয়ারি, রাত ৯টা") —
     * ekhane ghori/timezone-er jhamela nai, test-eo sthir thake.
     */
    fun buildDraft(info: CallEndInfo, spokenNote: String, dateLabel: String): CallNoteDraft? {
        var text = WHITESPACE.replace(spokenNote.trim(), " ")
            .trimEnd('।', '.').trim()
        if (text.isEmpty()) return null
        if (text.lowercase() in cancelReplies) return null
        for (prefix in notePrefixes) {
            if (text.lowercase().startsWith(prefix)) {
                text = text.substring(prefix.length).trimStart(' ', ':', '—', '-').trim()
                break
            }
        }
        if (text.isEmpty() || text.lowercase() in cancelReplies) return null

        val safe = maskSensitiveText(text).take(MAX_NOTE_CHARS).trim()
        // Sudhu mask/keyword baki thakle asol note nai.
        if (isOnlySecretRemainder(safe)) return null

        val name = info.contactName
            ?.let { cleanLabel(maskSensitiveText(it), 40) }
            ?.takeIf { it.isNotBlank() }
        return CallNoteDraft(
            direction = info.direction,
            contactName = name,
            maskedPhone = maskPhone(info.phoneNumber),
            durationSec = info.durationSec.coerceAtLeast(0),
            endedAtMillis = info.endedAtMillis,
            dateLabel = cleanLabel(dateLabel, 60),
            noteText = safe,
        )
    }
}

// ---- serialize-er escape (RoutineStore-er motoi dharona) ----

private fun escapeField(value: String): String = buildString {
    for (ch in value) {
        when (ch) {
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            FIELD_SEP -> append("\\u001F")
            else -> append(ch)
        }
    }
}

private fun unescapeField(value: String): String {
    val out = StringBuilder()
    var i = 0
    while (i < value.length) {
        val ch = value[i]
        if (ch != '\\') {
            out.append(ch)
            i++
            continue
        }
        when (value.getOrNull(i + 1)) {
            '\\' -> { out.append('\\'); i += 2 }
            'n' -> { out.append('\n'); i += 2 }
            'r' -> { out.append('\r'); i += 2 }
            't' -> { out.append('\t'); i += 2 }
            'u' -> {
                val hex = value.substring(i + 2, minOf(i + 6, value.length))
                val code = if (hex.length == 4) hex.toIntOrNull(16) else null
                if (code != null) {
                    out.append(code.toChar())
                    i += 6
                } else {
                    out.append('\\')
                    i++
                }
            }
            else -> { out.append('\\'); i++ }
        }
    }
    return out.toString()
}
