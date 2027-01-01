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
    RUN_FAILED,         // kaj chalano jay ni bar bar / decider bhul koreche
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
    /** Porpor koybar kaj fail hole loop theme jabe; tar age decider onno poth pabe. */
    private val failLimit: Int = 2,
) {
    init {
        require(maxSteps > 0) { "maxSteps positive hote hobe: $maxSteps" }
        require(stuckLimit > 0) { "stuckLimit positive hote hobe: $stuckLimit" }
        require(failLimit > 0) { "failLimit positive hote hobe: $failLimit" }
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
        var failCount = 0

        // Fol bananor choto helper: history-r copy jay, bhitore bodlabe na.
        fun result(outcome: LoopOutcome, message: String) =
            LoopResult(outcome, stepsRun, history.toList(), message)

        while (stepsRun < maxSteps) {
            // Thamte bola hole notun step shuru korbo na.
            if (stopRequested) {
                return result(LoopOutcome.STOPPED, "ঠিক আছে, কাজ থামিয়ে দিলাম।")
            }

            // Screen na pele andaje kaj kora jabe na. Porte giye exception
            // eleo crash na, NO_SCREEN diye theme jao.
            val root = try {
                screen.read()
            } catch (e: Exception) {
                null
            } ?: return result(LoopOutcome.NO_SCREEN, "স্ক্রিন পড়তে পারছি না, তাই কাজ থামালাম।")
            val fingerprintBefore = root.fingerprint()

            // Decider bhul korle (server bondho, kharap uttor) crash na kore
            // RUN_FAILED bolo — user ontoto Banglay karon pabe.
            val action = try {
                decider.decide(task, ScreenSummary.build(root), history.toList())
            } catch (e: Exception) {
                return result(
                    LoopOutcome.RUN_FAILED,
                    "কী করবো ঠিক করতে পারলাম না, তাই কাজ থামালাম।",
                )
            }

            // Decider Stop bolle kaj shesh; Stop chalano hoy na, history-teo jay na.
            if (action is CoreAction.Stop) {
                val karon = action.reason?.takeIf { it.isNotBlank() }
                return result(
                    LoopOutcome.DONE,
                    if (karon == null) "কাজ শেষ।" else "কাজ শেষ: $karon",
                )
            }

            // Safety check: block hole theme jao, ha lagle user-ke jiggasha koro.
            // Message/history-te TypeText-er asol lekha kokhono na — atkano
            // password/OTP-o fash hobe na (safeDescription).
            when (SafetyGate.check(action, userConfirmed = false)) {
                SafetyDecision.BLOCK ->
                    return result(
                        LoopOutcome.BLOCKED,
                        "এই কাজটা নিরাপত্তার জন্য করতে পারবো না: ${safeDescription(action)}",
                    )
                SafetyDecision.NEED_CONFIRMATION -> {
                    val ha = try {
                        confirmer?.confirm(action) ?: false
                    } catch (e: Exception) {
                        false
                    }
                    if (!ha) {
                        return result(
                            LoopOutcome.NEEDS_CONFIRMATION,
                            "আপনার অনুমতি দরকার: ${safeDescription(action)}",
                        )
                    }
                    // Ha paoar poreo abar check: gopon jinish ha bolleo hobe na.
                    if (SafetyGate.check(action, userConfirmed = true) == SafetyDecision.BLOCK) {
                        return result(
                            LoopOutcome.BLOCKED,
                            "এই কাজটা নিরাপত্তার জন্য করতে পারবো না: ${safeDescription(action)}",
                        )
                    }
                }
                SafetyDecision.ALLOW -> Unit
            }

            // Kaj chalao. Fail hole (false ba exception) songe songe theme
            // na giye history-te fail-er khobor diye decider-ke onno poth
            // khujte dao — kintu porpor failLimit bar fail hole theme jao,
            // na hole ek-i bhul ghure ghure cholbe.
            val ran = try {
                runner.run(action)
            } catch (e: Exception) {
                false
            }
            stepsRun++
            if (!ran) {
                failCount++
                history += "${safeDescription(action)} — কিন্তু কাজটা হলো না"
                if (failCount >= failLimit) {
                    return result(
                        LoopOutcome.RUN_FAILED,
                        "কাজটা বার বার করতে পারলাম না, তাই থামলাম: ${safeDescription(action)}",
                    )
                }
                continue
            }
            failCount = 0
            history += safeDescription(action)

            // Step check: kajer pore screen bodleche kina. Wait-e screen na
            // bodlano shavabik, tai Wait stuck hisabe dhori na, reset-o kori na.
            if (action !is CoreAction.Wait) {
                val after = try {
                    screen.read()
                } catch (e: Exception) {
                    null
                }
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
                } else {
                    // Screen hariye geche: ager stuck hisab ar khate na,
                    // porer step-e screen na pele NO_SCREEN hobe.
                    stuckCount = 0
                }
            }
        }

        return result(LoopOutcome.STEP_LIMIT, "অনেক চেষ্টা করলাম, কিন্তু কাজটা শেষ হলো না।")
    }

    /**
     * User/history-r jonno bornona, kintu TypeText-er asol lekha na —
     * history decider (server) porjonto jay, tai lekha sekhane fash hobe na.
     */
    private fun safeDescription(action: CoreAction): String =
        if (action is CoreAction.TypeText) "লেখা টাইপ করবো" else action.banglaDescription
}
