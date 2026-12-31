package inc.`fun`.joyride.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 5 pure logic: screen fingerprinting, continue-phrase detection,
 * screen-listing capping and no-change step verdicts.
 *
 * The continue phrase must stay a bare utterance: "চালাও" resumes a
 * paused task, while "রুটিন চালাও সকালের কাজ" is a routine command and
 * must never be swallowed as a resume.
 */
class Phase5Test {

    // ---------- fingerprint ----------

    private val listing = """
        [1] button "Search" at 100,200
        [2] text field "Message" at 100,400
    """.trimIndent()

    @Test fun fingerprintIsDeterministic() {
        assertEquals(
            Phase5.fingerprint("YouTube", listing),
            Phase5.fingerprint("YouTube", listing),
        )
    }

    @Test fun fingerprintChangesWithListing() {
        val changed = """
            [1] button "Search" at 100,200
            [2] text field "Message" at 100,400
            [3] button "Send" at 100,600
        """.trimIndent()
        assertNotEquals(
            Phase5.fingerprint("YouTube", listing),
            Phase5.fingerprint("YouTube", changed),
        )
        assertNotEquals(
            Phase5.fingerprint("YouTube", ""),
            Phase5.fingerprint("YouTube", listing),
        )
    }

    @Test fun fingerprintChangesWithApp() {
        assertNotEquals(
            Phase5.fingerprint("YouTube", listing),
            Phase5.fingerprint("Messenger", listing),
        )
    }

    @Test fun fingerprintIgnoresCosmeticFormatting() {
        // App casing / surrounding space and listing whitespace runs are
        // formatting, not a screen change.
        assertEquals(
            Phase5.fingerprint("YouTube", listing),
            Phase5.fingerprint("  youtube ", listing),
        )
        assertEquals(
            Phase5.fingerprint("YouTube", listing),
            Phase5.fingerprint("YouTube", "  ${listing.replace("\n", "   \n  ")}  "),
        )
    }

    // ---------- isContinuePhrase: true ----------

    @Test fun continuePhraseBangla() {
        assertTrue(Phase5.isContinuePhrase("চালাও"))
        assertTrue(Phase5.isContinuePhrase("আবার চালাও"))
        assertTrue(Phase5.isContinuePhrase("হ্যাঁ চালাও"))
        assertTrue(Phase5.isContinuePhrase("চলুক"))
    }

    @Test fun continuePhraseEnglish() {
        assertTrue(Phase5.isContinuePhrase("continue"))
        assertTrue(Phase5.isContinuePhrase("resume"))
    }

    @Test fun continuePhraseIgnoresCasePunctuationAndSpaces() {
        assertTrue(Phase5.isContinuePhrase("Continue"))
        assertTrue(Phase5.isContinuePhrase("RESUME"))
        assertTrue(Phase5.isContinuePhrase("  চালাও  "))
        assertTrue(Phase5.isContinuePhrase("চালাও!"))
        assertTrue(Phase5.isContinuePhrase("continue."))
        assertTrue(Phase5.isContinuePhrase("আবার   চালাও"))
    }

    @Test fun continuePhraseWordList() {
        assertTrue(Phase5.isContinuePhrase(listOf("চালাও")))
        assertTrue(Phase5.isContinuePhrase(listOf("আবার", "চালাও")))
        assertTrue(Phase5.isContinuePhrase(listOf("continue")))
        assertTrue(Phase5.isContinuePhrase(listOf("resume")))
    }

    // ---------- isContinuePhrase: false ----------

    @Test fun routineCommandIsNotContinuePhrase() {
        // The whole point of the bare-phrase rule: running a named
        // routine is a fresh command, not a resume.
        assertFalse(Phase5.isContinuePhrase("রুটিন চালাও সকালের কাজ"))
        assertFalse(Phase5.isContinuePhrase(listOf("রুটিন", "চালাও", "সকালের", "কাজ")))
        assertFalse(Phase5.isContinuePhrase("routine chalao sokal er kaj"))
    }

    @Test fun randomTaskIsNotContinuePhrase() {
        assertFalse(Phase5.isContinuePhrase("ইউটিউব খোলো"))
        assertFalse(Phase5.isContinuePhrase("open youtube"))
        assertFalse(Phase5.isContinuePhrase("torch jalao"))
        assertFalse(Phase5.isContinuePhrase("আজকের খবর বলো"))
    }

    @Test fun continueWithExtraWordsIsNotContinuePhrase() {
        assertFalse(Phase5.isContinuePhrase("চালাও ইউটিউব"))
        assertFalse(Phase5.isContinuePhrase("continue please"))
        assertFalse(Phase5.isContinuePhrase("resume the video"))
        assertFalse(Phase5.isContinuePhrase("আবার"))
    }

    @Test fun emptyAndStopPhrasesAreNotContinuePhrase() {
        assertFalse(Phase5.isContinuePhrase(""))
        assertFalse(Phase5.isContinuePhrase("   "))
        assertFalse(Phase5.isContinuePhrase(emptyList()))
        assertFalse(Phase5.isContinuePhrase(listOf("")))
        assertFalse(Phase5.isContinuePhrase("থামাও"))
        assertFalse(Phase5.isContinuePhrase("stop"))
    }

    // ---------- capListing ----------

    @Test fun capListingLeavesShortListingUnchanged() {
        assertEquals(listing, Phase5.capListing(listing, listing.length + 100))
        assertEquals(listing, Phase5.capListing(listing, listing.length))
        assertEquals("", Phase5.capListing("", 100))
    }

    @Test fun capListingCapsLengthAndMarksTruncation() {
        val long = listing.repeat(50)
        for (max in listOf(50, 100, 500, 1000)) {
            val capped = Phase5.capListing(long, max)
            assertTrue("max=$max length=${capped.length}", capped.length <= max)
            assertTrue("max=$max capped=$capped", capped.endsWith(Phase5.TRUNCATION_MARKER))
            // The head of the listing survives; only the tail is cut.
            assertTrue("max=$max", long.startsWith(capped.removeSuffix(Phase5.TRUNCATION_MARKER)))
        }
    }

    @Test fun capListingTinyMaxStillCapsLength() {
        val long = listing.repeat(10)
        for (max in listOf(1, 5, Phase5.TRUNCATION_MARKER.length)) {
            val capped = Phase5.capListing(long, max)
            assertTrue("max=$max length=${capped.length}", capped.length <= max)
        }
        assertEquals("", Phase5.capListing(long, 0))
        assertEquals("", Phase5.capListing(long, -10))
    }

    @Test fun capListingDefaultMax() {
        val long = "x".repeat(7000)
        val capped = Phase5.capListing(long)
        assertTrue("length=${capped.length}", capped.length <= 6000)
        assertTrue(capped.endsWith(Phase5.TRUNCATION_MARKER))
        assertEquals(listing, Phase5.capListing(listing))
    }

    // ---------- stepVerdict ----------

    @Test fun stepVerdictChangedIsOk() {
        for (tries in listOf(0, 1, 2, 5)) {
            assertEquals(
                "changed tries=$tries",
                Phase5.Verdict.OK,
                Phase5.stepVerdict(changed = true, noChangeTries = tries),
            )
        }
    }

    @Test fun stepVerdictUnchangedRetriesBelowTwo() {
        assertEquals(Phase5.Verdict.RETRY, Phase5.stepVerdict(changed = false, noChangeTries = 0))
        assertEquals(Phase5.Verdict.RETRY, Phase5.stepVerdict(changed = false, noChangeTries = 1))
    }

    @Test fun stepVerdictUnchangedAsksAtTwoOrMore() {
        for (tries in listOf(2, 3, 10)) {
            assertEquals(
                "unchanged tries=$tries",
                Phase5.Verdict.ASK,
                Phase5.stepVerdict(changed = false, noChangeTries = tries),
            )
        }
    }
}
