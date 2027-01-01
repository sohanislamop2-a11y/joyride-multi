package com.brokotha.core

import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

// FeatureTaskQueue self-test: kotlinc diye FeatureTaskQueue.kt-er sathe
// compile kore main chalalei bujha jabe queue thik ache kina.
// Existing test file-gulo choya hoy nai, tai alada file-e alada main
// (QualityHelperSelfTest-er eki style).
fun main() {
    var pass = 0
    fun check(name: String, ok: Boolean) {
        check(ok) { "FAIL: $name" }
        pass++
        println("PASS: $name")
    }

    fun accepted(result: FeatureEnqueueResult): FeatureEnqueueResult.Accepted {
        check(result is FeatureEnqueueResult.Accepted) { "FAIL: expected Accepted, got $result" }
        return result as FeatureEnqueueResult.Accepted
    }

    // 1) FIFO + sequential: ekta sesh na hole porer-ta shuru hoy na.
    run {
        val started = Collections.synchronizedList(mutableListOf<String>())
        val finished = Collections.synchronizedList(mutableListOf<String>())
        val concurrent = AtomicInteger(0)
        val maxConcurrent = AtomicInteger(0)
        val firstGate = CountDownLatch(1)
        val firstStarted = CountDownLatch(1)
        val results = Collections.synchronizedList(mutableListOf<FeatureTaskResult>())
        val queue = FeatureTaskQueue(
            runner = { command, _ ->
                val now = concurrent.incrementAndGet()
                maxConcurrent.updateAndGet { maxOf(it, now) }
                started += command
                if (command == "kaj-1") {
                    firstStarted.countDown()
                    firstGate.await(5, TimeUnit.SECONDS)
                }
                finished += command
                concurrent.decrementAndGet()
                "done $command"
            },
            onResult = { results += it },
        )
        val a = accepted(queue.enqueue("kaj-1"))
        check("first position 0", a.position == 0)
        check("first started", firstStarted.await(5, TimeUnit.SECONDS))
        val b = accepted(queue.enqueue("kaj-2"))
        val c = accepted(queue.enqueue("kaj-3"))
        check("queued positions", b.position == 1 && c.position == 2)
        check("queued count", queue.queuedCount() == 2)
        check("snapshot size", queue.snapshot().size == 3)
        check(
            "snapshot states",
            queue.snapshot().map { it.state } == listOf(
                FeatureTaskState.RUNNING,
                FeatureTaskState.QUEUED,
                FeatureTaskState.QUEUED,
            ),
        )
        Thread.sleep(100)
        check("second not started early", started.toList() == listOf("kaj-1"))
        firstGate.countDown()
        check("await idle", queue.awaitIdle(5_000))
        check("fifo order", finished.toList() == listOf("kaj-1", "kaj-2", "kaj-3"))
        check("never concurrent", maxConcurrent.get() == 1)
        check(
            "all done results",
            results.map { it.state } == List(3) { FeatureTaskState.DONE },
        )
        check("stop idle false", !queue.stopCurrent())
        queue.shutdown()
    }

    // 2) stopCurrent: cholti thambe, serial-er porer-ta cholbe,
    //    stop porer kaj-e gorabe na (alada token).
    run {
        val stopCalls = AtomicInteger(0)
        val secondTokenStopped = Collections.synchronizedList(mutableListOf<Boolean>())
        val firstStarted = CountDownLatch(1)
        val results = Collections.synchronizedList(mutableListOf<FeatureTaskResult>())
        lateinit var queue: FeatureTaskQueue
        queue = FeatureTaskQueue(
            runner = { command, token ->
                if (command == "lomba-kaj") {
                    firstStarted.countDown()
                    val deadline = System.currentTimeMillis() + 5_000
                    while (!token.isStopRequested &&
                        System.currentTimeMillis() < deadline
                    ) {
                        Thread.sleep(5)
                    }
                    ""
                } else {
                    secondTokenStopped += token.isStopRequested
                    "done $command"
                }
            },
            onResult = { results += it },
            onStopCurrent = { stopCalls.incrementAndGet() },
        )
        accepted(queue.enqueue("lomba-kaj"))
        check("long started", firstStarted.await(5, TimeUnit.SECONDS))
        accepted(queue.enqueue("porer-kaj"))
        check("stop current true", queue.stopCurrent())
        check("stop again still true", queue.stopCurrent())
        check("await idle after stop", queue.awaitIdle(5_000))
        check("stop callback once", stopCalls.get() == 1)
        check(
            "stopped then done",
            results.map { it.state } == listOf(
                FeatureTaskState.STOPPED, FeatureTaskState.DONE,
            ),
        )
        check("stop did not leak", secondTokenStopped.toList() == listOf(false))
        queue.shutdown()
    }

    // 3) cancel(id): serial-er kaj batil, cholbe na; ojana id NOT_FOUND.
    run {
        val ran = Collections.synchronizedList(mutableListOf<String>())
        val gate = CountDownLatch(1)
        val startedLatch = CountDownLatch(1)
        val results = Collections.synchronizedList(mutableListOf<FeatureTaskResult>())
        val queue = FeatureTaskQueue(
            runner = { command, _ ->
                ran += command
                if (command == "kaj-1") {
                    startedLatch.countDown()
                    gate.await(5, TimeUnit.SECONDS)
                }
                "done"
            },
            onResult = { results += it },
        )
        accepted(queue.enqueue("kaj-1"))
        check("cancel-test first started", startedLatch.await(5, TimeUnit.SECONDS))
        val second = accepted(queue.enqueue("kaj-2"))
        accepted(queue.enqueue("kaj-3"))
        check(
            "cancel queued",
            queue.cancel(second.id) == FeatureCancelResult.QUEUED_CANCELLED,
        )
        check("cancel unknown", queue.cancel(9999L) == FeatureCancelResult.NOT_FOUND)
        gate.countDown()
        check("await idle cancel", queue.awaitIdle(5_000))
        check("cancelled never ran", ran.toList() == listOf("kaj-1", "kaj-3"))
        check(
            "cancelled result present",
            results.any {
                it.id == second.id && it.state == FeatureTaskState.CANCELLED
            },
        )
        queue.shutdown()
    }

    // 4) cancelQueued: serial khali, cholti cholte thake.
    //    stopAll: serial khali + cholti thame, porer kichu chole na.
    run {
        val ran = Collections.synchronizedList(mutableListOf<String>())
        val gate = CountDownLatch(1)
        val startedLatch = CountDownLatch(1)
        val queue = FeatureTaskQueue(
            runner = { command, _ ->
                ran += command
                if (command == "kaj-1") {
                    startedLatch.countDown()
                    gate.await(5, TimeUnit.SECONDS)
                }
                "done"
            },
        )
        accepted(queue.enqueue("kaj-1"))
        check("cancelQueued first started", startedLatch.await(5, TimeUnit.SECONDS))
        accepted(queue.enqueue("kaj-2"))
        accepted(queue.enqueue("kaj-3"))
        check("cancelQueued count", queue.cancelQueued() == 2)
        check("queue empty after cancelQueued", queue.queuedCount() == 0)
        gate.countDown()
        check("await idle cancelQueued", queue.awaitIdle(5_000))
        check("only first ran", ran.toList() == listOf("kaj-1"))
        queue.shutdown()
    }
    run {
        val ran = Collections.synchronizedList(mutableListOf<String>())
        val startedLatch = CountDownLatch(1)
        val results = Collections.synchronizedList(mutableListOf<FeatureTaskResult>())
        val queue = FeatureTaskQueue(
            runner = { command, token ->
                ran += command
                if (command == "kaj-1") {
                    startedLatch.countDown()
                    val deadline = System.currentTimeMillis() + 5_000
                    while (!token.isStopRequested &&
                        System.currentTimeMillis() < deadline
                    ) {
                        Thread.sleep(5)
                    }
                }
                ""
            },
            onResult = { results += it },
        )
        accepted(queue.enqueue("kaj-1"))
        check("stopAll first started", startedLatch.await(5, TimeUnit.SECONDS))
        accepted(queue.enqueue("kaj-2"))
        accepted(queue.enqueue("kaj-3"))
        check("stopAll cancelled count", queue.stopAll() == 2)
        check("await idle stopAll", queue.awaitIdle(5_000))
        check("stopAll queued never ran", ran.toList() == listOf("kaj-1"))
        check(
            "stopAll states",
            results.count { it.state == FeatureTaskState.CANCELLED } == 2 &&
                results.count { it.state == FeatureTaskState.STOPPED } == 1,
        )
        queue.shutdown()
    }

    // 5) Ekta kaj exception dile porer-ta tobu chole (FAILED, queue more na).
    //    onResult nije exception dileo porer kaj chole.
    run {
        val results = Collections.synchronizedList(mutableListOf<FeatureTaskResult>())
        val queue = FeatureTaskQueue(
            runner = { command, _ ->
                if (command == "bhul-kaj") throw RuntimeException("boom")
                "done $command"
            },
            onResult = { result ->
                results += result
                if (result.command == "bhul-kaj") throw RuntimeException("callback boom")
            },
        )
        accepted(queue.enqueue("bhul-kaj"))
        accepted(queue.enqueue("valo-kaj"))
        check("await idle exception", queue.awaitIdle(5_000))
        check(
            "failed then done",
            results.map { it.state } == listOf(
                FeatureTaskState.FAILED, FeatureTaskState.DONE,
            ),
        )
        queue.shutdown()
    }

    // 6) Capacity full, khali command, dedupKey, key chara ek-i command abar.
    run {
        val gate = CountDownLatch(1)
        val startedLatch = CountDownLatch(1)
        val ran = Collections.synchronizedList(mutableListOf<String>())
        val queue = FeatureTaskQueue(
            runner = { command, _ ->
                ran += command
                if (ran.size == 1) {
                    startedLatch.countDown()
                    gate.await(5, TimeUnit.SECONDS)
                }
                "done"
            },
            maxQueued = 2,
        )
        check(
            "blank rejected",
            (queue.enqueue("   ") as? FeatureEnqueueResult.Rejected)?.reason ==
                FeatureRejectReason.BLANK,
        )
        accepted(queue.enqueue("pechone jao"))
        check("capacity first started", startedLatch.await(5, TimeUnit.SECONDS))
        // Key chara ek-i command abar bola jay (sotti duibar pechone jawa).
        accepted(queue.enqueue("pechone jao"))
        val keyed = accepted(queue.enqueue("youtube kholo", dedupKey = "youtube"))
        check(
            "duplicate key",
            (queue.enqueue("youtube kholo", dedupKey = "youtube")
                as? FeatureEnqueueResult.Duplicate)?.existingId == keyed.id,
        )
        check(
            "full rejected",
            (queue.enqueue("aro ekta kaj") as? FeatureEnqueueResult.Rejected)
                ?.reason == FeatureRejectReason.FULL,
        )
        gate.countDown()
        check("await idle capacity", queue.awaitIdle(5_000))
        check(
            "repeat command ran twice",
            ran.toList() == listOf("pechone jao", "pechone jao", "youtube kholo"),
        )
        queue.shutdown()
    }

    // 7) cancel(running id) = thamte bola.
    run {
        val startedLatch = CountDownLatch(1)
        val results = Collections.synchronizedList(mutableListOf<FeatureTaskResult>())
        val queue = FeatureTaskQueue(
            runner = { _, token ->
                startedLatch.countDown()
                val deadline = System.currentTimeMillis() + 5_000
                while (!token.isStopRequested &&
                    System.currentTimeMillis() < deadline
                ) {
                    Thread.sleep(5)
                }
                ""
            },
            onResult = { results += it },
        )
        val runningTask = accepted(queue.enqueue("cholti-kaj"))
        check("cancel-running started", startedLatch.await(5, TimeUnit.SECONDS))
        check(
            "cancel running",
            queue.cancel(runningTask.id) == FeatureCancelResult.RUNNING_STOPPING,
        )
        check("await idle cancel-running", queue.awaitIdle(5_000))
        check(
            "cancel running stopped",
            results.map { it.state } == listOf(FeatureTaskState.STOPPED),
        )
        queue.shutdown()
    }

    // 8) Stop callback deri korleo porer kaj age shuru hobe na
    //    (na hole engine.requestStop porer kaj-ke thamiye dito).
    run {
        val events = Collections.synchronizedList(mutableListOf<String>())
        val startedLatch = CountDownLatch(1)
        val queue = FeatureTaskQueue(
            runner = { command, token ->
                if (command == "kaj-1") {
                    startedLatch.countDown()
                    val deadline = System.currentTimeMillis() + 5_000
                    while (!token.isStopRequested &&
                        System.currentTimeMillis() < deadline
                    ) {
                        Thread.sleep(5)
                    }
                    events += "kaj-1-sesh"
                } else {
                    events += "kaj-2-shuru"
                }
                ""
            },
            onStopCurrent = {
                events += "stop-callback-shuru"
                Thread.sleep(200)
                events += "stop-callback-sesh"
            },
        )
        accepted(queue.enqueue("kaj-1"))
        check("barrier first started", startedLatch.await(5, TimeUnit.SECONDS))
        accepted(queue.enqueue("kaj-2"))
        check("barrier stop", queue.stopCurrent())
        check("await idle barrier", queue.awaitIdle(5_000))
        val order = events.toList()
        check(
            "next starts after stop callback",
            order.indexOf("stop-callback-sesh") in 0 until order.indexOf("kaj-2-shuru"),
        )
        queue.shutdown()
    }

    // 9) Shutdown: serial batil, cholti thame, notun kaj CLOSED.
    run {
        val startedLatch = CountDownLatch(1)
        val ran = Collections.synchronizedList(mutableListOf<String>())
        val queue = FeatureTaskQueue(
            runner = { command, token ->
                ran += command
                if (command == "kaj-1") {
                    startedLatch.countDown()
                    val deadline = System.currentTimeMillis() + 5_000
                    while (!token.isStopRequested &&
                        System.currentTimeMillis() < deadline
                    ) {
                        Thread.sleep(5)
                    }
                }
                ""
            },
        )
        accepted(queue.enqueue("kaj-1"))
        check("shutdown first started", startedLatch.await(5, TimeUnit.SECONDS))
        accepted(queue.enqueue("kaj-2"))
        queue.shutdown()
        check("await idle shutdown", queue.awaitIdle(5_000))
        check("shutdown queued never ran", ran.toList() == listOf("kaj-1"))
        check(
            "enqueue after shutdown closed",
            (queue.enqueue("notun kaj") as? FeatureEnqueueResult.Rejected)
                ?.reason == FeatureRejectReason.CLOSED,
        )
        queue.shutdown() // abar dakleo khoti nai
        check("shutdown idempotent", true)
    }

    // 10) Onek thread eksathe enqueue: sob kaj ekbar korei chole,
    //     eksathe duita kokhono na.
    run {
        val total = 30
        val ran = Collections.synchronizedList(mutableListOf<String>())
        val concurrent = AtomicInteger(0)
        val maxConcurrent = AtomicInteger(0)
        val queue = FeatureTaskQueue(
            runner = { command, _ ->
                val now = concurrent.incrementAndGet()
                maxConcurrent.updateAndGet { maxOf(it, now) }
                Thread.sleep(2)
                ran += command
                concurrent.decrementAndGet()
                "done"
            },
            maxQueued = total,
        )
        val threads = (1..total).map { n ->
            Thread { queue.enqueue("kaj-$n") }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join(5_000) }
        check("await idle concurrent", queue.awaitIdle(10_000))
        check("all concurrent ran once", ran.toSet().size == total && ran.size == total)
        check("concurrent enqueue still sequential", maxConcurrent.get() == 1)
        queue.shutdown()
    }

    println("MOT PASS: $pass")
}
