package com.brokotha.core

// Smart routine + button chena self-test: score match, ambiguous hole
// tap na, success/fail hisab, suggestion, V1/V2 serialize.
// Chalano: java -cp <jar> com.brokotha.core.SmartRoutineSelfTest
object SmartRoutineSelfTest {

    @JvmStatic
    fun main(args: Array<String>) {
        var pass = 0
        fun check(name: String, ok: Boolean) {
            check(ok) { "FAIL: $name" }
            pass++
            println("PASS: $name")
        }

        fun btn(
            text: String? = null,
            desc: String? = null,
            left: Int,
            top: Int,
            clickable: Boolean = true,
            editable: Boolean = false,
            password: Boolean = false,
            children: List<ScreenNode> = emptyList(),
        ) = ScreenNode(
            text = text, description = desc, clickable = clickable,
            editable = editable, password = password,
            bounds = Bounds(left, top, left + 200, top + 80),
            children = children,
        )

        // ================= Button matching =================

        // Exact text, contains-er cheye beshi score pabe.
        run {
            val nodes = listOf(
                btn("Search history", left = 0, top = 0),
                btn("Search", left = 0, top = 200),
            )
            val best = nodes.bestButtonMatch("search")
            check("exact beats contains", best?.label == "Search" && best.score >= 60)
            check(
                "candidates sorted by score",
                nodes.buttonCandidates("search").first().label == "Search",
            )
        }

        // Icon button: text nai, description diye chena.
        run {
            val nodes = listOf(btn(desc = "Search", left = 500, top = 0))
            val best = nodes.bestButtonMatch("Search")
            check("description match", best != null && best.score >= ButtonMatcher.MIN_SCORE)
        }

        // Clickable parent, lekha child-e.
        run {
            val parent = btn(
                left = 0, top = 0,
                children = listOf(ScreenNode(text = "YouTube")),
            )
            val best = listOf(parent).bestButtonMatch("YouTube")
            check("child label match", best?.label == "YouTube")
        }

        // Duita ek naam-er button, jayga na dile dondho -> null (tap na).
        // Kachher jayga dile sei-tai.
        run {
            val nodes = listOf(
                btn("OK", left = 0, top = 0),
                btn("OK", left = 0, top = 1000),
            )
            check("ambiguous same label null", nodes.bestButtonMatch("OK") == null)
            val near = nodes.bestButtonMatch("OK", nearX = 100, nearY = 1040)
            check("position separates", near?.node?.bounds?.top == 1000)
        }

        // Password field kokhono candidate na, naam mille-o na.
        run {
            val nodes = listOf(
                btn("Password", left = 0, top = 0, clickable = false,
                    editable = true, password = true),
            )
            check("password never matched", nodes.bestButtonMatch("Password") == null)
            check("password not tappableAt", nodes.tappableAt(100, 40) == null)
        }

        // Somarthok: user "pathao", button "Send".
        run {
            val nodes = listOf(btn("Send", left = 400, top = 900))
            check("synonym pathao=send", nodes.bestButtonMatch("pathao")?.label == "Send")
        }

        // Naam na mille sudhu jayga diye match hobe na; naamer chara button-o na.
        run {
            val nodes = listOf(
                btn("Settings", left = 0, top = 0),
                btn(left = 0, top = 200),
            )
            check(
                "no name match no tap",
                nodes.bestButtonMatch("YouTube", nearX = 100, nearY = 40) == null,
            )
            check("tappableAt finds button", nodes.tappableAt(100, 240) != null)
            check("tappableAt empty area null", nodes.tappableAt(100, 900) == null)
        }

        // ================= Routine hisab + suggestion =================

        run {
            val store = RoutineStore()
            store.save(Routine("sokal", listOf(RoutineStep(CoreAction.Home))))
            store.save(Routine("rat", listOf(RoutineStep(CoreAction.Home))))
            store.save(Routine("vanga", listOf(RoutineStep(CoreAction.Home))))

            repeat(4) { store.recordResult("sokal", ReplayOutcome.DONE, nowMs = 1000L + it) }
            store.recordResult("sokal", ReplayOutcome.SCREEN_MISMATCH, nowMs = 2000)
            // Ha na paoa byartho na.
            store.recordResult("sokal", ReplayOutcome.NEEDS_CONFIRMATION, nowMs = 3000)
            val s = store.stats("sokal")
            check(
                "stats counts",
                s.successCount == 4 && s.failCount == 1 && s.totalRuns == 5 &&
                    s.lastOutcome == ReplayOutcome.NEEDS_CONFIRMATION,
            )
            check("record unknown routine false",
                !store.recordResult("nai", ReplayOutcome.DONE))

            repeat(2) { store.recordResult("rat", ReplayOutcome.DONE, nowMs = 1000) }
            repeat(1) { store.recordResult("vanga", ReplayOutcome.DONE, nowMs = 1000) }
            repeat(4) { store.recordResult("vanga", ReplayOutcome.RUN_FAILED, nowMs = 1000) }

            val sug = store.suggestions()
            check(
                "suggestion only frequent+successful",
                sug.map { it.name } == listOf("sokal") &&
                    "sokal" in sug[0].messageBangla,
            )

            // Serialize V2: hisab shoho ghure ashe.
            val text = store.serialize()
            check("serialize v2 header", text.startsWith("BROKOTHA-ROUTINE-V2"))
            val restored = RoutineStore.deserialize(text)
            check(
                "stats roundtrip",
                restored.stats("sokal") == s && restored.stats("vanga").failCount == 4,
            )

            // Abar save korle hisab notun; muche felle hisab-o nai.
            store.save(Routine("sokal", listOf(RoutineStep(CoreAction.Back))))
            check("resave resets stats", store.stats("sokal").totalRuns == 0)
            store.recordResult("rat", ReplayOutcome.DONE)
            store.delete("rat")
            check("delete removes stats", store.stats("rat").totalRuns == 0)
        }

        // Purono V1 file ekhono pora jay (hisab chara).
        run {
            val v1 = "BROKOTHA-ROUTINE-V1\n" +
                "R\tsokal\t1\n" +
                "S\t1\tHome\tHOME\n"
            val store = RoutineStore.deserialize(v1)
            check(
                "v1 deserialize",
                store.get("sokal")?.steps?.size == 1 &&
                    store.stats("sokal").totalRuns == 0,
            )
            val badStats = "BROKOTHA-ROUTINE-V2\nT\tnai\t1\t0\tDONE\t5\n"
            check(
                "stats for unknown routine rejected",
                runCatching { RoutineStore.deserialize(badStats) }.isFailure,
            )
        }

        // ================= Replay: screen dekhe tap =================

        // Button sore geche: purono coordinate na, notun majhkhane tap.
        run {
            val ran = mutableListOf<CoreAction>()
            val routine = Routine(
                "yt",
                listOf(RoutineStep(CoreAction.Tap(100, 40, "YouTube"), expectText = "YouTube")),
            )
            val nodes = listOf(btn("YouTube", left = 300, top = 600))
            val result = RoutineReplay.replay(
                routine = routine,
                runner = { ran += it; true },
                screenText = { "YouTube" },
                screenNodes = { nodes },
            )
            val tap = ran.singleOrNull() as? CoreAction.Tap
            check(
                "replay retargets moved button",
                result.outcome == ReplayOutcome.DONE &&
                    tap?.x == 400 && tap.y == 640 && tap.label == "YouTube",
            )
        }

        // Button nai: purono jaygay andho tap hobe na.
        run {
            val ran = mutableListOf<CoreAction>()
            val routine = Routine(
                "yt",
                listOf(RoutineStep(CoreAction.Tap(100, 40, "YouTube"))),
            )
            val result = RoutineReplay.replay(
                routine = routine,
                runner = { ran += it; true },
                screenText = { "" },
                screenNodes = { listOf(btn("Settings", left = 0, top = 0)) },
            )
            check(
                "replay missing button no blind tap",
                result.outcome == ReplayOutcome.SCREEN_MISMATCH && ran.isEmpty(),
            )
        }

        // Duita soman button: dondho, tap na.
        run {
            val ran = mutableListOf<CoreAction>()
            val routine = Routine(
                "ok",
                listOf(RoutineStep(CoreAction.Tap(100, 40, "OK"))),
            )
            // Duita-i protyashito jayga theke soman dure.
            val nodes = listOf(
                btn("OK", left = 0, top = 400),
                btn("OK", left = 0, top = 400).copy(bounds = Bounds(400, 400, 600, 480)),
            )
            val result = RoutineReplay.replay(
                routine = routine,
                runner = { ran += it; true },
                screenText = { "" },
                screenNodes = { nodes },
            )
            check(
                "replay ambiguous no tap",
                result.outcome == ReplayOutcome.SCREEN_MISMATCH && ran.isEmpty() &&
                    "একাধিক" in result.messageBangla,
            )
        }

        // Synonym diye "Send" mile geleo safety gate ha chaibe.
        run {
            val ran = mutableListOf<CoreAction>()
            val routine = Routine(
                "msg",
                listOf(RoutineStep(CoreAction.Tap(100, 40, "pathao"))),
            )
            val nodes = listOf(btn("Send", left = 400, top = 900))
            val noHa = RoutineReplay.replay(
                routine = routine,
                runner = { ran += it; true },
                screenText = { "" },
                screenNodes = { nodes },
            )
            check(
                "synonym send still needs ha",
                noHa.outcome == ReplayOutcome.NEEDS_CONFIRMATION && ran.isEmpty(),
            )
            val ha = RoutineReplay.replay(
                routine = routine,
                runner = { ran += it; true },
                screenText = { "" },
                confirmer = { true },
                screenNodes = { nodes },
            )
            val tap = ran.singleOrNull() as? CoreAction.Tap
            check(
                "synonym send with ha taps send",
                ha.outcome == ReplayOutcome.DONE && tap?.label == "Send" &&
                    tap.x == 500 && tap.y == 940,
            )
        }

        // Label chara coordinate tap: niche "Send" thakle gate janbe;
        // faka jayga hole tap-i hobe na.
        run {
            val ran = mutableListOf<CoreAction>()
            val routine = Routine(
                "coord",
                listOf(RoutineStep(CoreAction.Tap(500, 940))),
            )
            val nodes = listOf(btn("Send", left = 400, top = 900))
            val result = RoutineReplay.replay(
                routine = routine,
                runner = { ran += it; true },
                screenText = { "" },
                screenNodes = { nodes },
            )
            check(
                "blank label over send needs ha",
                result.outcome == ReplayOutcome.NEEDS_CONFIRMATION && ran.isEmpty(),
            )
            val empty = RoutineReplay.replay(
                routine = routine,
                runner = { ran += it; true },
                screenText = { "" },
                screenNodes = { emptyList() },
            )
            check(
                "blank label over empty no tap",
                empty.outcome == ReplayOutcome.SCREEN_MISMATCH && ran.isEmpty(),
            )
        }

        // Password type screenNodes dileo blocked, ha peleo na.
        run {
            val ran = mutableListOf<CoreAction>()
            val routine = Routine(
                "login",
                listOf(RoutineStep(CoreAction.TypeText("1234", "Password"))),
            )
            val result = RoutineReplay.replay(
                routine = routine,
                runner = { ran += it; true },
                screenText = { "Password" },
                confirmer = { true },
                screenNodes = { emptyList() },
            )
            check(
                "password still blocked",
                result.outcome == ReplayOutcome.BLOCKED && ran.isEmpty(),
            )
        }

        // replayAndRecord hisab rakhe: DONE sofol, mismatch byartho.
        run {
            val store = RoutineStore()
            val routine = Routine(
                "yt",
                listOf(RoutineStep(CoreAction.Tap(100, 40, "YouTube"), expectText = "YouTube")),
            )
            store.save(routine)
            RoutineReplay.replayAndRecord(
                store = store, routine = routine,
                runner = { true }, screenText = { "YouTube" }, nowMs = 5000,
            )
            RoutineReplay.replayAndRecord(
                store = store, routine = routine,
                runner = { true }, screenText = { "Settings" }, nowMs = 6000,
            )
            val s = store.stats("yt")
            check(
                "replayAndRecord stats",
                s.successCount == 1 && s.failCount == 1 && s.lastRunAtMs == 6000L,
            )
        }

        // Nirapod dhap (app khola) ekbar fail hole retry hoye DONE.
        run {
            var calls = 0
            val routine = Routine(
                "yt-kholo",
                listOf(RoutineStep(CoreAction.OpenApp("com.google.android.youtube", "YouTube"))),
            )
            val result = RoutineReplay.replay(
                routine = routine,
                runner = { ++calls >= 2 },
                screenText = { "YouTube" },
            )
            check(
                "replay safe step retry",
                result.outcome == ReplayOutcome.DONE && calls == 2,
            )
        }

        // Tap fail hole retry na — duibar tap-e ulta kaj hote pare.
        run {
            var calls = 0
            val routine = Routine(
                "tap",
                listOf(RoutineStep(CoreAction.Tap(100, 40, "YouTube"))),
            )
            val result = RoutineReplay.replay(
                routine = routine,
                runner = { calls++; false },
                screenText = { "YouTube" },
            )
            check(
                "replay tap no retry",
                result.outcome == ReplayOutcome.RUN_FAILED && calls == 1,
            )
        }

        println("SMART ROUTINE MOT PASS: $pass")
    }
}
