package com.wasimaster.wmkeyboard.core.smarthome

/**
 * Makes this map hold exactly [next]. A key in both is never missing on the
 * way, as it would be between a `clear` and the refill: a command looks its
 * device up while a poll is replacing the list, and must still find it. For
 * that the map itself has to be a concurrent one.
 */
internal fun <K, V> MutableMap<K, V>.replaceWith(next: Map<K, V>) {
    putAll(next)
    keys.retainAll(next.keys)
}
