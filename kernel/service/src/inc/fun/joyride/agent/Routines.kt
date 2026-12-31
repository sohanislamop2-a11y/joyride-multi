package inc.`fun`.joyride.agent

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Phase 4 routines: a successful job is saved under a name and replayed
 * later with no AI/API. Replay matches each step against the live screen
 * (see [RoutineMatcher]); if the screen does not match, replay stops and
 * asks Boss instead of guessing. Pure logic except [RoutineStore].
 *
 * A [RoutineStep.Type] step never submits: there is no submit field, so a
 * replayed routine cannot send anything by typing.
 */
internal sealed class RoutineStep {
    class Local(val phrase: String) : RoutineStep()
    class Tap(val label: String, val app: String, val long: Boolean) : RoutineStep()
    class Type(val text: String, val label: String, val app: String, val clear: Boolean) : RoutineStep()
    class Scroll(val direction: String, val app: String) : RoutineStep()
    class Global(val name: String) : RoutineStep()
    class OpenApp(val name: String) : RoutineStep()
    class Wait(val seconds: Int) : RoutineStep()
    class Key(val key: String) : RoutineStep()
}

internal class Routine(val name: String, val steps: List<RoutineStep>, val createdAt: Long)

internal sealed class RoutineCommand {
    class StartTeach(val name: String?) : RoutineCommand()
    class SaveTeach(val name: String?) : RoutineCommand()
    object CancelTeach : RoutineCommand()
    class Run(val name: String) : RoutineCommand()
    object List : RoutineCommand()
    class Delete(val name: String) : RoutineCommand()
}

/**
 * Parses routine commands in Bangla script, Roman Bangla and English.
 * Stateless, so running a routine needs the explicit routine word:
 * "routine chalao sokal er kaj", "রুটিন চালাও সকালের কাজ",
 * "run routine morning". Anything without the routine word returns null,
 * so local/AI commands are never hijacked.
 */
internal object RoutineCommands {

    private enum class Kind { TEACH, SAVE, CANCEL, RUN, LIST, DELETE }

    private val routineWords = setOf("routine", "routines", "rutin", "রুটিন")

    private val verbKind: Map<String, Kind> = buildMap {
        listOf(
            "shikhao", "shekhao", "shikho", "shekho", "shikhaw", "shikha", "shekha", "shikhte", "shikhbo",
            "teach", "record", "শেখাও", "শেখো", "শিখো", "শিখাও", "শেখা", "শিখতে", "শিখবো", "রেকর্ড",
        ).forEach { put(it, Kind.TEACH) }
        listOf("save", "rakho", "সেভ", "রাখো", "সংরক্ষণ").forEach { put(it, Kind.SAVE) }
        listOf("cancel", "batil", "বাতিল", "ক্যানসেল", "ক্যান্সেল").forEach { put(it, Kind.CANCEL) }
        listOf(
            "chalao", "chalaw", "chala", "chalu", "run", "play", "start", "shuru",
            "চালাও", "চালা", "চালু", "রান", "শুরু",
        ).forEach { put(it, Kind.RUN) }
        listOf(
            "list", "lists", "talika", "dekhao", "show",
            "লিস্ট", "তালিকা", "দেখাও",
        ).forEach { put(it, Kind.LIST) }
        listOf(
            "delete", "remove", "muhe", "muche", "muchhe", "sorao",
            "ডিলিট", "মুছে", "মুছো", "মুছ", "সরাও",
        ).forEach { put(it, Kind.DELETE) }
    }

    // Words that are never part of a routine name in these commands.
    private val filler = setOf(
        "koro", "karo", "kor", "korun", "kore", "করো", "করুন", "কর", "করে",
        "dao", "দাও", "felo", "ফেলো", "dekhao", "দেখাও", "rakho", "রাখো",
        "the", "a", "an", "please", "plz", "ekhon", "এখন",
        "ta", "টা", "ti", "টি", "gulo", "গুলো", "gula", "গুলা", "sob", "সব", "all",
        "nam", "name", "নাম", "নামে", "holo", "হলো", "named", "called",
    )

    private const val EDGE = ".,!?।:;\"'“”‘’`()[]{}<>«»-"

    /** Lowercase, punctuation stripped, whitespace collapsed. Bangla kept. */
    fun normalizeName(name: String): String =
        name.lowercase()
            // Keep letters, digits and combining marks (Bangla vowel signs).
            .replace(Regex("""[^\p{L}\p{M}\p{N}\s\u200C\u200D]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    fun parse(raw: String): RoutineCommand? {
        val tokens = raw.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return null
        val low = tokens.map { it.trim { c -> c in EDGE }.lowercase() }
        val r = low.indexOfFirst { isRoutine(it) }
        if (r < 0) return null // no routine word: not ours, never hijack

        val kind = adjacentKind(low, r) ?: fallbackKind(low, r) ?: return null

        // Name = whatever is left once routine word, command words and
        // filler are removed (quotes/punctuation trimmed, case kept).
        val name = tokens.indices
            .filter { i ->
                i != r && !isRoutine(low[i]) && verbKind[low[i]] != kind && low[i] !in filler
            }
            .map { tokens[it].trim { c -> c in EDGE } }
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .trim()
            .ifBlank { null }

        return when (kind) {
            Kind.TEACH -> RoutineCommand.StartTeach(name)
            Kind.SAVE -> RoutineCommand.SaveTeach(name)
            Kind.CANCEL -> RoutineCommand.CancelTeach
            Kind.RUN -> name?.let { RoutineCommand.Run(it) }
            Kind.LIST -> RoutineCommand.List
            Kind.DELETE -> name?.let { RoutineCommand.Delete(it) }
        }
    }

    private fun isRoutine(token: String): Boolean =
        listOf(
            token, token.removeSuffix("-ta"), token.removeSuffix("-ti"),
            token.removeSuffix("টা"), token.removeSuffix("টি"), token.removeSuffix("এর"),
            token.removeSuffix("ta"), token.removeSuffix("ti"),
        ).any { it in routineWords }

    /** Verb next to the routine word: "teach routine X" / "routine chalao X". */
    private fun adjacentKind(low: List<String>, r: Int): Kind? {
        fun verbAt(i: Int): Kind? = low.getOrNull(i)?.let { verbKind[it] }
        verbAt(r - 1)?.let { return it }
        verbAt(r + 1)?.let { return it }
        // "routine ta chalao X", "routine gulo dekhao"
        if (low.getOrNull(r + 1)?.let { it in filler } == true) verbAt(r + 2)?.let { return it }
        // "delete the routine X", "muhe felo routine X"
        if (low.getOrNull(r - 1)?.let { it in filler } == true) verbAt(r - 2)?.let { return it }
        return null
    }

    /** Verb elsewhere: "routine sokal er kaj chalao". Fixed precedence. */
    private fun fallbackKind(low: List<String>, r: Int): Kind? {
        val found = low.indices.filter { it != r }.mapNotNull { verbKind[low[it]] }.toSet()
        return listOf(Kind.CANCEL, Kind.DELETE, Kind.SAVE, Kind.TEACH, Kind.LIST, Kind.RUN)
            .firstOrNull { it in found }
    }
}

/** JSON codec for one routine. Invalid or over-limit input decodes to null. */
internal object RoutineCodec {

    private const val VERSION = 1
    private const val MAX_NAME = 80
    private const val MAX_STEPS = 60
    private const val MAX_TEXT = 500

    fun encode(routine: Routine): String {
        val steps = JSONArray()
        for (step in routine.steps) {
            val o = JSONObject()
            when (step) {
                is RoutineStep.Local -> o.put("type", "local").put("phrase", step.phrase)
                is RoutineStep.Tap -> o.put("type", "tap").put("label", step.label)
                    .put("app", step.app).put("long", step.long)
                // No submit field on purpose: replayed typing never sends.
                is RoutineStep.Type -> o.put("type", "type").put("text", step.text)
                    .put("label", step.label).put("app", step.app).put("clear", step.clear)
                is RoutineStep.Scroll -> o.put("type", "scroll")
                    .put("direction", step.direction).put("app", step.app)
                is RoutineStep.Global -> o.put("type", "global").put("name", step.name)
                is RoutineStep.OpenApp -> o.put("type", "open_app").put("name", step.name)
                is RoutineStep.Wait -> o.put("type", "wait").put("seconds", step.seconds)
                is RoutineStep.Key -> o.put("type", "key").put("key", step.key)
            }
            steps.put(o)
        }
        return JSONObject()
            .put("version", VERSION)
            .put("name", routine.name)
            .put("createdAt", routine.createdAt)
            .put("steps", steps)
            .toString()
    }

    fun decode(json: String): Routine? = try {
        val o = JSONObject(json)
        if (o.getInt("version") != VERSION) null else {
            val name = o.getString("name").trim()
            val array = o.getJSONArray("steps")
            when {
                name.isBlank() || name.length > MAX_NAME -> null
                array.length() == 0 || array.length() > MAX_STEPS -> null
                else -> {
                    val steps = (0 until array.length()).map { decodeStep(array.getJSONObject(it)) }
                    if (steps.any { it == null }) null
                    else Routine(name, steps.filterNotNull(), o.optLong("createdAt", 0L))
                }
            }
        }
    } catch (e: Exception) {
        null
    }

    private fun decodeStep(o: JSONObject): RoutineStep? = try {
        when (o.getString("type")) {
            "local" -> RoutineStep.Local(text(o, "phrase", required = true))
            "tap" -> RoutineStep.Tap(
                text(o, "label", required = true), text(o, "app"), o.getBoolean("long"),
            )
            "type" -> RoutineStep.Type(
                text(o, "text", required = true), text(o, "label"), text(o, "app"),
                o.getBoolean("clear"),
            )
            "scroll" -> RoutineStep.Scroll(text(o, "direction", required = true), text(o, "app"))
            "global" -> RoutineStep.Global(text(o, "name", required = true))
            "open_app" -> RoutineStep.OpenApp(text(o, "name", required = true))
            "wait" -> o.getInt("seconds")
                .takeIf { it in 0..86_400 }?.let { RoutineStep.Wait(it) }
            "key" -> RoutineStep.Key(text(o, "key", required = true))
            else -> null
        }
    } catch (e: Exception) {
        null
    }

    /** String field within limits; throws (caught above) when invalid. */
    private fun text(o: JSONObject, key: String, required: Boolean = false): String {
        val value = if (o.has(key)) o.getString(key) else ""
        require(value.length <= MAX_TEXT && (!required || value.isNotBlank())) { key }
        return value
    }
}

/** Routines in private SharedPreferences, keyed by normalized name. */
internal class RoutineStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("routines", Context.MODE_PRIVATE)

    fun all(): List<Routine> = prefs.all.values
        .filterIsInstance<String>()
        .mapNotNull { RoutineCodec.decode(it) }
        .sortedBy { RoutineCommands.normalizeName(it.name) }

    fun get(name: String): Routine? {
        val key = RoutineCommands.normalizeName(name)
        if (key.isBlank()) return null
        return prefs.getString(key, null)?.let { RoutineCodec.decode(it) }
    }

    fun save(routine: Routine): Boolean {
        val key = RoutineCommands.normalizeName(routine.name)
        if (key.isBlank() || routine.name.trim().length > 80) return false
        if (routine.steps.isEmpty() || routine.steps.size > 60) return false
        return prefs.edit().putString(key, RoutineCodec.encode(routine)).commit()
    }

    fun delete(name: String): Boolean {
        val key = RoutineCommands.normalizeName(name)
        if (key.isBlank() || !prefs.contains(key)) return false
        return prefs.edit().remove(key).commit()
    }
}

/**
 * Finds the screen item a saved step refers to. Exact normalized label
 * first, then containment either way (shorter side at least 2 chars).
 * Password fields never match. Null means: stop replay, ask Boss.
 */
internal object RoutineMatcher {

    fun findItem(listing: String, label: String): SafetyGate.Item? {
        val wanted = RoutineCommands.normalizeName(label)
        if (wanted.isBlank()) return null
        val items = SafetyGate.items(listing)
            .filter { "password" !in it.role.lowercase() && it.label.isNotBlank() }
        items.firstOrNull { RoutineCommands.normalizeName(it.label) == wanted }
            ?.let { return it }
        return items.firstOrNull {
            val have = RoutineCommands.normalizeName(it.label)
            minOf(have.length, wanted.length) >= 2 && (wanted in have || have in wanted)
        }
    }
}
