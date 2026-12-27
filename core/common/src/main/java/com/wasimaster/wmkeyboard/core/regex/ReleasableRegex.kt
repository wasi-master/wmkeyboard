package com.wasimaster.wmkeyboard.core.regex

import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.reflect.KProperty

/**
 * A [Regex] compiled the first time it is asked for, as `by lazy` would, that
 * [releaseAll] can let go of again; the next use compiles it anew.
 *
 * On Android a compiled pattern is mostly native memory, 20-100 KB for each
 * one with a Unicode class in it, and a `lazy` one keeps that until the
 * process ends. Code already matching with a pattern keeps its own reference,
 * so letting go never pulls one out from under it.
 *
 * For patterns held by an object: every instance is remembered for good.
 */
class ReleasableRegex(private val build: () -> Regex) {

    @Volatile
    private var compiled: Regex? = null

    init {
        all.add(this)
    }

    /** The pattern. Two threads that ask at once may both compile it, and either copy serves. */
    fun get(): Regex = compiled ?: build().also { compiled = it }

    // Inline, so the compiler makes no property reference for each pattern.
    @Suppress("NOTHING_TO_INLINE")
    inline operator fun getValue(thisRef: Any?, property: KProperty<*>): Regex = get()

    companion object {
        private val all = ConcurrentLinkedQueue<ReleasableRegex>()

        /** Lets go of every pattern compiled so far. Their native memory goes with the next collection. */
        fun releaseAll() {
            for (pattern in all) pattern.compiled = null
        }
    }
}

/** A pattern to hold with `by`; see [ReleasableRegex]. */
fun releasable(build: () -> Regex): ReleasableRegex = ReleasableRegex(build)
