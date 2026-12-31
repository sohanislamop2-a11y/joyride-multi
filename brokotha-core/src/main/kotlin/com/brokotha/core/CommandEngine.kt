package com.brokotha.core

import android.content.Context
import java.io.File

// BroKotha Part3: user-er Bangla command theke asol kaj porjonto puro rasta.
// Local command nijei kore, routine shekhe/chalai, baki-ta AI loop-e pathai.
// execute() blocking — background thread theke dakun. Clean-room, nijer design.

/**
 * [confirmer] bipodjonok kajer age user-er "ha" ney (blocking hote pare).
 * [onStatus] Bangla progress khobor dey; je thread execute() chalacche,
 * sei thread thekei ashe — UI-te dekhate hole caller nijer thread-e nebe.
 */
class CommandEngine(
    context: Context,
    private val settings: SettingsStore,
    private val confirmer: (CoreAction) -> Boolean,
    private val onStatus: (String) -> Unit,
) {
    private val appContext: Context = context.applicationContext
    private val screenSource = ServiceScreenSource()
    private val runner = ServiceActionRunner(appContext)
    private val routineFile = File(appContext.filesDir, ROUTINE_FILE_NAME)
    private val store: RoutineStore = loadStore()

    // Routine shekhar obostha. recordingName null mane ekhon shekha cholche na.
    private val recordingLock = Any()
    private var recordingName: String? = null
    private val recordingSteps = mutableListOf<RoutineStep>()

    /** Cholti AI loop, jate requestStop() baire theke thamate pare. */
    @Volatile
    private var currentLoop: AgentLoop? = null

    /** Routine replay thamano-r jonno alada flag (replay object-e stop nai). */
    @Volatile
    private var stopRequested: Boolean = false

    /** Cholti AI loop / routine replay thamte bolo. */
    fun requestStop() {
        stopRequested = true
        currentLoop?.requestStop()
    }

    /** Ekta command chalao, Bangla fol ferot dao. Blocking. */
    fun execute(command: String): String {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return "কিছু শুনতে পাইনি, আবার বলুন।"
        stopRequested = false

        // Parser-e "রুটিন সেভ করো" nai, tai shekha shesh/batil age nije dhori.
        val normalized = trimmed.lowercase().trimEnd('।', '.', '!', '?').trim()
        if (normalized in SAVE_PHRASES) return finishRecording()
        if (normalized in CANCEL_PHRASES && isRecording()) return cancelRecording()

        return when (val parsed = BanglaCommandParser.parse(trimmed)) {
            is ParsedCommand.Local -> runLocal(parsed.action)
            is ParsedCommand.Info -> infoAnswer(parsed.kind)
            is ParsedCommand.RoutineSave -> startRecording(parsed.name)
            is ParsedCommand.RoutineRun -> runRoutine(parsed.name)
            ParsedCommand.RoutineList -> listRoutines()
            is ParsedCommand.RoutineDelete -> deleteRoutine(parsed.name)
            ParsedCommand.RoutineFinish -> finishRecording()
            ParsedCommand.RoutineCancel ->
                if (isRecording()) cancelRecording()
                else "ঠিক আছে, বাতিল করলাম।"
            is ParsedCommand.NeedsAi -> runAi(parsed.task)
        }
    }

    // ---- local command ----

    private fun runLocal(action: CoreAction): String {
        if (action is CoreAction.Stop) {
            requestStop()
            return if (isRecording()) cancelRecording()
            else "ঠিক আছে, থামলাম।"
        }
        // Safety age: block hole kokhonoi na, bipod hole user-er ha lagbe.
        when (SafetyGate.check(action, userConfirmed = false)) {
            SafetyDecision.BLOCK ->
                return "নিরাপত্তার জন্য এই কাজটা আমি করবো না: ${safeDescription(action)}।"
            SafetyDecision.NEED_CONFIRMATION -> {
                if (!askConfirmer(action)) {
                    return "আপনি “হ্যাঁ” বলেননি, তাই কাজটা করলাম না।"
                }
                if (SafetyGate.check(action, userConfirmed = true) == SafetyDecision.BLOCK) {
                    return "নিরাপত্তার জন্য এই কাজটা আমি করবো না: ${safeDescription(action)}।"
                }
            }
            SafetyDecision.ALLOW -> Unit
        }
        if (needsService(action) && BroAccessibilityService.instance == null) {
            return ACCESSIBILITY_MESSAGE
        }
        onStatus("${safeDescription(action)}…")
        val ok = try {
            runner.run(action)
        } catch (e: Exception) {
            false
        }
        if (!ok) {
            return if (isRecording()) {
                "কাজটা করতে পারলাম না, তাই রুটিনেও রাখলাম না। আবার বলুন, " +
                    "না হলে “রুটিন সেভ করো” বলে শেষ করুন।"
            } else {
                "কাজটা করতে পারলাম না।"
            }
        }
        return if (isRecording()) recordStep(action)
        else "হয়ে গেছে: ${safeDescription(action)}।"
    }

    /**
     * Gesture/back/home/recents/notification-e accessibility service lagbe.
     * Local intent kaj (app, dial, alarm, timer, torch, volume, settings,
     * YouTube search) service charai chole — fast.
     */
    private fun needsService(action: CoreAction): Boolean = when (action) {
        is CoreAction.Tap, is CoreAction.LongPress, is CoreAction.Swipe,
        is CoreAction.TypeText, CoreAction.Back, CoreAction.Home,
        CoreAction.Recents, CoreAction.Notifications -> true
        else -> false
    }

    /** Somoy/tarikh/battery: AI chara soja uttor, Bangla digit-e. */
    private fun infoAnswer(kind: InfoKind): String {
        fun bn(text: String): String =
            text.map { ch -> if (ch in '0'..'9') '০' + (ch - '0') else ch }
                .joinToString("")
        val now = java.util.Calendar.getInstance()
        return when (kind) {
            InfoKind.TIME -> {
                val hour24 = now.get(java.util.Calendar.HOUR_OF_DAY)
                val minute = now.get(java.util.Calendar.MINUTE)
                val period = when (hour24) {
                    in 4..11 -> "সকাল"
                    in 12..15 -> "দুপুর"
                    in 16..18 -> "বিকাল"
                    in 19..21 -> "সন্ধ্যা"
                    else -> "রাত"
                }
                val hour12 = when {
                    hour24 == 0 -> 12
                    hour24 > 12 -> hour24 - 12
                    else -> hour24
                }
                "$period ${bn(hour12.toString())}টা ${bn("%02d".format(minute))} মিনিট বাজে।"
            }
            InfoKind.DATE -> {
                val months = listOf(
                    "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
                    "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর",
                )
                val day = now.get(java.util.Calendar.DAY_OF_MONTH)
                val month = months[now.get(java.util.Calendar.MONTH)]
                val year = now.get(java.util.Calendar.YEAR)
                "আজ ${bn(day.toString())} $month, ${bn(year.toString())}।"
            }
            InfoKind.BATTERY -> {
                val intent = appContext.registerReceiver(
                    null,
                    android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED),
                )
                val level = intent?.getIntExtra(
                    android.os.BatteryManager.EXTRA_LEVEL, -1,
                ) ?: -1
                val scale = intent?.getIntExtra(
                    android.os.BatteryManager.EXTRA_SCALE, -1,
                ) ?: -1
                if (level < 0 || scale <= 0) "ব্যাটারির খবর পেলাম না।"
                else "ব্যাটারি ${bn((level * 100 / scale).toString())}% আছে।"
            }
        }
    }

    // ---- routine shekha (recording) ----

    private fun isRecording(): Boolean = synchronized(recordingLock) { recordingName != null }

    private fun startRecording(name: String): String {
        synchronized(recordingLock) {
            recordingName?.let {
                return "এখন “$it” রুটিন শেখা চলছে। আগে “রুটিন সেভ করো” বা " +
                    "“রুটিন বাতিল করো” বলুন, তারপর নতুন রুটিন শেখাবো।"
            }
            recordingName = name
            recordingSteps.clear()
        }
        val message = "ঠিক আছে, “$name” রুটিন শিখছি। একটা একটা করে কাজ বলুন " +
            "(যেমন “ইউটিউব খোলো”, “পেছনে যাও”)। শেষ হলে বলুন “রুটিন সেভ করো”।"
        onStatus(message)
        return message
    }

    /**
     * Sofol local kaj-ta dhap hisebe joma rakhi. expectText rakhi na:
     * local dhap (app khola/back/home) pore screen-e ki thakbe age theke
     * bola jay na, vul expect dile replay majhpothe theme jeto.
     */
    private fun recordStep(action: CoreAction): String = synchronized(recordingLock) {
        val name = recordingName ?: return@synchronized "হয়ে গেছে: ${safeDescription(action)}।"
        if (recordingSteps.size >= Routine.MAX_STEPS) {
            return@synchronized "কাজটা হয়েছে, কিন্তু “$name” রুটিনে আর ধাপ রাখা যাবে না " +
                "(সর্বোচ্চ ${Routine.MAX_STEPS}টি)। “রুটিন সেভ করো” বলুন।"
        }
        recordingSteps += RoutineStep(action)
        "হয়ে গেছে। “$name” রুটিনে ${recordingSteps.size} নম্বর ধাপ হিসেবে রাখলাম। " +
            "আরো কাজ বলুন, শেষ হলে “রুটিন সেভ করো”।"
    }

    private fun finishRecording(): String {
        val (name, steps) = synchronized(recordingLock) {
            val current = recordingName
                ?: return "এখন কোনো রুটিন শেখা চলছে না। শেখাতে বলুন “রুটিন শেখাও” আর রুটিনের নাম।"
            val snapshot = recordingSteps.toList()
            recordingName = null
            recordingSteps.clear()
            current to snapshot
        }
        if (steps.isEmpty()) {
            return "“$name” রুটিনে কোনো ধাপ শেখানো হয়নি, তাই সেভ করলাম না।"
        }
        synchronized(store) { store.save(Routine(name, steps)) }
        val saved = persist()
        val message = "“$name” রুটিন সেভ হয়ে গেছে — মোট ${steps.size}টি ধাপ। " +
            "চালাতে বলুন “রুটিন চালাও $name”।" +
            if (saved) "" else " তবে ফাইলে রাখতে পারলাম না, অ্যাপ বন্ধ হলে হারিয়ে যেতে পারে।"
        onStatus(message)
        return message
    }

    private fun cancelRecording(): String {
        val name = synchronized(recordingLock) {
            val current = recordingName
            recordingName = null
            recordingSteps.clear()
            current
        }
        return if (name == null) "ঠিক আছে, থামলাম।"
        else "“$name” রুটিন শেখা বাতিল করলাম, কিছু সেভ হয়নি।"
    }

    /** Shekha cholar somoy onno boro kaj na — age save/batil korte hobe. */
    private fun recordingBusyMessage(): String? {
        val name = synchronized(recordingLock) { recordingName } ?: return null
        return "এখন “$name” রুটিন শেখা চলছে। একটা একটা করে কাজ বলুন, " +
            "শেষ হলে “রুটিন সেভ করো”, না চাইলে “রুটিন বাতিল করো” বলুন।"
    }

    // ---- routine chalano / talika / mocha ----

    private fun runRoutine(name: String): String {
        recordingBusyMessage()?.let { return it }
        val routine = synchronized(store) { store.get(name) }
            ?: return "“$name” নামে কোনো রুটিন পেলাম না। " +
                "“রুটিনের তালিকা” বললে শেখানো রুটিনগুলোর নাম বলবো।"
        if (routine.steps.any { needsService(it.action) } &&
            BroAccessibilityService.instance == null
        ) return ACCESSIBILITY_MESSAGE
        onStatus("“$name” রুটিন চালাচ্ছি…")
        val result = RoutineReplay.replay(
            routine = routine,
            runner = { action ->
                if (stopRequested) false
                else {
                    onStatus("${safeDescription(action)}…")
                    runner.run(action)
                }
            },
            screenText = {
                screenSource.read()?.flatten()
                    ?.joinToString("\n") { it.label } ?: ""
            },
            confirmer = { action -> askConfirmer(action) },
        )
        if (stopRequested && result.outcome == ReplayOutcome.RUN_FAILED) {
            return "ঠিক আছে, রুটিন থামিয়ে দিলাম।"
        }
        return result.messageBangla
    }

    private fun listRoutines(): String {
        val names = synchronized(store) { store.names() }
        if (names.isEmpty()) {
            return "এখনো কোনো রুটিন শেখানো হয়নি। শেখাতে বলুন “রুটিন শেখাও” আর রুটিনের নাম।"
        }
        return "শেখানো রুটিন ${names.size}টি: ${names.joinToString(", ")}। " +
            "চালাতে বলুন “রুটিন চালাও” আর রুটিনের নাম।"
    }

    private fun deleteRoutine(name: String): String {
        recordingBusyMessage()?.let { return it }
        val deleted = synchronized(store) { store.delete(name) }
        if (!deleted) return "“$name” নামে কোনো রুটিন পেলাম না, মোছার কিছু নেই।"
        val saved = persist()
        return "“$name” রুটিন মুছে ফেললাম।" +
            if (saved) "" else " তবে ফাইলে রাখতে পারলাম না, অ্যাপ আবার খুললে ফিরে আসতে পারে।"
    }

    // ---- AI loop ----

    private fun runAi(task: String): String {
        if (task.isBlank()) return "কিছু বুঝতে পারলাম না, আবার বলুন।"
        recordingBusyMessage()?.let { return it }
        if (BroAccessibilityService.instance == null) return ACCESSIBILITY_MESSAGE
        if (settings.endpoint.isBlank()) {
            return "সার্ভারের ঠিকানা সেট করা হয়নি, তাই বড় কাজটা করতে পারছি না। " +
                "সেটিংসে সার্ভারের ঠিকানা বসিয়ে আবার বলুন।"
        }
        val decider = ServerDecisionMaker(
            settings,
            numberedProvider = { screenSource.numbered() },
            screenSizeProvider = {
                val metrics = appContext.resources.displayMetrics
                metrics.widthPixels to metrics.heightPixels
            },
        )
        // Prottek dhap-e Bangla progress khobor pathai.
        val statusRunner = object : ActionRunner {
            override fun run(action: CoreAction): Boolean {
                onStatus("${safeDescription(action)}…")
                return runner.run(action)
            }
        }
        val loop = AgentLoop(
            screen = screenSource,
            runner = statusRunner,
            decider = decider,
            confirmer = object : Confirmer {
                override fun confirm(action: CoreAction): Boolean = askConfirmer(action)
            },
        )
        currentLoop = loop
        onStatus("বুঝেছি, কাজটা করছি…")
        try {
            return loop.run(task).messageBangla
        } finally {
            if (currentLoop === loop) currentLoop = null
        }
    }

    // ---- sahajjo ----

    private fun askConfirmer(action: CoreAction): Boolean = try {
        confirmer(action)
    } catch (e: Exception) {
        false
    }

    /** TypeText-er asol lekha status/message-e dekhai na. */
    private fun safeDescription(action: CoreAction): String =
        if (action is CoreAction.TypeText) "লেখা টাইপ করবো" else action.banglaDescription

    private fun loadStore(): RoutineStore = try {
        if (routineFile.exists()) RoutineStore.deserialize(routineFile.readText())
        else RoutineStore()
    } catch (e: Exception) {
        // File noshto hole khali store diye shuru; porer save-e file thik hobe.
        RoutineStore()
    }

    /** Store file-e rakhi: age temp file, tarpor bodli — ordhek lekha thakbe na. */
    private fun persist(): Boolean = try {
        val text = synchronized(store) { store.serialize() }
        val tmp = File(appContext.filesDir, "$ROUTINE_FILE_NAME.tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(routineFile)) {
            routineFile.writeText(text)
            tmp.delete()
        }
        true
    } catch (e: Exception) {
        false
    }

    private companion object {
        const val ROUTINE_FILE_NAME = "brokotha-routines.txt"
        const val ACCESSIBILITY_MESSAGE =
            "Accessibility on koro — সেটিংসে গিয়ে Voxa Accessibility " +
                "সার্ভিসটা চালু করুন, তারপর আবার বলুন।"

        // Parser-e nei bole execute()-e age dhora hoy (Bangla + Roman).
        val SAVE_PHRASES = setOf(
            "রুটিন সেভ করো", "রুটিন সেভ", "সেভ করো",
            "routine save koro", "routine save", "save koro",
        )
        val CANCEL_PHRASES = setOf(
            "রুটিন বাতিল করো", "রুটিন বাতিল", "বাতিল করো",
            "routine batil koro", "routine batil", "batil koro",
        )
    }
}
