package com.wasimaster.wmkeyboard.core.input.mozc

import com.wasimaster.wmkeyboard.core.input.composer.Kana
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.Executors

/**
 * "Neural conversion": a second converter beside Mozc, zenz, the kana-kanji
 * language model behind azooKey's Zenzai, run on llama.cpp. It reads the text
 * before the caret and the whole reading and writes its own conversion,
 * which leads Mozc's candidates. Mozc's source has hooks for models of its
 * own (`engine/supplemental_model_interface.h`) that do nothing in the open
 * build; this fills in for none of them, it converts beside Mozc.
 *
 * zenz writes a conversion rather than ranking Mozc's. In development tests
 * on Leipzig's Japanese web and Wikipedia sentences, reordering Mozc's first
 * eight by zenz's scores changed nothing, since the right sentence was among
 * them only about half the time, while zenz's own conversion matched more
 * often than Mozc's first. Those sentences are no clean test: zenz's training
 * text may well include them, so the size of that gap is not to be quoted.
 *
 * The model lives in `:core:intelligence`, which this module does not see, so
 * the keyboard plugs it in as a [Converter]. A conversion takes tens of
 * milliseconds, longer than a keystroke may wait, so it never runs on the
 * typing path: [conversion] answers from what is already known and otherwise
 * asks on a thread of its own, newest reading first.
 *
 * An answer changes which candidate comes first, and a commit reads the
 * ranking several times (the text, then how much of the reading it takes,
 * then what to learn). Were the answer to appear between two of those, a
 * short candidate could go in while the whole reading was deleted. So a
 * finished answer only waits, and [landed] fires; the keyboard then calls
 * [publish] on the main thread, where commits run start to finish.
 */
object MozcNeural {

    /**
     * The model: its conversion of [katakana] after [leftContext], or null
     * when it cannot answer (its library or file is missing, or it did not
     * finish). Blocking.
     */
    fun interface Converter {
        fun convert(leftContext: String, katakana: String): String?
    }

    /** The model, while "Neural conversion" is on and its file is here; null otherwise. */
    @Volatile
    var converter: Converter? = null
        set(value) {
            if (field === value) return
            field = value
            synchronized(cache) {
                cache.clear()
                arrived.clear()
            }
            pending = null
            stamp++
        }

    /** Bumped whenever answers are published, so a cached ranking knows it is out of date. */
    @Volatile
    var stamp: Int = 0
        private set

    private val mutableLanded = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Fires when a conversion is ready for [publish]. */
    val landed: SharedFlow<Unit> = mutableLanded.asSharedFlow()

    /** Answers by prompt; an empty string is "nothing usable", so it is not asked again. */
    private val cache = object : LinkedHashMap<String, String>(CACHED * 2, LOAD_FACTOR, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > CACHED
    }

    /** Finished answers no ranking has seen yet; guarded by [cache]. */
    private val arrived = LinkedHashMap<String, String>()

    @Volatile
    private var pending: String? = null

    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "zenz").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 1
        }
    }

    /**
     * zenz's conversion of the hiragana [reading] after [leftContext], if it
     * has given one and it passes [plausible]; otherwise null, and the model
     * is asked in the background. A newer request makes an older one still
     * waiting moot.
     */
    fun conversion(leftContext: String, reading: String): String? {
        val model = converter ?: return null
        if (reading.length < MIN_READING) return null
        val left = leftContext.takeLast(MAX_LEFT_CONTEXT)
        val key = left + '\u0000' + reading
        synchronized(cache) { cache[key] }?.let { return it.ifEmpty { null } }
        if (pending == key) return null
        pending = key
        worker.execute {
            if (pending != key || converter !== model) return@execute
            val out = runCatching { model.convert(left, Kana.toKatakana(reading)) }.getOrNull()
            if (out != null) {
                synchronized(cache) {
                    if (converter === model) arrived[key] = out.takeIf { plausible(it, reading) }.orEmpty()
                }
                mutableLanded.tryEmit(Unit)
            }
            if (pending == key) pending = null
        }
        return null
    }

    /**
     * Lets rankings see the answers that have arrived; true when there were
     * any, so the list is worth ranking again. Main thread only: see the
     * class comment.
     */
    fun publish(): Boolean {
        synchronized(cache) {
            if (arrived.isEmpty()) return false
            cache.putAll(arrived)
            arrived.clear()
        }
        stamp++
        return true
    }

    /**
     * Whether [text] can be a conversion of [reading]: not empty, not
     * absurdly long, no Latin letter the reading does not have, and every
     * kana in it found in the reading in the same order (a kanji stands for
     * the kana between). The model writes freely, so this keeps a run-away
     * answer off the strip.
     */
    fun plausible(text: String, reading: String): Boolean {
        if (text.isBlank() || text.length > 2 * reading.length + 2) return false
        var at = 0
        for (c in text) {
            if ((c in 'a'..'z' || c in 'A'..'Z') && c !in reading) return false
            val kana = if (c in KATAKANA) c - KATAKANA_TO_HIRAGANA else c
            if (kana in HIRAGANA || kana == 'ー') {
                val found = reading.indexOf(kana, at)
                if (found < 0) return false
                at = found + 1
            }
        }
        return true
    }

    /** A reading shorter than this is a word, and Mozc's own list serves it. */
    private const val MIN_READING = 4

    /** zenz's own prompts keep this much of the text before the caret. */
    private const val MAX_LEFT_CONTEXT = 40

    private const val CACHED = 64
    private const val LOAD_FACTOR = 0.75f
    private val HIRAGANA = 'ぁ'..'ゖ'
    private val KATAKANA = 'ァ'..'ヶ'
    private const val KATAKANA_TO_HIRAGANA = 0x60
}
