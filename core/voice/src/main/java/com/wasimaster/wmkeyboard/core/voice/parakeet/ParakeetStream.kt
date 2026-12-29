package com.wasimaster.wmkeyboard.core.voice.parakeet

import com.wasimaster.wmkeyboard.core.voice.VoiceStream
import com.wasimaster.wmkeyboard.core.voice.sherpa.QnnSpeech

/**
 * Parakeet heard as the user speaks (#1168). Parakeet is not a streaming
 * model: its encoder reads a whole clip. So the words so far come from
 * transcribing the clip as it stands, again and again while it grows, and the
 * finished phrase from one last pass over all of it, which is exactly the
 * transcript the engine gave when it only ran at the end.
 *
 * The passes pace themselves. One runs once [minStepSamples] of new audio have
 * come in, and never sooner than [paceFactor] times as long as the last pass
 * took, so a slow phone spends at most about a third of its time on the
 * words so far, and the clip being recorded never waits for them.
 *
 * A pass over the whole clip costs more the longer the phrase gets, and the
 * pace slows with it. With [windowSamples] a pass covers no more than about
 * that much of its end (#993): once more has been said, what came before a
 * quiet moment near the end is transcribed once more and its words kept, and
 * the passes after it read only what follows. That is for the words on screen
 * alone; [finish] still passes over the whole clip.
 *
 * Audio quieter than [silentLevel] gets no pass of its own: with the
 * microphone open over a pause, each would decode the same words again. The
 * last pass still covers all of it.
 *
 * Not thread-safe: one thread (the ExecuTorch one Parakeet runs on) feeds,
 * reads and finishes.
 *
 * A clip that reaches [maxSamples] is cut at a pause when [cutAt] can find
 * one (#1173, Parakeet Ultra's own voice-activity head, or the quietest
 * moment near the end): the part before the
 * cut is transcribed once and kept, and the audio after it starts the next
 * part, so dictation goes on past the model's 50 seconds. Without [cutAt],
 * audio past [maxSamples] is dropped, as it always was.
 *
 * @param maxSamples the longest clip [transcribe] takes.
 * @param transcribe the clip's first n samples as text: [ParakeetEngine]'s
 *   decoding, or a fake in a test.
 * @param now a millisecond clock, for the pacing.
 * @param cutAt the sample to cut a full clip's first n samples at, or null
 *   when there is no good place.
 * @param windowSamples the most of the clip's end one pass goes over again
 *   for the words so far; 0 for the whole clip each time.
 * @param silentLevel the RMS a tenth of a second must reach for new audio to
 *   be worth a pass before the end; 0 for a pass whatever it holds.
 */
class ParakeetStream internal constructor(
    private val maxSamples: Int,
    private val transcribe: (pcm: FloatArray, count: Int) -> String,
    private val now: () -> Long = System::currentTimeMillis,
    private val minStepSamples: Int = MIN_STEP_SAMPLES,
    private val paceFactor: Int = PACE_FACTOR,
    private val cutAt: ((pcm: FloatArray, count: Int) -> Int?)? = null,
    private val silentLevel: Float = 0f,
    private val windowSamples: Int = 0,
) : VoiceStream {

    private var buffer = FloatArray(INITIAL_SAMPLES)
    private var size = 0

    /** Samples the last pass covered. */
    private var decodedSize = 0

    /** How long the last pass took, in milliseconds. */
    private var lastPassMs = 0L

    private var heard = ""

    /** Where the passes for the words so far start; [passed] is what was said before it. */
    private var windowFrom = 0
    private var passed = ""

    /** What the parts already cut off came to, joined. */
    private var settled = ""

    /** Something was heard since the last pass. */
    private var loud = false

    /**
     * The next pass runs even over silence: the first, which warms the model,
     * the one over the quiet after speech, which settles the last word, and
     * the one after a cut, which puts the words behind it back on screen.
     */
    private var owed = true

    /** The tenth of a second [listen] is adding up: its squares so far, and how many samples. */
    private var windowSum = 0.0
    private var windowFill = 0

    override fun feed(chunk: FloatArray, count: Int) {
        var from = 0
        var left = minOf(count, chunk.size)
        while (left > 0) {
            if (size >= maxSamples && !cut()) return
            val n = minOf(left, maxSamples - size)
            ensure(size + n)
            System.arraycopy(chunk, from, buffer, size, n)
            size += n
            if (silentLevel > 0f && !loud) listen(chunk, from, n)
            from += n
            left -= n
            if (size - decodedSize >= stepSamples() && (silentLevel <= 0f || loud || owed)) pass()
        }
    }

    /** Sets [loud] once a tenth of a second of the new audio reaches [silentLevel]. */
    private fun listen(chunk: FloatArray, from: Int, count: Int) {
        for (i in from until from + count) {
            windowSum += chunk[i].toDouble() * chunk[i]
            if (++windowFill < LEVEL_WINDOW) continue
            if (windowSum >= silentLevel.toDouble() * silentLevel * LEVEL_WINDOW) {
                loud = true
                return
            }
            windowSum = 0.0
            windowFill = 0
        }
    }

    override fun text(): String = join(settled, heard)

    override fun finish(): String {
        if (size > decodedSize || windowFrom > 0 || (size > 0 && heard.isEmpty())) {
            wholeClip()
            pass(all = true)
        }
        return join(settled, heard)
    }

    /**
     * Cuts the full clip at [cutAt]'s pause: the part before it transcribed
     * and kept, the rest moved to the front. False when there is no cutter,
     * or it found nowhere to cut.
     */
    private fun cut(): Boolean {
        val at = cutAt?.invoke(buffer, size)?.takeIf { it in 1 until size } ?: return false
        settled = join(settled, transcribe(buffer, at))
        System.arraycopy(buffer, at, buffer, 0, size - at)
        size -= at
        decodedSize = 0
        heard = ""
        wholeClip()
        owed = true
        return true
    }

    /** The next pass starts at the clip's beginning again. */
    private fun wholeClip() {
        windowFrom = 0
        passed = ""
    }

    /**
     * Moves the window up to a quiet moment near the end, keeping the words
     * before it. The model ends every stretch it is given like a sentence, so
     * a mark at the cut goes; the finished phrase has the real ones.
     */
    private fun slide() {
        val at = QnnSpeech.cut(buffer, windowFrom, size - WINDOW_TAIL)
        val piece = buffer.copyOfRange(windowFrom, at)
        passed = join(passed, transcribe(piece, piece.size).trimEnd('.', ',', '…'))
        windowFrom = at
    }

    private fun join(before: String, after: String): String = when {
        before.isEmpty() -> after
        after.isEmpty() -> before
        else -> "$before $after"
    }

    /**
     * New audio needed before the next pass: at least [minStepSamples], and as
     * much as plays in [paceFactor] times the last pass, so passes take up at
     * most about 1 / [paceFactor] of the time.
     */
    internal fun stepSamples(): Int {
        val paced = lastPassMs * paceFactor * SAMPLES_PER_MS
        return maxOf(minStepSamples.toLong(), paced).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    /** Reads the words so far again; with [all] over the whole clip, however long. */
    private fun pass(all: Boolean = false) {
        val started = now()
        if (!all && windowSamples > 0 && size - windowFrom > windowSamples) slide()
        heard = if (windowFrom == 0) {
            transcribe(buffer, size)
        } else {
            val rest = buffer.copyOfRange(windowFrom, size)
            join(passed, transcribe(rest, rest.size))
        }
        lastPassMs = (now() - started).coerceAtLeast(0)
        decodedSize = size
        owed = loud
        loud = false
        windowSum = 0.0
        windowFill = 0
    }

    private fun ensure(capacity: Int) {
        if (capacity <= buffer.size) return
        var grown = buffer.size
        while (grown < capacity) grown *= 2
        buffer = buffer.copyOf(minOf(grown, maxSamples))
    }

    companion object {
        private const val SAMPLES_PER_MS = 16L

        /** 100 ms at 16 kHz, the window [silentLevel] is measured over. */
        private const val LEVEL_WINDOW = 1_600

        /** 0.6 s: a word or two, so the line under the microphone moves as words arrive. */
        const val MIN_STEP_SAMPLES = 9_600

        /** Passes take at most about a third of the time. */
        const val PACE_FACTOR = 3

        /**
         * 6 s, what Marmalade STT found right for the same model: long enough
         * for the words to have their context, short enough that a pass costs
         * the same at the end of a long phrase as near its start.
         */
        const val WINDOW_SAMPLES = 96_000

        /** 0.5 s: the window never moves closer to the end, where a word may still be going on. */
        private const val WINDOW_TAIL = 8_000

        /** 4 s, doubled as the phrase grows. */
        private const val INITIAL_SAMPLES = 64_000
    }
}
