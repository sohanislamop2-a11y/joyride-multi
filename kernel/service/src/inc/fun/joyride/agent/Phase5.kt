package inc.`fun`.joyride.agent

/**
 * Phase 5 pure logic: screen fingerprinting, continue-phrase detection,
 * screen-listing capping and no-change step verdicts.
 *
 * No Android imports and no state: every function is deterministic and
 * unit-testable on the JVM.
 */
internal object Phase5 {

    /** Outcome of one agent step, judged by whether the screen changed. */
    enum class Verdict { OK, RETRY, ASK }

    /** Marker appended by [capListing] when the listing was truncated. */
    const val TRUNCATION_MARKER: String = "\n…[truncated]"

    /**
     * Stable fingerprint of a screen: the foreground [app] plus its
     * element [listing]. Whitespace runs are collapsed and [app] is
     * trimmed/lowercased, so cosmetic formatting differences do not look
     * like a screen change; any real text/app change changes the value
     * (up to normal [Int] hash collisions).
     */
    fun fingerprint(app: String, listing: String): Int {
        val normalizedApp = app.trim().lowercase()
        val normalizedListing = listing.trim().replace(WHITESPACE, " ")
        return 31 * normalizedApp.hashCode() + normalizedListing.hashCode()
    }

    /**
     * True only when the whole utterance is a bare continue phrase:
     * "চালাও", "আবার চালাও", "হ্যাঁ চালাও", "continue", "resume" or
     * "চলুক" (case/punctuation-insensitive).
     *
     * Anything with extra words is not a continue phrase — in
     * particular "রুটিন চালাও X" stays a routine command, and
     * "চালাও X" is a fresh command, not a resume.
     */
    fun isContinuePhrase(words: List<String>): Boolean {
        val normalized = words
            .map { it.trim().trim('.', ',', '!', '?', '।', ';', ':').lowercase() }
            .filter { it.isNotEmpty() }
        return normalized in CONTINUE_PHRASES
    }

    /** [isContinuePhrase] for a raw utterance, split on whitespace. */
    fun isContinuePhrase(utterance: String): Boolean =
        isContinuePhrase(utterance.split(WHITESPACE))

    /**
     * Caps [listing] at [max] characters. A listing that already fits is
     * returned unchanged; a longer one is truncated and terminated with
     * [TRUNCATION_MARKER], keeping the total length at most [max]
     * (for [max] smaller than the marker, the marker itself is cut).
     */
    fun capListing(listing: String, max: Int = 6000): String {
        if (max <= 0) return ""
        if (listing.length <= max) return listing
        if (max <= TRUNCATION_MARKER.length) return TRUNCATION_MARKER.take(max)
        return listing.take(max - TRUNCATION_MARKER.length) + TRUNCATION_MARKER
    }

    /**
     * Verdict for a step: [Verdict.OK] when the screen [changed];
     * otherwise [Verdict.RETRY] while [noChangeTries] is below 2, and
     * [Verdict.ASK] once it reaches 2, so Boss is asked instead of the
     * agent looping on a screen that is not responding.
     */
    fun stepVerdict(changed: Boolean, noChangeTries: Int): Verdict = when {
        changed -> Verdict.OK
        noChangeTries >= 2 -> Verdict.ASK
        else -> Verdict.RETRY
    }

    private val WHITESPACE = Regex("\\s+")

    private val CONTINUE_PHRASES: Set<List<String>> = setOf(
        listOf("চালাও"),
        listOf("আবার", "চালাও"),
        listOf("হ্যাঁ", "চালাও"),
        listOf("continue"),
        listOf("resume"),
        listOf("চলুক"),
    )
}
