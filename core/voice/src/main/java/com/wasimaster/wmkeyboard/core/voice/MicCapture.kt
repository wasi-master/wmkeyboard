package com.wasimaster.wmkeyboard.core.voice

import android.media.MediaRecorder
import kotlin.math.pow

/**
 * How [WhisperRecorder] opens the microphone (#1722): which of Android's audio
 * sources it records from, whether Android's own noise suppressor and
 * automatic gain control go on that capture, and a gain of the keyboard's own
 * on the samples. For the engines that record the audio themselves; the
 * phone's recognizer opens its own microphone.
 *
 * A phone's microphone path differs from one maker to the next. One applies
 * heavy processing to the voice recognition source that a model hears as
 * mush; another gives it so little level that a quiet voice reads as silence.
 * The default is what the keyboard has always recorded with.
 */
data class MicCapture(
    val source: Source = Source.RECOGNITION,
    /** Android's [android.media.audiofx.NoiseSuppressor] on the capture, where the phone has one. */
    val noiseSuppressor: Boolean = false,
    /** Android's [android.media.audiofx.AutomaticGainControl] on the capture, where the phone has one. */
    val autoGain: Boolean = false,
    /** The keyboard's own gain on every sample, in dB, from [GAIN_MIN_DB] to [GAIN_MAX_DB]; 0 for none. */
    val gainDb: Int = 0,
) {
    /** Android's audio sources a dictation can record from, by the id the setting keeps. */
    enum class Source(val id: String, val android: Int) {
        /** Tuned for speech recognition: the phone's default for dictation. */
        RECOGNITION("recognition", MediaRecorder.AudioSource.VOICE_RECOGNITION),
        /** Tuned for calls: the phone's own echo cancelling, noise suppression and level, strongest of the four. */
        COMMUNICATION("communication", MediaRecorder.AudioSource.VOICE_COMMUNICATION),
        /** The microphone as it is, with no processing, on a phone that offers it; else [RECOGNITION]. */
        UNPROCESSED("unprocessed", MediaRecorder.AudioSource.UNPROCESSED),
        /** The plain microphone source, which a phone may process its own way. */
        MIC("mic", MediaRecorder.AudioSource.MIC),
        ;

        companion object {
            fun byId(id: String): Source = entries.firstOrNull { it.id == id } ?: RECOGNITION
        }
    }

    /** [gainDb] as a factor on the samples. */
    val gain: Float get() = if (gainDb == 0) 1f else 10f.pow(gainDb / 20f)

    companion object {
        val DEFAULT = MicCapture()
        const val GAIN_MIN_DB = -10
        const val GAIN_MAX_DB = 20

        /** The capture the voice settings describe, a gain out of range brought into it. */
        fun of(source: String, noiseSuppressor: Boolean, autoGain: Boolean, gainDb: Int): MicCapture =
            MicCapture(Source.byId(source), noiseSuppressor, autoGain, gainDb.coerceIn(GAIN_MIN_DB, GAIN_MAX_DB))
    }
}
