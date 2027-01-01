package com.brokotha.core

// BroKotha routine memory: user-er shekhano kajer dhap mone rakha ar abar chalano.
// Pure Kotlin, Android dependency nai — store ta sudhu memory-te thake,
// serialize()/deserialize() diye file-e rakha jay (file lekha caller-er kaj).

/** Routine-er ekta dhap: kaj + kajer pore screen-e ja thakar kotha (expectText). */
data class RoutineStep(
    val action: CoreAction,
    val expectText: String? = null,
)

/** Naam-doa dhaper talika. Ek routine-e sorbochcho 60 dhap. */
data class Routine(
    val name: String,
    val steps: List<RoutineStep>,
) {
    init {
        require(steps.size <= MAX_STEPS) {
            "Routine-e sorbochcho $MAX_STEPS dhap hobe, deoa hoiche ${steps.size}"
        }
    }

    companion object {
        const val MAX_STEPS = 60
    }
}

/**
 * Ekta routine koto bar sofol/byartho hoiche — nije shekhar hisab.
 * Beshi sofol hole suggestion-e ashe, bar bar byartho hole ashe na.
 */
data class RoutineStats(
    val successCount: Int = 0,
    val failCount: Int = 0,
    val lastOutcome: ReplayOutcome? = null,
    val lastRunAtMs: Long = 0L,
) {
    val totalRuns: Int get() = successCount + failCount

    /** 0.0..1.0; ekbaro na cholle 0.0. */
    val successRate: Double
        get() = if (totalRuns == 0) 0.0 else successCount.toDouble() / totalRuns
}

/** Beshi use howa routine-er prostab, user-ke Banglay bolar moto kore. */
data class RoutineSuggestion(
    val name: String,
    val stats: RoutineStats,
    val messageBangla: String,
)

/**
 * Naam diye routine mone rakha. Ek naam-e abar save korle purono-ta bodle jay
 * (ar tar success/fail hisab-o notun kore shuru hoy, karon dhap bodleche).
 * names() save korar krome (insertion order) ashe.
 *
 * Serialize format (nijer line format, version 2; version 1-o pora jay):
 *   BROKOTHA-ROUTINE-V2                      <- prothom line, header
 *   R<TAB><name><TAB><stepCount>             <- ekta routine shuru
 *   S<TAB><hasExpect 0|1><TAB><expectText><TAB><action...>   <- prottek dhap
 *   T<TAB><name><TAB><success><TAB><fail><TAB><lastOutcome|-><TAB><lastRunAtMs>
 *                                            <- hisab (V2-te, sob routine-er pore)
 *
 * Action field-gulo tag diye shuru:
 *   TAP        <x> <y> <hasLabel 0|1> <label>
 *   LONG_PRESS <x> <y> <hasLabel 0|1> <label>
 *   SWIPE      <startX> <startY> <endX> <endY> <durationMs>
 *   TYPE_TEXT  <text> <hasFieldHint 0|1> <fieldHint>
 *   BACK
 *   HOME
 *   OPEN_APP   <packageName> <hasAppName 0|1> <appName>
 *   WAIT       <durationMs>
 *   STOP       <hasReason 0|1> <reason>
 *   DIAL       <target>
 *   ALARM      <hour24> <minute> <hasLabel 0|1> <label>
 *   TIMER      <seconds>
 *   TORCH      <on: 1|0|-1 toggle>
 *   VOLUME     <mode> <percent, -1 = nai>
 *   SETTINGS   <page>
 *   YT_SEARCH  <query>
 *   RECENTS
 *   NOTIFICATIONS
 *
 * Sob string field escape kora: backslash -> \\, tab -> \t, newline -> \n,
 * carriage return -> \r. Tai naam/label/text-e tab ba newline thakleo
 * line bhenge jay na. Nullable string-e age 0|1 flag thake, jate null ar
 * khali string ("") alada bojha jay. Khali store = sudhu header line.
 */
class RoutineStore {

    private val routines = LinkedHashMap<String, Routine>()
    private val statsByName = LinkedHashMap<String, RoutineStats>()

    fun save(routine: Routine) {
        routines[routine.name] = routine
        // Notun dhap mane purono hisab ar khate na.
        statsByName.remove(routine.name)
    }

    fun get(name: String): Routine? = routines[name]

    fun names(): List<String> = routines.keys.toList()

    /** Muche felle true, naam na thakle false. Hisab-o muche jay. */
    fun delete(name: String): Boolean {
        statsByName.remove(name)
        return routines.remove(name) != null
    }

    /** Routine-er hisab; na thakle ba ekbaro na cholle khali hisab. */
    fun stats(name: String): RoutineStats = statsByName[name] ?: RoutineStats()

    /**
     * Ekbar chalanor fol hisabe rakho. DONE = sofol; BLOCKED /
     * SCREEN_MISMATCH / RUN_FAILED = byartho; NEEDS_CONFIRMATION byartho na
     * (user "ha" bole ni, routine-er dosh na) — sudhu shesh fol-ta lekha hoy.
     * Routine na thakle false.
     */
    fun recordResult(
        name: String,
        outcome: ReplayOutcome,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (name !in routines) return false
        val old = stats(name)
        statsByName[name] = when (outcome) {
            ReplayOutcome.DONE -> old.copy(
                successCount = old.successCount + 1,
                lastOutcome = outcome, lastRunAtMs = nowMs,
            )
            ReplayOutcome.NEEDS_CONFIRMATION -> old.copy(
                lastOutcome = outcome, lastRunAtMs = nowMs,
            )
            else -> old.copy(
                failCount = old.failCount + 1,
                lastOutcome = outcome, lastRunAtMs = nowMs,
            )
        }
        return true
    }

    /**
     * Beshi use howa, beshir bhag sofol routine-gulo prostab hisabe.
     * Kompokkhe [minUses] bar choleche ar sofol-er har [minSuccessRate]
     * ba beshi — bar bar byartho routine prostab-e ashe na.
     * Sajano: beshi sofol age, tarpor beshi har, tarpor naam.
     */
    fun suggestions(
        minUses: Int = 3,
        minSuccessRate: Double = 0.6,
        limit: Int = 3,
    ): List<RoutineSuggestion> =
        routines.keys
            .map { name -> name to stats(name) }
            .filter { (_, s) -> s.totalRuns >= minUses && s.successRate >= minSuccessRate }
            .sortedWith(
                compareByDescending<Pair<String, RoutineStats>> { it.second.successCount }
                    .thenByDescending { it.second.successRate }
                    .thenBy { it.first }
            )
            .take(limit.coerceAtLeast(0))
            .map { (name, s) ->
                RoutineSuggestion(
                    name = name,
                    stats = s,
                    messageBangla = "“$name” রুটিনটা ${s.successCount} বার সফল হয়েছে — " +
                        "চালিয়ে দিবো?",
                )
            }

    fun serialize(): String {
        val out = StringBuilder()
        out.append(HEADER).append('\n')
        for (routine in routines.values) {
            out.append('R').append('\t')
                .append(escape(routine.name)).append('\t')
                .append(routine.steps.size).append('\n')
            for (step in routine.steps) {
                out.append('S').append('\t')
                    .append(if (step.expectText == null) '0' else '1').append('\t')
                    .append(escape(step.expectText.orEmpty())).append('\t')
                    .append(encodeAction(step.action)).append('\n')
            }
        }
        // Hisab: sudhu jader kichu lekha ache. Routine muche gele hisab-o nai,
        // tai ekhane naam sobsomoy upore thaka routine-er-i hobe.
        for ((name, s) in statsByName) {
            if (name !in routines) continue
            if (s.totalRuns == 0 && s.lastOutcome == null) continue
            out.append('T').append('\t')
                .append(escape(name)).append('\t')
                .append(s.successCount).append('\t')
                .append(s.failCount).append('\t')
                .append(s.lastOutcome?.name ?: "-").append('\t')
                .append(s.lastRunAtMs).append('\n')
        }
        return out.toString()
    }

    companion object {
        private const val HEADER = "BROKOTHA-ROUTINE-V2"
        private const val HEADER_V1 = "BROKOTHA-ROUTINE-V1"

        /**
         * serialize() er lekha theke store ferot. Khali lekha = khali store.
         * Format bhul thakle IllegalArgumentException (line number shoho) —
         * ordhek routine chupchap load hobe na.
         */
        fun deserialize(text: String): RoutineStore {
            val store = RoutineStore()
            val lines = text.split('\n').map { it.removeSuffix("\r") }
            var i = 0
            while (i < lines.size && lines[i].isBlank()) i++
            if (i >= lines.size) return store
            // V1 (hisab chara purono file) ar V2 duitai pora jay.
            val isV2 = when (lines[i]) {
                HEADER -> true
                HEADER_V1 -> false
                else -> throw IllegalArgumentException(
                    "Line ${i + 1}: header '$HEADER' nai"
                )
            }
            i++
            while (i < lines.size) {
                if (lines[i].isBlank()) {
                    i++
                    continue
                }
                val head = lines[i].split('\t')
                if (head[0] == "T") {
                    require(isV2) { "Line ${i + 1}: hisab (T) line V1 file-e hobe na" }
                    decodeStats(store, head, i + 1)
                    i++
                    continue
                }
                require(head.size == 3 && head[0] == "R") {
                    "Line ${i + 1}: routine shurur line (R) asha korechilam"
                }
                val name = unescape(head[1], i + 1)
                val stepCount = head[2].toIntOrNull()
                    ?: throw IllegalArgumentException(
                        "Line ${i + 1}: dhaper sonkhya thik nai: '${head[2]}'"
                    )
                require(stepCount in 0..Routine.MAX_STEPS) {
                    "Line ${i + 1}: dhaper sonkhya thik nai: '${head[2]}'"
                }
                i++
                val steps = ArrayList<RoutineStep>(stepCount)
                repeat(stepCount) {
                    require(i < lines.size) {
                        "Routine '$name': $stepCount dhap bolar pore lekha shesh"
                    }
                    steps.add(decodeStep(lines[i], i + 1))
                    i++
                }
                store.save(Routine(name, steps))
            }
            return store
        }

        // ---- encode ----

        private fun encodeAction(action: CoreAction): String = when (action) {
            is CoreAction.Tap -> join(
                "TAP", action.x.toString(), action.y.toString(),
                flag(action.label), escape(action.label.orEmpty()),
            )
            is CoreAction.LongPress -> join(
                "LONG_PRESS", action.x.toString(), action.y.toString(),
                flag(action.label), escape(action.label.orEmpty()),
            )
            is CoreAction.Swipe -> join(
                "SWIPE", action.startX.toString(), action.startY.toString(),
                action.endX.toString(), action.endY.toString(),
                action.durationMs.toString(),
            )
            is CoreAction.TypeText -> join(
                "TYPE_TEXT", escape(action.text),
                flag(action.fieldHint), escape(action.fieldHint.orEmpty()),
            )
            CoreAction.Back -> "BACK"
            CoreAction.Home -> "HOME"
            is CoreAction.OpenApp -> join(
                "OPEN_APP", escape(action.packageName),
                flag(action.appName), escape(action.appName.orEmpty()),
            )
            is CoreAction.Wait -> join("WAIT", action.durationMs.toString())
            is CoreAction.Stop -> join(
                "STOP", flag(action.reason), escape(action.reason.orEmpty()),
            )
            is CoreAction.Dial -> join("DIAL", escape(action.target))
            is CoreAction.SetAlarm -> join(
                "ALARM", action.hour24.toString(), action.minute.toString(),
                flag(action.label), escape(action.label.orEmpty()),
            )
            is CoreAction.SetTimer -> join("TIMER", action.seconds.toString())
            is CoreAction.Torch -> join(
                "TORCH",
                when (action.on) {
                    true -> "1"
                    false -> "0"
                    null -> "-1"
                },
            )
            is CoreAction.Volume -> join(
                "VOLUME", action.mode.name, (action.percent ?: -1).toString(),
            )
            is CoreAction.OpenSettings -> join("SETTINGS", action.page.name)
            is CoreAction.YouTubeSearch -> join("YT_SEARCH", escape(action.query))
            CoreAction.Recents -> "RECENTS"
            CoreAction.Notifications -> "NOTIFICATIONS"
        }

        private fun join(vararg fields: String): String = fields.joinToString("\t")

        private fun flag(value: String?): String = if (value == null) "0" else "1"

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

        // ---- decode ----

        /** T line: hisab. Routine age na thakle, duplicate hole ba sonkhya bhul hole error. */
        private fun decodeStats(store: RoutineStore, f: List<String>, lineNo: Int) {
            require(f.size == 6) {
                "Line $lineNo: hisab (T) line-e 6 field lagbe, ache ${f.size}"
            }
            val name = unescape(f[1], lineNo)
            require(store.get(name) != null) {
                "Line $lineNo: '$name' routine nai, kintu hisab ache"
            }
            require(name !in store.statsByName) {
                "Line $lineNo: '$name' routine-er hisab duibar ache"
            }
            fun countAt(index: Int): Int {
                val value = f[index].toIntOrNull()
                    ?: throw IllegalArgumentException(
                        "Line $lineNo: sonkhya asha korechilam, pelam '${f[index]}'"
                    )
                require(value >= 0) { "Line $lineNo: hisab negative hobe na: $value" }
                return value
            }
            val lastOutcome = if (f[4] == "-") null
            else ReplayOutcome.entries.firstOrNull { it.name == f[4] }
                ?: throw IllegalArgumentException(
                    "Line $lineNo: ochena fol '${f[4]}'"
                )
            val lastRunAtMs = f[5].toLongOrNull()
                ?: throw IllegalArgumentException(
                    "Line $lineNo: sonkhya asha korechilam, pelam '${f[5]}'"
                )
            require(lastRunAtMs >= 0) { "Line $lineNo: somoy negative hobe na" }
            store.statsByName[name] = RoutineStats(
                successCount = countAt(2),
                failCount = countAt(3),
                lastOutcome = lastOutcome,
                lastRunAtMs = lastRunAtMs,
            )
        }

        private fun decodeStep(line: String, lineNo: Int): RoutineStep {
            val fields = line.split('\t')
            require(fields.size >= 4 && fields[0] == "S") {
                "Line $lineNo: dhaper line (S) asha korechilam"
            }
            val expectText = nullable(fields[1], fields[2], lineNo)
            val action = decodeAction(fields.subList(3, fields.size), lineNo)
            return RoutineStep(action, expectText)
        }

        private fun decodeAction(f: List<String>, lineNo: Int): CoreAction {
            fun need(count: Int) = require(f.size == count) {
                "Line $lineNo: '${f[0]}' action-e $count field lagbe, ache ${f.size}"
            }
            fun intAt(index: Int): Int = f[index].toIntOrNull()
                ?: throw IllegalArgumentException(
                    "Line $lineNo: sonkhya asha korechilam, pelam '${f[index]}'"
                )
            fun longAt(index: Int): Long = f[index].toLongOrNull()
                ?: throw IllegalArgumentException(
                    "Line $lineNo: sonkhya asha korechilam, pelam '${f[index]}'"
                )
            return when (f[0]) {
                "TAP" -> {
                    need(5)
                    CoreAction.Tap(intAt(1), intAt(2), nullable(f[3], f[4], lineNo))
                }
                "LONG_PRESS" -> {
                    need(5)
                    CoreAction.LongPress(intAt(1), intAt(2), nullable(f[3], f[4], lineNo))
                }
                "SWIPE" -> {
                    need(6)
                    val duration = longAt(5)
                    require(duration >= 0) {
                        "Line $lineNo: SWIPE somoy negative hobe na: $duration"
                    }
                    CoreAction.Swipe(intAt(1), intAt(2), intAt(3), intAt(4), duration)
                }
                "TYPE_TEXT" -> {
                    need(4)
                    CoreAction.TypeText(unescape(f[1], lineNo), nullable(f[2], f[3], lineNo))
                }
                "BACK" -> {
                    need(1)
                    CoreAction.Back
                }
                "HOME" -> {
                    need(1)
                    CoreAction.Home
                }
                "OPEN_APP" -> {
                    need(4)
                    CoreAction.OpenApp(unescape(f[1], lineNo), nullable(f[2], f[3], lineNo))
                }
                "WAIT" -> {
                    need(2)
                    val duration = longAt(1)
                    require(duration >= 0) {
                        "Line $lineNo: WAIT somoy negative hobe na: $duration"
                    }
                    CoreAction.Wait(duration)
                }
                "STOP" -> {
                    need(3)
                    CoreAction.Stop(nullable(f[1], f[2], lineNo))
                }
                "DIAL" -> {
                    need(2)
                    CoreAction.Dial(unescape(f[1], lineNo))
                }
                "ALARM" -> {
                    need(5)
                    val hour = intAt(1)
                    val minute = intAt(2)
                    require(hour in 0..23 && minute in 0..59) {
                        "Line $lineNo: ALARM somoy thik nai: $hour:$minute"
                    }
                    CoreAction.SetAlarm(hour, minute, nullable(f[3], f[4], lineNo))
                }
                "TIMER" -> {
                    need(2)
                    val seconds = intAt(1)
                    require(seconds >= 0) {
                        "Line $lineNo: TIMER somoy negative hobe na: $seconds"
                    }
                    CoreAction.SetTimer(seconds)
                }
                "TORCH" -> {
                    need(2)
                    CoreAction.Torch(
                        when (f[1]) {
                            "1" -> true
                            "0" -> false
                            "-1" -> null
                            else -> throw IllegalArgumentException(
                                "Line $lineNo: TORCH man thik nai: '${f[1]}'"
                            )
                        }
                    )
                }
                "VOLUME" -> {
                    need(3)
                    val mode = VolumeMode.entries.firstOrNull { it.name == f[1] }
                        ?: throw IllegalArgumentException(
                            "Line $lineNo: ochena VOLUME mode '${f[1]}'"
                        )
                    // Percent 0..100-er baire thakle simanay ano.
                    CoreAction.Volume(mode, intAt(2).takeIf { it >= 0 }?.coerceAtMost(100))
                }
                "SETTINGS" -> {
                    need(2)
                    val page = SettingsPage.entries.firstOrNull { it.name == f[1] }
                        ?: throw IllegalArgumentException(
                            "Line $lineNo: ochena SETTINGS page '${f[1]}'"
                        )
                    CoreAction.OpenSettings(page)
                }
                "YT_SEARCH" -> {
                    need(2)
                    CoreAction.YouTubeSearch(unescape(f[1], lineNo))
                }
                "RECENTS" -> {
                    need(1)
                    CoreAction.Recents
                }
                "NOTIFICATIONS" -> {
                    need(1)
                    CoreAction.Notifications
                }
                else -> throw IllegalArgumentException(
                    "Line $lineNo: ochena action tag '${f[0]}'"
                )
            }
        }

        /** 0|1 flag + escaped value theke nullable string ferot. */
        private fun nullable(flag: String, value: String, lineNo: Int): String? =
            when (flag) {
                "0" -> null
                "1" -> unescape(value, lineNo)
                else -> throw IllegalArgumentException(
                    "Line $lineNo: 0|1 flag asha korechilam, pelam '$flag'"
                )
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

/** Routine replay sheshe ki holo. */
enum class ReplayOutcome {
    /** Sob dhap cholche, screen-o mileche. */
    DONE,

    /** SafetyGate ekdom atke diche (jemon password/OTP type) — user ha bolleo na. */
    BLOCKED,

    /** Bipodjonok dhap, user-er ha paoa jay nai — ekhane theme opekkha. */
    NEEDS_CONFIRMATION,

    /** Dhaper pore protyashito lekha screen-e nai — andho bhabe egono hobe na. */
    SCREEN_MISMATCH,

    /** Runner dhap-ta chalate pare nai (false ba exception). */
    RUN_FAILED,
}

/**
 * Replay-er fol. stepsRun = runner sofol bhabe chaliyeche emon dhaper sonkhya
 * (screen mismatch hole sei dhap-tao gonay thake, karon kajta hoyeche;
 * blocked/confirmation/run-fail dhap gonay thake na).
 */
data class ReplayResult(
    val outcome: ReplayOutcome,
    val stepsRun: Int,
    val messageBangla: String,
)

/**
 * Routine abar chalano. Proti dhaper age SafetyGate, dhaper pore screen check.
 * Jekhanei somossa, sekhanei theme jay — porer dhap chole na.
 *
 * runner: ashol kaj kore, sofol hole true.
 * screenText: ekhon screen-e ja lekha ache.
 * confirmer: bipodjonok dhaper age user-ke jiggesh kore; null mane jiggesh
 * korar upay nai, tai theme jabe (NEEDS_CONFIRMATION).
 * screenNodes: dile Tap/LongPress dhap andho coordinate-e cholbe na —
 * label diye ekhonkar screen-e button khuje tar majhkhane tap hobe
 * (button sore geleo thik jayga), button na mille ba duita soman mille
 * theme jabe. Label na thakle coordinate-er niche asole tappable kichu
 * ache kina jachai hobe, ar sei button-er naam safety gate dekhbe.
 * Na dile purono acharon (coordinate-ei tap).
 */
object RoutineReplay {

    fun replay(
        routine: Routine,
        runner: (CoreAction) -> Boolean,
        screenText: () -> String,
        confirmer: ((CoreAction) -> Boolean)? = null,
        screenNodes: (() -> List<ScreenNode>)? = null,
    ): ReplayResult {
        var stepsRun = 0
        for ((index, step) in routine.steps.withIndex()) {
            val stepNo = index + 1

            // 0) Screen dekhe button cheno (screenNodes dile). Vul jaygay
            //    tap-er cheye theme jaoa bhalo.
            var action = step.action
            if (screenNodes != null &&
                (action is CoreAction.Tap || action is CoreAction.LongPress)
            ) {
                val nodes = try {
                    screenNodes()
                } catch (e: Exception) {
                    null
                } ?: return ReplayResult(
                    ReplayOutcome.SCREEN_MISMATCH, stepsRun,
                    "$stepNo নম্বর ধাপের আগে স্ক্রিন পড়তে পারলাম না, " +
                        "তাই আন্দাজে ট্যাপ করলাম না।",
                )
                action = when (val resolved = resolveTap(action, nodes)) {
                    is TapResolution.Ok -> resolved.action
                    is TapResolution.Stop -> return ReplayResult(
                        ReplayOutcome.SCREEN_MISMATCH, stepsRun,
                        "$stepNo নম্বর ধাপে ${resolved.messageBangla}",
                    )
                }
            }

            // 1) Safety: age gate, tarpor kaj. Gate shesh action-tai dekhe —
            //    synonym diye "Send" button mile geleo ha lagbe.
            when (SafetyGate.check(action, userConfirmed = false)) {
                SafetyDecision.BLOCK -> return ReplayResult(
                    ReplayOutcome.BLOCKED, stepsRun,
                    "নিরাপত্তার জন্য $stepNo নম্বর ধাপটা (${safeDescription(action)}) " +
                        "আটকে দিয়েছি — এটা আমি করবো না।",
                )
                SafetyDecision.NEED_CONFIRMATION -> {
                    val confirmed = try {
                        confirmer?.invoke(action) == true
                    } catch (e: Exception) {
                        false
                    }
                    if (!confirmed) return ReplayResult(
                        ReplayOutcome.NEEDS_CONFIRMATION, stepsRun,
                        "$stepNo নম্বর ধাপটা (${safeDescription(action)}) " +
                            "বিপজ্জনক হতে পারে — আপনি “হ্যাঁ” বললে তবেই করবো।",
                    )
                    // Ha paoar poreo gate abar: gopon jinis ha bolleo hobe na.
                    if (SafetyGate.check(action, userConfirmed = true) ==
                        SafetyDecision.BLOCK
                    ) return ReplayResult(
                        ReplayOutcome.BLOCKED, stepsRun,
                        "নিরাপত্তার জন্য $stepNo নম্বর ধাপটা (${safeDescription(action)}) " +
                            "আটকে দিয়েছি — এটা আমি করবো না।",
                    )
                }
                SafetyDecision.ALLOW -> Unit
            }

            // 2) Kaj chalao. Nirapod dhap (app khola, pichone, opekkha)
            //    ekbar fail hole arekbar chesta — kintu Tap/TypeText na,
            //    ordhek hoye thakle duibar tap-e ulta kaj hote pare.
            var ran = try {
                runner(action)
            } catch (e: Exception) {
                false
            }
            if (!ran && isSafeToRetry(action)) {
                ran = try {
                    runner(action)
                } catch (e: Exception) {
                    false
                }
            }
            if (!ran) return ReplayResult(
                ReplayOutcome.RUN_FAILED, stepsRun,
                "$stepNo নম্বর ধাপটা (${safeDescription(action)}) চালাতে পারলাম না, " +
                    "তাই এখানেই থামলাম।",
            )
            stepsRun++

            // 3) Screen miliye dekho. Na mille andho bhabe porer dhap na.
            val expect = step.expectText
            if (expect != null) {
                val screen = try {
                    screenText()
                } catch (e: Exception) {
                    null
                }
                if (screen == null || expect !in screen) return ReplayResult(
                    ReplayOutcome.SCREEN_MISMATCH, stepsRun,
                    "$stepNo নম্বর ধাপের পরে স্ক্রিনে “$expect” লেখাটা পেলাম না, " +
                        "তাই আর এগোলাম না।",
                )
            }
        }
        return ReplayResult(
            ReplayOutcome.DONE, stepsRun,
            "“${routine.name}” রুটিন শেষ হয়েছে — মোট ${stepsRun}টি ধাপ চলেছে।",
        )
    }

    /** replay() chaliye fol-ta store-er hisabeo rekhe dao (nije shekha). */
    fun replayAndRecord(
        store: RoutineStore,
        routine: Routine,
        runner: (CoreAction) -> Boolean,
        screenText: () -> String,
        confirmer: ((CoreAction) -> Boolean)? = null,
        screenNodes: (() -> List<ScreenNode>)? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): ReplayResult {
        val result = replay(routine, runner, screenText, confirmer, screenNodes)
        store.recordResult(routine.name, result.outcome, nowMs)
        return result
    }

    private sealed interface TapResolution {
        data class Ok(val action: CoreAction) : TapResolution
        data class Stop(val messageBangla: String) : TapResolution
    }

    /**
     * Tap/LongPress-ke ekhonkar screen-er ashol button-e sajao.
     * Label thakle naam+protyashito jayga diye score match; label na thakle
     * coordinate-er niche tappable kichu ache kina. Na mille Stop.
     */
    private fun resolveTap(action: CoreAction, nodes: List<ScreenNode>): TapResolution {
        val (x, y, label) = when (action) {
            is CoreAction.Tap -> Triple(action.x, action.y, action.label)
            is CoreAction.LongPress -> Triple(action.x, action.y, action.label)
            else -> return TapResolution.Ok(action)
        }
        fun retarget(newX: Int, newY: Int, newLabel: String?): CoreAction =
            if (action is CoreAction.Tap) CoreAction.Tap(newX, newY, newLabel)
            else CoreAction.LongPress(newX, newY, newLabel)

        if (label.isNullOrBlank()) {
            val under = nodes.tappableAt(x, y)
                ?: return TapResolution.Stop(
                    "ট্যাপের জায়গায় কোনো বাটন পেলাম না, তাই আন্দাজে ট্যাপ করলাম না।"
                )
            // Coordinate thik ache, kintu niche ki ache safety gate januk.
            val underLabel = ButtonMatcher.displayLabel(under).takeIf { it.isNotEmpty() }
            return TapResolution.Ok(retarget(x, y, underLabel))
        }

        val best = nodes.bestButtonMatch(label, nearX = x, nearY = y)
            ?: run {
                val strong = nodes.buttonCandidates(label, x, y)
                    .filter { it.score >= ButtonMatcher.MIN_SCORE }
                val ambiguous = strong.size >= 2 &&
                    strong[0].score - strong[1].score <= ButtonMatcher.AMBIGUITY_MARGIN
                return TapResolution.Stop(
                    if (ambiguous) {
                        "“$label”-এর মতো একাধিক বাটন পেলাম, কোনটা ঠিক বুঝতে " +
                            "পারলাম না — ভুল ট্যাপ করলাম না।"
                    } else {
                        "স্ক্রিনে “$label” বাটনটা পেলাম না, তাই পুরনো জায়গায় " +
                            "আন্দাজে ট্যাপ করলাম না।"
                    }
                )
            }
        val bounds = best.node.bounds
            ?: return TapResolution.Stop(
                "“$label” বাটনের জায়গা বুঝতে পারলাম না, তাই ট্যাপ করলাম না।"
            )
        // Button sore geleo tar majhkhane tap; label hobe ashol button-er,
        // jate SafetyGate "Send"/"Delete" dekhte pay.
        return TapResolution.Ok(retarget(bounds.centerX, bounds.centerY, best.label))
    }

    /**
     * User-ke bolar moto bornona, kintu TypeText-er ashol lekha dekhano hobe na —
     * password/OTP type-er dhap atke gele sei lekha message-e fash hobe na.
     */
    private fun safeDescription(action: CoreAction): String =
        if (action is CoreAction.TypeText) "লেখা টাইপ করা" else action.banglaDescription

    /** Duibar cholleo khoti nai emon dhap: fail hole ekbar retry hobe. */
    private fun isSafeToRetry(action: CoreAction): Boolean = when (action) {
        is CoreAction.OpenApp, is CoreAction.Wait,
        CoreAction.Back, CoreAction.Home,
        CoreAction.Recents, CoreAction.Notifications -> true
        else -> false
    }
}
