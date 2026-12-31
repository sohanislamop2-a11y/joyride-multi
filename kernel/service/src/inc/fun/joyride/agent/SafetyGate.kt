package inc.`fun`.joyride.agent

/**
 * Phase 1 safety gate (Operator-style): consequential actions pause for the
 * user's explicit yes in code, not only in the model prompt. Pure logic over
 * the screen listing, so it is unit-testable without Android.
 */
internal object SafetyGate {

    internal class Verdict(val kind: Kind, val reason: String, val signature: String) {
        enum class Kind { ALLOW, CONFIRM, BLOCK }
    }

    private val allow = Verdict(Verdict.Kind.ALLOW, "", "")

    // English + Bangla labels for actions that send, pay, buy, delete or confirm.
    private val dangerous = listOf(
        "send", "post", "publish", "pay", "payment", "buy", "purchase", "checkout",
        "confirm", "delete", "remove", "transfer", "place order", "order now",
        "submit", "book now", "subscribe", "donate", "withdraw", "sell",
        "পাঠান", "পাঠাও", "পোস্ট", "পেমেন্ট", "টাকা দিন", "কিনুন", "কেনা",
        "মুছুন", "মুছে", "ডিলিট", "নিশ্চিত", "অর্ডার করুন", "জমা দিন", "সাবমিট",
    )

    private val line = Regex("""^\[(\d+)]\s+([a-z ]+?)(?:\s+"([^"]*)")?(?:\s+\([^)]*\))*\s+at\s+(-?\d+),(-?\d+)\s*$""")

    internal class Item(val id: Int, val role: String, val label: String, val x: Int, val y: Int)

    fun items(listing: String): List<Item> = listing.lineSequence().mapNotNull { raw ->
        val m = line.matchEntire(raw.trim()) ?: return@mapNotNull null
        Item(
            m.groupValues[1].toInt(), m.groupValues[2].trim(),
            m.groupValues[3].trim(), m.groupValues[4].toInt(), m.groupValues[5].toInt(),
        )
    }.toList()

    private fun isDangerous(label: String): Boolean {
        val low = label.lowercase()
        return dangerous.any { word ->
            if (word.all { it.code < 128 }) {
                // Whole-word match for English so "sender" or "postpone" do not trip the gate.
                Regex("""(?<![a-z])${Regex.escape(word)}(?![a-z])""").containsMatchIn(low)
            } else word in low
        }
    }

    /** [approved] is the one-time signature the user already said yes to. */
    fun check(action: AgentAction, listing: String, approved: String?): Verdict {
        val items = items(listing)
        val verdict = when (action) {
            is AgentAction.Tap -> tapVerdict(action, items)
            is AgentAction.Type -> typeVerdict(action, items)
            is AgentAction.Key ->
                if (action.key == "enter") confirm("Press Enter (this can send or submit)", "key:enter")
                else allow
            // A swipe ending on a dangerous button can press it without a Tap.
            is AgentAction.Swipe -> tapVerdict(
                AgentAction.Tap(Spot(null, action.toX, action.toY), false), items,
            )
            else -> allow
        }
        return if (verdict.kind == Verdict.Kind.CONFIRM && verdict.signature == approved) allow else verdict
    }

    private fun tapVerdict(action: AgentAction.Tap, items: List<Item>): Verdict {
        val target = action.at.element?.let { id -> items.firstOrNull { it.id == id } }
            ?: items.filter { isDangerous(it.label) }
                .minByOrNull { (it.x - action.at.x) * (it.x - action.at.x) + (it.y - action.at.y) * (it.y - action.at.y) }
                ?.takeIf {
                    val dx = it.x - action.at.x
                    val dy = it.y - action.at.y
                    dx * dx + dy * dy <= 90 * 90
                }
        if (target == null) return allow
        if (target.role == "password field")
            return Verdict(Verdict.Kind.BLOCK, "password field", "password:${target.id}")
        if (!isDangerous(target.label)) return allow
        return confirm("Tap \"${target.label}\"", "tap:${target.label.lowercase()}")
    }

    private fun typeVerdict(action: AgentAction.Type, items: List<Item>): Verdict {
        val target = action.at?.element?.let { id -> items.firstOrNull { it.id == id } }
        if (target?.role == "password field")
            return Verdict(Verdict.Kind.BLOCK, "password field", "password:${target.id}")
        if (action.submit) return confirm("Type and press Enter (this can send or submit)", "type:submit")
        return allow
    }

    private fun confirm(reason: String, signature: String) =
        Verdict(Verdict.Kind.CONFIRM, reason, signature)

    /** Operator-style confirmation question shown/spoken to the user. */
    fun question(verdict: Verdict): String =
        "Safety check: ${verdict.reason}. Eta korle pathano / payment / delete hote pare. " +
            "Apni ki nishchit? Yes bolle korbo, na bolle thambo. (Yes / No)"

    fun isYes(words: String): Boolean {
        val low = words.trim().lowercase()
        return low in setOf("yes", "y", "ok", "okay", "ha", "hya", "confirm", "koro", "হ্যাঁ", "হা", "করো", "ঠিক আছে") ||
            low.startsWith("yes ") || low.startsWith("ha ") || low.startsWith("হ্যাঁ")
    }

    fun isNo(words: String): Boolean {
        val low = words.trim().lowercase()
        return low in setOf("no", "n", "na", "cancel", "stop", "না", "থামো", "বাতিল") ||
            low.startsWith("no ") || low.startsWith("na ")
    }
}
