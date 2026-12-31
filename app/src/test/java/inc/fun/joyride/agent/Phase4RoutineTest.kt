package inc.`fun`.joyride.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 4 routines: teach / save / cancel / run / list / delete parsing
 * (Bangla script, Roman Bangla and English), name normalization, the JSON
 * codec, and screen-item matching for replay.
 *
 * Routine names are always compared through [RoutineCommands.normalizeName]
 * so casing / spacing differences in what the parser extracts do not make
 * these tests brittle. Decoded steps are checked field by field rather than
 * by data-class equality.
 */
class Phase4RoutineTest {

    // ---------- helpers ----------

    private fun parse(input: String): RoutineCommand? = RoutineCommands.parse(input)

    private fun assertNameEquals(input: String, expected: String, actual: String?) {
        assertNotNull("$input -> name was null", actual)
        assertEquals(
            input,
            RoutineCommands.normalizeName(expected),
            RoutineCommands.normalizeName(actual!!),
        )
    }

    private fun assertStartTeach(input: String, expectedName: String) {
        val command = parse(input)
        assertTrue("$input -> $command", command is RoutineCommand.StartTeach)
        assertNameEquals(input, expectedName, (command as RoutineCommand.StartTeach).name)
    }

    private fun assertSaveTeach(input: String, expectedName: String) {
        val command = parse(input)
        assertTrue("$input -> $command", command is RoutineCommand.SaveTeach)
        assertNameEquals(input, expectedName, (command as RoutineCommand.SaveTeach).name)
    }

    private fun assertRun(input: String, expectedName: String) {
        val command = parse(input)
        assertTrue("$input -> $command", command is RoutineCommand.Run)
        assertNameEquals(input, expectedName, (command as RoutineCommand.Run).name)
    }

    private fun assertDelete(input: String, expectedName: String) {
        val command = parse(input)
        assertTrue("$input -> $command", command is RoutineCommand.Delete)
        assertNameEquals(input, expectedName, (command as RoutineCommand.Delete).name)
    }

    // ---------- parser: start teach ----------

    @Test fun startTeachWithNameRomanBangla() {
        assertStartTeach("routine shikho morning", "morning")
        assertStartTeach("notun routine shikho sokal", "sokal")
        assertStartTeach("routine shikhano shuru koro morning", "morning")
    }

    @Test fun startTeachWithNameBanglaScript() {
        assertStartTeach("রুটিন শেখাও সকাল", "সকাল")
        assertStartTeach("নতুন রুটিন শেখাও সকাল", "সকাল")
        assertStartTeach("রুটিন শেখানো শুরু করো সকাল", "সকাল")
    }

    @Test fun startTeachWithNameEnglish() {
        assertStartTeach("teach routine morning", "morning")
        assertStartTeach("start teaching routine morning", "morning")
        assertStartTeach("teach a new routine morning", "morning")
    }

    @Test fun startTeachMultiWordName() {
        assertStartTeach("routine shikho sokal bela", "sokal bela")
        assertStartTeach("teach routine morning news", "morning news")
    }

    @Test fun startTeachWithoutName() {
        for (input in listOf("routine shikho", "রুটিন শেখাও", "teach routine")) {
            val command = parse(input)
            assertTrue("$input -> $command", command is RoutineCommand.StartTeach)
            assertTrue(
                "$input name=${(command as RoutineCommand.StartTeach).name}",
                (command as RoutineCommand.StartTeach).name.isNullOrBlank(),
            )
        }
    }

    // ---------- parser: save teach ----------

    @Test fun saveTeachWithName() {
        assertSaveTeach("routine save koro morning", "morning")
        assertSaveTeach("রুটিন সেভ করো সকাল", "সকাল")
        assertSaveTeach("save routine morning", "morning")
    }

    @Test fun saveTeachWithoutName() {
        for (input in listOf("routine save koro", "রুটিন সেভ করো", "save routine")) {
            val command = parse(input)
            assertTrue("$input -> $command", command is RoutineCommand.SaveTeach)
            assertTrue(
                "$input name=${(command as RoutineCommand.SaveTeach).name}",
                (command as RoutineCommand.SaveTeach).name.isNullOrBlank(),
            )
        }
    }

    // ---------- parser: cancel teach ----------

    @Test fun cancelTeachAllLanguages() {
        for (input in listOf(
            "routine cancel koro",
            "রুটিন বাতিল করো",
            "cancel routine",
            "cancel teaching",
        )) {
            val command = parse(input)
            assertTrue("$input -> $command", command is RoutineCommand.CancelTeach)
        }
    }

    // ---------- parser: run ----------

    @Test fun runRoutineAllLanguages() {
        assertRun("routine chalao morning", "morning")
        assertRun("রুটিন চালাও সকাল", "সকাল")
        assertRun("run routine morning", "morning")
    }

    @Test fun runRoutineNameBeforeRoutineWord() {
        assertRun("morning routine chalao", "morning")
        assertRun("সকাল রুটিন চালাও", "সকাল")
        assertRun("run the morning routine", "morning")
    }

    // ---------- parser: list ----------

    @Test fun listRoutinesAllLanguages() {
        for (input in listOf(
            "routine list dekhao",
            "রুটিন লিস্ট দেখাও",
            "list routines",
            "show routines",
            "amar routine gulo dekhao",
        )) {
            val command = parse(input)
            assertTrue("$input -> $command", command is RoutineCommand.List)
        }
    }

    // ---------- parser: delete ----------

    @Test fun deleteRoutineAllLanguages() {
        assertDelete("routine delete koro morning", "morning")
        assertDelete("রুটিন ডিলিট করো সকাল", "সকাল")
        assertDelete("delete routine morning", "morning")
    }

    @Test fun deleteRoutineNameBeforeRoutineWord() {
        assertDelete("morning routine delete koro", "morning")
        assertDelete("সকাল রুটিন ডিলিট করো", "সকাল")
    }

    // ---------- parser: non-routine commands stay null ----------

    @Test fun normalCommandsAreNotRoutineCommands() {
        assertNull(parse("ইউটিউব খোলো"))
        assertNull(parse("torch jalao"))
        assertNull(parse("volume baraw"))
        assertNull(parse("open youtube"))
        assertNull(parse("hello"))
        assertNull(parse(""))
        assertNull(parse("   "))
    }

    // ---------- normalizeName ----------

    @Test fun normalizeNameIgnoresCase() {
        assertEquals(
            RoutineCommands.normalizeName("morning routine"),
            RoutineCommands.normalizeName("Morning Routine"),
        )
        assertEquals(
            RoutineCommands.normalizeName("MORNING"),
            RoutineCommands.normalizeName("morning"),
        )
    }

    @Test fun normalizeNameIgnoresExtraSpaces() {
        assertEquals(
            RoutineCommands.normalizeName("morning routine"),
            RoutineCommands.normalizeName("  morning   routine  "),
        )
        assertEquals(
            RoutineCommands.normalizeName("sokal"),
            RoutineCommands.normalizeName("\t sokal \n"),
        )
    }

    @Test fun normalizeNameIgnoresPunctuation() {
        assertEquals(
            RoutineCommands.normalizeName("morning"),
            RoutineCommands.normalizeName("Morning!"),
        )
        assertEquals(
            RoutineCommands.normalizeName("morning routine"),
            RoutineCommands.normalizeName("Morning, Routine."),
        )
        assertEquals(
            RoutineCommands.normalizeName("sokal bela"),
            RoutineCommands.normalizeName("\"sokal bela\""),
        )
    }

    @Test fun normalizeNameKeepsBanglaAndIsIdempotent() {
        val once = RoutineCommands.normalizeName("  সকাল রুটিন! ")
        assertTrue(once, "সকাল" in once)
        assertEquals(once, RoutineCommands.normalizeName(once))
        assertEquals("", RoutineCommands.normalizeName("   "))
    }

    // ---------- codec ----------

    private fun sampleRoutine() = Routine(
        name = "Morning Routine",
        steps = listOf(
            RoutineStep.Local("torch jalao"),
            RoutineStep.OpenApp("YouTube"),
            RoutineStep.Tap("Search", "YouTube", false),
            RoutineStep.Tap("Video title", "YouTube", true),
            RoutineStep.Type("sokal er khobor", "Search", "YouTube", true),
            RoutineStep.Type("aro khobor", "Search", "YouTube", false),
            RoutineStep.Scroll("down", "YouTube"),
            RoutineStep.Global("home"),
            RoutineStep.Wait(3),
            RoutineStep.Key("back"),
        ),
        createdAt = 1_700_000_000_000L,
    )

    @Test fun codecRoundTripPreservesNameAndCreatedAt() {
        val decoded = RoutineCodec.decode(RoutineCodec.encode(sampleRoutine()))
        assertNotNull(decoded)
        decoded!!
        assertNameEquals("codec name", "Morning Routine", decoded.name)
        assertEquals(1_700_000_000_000L, decoded.createdAt)
        assertEquals(10, decoded.steps.size)
    }

    @Test fun codecRoundTripPreservesEveryStepTypeInOrder() {
        val decoded = RoutineCodec.decode(RoutineCodec.encode(sampleRoutine()))!!
        val steps = decoded.steps

        assertTrue("${steps[0]}", steps[0] is RoutineStep.Local)
        assertEquals("torch jalao", (steps[0] as RoutineStep.Local).phrase)

        assertTrue("${steps[1]}", steps[1] is RoutineStep.OpenApp)
        assertEquals("YouTube", (steps[1] as RoutineStep.OpenApp).name)

        assertTrue("${steps[2]}", steps[2] is RoutineStep.Tap)
        (steps[2] as RoutineStep.Tap).let {
            assertEquals("Search", it.label)
            assertEquals("YouTube", it.app)
            assertFalse(it.long)
        }

        assertTrue("${steps[3]}", steps[3] is RoutineStep.Tap)
        (steps[3] as RoutineStep.Tap).let {
            assertEquals("Video title", it.label)
            assertEquals("YouTube", it.app)
            assertTrue(it.long)
        }

        assertTrue("${steps[4]}", steps[4] is RoutineStep.Type)
        (steps[4] as RoutineStep.Type).let {
            assertEquals("sokal er khobor", it.text)
            assertEquals("Search", it.label)
            assertEquals("YouTube", it.app)
            assertTrue(it.clear)
        }

        assertTrue("${steps[5]}", steps[5] is RoutineStep.Type)
        (steps[5] as RoutineStep.Type).let {
            assertEquals("aro khobor", it.text)
            assertFalse(it.clear)
        }

        assertTrue("${steps[6]}", steps[6] is RoutineStep.Scroll)
        (steps[6] as RoutineStep.Scroll).let {
            assertEquals("down", it.direction)
            assertEquals("YouTube", it.app)
        }

        assertTrue("${steps[7]}", steps[7] is RoutineStep.Global)
        assertEquals("home", (steps[7] as RoutineStep.Global).name)

        assertTrue("${steps[8]}", steps[8] is RoutineStep.Wait)
        assertEquals(3, (steps[8] as RoutineStep.Wait).seconds.toInt())

        assertTrue("${steps[9]}", steps[9] is RoutineStep.Key)
        assertEquals("back", (steps[9] as RoutineStep.Key).key)
    }

    @Test fun codecPreservesBanglaText() {
        val routine = Routine(
            name = "সকাল রুটিন",
            steps = listOf(
                RoutineStep.Local("টর্চ জ্বালাও"),
                RoutineStep.Type("আজকের খবর", "অনুসন্ধান", "ইউটিউব", true),
            ),
            createdAt = 42L,
        )
        val decoded = RoutineCodec.decode(RoutineCodec.encode(routine))!!
        assertNameEquals("bangla codec name", "সকাল রুটিন", decoded.name)
        assertEquals("টর্চ জ্বালাও", (decoded.steps[0] as RoutineStep.Local).phrase)
        (decoded.steps[1] as RoutineStep.Type).let {
            assertEquals("আজকের খবর", it.text)
            assertEquals("অনুসন্ধান", it.label)
            assertEquals("ইউটিউব", it.app)
            assertTrue(it.clear)
        }
    }

    @Test fun codecTypeStepHasNoSubmit() {
        // A replayed Type step must never carry a submit/enter flag: typing
        // is replayed, sending stays behind the safety gate.
        val routine = Routine(
            name = "message",
            steps = listOf(RoutineStep.Type("hello", "Message", "Messenger", true)),
            createdAt = 7L,
        )
        val json = RoutineCodec.encode(routine)
        assertFalse(json, "submit" in json.lowercase())
        val decoded = RoutineCodec.decode(json)!!
        (decoded.steps.single() as RoutineStep.Type).let {
            assertEquals("hello", it.text)
            assertEquals("Message", it.label)
            assertTrue(it.clear)
        }
    }

    @Test fun codecEmptyStepsRoundTrip() {
        val routine = Routine(name = "empty", steps = emptyList(), createdAt = 0L)
        val decoded = RoutineCodec.decode(RoutineCodec.encode(routine))!!
        assertNameEquals("empty codec name", "empty", decoded.name)
        assertTrue(decoded.steps.isEmpty())
        assertEquals(0L, decoded.createdAt)
    }

    @Test fun codecInvalidJsonReturnsNull() {
        assertNull(RoutineCodec.decode("not json"))
        assertNull(RoutineCodec.decode(""))
        assertNull(RoutineCodec.decode("{\"name\":"))
        assertNull(RoutineCodec.decode("[]"))
        assertNull(RoutineCodec.decode("null"))
    }

    // ---------- matcher ----------

    private val listing = """
        [1] button "Search" at 100,200
        [2] text field "Message" at 100,400
        [3] password field "" at 100,600
    """.trimIndent()

    @Test fun matcherExactMatch() {
        val item = RoutineMatcher.findItem(listing, "Search")
        assertNotNull(item)
        item!!
        assertEquals(1, item.id)
        assertEquals("button", item.role)
        assertEquals("Search", item.label)
        assertEquals(100, item.x)
        assertEquals(200, item.y)
    }

    @Test fun matcherExactMatchIgnoresCase() {
        val item = RoutineMatcher.findItem(listing, "search")
        assertNotNull(item)
        assertEquals(1, item!!.id)
        assertEquals(200, item.y)
    }

    @Test fun matcherContainsMatch() {
        val item = RoutineMatcher.findItem(listing, "Mess")
        assertNotNull(item)
        item!!
        assertEquals(2, item.id)
        assertEquals("text field", item.role)
        assertEquals("Message", item.label)
        assertEquals(100, item.x)
        assertEquals(400, item.y)
    }

    @Test fun matcherPrefersExactOverContains() {
        val two = """
            [1] button "Search settings" at 100,200
            [2] button "Search" at 100,400
        """.trimIndent()
        val item = RoutineMatcher.findItem(two, "Search")
        assertNotNull(item)
        assertEquals(2, item!!.id)
    }

    @Test fun matcherNotFoundReturnsNull() {
        assertNull(RoutineMatcher.findItem(listing, "Settings"))
        assertNull(RoutineMatcher.findItem("", "Search"))
        assertNull(RoutineMatcher.findItem(listing, "   "))
    }

    @Test fun matcherNeverMatchesPasswordField() {
        // Unlabelled password field: a blank label must not match it.
        assertNull(RoutineMatcher.findItem(listing, ""))
        // Labelled password field: even an exact label must not match.
        val labelled = """
            [1] button "Login" at 100,200
            [2] password field "Password" at 100,400
        """.trimIndent()
        assertNull(RoutineMatcher.findItem(labelled, "Password"))
        assertNull(RoutineMatcher.findItem(labelled, "Pass"))
        // ...while the neighbouring normal item still matches.
        assertEquals(1, RoutineMatcher.findItem(labelled, "Login")!!.id)
    }
}
