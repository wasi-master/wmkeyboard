package com.wasimaster.wmkeyboard.core.stickers

import android.content.Context

/**
 * When each of the user's own stickers was last sent (#1893), for My stickers
 * with Recently sent first on. Keyed by the sticker's grid id, which names
 * its pack and itself; only the last [MAX] are kept.
 *
 * Read and written in a try: the keyboard can run before the phone is first
 * unlocked, when the app's own storage cannot be opened yet.
 */
object StickerUses {
    private const val FILE = "sticker_uses"
    private const val MAX = 500

    fun used(context: Context, itemId: String, now: Long = System.currentTimeMillis()) {
        runCatching {
            val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            val all = prefs.all
            val editor = prefs.edit().putLong(itemId, now)
            if (itemId !in all && all.size >= MAX) {
                all.entries
                    .sortedBy { (it.value as? Long) ?: 0L }
                    .take(all.size - MAX + 1)
                    .forEach { editor.remove(it.key) }
            }
            editor.apply()
        }
    }

    /** Each sticker sent, by grid id, with when it last was. */
    fun lastUsed(context: Context): Map<String, Long> = runCatching {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).all
            .mapNotNull { (key, value) -> (value as? Long)?.let { key to it } }
            .toMap()
    }.getOrDefault(emptyMap())

    fun clear(context: Context) {
        runCatching { context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().clear().apply() }
    }

    /**
     * [items] with those sent most lately first. Stickers never sent keep
     * their own order after them, the order of their pack.
     */
    fun <T> recentFirst(items: List<T>, used: Map<String, Long>, id: (T) -> String): List<T> {
        if (used.isEmpty()) return items
        return items.withIndex()
            .sortedWith(compareByDescending<IndexedValue<T>> { used[id(it.value)] ?: Long.MIN_VALUE }.thenBy { it.index })
            .map { it.value }
    }
}
