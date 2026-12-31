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
 * Naam diye routine mone rakha. Ek naam-e abar save korle purono-ta bodle jay.
 * names() save korar krome (insertion order) ashe.
 *
 * Serialize format (nijer line format, version 1):
 *   BROKOTHA-ROUTINE-V1                      <- prothom line, header
 *   R<TAB><name><TAB><stepCount>             <- ekta routine shuru
 *   S<TAB><hasExpect 0|1><TAB><expectText><TAB><action...>   <- prottek dhap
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

    fun save(routine: Routine) {
        routines[routine.name] = routine
    }

    fun get(name: String): Routine? = routines[name]

    fun names(): List<String> = routines.keys.toList()

    /** Muche felle true, naam na thakle false. */
    fun delete(name: String): Boolean = routines.remove(name) != null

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
        return out.toString()
    }

    companion object {
        private const val HEADER = "BROKOTHA-ROUTINE-V1"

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
            require(lines[i] == HEADER) { "Line ${i + 1}: header '$HEADER' nai" }
            i++
            while (i < lines.size) {
                if (lines[i].isBlank()) {
                    i++
                    continue
                }
                val head = lines[i].split('\t')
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
                    CoreAction.Swipe(intAt(1), intAt(2), intAt(3), intAt(4), longAt(5))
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
                    CoreAction.Wait(longAt(1))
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
                    CoreAction.SetAlarm(intAt(1), intAt(2), nullable(f[3], f[4], lineNo))
                }
                "TIMER" -> {
                    need(2)
                    CoreAction.SetTimer(intAt(1))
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
                    CoreAction.Volume(mode, intAt(2).takeIf { it >= 0 })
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
 */
object RoutineReplay {

    fun replay(
        routine: Routine,
        runner: (CoreAction) -> Boolean,
        screenText: () -> String,
        confirmer: ((CoreAction) -> Boolean)? = null,
    ): ReplayResult {
        var stepsRun = 0
        for ((index, step) in routine.steps.withIndex()) {
            val stepNo = index + 1

            // 1) Safety: age gate, tarpor kaj.
            when (SafetyGate.check(step.action, userConfirmed = false)) {
                SafetyDecision.BLOCK -> return ReplayResult(
                    ReplayOutcome.BLOCKED, stepsRun,
                    "নিরাপত্তার জন্য $stepNo নম্বর ধাপটা (${safeDescription(step.action)}) " +
                        "আটকে দিয়েছি — এটা আমি করবো না।",
                )
                SafetyDecision.NEED_CONFIRMATION -> {
                    val confirmed = try {
                        confirmer?.invoke(step.action) == true
                    } catch (e: Exception) {
                        false
                    }
                    if (!confirmed) return ReplayResult(
                        ReplayOutcome.NEEDS_CONFIRMATION, stepsRun,
                        "$stepNo নম্বর ধাপটা (${safeDescription(step.action)}) " +
                            "বিপজ্জনক হতে পারে — আপনি “হ্যাঁ” বললে তবেই করবো।",
                    )
                    // Ha paoar poreo gate abar: gopon jinis ha bolleo hobe na.
                    if (SafetyGate.check(step.action, userConfirmed = true) ==
                        SafetyDecision.BLOCK
                    ) return ReplayResult(
                        ReplayOutcome.BLOCKED, stepsRun,
                        "নিরাপত্তার জন্য $stepNo নম্বর ধাপটা (${safeDescription(step.action)}) " +
                            "আটকে দিয়েছি — এটা আমি করবো না।",
                    )
                }
                SafetyDecision.ALLOW -> Unit
            }

            // 2) Kaj chalao.
            val ran = try {
                runner(step.action)
            } catch (e: Exception) {
                false
            }
            if (!ran) return ReplayResult(
                ReplayOutcome.RUN_FAILED, stepsRun,
                "$stepNo নম্বর ধাপটা (${safeDescription(step.action)}) চালাতে পারলাম না, " +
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

    /**
     * User-ke bolar moto bornona, kintu TypeText-er ashol lekha dekhano hobe na —
     * password/OTP type-er dhap atke gele sei lekha message-e fash hobe na.
     */
    private fun safeDescription(action: CoreAction): String =
        if (action is CoreAction.TypeText) "লেখা টাইপ করা" else action.banglaDescription
}
