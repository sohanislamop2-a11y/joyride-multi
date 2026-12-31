package inc.`fun`.joyride.agent

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import inc.`fun`.joyride.MainActivity
import inc.`fun`.joyride.R
import inc.`fun`.joyride.skydive.SessionPeer
import inc.`fun`.joyride.skydive.SkydiveForeground
import inc.`fun`.joyride.skydive.SkydiveWindows
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

/** Drives a session with a model reached by API key. Touches go through the same guarded gestures as Skydive. */
internal class AgentPeer(
    private val owner: SkydiveForeground, private val ax: SkydiveWindows, private val task: String,
    private val permission: Intent, @Volatile private var size: Pair<Int, Int>, private val plan: LlmPlan,
) : SessionPeer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val settings = JoySettings(owner.applicationContext)
    @Volatile private var lastLook: Look? = null
    private val router = LlmRouter(plan, LlmSettings(owner.applicationContext), open = { config ->
        openRunner(owner.applicationContext, config, patient = !plan.autoSwitch)
    }, models = { LlmClient(it, retries = 0).models() }, switched = { from, to, why ->
        if (why != null) scope.launch { phone.caption(switchCaption(from, to, why)) }
    })
    private val voice = task.isEmpty()
    private val speech = AgentVoice(owner.applicationContext, plan.main.speak)
    private val recording = MutableStateFlow(false)
    private val phone = Phone()
    // Phase 4 routines: taught once, replayed on-device with no AI/API call.
    private val routineStore = RoutineStore(owner.applicationContext)
    @Volatile private var teaching = false
    @Volatile private var teachName: String? = null
    private val teachSteps = mutableListOf<RoutineStep>()
    @Volatile private var pendingRoutine: Routine? = null
    @Volatile private var pendingIndex = 0
    @Volatile private var pendingSafetyApproved = false
    @Volatile private var pendingSafetySignature: String? = null
    @Volatile private var replaying = false
    private val loop = AgentLoop(phone, onFailure = { reason ->
        val pkg = lastLook?.app.orEmpty()
        settings.saveLesson(pkg, reason)
    }, onAction = { action, look -> recordAction(action, look) },
        onProgress = { taskText, step ->
            // Phase 5 resume: progress save, limit/steps seshe "চালাও" bolle continue.
            settings.resumeTask = taskText; settings.resumeSteps = step
            settings.resumeAt = System.currentTimeMillis()
        }) { messages ->
        // The call blocks. close() cancels it, so ending a session never waits for a reply.
        withContext(Dispatchers.IO) {
            val extra = settings.contextFor(lastLook?.app.orEmpty())
            val answer = router.complete({ AgentLoop.system(AgentLoop.usesGrid(it.model), extra) }, messages)
            Reply(answer.text, AgentLoop.usesGrid(answer.config.model))
        }
    }
    @Volatile private var grabber: ScreenGrabber? = null
    @Volatile private var closed = false

    private suspend fun <T> main(body: suspend () -> T): T = withContext(Dispatchers.Main) { body() }

    private suspend fun finish(reason: String?, pill: Boolean = false) = main {
        if (!closed) owner.end(reason?.take(200), timedOut = pill)
    }

    override fun start() {
        scope.launch {
            try {
                grabber = ScreenGrabber(owner, permission, size) {
                    scope.launch { finish(null) }
                }
                if (closed) { grabber?.close(); return@launch }
                grabber?.resize(size) // The phone may have rotated during startup.
                main { if (!closed) owner.connected(voice) }
                if (voice) converse() else once()
            } catch (e: CancellationException) { throw e }
            catch (e: LlmException) { finish(e.message) }
            catch (e: AgentVoice.Unavailable) { finish(e.message) }
            catch (e: Exception) {
                // The class name is enough to debug with. A message could hold screen text.
                Log.w("Joyride", "Agent failed: " + e.javaClass.simpleName)
                finish("Something went wrong. Try again.")
            }
        }
    }

    /** Fast path: local commands run on-device in <1s, no AI call. Null = use the AI loop. */
    private suspend fun tryLocal(words: String): String? {
        if (loop.hasPendingSafety()) return null
        val command = LocalCommands.parse(words) ?: return null
        val started = SystemClock.uptimeMillis()
        val result = LocalExecutor.run(owner, ax, command) { name -> phone.openApp(name) }
        if (result != null) {
            Log.i("Joyride", "Local command in ${SystemClock.uptimeMillis() - started}ms")
            phone.caption(result)
            if (teaching && !replaying) addTeachStep(RoutineStep.Local(words), dedupe = true)
        }
        return result
    }

    // ---- Phase 4: routines (teach once, replay without AI/API) ----

    private fun addTeachStep(step: RoutineStep, dedupe: Boolean = false) {
        synchronized(teachSteps) {
            if (teachSteps.size >= 60) return
            if (dedupe && teachSteps.lastOrNull()?.let { stepKey(it) == stepKey(step) } == true) return
            teachSteps.add(step)
        }
    }

    private fun stepKey(step: RoutineStep): String = when (step) {
        is RoutineStep.Local -> "local:" + step.phrase.trim().lowercase()
        is RoutineStep.Tap -> "tap:${step.app}:${step.label.lowercase()}:${step.long}"
        is RoutineStep.Type -> "type:${step.app}:${step.label.lowercase()}:${step.text}:${step.clear}"
        is RoutineStep.Scroll -> "scroll:${step.app}:${step.direction}"
        is RoutineStep.Global -> "global:${step.name}"
        is RoutineStep.OpenApp -> "open:" + step.name.lowercase()
        is RoutineStep.Wait -> "wait:${step.seconds}"
        is RoutineStep.Key -> "key:${step.key}"
    }

    /** Records one successful AI-loop action while teaching. Blind/password/submit actions are never recorded. */
    private fun recordAction(action: AgentAction, look: Look) {
        if (!teaching || replaying) return
        val step: RoutineStep = when (action) {
            is AgentAction.Tap -> {
                val id = action.at.element ?: return // Bare coordinate: no label to find again on replay.
                val item = SafetyGate.items(look.listing).firstOrNull { it.id == id } ?: return
                if (item.label.isBlank() || item.role == "password field") return
                RoutineStep.Tap(item.label, look.app, action.long)
            }
            is AgentAction.Type -> {
                if (action.submit) return // Enter can send; never replay a send blindly.
                val item = action.at?.element?.let { id ->
                    SafetyGate.items(look.listing).firstOrNull { it.id == id }
                }
                if (item?.role == "password field") return
                RoutineStep.Type(action.text, item?.label.orEmpty(), look.app, action.clear)
            }
            is AgentAction.Scroll -> RoutineStep.Scroll(action.direction, look.app)
            is AgentAction.Global -> RoutineStep.Global(action.name)
            is AgentAction.OpenApp -> RoutineStep.OpenApp(action.name)
            is AgentAction.Wait -> RoutineStep.Wait(action.seconds)
            is AgentAction.Key -> {
                if (action.key == "enter") return // Enter can send/submit.
                RoutineStep.Key(action.key)
            }
            is AgentAction.Swipe, is AgentAction.MultiTouch, is AgentAction.Say,
            is AgentAction.Ask, is AgentAction.Done -> return
        }
        addTeachStep(step)
    }

    private fun clearPending() {
        pendingRoutine = null
        pendingIndex = 0
        pendingSafetyApproved = false
        pendingSafetySignature = null
    }

    private fun clearTeach() {
        teaching = false
        teachName = null
        synchronized(teachSteps) { teachSteps.clear() }
    }

    /**
     * Routine commands and paused-replay answers, before local/AI handling.
     * Null = not a routine command, fall through. A pending AI-loop safety
     * question always wins, so its yes/no is never hijacked here.
     */
    private suspend fun tryRoutine(words: String): String? {
        if (loop.hasPendingSafety()) return null
        pendingRoutine?.let { routine ->
            val low = words.trim().lowercase().trim('.', '!', ' ')
            val resume = SafetyGate.isYes(words) || low in setOf(
                "chalao", "continue", "abar", "abar chalao", "resume",
                "চালাও", "আবার", "আবার চালাও", "চালিয়ে যাও",
            ) || low.startsWith("chalao ") || low.startsWith("continue ") || low.startsWith("abar ")
            if (resume) {
                val index = pendingIndex
                // The one-time safety signature is only spent on a safety pause;
                // a screen-mismatch retry starts unapproved and re-checks.
                val approved = if (pendingSafetyApproved) pendingSafetySignature else null
                clearPending()
                return replayRoutine(routine, index, approved)
            }
            if (SafetyGate.isNo(words) || low in setOf("থামাও", "বন্ধ", "বন্ধ করো", "থাক", "বাদ দাও")) {
                clearPending()
                return "ঠিক আছে, রুটিনটা এখানেই থামিয়ে দিলাম।"
            }
            // Anything else is a new instruction; the paused routine stays for a later yes.
        }
        val command = RoutineCommands.parse(words) ?: return null
        return when (command) {
            is RoutineCommand.StartTeach -> {
                val wasTeaching = teaching
                clearTeach()
                teaching = true
                teachName = command.name?.trim()?.ifBlank { null }
                val named = teachName?.let { "‘$it’ " }.orEmpty()
                (if (wasTeaching) "আগের শেখাটা বাদ দিয়ে নতুন করে শুরু করলাম। " else "") +
                    "ঠিক আছে, ${named}রুটিন শেখা শুরু করলাম। এখন একটা একটা করে কাজ বলুন, " +
                    "আমি করে করে মনে রাখব। সব শেষ হলে বলুন ‘রুটিন সেভ করো’" +
                    if (teachName == null) ", সঙ্গে রুটিনের নামটাও বলবেন।" else "।"
            }
            is RoutineCommand.SaveTeach -> {
                if (!teaching) {
                    "আগে রুটিন শেখাতে হবে। ‘রুটিন শেখাও’ বলে কাজগুলো একটা একটা করে বলুন, তারপর সেভ বলুন।"
                } else {
                    val steps = synchronized(teachSteps) { teachSteps.toList() }
                    val name = command.name?.trim()?.ifBlank { null } ?: teachName
                    when {
                        steps.isEmpty() ->
                            "এখনো কোনো কাজ শেখা হয়নি, তাই সেভ করলাম না। আগে কাজ বলুন, তারপর সেভ বলুন।"
                        name == null ->
                            "রুটিনের নামটা বলুন। যেমন: ‘রুটিন সেভ করো সকালের কাজ’।"
                        else -> {
                            val key = RoutineCommands.normalizeName(name).ifBlank { name }
                            if (routineStore.save(Routine(key, steps, System.currentTimeMillis()))) {
                                clearTeach()
                                "সেভ হয়ে গেছে। ‘$name’ রুটিনে ${steps.size}টা ধাপ আছে। " +
                                    "এখন ‘$name’ রুটিন চালাতে বললেই আমি নিজে করে দেব, এতে কোনো API খরচ হবে না।"
                            } else "রুটিনটা সেভ করতে পারলাম না। আবার চেষ্টা করুন।"
                        }
                    }
                }
            }
            RoutineCommand.CancelTeach -> {
                if (teaching) {
                    clearTeach()
                    "ঠিক আছে, রুটিন শেখা বাতিল করলাম।"
                } else "এখন কোনো রুটিন শেখা চলছে না।"
            }
            RoutineCommand.List -> {
                val all = routineStore.all()
                if (all.isEmpty()) {
                    "এখনো কোনো রুটিন সেভ করা নেই। ‘রুটিন শেখাও’ বলে নতুন রুটিন শেখাতে পারেন।"
                } else {
                    "আপনার রুটিনগুলো: " +
                        all.joinToString("; ") { "‘${it.name}’ (${it.steps.size} ধাপ)" } + "।"
                }
            }
            is RoutineCommand.Delete -> {
                val key = RoutineCommands.normalizeName(command.name).ifBlank { command.name }
                if (routineStore.delete(key)) {
                    if (pendingRoutine?.name == key) clearPending()
                    "‘${command.name}’ রুটিন মুছে ফেললাম।"
                } else "‘${command.name}’ নামে কোনো রুটিন পেলাম না। রুটিনের তালিকা দেখতে বলুন।"
            }
            is RoutineCommand.Run -> {
                val key = RoutineCommands.normalizeName(command.name).ifBlank { command.name }
                val routine = routineStore.get(key)
                if (routine == null) {
                    "‘${command.name}’ নামে কোনো রুটিন পেলাম না। কোন রুটিন আছে জানতে ‘রুটিনের তালিকা’ বলুন।"
                } else replayRoutine(routine, 0, null)
            }
        }
    }

    private sealed class StepOutcome {
        object Ok : StepOutcome()
        /** Paused at this step; [safetySignature] set only for a safety confirmation. */
        class Pause(val reply: String, val safetySignature: String? = null) : StepOutcome()
        class Stop(val reply: String) : StepOutcome()
    }

    private fun pauseReply(what: String) =
        "$what স্ক্রিন ঠিক করে ‘হ্যাঁ’ বা ‘চালাও’ বললে এখান থেকেই আবার শুরু করব। ‘না’ বললে থামিয়ে দেব।"

    private fun safetyReply(verdict: SafetyGate.Verdict) =
        "সাবধান, পরের ধাপটা গুরুত্বপূর্ণ: ${verdict.reason}। এতে পাঠানো, পেমেন্ট বা মোছার মতো কাজ হতে পারে। " +
            "নিশ্চিত হলে ‘হ্যাঁ’ বলুন, না হলে ‘না’ বলুন।"

    /** Replays a routine step by step on-device. No model, no API call. */
    private suspend fun replayRoutine(routine: Routine, startIndex: Int, approvedSafety: String?): String {
        clearPending()
        replaying = true
        try {
            var approved = approvedSafety
            var index = startIndex
            while (index < routine.steps.size) {
                phone.caption("Routine ${routine.name}: step ${index + 1}/${routine.steps.size}")
                val outcome = executeRoutineStep(routine.steps[index], approved)
                approved = null // One-time approval is spent on the resumed step only.
                when (outcome) {
                    StepOutcome.Ok -> index++
                    is StepOutcome.Pause -> {
                        pendingRoutine = routine
                        pendingIndex = index
                        pendingSafetyApproved = outcome.safetySignature != null
                        pendingSafetySignature = outcome.safetySignature
                        return outcome.reply
                    }
                    is StepOutcome.Stop -> {
                        clearPending()
                        return outcome.reply
                    }
                }
            }
            clearPending()
            return "হয়ে গেছে। ‘${routine.name}’ রুটিনের ${routine.steps.size}টা ধাপই শেষ করলাম। এতে কোনো API খরচ হয়নি।"
        } finally {
            replaying = false
        }
    }

    private suspend fun executeRoutineStep(step: RoutineStep, approved: String?): StepOutcome = when (step) {
        is RoutineStep.Local -> {
            val command = LocalCommands.parse(step.phrase)
            val result = command?.let { LocalExecutor.run(owner, ax, it) { name -> phone.openApp(name) } }
            if (result == null) {
                StepOutcome.Pause(pauseReply("‘${step.phrase}’ কাজটা এখন মিলল না।"))
            } else {
                phone.caption(result)
                StepOutcome.Ok
            }
        }
        is RoutineStep.OpenApp -> {
            val problem = phone.openApp(step.name)
            if (problem != null) StepOutcome.Pause(pauseReply("‘${step.name}’ অ্যাপটা খুলতে পারলাম না।"))
            else {
                delay(900)
                StepOutcome.Ok
            }
        }
        is RoutineStep.Wait -> {
            delay(step.seconds.coerceIn(0, 30) * 1000L)
            StepOutcome.Ok
        }
        is RoutineStep.Global -> {
            val look = phone.look()
            when {
                look == null -> StepOutcome.Pause(pauseReply("এই স্ক্রিনটা এখন আমি ব্যবহার করতে পারছি না।"))
                phone.act(AgentAction.Global(step.name), look) != null ->
                    StepOutcome.Pause(pauseReply("ওই বাটনটা কাজ করল না।"))
                else -> StepOutcome.Ok
            }
        }
        is RoutineStep.Scroll -> {
            val look = phone.look()
            when {
                look == null -> StepOutcome.Pause(pauseReply("এই স্ক্রিনটা এখন আমি ব্যবহার করতে পারছি না।"))
                step.app.isNotBlank() && look.app != step.app ->
                    StepOutcome.Pause(pauseReply("এখন অন্য অ্যাপ খোলা আছে, তাই স্ক্রল করলাম না।"))
                phone.act(AgentAction.Scroll(step.direction, null), look) != null ->
                    StepOutcome.Pause(pauseReply("স্ক্রলটা হলো না।"))
                else -> StepOutcome.Ok
            }
        }
        is RoutineStep.Key -> {
            val look = phone.look()
            if (look == null) {
                StepOutcome.Pause(pauseReply("এই স্ক্রিনটা এখন আমি ব্যবহার করতে পারছি না।"))
            } else {
                val action = AgentAction.Key(step.key)
                val verdict = SafetyGate.check(action, look.listing, approved)
                when (verdict.kind) {
                    SafetyGate.Verdict.Kind.BLOCK -> StepOutcome.Stop(
                        "পাসওয়ার্ডের জায়গায় আমি কাজ করব না, তাই রুটিন থামালাম। ওই অংশটা নিজে করে আবার রুটিন চালান।"
                    )
                    SafetyGate.Verdict.Kind.CONFIRM ->
                        StepOutcome.Pause(safetyReply(verdict), verdict.signature)
                    SafetyGate.Verdict.Kind.ALLOW ->
                        if (phone.act(action, look) != null) {
                            StepOutcome.Pause(pauseReply("কি-টা কাজ করল না।"))
                        } else StepOutcome.Ok
                }
            }
        }
        is RoutineStep.Tap -> {
            val look = phone.look()
            when {
                look == null -> StepOutcome.Pause(pauseReply("এই স্ক্রিনটা এখন আমি ব্যবহার করতে পারছি না।"))
                step.app.isNotBlank() && look.app != step.app ->
                    StepOutcome.Pause(pauseReply("এখন অন্য অ্যাপ খোলা আছে, তাই চাপ দিলাম না।"))
                else -> {
                    val item = RoutineMatcher.findItem(look.listing, step.label)
                    if (item == null) {
                        // Never blind-tap a remembered position; the button must be seen again.
                        StepOutcome.Pause(pauseReply("স্ক্রিনে ‘${step.label}’ বাটনটা পেলাম না।"))
                    } else {
                        val action = AgentAction.Tap(Spot(item.id, item.x, item.y), step.long)
                        val verdict = SafetyGate.check(action, look.listing, approved)
                        when (verdict.kind) {
                            SafetyGate.Verdict.Kind.BLOCK -> StepOutcome.Stop(
                                "পাসওয়ার্ডের জায়গায় আমি চাপ দেব না, তাই রুটিন থামালাম। ওই অংশটা নিজে করে আবার রুটিন চালান।"
                            )
                            SafetyGate.Verdict.Kind.CONFIRM ->
                                StepOutcome.Pause(safetyReply(verdict), verdict.signature)
                            SafetyGate.Verdict.Kind.ALLOW ->
                                if (phone.act(action, look) != null) {
                                    StepOutcome.Pause(pauseReply("‘${step.label}’ বাটনে চাপটা হলো না।"))
                                } else StepOutcome.Ok
                        }
                    }
                }
            }
        }
        is RoutineStep.Type -> {
            val look = phone.look()
            when {
                look == null -> StepOutcome.Pause(pauseReply("এই স্ক্রিনটা এখন আমি ব্যবহার করতে পারছি না।"))
                step.app.isNotBlank() && look.app != step.app ->
                    StepOutcome.Pause(pauseReply("এখন অন্য অ্যাপ খোলা আছে, তাই লিখলাম না।"))
                else -> {
                    val item = if (step.label.isBlank()) null
                        else RoutineMatcher.findItem(look.listing, step.label)
                    if (step.label.isNotBlank() && item == null) {
                        StepOutcome.Pause(pauseReply("স্ক্রিনে ‘${step.label}’ লেখার জায়গাটা পেলাম না।"))
                    } else {
                        // submit stays false: a routine never sends on its own.
                        val action = AgentAction.Type(
                            step.text, item?.let { Spot(it.id, it.x, it.y) }, step.clear, false,
                        )
                        val verdict = SafetyGate.check(action, look.listing, approved)
                        when (verdict.kind) {
                            SafetyGate.Verdict.Kind.BLOCK -> StepOutcome.Stop(
                                "পাসওয়ার্ডের জায়গায় আমি লিখব না, তাই রুটিন থামালাম। ওই অংশটা নিজে করে আবার রুটিন চালান।"
                            )
                            SafetyGate.Verdict.Kind.CONFIRM ->
                                StepOutcome.Pause(safetyReply(verdict), verdict.signature)
                            SafetyGate.Verdict.Kind.ALLOW ->
                                if (phone.act(action, look) != null) {
                                    StepOutcome.Pause(pauseReply("লেখাটা বসাতে পারলাম না।"))
                                } else StepOutcome.Ok
                        }
                    }
                }
            }
        }
    }

    private suspend fun speak(text: String) {
        val spoken = main { speech.say(text) }
        if (!spoken) speech.banglaTtsMessage?.let { phone.caption("$text\n$it") }
    }

    /** Phase 5 resume: "চালাও" bolle save kora kaj continue; limit seshe progress save thake. */
    private suspend fun runLoop(words: String): Outcome {
        // Claude Code review fix: stale resume (24h+) expire, khali resume-e friendly uttor.
        if (settings.resumeTask.isNotBlank() && settings.resumeAt > 0 &&
            System.currentTimeMillis() - settings.resumeAt > 24L * 60 * 60 * 1000) settings.clearResume()
        if (Phase5.isContinuePhrase(words) && settings.resumeTask.isBlank() && !loop.hasPendingSafety())
            return Outcome.Done("Save kora kaj nai, Boss. Notun kaj bolun.", true)
        val effective = if (Phase5.isContinuePhrase(words) && settings.resumeTask.isNotBlank())
            "Continue the saved task from where it stopped (already done about " +
                settings.resumeSteps + " steps; do not repeat finished steps, judge by the screen): " +
                settings.resumeTask else words
        return try {
            val outcome = loop.run(effective)
            if (outcome is Outcome.Done && outcome.success) settings.clearResume()
            outcome
        } catch (e: LlmException) {
            Outcome.Failed("AI limit sesh. Progress save ache (${settings.resumeSteps} step). " +
                "Pore 'চালাও' bollei continue hobe.")
        }
    }

    private suspend fun once() {
        tryRoutine(task)?.let { text ->
            phone.caption(text)
            speak(text)
            finish(text, pill = true)
            return
        }
        tryLocal(task)?.let { text ->
            speak(text)
            finish(text, pill = true)
            return
        }
        val outcome = runLoop(task)
        val text = if (outcome is Outcome.Question) owner.getString(R.string.typed_question, outcome.text) else outcome.text
        phone.caption(text)
        speak(text)
        finish(text, pill = true)
    }

    private suspend fun converse() {
        var silent = 0
        while (true) {
            recording.first { it }
            if (silent == 0) phone.caption(owner.getString(R.string.listening_caption))
            val said = main { if (recording.value) speech.listen() else null }
            if (said == null) {
                // Being muted is a choice, not silence.
                if (recording.value && ++silent >= MAX_SILENCE) return finish(owner.getString(R.string.silence_ended))
                continue
            }
            silent = 0
            if (said.lowercase().trim('.', '!', ' ') in stopWords) return finish(null)
            phone.caption("“$said”")
            main { if (!closed) MainActivity.update(owner.getString(R.string.working)) }
            val routine = tryRoutine(said)
            val local = if (routine == null) tryLocal(said) else null
            val outcome = when {
                routine != null -> Outcome.Done(routine, true)
                local != null -> Outcome.Done(local, true)
                else -> runLoop(said)
            }
            phone.caption(outcome.text)
            main {
                speak(outcome.text)
                if (!closed) MainActivity.update(owner.getString(
                    if (recording.value) R.string.listening else R.string.microphone_muted))
            }
        }
    }

    // Every action already rechecks the window. There is no queued input to discard.
    override fun interrupt() {}

    override fun steer(text: String) = loop.steer(text)

    override suspend fun askVision(prompt: String): String = withContext(Dispatchers.IO) {
        val messages = listOf(Message(Role.USER, prompt.take(8000), lastLook?.image))
        val extra = settings.contextFor(lastLook?.app.orEmpty())
        router.complete({ AgentLoop.system(AgentLoop.usesGrid(it.model), extra) }, messages).text
    }

    /** Runs parallel text-only sub-agents against fast non-vision models in the saved pool. */
    override suspend fun askTextParallel(prompts: List<String>): String = withContext(Dispatchers.IO) {
        if (prompts.isEmpty()) return@withContext "[]"
        val textConfigs = plan.configs.filter {
            !it.vision || settings.capability(it.provider.id, it.model) == "text"
        }
        val pool = textConfigs.ifEmpty { listOf(plan.main) }
        val answers = coroutineScope {
            prompts.take(8).mapIndexed { index, prompt ->
                async {
                    val cfg = pool[index % pool.size]
                    val runner = openRunner(owner.applicationContext, cfg, patient = false)
                    try {
                        runner.complete("Answer briefly and directly, with no JSON or preamble.",
                            listOf(Message(Role.USER, prompt.take(8000))))
                    } catch (e: Exception) {
                        "Error: ${e.message ?: e.javaClass.simpleName}"
                    } finally {
                        runner.cancel()
                    }
                }
            }.awaitAll()
        }
        JSONArray(answers).toString()
    }

    override fun setRecording(enabled: Boolean, applied: () -> Unit) {
        recording.value = enabled
        if (!enabled) speech.stopListening()
        applied()
    }

    override fun resize(next: Pair<Int, Int>) {
        size = next
        scope.launch { runCatching { grabber?.resize(next) } }
    }

    override fun close() {
        closed = true
        scope.cancel()
        speech.close()
        Thread({
            router.close()
            grabber?.close()
        }, "Joyride-agent-close").start()
    }

    private fun switchCaption(from: LlmConfig, to: LlmConfig, why: Failure): String {
        val reason = owner.getString(when (why) {
            Failure.LIMIT -> R.string.switched_limit
            Failure.CREDIT -> R.string.switched_credit
            Failure.AUTH -> R.string.switched_key
            else -> R.string.switched_other
        }, from.model)
        val next = if (from.provider == to.provider) to.model else "${to.provider.shortLabel}, ${to.model}"
        return owner.getString(R.string.switched_to, reason, next)
    }

    private class Seen(val scene: SkydiveForeground.Scene, val nodes: Map<Int, AccessibilityNodeInfo>)

    private inner class Phone : AgentPhone {
        override suspend fun look(): Look? {
            val started = SystemClock.uptimeMillis()
            val until = started + 6_000
            while (true) {
                val before = main { if (closed) null else owner.scene() }
                if (before == null) {
                    // No window has focus for a moment while one app replaces another.
                    if (closed || SystemClock.uptimeMillis() - started > 2_500) return null
                    delay(120)
                    continue
                }
                val picture = size
                // Text-first (fast + low data): read the screen text, and only
                // take a screenshot when the listing is too poor to act on.
                val screen = main { owner.bounds }
                val text = withContext(Dispatchers.IO) {
                    val window = ax.windows.firstOrNull { it.id == before.window }
                    ScreenText.read(window?.root, screen, picture.first, picture.second)
                }
                // Phase 5 low data: text-only default; screenshot sudhu Boss Settings-e on korle.
                val sees = router.vision && settings.screenshotEnabled && text.nodes.size < 4
                val shot = if (sees) capture() else null
                val seen = main {
                    val after = if (closed) null else owner.scene()
                    val same = after != null && after.window == before.window && after.app == before.app && picture == size &&
                        (shot == null || (shot.width == picture.first && shot.height == picture.second))
                    // Registers the picture size that dispatch() measures coordinates against.
                    if (same && owner.frame(after.generation, SystemClock.elapsedRealtime(), picture.first, picture.second))
                        Seen(after, text.nodes) else null
                }
                val late = SystemClock.uptimeMillis() > until
                if (seen != null && (shot != null || !sees || late)) {
                    val look = Look(seen.scene.app, picture.first, picture.second, text.nodes.keys, text.listing, shot?.jpeg, seen)
                    lastLook = look
                    return look
                }
                if (late) return null
                delay(300)
            }
        }

        private suspend fun capture(): ScreenGrabber.Shot? {
            main { owner.hideCaption(true) }
            try {
                delay(40) // Let one clean frame through.
                return withContext(Dispatchers.IO) { grabber?.shot() }
            } finally {
                withContext(NonCancellable + Dispatchers.Main) { owner.hideCaption(false) }
            }
        }

        override suspend fun caption(text: String) = main { if (!closed && text.isNotBlank()) owner.caption(text) }

        override suspend fun act(action: AgentAction, look: Look): String? {
            val seen = look.handle as Seen
            val problem = when (action) {
                is AgentAction.Tap -> tap(action.at, action.long, look, seen)
                is AgentAction.Type -> type(action, look, seen)
                is AgentAction.Key -> if (send("press_key", JSONObject().put("key", action.key), seen, keyboard = false)) null
                    else "No text field accepted that key. Tap the button on the screen or keyboard instead."
                is AgentAction.Scroll -> scroll(action, look, seen)
                is AgentAction.Swipe -> if (drag(action.x, action.y, action.toX, action.toY, seen)) null else MOVED
                is AgentAction.Global -> global(action.name)
                is AgentAction.OpenApp -> open(action.name)
                is AgentAction.MultiTouch -> if (send("multi_touch", JSONObject(action.strokesJson), seen,
                    keyboard = false)) null else "The multi-cursor request was rejected."
                else -> null
            }
            delay(if (action is AgentAction.OpenApp) 900L else 350L)
            return problem
        }

        /** Same window, app and layout as in the picture. Unrelated focus changes are harmless. */
        private fun current(seen: Seen, keyboard: Boolean): Long? {
            val now = owner.scene() ?: return null
            val then = seen.scene
            if (now.window != then.window || now.app != then.app) return null
            if (keyboard && (now.keyboard != then.keyboard || now.touches != then.touches)) return null
            return now.generation
        }

        private suspend fun send(method: String, params: JSONObject, seen: Seen, keyboard: Boolean): Boolean = main {
            val done = CompletableDeferred<Boolean>()
            val generation = if (closed) null else current(seen, keyboard)
            if (generation == null) false else {
                owner.dispatch(method, params.put("input_window", generation)) { done.complete(it) }
                withTimeoutOrNull(5_000) { done.await() } ?: false
            }
        }

        /** Where the element is now. A list can move while the model thinks. */
        private suspend fun locate(id: Int, look: Look, seen: Seen): Rect? = withContext(Dispatchers.IO) {
            val node = seen.nodes[id] ?: return@withContext null
            if (!node.refresh() || !node.isVisibleToUser) return@withContext null
            val screen = main { owner.bounds }
            val box = Rect().also(node::getBoundsInScreen)
            if (!box.intersect(screen)) return@withContext null
            val sx = look.width.toFloat() / screen.width()
            val sy = look.height.toFloat() / screen.height()
            Rect((box.left * sx).toInt(), (box.top * sy).toInt(), (box.right * sx).toInt(), (box.bottom * sy).toInt())
        }

        private suspend fun tap(at: Spot, long: Boolean, look: Look, seen: Seen): String? {
            val box = at.element?.let { locate(it, look, seen) ?: return MOVED }
            val x = (box?.centerX() ?: at.x).coerceIn(0, look.width - 1)
            val y = (box?.centerY() ?: at.y).coerceIn(0, look.height - 1)
            val params = JSONObject().put("x", x).put("y", y).put("mouse_button", if (long) "right" else "left")
            // A live element is already verified. A bare point is only as good as the picture.
            return if (send("click", params, seen, keyboard = box == null)) null else MOVED
        }

        private suspend fun type(action: AgentAction.Type, look: Look, seen: Seen): String? {
            if (action.at != null) {
                tap(action.at, false, look, seen)?.let { return it }
                withTimeoutOrNull(2_000) { while (!editing()) delay(100) }
            }
            if (!editing()) return "No editable text field is focused. Tap the text field first. Password fields are off limits."
            // Search boxes often open a second window of the same app. Type there.
            val now = main { owner.scene() }?.takeIf { it.app == seen.scene.app } ?: return MOVED
            val field = Seen(now, emptyMap())
            val typed = send("type_text", JSONObject().put("text", action.text).put("replace", action.clear), field, keyboard = false)
            if (!typed) return "The field didn't accept the text."
            if (!action.submit) return null
            delay(300)
            return if (send("press_key", JSONObject().put("key", "enter"), field, keyboard = false)) null
                else "The text was typed, but Enter isn't available here. Tap the search, send or keyboard action button."
        }

        private suspend fun editing() = withContext(Dispatchers.IO) {
            val field = ax.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            field != null && field.isEditable && !field.isPassword
        } || main { owner.scene() != null && ax.hasTextInput }

        private suspend fun scroll(action: AgentAction.Scroll, look: Look, seen: Seen): String? {
            val whole = Rect(0, look.height / 6, look.width, look.height * 5 / 6)
            val area = if (action.element == null) whole else locate(action.element, look, seen) ?: return MOVED
            val dx = area.width() * 3 / 10
            val dy = area.height() * 3 / 10
            val x = area.centerX().coerceIn(1, look.width - 2)
            val y = area.centerY().coerceIn(1, look.height - 2)
            // The finger moves against the direction the content is read in.
            val ok = when (action.direction) {
                "down" -> drag(x, y + dy, x, y - dy, seen)
                "up" -> drag(x, y - dy, x, y + dy, seen)
                "right" -> drag(x + dx, y, x - dx, y, seen)
                else -> drag(x - dx, y, x + dx, y, seen)
            }
            return if (ok) null else MOVED
        }

        private suspend fun drag(x: Int, y: Int, toX: Int, toY: Int, seen: Seen) = send("drag",
            JSONObject().put("from_x", x).put("from_y", y).put("to_x", toX).put("to_y", toY), seen, keyboard = false)

        private suspend fun global(name: String): String? = main {
            val id = when (name) {
                "back" -> AccessibilityService.GLOBAL_ACTION_BACK
                "home" -> AccessibilityService.GLOBAL_ACTION_HOME
                "recents" -> AccessibilityService.GLOBAL_ACTION_RECENTS
                "notifications" -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
                else -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
            }
            if (!closed && ax.performGlobalAction(id)) null else "Android refused that button."
        }

        /** Local-command fast path reuses the same cached app opening. */
        suspend fun openApp(name: String): String? = open(name)

        private suspend fun open(name: String): String? = withContext(Dispatchers.IO) {
            val packages = owner.packageManager
            val apps = appCache(packages).filter { it.second != owner.packageName }
            val match = AppNames.pick(name, apps)
                ?: return@withContext "No app is called \"$name\". Installed apps: " +
                    apps.map { it.first }.sorted().take(80).joinToString()
            val start = packages.getLaunchIntentForPackage(match) ?: return@withContext "That app can't be opened."
            main {
                if (closed) return@main null
                try {
                    ax.startActivity(start.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    null
                } catch (_: RuntimeException) { "That app can't be opened." }
            }
        }
    }

    private companion object {
        const val MAX_SILENCE = 12
        const val MOVED = "The screen changed before the touch. Look at the new screen."
        val stopWords = setOf("stop", "stop joyride", "end session", "goodbye", "good bye", "bye", "exit")

        // Cache: launcher app list is slow to query; reuse for 5 minutes.
        @Volatile private var cachedApps: List<Pair<String, String>> = emptyList()
        @Volatile private var cachedAt = 0L

        fun appCache(packages: android.content.pm.PackageManager): List<Pair<String, String>> {
            val now = SystemClock.uptimeMillis()
            if (cachedApps.isNotEmpty() && now - cachedAt < 300_000) return cachedApps
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = packages.queryIntentActivities(launcher, 0)
                .map { it.loadLabel(packages).toString() to it.activityInfo.packageName }
                .distinctBy { it.second }
            cachedApps = apps
            cachedAt = now
            return apps
        }
    }
}

internal fun openRunner(context: Context, config: LlmConfig, patient: Boolean): Runner =
    if (config.provider == LlmProvider.ON_PHONE) OnPhoneEngine(context, config)
    else LlmClient(config, retries = if (patient) 3 else 1, patient = patient)

internal object AppNames {
    /** Exact name, then prefix, then any part. Shorter names win, so "Chrome" beats "Chrome Beta". */
    fun pick(wanted: String, apps: List<Pair<String, String>>): String? {
        val name = simple(wanted)
        if (name.isEmpty()) return null
        apps.firstOrNull { it.second.equals(wanted.trim(), true) }?.let { return it.second }
        val order = apps.sortedBy { it.first.length }
        for (test in listOf<(String) -> Boolean>({ it == name }, { it.startsWith(name) }, { name in it },
            { it.length >= 4 && it in name })) order.firstOrNull { test(simple(it.first)) }?.let { return it.second }
        return null
    }

    private fun simple(value: String) = value.lowercase().removeSuffix(" app").filter { it.isLetterOrDigit() }
}
