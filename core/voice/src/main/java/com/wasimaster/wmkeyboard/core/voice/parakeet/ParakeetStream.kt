package com.wasimaster.wmkeyboard.core.voice.parakeet

import com.wasimaster.wmkeyboard.core.voice.VoiceStream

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
 * words so far, and the clip being recorded never waits for them. A pass
 * covers the whole clip, so it costs more as the phrase gets longer, and the
 * pace slows with it.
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
) : VoiceStream {

    private var buffer = FloatArray(INITIAL_SAMPLES)
    private var size = 0

    /** Samples the last pass covered. */
    private var decodedSize = 0

    /** How long the last pass took, in milliseconds. */
    private var lastPassMs = 0L

    private var heard = ""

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
        if (size > decodedSize || (size > 0 && heard.isEmpty())) pass()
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
        owed = true
        return true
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

    private fun pass() {
        val started = now()
        heard = transcribe(buffer, size)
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

        /** 4 s, doubled as the phrase grows. */
        private const val INITIAL_SAMPLES = 64_000
    }
}
