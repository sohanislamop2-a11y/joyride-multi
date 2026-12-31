package inc.`fun`.joyride.agent

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

/**
 * The 3-Gemini-key vault design, pinned against a fake runner (no network, no real key):
 * each key is a slot with its own identity (gemini#1, gemini#2, gemini#3), requests rotate
 * round-robin across the slots, and a limit or a wrong key moves to the next slot instead
 * of resting or killing the whole Gemini provider.
 */
class KeyVaultRotationTest {
    private val noon = Instant.parse("2026-12-24T12:00:00Z").toEpochMilli()
    private var clock = noon
    private val book = object : RestBook {
        val rests = mutableMapOf<String, Long>()
        override fun until(name: String) = rests[name] ?: 0
        override fun rest(name: String, until: Long) { rests[name] = until }
    }
    private val asked = mutableListOf<Int>()
    private val keysSeen = mutableMapOf<Int, String>()
    private val waits = mutableListOf<Long>()

    private fun gemini(slot: Int) = LlmConfig(
        LlmProvider.GEMINI, LlmProvider.GEMINI.baseUrl, LlmProvider.GEMINI.defaultModel,
        "fake-key-$slot", vision = true, speak = true, slot = slot,
    )
    private fun threeKeys() = LlmPlan(listOf(gemini(1), gemini(2), gemini(3)), true)
    private fun limit(ms: Long = 3_600_000) = LlmException("limit", 429, Failure.LIMIT, clock + ms)
    private fun fail(why: Failure) = LlmException(why.name, 0, why)

    /** Answers with the slot's identity, unless a failure is listed for that slot. */
    private fun router(plan: LlmPlan, fails: Map<Int, () -> LlmException> = emptyMap()) =
        LlmRouter(plan, book, { config ->
            object : Runner {
                override val vision = true
                override fun cancel() {}
                override fun complete(system: String, messages: List<Message>): String {
                    asked += config.slot
                    keysSeen[config.slot] = config.key
                    fails[config.slot]?.let { throw it() }
                    return system
                }
            }
        }, { emptyList() }, { clock }, { waits += it; clock += it })

    private fun LlmRouter.ask() = complete({ "from " + it.identity }, listOf(Message(Role.USER, "x")))
    private fun refused(body: () -> Unit): LlmException =
        try { body(); throw AssertionError("Expected a failure") } catch (e: LlmException) { e }

    @Test fun slotAndIdentityNameEachKeyWithoutShowingIt() {
        assertEquals("gemini#1", gemini(1).identity)
        assertEquals("gemini#2", gemini(2).identity)
        assertEquals("gemini#3", gemini(3).identity)
        assertEquals(2, gemini(2).slot)
        // Code written before slots existed still means the first key.
        val old = LlmConfig(LlmProvider.GEMINI, LlmProvider.GEMINI.baseUrl, LlmProvider.GEMINI.defaultModel, "fake-key-1")
        assertEquals(1, old.slot)
        assertEquals("gemini#1", old.identity)
        // Trying another model on the same key keeps the slot, the key and the switches.
        val other = gemini(3).with("gemini-3.6-flash")
        assertEquals("gemini-3.6-flash", other.model)
        assertEquals(3, other.slot)
        assertEquals("gemini#3", other.identity)
        assertEquals("fake-key-3", other.key)
        assertTrue(other.vision)
        assertTrue(other.speak)
        assertFalse("A config must never print its key", gemini(1).toString().contains("fake-key-1"))
    }

    @Test fun requestsRotateRoundRobinAcrossTheThreeKeys() {
        val router = router(threeKeys())
        val answers = List(4) { router.ask() }
        assertEquals(listOf("from gemini#1", "from gemini#2", "from gemini#3", "from gemini#1"), answers.map { it.text })
        assertEquals(listOf(1, 2, 3, 1), answers.map { it.config.slot })
        assertEquals(listOf(1, 2, 3, 1), asked)
        // Each slot really carries its own key, not a copy of the first.
        assertEquals(mapOf(1 to "fake-key-1", 2 to "fake-key-2", 3 to "fake-key-3"), keysSeen)
    }

    @Test fun aLimitOnKey1IsAnsweredByKey2() {
        val router = router(threeKeys(), mapOf(1 to { limit() }))
        val answer = router.ask()
        assertEquals("from gemini#2", answer.text)
        assertEquals(2, answer.config.slot)
        assertEquals(listOf(1, 2), asked)
        // Only key 1 rests. Resting "gemini" as a whole would block keys 2 and 3 too.
        assertTrue("Key 1's rest is remembered by its identity", book.rests.keys.any { "gemini#1" in it })
        assertFalse("Key 2 did nothing wrong", book.rests.keys.any { "gemini#2" in it })
    }

    @Test fun aRestedKeyIsSkippedByTheNextSession() {
        router(threeKeys(), mapOf(1 to { limit() })).ask()
        asked.clear()
        val answer = router(threeKeys()).ask()
        assertEquals("from gemini#2", answer.text)
        assertEquals(listOf(2), asked)
    }

    @Test fun aWrongKeyFallsToTheNextKey() {
        val one = router(threeKeys(), mapOf(1 to { fail(Failure.AUTH) }))
        assertEquals("from gemini#2", one.ask().text)
        assertEquals(listOf(1, 2), asked)
        // Two wrong keys still leave the third: auth kills a slot, not the provider.
        asked.clear()
        val two = router(threeKeys(), mapOf(1 to { fail(Failure.AUTH) }, 2 to { fail(Failure.AUTH) }))
        assertEquals("from gemini#3", two.ask().text)
        assertEquals(listOf(1, 2, 3), asked)
    }

    @Test fun allThreeLimitedReportsTheEarliestRestTime() {
        val router = router(threeKeys(), mapOf(
            1 to { limit(3 * 3_600_000L) },
            2 to { limit(3_600_000L) },
            3 to { limit(2 * 3_600_000L) },
        ))
        val e = refused { router.ask() }
        assertEquals(Failure.LIMIT, e.failure)
        assertEquals("Each key is tried once, never in a loop", listOf(1, 2, 3), asked)
        assertTrue("The user is told when a key is back: ${e.message}", "ready again" in e.message.orEmpty())
        assertTrue("Key 2 rests the shortest: ${e.message}", "1 h" in e.message.orEmpty())
        assertTrue("An hour is reported, not waited out", waits.isEmpty())
    }

    @Test fun aRefusedRequestIsNeverTakenToAnotherKey() {
        val router = router(threeKeys(), mapOf(1 to { fail(Failure.DECLINED) }))
        assertEquals(Failure.DECLINED, refused { router.ask() }.failure)
        assertEquals(listOf(1), asked)
    }

    @Test fun oneKeyAloneStillWorks() {
        val router = router(LlmPlan(listOf(gemini(2)), true))
        assertEquals("from gemini#2", router.ask().text)
        assertEquals(listOf(2), asked)
    }
}
