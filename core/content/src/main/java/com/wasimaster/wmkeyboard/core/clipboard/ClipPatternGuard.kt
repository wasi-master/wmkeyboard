package com.wasimaster.wmkeyboard.core.clipboard

import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicReference

/**
 * Runs a pattern the user wrote with a time limit (#612). One like `(a+)+b`
 * can take minutes on a single clip, and nothing on Android stops a regular
 * expression once it has started: a match runs on a thread of this class's
 * own, and one that takes longer than the limit is left behind. Its pattern
 * is then not run again until it is changed, switched back on, or the
 * keyboard restarts, so it costs one wait at most and never the keyboard.
 */
object ClipPatternGuard {

    /** How long one pattern may take on one clip. An ordinary one takes well under a millisecond. */
    const val LIMIT_MILLIS = 1_000L

    /** Threads at once, the ones left behind included. With none free, a pattern finds nothing. */
    private const val MAX_THREADS = 4

    private val slow = ConcurrentHashMap.newKeySet<String>()

    private val threads by lazy {
        val factory = ThreadFactory { work ->
            Thread(work, "clip-pattern").apply { isDaemon = true }
        }
        ThreadPoolExecutor(0, MAX_THREADS, 5L, TimeUnit.SECONDS, SynchronousQueue<Runnable>(), factory)
    }

    /** Whether [pattern] ran out of time, and is not run until [forget]. */
    fun isSlow(pattern: String): Boolean = pattern in slow

    /** Gives [pattern] another chance: the user switched its detect back on. */
    fun forget(pattern: String) {
        slow.remove(pattern)
    }

    /**
     * [work], which runs [pattern], or null when it takes longer than
     * [limitMillis], fails (a deep pattern can overflow the stack), or ran
     * out of time before. Waits, so never on the main thread.
     */
    fun <T : Any> run(pattern: String, limitMillis: Long = LIMIT_MILLIS, work: () -> T): T? {
        if (isSlow(pattern)) return null
        // At the ordinary priority while it is within its limit (#612). At the
        // lowest, which every run used to get, a detect waited behind
        // everything else the opening panel was doing, and a pattern as
        // plain as `@\w+` took two seconds to show. Only one that runs out
        // of time drops to the lowest, as it is left to finish.
        val runner = AtomicReference<Thread?>(null)
        val task = try {
            threads.submit(
                Callable<T> {
                    val thread = Thread.currentThread()
                    thread.priority = Thread.NORM_PRIORITY
                    runner.set(thread)
                    try {
                        work()
                    } finally {
                        runner.set(null)
                    }
                },
            )
        } catch (_: RejectedExecutionException) {
            return null
        }
        return try {
            task.get(limitMillis, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            slow += pattern
            runner.get()?.priority = Thread.MIN_PRIORITY
            task.cancel(true)
            null
        } catch (_: ExecutionException) {
            slow += pattern
            null
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            null
        }
    }
}
