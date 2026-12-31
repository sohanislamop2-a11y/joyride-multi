package com.brokotha.core

// Part2 self-test: AgentLoop, BanglaCommandParser, RoutineStore/Replay.
// CoreSelfTest-er motoi plain check, JUnit nai. Tobe top-level main() na,
// karon eki package-e CoreSelfTest-er main() ache — duita top-level main
// eksathe compile hobe na. Chalano: java -cp <jar> com.brokotha.core.Part2SelfTest
object Part2SelfTest {

    @JvmStatic
    fun main(args: Array<String>) {
        var pass = 0
        fun check(name: String, ok: Boolean) {
            check(ok) { "FAIL: $name" }
            pass++
            println("PASS: $name")
        }

        // ---- Fake banano helper: screen, runner, decider, confirmer ----
        fun fixedScreen(node: ScreenNode?) = object : ScreenSource {
            override fun read(): ScreenNode? = node
        }

        class FakeRunner : ActionRunner {
            val ran = mutableListOf<CoreAction>()
            override fun run(action: CoreAction): Boolean {
                ran += action
                return true
            }
        }

        // Queue theke ekta ekta action dey; shesh hole Stop.
        fun queueDecider(vararg actions: CoreAction): DecisionMaker {
            val queue = ArrayDeque(actions.toList())
            return object : DecisionMaker {
                override fun decide(
                    task: String,
                    summary: String,
                    history: List<String>,
                ): CoreAction = if (queue.isEmpty()) CoreAction.Stop("done") else queue.removeFirst()
            }
        }

        fun alwaysDecider(action: CoreAction) = object : DecisionMaker {
            override fun decide(
                task: String,
                summary: String,
                history: List<String>,
            ): CoreAction = action
        }

        fun confirmer(answer: Boolean) = object : Confirmer {
            override fun confirm(action: CoreAction): Boolean = answer
        }

        val homeScreen = ScreenNode(
            children = listOf(
                ScreenNode(text = "YouTube", clickable = true, bounds = Bounds(0, 0, 200, 80)),
            ),
        )

        // ================= AgentLoop =================

        // Done: ekta tap, tarpor Stop — outcome DONE, tap-ta sotti cholche.
        // Screen tap-er pore bodlay, jate stuck dhora na pore.
        run {
            val runner = FakeRunner()
            val screen = object : ScreenSource {
                override fun read(): ScreenNode =
                    if (runner.ran.isEmpty()) homeScreen else ScreenNode(text = "Video cholche")
            }
            val loop = AgentLoop(
                screen = screen,
                runner = runner,
                decider = queueDecider(CoreAction.Tap(100, 40, "YouTube"), CoreAction.Stop("done")),
            )
            val result = loop.run("youtube kholo")
            check("loop done via stop", result.outcome == LoopOutcome.DONE)
            check("loop done tap ran", runner.ran == listOf(CoreAction.Tap(100, 40, "YouTube")))
            check(
                "loop done history+message",
                result.history.isNotEmpty() && result.messageBangla.isNotBlank(),
            )
        }

        // Blocked: password type — user ha bolleo cholbe na, runner dakai hobe na.
        run {
            val runner = FakeRunner()
            val loop = AgentLoop(
                screen = fixedScreen(homeScreen),
                runner = runner,
                decider = alwaysDecider(CoreAction.TypeText("1234", "Password")),
                confirmer = confirmer(true),
            )
            val result = loop.run("password lekho")
            check("loop password blocked", result.outcome == LoopOutcome.BLOCKED)
            check("loop password not run", runner.ran.isEmpty())
        }

        // Confirmation needed: Send tap, confirmer nai — theme jabe, cholbe na.
        run {
            val runner = FakeRunner()
            val loop = AgentLoop(
                screen = fixedScreen(homeScreen),
                runner = runner,
                decider = alwaysDecider(CoreAction.Tap(10, 10, "Send")),
            )
            val result = loop.run("message pathao")
            check("loop send needs confirmation", result.outcome == LoopOutcome.NEEDS_CONFIRMATION)
            check("loop send not run without yes", runner.ran.isEmpty())
        }

        // Confirmation pele eki Send tap cholbe, tarpor Stop-e DONE.
        run {
            val runner = FakeRunner()
            val screen = object : ScreenSource {
                override fun read(): ScreenNode =
                    if (runner.ran.isEmpty()) homeScreen else ScreenNode(text = "Pathano hoyeche")
            }
            val loop = AgentLoop(
                screen = screen,
                runner = runner,
                decider = queueDecider(CoreAction.Tap(10, 10, "Send"), CoreAction.Stop("done")),
                confirmer = confirmer(true),
            )
            val result = loop.run("message pathao")
            check(
                "loop send confirmed runs",
                result.outcome == LoopOutcome.DONE && runner.ran.size == 1,
            )
        }

        // Screen stuck: screen kokhono bodlay na, decider-o eki tap diye jay.
        run {
            val runner = FakeRunner()
            val loop = AgentLoop(
                screen = fixedScreen(homeScreen),
                runner = runner,
                decider = alwaysDecider(CoreAction.Tap(100, 40, "YouTube")),
                maxSteps = 20,
                stuckLimit = 2,
            )
            val result = loop.run("youtube kholo")
            check("loop screen stuck", result.outcome == LoopOutcome.SCREEN_STUCK)
        }

        // No screen: screen porai jay na — NO_SCREEN, kichu cholbe na.
        run {
            val runner = FakeRunner()
            val loop = AgentLoop(
                screen = fixedScreen(null),
                runner = runner,
                decider = alwaysDecider(CoreAction.Tap(100, 40, "YouTube")),
            )
            val result = loop.run("youtube kholo")
            check("loop no screen", result.outcome == LoopOutcome.NO_SCREEN)
            check("loop no screen not run", runner.ran.isEmpty())
        }

        // Step limit: screen prottekbar bodlay (stuck na), kintu Stop ashe na.
        run {
            val runner = FakeRunner()
            var reads = 0
            val screen = object : ScreenSource {
                override fun read(): ScreenNode = ScreenNode(text = "Screen ${reads++}")
            }
            val loop = AgentLoop(
                screen = screen,
                runner = runner,
                decider = alwaysDecider(CoreAction.Tap(100, 40, "Button")),
                maxSteps = 3,
                stuckLimit = 2,
            )
            val result = loop.run("scroll kore jao")
            check("loop step limit", result.outcome == LoopOutcome.STEP_LIMIT)
        }

        // ================= BanglaCommandParser =================

        fun localAction(raw: String): CoreAction? =
            (BanglaCommandParser.parse(raw) as? ParsedCommand.Local)?.action

        fun isOpenYouTube(raw: String): Boolean {
            val action = localAction(raw) as? CoreAction.OpenApp ?: return false
            return "youtube" in action.packageName.lowercase() ||
                "youtube" in action.appName.orEmpty().lowercase()
        }

        check("parser back bangla", localAction("পেছনে যাও") == CoreAction.Back)
        check("parser back roman", localAction("pechone jao") == CoreAction.Back)
        check("parser home bangla", localAction("হোমে যাও") == CoreAction.Home)
        check("parser home roman", localAction("home jao") == CoreAction.Home)
        check("parser youtube bangla", isOpenYouTube("ইউটিউব খোলো"))
        check("parser youtube roman", isOpenYouTube("youtube kholo"))

        val saveCmd = BanglaCommandParser.parse("routine shekhao sokal")
        check(
            "parser routine save",
            saveCmd is ParsedCommand.RoutineSave && saveCmd.name == "sokal",
        )
        val saveCmdBangla = BanglaCommandParser.parse("রুটিন শেখাও সকাল")
        check(
            "parser routine save bangla",
            saveCmdBangla is ParsedCommand.RoutineSave && saveCmdBangla.name == "সকাল",
        )
        val runCmd = BanglaCommandParser.parse("routine chalao sokal")
        check(
            "parser routine run",
            runCmd is ParsedCommand.RoutineRun && runCmd.name == "sokal",
        )
        check(
            "parser routine list",
            BanglaCommandParser.parse("routine list dekhao") == ParsedCommand.RoutineList,
        )
        val deleteCmd = BanglaCommandParser.parse("routine muche felo sokal")
        check(
            "parser routine delete",
            deleteCmd is ParsedCommand.RoutineDelete && deleteCmd.name == "sokal",
        )

        // Local-e hobe na emon kaj AI-r kache jabe, asol kotha shoho.
        val aiCmd = BanglaCommandParser.parse("kalke brishti hobe kina dekhe amake janiye dao")
        check(
            "parser needs ai",
            aiCmd is ParsedCommand.NeedsAi && "brishti" in aiCmd.task.lowercase(),
        )

        // ================= RoutineStore + serialize =================

        // Sob action type ek routine-e; text-e comma, pipe, Bangla, tab,
        // newline, backslash — serialize-e egulo vangle round-trip dhora porbe.
        // Wait dhap-e expectText null, jate null ar khali string alada bojha jay.
        val routine = Routine(
            name = "sokal",
            steps = listOf(
                RoutineStep(CoreAction.Tap(10, 20, "YouTube"), expectText = "YouTube"),
                RoutineStep(CoreAction.LongPress(30, 40, "Settings"), expectText = "Settings"),
                RoutineStep(CoreAction.Swipe(100, 800, 100, 200, 300), expectText = "Video"),
                RoutineStep(
                    CoreAction.TypeText("hello, Bro | কেমন আছো\tline2\npath\\file", "Search"),
                    expectText = "Search",
                ),
                RoutineStep(CoreAction.Back, expectText = "Home"),
                RoutineStep(CoreAction.Home, expectText = "Home"),
                RoutineStep(
                    CoreAction.OpenApp("com.google.android.youtube", "YouTube"),
                    expectText = "YouTube",
                ),
                RoutineStep(CoreAction.Wait(1500), expectText = null),
                RoutineStep(CoreAction.Stop("done"), expectText = "Shesh"),
            ),
        )

        val store = RoutineStore()
        store.save(routine)
        check("store get after save", store.get("sokal")?.name == "sokal")
        check("store names has sokal", "sokal" in store.names())

        // serialize puro store-er, deserialize notun store ferot dey.
        val text = store.serialize()
        check("routine serialize not blank", text.isNotBlank())
        val restored = RoutineStore.deserialize(text).get("sokal")
        check(
            "routine round-trip name+size",
            restored != null && restored.name == routine.name &&
                restored.steps.size == routine.steps.size,
        )
        // Prottek action type alada check: action + expectText dui-i milte hobe.
        val typeNames = listOf(
            "tap", "longpress", "swipe", "typetext", "back",
            "home", "openapp", "wait", "stop",
        )
        for ((index, typeName) in typeNames.withIndex()) {
            val want = routine.steps[index]
            val got = restored?.steps?.getOrNull(index)
            check(
                "routine round-trip $typeName",
                got != null && got.action == want.action && got.expectText == want.expectText,
            )
        }

        check(
            "store delete removes",
            store.delete("sokal") && store.get("sokal") == null && "sokal" !in store.names(),
        )

        // ================= RoutineReplay =================
        // Replay-te runner/confirmer lambda, interface na.

        // Thik screen thakle sob step cholbe, DONE.
        run {
            val ran = mutableListOf<CoreAction>()
            val okRoutine = Routine(
                name = "youtube-khola",
                steps = listOf(
                    RoutineStep(CoreAction.Tap(100, 40, "YouTube"), expectText = "YouTube"),
                    RoutineStep(CoreAction.Wait(500), expectText = "YouTube"),
                ),
            )
            val result = RoutineReplay.replay(
                routine = okRoutine,
                runner = { action -> ran += action; true },
                screenText = { "Home YouTube Settings" },
                confirmer = { true },
            )
            check(
                "replay done runs all steps",
                result.outcome == ReplayOutcome.DONE && ran.size == 2 && result.stepsRun == 2,
            )
        }

        // Screen na mille theme jabe: 1st step cholbe, check-e atke
        // 2nd step kokhonoi cholbe na.
        run {
            val ran = mutableListOf<CoreAction>()
            val mismatchRoutine = Routine(
                name = "youtube-search",
                steps = listOf(
                    RoutineStep(CoreAction.Tap(100, 40, "YouTube"), expectText = "YouTube"),
                    RoutineStep(CoreAction.Tap(200, 40, "Search"), expectText = "Search"),
                ),
            )
            val result = RoutineReplay.replay(
                routine = mismatchRoutine,
                runner = { action -> ran += action; true },
                screenText = { "Settings Wi-Fi Bluetooth" },
                confirmer = { true },
            )
            check("replay mismatch outcome", result.outcome == ReplayOutcome.SCREEN_MISMATCH)
            check("replay mismatch stops early", ran.size == 1 && result.stepsRun == 1)
        }

        // Password type routine-e thakleo blocked — screen milleo, ha peleo na.
        run {
            val ran = mutableListOf<CoreAction>()
            val blockedRoutine = Routine(
                name = "login",
                steps = listOf(
                    RoutineStep(CoreAction.TypeText("1234", "Password"), expectText = "Password"),
                ),
            )
            val result = RoutineReplay.replay(
                routine = blockedRoutine,
                runner = { action -> ran += action; true },
                screenText = { "Login Password" },
                confirmer = { true },
            )
            check("replay password blocked", result.outcome == ReplayOutcome.BLOCKED)
            check("replay password not run", ran.isEmpty() && result.stepsRun == 0)
        }

        // Send step, confirmer nai — NEEDS_CONFIRMATION, cholbe na.
        run {
            val ran = mutableListOf<CoreAction>()
            val sendRoutine = Routine(
                name = "message-pathano",
                steps = listOf(
                    RoutineStep(CoreAction.Tap(10, 10, "Send"), expectText = "Sent"),
                ),
            )
            val result = RoutineReplay.replay(
                routine = sendRoutine,
                runner = { action -> ran += action; true },
                screenText = { "Chat Sent" },
            )
            check(
                "replay send needs confirmation",
                result.outcome == ReplayOutcome.NEEDS_CONFIRMATION && ran.isEmpty(),
            )
        }

        // Runner false dile RUN_FAILED, porer step cholbe na.
        run {
            val failRoutine = Routine(
                name = "vanga",
                steps = listOf(
                    RoutineStep(CoreAction.Tap(100, 40, "YouTube"), expectText = "YouTube"),
                    RoutineStep(CoreAction.Back, expectText = "Home"),
                ),
            )
            val result = RoutineReplay.replay(
                routine = failRoutine,
                runner = { false },
                screenText = { "Home YouTube" },
                confirmer = { true },
            )
            check(
                "replay run failed",
                result.outcome == ReplayOutcome.RUN_FAILED && result.stepsRun == 0,
            )
        }

        println("PART2 MOT PASS: $pass")
    }
}
