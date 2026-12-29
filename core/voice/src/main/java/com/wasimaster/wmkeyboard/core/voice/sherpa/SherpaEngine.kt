package com.wasimaster.wmkeyboard.core.voice.sherpa

import android.os.SystemClock
import com.wasimaster.wmkeyboard.core.debug.DebugLog
import com.wasimaster.wmkeyboard.core.voice.VoiceStream
import com.wasimaster.wmkeyboard.core.voice.executorch.EtEngine
import com.wasimaster.wmkeyboard.core.voice.executorch.EtModel
import com.wasimaster.wmkeyboard.core.voice.executorch.EtStore
import com.wasimaster.wmkeyboard.core.voice.executorch.SherpaKind
import com.wasimaster.wmkeyboard.core.voice.parakeet.ParakeetStream
import com.wasimaster.wmkeyboard.core.voice.vad.PhraseEnd
import com.wasimaster.wmkeyboard.core.voice.vad.VoiceVad
import java.io.File
import java.util.Locale

/**
 * Offline Sherpa dictation: a streaming transducer per language (a Zipformer,
 * or NVIDIA's Nemotron, which covers 28 at once and is told the language per
 * stream), decoded while the user speaks, so the words reach the field as they
 * are said. The phrase end detector ([VoiceVad]; Silero, carried beside every
 * model, unless the user picked another) hears the end of a phrase sooner and
 * more surely than a loudness threshold. Marks and capitals come
 * after, for the models that write none, from
 * [com.wasimaster.wmkeyboard.core.voice.punctuation.DictationPunctuation].
 *
 * A model of one of sherpa-onnx's offline families ([SherpaKind]: Dolphin,
 * Moonshine's other languages, SenseVoice, CTC models) is no streaming one:
 * as with [Qwen3AsrEngine], the detector cuts the audio at each short pause
 * and the phrase before it is decoded whole ([SherpaPhraseStream]). One with
 * [EtModel.livePasses] also shows the words of the phrase still being said.
 *
 * Words to listen for (#305) become hotwords ([SherpaHotwords]), which only
 * modified beam search follows. It costs more than greedy search, so a
 * phrase with no words this model can spell is decoded greedily. The offline
 * families take none.
 *
 * One model stays open between dictations, since opening one takes about as
 * long as a short phrase does to say, until another takes its place (or the
 * same one is needed with beam search, for words to listen for; a beam one
 * open already serves a phrase without them too). Every load and release goes
 * in the diagnostics log with its reason and time (#1761). Every call here
 * runs on [SherpaNative.dispatcher].
 */
object SherpaEngine {

    /** Decoder threads: two keeps up with speech on any phone that has two cores to spare. */
    private const val THREADS = 2

    /** The microphone's 16 kHz. */
    private const val SAMPLES_PER_MS = 16

    /** The pause that ends a phrase when the user has not set one. */
    private const val DEFAULT_ENDPOINT_MS = 1_200

    /**
     * What each token of a hotword adds to a path that is spelling it:
     * sherpa-onnx's own default, kept after measuring seven models on
     * synthetic clips. Above 1.0 more weight found at most one more rare name
     * (English 9 to 11 of 75 from 1 without hotwords, Russian 5 of 8 from 2,
     * Chinese 19 of 30 from 13); at 2.0 a 195-word list began to change
     * ordinary English sentences (8.3% of words wrong became 8.9%), and at
     * 3.0 it tacked words on (10.8%). Bengali found nothing at any weight.
     */
    const val HOTWORDS_SCORE = 1.5f

    /** The vocabulary [SherpaHotwords.vocab] writes, kept in the model's folder. */
    private const val VOCAB_FILE = "hotwords.vocab"

    /** Threads for a phrase-at-a-time model: one phrase at a time, so four keep the wait after it short. */
    private const val OFFLINE_THREADS = 4

    /** The pause that closes a phrase for an offline model, as Omnilingual's. */
    private const val PHRASE_PAUSE_SECONDS = 0.5f

    /**
     * Past this much talk without a pause the detector cuts a phrase for an
     * offline model. Moonshine and Dolphin read 30 seconds at most.
     */
    private const val MAX_PHRASE_SECONDS = 20f

    /** The offline model open now, if any, and its folder; a streaming one and an offline one are never open together. */
    private var offline = 0L
    private var offlineDir: String? = null

    /** A `libwmsherpa.so` from before per-stream options: Nemotron hears in `auto`. */
    private var optionMissing = false

    private var recognizer = 0L
    private var recognizerDir: String? = null
    private var recognizerBeam = false

    /** A `libwmsherpa.so` from before hotwords: every phrase is decoded greedily. */
    private var bridgeMissing = false

    /** A model folder whose beam recognizer would not open; it is decoded greedily. */
    private var beamFailedDir: String? = null

    /** How the open model's folder spells hotwords, read once from its tokens.txt. */
    private var spelling: Pair<String, SherpaHotwords>? = null

    /**
     * Streams not yet closed. Each one uses the recognizer handle, so
     * [release] leaves it alone until this is back to 0: a memory trim
     * between the microphone closing and the phrase finishing must not free
     * what the finish is about to read.
     */
    private var liveStreams = 0

    /** Whether a model is open, so a memory trim knows there is something to free. Any thread. */
    @Volatile var isOpen: Boolean = false
        private set

    /** When a phrase last ran through the open model, or [wake] did; elapsed-realtime milliseconds. */
    @Volatile private var lastUsedAt = 0L

    /** The silence [wake] runs through the model: one encoder chunk and some. */
    private const val WAKE_MS = 500

    /**
     * Runs a moment of silence through the streaming model left open, once it
     * has sat unused for [idleMs] (#1761). A model kept loaded for hours can
     * have been moved out of RAM by the phone (compressed into swap) while it
     * was not used, and the first phrase after that waited for it to come
     * back, like a model opened from scratch. Called as the keyboard comes
     * back, so that wait is over by the time the microphone is pressed; a
     * press sooner queues behind it on the same thread, no later than it
     * would have been. Logs how long it took, which tells a model that was
     * still in RAM from one that had to come back. Returns whether it ran.
     */
    fun wake(idleMs: Long): Boolean {
        val rec = recognizer
        if (rec == 0L || liveStreams > 0) return false
        val idle = SystemClock.elapsedRealtime() - lastUsedAt
        if (idle < idleMs) return false
        val started = SystemClock.elapsedRealtime()
        val stream = SherpaNative.nativeStream(rec)
        if (stream == 0L) return false
        try {
            val silence = FloatArray(WAKE_MS * SAMPLES_PER_MS)
            SherpaNative.nativeFeed(rec, stream, silence, silence.size)
            SherpaNative.nativeFinish(rec, stream)
        } finally {
            SherpaNative.nativeStreamFree(stream)
        }
        lastUsedAt = SystemClock.elapsedRealtime()
        DebugLog.i(
            "sherpa",
            "woke ${modelName()} after ${idle / 60_000} min unused in ${lastUsedAt - started} ms",
        )
        return true
    }

    /** The open model's folder name, for the log. */
    private fun modelName(): String = (recognizerDir ?: offlineDir)?.let { File(it).name } ?: "nothing"

    /** Opens [model] ahead of a phrase. Throws when it will not load. */
    fun warm(filesDir: File, model: EtModel) {
        if (model.sherpaKind.offline) offlineFor(filesDir, model) else recognizerFor(filesDir, model)
    }

    /**
     * A fresh phrase on [model] in [languageIds] (keyboard language ids), which
     * a model with [EtModel.languageTags] is told. [endpointMs] is the pause
     * that ends it, or 0 for none (the user stops it), heard by the detector
     * [vad] names. [words] are the words to listen for, most important first;
     * the ones the model cannot spell are dropped. Throws when the model will
     * not load.
     */
    fun newStream(
        filesDir: File,
        model: EtModel,
        endpointMs: Int,
        words: List<String> = emptyList(),
        vad: VoiceVad.Setup = VoiceVad.Setup.DEFAULT,
        languageIds: List<String> = emptyList(),
    ): VoiceStream {
        if (model.sherpaKind.offline) return phraseStream(filesDir, model, endpointMs, vad, languageIds)
        val hotwords = if (words.isEmpty() || bridgeMissing || !model.hasJoiner) {
            emptyList()
        } else {
            spellingFor(filesDir, model).lines(words)
        }
        val rec = recognizerFor(filesDir, model, beam = hotwords.isNotEmpty())
        lastUsedAt = SystemClock.elapsedRealtime()
        val stream = if (recognizerBeam && hotwords.isNotEmpty()) {
            SherpaNative.nativeHotwordStream(rec, hotwords.joinToString("\n").toByteArray(Charsets.UTF_8))
        } else {
            SherpaNative.nativeStream(rec)
        }
        check(stream != 0L) { "sherpa-onnx could not start a stream" }
        SherpaLanguages.tagFor(model, languageIds)?.let { tag -> setLanguage(stream, tag) }
        val end = try {
            VoiceVad.phraseEnd(filesDir, vad, EtStore.file(filesDir, model, "silero_vad.onnx"), endpointMs)
        } catch (e: Throwable) {
            SherpaNative.nativeStreamFree(stream)
            throw e
        }
        // To the recognizer only: the phrase end detector hears the microphone.
        if (model.leadMs > 0) {
            val silence = FloatArray(model.leadMs * SAMPLES_PER_MS)
            SherpaNative.nativeFeed(rec, stream, silence, silence.size)
        }
        liveStreams++
        return SherpaStream(rec, stream, end) { liveStreams-- }
    }

    /** Tells a Nemotron stream its language; an older bridge leaves it on `auto`. */
    private fun setLanguage(stream: Long, tag: String) {
        if (optionMissing) return
        try {
            SherpaNative.nativeStreamOption(stream, "language".toByteArray(Charsets.UTF_8), tag.toByteArray(Charsets.UTF_8))
        } catch (_: UnsatisfiedLinkError) {
            optionMissing = true
        }
    }

    /**
     * A dictation on an offline [model]: phrases cut at each pause and decoded
     * whole, with passes over the phrase going on in between for a model with
     * [EtModel.livePasses].
     */
    private fun phraseStream(
        filesDir: File,
        model: EtModel,
        endpointMs: Int,
        vad: VoiceVad.Setup,
        languageIds: List<String>,
    ): SherpaPhraseStream {
        val rec = offlineFor(filesDir, model)
        lastUsedAt = SystemClock.elapsedRealtime()
        val cutter = VoiceVad.phraseCutter(
            filesDir,
            vad,
            EtStore.file(filesDir, model, "silero_vad.onnx"),
            endpointMs,
            PHRASE_PAUSE_SECONDS,
            MAX_PHRASE_SECONDS,
        )
        val language = SherpaLanguages.tagFor(model, languageIds)?.toByteArray(Charsets.UTF_8)
        val decode = { phrase: FloatArray ->
            SherpaPhraseStream.clean(String(SherpaNative.nativeOfflineDecode(rec, phrase, phrase.size, language), Charsets.UTF_8))
        }
        val newLive = if (model.livePasses) {
            { SherpaPhraseStream.passes(decode) }
        } else {
            null
        }
        liveStreams++
        return SherpaPhraseStream(cutter, decode, newLive) { liveStreams-- }
    }

    /** The model folder loaded right now, or null; for the Resources screen (#1163). Any thread. */
    fun loadedModel(): File? = (recognizerDir ?: offlineDir)?.takeIf { isOpen }?.let(::File)

    /** Closes whatever is open, unless a stream still uses it. On [SherpaNative.dispatcher] only. */
    fun release() {
        if (liveStreams > 0) return
        if (isOpen) DebugLog.i("sherpa", "released ${modelName()}")
        if (recognizer != 0L) SherpaNative.nativeRecognizerFree(recognizer)
        recognizer = 0L
        recognizerDir = null
        spelling = null
        freeOffline()
        isOpen = false
    }

    private fun freeOffline() {
        if (offline != 0L) SherpaNative.nativeOfflineFree(offline)
        offline = 0L
        offlineDir = null
    }

    /** [model]'s offline recognizer, opened in place of whatever this runtime holds. */
    private fun offlineFor(filesDir: File, model: EtModel): Long {
        require(model.engine == EtEngine.SHERPA && model.sherpaKind.offline)
        val dir = EtStore.dir(filesDir, model)
        if (offline != 0L && offlineDir == dir.path) return offline
        check(SherpaNative.available) {
            if (SherpaNative.moduleReady) "ONNX Runtime is not in this build"
            else "ONNX Runtime is still downloading"
        }
        check(liveStreams == 0) { "a Sherpa phrase is still open" }
        val why = if (isOpen) "in place of ${modelName()}" else "none was open"
        val started = SystemClock.elapsedRealtime()
        // Nothing else of this runtime's stays beside it: a phrase model is
        // hundreds of megabytes, and the streaming one gives way.
        release()
        OmnilingualEngine.release()
        Qwen3AsrEngine.release()
        // Off the disk rather than the catalog: a model that came as one archive
        // is not listed there file by file. A graph's weights can sit beside it
        // under its own name, so only graphs count, an int8 one first.
        val graphs = dir.listFiles().orEmpty().map { it.name }
            .filter { it != "silero_vad.onnx" && (it.endsWith(".onnx") || it.endsWith(".ort")) }
            .sortedWith(compareBy({ ".int8." !in it }, { it }))
        fun named(prefix: String): String? = graphs.firstOrNull { it.startsWith(prefix) }?.let { File(dir, it).path }
        val tokens = File(dir, "tokens.txt").path
        val (a, b, c) = when (model.sherpaKind) {
            SherpaKind.MOONSHINE -> Triple(named("encoder"), named("decoder_model_merged"), null)
            SherpaKind.TRANSDUCER -> Triple(named("encoder"), named("decoder"), named("joiner"))
            else -> Triple(named("model"), null, null)
        }
        val handle = try {
            SherpaNative.nativeOffline(model.sherpaKind.native, checkNotNull(a) { "${model.label} has no model file" }, b, c, tokens, OFFLINE_THREADS)
        } catch (_: UnsatisfiedLinkError) {
            error("${model.label} needs a newer sherpa-onnx library")
        }
        check(handle != 0L) { "${model.label} did not load" }
        offline = handle
        offlineDir = dir.path
        isOpen = true
        DebugLog.i("sherpa", "loaded ${dir.name} in ${SystemClock.elapsedRealtime() - started} ms ($why)")
        return handle
    }

    private fun spellingFor(filesDir: File, model: EtModel): SherpaHotwords {
        val dir = EtStore.dir(filesDir, model).path
        spelling?.let { (forDir, known) -> if (forDir == dir) return known }
        val parsed = SherpaHotwords.parse(EtStore.file(filesDir, model, "tokens.txt").readText())
        spelling = dir to parsed
        return parsed
    }

    /**
     * The vocabulary sherpa-onnx cuts hotwords with, written whole before it
     * is named: its reader exits the process on a line it cannot parse.
     */
    private fun vocabFor(filesDir: File, model: EtModel, hotwords: SherpaHotwords): File {
        val file = File(EtStore.dir(filesDir, model), VOCAB_FILE)
        val text = hotwords.vocab()
        if (file.isFile && file.length() == text.toByteArray(Charsets.UTF_8).size.toLong()) return file
        val part = File(file.path + ".part")
        part.writeText(text, Charsets.UTF_8)
        check(part.renameTo(file)) { "could not write ${file.name}" }
        return file
    }

    /**
     * [model]'s recognizer, by beam search when [beam] asks and it can be
     * had, greedy otherwise; [recognizerBeam] says which it is.
     */
    private fun recognizerFor(filesDir: File, model: EtModel, beam: Boolean = false): Long {
        require(model.engine == EtEngine.SHERPA && !model.punctuation)
        val dir = EtStore.dir(filesDir, model)
        val wanted = beam && model.hasJoiner && !bridgeMissing && beamFailedDir != dir.path
        // A beam recognizer decodes a phrase without hotwords too: opening the
        // greedy one in its place cost a whole reload whenever the words to
        // listen for came and went (#1761).
        if (recognizer != 0L && recognizerDir == dir.path && (recognizerBeam == wanted || recognizerBeam)) return recognizer
        check(SherpaNative.available) {
            if (SherpaNative.moduleReady) "ONNX Runtime is not in this build"
            else "ONNX Runtime is still downloading"
        }
        // Another model's phrase still open would be left pointing at a freed
        // recognizer; the service closes one before it starts the next.
        check(liveStreams == 0) { "a Sherpa phrase is still open" }
        val why = when {
            recognizer != 0L && recognizerDir == dir.path -> "words to listen for need beam search"
            isOpen -> "in place of ${modelName()}"
            else -> "none was open"
        }
        val started = SystemClock.elapsedRealtime()
        if (recognizer != 0L) SherpaNative.nativeRecognizerFree(recognizer)
        recognizer = 0L
        recognizerDir = null
        // An offline model's, Omnilingual's and Qwen3-ASR's memory goes back first.
        freeOffline()
        OmnilingualEngine.release()
        Qwen3AsrEngine.release()
        fun part(prefix: String) = model.files.first { it.name.startsWith(prefix) && !it.name.endsWith(".weights") && !it.name.endsWith("data") }
            .let { EtStore.file(filesDir, model, it) }.path
        val beamed = if (wanted) {
            try {
                val hotwords = spellingFor(filesDir, model)
                SherpaNative.nativeHotwordRecognizer(
                    part("encoder"),
                    part("decoder"),
                    part("joiner"),
                    part("tokens"),
                    THREADS,
                    DEFAULT_ENDPOINT_MS / 1000f,
                    hotwords.unit,
                    vocabFor(filesDir, model, hotwords).path,
                    HOTWORDS_SCORE,
                )
            } catch (_: UnsatisfiedLinkError) {
                bridgeMissing = true
                0L
            } catch (_: Exception) {
                0L
            }
        } else {
            0L
        }
        // A beam recognizer that will not open leaves a greedy one: the
        // words go unheard, the dictation still works.
        if (wanted && beamed == 0L) beamFailedDir = dir.path
        val handle = if (beamed != 0L) {
            beamed
        } else if (!model.hasJoiner) {
            try {
                SherpaNative.nativeParaformerRecognizer(
                    part("encoder"),
                    part("decoder"),
                    part("tokens"),
                    THREADS,
                    DEFAULT_ENDPOINT_MS / 1000f,
                )
            } catch (_: UnsatisfiedLinkError) {
                error("${model.label} needs a newer sherpa-onnx library")
            }
        } else {
            SherpaNative.nativeRecognizer(
                part("encoder"),
                part("decoder"),
                part("joiner"),
                part("tokens"),
                THREADS,
                DEFAULT_ENDPOINT_MS / 1000f,
            )
        }
        check(handle != 0L) { "${model.label} did not load" }
        recognizer = handle
        recognizerDir = dir.path
        recognizerBeam = beamed != 0L
        isOpen = true
        val search = if (recognizerBeam) "beam search" else "greedy"
        DebugLog.i("sherpa", "loaded ${dir.name}, $search, in ${SystemClock.elapsedRealtime() - started} ms ($why)")
        return handle
    }
}

/**
 * One phrase through a Sherpa recognizer. Its recognizer belongs to
 * [SherpaEngine] and outlives it; its stream and phrase end are its own,
 * freed by [close], which [finish] calls.
 */
class SherpaStream internal constructor(
    private val recognizer: Long,
    private var stream: Long,
    /** Hears the phrase end; null when the user ends it. */
    private var end: PhraseEnd?,
    private val onClose: () -> Unit,
) : VoiceStream, AutoCloseable {

    override fun feed(chunk: FloatArray, count: Int) {
        if (stream == 0L || count <= 0) return
        // JNI copies the array whole; a slice keeps a short count from
        // dragging the rest of a large one across.
        val samples = if (count == chunk.size) chunk else chunk.copyOf(count)
        SherpaNative.nativeFeed(recognizer, stream, samples, count)
        end?.feed(samples, count)
    }

    override fun text(): String = if (stream == 0L) "" else readable(SherpaNative.nativeText(recognizer, stream))

    override fun finish(): String {
        if (stream == 0L) return ""
        SherpaNative.nativeFinish(recognizer, stream)
        val raw = readable(SherpaNative.nativeText(recognizer, stream))
        close()
        return raw
    }

    /** The detector heard speech and then the pause. */
    override val endpoint: Boolean
        get() = stream != 0L && end?.ended == true

    override fun close() {
        if (stream == 0L) return
        SherpaNative.nativeStreamFree(stream)
        end?.close()
        stream = 0L
        end = null
        onClose()
    }

    private fun readable(bytes: ByteArray): String = SherpaText.readable(String(bytes, Charsets.UTF_8))
}

/** What a Sherpa model wrote, streaming or not, as text to type. */
internal object SherpaText {

    /**
     * The models trained on audiobooks spell in capitals ("HELLO WORLD"), and
     * so does WenetSpeech-Yue's English; the keyboard's casing, or the
     * punctuation pass, decides the case instead. Text with any small letter
     * is left alone. Typhoon writes the Thai vowel ำ as its two halves, which
     * no normalisation form joins and a search for the word would miss.
     */
    fun readable(raw: String): String {
        val text = raw.trim().replace(SPLIT_SARA_AM, SARA_AM)
        val shouting = text.any { it.isUpperCase() } && text.none { it.isLowerCase() }
        return if (shouting) text.lowercase(Locale.ROOT) else text
    }

    private const val SPLIT_SARA_AM = "\u0E4D\u0E32"
    private const val SARA_AM = "\u0E33"
}

/**
 * One dictation through an offline Sherpa model: the [cutter]'s detector cuts
 * the audio into phrases as it is fed, and each finished phrase is decoded on
 * the spot, so [text] grows a phrase at a time. The recognizer belongs to
 * [SherpaEngine]; the cutter is this stream's own, freed by [close], which
 * [finish] calls.
 *
 * With [newLive] (#993) the words of the phrase still going on show too:
 * [text] passes over its audio again as it grows, the way the Parakeet engine
 * does ([ParakeetStream]). Those words are for the screen only. The phrase
 * replaces them once it is over, and a clip that is only fed and finished,
 * with no one reading along, costs no pass at all.
 */
class SherpaPhraseStream internal constructor(
    private var cutter: PhraseEnd?,
    /** A whole phrase as text, already [clean]. */
    private val decode: (phrase: FloatArray) -> String,
    /** Fresh passes for one phrase; null for a model that shows nothing until the pause. */
    private val newLive: (() -> ParakeetStream)? = null,
    private val onClose: () -> Unit,
) : VoiceStream, AutoCloseable {

    private val heard = StringBuilder()

    /** The passes over the phrase going on now, once there has been one. */
    private var live: ParakeetStream? = null

    /** The audio [live] has not had yet; between phrases, the last [LEAD_SAMPLES] of it. */
    private var unread = FloatArray(0)

    override fun feed(chunk: FloatArray, count: Int) {
        val cut = cutter ?: return
        if (count <= 0) return
        // JNI copies the array whole; a slice keeps a short count from
        // dragging the rest of a large one across.
        val samples = if (count == chunk.size) chunk else chunk.copyOf(count)
        cut.feed(samples, count)
        val ended = decodePhrases(cut)
        if (newLive == null) return
        unread += samples
        // The phrase is in [heard] now, or there is none going on. What is kept
        // is the run-up: speech began a little before the detector was sure.
        if (ended || !cut.speaking) {
            live = null
            if (unread.size > LEAD_SAMPLES) unread = unread.copyOfRange(unread.size - LEAD_SAMPLES, unread.size)
        }
    }

    override fun text(): String {
        val start = newLive
        if (start == null || cutter?.speaking != true) return heard.toString()
        val passes = live ?: start().also { live = it }
        if (unread.isNotEmpty()) {
            passes.feed(unread)
            unread = FloatArray(0)
        }
        return joined(heard, passes.text())
    }

    override fun finish(): String {
        val cut = cutter ?: return text()
        cut.detector.flush()
        decodePhrases(cut)
        close()
        return text()
    }

    /** The detector heard speech, then quiet for the pause set in "Stop after a pause". */
    override val endpoint: Boolean
        get() = cutter?.ended == true

    override fun close() {
        val cut = cutter ?: return
        cutter = null
        live = null
        unread = FloatArray(0)
        cut.close()
        onClose()
    }

    /** Decodes the phrases that have ended; whether there were any. */
    private fun decodePhrases(cut: PhraseEnd): Boolean {
        var any = false
        while (true) {
            val phrase = cut.detector.phrase() ?: return any
            any = true
            if (phrase.isEmpty()) continue
            val words = decode(phrase)
            if (words.isEmpty()) continue
            val all = joined(heard, words)
            heard.setLength(0)
            heard.append(all)
        }
    }

    internal companion object {
        /** 0.5 s: the audio from before a phrase was heard to begin that its passes get. */
        const val LEAD_SAMPLES = 8_000

        /**
         * Two minutes, the longest clip the recorder gives a live engine. A
         * pass only ever goes over the last few seconds of it.
         */
        private const val MAX_LIVE_SAMPLES = 16_000 * 120

        /** Passes over one phrase as it grows, through [decode], which takes it whole. */
        fun passes(decode: (FloatArray) -> String): ParakeetStream = ParakeetStream(
            MAX_LIVE_SAMPLES,
            transcribe = { pcm, count -> decode(if (count == pcm.size) pcm else pcm.copyOf(count)) },
            windowSamples = ParakeetStream.WINDOW_SAMPLES,
        )

        /** [words] after [before], with a space between unless the script has none. */
        fun joined(before: CharSequence, words: String): String = when {
            words.isEmpty() -> before.toString()
            before.isEmpty() -> words
            unspaced(before.last()) || unspaced(words.first()) -> "$before$words"
            else -> "$before $words"
        }

        /**
         * A phrase as the model wrote it, less what is not text: the tags
         * SenseVoice and Dolphin can leave in (`<|zh|>`, `<0.00>`), the `▁`
         * Moonshine's Korean opens with in place of a space, and the spaces
         * around it.
         */
        fun clean(raw: String): String =
            SherpaText.readable(raw.replace(TAG, "").replace('▁', ' ').replace(SPACES, " "))

        private val TAG = Regex("<\\|[^|>]*\\|>|<[0-9.]+>")
        private val SPACES = Regex("\\s{2,}")

        /**
         * Scripts written without spaces between words, so none goes between
         * two phrases either; nor after the full-width marks a Chinese or
         * Japanese phrase ends with (。，？).
         */
        fun unspaced(c: Char): Boolean = c in '　'..'〿' || c in '＀'..'￯' ||
            when (Character.UnicodeScript.of(c.code)) {
                Character.UnicodeScript.HAN,
                Character.UnicodeScript.HIRAGANA,
                Character.UnicodeScript.KATAKANA,
                Character.UnicodeScript.THAI,
                Character.UnicodeScript.LAO,
                Character.UnicodeScript.KHMER,
                Character.UnicodeScript.MYANMAR,
                -> true
                else -> false
            }
    }
}
