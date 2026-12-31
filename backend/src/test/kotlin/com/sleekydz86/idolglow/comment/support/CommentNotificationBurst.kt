package com.sleekydz86.idolglow.comment.support

import com.sleekydz86.idolglow.user.user.domain.User
import org.springframework.context.ApplicationContext
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

data class CommentBurstResult(
    val requested: Int,
    val poolSize: Int,
    val statuses: Map<Int, Int>,
    val savedReplies: Int,
    val notifications: Int,
    val distinctLinks: Int,
    val notifySucceeded: Int,
    val notifyFailed: Int,
    val publishedInTransaction: Int,
    val maxHeldAtPublish: Int,
    val maxHeldTogether: Int,
    val maxWaitMillis: Double,
    val connectionTimeouts: Int,
    val maxHoldMillis: Double,
    val holdMillisPerRequest: Double,
    val idleApiMaxMillis: Long,
    val otherApiMaxMillis: Long,
    val otherApiCalls: Int,
    val otherApiFailures: Int,
    val elapsedMillis: Long,
)

class CommentNotificationBurst(
    context: ApplicationContext,
) {
    private val client = CommentApiClient(context)
    private val recorder = context.getBean(ConnectionHoldRecorder::class.java)

    fun run(): CommentBurstResult {
        val target = client.token()
        val parentAuthor = client.member()
        val parentId = client.writeParent(parentAuthor, target)
        val writers = List(client.poolSize() + EXTRA_WRITERS) { client.member() }
        val idle = List(IDLE_CALLS) { client.listMillis() }.drop(WARM_UP_CALLS)
        val succeededBefore = client.notified("success")
        val failedBefore = client.notified("failure")
        recorder.reset()
        val other = OtherApiCaller(client)
        val began = System.nanoTime()
        val statuses = writeTogether(writers, target, parentId)
        val ended = System.nanoTime()
        val otherCalls = other.stop().filter { it.startedAt < ended && it.endedAt > began }
        val holds = recorder.holds.toList()
        val waits = recorder.waits.toList()
        val publishes = recorder.publishes.toList()
        return CommentBurstResult(
            requested = writers.size,
            poolSize = client.poolSize(),
            statuses = statuses.groupingBy { it }.eachCount(),
            savedReplies = client.query("select count(*) from content_comments where parent_id = ?", parentId),
            notifications = client.notifications(parentAuthor.id),
            distinctLinks = client.query(DISTINCT_LINKS, parentAuthor.id),
            notifySucceeded = client.notified("success") - succeededBefore,
            notifyFailed = client.notified("failure") - failedBefore,
            publishedInTransaction = publishes.count { it.transactionActive },
            maxHeldAtPublish = publishes.maxOfOrNull { it.heldConnections } ?: 0,
            maxHeldTogether = holds.maxOfOrNull { it.heldTogether } ?: 0,
            maxWaitMillis = millis(waits.maxOfOrNull { it.waitNanos } ?: 0),
            connectionTimeouts = waits.count { !it.acquired },
            maxHoldMillis = millis(holds.maxOfOrNull { it.holdNanos } ?: 0),
            holdMillisPerRequest = millis(holds.sumOf { it.holdNanos }) / writers.size,
            idleApiMaxMillis = idle.maxOf { it ?: Long.MAX_VALUE },
            otherApiMaxMillis = otherCalls.maxOfOrNull { it.millis ?: Long.MAX_VALUE } ?: 0,
            otherApiCalls = otherCalls.size,
            otherApiFailures = otherCalls.count { it.millis == null },
            elapsedMillis = TimeUnit.NANOSECONDS.toMillis(ended - began),
        )
    }

    private fun millis(nanos: Long): Double = nanos / NANOS_PER_MILLI

    private fun writeTogether(
        writers: List<User>,
        target: String,
        parentId: Long,
    ): List<Int> {
        val start = CountDownLatch(1)
        val sequence = AtomicInteger()
        val factory =
            ThreadFactory { Thread(it, ConnectionHoldRecorder.WRITER_PREFIX + sequence.incrementAndGet()) }
        val executor = Executors.newFixedThreadPool(writers.size, factory)
        val futures =
            writers.map { writer ->
                executor.submit<Int> {
                    start.await()
                    client.reply(writer, target, parentId)
                }
            }
        start.countDown()
        val statuses =
            futures.map { runCatching { it.get(WAIT_SECONDS, TimeUnit.SECONDS) }.getOrDefault(NO_RESPONSE) }
        executor.shutdown()
        return statuses
    }

    private companion object {
        const val EXTRA_WRITERS = 2
        const val NANOS_PER_MILLI = 1_000_000.0
        const val WAIT_SECONDS = 90L
        const val NO_RESPONSE = -1
        const val IDLE_CALLS = 30
        const val WARM_UP_CALLS = 10
        const val DISTINCT_LINKS = "select count(distinct link) from notifications where user_id = ?"
    }
}

private data class OtherApiCall(
    val startedAt: Long,
    val endedAt: Long,
    val millis: Long?,
)

private class OtherApiCaller(
    client: CommentApiClient,
) {
    private val calls = mutableListOf<OtherApiCall>()
    private val done = CountDownLatch(1)
    private val worker =
        thread {
            do {
                val startedAt = System.nanoTime()
                val millis = client.listMillis()
                calls += OtherApiCall(startedAt, System.nanoTime(), millis)
            } while (!done.await(PAUSE_MILLIS, TimeUnit.MILLISECONDS))
        }

    fun stop(): List<OtherApiCall> {
        done.countDown()
        worker.join()
        return calls
    }

    private companion object {
        const val PAUSE_MILLIS = 5L
    }
}
