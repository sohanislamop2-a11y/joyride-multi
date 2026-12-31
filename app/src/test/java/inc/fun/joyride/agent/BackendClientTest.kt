package inc.`fun`.joyride.agent

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException

/** Bro Backend contract: primary endpoint, pairing-token header, backup fallback, Bangla errors. */
class BackendClientTest {
    private class Fake(vararg replies: Any) : Http {
        val calls = mutableListOf<HttpCall>()
        private val queue = ArrayDeque(replies.toList())
        override fun send(call: HttpCall): HttpReply {
            calls += call
            return when (val next = queue.removeFirst()) {
                is HttpReply -> next
                is IOException -> throw next
                else -> error("Unexpected")
            }
        }
        override fun cancel() {}
    }

    private val screen = listOf(
        Message(Role.USER, "first"), Message(Role.ASSISTANT, "{}"),
        Message(Role.USER, "now\nScreen listing", "SlBFRw=="))
    private fun backend(http: Http, key: String = "pair-1", backup: String = "") = LlmClient(
        LlmConfig(LlmProvider.BRO_BACKEND, LlmProvider.BRO_BACKEND.baseUrl, "fast", key,
            vision = false, backupUrl = backup),
        http, pause = {})
    private fun fails(body: () -> Unit): LlmException =
        try { body(); throw AssertionError("Expected a failure") } catch (e: LlmException) { e }

    @Test fun primaryEndpointTokenHeaderAndTextOnlyBody() {
        val http = Fake(HttpReply(200, """{"text":"hi","provider":"base44"}"""))
        assertEquals("hi", backend(http).complete("sys", screen))
        val call = http.calls.single()
        assertEquals("https://your0ai1is2here.base44.app/functions/broAi", call.url)
        assertEquals("Bearer pair-1", call.headers["Authorization"])
        val body = JSONObject(call.body!!)
        assertEquals("now", body.getString("task"))
        assertEquals("Screen listing", body.getString("screenText"))
        assertEquals("fast", body.getString("model"))
        assertFalse("screenshot must never ride along", call.body!!.contains("SlBFRw=="))
    }

    @Test fun backupEndpointTakesOverWhenPrimaryIsDown() {
        // A 503 is retried on the primary (4 tries) before the backup is tried.
        val down = HttpReply(503, """{"error":"AI এখন বিশ্রামে আছে","code":"ALL_KEYS_BUSY"}""")
        val http = Fake(down, down, down, down,
            HttpReply(200, """{"text":"backup hi","provider":"lovable"}"""))
        assertEquals("backup hi", backend(http, backup = "https://backup.example/functions/bro-ai")
            .complete("sys", screen))
        assertEquals(5, http.calls.size)
        assertEquals("https://backup.example/functions/bro-ai", http.calls.last().url)
        assertEquals("Bearer pair-1", http.calls.last().headers["Authorization"])
    }

    @Test fun backendFailuresSpeakBangla() {
        val unauthorized = fails { backend(Fake(HttpReply(401,
            """{"error":"অনুমতি মেলেনি।","code":"UNAUTHORIZED"}"""))).complete("s", screen) }
        assertEquals(401, unauthorized.status)
        assertTrue(unauthorized.message!!.startsWith("Pairing token মিলছে না"))

        val notDeployed = fails { backend(Fake(HttpReply(404,
            """{"message":"Backend function 'broAi' not found or not deployed"}"""))).complete("s", screen) }
        assertTrue(notDeployed.message!!.contains("এখনো চালু হয়নি"))
        assertFalse("platform English must not leak", notDeployed.message!!.contains("not found"))

        val busy = HttpReply(503, """{"error":"সার্ভারে AI চাবি বসানো নেই","code":"NO_KEYS"}""")
        val unavailable = fails { backend(Fake(busy, busy, busy, busy)).complete("s", screen) }
        assertEquals(503, unavailable.status)
        assertTrue(unavailable.message!!.contains("সার্ভারের AI এখন পাওয়া যাচ্ছে না (HTTP 503)"))
        assertTrue(unavailable.message!!.contains("সার্ভারে AI চাবি বসানো নেই"))

        val offline = fails { backend(Fake(UnknownHostException("x"))).complete("s", screen) }
        assertTrue(offline.message!!.contains("সার্ভারে পৌঁছাতে পারছি না"))
    }

    @Test fun missingTokenAsksInBanglaWithoutAnyCall() {
        val http = Fake()
        val error = fails { backend(http, key = "").complete("s", screen) }
        assertTrue(error.message!!.contains("pairing token বসান"))
        assertTrue(error.message!!.contains("লোকাল কমান্ড"))
        assertTrue(http.calls.isEmpty())
    }
}
