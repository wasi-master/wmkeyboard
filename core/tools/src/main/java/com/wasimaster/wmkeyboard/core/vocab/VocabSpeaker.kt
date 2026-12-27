package com.wasimaster.wmkeyboard.core.vocab

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.core.util.AppToast as Toast
import com.wasimaster.wmkeyboard.tools.R
import com.wasimaster.wmkeyboard.core.tools.DictEntry
import com.wasimaster.wmkeyboard.core.tools.yomichan.YomichanDictionaries
import com.wasimaster.wmkeyboard.core.voice.speech.SpeechOut
import java.util.Locale

/**
 * The voice a dictionary entry's word is read in: the language the entry says
 * it is a word of (#1085), else that of the imported dictionary it came from,
 * else American English.
 */
fun DictEntry.spokenLocale(): Locale {
    if (this.language.isNotEmpty()) return Locale.forLanguageTag(this.language)
    val language = origin.takeIf { it.isNotEmpty() }?.let { title ->
        YomichanDictionaries.installed().firstOrNull { it.info.title == title }?.info?.sourceLanguage
    }.orEmpty()
    return if (language.isNotEmpty()) Locale.forLanguageTag(language) else Locale.US
}

/**
 * The speaker button's voice: Wiktionary's recording when one is offered,
 * else a downloaded MMS voice for the language ([SpeechOut], offline), else
 * the platform's speech synthesiser. The synthesisers also step in whenever
 * the recording fails to play, because a speaker button that stays silent
 * reads as a bug.
 *
 * One instance per process side (the keyboard service owns one, a settings
 * screen creates one for its lifetime). The synthesiser is created lazily
 * on the first request that needs it, since its initialisation takes a
 * noticeable moment and most taps never need it; a request that arrives
 * before it is ready waits and plays when it is. [shutdown] releases both.
 */
class VocabSpeaker(context: Context) {

    private val appContext = context.applicationContext
    private var player: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsFailed = false
    private var pending: (() -> Unit)? = null
    private val offline = lazy { SpeechOut(appContext) }

    /** Counts readings, so a stopped one ending late cannot finish the next. */
    @Volatile private var run = 0

    /**
     * Told when the current utterance or recording ends, or fails. Called on
     * whichever thread the engine uses, so the owner posts to its own.
     */
    @Volatile
    private var onDone: (() -> Unit)? = null

    /**
     * Whether something is being said, or is about to be: the owner may
     * [shutdown] an idle speaker to let go of the phone's speech engine, whose
     * process stays up for as long as this holds it. Main thread, like the rest.
     */
    val busy: Boolean
        get() = onDone != null || pending != null ||
            runCatching { player?.isPlaying }.getOrNull() == true ||
            runCatching { tts?.isSpeaking }.getOrNull() == true ||
            (offline.isInitialized() && SpeechOut.isReading)

    /**
     * Plays [audioUrl] when given, else speaks [word]. [rate] and [pitch] are
     * the synthesiser's, 1.0 being its default; [locale] its voice. [onDone]
     * fires once the speech ends, for a button that reads Stop meanwhile.
     */
    fun speak(word: String, audioUrl: String?, rate: Float, pitch: Float, locale: Locale, onDone: (() -> Unit)? = null) {
        stop()
        this.onDone = onDone
        if (audioUrl.isNullOrBlank()) {
            speakSynthesised(word, rate, pitch, locale)
            return
        }
        val mediaPlayer = player ?: MediaPlayer().also { player = it }
        runCatching {
            mediaPlayer.reset()
            mediaPlayer.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            mediaPlayer.setDataSource(audioUrl)
            mediaPlayer.setOnPreparedListener { it.start() }
            mediaPlayer.setOnCompletionListener { finished() }
            mediaPlayer.setOnErrorListener { _, _, _ ->
                speakSynthesised(word, rate, pitch, locale)
                true
            }
            mediaPlayer.prepareAsync()
        }.onFailure {
            speakSynthesised(word, rate, pitch, locale)
        }
    }

    private fun finished() {
        val done = onDone ?: return
        onDone = null
        done()
    }

    private fun speakSynthesised(word: String, rate: Float, pitch: Float, locale: Locale) {
        // The user downloaded that voice on purpose; it has no pitch to set.
        val mine = ++run
        if (offline.value.speak(word, locale, rate) { if (mine == run) finished() }) return
        if (ttsFailed) {
            finished()
            return
        }
        val engine = tts
        if (engine != null && ttsReady) {
            utter(engine, word, rate, pitch, locale)
            return
        }
        pending = { tts?.let { utter(it, word, rate, pitch, locale) } }
        if (engine == null) {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    tts?.setOnUtteranceProgressListener(
                        object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {}
                            override fun onDone(utteranceId: String?) = ended(utteranceId)
                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) = ended(utteranceId)
                            override fun onError(utteranceId: String?, errorCode: Int) = ended(utteranceId)
                        },
                    )
                    pending?.invoke()
                } else {
                    ttsFailed = true
                    finished()
                }
                pending = null
            }
        }
    }

    private fun utter(engine: TextToSpeech, word: String, rate: Float, pitch: Float, locale: Locale) {
        // A voice the phone does not have is not read in another one (#1085):
        // Android keeps the voice it had, so a French word came out in
        // English. Asked of the language alone, so a missing regional variant
        // still reads in the language's own voice.
        val available = runCatching { engine.isLanguageAvailable(Locale(locale.language)) }.getOrDefault(TextToSpeech.LANG_AVAILABLE)
        if (available < TextToSpeech.LANG_AVAILABLE) {
            noVoice(locale)
            finished()
            return
        }
        runCatching {
            engine.language = locale
            engine.setSpeechRate(rate.coerceIn(MIN_RATE, MAX_RATE))
            engine.setPitch(pitch.coerceIn(MIN_RATE, MAX_RATE))
            // An engine turns down a text over its limit, so a long one (a
            // whole article) is queued a part at a time. Only the last part is
            // the end of the reading.
            val parts = speechParts(word, TextToSpeech.getMaxSpeechInputLength() - 1)
            val queued = parts.isNotEmpty() && parts.withIndex().all { (i, part) ->
                val id = if (i == parts.lastIndex) lastPartId(run) else PART_ID
                engine.speak(part, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, id) == TextToSpeech.SUCCESS
            }
            if (!queued) finished()
        }.onFailure { finished() }
    }

    private fun ended(utteranceId: String?) {
        if (utteranceId == lastPartId(run)) finished()
    }

    private fun lastPartId(run: Int) = "vocab-$run"

    /** Says that the phone has no voice for [locale], on the main thread. */
    private fun noVoice(locale: Locale) {
        val name = locale.getDisplayLanguage(Locale.getDefault()).ifEmpty { locale.language }
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(appContext, appContext.safeString(R.string.core_tools_speak_no_voice, name), Toast.LENGTH_LONG).show()
        }
    }

    /** Stops whatever is playing; the panel closing calls this. */
    fun stop() {
        pending = null
        onDone = null
        runCatching { player?.takeIf { it.isPlaying }?.stop() }
        runCatching { tts?.takeIf { ttsReady }?.stop() }
        run++
        if (offline.isInitialized()) offline.value.stop()
    }

    /** Releases the player and the synthesiser; the owner's teardown calls this. */
    fun shutdown() {
        stop()
        runCatching { player?.release() }
        player = null
        runCatching { tts?.shutdown() }
        tts = null
        ttsReady = false
        if (offline.isInitialized()) offline.value.release()
    }

    private companion object {
        const val PART_ID = "vocab-part"
        const val MIN_RATE = 0.5f
        const val MAX_RATE = 2.0f
    }
}

/**
 * [text] in parts of at most [max] characters, each cut after a sentence or a
 * paragraph where one ends, else at a space: what a speech engine takes at once.
 */
internal fun speechParts(text: String, max: Int): List<String> {
    val out = ArrayList<String>()
    var rest = text.trim()
    while (rest.length > max) {
        val head = rest.substring(0, max)
        val cut = maxOf(head.lastIndexOf('\n'), maxOf(head.lastIndexOf(". "), head.lastIndexOf('。'), head.lastIndexOf('।')) + 1)
            .takeIf { it > max / 2 }
            ?: head.lastIndexOf(' ').takeIf { it > 0 }
            ?: max
        out += rest.substring(0, cut).trim()
        rest = rest.substring(cut).trim()
    }
    if (rest.isNotEmpty() || out.isEmpty()) out += rest
    return out.filter { it.isNotEmpty() }
}
