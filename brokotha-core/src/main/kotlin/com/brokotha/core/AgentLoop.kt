package com.brokotha.core

// BroKotha agent loop: screen poro, decision nao, safety check kore kaj koro.
// Pure Kotlin, Android ba coroutine nai — blocking interface, tai unit test shohoj.
// Clean-room: nijer design, nijer comment, karo code copy na.

/** Bortoman screen-er gachh (tree) dey; screen na thakle null. */
interface ScreenSource {
    fun read(): ScreenNode?
}

/** Ekta action asole phone-e chalai; kaj hole true, na hole false. */
interface ActionRunner {
    fun run(action: CoreAction): Boolean
}

/** Task, screen summary ar ager kajer history dekhe porer action bole. */
interface DecisionMaker {
    fun decide(task: String, screenSummary: String, history: List<String>): CoreAction
}

/** Bipodjonok kajer age user-er "ha" ney; ha hole true. */
interface Confirmer {
    fun confirm(action: CoreAction): Boolean
}

/** Loop kivabe shesh holo. */
enum class LoopOutcome {
    DONE,               // decider Stop boleche, kaj shesh
    STOPPED,            // baire theke requestStop() esheche
    BLOCKED,            // SafetyGate kajta atke diyeche
    NEEDS_CONFIRMATION, // user-er ha dorkar, kintu paoa jay ni
    NO_SCREEN,          // screen pora jay ni
    STEP_LIMIT,         // maxSteps shesh, kaj shesh hoy ni
    SCREEN_STUCK,       // kaj korleo screen bodlay ni bar bar
}

/** Loop-er fol: ki holo, koyta kaj cholche, history, ar Banglay khobor. */
data class LoopResult(
    val outcome: LoopOutcome,
    val stepsRun: Int,
    val history: List<String>,
    val messageBangla: String,
)

/**
 * Agent loop. Prottek step-e: screen poro -> summary banao -> decider-ke jiggasha
 * koro -> SafetyGate diye check koro -> kaj chalao -> screen bodleche kina dekho.
 *
 * [maxSteps] holo sorbochcho koyta action cholbe. [stuckLimit] holo porpor
 * koybar screen na bodlale loop theme jabe (Wait ei hisabe dhora hoy na).
 */
class AgentLoop(
    private val screen: ScreenSource,
    private val runner: ActionRunner,
    private val decider: DecisionMaker,
    private val confirmer: Confirmer? = null,
    private val maxSteps: Int = 60,
    private val stuckLimit: Int = 2,
) {
    init {
        require(maxSteps > 0) { "maxSteps positive hote hobe: $maxSteps" }
        require(stuckLimit > 0) { "stuckLimit positive hote hobe: $stuckLimit" }
    }

    /** Baire theke true kore dile loop porer step-er agei theme jabe. */
    @Volatile
    var stopRequested: Boolean = false

    /** Loop thamte bolo; cholti action shesh holei thambe. */
    fun requestStop() {
        stopRequested = true
    }

    /** [task] niye loop chalao, shesh hole fol ferot dao. */
    fun run(task: String): LoopResult {
        val history = mutableListOf<String>()
        var stepsRun = 0
        var stuckCount = 0

        // Fol bananor choto helper: history-r copy jay, bhitore bodlabe na.
        fun result(outcome: LoopOutcome, message: String) =
            LoopResult(outcome, stepsRun, history.toList(), message)

        while (stepsRun < maxSteps) {
            // Thamte bola hole notun step shuru korbo na.
            if (stopRequested) {
                return result(LoopOutcome.STOPPED, "ঠিক আছে, কাজ থামিয়ে দিলাম।")
            }

            // Screen na pele andaje kaj kora jabe na.
            val root = screen.read()
                ?: return result(LoopOutcome.NO_SCREEN, "স্ক্রিন পড়তে পারছি না, তাই কাজ থামালাম।")
            val fingerprintBefore = root.fingerprint()

            val action = decider.decide(task, ScreenSummary.build(root), history.toList())

            // Decider Stop bolle kaj shesh; Stop chalano hoy na, history-teo jay na.
            if (action is CoreAction.Stop) {
                val karon = action.reason?.takeIf { it.isNotBlank() }
                return result(
                    LoopOutcome.DONE,
                    if (karon == null) "কাজ শেষ।" else "কাজ শেষ: $karon",
                )
            }

            // Safety check: block hole theme jao, ha lagle user-ke jiggasha koro.
            when (SafetyGate.check(action, userConfirmed = false)) {
                SafetyDecision.BLOCK ->
                    return result(
                        LoopOutcome.BLOCKED,
                        "এই কাজটা নিরাপত্তার জন্য করতে পারবো না: ${action.banglaDescription}",
                    )
                SafetyDecision.NEED_CONFIRMATION -> {
                    val ha = confirmer?.confirm(action) ?: false
                    if (!ha) {
                        return result(
                            LoopOutcome.NEEDS_CONFIRMATION,
                            "আপনার অনুমতি দরকার: ${action.banglaDescription}",
                        )
                    }
                    // Ha paoar poreo abar check: gopon jinish ha bolleo hobe na.
                    if (SafetyGate.check(action, userConfirmed = true) == SafetyDecision.BLOCK) {
                        return result(
                            LoopOutcome.BLOCKED,
                            "এই কাজটা নিরাপত্তার জন্য করতে পারবো না: ${action.banglaDescription}",
                        )
                    }
                }
                SafetyDecision.ALLOW -> Unit
            }

            // Kaj chalao, history-te Bangla bornona rakho.
            runner.run(action)
            stepsRun++
            history += action.banglaDescription

            // Step check: kajer pore screen bodleche kina. Wait-e screen na
            // bodlano shavabik, tai Wait stuck hisabe dhori na, reset-o kori na.
            if (action !is CoreAction.Wait) {
                val after = screen.read()
                if (after != null) {
                    if (after.fingerprint() == fingerprintBefore) {
                        stuckCount++
                        if (stuckCount >= stuckLimit) {
                            return result(
                                LoopOutcome.SCREEN_STUCK,
                                "কাজ করলেও স্ক্রিন বদলাচ্ছে না, তাই থামলাম।",
                            )
                        }
                    } else {
                        stuckCount = 0
                    }
                }
                // after null hole porer step-e NO_SCREEN hobe, ekhane hisab na.
            }
        }

        return result(LoopOutcome.STEP_LIMIT, "অনেক চেষ্টা করলাম, কিন্তু কাজটা শেষ হলো না।")
    }
}
