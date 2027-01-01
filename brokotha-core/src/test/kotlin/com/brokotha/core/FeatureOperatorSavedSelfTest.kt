package com.brokotha.core

// Operator vag (3) per-app instruction + (4) saved task shohoj self-test.
// Chalano: java -cp <jar> com.brokotha.core.FeatureOperatorSavedSelfTest
object FeatureOperatorSavedSelfTest {

    @JvmStatic
    fun main(args: Array<String>) {
        var pass = 0
        fun check(name: String, ok: Boolean) {
            check(ok) { "FAIL: $name" }
            pass++
            println("PASS: $name")
        }

        val yt = "com.google.android.youtube"

        // ===== (3) Per-app instruction: parse =====

        val roman = PerAppInstructionParser.parse(
            "YouTube-e Bangla age type korbe, mone rakho"
        )
        check(
            "roman bangla-first parse",
            roman?.packageName == yt &&
                roman.kind == PerAppInstructionKind.BANGLA_FIRST,
        )
        val script = PerAppInstructionParser.parse(
            "ইউটিউবে সবসময় বাংলা আগে টাইপ করবে"
        )
        check(
            "bangla script bangla-first parse",
            script?.packageName == yt &&
                script.kind == PerAppInstructionKind.BANGLA_FIRST,
        )
        check(
            "sadharon command niyom na",
            PerAppInstructionParser.parse("youtube e gaan chalao") == null,
        )
        check(
            "app chara niyom na",
            PerAppInstructionParser.parse("sobsomoy bangla age type korbe") == null,
        )
        val custom = PerAppInstructionParser.parse(
            "facebook e sobsomoy choto kore likhbe, mone rakho"
        )
        check(
            "custom niyom parse",
            custom?.appName == "Facebook" &&
                custom.kind == PerAppInstructionKind.CUSTOM,
        )

        // ===== (3) Store: upsert, custom dedup, serialize =====

        val perApp = PerAppInstructionStore()
        perApp.set(roman!!)
        perApp.set(
            PerAppInstruction(yt, "YouTube", "youtube e bangla age search, mone rakho",
                PerAppInstructionKind.BANGLA_FIRST)
        )
        check(
            "bangla-first upsert ekta-i thake",
            perApp.forPackage(yt).count {
                it.kind == PerAppInstructionKind.BANGLA_FIRST
            } == 1,
        )
        perApp.set(custom!!)
        perApp.set(custom)
        check("custom hubohu dedup", perApp.all().size == 2)

        val tricky = PerAppInstruction(
            "com.example", "Example", "line1\tline2\nback\\slash",
            PerAppInstructionKind.CUSTOM,
        )
        perApp.set(tricky)
        val restored = PerAppInstructionStore.deserialize(perApp.serialize())
        check(
            "serialize roundtrip escape shoho",
            restored.all() == perApp.all(),
        )
        check(
            "khali lekha khali store",
            PerAppInstructionStore.deserialize("").all().isEmpty(),
        )
        check(
            "bhul header error",
            runCatching { PerAppInstructionStore.deserialize("VOXA-X\n") }.isFailure,
        )
        check("remove kaj kore", restored.remove(yt) &&
            restored.forPackage(yt).isEmpty())

        // ===== (3) Apply: search/type bodol, gopon jayga na =====

        val applied = PerAppApplier.apply(
            perApp, yt, CoreAction.YouTubeSearch("bangla gaan")
        )
        check(
            "youtube search bangla age",
            applied.changed &&
                (applied.action as CoreAction.YouTubeSearch).query == "বাংলা গান" &&
                applied.noteBangla != null,
        )
        val alreadyBangla = PerAppApplier.apply(
            perApp, yt, CoreAction.YouTubeSearch("বাংলা গান")
        )
        check("age thekei bangla hole bodol nai", !alreadyBangla.changed)
        val emptyQuery = PerAppApplier.apply(perApp, yt, CoreAction.YouTubeSearch(""))
        check("khali query no-op", !emptyQuery.changed)
        val unknownWords = PerAppApplier.apply(
            perApp, yt, CoreAction.YouTubeSearch("xyzzy plugh")
        )
        check("ochena shobdo oporibortito", !unknownWords.changed)
        val otherApp = PerAppApplier.apply(
            perApp, "com.facebook.katana", CoreAction.YouTubeSearch("bangla gaan")
        )
        check("onno app-e niyom lage na", !otherApp.changed)

        val typed = PerAppApplier.apply(
            perApp, yt, CoreAction.TypeText("golpo", fieldHint = "Search")
        )
        check(
            "type bangla age",
            typed.changed &&
                (typed.action as CoreAction.TypeText).text == "গল্প",
        )
        val secret = CoreAction.TypeText("golpo123", fieldHint = "Password")
        val secretApplied = PerAppApplier.apply(perApp, yt, secret)
        check(
            "gopon field-e haat na",
            !secretApplied.changed && secretApplied.action == secret,
        )
        val tap = PerAppApplier.apply(perApp, yt, CoreAction.Tap(10, 20, "Play"))
        check("tap bodlay na", !tap.changed)

        check(
            "app khulle reminder",
            PerAppApplier.reminderBangla(
                perApp, CoreAction.OpenApp(yt, "YouTube")
            )?.contains("YouTube") == true,
        )
        check(
            "niyom na thakle reminder nai",
            PerAppApplier.reminderBangla(
                perApp, CoreAction.OpenApp("com.whatsapp", "WhatsApp")
            ) == null,
        )
        val aiTask = PerAppApplier.taskForAi(perApp, yt, "gaan chalao")
        check(
            "ai task-e niyom boshe",
            aiTask.contains("স্থায়ী নিয়ম") && aiTask.endsWith("gaan chalao"),
        )
        check(
            "niyom chara ai task oporibortito",
            PerAppApplier.taskForAi(perApp, "com.whatsapp", "hi") == "hi",
        )

        // ===== (4) Saved task: phrase parse =====

        check(
            "shohoj run phrase",
            SavedTaskPhraseParser.parse("sokal kaj chalao") ==
                SavedTaskCommand.Run("sokal"),
        )
        check(
            "bangla run phrase",
            SavedTaskPhraseParser.parse("সকাল কাজ চালাও") ==
                SavedTaskCommand.Run("সকাল"),
        )
        check(
            "routine run phrase-o mile",
            SavedTaskPhraseParser.parse("routine chalao sokal") ==
                SavedTaskCommand.Run("sokal"),
        )
        check(
            "save phrase",
            SavedTaskPhraseParser.parse("eta sokal naam-e save koro") ==
                SavedTaskCommand.Save("sokal"),
        )
        check(
            "save phrase space shoho",
            SavedTaskPhraseParser.parse("sokal naam e save koro") ==
                SavedTaskCommand.Save("sokal"),
        )
        check(
            "list phrase",
            SavedTaskPhraseParser.parse("save kora kaj gulo dekhao") ==
                SavedTaskCommand.List,
        )
        check(
            "delete phrase",
            SavedTaskPhraseParser.parse("sokal saved kaj muche felo") ==
                SavedTaskCommand.Delete("sokal"),
        )
        check(
            "youtube chalao saved task na",
            SavedTaskPhraseParser.parse("youtube chalao") ==
                SavedTaskCommand.NotSavedTask,
        )
        check(
            "app-er bhitore mocha saved task na",
            SavedTaskPhraseParser.parse("photo muche felo") ==
                SavedTaskCommand.NotSavedTask,
        )

        // ===== (4) Manager: save/find/run/list/delete =====

        val store = RoutineStore()
        val manager = SavedTaskManager(store)
        val sokalSteps = listOf(
            CoreAction.OpenApp(yt, "YouTube"),
            CoreAction.YouTubeSearch("bangla khobor"),
        )
        val saved = manager.saveEasy("Sokal", sokalSteps)
        check("save ok naam normalize", saved.ok && saved.name == "sokal" &&
            store.get("sokal")?.steps?.size == 2)
        check("khali dhap save na", !manager.saveEasy("khali", emptyList()).ok)
        check("khali naam save na", !manager.saveEasy("  ", sokalSteps).ok)

        val blockedSave = manager.saveEasy(
            "gopon",
            listOf(CoreAction.TypeText("123456", fieldHint = "OTP")),
        )
        check(
            "otp dhap save na, store oporibortito",
            !blockedSave.ok && store.get("gopon") == null &&
                "123456" !in blockedSave.messageBangla,
        )
        val dangerSave = manager.saveEasy(
            "pathano",
            listOf(CoreAction.Tap(1, 2, "Send")),
        )
        check(
            "bipodjonok dhap save hoy, ha lagbe bola ache",
            dangerSave.ok && "হ্যাঁ" in dangerSave.messageBangla,
        )

        check("hubohu find", manager.find("SOKAL")?.name == "sokal")
        check("shuru-mila find", manager.find("sok")?.name == "sokal")
        manager.saveEasy("sokal khobor", sokalSteps)
        check(
            "osposhto naam-e find null",
            manager.find("sokal k") == null || manager.find("sok") == null,
        )
        check(
            "candidates ekadhik",
            manager.candidates("sok").size == 2,
        )

        // Run: bola kotha theke, fol hisabe joma.
        val ranActions = mutableListOf<CoreAction>()
        val runResult = manager.runEasy(
            "sokal kaj chalao",
            runner = { ranActions += it; true },
            screenText = { "" },
            nowMs = 1000L,
        )
        check(
            "runEasy done",
            runResult.outcome == ReplayOutcome.DONE && ranActions.size == 2 &&
                store.stats("sokal").successCount == 1,
        )
        val ambiguousRun = manager.runEasy(
            "sok kaj chalao",
            runner = { true },
            screenText = { "" },
        )
        check(
            "osposhto run chole na",
            ambiguousRun.outcome == ReplayOutcome.RUN_FAILED &&
                ambiguousRun.stepsRun == 0,
        )
        val missingRun = manager.runEasy(
            "nai kaj chalao",
            runner = { true },
            screenText = { "" },
        )
        check(
            "na thaka run message-e talika",
            missingRun.outcome == ReplayOutcome.RUN_FAILED &&
                "sokal" in missingRun.messageBangla,
        )

        // Bipodjonok dhap: ha chara theme jabe, ha dile cholbe.
        val noHa = manager.runEasy(
            "pathano", runner = { true }, screenText = { "" },
        )
        check(
            "ha chara bipodjonok theme jay",
            noHa.outcome == ReplayOutcome.NEEDS_CONFIRMATION && noHa.stepsRun == 0,
        )
        val withHa = manager.runEasy(
            "pathano", runner = { true }, screenText = { "" },
            confirmer = { true },
        )
        check("ha dile chole", withHa.outcome == ReplayOutcome.DONE)

        // Talika / duplicate / rename / delete.
        val infos = manager.infoList()
        check(
            "shortcut talika bangla digit",
            infos.isNotEmpty() && infos[0].shortcutLabelBangla.startsWith("১. "),
        )
        check("listBangla naam ache", "sokal" in manager.listBangla())
        check(
            "khali talika poth dekhay",
            "সেভ করা হয়নি" in SavedTaskManager(RoutineStore()).listBangla(),
        )
        val dup = manager.duplicateEasy("sokal", "bikel")
        check("duplicate ok", dup.ok && store.get("bikel")?.steps?.size == 2)
        check(
            "duplicate thaka naam-e na",
            !manager.duplicateEasy("sokal", "bikel").ok,
        )
        val renamed = manager.renameEasy("bikel", "sondha")
        check(
            "rename ok",
            renamed.ok && store.get("bikel") == null &&
                store.get("sondha") != null,
        )
        val deleted = manager.deleteEasy("sondha")
        check("delete ok", deleted.ok && store.get("sondha") == null)
        check("na thaka delete na", !manager.deleteEasy("sondha").ok)

        // Suggestion: 3 bar sofol hole prostab ashe.
        repeat(2) {
            manager.runEasy(
                "sokal", runner = { true }, screenText = { "" },
                nowMs = 2000L + it,
            )
        }
        check(
            "beshi sofol hole suggestion",
            manager.suggestionBangla()?.contains("sokal") == true,
        )

        // Naam normalize: Bangla digit + space.
        check(
            "normalize bangla digit",
            SavedTasks.normalizeName("  Kaj  ২ ") == "kaj 2",
        )

        println("ALL PASS: $pass checks")
    }
}
