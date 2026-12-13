package com.wasimaster.wmkeyboard.core.voice

import com.wasimaster.wmkeyboard.core.voice.sherpa.QnnSpeech

/**
 * A clip longer than the model hearing it takes at once (#1809). LiteRT
 * Whisper, Moonshine and Whistle read 30 seconds and Parakeet 50, and each
 * used to drop what came after; a clip may be longer than that when the user
 * asks for longer ones, or when a clip recorded for a server is transcribed
 * on the phone instead (#452).
 */
internal object LongClip {

    /**
     * [pcm] through [transcribe] in pieces of at most [max] samples, each cut
     * at its quietest moment near the limit, the texts joined. A clip that
     * fits goes through whole, as it is. A piece with nothing said in it is
     * skipped: Whisper writes a caption for silence ([VoiceClipGate]).
     */
    inline fun transcribe(pcm: FloatArray, max: Int, transcribe: (FloatArray) -> String): String {
        if (pcm.size <= max) return transcribe(pcm)
        var text = ""
        for (range in QnnSpeech.cuts(pcm, pcm.size, max)) {
            val piece = pcm.copyOfRange(range.first, range.last + 1)
            if (VoiceClipGate.hasSpeech(piece)) text = QnnSpeech.join(text, transcribe(piece).trim())
        }
        return text
    }
}
