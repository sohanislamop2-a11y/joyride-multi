package com.brokotha.core

// Voxa Operator vag (3)+(4): per-app instruction + saved task shohoj.
// Pure Kotlin, Android dependency nai. Onno file-e haat na diye notun
// file-ei rakha — CommandEngine-e jora lagano caller-er kaj (ekhane sudhu
// logic + test; wiring na hole feature app-e cholbe na, seta alada kaj).
//
// (3) Per-app instruction: user ekbar bole rakhe "YouTube-e Bangla age
//     type korbe, mone rakho" — pore oi app-e search/type korar age
//     niyom-ta nije theke lage (Roman chena shobdo Bangla script-e bodle
//     jay), ar AI-ke kaj dile niyom-ta task-er age boshe jay.
// (4) Saved task shohoj: RoutineStore-er upor shohoj naam, osposhto
//     naam-e ekta-i mille khuje paoa, "sokal kaj chalao" type kotha,
//     talika/duplicate/rename — sob Bangla message shoho.
// Safety: password/OTP type-er dhap saved task-e rakha-i jabe na
// (SafetyGate BLOCK), bipodjonok dhap thakle chalanor somoy "ha" lagbe
// (RoutineReplay-er gate-i seta dekhe).

// ================= (3) Per-app instruction =================

enum class PerAppInstructionKind {
    /** Oi app-e age Bangla script-e type/search hobe. */
    BANGLA_FIRST,

    /** User-er nijer kothay lekha niyom (AI task-e boshe, local bodol nai). */
    CUSTOM,
}

data class PerAppInstruction(
    val packageName: String,
    val appName: String,
    val instruction: String,
    val kind: PerAppInstructionKind,
)

/** Per-app niyom laganor fol: bodlano action + user-ke bolar moto note. */
data class AppliedPerAppAction(
    val action: CoreAction,
    val changed: Boolean,
    val noteBangla: String? = null,
)

/**
 * App onujayi niyom mone rakha. Ek app-e ekta BANGLA_FIRST niyom-i thake
 * (notun bolle purono bodle jay); CUSTOM niyom ekadhik thakte pare,
 * hubohu eki niyom duibar joma hoy na.
 * Serialize format (line format, version 1):
 *   VOXA-PERAPP-V1
 *   P<TAB><package><TAB><appName><TAB><kind><TAB><instruction>
 * String field escape kora (\\, \t, \n, \r) — RoutineStore-er motoi.
 */
class PerAppInstructionStore {

    private val items = mutableListOf<PerAppInstruction>()

    fun set(instruction: PerAppInstruction) {
        require(instruction.packageName.isNotBlank()) { "packageName khali hobe na" }
        require(instruction.instruction.isNotBlank()) { "instruction khali hobe na" }
        if (instruction.kind == PerAppInstructionKind.BANGLA_FIRST) {
            items.removeAll {
                it.packageName == instruction.packageName &&
                    it.kind == PerAppInstructionKind.BANGLA_FIRST
            }
        } else if (items.any {
                it.packageName == instruction.packageName &&
                    it.instruction == instruction.instruction
            }
        ) {
            return
        }
        items += instruction
    }

    fun forPackage(packageName: String): List<PerAppInstruction> =
        items.filter { it.packageName == packageName }

    fun all(): List<PerAppInstruction> = items.toList()

    /** Oi app-er sob niyom (ba sudhu ek dhoroner) muchle true. */
    fun remove(packageName: String, kind: PerAppInstructionKind? = null): Boolean =
        items.removeAll {
            it.packageName == packageName && (kind == null || it.kind == kind)
        }

    fun serialize(): String {
        val out = StringBuilder(HEADER).append('\n')
        for (item in items) {
            out.append('P').append('\t')
                .append(escape(item.packageName)).append('\t')
                .append(escape(item.appName)).append('\t')
                .append(item.kind.name).append('\t')
                .append(escape(item.instruction)).append('\n')
        }
        return out.toString()
    }

    companion object {
        private const val HEADER = "VOXA-PERAPP-V1"

        /** serialize() theke ferot. Khali lekha = khali store; bhul format-e error. */
        fun deserialize(text: String): PerAppInstructionStore {
            val store = PerAppInstructionStore()
            val lines = text.split('\n').map { it.removeSuffix("\r") }
            var i = 0
            while (i < lines.size && lines[i].isBlank()) i++
            if (i >= lines.size) return store
            require(lines[i] == HEADER) { "Line ${i + 1}: header '$HEADER' nai" }
            i++
            while (i < lines.size) {
                if (lines[i].isBlank()) {
                    i++
                    continue
                }
                val f = lines[i].split('\t')
                require(f.size == 5 && f[0] == "P") {
                    "Line ${i + 1}: per-app niyom-er line (P) asha korechilam"
                }
                val kind = PerAppInstructionKind.entries.firstOrNull { it.name == f[3] }
                    ?: throw IllegalArgumentException(
                        "Line ${i + 1}: ochena niyom-er dhoron '${f[3]}'"
                    )
                store.set(
                    PerAppInstruction(
                        packageName = unescape(f[1], i + 1),
                        appName = unescape(f[2], i + 1),
                        instruction = unescape(f[4], i + 1),
                        kind = kind,
                    )
                )
                i++
            }
            return store
        }

        private fun escape(value: String): String {
            val out = StringBuilder(value.length)
            for (ch in value) {
                when (ch) {
                    '\\' -> out.append("\\\\")
                    '\t' -> out.append("\\t")
                    '\n' -> out.append("\\n")
                    '\r' -> out.append("\\r")
                    else -> out.append(ch)
                }
            }
            return out.toString()
        }

        private fun unescape(value: String, lineNo: Int): String {
            val out = StringBuilder(value.length)
            var i = 0
            while (i < value.length) {
                val ch = value[i]
                if (ch != '\\') {
                    out.append(ch)
                    i++
                    continue
                }
                require(i + 1 < value.length) { "Line $lineNo: sheshe ekla backslash" }
                when (value[i + 1]) {
                    '\\' -> out.append('\\')
                    't' -> out.append('\t')
                    'n' -> out.append('\n')
                    'r' -> out.append('\r')
                    else -> throw IllegalArgumentException(
                        "Line $lineNo: ochena escape '\\${value[i + 1]}'"
                    )
                }
                i += 2
            }
            return out.toString()
        }
    }
}

/**
 * "YouTube-e Bangla age type korbe, mone rakho" /
 * "ইউটিউবে সবসময় বাংলা আগে টাইপ করবে" type kotha theke niyom ber kora.
 * Sadharon command ("youtube e gaan chalao") niyom hobe na — "mone rakho /
 * sobsomoy / niyom / age type" type chinno lagbei, na hole prottek
 * command-i niyom hoye jeto.
 */
object PerAppInstructionParser {

    private data class AppAlias(
        val aliases: List<String>,
        val packageName: String,
        val appName: String,
    )

    // BanglaCommandParser-er app talika private, tai ekhane choto talika
    // (package na mille runner bikolpo package try kore — ServiceAdapter).
    private val apps = listOf(
        AppAlias(listOf("ইউটিউব", "youtube", "you tube", "yt"), "com.google.android.youtube", "YouTube"),
        AppAlias(listOf("ফেসবুক", "facebook", "fb"), "com.facebook.katana", "Facebook"),
        AppAlias(listOf("হোয়াটসঅ্যাপ", "whatsapp", "whats app"), "com.whatsapp", "WhatsApp"),
        AppAlias(listOf("ক্রোম", "chrome"), "com.android.chrome", "Chrome"),
        AppAlias(listOf("জিমেইল", "gmail", "ইমেইল", "email"), "com.google.android.gm", "Gmail"),
        AppAlias(listOf("ম্যাপ", "maps", "google maps"), "com.google.android.apps.maps", "Maps"),
        AppAlias(listOf("মেসেঞ্জার", "messenger"), "com.facebook.orca", "Messenger"),
        AppAlias(listOf("ইনস্টাগ্রাম", "instagram", "insta"), "com.instagram.android", "Instagram"),
        AppAlias(listOf("টিকটক", "tiktok"), "com.zhiliaoapp.musically", "TikTok"),
        AppAlias(listOf("টেলিগ্রাম", "telegram"), "org.telegram.messenger", "Telegram"),
        AppAlias(listOf("দারাজ", "daraz"), "com.daraz.android", "Daraz"),
        AppAlias(listOf("স্পটিফাই", "spotify"), "com.spotify.music", "Spotify"),
        AppAlias(listOf("বিকাশ", "bkash", "bikash"), "com.bKash.customerapp", "bKash"),
        AppAlias(listOf("নগদ", "nagad"), "com.konasl.nagad", "Nagad"),
    )

    private val ruleMarkers = listOf(
        "mone rakho", "মনে রাখো", "mone rekho", "মনে রেখো",
        "sobsomoy", "সবসময়", "sob somoy", "সব সময়",
        "niyom", "নিয়ম", "age type", "আগে টাইপ", "bangla age", "বাংলা আগে",
        "prothome bangla", "প্রথমে বাংলা", "always",
    )

    fun parse(raw: String): PerAppInstruction? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val normalized = trimmed.lowercase().replace(Regex("\\s+"), " ")
        if (ruleMarkers.none { it in normalized }) return null

        // Sobcheye lomba alias-ta age: "you tube" jeno "yt" diye na kate.
        val app = apps
            .flatMap { candidate -> candidate.aliases.map { it to candidate } }
            .filter { (alias, _) -> alias in normalized }
            .maxByOrNull { (alias, _) -> alias.length }
            ?.second
            ?: return null

        val banglaWord = "bangla" in normalized || "বাংলা" in normalized
        val firstWord = listOf("age", "আগে", "first", "prothome", "প্রথমে")
            .any { it in normalized }
        val typeWord = listOf("type", "টাইপ", "search", "সার্চ", "likho", "লেখো", "likhbe", "লিখবে")
            .any { it in normalized }
        val kind = if (banglaWord && firstWord && typeWord) {
            PerAppInstructionKind.BANGLA_FIRST
        } else {
            PerAppInstructionKind.CUSTOM
        }
        return PerAppInstruction(
            packageName = app.packageName,
            appName = app.appName,
            instruction = trimmed,
            kind = kind,
        )
    }
}

/** Per-app niyom asol kaje lagano: local bodol + AI task-e bosano. */
object PerAppApplier {

    // Roman-e bola chena shobdo -> Bangla script. Puro transliteration
    // na (seta vul hobe); sudhu nischit chena shobdo bodlay, baki lekha
    // jemon ache temon thake.
    private val romanToBangla = mapOf(
        "bangla" to "বাংলা", "gaan" to "গান", "gan" to "গান",
        "golpo" to "গল্প", "kobita" to "কবিতা", "khobor" to "খবর",
        "natok" to "নাটক", "cinema" to "সিনেমা", "movie" to "মুভি",
        "video" to "ভিডিও", "cartoon" to "কার্টুন", "hasir" to "হাসির",
        "moja" to "মজা", "ranna" to "রান্না", "waz" to "ওয়াজ",
        "quran" to "কুরআন", "namaz" to "নামাজ", "dua" to "দোয়া",
        "islamic" to "ইসলামিক", "cricket" to "ক্রিকেট",
        "football" to "ফুটবল", "messi" to "মেসি", "live" to "লাইভ",
        "news" to "নিউজ", "khela" to "খেলা", "bazar" to "বাজার",
        "dam" to "দাম", "recipe" to "রেসিপি", "tutorial" to "টিউটোরিয়াল",
    )

    /** Chena Roman shobdo Bangla script-e; baki shobdo/chinho thik thake. */
    fun banglaFirstText(text: String): String =
        text.split(' ').joinToString(" ") { token ->
            val core = token.trim(',', '.', '!', '?', '।')
            val bangla = romanToBangla[core.lowercase()]
            if (bangla == null || core.isEmpty()) token
            else token.replace(core, bangla)
        }

    /**
     * Action-e niyom lagao. Sudhu YouTubeSearch / TypeText bodlay, tao
     * sudhu oi app-e BANGLA_FIRST niyom thakle. Gopon jaygay (password/
     * OTP field) lekha kokhonoi bodlabe na — SafetyGate BLOCK hole
     * action jemon ache temoni ferot.
     */
    fun apply(
        store: PerAppInstructionStore,
        packageName: String,
        action: CoreAction,
    ): AppliedPerAppAction {
        val banglaFirst = store.forPackage(packageName)
            .any { it.kind == PerAppInstructionKind.BANGLA_FIRST }
        if (!banglaFirst) return AppliedPerAppAction(action, changed = false)
        return when (action) {
            is CoreAction.YouTubeSearch -> {
                val query = banglaFirstText(action.query)
                if (query == action.query) {
                    AppliedPerAppAction(action, changed = false)
                } else {
                    AppliedPerAppAction(
                        CoreAction.YouTubeSearch(query), changed = true,
                        noteBangla = "আপনার নিয়ম অনুযায়ী বাংলায় আগে খুঁজছি: “$query”",
                    )
                }
            }
            is CoreAction.TypeText -> {
                if (SafetyGate.check(action) == SafetyDecision.BLOCK) {
                    AppliedPerAppAction(action, changed = false)
                } else {
                    val text = banglaFirstText(action.text)
                    if (text == action.text) {
                        AppliedPerAppAction(action, changed = false)
                    } else {
                        AppliedPerAppAction(
                            action.copy(text = text), changed = true,
                            noteBangla = "আপনার নিয়ম অনুযায়ী বাংলায় আগে লিখছি।",
                        )
                    }
                }
            }
            else -> AppliedPerAppAction(action, changed = false)
        }
    }

    /** App khulle user-ke niyom mone koriye deoar kotha; niyom na thakle null. */
    fun reminderBangla(store: PerAppInstructionStore, action: CoreAction): String? {
        if (action !is CoreAction.OpenApp) return null
        val rules = store.forPackage(action.packageName)
        if (rules.isEmpty()) return null
        val appName = action.appName?.takeIf { it.isNotBlank() }
            ?: rules.first().appName
        return "$appName-এর জন্য আপনার নিয়ম মনে আছে: " +
            rules.joinToString("; ") { it.instruction }
    }

    /**
     * AI-ke kaj deoar age oi app-er niyom task-er mathay bosiye dao,
     * jate AI prottek dhap-e niyom-ta mane. Niyom na thakle task oporibortito.
     */
    fun taskForAi(store: PerAppInstructionStore, packageName: String, task: String): String {
        val rules = store.forPackage(packageName)
        if (rules.isEmpty()) return task
        val appName = rules.first().appName
        return "[$appName অ্যাপের জন্য ব্যবহারকারীর স্থায়ী নিয়ম: " +
            rules.joinToString("; ") { it.instruction } +
            " — এই নিয়ম মেনে কাজ করো।]\n" + task
    }
}

// ================= (4) Saved task shohoj =================

/** Shohoj saved-task kotha theke bojha command. */
sealed interface SavedTaskCommand {
    data class Save(val name: String) : SavedTaskCommand
    data class Run(val name: String) : SavedTaskCommand
    data object List : SavedTaskCommand
    data class Delete(val name: String) : SavedTaskCommand

    /** Saved-task-er kotha na — caller onno poth-e jabe (local/AI). */
    data object NotSavedTask : SavedTaskCommand
}

/**
 * Routine-er kothar shohoj rup: "sokal kaj chalao", "eta sokal naam-e
 * save koro", "save kora kaj gulo dekhao", "sokal saved kaj muche felo".
 * Sadharon command jeno dhora na pore, tai "kaj/routine/save kora"
 * chinno lagbei — "youtube chalao" saved task na.
 * BanglaCommandParser-er routine kotha-o ekhane mile jay.
 */
object SavedTaskPhraseParser {

    fun parse(raw: String): SavedTaskCommand {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return SavedTaskCommand.NotSavedTask
        val normalized = trimmed.lowercase()
            .replace(Regex("\\s+"), " ")
            .trimEnd('।', '.', '!', '?')
            .trim()

        // Age asol parser: "রুটিন চালাও X" / "routine list" ityadi.
        when (val parsed = BanglaCommandParser.parse(trimmed)) {
            is ParsedCommand.RoutineSave -> return SavedTaskCommand.Save(parsed.name)
            is ParsedCommand.RoutineRun -> return SavedTaskCommand.Run(parsed.name)
            ParsedCommand.RoutineList -> return SavedTaskCommand.List
            is ParsedCommand.RoutineDelete -> return SavedTaskCommand.Delete(parsed.name)
            else -> Unit
        }

        // Talika: "save kora kaj gulo dekhao" / "saved task list".
        if (listOf(
                "save kora kaj", "saved kaj", "saved task",
                "সেভ করা কাজ", "সেভ করা টাস্ক",
            ).any { it in normalized } &&
            listOf("dekhao", "দেখাও", "list", "talika", "তালিকা", "ki ki", "কী কী", "gulo", "গুলো")
                .any { it in normalized }
        ) {
            return SavedTaskCommand.List
        }

        // Mocha: "X saved kaj muche felo" / "saved kaj X muche felo".
        // "saved/save kora/routine" chinno chara mocha na — app-er bhitore
        // kichu mochar kotha jeno ekhane na ashe.
        val deleteSuffixes = listOf(
            "muche felo", "muche dao", "মুছে ফেলো", "মুছে দাও", "delete koro", "ডিলিট করো",
        )
        for (suffix in deleteSuffixes) {
            if (normalized.endsWith(suffix)) {
                val before = normalized.removeSuffix(suffix).trim()
                val name = stripSavedWords(before)
                if (name != null && name.isNotEmpty()) {
                    return SavedTaskCommand.Delete(SavedTasks.normalizeName(name))
                }
            }
        }

        // Save: "eta X naam-e save koro" / "X naam e save koro" /
        // "কাজটা X নামে সেভ করো".
        val saveName = Regex(
            """^(?:eta|এটা|kajta|কাজটা|ei kajta|এই কাজটা)?\s*(.+?)\s+(?:naam-?e|naam e|name|নামে)\s+(?:save|সেভ)\s+(?:koro|করো)$"""
        ).find(normalized)?.groupValues?.get(1)?.trim()
        if (!saveName.isNullOrEmpty()) {
            return SavedTaskCommand.Save(SavedTasks.normalizeName(saveName))
        }

        // Chalano: "X kaj chalao" / "X কাজটা চালাও" / "saved kaj X chalao".
        val runSuffixes = listOf("kaj chalao", "kajta chalao", "কাজ চালাও", "কাজটা চালাও")
        for (suffix in runSuffixes) {
            if (normalized.endsWith(suffix)) {
                val name = normalized.removeSuffix(suffix).trim()
                    .removePrefix("saved kaj ").removePrefix("save kora kaj ")
                    .removePrefix("সেভ করা কাজ ").trim()
                if (name.isNotEmpty() && name.split(' ').size <= 4) {
                    return SavedTaskCommand.Run(SavedTasks.normalizeName(name))
                }
            }
        }
        if (normalized.startsWith("saved kaj ") && normalized.endsWith(" chalao")) {
            val name = normalized.removePrefix("saved kaj ")
                .removeSuffix(" chalao").trim()
            if (name.isNotEmpty()) {
                return SavedTaskCommand.Run(SavedTasks.normalizeName(name))
            }
        }

        return SavedTaskCommand.NotSavedTask
    }

    /** "sokal saved kaj" -> "sokal"; chinno na thakle null. */
    private fun stripSavedWords(text: String): String? {
        val markers = listOf(
            "saved kaj", "save kora kaj", "saved task",
            "সেভ করা কাজ", "সেভ করা টাস্ক",
        )
        for (marker in markers) {
            if (marker in text) {
                return text.replace(marker, " ").replace(Regex("\\s+"), " ").trim()
            }
        }
        return null
    }
}

/** Saved task-er khobor, shortcut talikay dekhanor moto kore. */
data class SavedTaskInfo(
    val name: String,
    val stepCount: Int,
    val stats: RoutineStats,
    val shortcutLabelBangla: String,
)

/** Save/delete/duplicate-er fol, Bangla message shoho. */
data class SavedTaskResult(
    val ok: Boolean,
    val name: String,
    val messageBangla: String,
)

/**
 * RoutineStore-er upor shohoj saved task. Naam sobsomoy ek-i rup-e
 * (choto case, space ekta) rakha hoy — BanglaCommandParser-er routine
 * naam-er sathe mile, tai "Sokal" save kore "sokal" bolleo cholbe.
 */
class SavedTaskManager(private val store: RoutineStore) {

    fun saveEasy(name: String, actions: List<CoreAction>): SavedTaskResult =
        saveStepsEasy(name, actions.map { RoutineStep(it) })

    fun saveStepsEasy(name: String, steps: List<RoutineStep>): SavedTaskResult {
        val key = SavedTasks.normalizeName(name)
        if (key.isEmpty()) {
            return SavedTaskResult(false, key, "কাজটার একটা নাম বলুন, তারপর সেভ করবো।")
        }
        if (key.length > MAX_NAME_LENGTH) {
            return SavedTaskResult(
                false, key,
                "নামটা অনেক লম্বা — ছোট একটা নাম বলুন (সর্বোচ্চ $MAX_NAME_LENGTH অক্ষর)।",
            )
        }
        if (steps.isEmpty()) {
            return SavedTaskResult(
                false, key,
                "“$key” কাজে কোনো ধাপ নেই, তাই সেভ করলাম না। আগে কাজটা করে দেখান।",
            )
        }
        if (steps.size > Routine.MAX_STEPS) {
            return SavedTaskResult(
                false, key,
                "একটা কাজে সর্বোচ্চ ${Routine.MAX_STEPS}টি ধাপ রাখা যাবে, " +
                    "এখানে আছে ${steps.size}টি।",
            )
        }
        // Gopon jinis type-er dhap save-i hobe na (lekha message-eo na).
        val blockedAt = steps.indexOfFirst {
            SafetyGate.check(it.action, userConfirmed = true) == SafetyDecision.BLOCK
        }
        if (blockedAt >= 0) {
            return SavedTaskResult(
                false, key,
                "${blockedAt + 1} নম্বর ধাপটা নিরাপত্তার জন্য সেভ করা যাবে না " +
                    "(পাসওয়ার্ড/OTP জাতীয় জিনিস আমি রাখি না)।",
            )
        }
        val needsHa = steps.any {
            SafetyGate.check(it.action) == SafetyDecision.NEED_CONFIRMATION
        }
        val replaced = store.get(key) != null
        store.save(Routine(key, steps))
        return SavedTaskResult(
            true, key,
            "“$key” কাজ সেভ হয়ে গেছে — মোট ${steps.size}টি ধাপ।" +
                (if (replaced) " আগের একই নামের কাজটা বদলে গেছে।" else "") +
                (if (needsHa) " চালানোর সময় বিপজ্জনক ধাপে আপনার “হ্যাঁ” লাগবে।" else "") +
                " চালাতে বলুন “$key কাজ চালাও”।",
        )
    }

    /**
     * Naam khuje paoa: age hুবহু, na hole ekta-i shuru-mila, na hole
     * ekta-i majhe-mila. Ekadhik mille null (andaje chalano hobe na) —
     * candidates() diye user-ke jiggesh korte hobe.
     */
    fun find(name: String): Routine? {
        val key = SavedTasks.normalizeName(name)
        if (key.isEmpty()) return null
        store.get(key)?.let { return it }
        val names = store.names()
        val prefix = names.filter { it.startsWith(key) }
        if (prefix.size == 1) return store.get(prefix[0])
        if (prefix.size > 1) return null
        val contains = names.filter { key in it }
        return if (contains.size == 1) store.get(contains[0]) else null
    }

    /** Osposhto naam-e jara milte pare, tader naam (jiggesh korar jonno). */
    fun candidates(name: String): List<String> {
        val key = SavedTasks.normalizeName(name)
        if (key.isEmpty()) return emptyList()
        if (store.get(key) != null) return listOf(key)
        val prefix = store.names().filter { it.startsWith(key) }
        if (prefix.isNotEmpty()) return prefix
        return store.names().filter { key in it }
    }

    /** Shortcut talika: beshi sofol age, tarpor shesh chalano, tarpor naam. */
    fun infoList(): List<SavedTaskInfo> =
        store.names()
            .map { name -> name to store.stats(name) }
            .sortedWith(
                compareByDescending<Pair<String, RoutineStats>> { it.second.successCount }
                    .thenByDescending { it.second.lastRunAtMs }
                    .thenBy { it.first }
            )
            .mapIndexed { index, (name, stats) ->
                val stepCount = store.get(name)?.steps?.size ?: 0
                SavedTaskInfo(
                    name = name,
                    stepCount = stepCount,
                    stats = stats,
                    shortcutLabelBangla =
                        "${SavedTasks.banglaDigits((index + 1).toString())}. $name " +
                            "(${SavedTasks.banglaDigits(stepCount.toString())} ধাপ)",
                )
            }

    fun listBangla(): String {
        val infos = infoList()
        if (infos.isEmpty()) {
            return "এখনো কোনো কাজ সেভ করা হয়নি। কাজটা করে বলুন " +
                "“এটা সকাল নামে সেভ করো”, তারপর “সকাল কাজ চালাও” বললেই হবে।"
        }
        return "সেভ করা কাজ ${SavedTasks.banglaDigits(infos.size.toString())}টি:\n" +
            infos.joinToString("\n") { it.shortcutLabelBangla } +
            "\nচালাতে বলুন কাজের নাম আর “কাজ চালাও”।"
    }

    fun deleteEasy(name: String): SavedTaskResult {
        val routine = find(name)
            ?: return notFoundResult(name, "মোছার")
        store.delete(routine.name)
        return SavedTaskResult(true, routine.name, "“${routine.name}” কাজ মুছে ফেললাম।")
    }

    fun duplicateEasy(fromName: String, toName: String): SavedTaskResult {
        val from = find(fromName) ?: return notFoundResult(fromName, "কপি করার")
        val key = SavedTasks.normalizeName(toName)
        if (key.isEmpty() || key == from.name) {
            return SavedTaskResult(false, key, "নতুন কাজটার আলাদা একটা নাম বলুন।")
        }
        if (store.get(key) != null) {
            return SavedTaskResult(
                false, key,
                "“$key” নামে আগেই একটা কাজ আছে — অন্য নাম বলুন, " +
                    "নাহলে আগেরটা বদলে যাবে।",
            )
        }
        store.save(Routine(key, from.steps))
        return SavedTaskResult(
            true, key,
            "“${from.name}” কাজটা “$key” নামে কপি হয়ে গেছে — " +
                "মোট ${from.steps.size}টি ধাপ।",
        )
    }

    fun renameEasy(fromName: String, toName: String): SavedTaskResult {
        val copied = duplicateEasy(fromName, toName)
        if (!copied.ok) return copied
        val from = find(fromName) ?: return copied
        store.delete(from.name)
        return SavedTaskResult(
            true, copied.name,
            "“${from.name}” কাজের নাম বদলে “${copied.name}” হয়ে গেছে।",
        )
    }

    /**
     * Bola kotha theke saved task chalao: "sokal kaj chalao" ba sudhu
     * naam "sokal". Fol hisabeo joma hoy (suggestion-er jonno).
     * Na mille / ekadhik mille andaje kichu chole na.
     */
    fun runEasy(
        spokenOrName: String,
        runner: (CoreAction) -> Boolean,
        screenText: () -> String,
        confirmer: ((CoreAction) -> Boolean)? = null,
        screenNodes: (() -> List<ScreenNode>)? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): ReplayResult {
        val name = when (val command = SavedTaskPhraseParser.parse(spokenOrName)) {
            is SavedTaskCommand.Run -> command.name
            SavedTaskCommand.List, is SavedTaskCommand.Save,
            is SavedTaskCommand.Delete ->
                return ReplayResult(
                    ReplayOutcome.RUN_FAILED, 0,
                    "এটা কাজ চালানোর কথা না। চালাতে বলুন কাজের নাম আর “কাজ চালাও”।",
                )
            SavedTaskCommand.NotSavedTask -> SavedTasks.normalizeName(spokenOrName)
        }
        val routine = find(name) ?: run {
            val near = candidates(name)
            return ReplayResult(
                ReplayOutcome.RUN_FAILED, 0,
                when {
                    near.size > 1 ->
                        "“$name” দিয়ে একাধিক কাজ মিলছে: ${near.joinToString(", ")}। " +
                            "কোনটা চালাবো, পুরো নামটা বলুন।"
                    store.names().isEmpty() ->
                        "এখনো কোনো কাজ সেভ করা হয়নি, তাই “$name” চালাতে পারলাম না।"
                    else ->
                        "“$name” নামে কোনো সেভ করা কাজ পেলাম না। " +
                            "আছে: ${store.names().joinToString(", ")}।"
                },
            )
        }
        return RoutineReplay.replayAndRecord(
            store, routine, runner, screenText, confirmer, screenNodes, nowMs,
        )
    }

    /** Beshi use howa kaj-er prostab (RoutineStore.suggestions theke). */
    fun suggestionBangla(): String? = store.suggestions().firstOrNull()?.messageBangla

    private fun notFoundResult(name: String, verbBangla: String): SavedTaskResult {
        val key = SavedTasks.normalizeName(name)
        val near = candidates(name)
        return SavedTaskResult(
            false, key,
            if (near.size > 1) {
                "“$key” দিয়ে একাধিক কাজ মিলছে: ${near.joinToString(", ")}। " +
                    "$verbBangla জন্য পুরো নামটা বলুন।"
            } else {
                "“$key” নামে কোনো সেভ করা কাজ পেলাম না, $verbBangla কিছু নেই।"
            },
        )
    }

    companion object {
        const val MAX_NAME_LENGTH = 40
    }
}

/** Saved task-er choto sahajjo: naam-er ek-i rup, Bangla digit. */
object SavedTasks {

    /**
     * Naam-er ek-i key: choto case, Bangla digit English, space ekta,
     * shesher chinho bad. BanglaCommandParser-er routine naam-er rup-er
     * sathe miliye rakha, jate duipoth-ei ek-i routine mile.
     */
    fun normalizeName(name: String): String =
        name.lowercase()
            .map { ch -> if (ch in '০'..'৯') '0' + (ch - '০') else ch }
            .joinToString("")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd('।', '.', '!', '?')
            .trim()

    fun banglaDigits(text: String): String =
        text.map { ch -> if (ch in '0'..'9') '০' + (ch - '0') else ch }
            .joinToString("")
}
