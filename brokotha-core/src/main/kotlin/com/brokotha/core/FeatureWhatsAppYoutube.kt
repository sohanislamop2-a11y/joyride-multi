package com.brokotha.core

// Boss order feature 1+2: (1) WhatsApp message voice-e pathano YES-gate
// shoho, (2) YouTube video khuje chalano.
// Pure logic parser/planner — Android dependency nai, asol tap/type
// parent (CommandEngine/ServiceAdapter) plan-er dhap dhore korbe.
// BanglaCommand/CommandEngine ekhane chowa hoy nai; integration parent-er.
//
// SAFETY (kokhonoi bodlabe na):
// - WhatsApp send auto na. Plan-e ConfirmWhatsAppSend dhap TapWhatsAppSend
//  -er thik age thake; Boss "ha" na bolle parent sekhanei thambe, Send
//   tap hobe na. TapWhatsAppSend plan-er shesh dhap.
// - Message-e password/OTP/PIN/gopon code ba pay/taka-pathano/bKash type
//   kotha thakle puro plan BLOCK — type-o hobe na, Boss ha bolleo na.
// - Contact ba message na bujhle plan na, Ask (proshno) ferot jay.
// - YouTube chalano-te send/pay nai, tai yes-gate lage na; tobe query
//   na thakle Ask, ar "chalao na" (negation) hole NotMine.

/** Plan-er ekta dhap. Core dhap asol CoreAction; baki-gulo parent screen
 *  dekhe resolve korbe (chat khuje tap, prothom video tap, yes-gate). */
sealed interface FeaturePlanStep {
    data class Core(val action: CoreAction) : FeaturePlanStep

    /** WhatsApp chat list-e ei naam/number-er chat khule dao. Na mille
     *  parent thambe — vul chat-e type kora jabe na. */
    data class FindWhatsAppChat(val contact: String) : FeaturePlanStep

    /** YES-GATE: Boss-ke contact + hubuhu message shuniye "ha" nao.
     *  "Na"/chup thakle plan ekhanei shesh, porer dhap cholbe na. */
    data class ConfirmWhatsAppSend(
        val contact: String,
        val message: String,
        val promptBangla: String,
    ) : FeaturePlanStep

    /** WhatsApp Send button tap. Shudhu ConfirmWhatsAppSend-e Boss "ha"
     *  bolar porei cholbe — plan-e eta shesh dhap, gate-er thik pore. */
    data object TapWhatsAppSend : FeaturePlanStep

    /** YouTube search result-er prothom video-ta tap kore chalao.
     *  Result na ele parent thambe, andho tap na. */
    data object TapFirstYouTubeResult : FeaturePlanStep
}

sealed interface WhatsAppYoutubeResult {
    data class WhatsAppPlan(
        val contact: String,
        val message: String,
        val steps: List<FeaturePlanStep>,
    ) : WhatsAppYoutubeResult

    /** playFirst true hole search-er por prothom video chalbe;
     *  false hole shudhu search result dekhabe. */
    data class YouTubePlan(
        val query: String,
        val playFirst: Boolean,
        val steps: List<FeaturePlanStep>,
    ) : WhatsAppYoutubeResult

    /** Safety block: password/OTP/pay type kaj, plan-i banano hoy nai. */
    data class Blocked(val reasonBangla: String) : WhatsAppYoutubeResult

    /** Contact/message/query bujha jay nai — Boss-ke jiggesh koro. */
    data class Ask(val questionBangla: String) : WhatsAppYoutubeResult

    /** Ei feature-er kaj na — parent onno parser/AI-te pathabe. */
    data object NotMine : WhatsAppYoutubeResult
}

object FeatureWhatsAppYoutube {

    const val WHATSAPP_PACKAGE = "com.whatsapp"
    private const val MAX_MESSAGE_CHARS = 1000
    private const val MAX_CONTACT_TOKENS = 3

    private val politePrefixes = setOf(
        "please", "প্লিজ", "bro", "ব্রো", "voxa", "ভক্সা", "শোনো", "shono",
    )

    // WhatsApp bolar verb phrase (lomba age match hobe).
    private val whatsAppVerbs = listOf(
        listOf("message", "pathao"), listOf("মেসেজ", "পাঠাও"),
        listOf("message", "dao"), listOf("মেসেজ", "দাও"),
        listOf("message", "likho"), listOf("মেসেজ", "লিখো"),
        listOf("send", "koro"), listOf("পাঠিয়ে", "দাও"), listOf("pathiye", "dao"),
        listOf("likhe", "dao"), listOf("লিখে", "দাও"),
        listOf("bole", "dao"), listOf("বলে", "দাও"),
        listOf("bolo"), listOf("বলো"), listOf("bolun"), listOf("বলুন"),
        listOf("likho"), listOf("লিখো"), listOf("lekho"), listOf("লেখো"),
        listOf("pathao"), listOf("পাঠাও"), listOf("pathan"), listOf("পাঠান"),
        listOf("janao"), listOf("জানাও"),
    ).sortedByDescending { it.size }

    // Gopon jinis: token/phrase match (substring na — "shipping"/"pineapple"
    // -e "pin" ache bole sadharon message atkabe na).
    private val secretPhrases = listOf(
        listOf("password"), listOf("passcode"), listOf("pass", "word"),
        listOf("otp"), listOf("pin"), listOf("verification", "code"),
        listOf("security", "code"), listOf("পাসওয়ার্ড"), listOf("পাসকোড"),
        listOf("ওটিপি"), listOf("পিন"), listOf("গোপন", "কোড"),
    )

    // Taka pathano/pay: message-e thakle block. "taka peyechi" (taka
    // peyechi khobor) block na — shudhu pathano/pay-er phrase.
    private val payPhrases = listOf(
        listOf("payment"), listOf("pay", "koro"), listOf("pay", "dao"),
        listOf("pay", "kore"), listOf("taka", "pathao"), listOf("taka", "dao"),
        listOf("taka", "send"), listOf("send", "money"),
        listOf("টাকা", "পাঠাও"), listOf("টাকা", "দাও"), listOf("পেমেন্ট"),
        listOf("bkash"), listOf("বিকাশ"), listOf("nagad"), listOf("নগদ"),
        listOf("rocket"), listOf("রকেট"),
    )

    private val youTubePlayWords = setOf(
        "chalao", "chalau", "চালাও", "play", "dekhao", "দেখাও",
        "shonao", "শোনাও", "bajao", "বাজাও", "chaliye", "চালিয়ে",
    )
    private val youTubeSearchWords = setOf(
        "search", "সার্চ", "khujo", "খুঁজো", "খুজো", "খোঁজো", "khuje", "খুঁজে",
    )

    fun parse(raw: String): WhatsAppYoutubeResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return WhatsAppYoutubeResult.NotMine

        // Quoted message: bolo "ami aschi" — quote-er bhetor-ta hubuhu
        // message, bairer ongsho diye structure bujha hoy.
        val quoted = extractQuoted(trimmed)
        val structural = if (quoted != null) {
            trimmed.replace(quoted.first, " ")
        } else {
            trimmed
        }

        val originalTokens = tokenize(structural)
        val tokens = originalTokens.map { normalizeToken(it) }
        val dropPolite = tokens.takeWhile { it in politePrefixes }.size
        val orig = originalTokens.drop(dropPolite)
        val norm = tokens.drop(dropPolite)
        if (norm.isEmpty()) return WhatsAppYoutubeResult.NotMine

        val hasWhatsApp = norm.any { isWhatsAppToken(it) } ||
            containsPhrase(norm, listOf("whats", "app")) ||
            containsPhrase(norm, listOf("হোয়াটস", "অ্যাপ"))
        val hasYouTube = norm.any { isYouTubeToken(it) }

        return when {
            hasWhatsApp -> parseWhatsApp(orig, norm, quoted?.second)
            hasYouTube -> parseYouTube(orig, norm)
            else -> WhatsAppYoutubeResult.NotMine
        }
    }

    /**
     * Parent-er safety check: Send tap shudhu tokhon-i, jokhon plan-e
     * ConfirmWhatsAppSend TapWhatsAppSend-er thik age ache EBONG Boss
     * "ha" boleche. Gate chara plan eleo false — auto-send kokhonoi na.
     */
    fun whatsAppSendAllowed(plan: WhatsAppYoutubeResult.WhatsAppPlan, bossSaidYes: Boolean): Boolean {
        if (!bossSaidYes) return false
        val confirmIdx = plan.steps.indexOfFirst { it is FeaturePlanStep.ConfirmWhatsAppSend }
        val sendIdx = plan.steps.indexOfFirst { it is FeaturePlanStep.TapWhatsAppSend }
        return confirmIdx >= 0 && sendIdx == confirmIdx + 1 &&
            sendIdx == plan.steps.lastIndex
    }

    // ---- WhatsApp ----

    private fun parseWhatsApp(
        orig: List<String>,
        norm: List<String>,
        quotedMessage: String?,
    ): WhatsAppYoutubeResult {
        // Verb khujo: sobcheye age asha, soman jaygay lomba phrase age.
        var verbStart = -1
        var verbLen = 0
        for (start in norm.indices) {
            val match = whatsAppVerbs.firstOrNull { phrase ->
                start + phrase.size <= norm.size &&
                    norm.subList(start, start + phrase.size) == phrase
            }
            if (match != null) {
                verbStart = start
                verbLen = match.size
                break
            }
        }
        if (verbStart < 0) {
            // "whatsapp kholo" / "whatsapp e Rahim ke block koro" ei
            // feature-er na — app khola/block parent-er onno rasta.
            return WhatsAppYoutubeResult.NotMine
        }

        // Message: quoted thakle setai, na hole verb-er porer ongsho hubuhu.
        val messageTokens = orig.drop(verbStart + verbLen)
        val messageNorm = norm.drop(verbStart + verbLen)
        // "pathao na" / "bolo na" — na-bodhk, message na.
        if (quotedMessage == null && messageNorm.size == 1 &&
            messageNorm[0] in setOf("na", "না")
        ) {
            return WhatsAppYoutubeResult.NotMine
        }
        val message = (quotedMessage ?: messageTokens.joinToString(" "))
            .trim().trimStart(':', '-', '—').trim()
        if (message.isBlank()) {
            return WhatsAppYoutubeResult.Ask(
                "কী মেসেজ পাঠাবো, সেটা বলুন। যেমন: “রহিমকে হোয়াটসঅ্যাপে বলো আমি আসছি”।",
            )
        }
        if (message.length > MAX_MESSAGE_CHARS) {
            return WhatsAppYoutubeResult.Ask(
                "মেসেজটা অনেক বড়। ছোট করে আবার বলুন।",
            )
        }

        // Safety age: gopon/pay message type-i hobe na.
        val msgNorm = tokenize(message).map { normalizeToken(it) }
        if (secretPhrases.any { containsPhrase(msgNorm, it) }) {
            return WhatsAppYoutubeResult.Blocked(
                "নিরাপত্তার জন্য পাসওয়ার্ড/OTP/PIN জাতীয় মেসেজ আমি পাঠাবো না।",
            )
        }
        if (payPhrases.any { containsPhrase(msgNorm, it) }) {
            return WhatsAppYoutubeResult.Blocked(
                "নিরাপত্তার জন্য টাকা পাঠানো/পেমেন্টের মেসেজ আমি পাঠাবো না।",
            )
        }

        // Contact: verb-er ager ongsho theke whatsapp/message/ke bad diye baki.
        val headOrig = orig.take(verbStart)
        val headNorm = norm.take(verbStart)
        val contactParts = mutableListOf<String>()
        for (i in headNorm.indices) {
            val token = headNorm[i]
            when {
                isWhatsAppToken(token) -> Unit
                token in setOf("whats", "app", "হোয়াটস", "অ্যাপ") -> Unit
                token in setOf("message", "মেসেজ") -> Unit
                token in setOf("e", "te", "এ", "তে", "ke", "কে", "kache", "কাছে") -> Unit
                // "রহিমকে" -> "রহিম"
                token.endsWith("কে") && token.length > 2 ->
                    contactParts += headOrig[i].removeSuffix("কে")
                else -> contactParts += headOrig[i]
            }
        }
        if (contactParts.isEmpty() ||
            contactParts.all { it.lowercase() in setOf("amake", "ami", "আমাকে", "আমি") }
        ) {
            return WhatsAppYoutubeResult.Ask(
                "কাকে মেসেজ পাঠাবো? নামটা বলুন। যেমন: “রহিমকে হোয়াটসঅ্যাপে বলো আমি আসছি”।",
            )
        }
        if (contactParts.any { isYouTubeToken(normalizeToken(it)) }) {
            // Duita kaj eksathe ("youtube kholo ar whatsapp e bolo") —
            // ekta kore bolte hobe, vul jaygay message jabe na.
            return WhatsAppYoutubeResult.Ask(
                "দুইটা কাজ একসাথে বুঝতে পারলাম না। একটা একটা করে বলুন।",
            )
        }
        if (contactParts.size > MAX_CONTACT_TOKENS) {
            return WhatsAppYoutubeResult.Ask(
                "কার নামটা ঠিক বুঝতে পারলাম না। শুধু নাম আর মেসেজটা আবার বলুন।",
            )
        }
        val contact = contactParts.joinToString(" ")

        val prompt = "“$contact”-কে WhatsApp-এ এই মেসেজ পাঠাবো: “$message” — " +
            "পাঠাতে হ্যাঁ বলুন, না হলে না বলুন।"
        return WhatsAppYoutubeResult.WhatsAppPlan(
            contact = contact,
            message = message,
            steps = listOf(
                FeaturePlanStep.Core(CoreAction.OpenApp(WHATSAPP_PACKAGE, "WhatsApp")),
                FeaturePlanStep.Core(CoreAction.Wait(1500)),
                FeaturePlanStep.FindWhatsAppChat(contact),
                FeaturePlanStep.Core(
                    CoreAction.TypeText(message, fieldHint = "WhatsApp message"),
                ),
                // YES-GATE: er porei Send, Boss ha na bolle parent thambe.
                FeaturePlanStep.ConfirmWhatsAppSend(contact, message, prompt),
                FeaturePlanStep.TapWhatsAppSend,
            ),
        )
    }

    // ---- YouTube ----

    private fun parseYouTube(
        orig: List<String>,
        norm: List<String>,
    ): WhatsAppYoutubeResult {
        val hasPlay = norm.any { it in youTubePlayWords }
        val hasSearch = norm.any { it in youTubeSearchWords }
        // "youtube e gaan chalao na" — na-bodhk, chalano hobe na.
        if (norm.lastOrNull() in setOf("na", "না") && (hasPlay || hasSearch)) {
            return WhatsAppYoutubeResult.NotMine
        }

        val queryParts = mutableListOf<String>()
        for (i in norm.indices) {
            val token = norm[i]
            when {
                isYouTubeToken(token) -> Unit
                token in youTubePlayWords || token in youTubeSearchWords -> Unit
                token in setOf("koro", "করো", "dao", "দাও", "please", "প্লিজ") -> Unit
                token in setOf("video", "ভিডিও") -> Unit
                token in setOf("kholo", "খোলো", "open", "chalu", "চালু", "jao", "যাও") -> Unit
                // "youtube e X" / "youtube-e X": e/te shudhu youtube-er
                // thik pore thaklei bad, query-r bhetorer "e" thakbe.
                token in setOf("e", "te", "এ", "তে") &&
                    i > 0 && isYouTubeToken(norm[i - 1]) -> Unit
                else -> queryParts += orig[i]
            }
        }
        // Shesher "ta/টা" bad: "Messi goal video ta chalao" -> "Messi goal".
        while (queryParts.isNotEmpty() &&
            normalizeToken(queryParts.last()) in setOf("ta", "টা")
        ) {
            queryParts.removeAt(queryParts.lastIndex)
        }
        val query = queryParts.joinToString(" ").trim()

        if (query.isBlank()) {
            // Shudhu "youtube kholo" app khola — ei feature-er na.
            val openOnly = norm.any {
                it in setOf("kholo", "খোলো", "open", "chalu", "চালু", "jao", "যাও")
            }
            return if (openOnly && !hasPlay && !hasSearch) {
                WhatsAppYoutubeResult.NotMine
            } else {
                WhatsAppYoutubeResult.Ask(
                    "ইউটিউবে কী খুঁজবো? ভিডিওর নামটা বলুন। " +
                        "যেমন: “ইউটিউবে বাংলা গান চালাও”।",
                )
            }
        }

        // Chalano-r kotha thakle play, na hole shudhu khuje dekhano
        // (search result) — vul video nije theke chalano hobe na.
        val playFirst = hasPlay
        val steps = mutableListOf<FeaturePlanStep>(
            FeaturePlanStep.Core(CoreAction.YouTubeSearch(query)),
        )
        if (playFirst) {
            steps += FeaturePlanStep.Core(CoreAction.Wait(2500))
            steps += FeaturePlanStep.TapFirstYouTubeResult
        }
        return WhatsAppYoutubeResult.YouTubePlan(query, playFirst, steps)
    }

    // ---- choto helper (BanglaCommand-er pattern) ----

    private fun isWhatsAppToken(token: String): Boolean =
        token.startsWith("whatsapp") || token.startsWith("হোয়াটসঅ্যাপ") ||
            token == "wa"

    private fun isYouTubeToken(token: String): Boolean =
        token.startsWith("youtube") || token.startsWith("ইউটিউব") ||
            token == "yt"

    private fun containsPhrase(tokens: List<String>, phrase: List<String>): Boolean {
        if (phrase.size > tokens.size) return false
        return (0..tokens.size - phrase.size).any { start ->
            tokens.subList(start, start + phrase.size) == phrase
        }
    }

    /** Quote shoho ongsho + bhetorer lekha. Na thakle null. */
    private fun extractQuoted(text: String): Pair<String, String>? {
        val regex = Regex("[\"“«](.+?)[\"”»]")
        val match = regex.find(text) ?: return null
        val inside = match.groupValues[1].trim()
        if (inside.isEmpty()) return null
        return match.value to inside
    }

    private fun tokenize(text: String): List<String> =
        // ":" space kori na — message-er "5:30" noshto hobe; "bolo:"-r
        // colon token-er shesh theke trim hoy.
        text.split(' ', ',')
            .map { it.trim('।', '.', '!', '?', ',', '"', '\'', '(', ')', '“', '”', ':') }
            .filter { it.isNotEmpty() }

    private fun normalizeToken(token: String): String =
        token.lowercase()
            .map { ch -> if (ch in '০'..'৯') '0' + (ch - '০') else ch }
            .joinToString("")
}
