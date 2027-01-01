package com.brokotha.core

import java.util.ArrayDeque

// Voxa operator vag (5): task queue — ekta kaj sesh hole porer-ta chole,
// majhe "থামো"/বাতিল bolle cholti ba serial-e thaka kaj thamano jay.
// Pure Kotlin, Android/coroutine nai. CommandEngine ekhono single-flight:
// busy thakle notun command ferot dey. Ei queue sei jaygay bosbe — caller
// command enqueue korbe, queue ekta kore [runner]-ke debe (sadharonoto
// engine.execute), tai engine kokhono eksathe duita command pay na.
// Clean-room, nijer design.

/**
 * Cholti kajer stop token. Prottek task-er alada token, tai ekta kaj
 * thamale porer kaj-e stop goray na. Runner chaile majhe majhe
 * [isStopRequested] dekhe nije theme jete pare; CommandEngine-er khetre
 * token engine porjonto jay na bole queue [FeatureTaskQueue]-er
 * onStopCurrent diye engine.requestStop() dake.
 */
class FeatureStopToken internal constructor() {
    @Volatile
    var isStopRequested: Boolean = false
        private set

    internal fun requestStop() {
        isStopRequested = true
    }
}

enum class FeatureTaskState { QUEUED, RUNNING, DONE, FAILED, STOPPED, CANCELLED }

/** Queue-r bhitore kajer obostha (snapshot-er jonno). */
data class FeatureTaskInfo(
    val id: Long,
    val command: String,
    val state: FeatureTaskState,
)

/** Kaj sesh/batil hole caller ja pay. [messageBangla] user-ke bolar moto. */
data class FeatureTaskResult(
    val id: Long,
    val command: String,
    val state: FeatureTaskState,
    val messageBangla: String,
)

enum class FeatureRejectReason { BLANK, TOO_LONG, FULL, CLOSED }

sealed interface FeatureEnqueueResult {
    /**
     * Kaj serial-e geche. [position] 0 mane ekhoni shuru hocche,
     * 1 mane cholti kajer porei, 2 mane tar pore, evabe.
     */
    data class Accepted(val id: Long, val position: Int, val messageBangla: String) :
        FeatureEnqueueResult

    /** Ek-i dedupKey-r kaj cholche ba serial-e ache; notun-ta neoa hoy ni. */
    data class Duplicate(val existingId: Long, val messageBangla: String) :
        FeatureEnqueueResult

    data class Rejected(val reason: FeatureRejectReason, val messageBangla: String) :
        FeatureEnqueueResult
}

enum class FeatureCancelResult {
    /** Serial-e chilo, soriye deoa hoyeche — cholbe na. */
    QUEUED_CANCELLED,

    /** Cholchilo; thamte bola hoyeche, kaj-ta themei thambe. */
    RUNNING_STOPPING,

    /** Ei id-r kono kaj cholcheo na, serial-eo nai. */
    NOT_FOUND,
}

/**
 * FIFO task queue: ek somoy ekta-i kaj chole, sesh hole porer-ta nijei
 * shuru hoy. Sob method je kono thread theke daka jay.
 *
 * [runner] blocking kaj (jemon CommandEngine.execute); queue-r nijer
 * worker thread-e chole, tai enqueue() songe songe ferot ashe ar fol
 * [onResult]-e jay. [onStopCurrent] cholti kaj thamate daka hoy
 * (jemon engine.requestStop) — eta druto ferot aste hobe; queue porer
 * kaj shuru korar age ei callback sesh howa porjonto opekkha kore, na
 * hole deri kore asha stop porer kaj-ke thamiye dito (stop leak).
 *
 * [maxQueued] holo cholti kaj bad diye serial-e sorbochcho koyta kaj
 * thakbe. Status message-e command-er lekha kokhono jay na (OTP/password
 * fash hote pare bole), sudhu serial number jay.
 */
class FeatureTaskQueue(
    private val runner: (command: String, token: FeatureStopToken) -> String,
    private val onResult: (FeatureTaskResult) -> Unit = {},
    private val onStatus: (String) -> Unit = {},
    private val onStopCurrent: () -> Unit = {},
    private val maxQueued: Int = DEFAULT_MAX_QUEUED,
    private val maxCommandLength: Int = DEFAULT_MAX_COMMAND_LENGTH,
) {
    init {
        require(maxQueued > 0) { "maxQueued positive hote hobe: $maxQueued" }
        require(maxCommandLength > 0) {
            "maxCommandLength positive hote hobe: $maxCommandLength"
        }
    }

    private class Entry(
        val id: Long,
        val command: String,
        val dedupKey: String?,
    ) {
        val token = FeatureStopToken()
        var state: FeatureTaskState = FeatureTaskState.QUEUED

        /** onStopCurrent callback cholche; sesh na hole porer kaj shuru na. */
        var stopCallbackPending: Boolean = false
    }

    private val lock = Object()
    private val queue = ArrayDeque<Entry>()
    private var running: Entry? = null

    /** Worker result callback dicche; sesh na hole awaitIdle idle bolbe na. */
    private var pendingResultDeliveries: Int = 0
    private var nextId: Long = 1L
    private var closed: Boolean = false
    private var worker: Thread? = null

    /**
     * Command serial-e rakho. [dedupKey] dile ek-i key-r kaj cholle ba
     * serial-e thakle notun-ta Duplicate hobe; na dile ek-i command
     * bar bar bola jay ("পেছনে যাও" duibar mane sotti duibar).
     */
    fun enqueue(command: String, dedupKey: String? = null): FeatureEnqueueResult {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) {
            return FeatureEnqueueResult.Rejected(
                FeatureRejectReason.BLANK, "কিছু শুনতে পাইনি, আবার বলুন।",
            )
        }
        if (trimmed.length > maxCommandLength) {
            return FeatureEnqueueResult.Rejected(
                FeatureRejectReason.TOO_LONG, "কাজটা অনেক বড়, ছোট করে বলুন।",
            )
        }
        val key = dedupKey?.trim()?.takeIf { it.isNotEmpty() }
        val result: FeatureEnqueueResult
        synchronized(lock) {
            if (closed) {
                return FeatureEnqueueResult.Rejected(
                    FeatureRejectReason.CLOSED, "এখন আর নতুন কাজ নিচ্ছি না।",
                )
            }
            if (key != null) {
                val existing = running?.takeIf { it.dedupKey == key }
                    ?: queue.firstOrNull { it.dedupKey == key }
                if (existing != null) {
                    return FeatureEnqueueResult.Duplicate(
                        existing.id, "এই কাজটা আগেই বলা হয়েছে, সিরিয়ালে আছে।",
                    )
                }
            }
            if (queue.size >= maxQueued) {
                return FeatureEnqueueResult.Rejected(
                    FeatureRejectReason.FULL,
                    "সিরিয়ালে অনেক কাজ জমে গেছে। একটু পরে আবার বলুন, " +
                        "না হলে “সব বাতিল করো” বলুন।",
                )
            }
            val position = if (running == null && queue.isEmpty()) 0 else queue.size + 1
            val entry = Entry(nextId++, trimmed, key)
            queue.addLast(entry)
            ensureWorkerLocked()
            lock.notifyAll()
            result = FeatureEnqueueResult.Accepted(
                entry.id,
                position,
                if (position == 0) "ঠিক আছে, কাজটা করছি।"
                else "আগের কাজ শেষ হলে এটা করবো — সিরিয়ালে " +
                    "${banglaNumber(position)} নম্বরে রাখলাম।",
            )
        }
        if (result is FeatureEnqueueResult.Accepted && result.position > 0) {
            safeStatus(result.messageBangla)
        }
        return result
    }

    /**
     * Sudhu cholti kaj-ta thamte bolo; serial-er kajgulo cholte thakbe.
     * Kaj na cholle false. Agei thamte bola hoye thakle true, kintu
     * onStopCurrent abar daka hoy na.
     */
    fun stopCurrent(): Boolean {
        val entry = synchronized(lock) {
            val current = running ?: return false
            if (current.token.isStopRequested) return true
            current.token.requestStop()
            current.stopCallbackPending = true
            current
        }
        safeStatus("ঠিক আছে, থামাচ্ছি…")
        try {
            onStopCurrent()
        } catch (e: Exception) {
            // Stop callback bhul korleo token boshe geche; queue atkabe na.
        } finally {
            synchronized(lock) {
                entry.stopCallbackPending = false
                lock.notifyAll()
            }
        }
        return true
    }

    /**
     * Ekta nirdishto kaj batil koro: serial-e thakle soriye dao,
     * cholle thamte bolo.
     */
    fun cancel(id: Long): FeatureCancelResult {
        var cancelled: FeatureTaskResult? = null
        synchronized(lock) {
            val queued = queue.firstOrNull { it.id == id }
            if (queued != null) {
                queue.remove(queued)
                queued.state = FeatureTaskState.CANCELLED
                cancelled = FeatureTaskResult(
                    queued.id, queued.command,
                    FeatureTaskState.CANCELLED, "কাজটা বাতিল করলাম।",
                )
                lock.notifyAll()
            }
        }
        cancelled?.let {
            safeResult(it)
            return FeatureCancelResult.QUEUED_CANCELLED
        }
        val isRunning = synchronized(lock) { running?.id == id }
        if (isRunning && stopCurrent()) return FeatureCancelResult.RUNNING_STOPPING
        return FeatureCancelResult.NOT_FOUND
    }

    /**
     * Serial-e thaka sob kaj batil; cholti kaj cholte thakbe.
     * Koyta batil holo ferot dey.
     */
    fun cancelQueued(): Int {
        val cancelled: List<FeatureTaskResult>
        synchronized(lock) {
            cancelled = queue.map { entry ->
                entry.state = FeatureTaskState.CANCELLED
                FeatureTaskResult(
                    entry.id, entry.command,
                    FeatureTaskState.CANCELLED, "কাজটা বাতিল করলাম।",
                )
            }
            queue.clear()
            lock.notifyAll()
        }
        cancelled.forEach { safeResult(it) }
        if (cancelled.isNotEmpty()) {
            safeStatus("সিরিয়ালের ${banglaNumber(cancelled.size)}টা কাজ বাতিল করলাম।")
        }
        return cancelled.size
    }

    /**
     * "সব থামো": age serial khali kori (na hole cholti-ta thamlei porer-ta
     * shuru hoye jeto), tarpor cholti kaj thamte boli.
     * Serial theke koyta batil holo ferot dey.
     */
    fun stopAll(): Int {
        val cancelled = cancelQueued()
        stopCurrent()
        return cancelled
    }

    /**
     * Queue bondho: notun kaj neoa hobe na, serial batil, cholti kaj
     * thamte bola hobe. Worker thread cholti kaj sesh holei beriye jabe.
     * Bar bar dakleo khoti nai.
     */
    fun shutdown() {
        synchronized(lock) {
            closed = true
            lock.notifyAll()
        }
        cancelQueued()
        stopCurrent()
        synchronized(lock) { lock.notifyAll() }
    }

    /** Cholti + serial-er kajer chobi (copy; bhitore bodlabe na). */
    fun snapshot(): List<FeatureTaskInfo> = synchronized(lock) {
        val list = mutableListOf<FeatureTaskInfo>()
        running?.let { list += FeatureTaskInfo(it.id, it.command, it.state) }
        queue.forEach { list += FeatureTaskInfo(it.id, it.command, it.state) }
        list
    }

    fun queuedCount(): Int = synchronized(lock) { queue.size }

    fun isBusy(): Boolean = synchronized(lock) { running != null || queue.isNotEmpty() }

    /**
     * Sob kaj sesh + sesh result callback pouchano porjonto opekkha;
     * somoy periye gele false. onResult callback-er bhitore theke dakben
     * na — nijer result pouchano sesh howar opekkhay atke jabe.
     */
    fun awaitIdle(timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        synchronized(lock) {
            while (running != null || queue.isNotEmpty() ||
                pendingResultDeliveries > 0
            ) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0) return false
                lock.wait(remaining)
            }
            return true
        }
    }

    // ---- worker ----

    private fun ensureWorkerLocked() {
        val current = worker
        if (current != null && current.isAlive) return
        val thread = Thread({ workerLoop() }, "voxa-task-queue")
        thread.isDaemon = true
        worker = thread
        thread.start()
    }

    private fun workerLoop() {
        while (true) {
            val entry: Entry
            synchronized(lock) {
                while (queue.isEmpty()) {
                    if (closed) {
                        worker = null
                        lock.notifyAll()
                        return
                    }
                    lock.wait()
                }
                entry = queue.removeFirst()
                entry.state = FeatureTaskState.RUNNING
                running = entry
                lock.notifyAll()
            }

            // Ekta kaj bhul korle (exception) queue morbe na: FAILED bole
            // porer kaj cholbe. Error dhori na — seta lukano uchit na.
            var failure: Exception? = null
            val message = try {
                runner(entry.command, entry.token)
            } catch (e: Exception) {
                failure = e
                ""
            }
            val state = when {
                entry.token.isStopRequested -> FeatureTaskState.STOPPED
                failure != null -> FeatureTaskState.FAILED
                else -> FeatureTaskState.DONE
            }
            entry.state = state
            val result = FeatureTaskResult(
                entry.id,
                entry.command,
                state,
                when {
                    message.isNotBlank() -> message
                    state == FeatureTaskState.STOPPED -> "ঠিক আছে, কাজ থামিয়ে দিলাম।"
                    state == FeatureTaskState.FAILED -> "কাজটা করতে পারলাম না।"
                    else -> "হয়ে গেছে।"
                },
            )

            // Stop callback sesh na hole porer kaj shuru na (stop leak
            // atkano). running ekhono ei entry-i, tai majhe asa stop
            // ei kaj-ei lage, porer-tay na.
            synchronized(lock) {
                while (entry.stopCallbackPending) lock.wait()
                if (running === entry) running = null
                pendingResultDeliveries++
                lock.notifyAll()
            }
            try {
                safeResult(result)
            } finally {
                synchronized(lock) {
                    pendingResultDeliveries--
                    lock.notifyAll()
                }
            }
        }
    }

    // Callback bhul korle queue/worker thambe na.
    private fun safeResult(result: FeatureTaskResult) {
        try {
            onResult(result)
        } catch (e: Exception) {
            // Caller-er bhul queue-r gaye lagbe na.
        }
    }

    private fun safeStatus(message: String) {
        try {
            onStatus(message)
        } catch (e: Exception) {
            // Status na geleo kaj cholbe.
        }
    }

    private fun banglaNumber(value: Int): String =
        value.toString().map { ch -> if (ch in '0'..'9') '০' + (ch - '0') else ch }
            .joinToString("")

    companion object {
        const val DEFAULT_MAX_QUEUED = 10
        const val DEFAULT_MAX_COMMAND_LENGTH = 1000
    }
}
