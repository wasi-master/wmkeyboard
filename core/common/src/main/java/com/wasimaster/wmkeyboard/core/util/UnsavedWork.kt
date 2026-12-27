package com.wasimaster.wmkeyboard.core.util

import java.util.concurrent.ConcurrentHashMap

/**
 * What this process holds for the user in memory alone, by the parts of the
 * app the keyboard cannot see. The keyboard asks before it ends the process
 * by its own choice, as with [StartedActivities].
 */
object UnsavedWork {

    private val watched = ConcurrentHashMap<String, () -> Boolean>()

    /** [held] says whether [name], in words for the log, is there now. One per [name]; asked on the main thread. */
    fun watch(name: String, held: () -> Boolean) {
        watched[name] = held
    }

    /** The names of what is there now. One that fails to say counts as there. */
    fun names(): List<String> =
        watched.filterValues { held -> runCatching(held).getOrDefault(true) }.keys.sorted()
}
