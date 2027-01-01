package com.brokotha.core

// Screen-er ekta ongsho. Android-er jinish ekhane nai, shudhu data.
data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    // left + (right-left)/2: boro man-eo overflow hobe na.
    val centerX: Int get() = left + (right - left) / 2
    val centerY: Int get() = top + (bottom - top) / 2
    val isEmpty: Boolean get() = right <= left || bottom <= top
}

data class ScreenNode(
    val text: String? = null,
    val description: String? = null,
    val clickable: Boolean = false,
    val editable: Boolean = false,
    val password: Boolean = false,
    val bounds: Bounds? = null,
    val children: List<ScreenNode> = emptyList(),
) {
    // Dekhanor moto label: text age, na thakle description.
    val label: String get() = text?.trim()?.takeIf { it.isNotEmpty() }
        ?: description?.trim().orEmpty()

    val hasLabel: Boolean get() = label.isNotEmpty()
}

// Gachh (tree) theke soja list. Upor theke niche, baam theke daan.
fun ScreenNode.flatten(): List<ScreenNode> {
    val out = ArrayList<ScreenNode>()
    fun walk(node: ScreenNode) {
        out += node
        node.children.forEach(::walk)
    }
    walk(this)
    return out
}

// Click kora jay emon item, number shoho. AI bolbe "3 number button".
data class NumberedItem(val number: Int, val node: ScreenNode)

fun List<ScreenNode>.numberedClickables(): List<NumberedItem> {
    val seen = HashSet<String>()
    val out = ArrayList<NumberedItem>()
    for (node in this) {
        if (!node.clickable && !node.editable) continue
        if (node.bounds?.isEmpty == true) continue
        val key = node.dedupKey()
        if (!seen.add(key)) continue
        out += NumberedItem(out.size + 1, node)
    }
    return out
}

fun List<NumberedItem>.byNumber(number: Int): ScreenNode? =
    firstOrNull { it.number == number }?.node

private fun ScreenNode.dedupKey(): String {
    val b = bounds
    return if (b != null) "$label|${b.left},${b.top},${b.right},${b.bottom}"
    else "$label|$clickable|$editable"
}

// AI-ke pathanor moto choto summary. Password kokhono asol-ta jabe na.
object ScreenSummary {
    const val MAX_CHARS = 6000
    private const val MASK = "•••"

    fun build(root: ScreenNode, maxChars: Int = MAX_CHARS): String {
        val flat = root.flatten()
        val numbered = flat.numberedClickables()
        val numberOf = numbered.associate { it.node to it.number }

        val lines = ArrayList<String>()
        val seen = HashSet<String>()

        for (node in flat) {
            val line = lineFor(node, numberOf[node]) ?: continue
            if (!seen.add(line)) continue
            lines += line
        }

        if (lines.isEmpty()) return "(screen khali)"
        return cap(lines.joinToString("\n"), maxChars)
    }

    private fun lineFor(node: ScreenNode, number: Int?): String? {
        val label = when {
            node.password -> MASK
            node.hasLabel -> node.label
            node.editable -> "(lekhar jayga)"
            node.clickable -> "(button, naam nai)"
            else -> return null
        }
        val kind = when {
            node.editable && node.password -> "password field"
            node.editable -> "input"
            node.clickable -> "button"
            else -> "text"
        }
        // Number thakle age boshao, jate AI number diye bolte pare.
        return if (number != null) "[$number] $kind: $label" else "$kind: $label"
    }

    private fun cap(text: String, maxChars: Int): String {
        if (maxChars <= 0) return ""
        if (text.length <= maxChars) return text
        // Khub choto maxChars hole kata-r hisab negative hoye crash korto.
        if (maxChars < 40) return text.take(maxChars)
        val cut = text.lastIndexOf('\n', maxChars - 20).takeIf { it > 0 } ?: maxChars - 20
        return text.substring(0, cut) + "\n…(aro ache, kata holo)"
    }
}

// Screen bodleche kina bojhar jonno choto hash.
fun ScreenNode.fingerprint(): String {
    var hash = -3750763034362895579L // FNV-1a offset basis
    fun mix(value: String) {
        for (ch in value) {
            hash = hash xor ch.code.toLong()
            hash *= 1099511628211L // FNV prime
        }
        hash = hash xor 0xFFL
        hash *= 1099511628211L
    }
    for (node in flatten()) {
        if (!node.hasLabel && !node.clickable && !node.editable) continue
        // Password-er asol text hash-eo jabe na.
        mix(if (node.password) "•••" else node.label)
        mix("${node.clickable}${node.editable}${node.password}")
        node.bounds?.let { mix("${it.left},${it.top},${it.right},${it.bottom}") }
    }
    return java.lang.Long.toHexString(hash)
}

fun ScreenNode.sameAs(other: ScreenNode): Boolean = fingerprint() == other.fingerprint()

// ---- Button chena: naam + jayga miliye score, andho tap na ----
//
// Voice/routine jokhon bole "Search button-e tap koro", tokhon screen-e
// onek button thakte pare. Ekhane prottek clickable/editable item-ke
// 0..100 score deoa hoy: text mile beshi, description mile ektu kom,
// clickable parent-er bhitore child-er lekha thakleo chena jay, ar
// protyashito jaygar (nearX/nearY) kachhe hole bonus. Score kom hole ba
// duita button pray soman mile gele bestButtonMatch null dey — mane
// "nishchit na, tap koro na, user-ke jiggesh koro". Password field
// kokhonoi candidate na.

/** Ekta button koto-ta mileche: node, jey label diye mileche, ar score 0..100. */
data class ButtonMatch(val node: ScreenNode, val label: String, val score: Int)

object ButtonMatcher {
    /** Er niche score hole button-ta dhora hobe na. */
    const val MIN_SCORE = 55

    /** Prothom ar ditiyo button-er score-er parthokko er kom hole dondho (ambiguous). */
    const val AMBIGUITY_MARGIN = 8

    // Bangla (Roman + script) <-> English somarthok naam. Voice-e user
    // "pathao" bolleo screen-e button-er naam "Send" thakte pare.
    private val synonymGroups = listOf(
        setOf("send", "pathao", "pathan", "পাঠাও", "পাঠান"),
        setOf("search", "khojo", "khujo", "খুঁজুন", "খোঁজো", "সার্চ"),
        setOf("back", "pichone", "পেছনে", "ব্যাক"),
        setOf("home", "হোম"),
        setOf("delete", "muche dao", "মুছে দাও", "ডিলিট"),
        setOf("confirm", "nishchit", "নিশ্চিত"),
        setOf("cancel", "batil", "বাতিল"),
        setOf("save", "সেভ", "সংরক্ষণ"),
        setOf("next", "porer", "পরের", "পরবর্তী"),
        setOf("ok", "thik ache", "ঠিক আছে"),
        setOf("login", "log in", "লগইন"),
        setOf("settings", "সেটিংস"),
        setOf("call", "কল"),
        setOf("open", "kholo", "খোলো"),
        setOf("close", "bondho", "বন্ধ"),
    )

    /** Naam tulonar jonno sajano: choto haat, faka jayga ekta, shesher chinho baad. */
    fun normalize(value: String): String =
        value.lowercase().trim()
            .replace(Regex("\\s+"), " ")
            .trim('.', '!', '?', '।', ',', ':', ';', '"', '\'')

    private fun synonymsOf(normalizedQuery: String): Set<String> =
        synonymGroups.firstOrNull { normalizedQuery in it }
            ?.minus(normalizedQuery)
            ?: emptySet()

    // Ekta label query-r sathe koto mile: exact > shuru > bhitore > shobdo mil.
    private fun labelScore(
        query: String,
        label: String,
        exact: Int,
        prefix: Int,
        contains: Int,
    ): Int {
        val q = normalize(query)
        val l = normalize(label)
        if (q.isEmpty() || l.isEmpty()) return 0
        if (q == l) return exact
        // Somarthok naam exact mille direct exact-er ektu kom.
        if (l in synonymsOf(q)) return exact - 8
        if (l.startsWith(q)) return prefix
        if (q.length >= 3 && q in l) return contains
        // Query lomba hole ("youtube app kholo") label tar bhitore thakte pare,
        // kintu seta durbol proman — position bonus chara tap hobe na.
        if (l.length >= 3 && l in q) return contains + 7
        // Shobdo mil: query-r koyta shobdo label-e ache, sei onupate.
        val qTokens = q.split(' ').filter { it.length >= 2 }
        if (qTokens.isEmpty()) return 0
        val lTokens = l.split(' ').toSet()
        val hit = qTokens.count { it in lTokens }
        return if (hit == 0) 0 else 30 * hit / qTokens.size
    }

    // Clickable parent-er nijer label na thakle bhitore child-er lekha.
    // Password child-er lekha kokhono na.
    private fun childLabel(node: ScreenNode): String {
        for (child in node.children) {
            if (child.password) continue
            if (child.hasLabel) return child.label
            val deep = childLabel(child)
            if (deep.isNotEmpty()) return deep
        }
        return ""
    }

    /**
     * Ei node-ta [query] naam-er button hisabe koto mile (0..100).
     * Candidate na hole (clickable/editable na, bounds nai/khali, password)
     * ba naam ekdom na mille 0 — sudhu jayga diye kokhono match hobe na.
     */
    fun score(node: ScreenNode, query: String, nearX: Int? = null, nearY: Int? = null): Int {
        if (node.password) return 0
        if (!node.clickable && !node.editable) return 0
        val bounds = node.bounds ?: return 0
        if (bounds.isEmpty) return 0

        var best = 0
        node.text?.let { best = maxOf(best, labelScore(query, it, 60, 45, 35)) }
        node.description?.let { best = maxOf(best, labelScore(query, it, 50, 38, 28)) }
        val child = childLabel(node)
        if (child.isNotEmpty()) {
            best = maxOf(best, labelScore(query, child, 55, 40, 30))
        }
        if (best == 0) return 0

        var total = best + if (node.clickable) 5 else 2
        if (nearX != null && nearY != null) {
            val dx = (bounds.centerX - nearX).toLong()
            val dy = (bounds.centerY - nearY).toLong()
            val distSq = dx * dx + dy * dy
            total += when {
                distSq <= 80L * 80 -> 25
                distSq <= 200L * 200 -> 18
                distSq <= 400L * 400 -> 11
                distSq <= 700L * 700 -> 5
                else -> 0
            }
        }
        return total.coerceAtMost(100)
    }

    /** Node-er dekhano label: nijer label, na thakle child-er label. */
    fun displayLabel(node: ScreenNode): String =
        if (node.hasLabel) node.label else childLabel(node)
}

/**
 * [query] naam-er sombhabbo button-gulo, beshi score age.
 * Ek bounds+label-er duplicate (parent/child dujonei clickable) ekta-i thake.
 */
fun List<ScreenNode>.buttonCandidates(
    query: String,
    nearX: Int? = null,
    nearY: Int? = null,
): List<ButtonMatch> {
    val byKey = LinkedHashMap<String, ButtonMatch>()
    for (node in this) {
        val score = ButtonMatcher.score(node, query, nearX, nearY)
        if (score == 0) continue
        val label = ButtonMatcher.displayLabel(node)
        val b = node.bounds!!
        val key = "${label.lowercase()}|${b.left},${b.top},${b.right},${b.bottom}"
        val old = byKey[key]
        if (old == null || score > old.score) byKey[key] = ButtonMatch(node, label, score)
    }
    return byKey.values.sortedWith(
        compareByDescending<ButtonMatch> { it.score }
            .thenBy { it.node.bounds!!.let { b -> (b.right - b.left).toLong() * (b.bottom - b.top) } }
            .thenBy { it.node.bounds!!.top }
            .thenBy { it.node.bounds!!.left }
    )
}

/**
 * Nishchit ekta button mile tobei ferot; na hole null (tap koro na).
 * Null hobe jodi: kono candidate [minScore]-e na pouchay, ba prothom
 * duitar score-er parthokko [ButtonMatcher.AMBIGUITY_MARGIN] ba kom
 * (dondho — konta thik bojha jachhe na).
 */
fun List<ScreenNode>.bestButtonMatch(
    query: String,
    nearX: Int? = null,
    nearY: Int? = null,
    minScore: Int = ButtonMatcher.MIN_SCORE,
): ButtonMatch? {
    val candidates = buttonCandidates(query, nearX, nearY)
    val best = candidates.firstOrNull() ?: return null
    if (best.score < minScore) return null
    val second = candidates.getOrNull(1)
    if (second != null && second.score >= minScore &&
        best.score - second.score <= ButtonMatcher.AMBIGUITY_MARGIN
    ) return null
    return best
}

/**
 * [x],[y] bindute asole tappable kichu ache kina: bounds-er bhitore thaka
 * sobcheye choto clickable/editable node (password baad). Naam chara
 * coordinate tap-er age eta diye jachai hoy — faka jaygay andho tap na,
 * ar niche "Send" thakle safety gate sei naam-ta dekhte pay.
 */
fun List<ScreenNode>.tappableAt(x: Int, y: Int): ScreenNode? =
    filter { node ->
        !node.password && (node.clickable || node.editable) &&
            node.bounds?.let { b ->
                !b.isEmpty && x in b.left until b.right && y in b.top until b.bottom
            } == true
    }.minByOrNull { node ->
        val b = node.bounds!!
        (b.right - b.left).toLong() * (b.bottom - b.top)
    }
