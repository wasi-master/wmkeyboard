package com.wasimaster.wmkeyboard.core.prediction

import java.io.Closeable

/**
 * The native checkers this process has open, one per set of files however many
 * ask for it. The keyboard and the system spell checker run in one process and
 * often want the same language at once, and a Hungarian Hunspell dictionary is
 * tens of megabytes of native memory each time it is read.
 *
 * Everyone who was given a checker by [acquire] hands it back with [release],
 * once, and the last one to do so closes it.
 */
internal class SharedCheckers<T : Closeable> {

    private class Held<T>(val checker: T, var users: Int)

    private val open = HashMap<String, Held<T>>()

    /**
     * The checker open over [signature]'s files, or the one [create] opens.
     * [create] runs under the lock, so two callers never open the same files
     * side by side; null from it is handed on and nothing is kept.
     */
    fun acquire(signature: String, create: () -> T?): T? {
        synchronized(open) {
            val held = open[signature]
            if (held != null) {
                held.users++
                return held.checker
            }
            val made = create() ?: return null
            open[signature] = Held(made, users = 1)
            return made
        }
    }

    /** Gives [checker] back, and closes it when nobody else has it. */
    fun release(checker: T) {
        val last = synchronized(open) {
            val entry = open.entries.firstOrNull { it.value.checker === checker }
            if (entry == null) {
                true
            } else {
                entry.value.users--
                if (entry.value.users <= 0) open.remove(entry.key)
                entry.value.users <= 0
            }
        }
        // Outside the lock: closing waits for a suggestion run to finish.
        if (last) checker.close()
    }
}
