package com.brokotha.core

// Screen-er ekta ongsho. Android-er jinish ekhane nai, shudhu data.
data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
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
        if (text.length <= maxChars) return text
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
