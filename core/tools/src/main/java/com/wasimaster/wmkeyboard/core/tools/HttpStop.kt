package com.wasimaster.wmkeyboard.core.tools

import java.io.InterruptedIOException
import java.net.HttpURLConnection

/**
 * Cuts off the [ToolHttp] requests made inside [during], from another thread:
 * a blocking read does not notice its coroutine being cancelled, so without
 * this a request nobody waits for any more holds its connection until the
 * server has answered. One [HttpStop] is one piece of work; once stopped it
 * refuses any further request of it.
 */
class HttpStop {

    private val open = HashSet<HttpURLConnection>()
    private var stopped = false

    /** Runs [block] with every request it makes on this thread under this stop. */
    fun <T> during(block: () -> T): T {
        val before = current.get()
        current.set(this)
        try {
            return block()
        } finally {
            if (before == null) current.remove() else current.set(before)
        }
    }

    /**
     * Cuts off what is open and refuses what comes after. Not for the main
     * thread: closing a secure connection can write to the network.
     */
    fun stop() {
        val held = synchronized(open) {
            stopped = true
            open.toList()
        }
        held.forEach { runCatching { it.disconnect() } }
    }

    internal fun hold(connection: HttpURLConnection) {
        synchronized(open) {
            if (stopped) throw InterruptedIOException("Stopped")
            open.add(connection)
        }
    }

    internal fun release(connection: HttpURLConnection) {
        synchronized(open) { open.remove(connection) }
    }

    internal companion object {
        /** The stop over the requests this thread makes, if any. */
        val current = ThreadLocal<HttpStop?>()
    }
}
