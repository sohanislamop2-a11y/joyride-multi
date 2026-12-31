package inc.`fun`.joyride.agent

/** One model, wherever it runs. Call from a background thread. */
internal interface Runner {
    val vision: Boolean
    fun complete(system: String, messages: List<Message>): String
    /** Unblock a call in flight, from any thread. */
    fun cancel()
}

/** Remembers which models are resting, so the next session starts with one that works. */
internal interface RestBook {
    fun until(name: String): Long
    fun rest(name: String, until: Long)
}

internal class Answer(val text: String, val config: LlmConfig)

/** The chosen AI first, then the user's other AIs in the order to try them. */
internal class LlmPlan(val configs: List<LlmConfig>, val autoSwitch: Boolean) {
    val main get() = configs.first()
    override fun toString() = "LlmPlan(${configs.joinToString { LlmRouter.identity(it) }})"
}

/**
 * Keeps a task going when a limit is reached: first the same provider's other keys, then its
 * other models, then the next provider the user set up. Each step starts from the user's own
 * choice again once it has rested.
 */
internal class LlmRouter(
    private val plan: LlmPlan,
    private val book: RestBook,
    private val open: (LlmConfig) -> Runner,
    private val models: (LlmConfig) -> List<LlmClient.Model>,
    private val now: () -> Long = System::currentTimeMillis,
    private val pause: (Long) -> Unit = { Thread.sleep(it) },
    /** Told once a different model has actually answered. No reason means the first choice is back. */
    private val switched: (from: LlmConfig, to: LlmConfig, why: Failure?) -> Unit = { _, _, _ -> },
) {
    private val runners = mutableMapOf<String, Runner>()
    // Backup models per identity (gemini#1, gemini#2, ...): each key may see a different list.
    private val lists = mutableMapOf<String, List<LlmConfig>>()
    // Wrong keys and unusable models are only skipped until the session ends. The user may fix them.
    private val dead = mutableSetOf<String>()
    @Volatile private var running: Runner? = null
    @Volatile private var closed = false
    @Volatile var current: LlmConfig = plan.main
        private set

    /** Whether the next request should carry a picture. */
    val vision get() = (runners[name(current)]?.vision ?: current.vision)

    fun complete(system: (LlmConfig) -> String, messages: List<Message>): Answer {
        var waited = false
        var last: LlmException? = null
        var why: Failure? = null
        while (true) {
            if (closed) throw LlmException("Stopped.")
            val pick = next() ?: run {
                val ready = soonest()
                val wait = ready?.first?.minus(now())
                if (wait != null && !waited && wait <= PATIENCE_MS) {
                    waited = true
                    pause(wait.coerceAtLeast(0) + 200)
                    null
                } else throw giveUp(last, ready, wait)
            } ?: continue
            val runner = synchronized(runners) { runners.getOrPut(name(pick)) { open(pick) } }
            running = runner
            try {
                val text = runner.complete(system(pick), messages)
                val from = current
                current = pick
                if (name(pick) != name(from)) switched(from, pick, why)
                return Answer(text, pick)
            } catch (e: LlmException) {
                if (closed || !plan.autoSwitch || !skip(pick, e)) throw e
                last = e
                if (why == null) why = e.failure
            } finally { running = null }
        }
    }

    /** Set the model aside. False when switching would not help or would not be right. */
    private fun skip(pick: LlmConfig, e: LlmException): Boolean {
        val model = name(pick)
        // One key's trouble must not sideline the user's other keys for the same provider:
        // account-level failures rest or kill this identity only (gemini#1, not all of Gemini),
        // so rotation moves on to the next key.
        val identity = LlmRouter.identity(pick)
        // Models taken from a list were never tested. A refusal of the request itself only rules out that one.
        val guessed = plan.configs.none { name(it) == model }
        when (e.failure) {
            Failure.LIMIT -> book.rest(model, e.until ?: (now() + 60_000))
            Failure.SERVER -> book.rest(model, now() + 60_000)
            Failure.CREDIT -> book.rest(identity, now() + 3_600_000)
            Failure.AUTH -> dead += identity
            Failure.MISSING -> dead += model
            Failure.NETWORK -> {
                if (plan.configs.size == 1) return false
                book.rest(identity, now() + 30_000)
            }
            Failure.DECLINED -> return false
            Failure.OTHER -> if (guessed) dead += model else return false
        }
        return true
    }

    private fun next(): LlmConfig? = candidates().firstOrNull { !isDead(it) && readyAt(it) <= now() }

    // Lazy on purpose: a key's model list is only fetched once its chosen model is unavailable.
    private fun candidates(): Sequence<LlmConfig> = sequence {
        // Consecutive configs of one provider are its separate keys (gemini#1, #2, #3). Their
        // chosen models all come before any backup model, so a limit on one key rotates to the
        // next key instead of spending more calls on the limited key. Backups still precede the
        // next provider, as before.
        val sameProvider = mutableListOf<LlmConfig>()
        for ((index, config) in plan.configs.withIndex()) {
            yield(config)
            if (!plan.autoSwitch) return@sequence
            sameProvider += config
            if (plan.configs.getOrNull(index + 1)?.provider == config.provider) continue
            for (member in sameProvider) {
                val identity = LlmRouter.identity(member)
                if (identity !in dead && !(resting(identity) && member.provider != LlmProvider.OPENROUTER))
                    yieldAll(backups(member))
            }
            sameProvider.clear()
        }
    }

    private fun backups(config: LlmConfig): List<LlmConfig> = lists.getOrPut(identity(config)) {
        if (config.provider == LlmProvider.ON_PHONE) return@getOrPut emptyList()
        val all = runCatching { models(config) }.getOrDefault(emptyList())
        Backups.order(config.provider, config.model, all, config.vision).map(config::with)
    }

    private fun resting(name: String) = book.until(name) > now()

    private fun readyAt(config: LlmConfig): Long {
        // OpenRouter's free models keep working without credit. The account rest is this
        // key's alone, so a resting gemini#1 never holds back gemini#2 or gemini#3.
        val account = if (config.provider == LlmProvider.OPENROUTER && config.model.endsWith(":free")) 0L
            else book.until(identity(config))
        return maxOf(account, book.until(name(config)))
    }

    private fun isDead(config: LlmConfig) = identity(config) in dead || name(config) in dead

    private fun soonest() = candidates().filterNot(::isDead).map { readyAt(it) to it }.minByOrNull { it.first }

    private fun giveUp(last: LlmException?, ready: Pair<Long, LlmConfig>?, wait: Long?): LlmException {
        if (ready == null || wait == null) return last ?: LlmException("No AI is set up. Choose one in the app.")
        // A single model with its own explanation needs no summary.
        if (last != null && last.failure !in listOf(Failure.LIMIT, Failure.CREDIT)) return last
        return LlmException("Every model has reached its limit. ${ready.second.model} is ready again in " +
            Limits.spoken(wait.coerceAtLeast(1000)) + ".", failure = Failure.LIMIT)
    }

    fun close() {
        closed = true
        running?.cancel()
        synchronized(runners) { runners.values.toList() }.forEach { it.cancel() }
    }

    companion object {
        /** A short limit is cheaper to sit out than to fail the task. */
        const val PATIENCE_MS = 45_000L

        /** One key of a provider: gemini#1, gemini#2, gemini#3; unslotted providers keep their id. */
        fun identity(config: LlmConfig) = config.identity

        /** Unique per key and model, so rests and runners never leak between keys. */
        fun name(config: LlmConfig) = identity(config) + "/" + config.model
    }
}
