package com.wasimaster.wmkeyboard.core.feedback

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Resources
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.wasimaster.wmkeyboard.core.directboot.DirectBoot
import com.wasimaster.wmkeyboard.core.settings.KeySoundOutput
import com.wasimaster.wmkeyboard.core.settings.KeySoundStream
import com.wasimaster.wmkeyboard.core.settings.KeySoundStyle
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Plays the key-press sound. Click and Standard come from the device's system
 * sound-effect pack, matching the stock keyboard. Pop, Thock and Chime are
 * synthesized in-app and played through a [SoundPool]: many devices map the
 * spacebar, delete and return system effects to the same audio file, which
 * made the three styles indistinguishable. Custom is a file the user installed,
 * from an addon repository or their own storage, played through the same pool.
 * Pack is a [SoundPackStore] pack: many recordings, one picked per keystroke,
 * optionally a different set per [KeySoundRole], per individual key and per
 * [KeySoundPhase].
 * Lives outside the IME service so the settings app and the sound & haptics
 * tool can preview the sound being adjusted.
 */
object KeySoundPlayer {

    /** Minimum spacing between previews so slider drags don't machine-gun. */
    private const val PREVIEW_GAP_MS = 150L

    /**
     * How long a previewed keystroke is held down for.
     *
     * A preview is a tap nobody performed, so the gap between its two halves
     * has to be invented. 110 ms is around the middle of a real one: fast
     * typists sit near 70 ms and a deliberate press runs past 150, and either
     * end reads as wrong — shorter and the two clicks smear into one, longer
     * and the pack sounds sluggish next to how it will actually feel.
     */
    private const val PREVIEW_STROKE_MS = 110L

    private const val SAMPLE_RATE = 44100

    /** Bump when the synthesis recipes change to regenerate cached files. */
    private const val CACHE_VERSION = 1

    private var lastPreviewAt = 0L

    private var pool: SoundPool? = null

    /**
     * Held rather than looked up per press: [systemFx] runs inside the pointer-
     * down handler, and `getSystemService` there put a service lookup on the
     * touch path of every keystroke. Built from the application context so the
     * singleton never pins an activity or the IME's own context.
     */
    @Volatile
    private var audio: AudioManager? = null

    /**
     * Whether headphones or a Bluetooth speaker are connected, kept current by
     * a device callback for the same reason as [audio]: a press asks, and
     * asking the system every time would be a binder call per keystroke. Null
     * until the first press that has to know.
     */
    @Volatile
    private var headphonesConnected: Boolean? = null

    /**
     * The volume slider every sound from here follows; see [KeySoundStream].
     *
     * Process-wide rather than a parameter on [play], because the pool's
     * stream is fixed when it is built: changing it means a new pool, and the
     * callers (the service, the settings previews, the theme preview) all
     * share this one. Set through [useStream].
     */
    @Volatile
    private var stream: KeySoundStream = KeySoundStream.SYSTEM

    /**
     * How far each key's pitch may stray, as a fraction of its own: 0.05 plays
     * every press at a speed picked between 95% and 105% (#1774). The same
     * sound over and over is what makes a key sound tiring; a small wobble is
     * heard as one key being hit a little differently each time.
     *
     * Process-wide for the same reason as [stream]: every caller plays through
     * this one object. Set through [usePitchVariation].
     */
    @Volatile
    private var pitchVariation = 0f

    /** The most [usePitchVariation] takes: past a fifth either way it is no longer the same sound. */
    const val MAX_PITCH_VARIATION = 0.2f

    /**
     * The loudest the volume can be set, twice the sound as recorded (#1774).
     * SoundPool plays nothing louder than its file, so past 1 the player plays
     * a copy made [BOOST_GAIN] times louder (see [boosted]) at the rest.
     */
    const val MAX_VOLUME = 2f

    /** The quietest it can be set (#1780). */
    const val MIN_VOLUME = 0.01f

    private const val BOOST_GAIN = 2f

    /** Sets [pitchVariation]; cheap, so callers can pass the setting on every press. */
    fun usePitchVariation(value: Float) {
        pitchVariation = value.coerceIn(0f, MAX_PITCH_VARIATION)
    }

    /** The playback rate for one press: 1, or a random step either side of it. */
    private fun pitchRate(): Float {
        val spread = pitchVariation
        if (spread <= 0f) return 1f
        return 1f + (Random.nextFloat() * 2f - 1f) * spread
    }

    /**
     * Points key sounds at another volume slider. Cheap when nothing changed,
     * so callers can hand it the setting on every settings emission.
     *
     * A change drops the pool and everything decoded into it: SoundPool takes
     * its audio attributes once, at build time. The next press rebuilds it.
     */
    fun useStream(value: KeySoundStream) {
        if (value == stream) return
        synchronized(this) {
            if (value == stream) return
            stream = value
            pool?.release()
            pool = null
            soundIds.clear()
            loadedIds.clear()
            failedIds.clear()
            pending.clear()
            customIds.clear()
            systemIds.clear()
            sources.clear()
            boosted.clear()
            loadedPack = null
        }
    }

    /** Whether a key sound may play right now under [output] (#1021). */
    fun outputAllows(context: Context, output: KeySoundOutput): Boolean = when (output) {
        KeySoundOutput.ANYWHERE -> true
        KeySoundOutput.HEADPHONES -> headphonesConnected(context)
        KeySoundOutput.SPEAKER -> !headphonesConnected(context)
    }

    /**
     * The volume to play at right now: [onHeadphones] while headphones or a
     * Bluetooth speaker are connected (#1975), else [usual]. Null is no volume
     * of their own, and then nothing asks what is connected.
     */
    fun volumeHere(context: Context, usual: Float, onHeadphones: Float?): Float =
        if (onHeadphones != null && headphonesConnected(context)) onHeadphones else usual

    private fun headphonesConnected(context: Context): Boolean = headphonesConnected ?: synchronized(this) {
        headphonesConnected ?: run {
            val manager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            manager.registerAudioDeviceCallback(
                object : AudioDeviceCallback() {
                    override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
                        headphonesConnected = readHeadphones(manager)
                    }

                    override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
                        headphonesConnected = readHeadphones(manager)
                    }
                },
                Handler(Looper.getMainLooper()),
            )
            readHeadphones(manager).also { headphonesConnected = it }
        }
    }

    // Not Bluetooth SCO: that is the phone-call route, listed for a paired
    // headset whether or not it is what media plays on.
    private fun readHeadphones(manager: AudioManager): Boolean =
        manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in PRIVATE_OUTPUTS }

    private val PRIVATE_OUTPUTS = setOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_HEARING_AID,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_USB_HEADSET,
    )

    private val soundIds = mutableMapOf<KeySoundStyle, Int>()

    /**
     * The system's own click files, decoded into the pool. Keyed by
     * `AudioManager.FX_*`; -1 marks an effect whose file this device does not
     * have where we look.
     */
    private val systemIds = mutableMapOf<Int, Int>()
    private val loadedIds = mutableSetOf<Int>()

    /**
     * Samples the pool could not decode. Only these fall back to the system
     * click: a sample still decoding is waited for instead (see [pending]).
     */
    private val failedIds = mutableSetOf<Int>()

    /**
     * A press that landed while its sample was still decoding, by pool id,
     * played the moment the decode finishes if that is within [PENDING_MS].
     *
     * The first presses after the keyboard's process starts (after a while
     * unused, the system has usually ended it) used to fall back to the system
     * click while a Custom sound or a pack decoded, or say nothing at all,
     * which read as the wrong sound (#1711). A decode takes a few tens of
     * milliseconds, so the press is late by that much instead. One per sample:
     * several presses into one decode play once, not as a burst.
     */
    private val pending = HashMap<Int, Pending>()

    private class Pending(val left: Float, val right: Float, val rate: Float, val at: Long)

    /** Past this a waiting press is stale: its sound would land on a later keystroke. */
    private const val PENDING_MS = 400L

    /** The file each pool id was loaded from, for [boosted] to make a louder copy of. */
    private val sources = HashMap<Int, File>()

    /**
     * Pool id of a sample -> pool id of its copy made [BOOST_GAIN] times louder,
     * for a volume past 100% (#1774). 0 while the copy is being made, -1 when
     * it cannot be (the file would not decode, or the cache is not there
     * before the first unlock); those presses play the sample at full volume.
     */
    private val boosted = HashMap<Int, Int>()

    /**
     * Makes the louder copies, one at a time and off the keystroke path: a
     * decode is tens of milliseconds, and a pack asks for all of its samples
     * at once.
     */
    private val boostWorker: ExecutorService by lazy {
        Executors.newSingleThreadExecutor { task ->
            Thread(task, "key-sound-boost").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
        }
    }

    /** The most louder copies kept on disk; past it the oldest go. */
    private const val MAX_BOOST_FILES = 256

    /**
     * Installed sounds, loaded on demand rather than up front — there can be
     * thirty of them and only the selected one is ever played. Keyed by store
     * id *and* modification time, so replacing a sound under the same id is
     * picked up instead of replaying the stale sample.
     */
    private val customIds = mutableMapOf<String, Int>()

    /**
     * The one sound pack currently decoded into the pool.
     *
     * One, not a map: a pack is many samples, and keeping the previous
     * selection resident so a user who switched away might switch back is
     * memory spent on a guess. Switching packs unloads the old one.
     */
    private var loadedPack: LoadedPack? = null

    private class LoadedPack(
        val packId: String,
        val manifest: SoundPackManifest,
        /** Sample name -> pool id. */
        val samples: Map<String, Int>,
        /**
         * Last variant played per role and phase, so no role ever repeats
         * itself. Press and release keep separate cursors: they are separate
         * lists, and a shared one would make "which release did I last play?"
         * depend on how many letters were typed in between.
         */
        val lastIndex: Array<IntArray> = Array(KeySoundPhase.entries.size) {
            IntArray(KeySoundRole.entries.size) { -1 }
        },
    ) {
        /**
         * The same cursor per key that names its own samples, keyed by phase.
         *
         * A map rather than more slots in [lastIndex] because the set of keys
         * is the pack's, not this build's, and because the role cursors are
         * read for every keystroke on the board while these are read only on
         * the keys a pack actually named. Created lazily for the same reason:
         * most packs name none.
         */
        private var keyIndex: HashMap<String, IntArray>? = null

        fun lastKeyIndex(key: String, phase: KeySoundPhase): Int =
            keyIndex?.get(key)?.get(phase.ordinal) ?: -1

        fun rememberKeyIndex(key: String, phase: KeySoundPhase, index: Int) {
            val map = keyIndex ?: HashMap<String, IntArray>().also { keyIndex = it }
            map.getOrPut(key) { IntArray(KeySoundPhase.entries.size) { -1 } }[phase.ordinal] = index
        }
    }

    /**
     * The part of getting ready that costs time and holds next to nothing: the
     * bundled sounds on disk and the system's player looked up. No pool, which
     * is a thread and a decoded copy of every bundled sound: whoever plays with
     * key sounds off would hold those for nothing, and [prepare] or the first
     * [play] builds one.
     *
     * Takes no lock. It runs on a worker at IME start while [play] runs from
     * the pointer-down handler, and the two share this object's monitor, so
     * anything slow done while holding it is time a keypress can be made to
     * wait for. Synthesising three waveforms and writing them to disk (which
     * only happens on the first run after an install or a cleared cache) is by
     * far the slowest thing here, and it needs no shared state. [ensurePool]
     * still checks the same files itself, so a press that gets there first is
     * correct either way: it just finds them already written.
     */
    fun warmFiles(context: Context) {
        prepareCacheFiles(context)
        // Same reason: Click and Standard fall back to the system's own player
        // where their file is not found, and without this the first press there
        // is the one paying for the lookup.
        if (audio == null) {
            audio = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        }
    }

    /**
     * Builds the pool and starts decoding so the first key press isn't late.
     * For whoever is about to play one; see [warmFiles] for the rest.
     */
    fun warmUp(context: Context) {
        warmFiles(context)
        ensurePool(context)
    }

    /**
     * Rate-limited [play] for settings UIs: sounds the values being edited
     * (not yet necessarily persisted), at most once per [PREVIEW_GAP_MS].
     */
    fun preview(
        context: Context,
        style: KeySoundStyle,
        volume: Float,
        customId: String = "",
        target: KeySoundTarget = KeySoundTarget.DEFAULT,
    ) {
        val now = SystemClock.uptimeMillis()
        if (now - lastPreviewAt < PREVIEW_GAP_MS) return
        lastPreviewAt = now
        play(context, style, volume, customId, target)
    }

    /**
     * [preview] of a whole keystroke: the press now, the release a held
     * moment later.
     *
     * For the places where the user is choosing a *pack* rather than nudging a
     * volume. A pack that recorded the switch coming back up is only half
     * itself on the way down, and a picker that plays half of it is picking on
     * the wrong evidence. Costs nothing for a pack without release samples —
     * [play] finds none and stays quiet.
     */
    fun previewStroke(
        context: Context,
        style: KeySoundStyle,
        volume: Float,
        customId: String = "",
        target: KeySoundTarget = KeySoundTarget.DEFAULT,
    ) {
        val now = SystemClock.uptimeMillis()
        if (now - lastPreviewAt < PREVIEW_GAP_MS) return
        lastPreviewAt = now
        play(context, style, volume, customId, target, KeySoundPhase.PRESS)
        strokeHandler.postDelayed(
            { play(context, style, volume, customId, target, KeySoundPhase.RELEASE) },
            PREVIEW_STROKE_MS,
        )
    }

    /** Only ever used to time [previewStroke]'s second half. */
    private val strokeHandler by lazy { Handler(Looper.getMainLooper()) }

    /**
     * Decodes a pack's samples ahead of the first press.
     *
     * Worth its own entry point because a pack is many files: without this the
     * first several keystrokes after the IME starts fall back to the system
     * click while the pool catches up, which reads as the pack not working.
     * Safe to call with a blank or unknown id, and cheap to call repeatedly —
     * a pack already resident is left alone.
     */
    fun preload(context: Context, packId: String) {
        if (packId.isBlank()) return
        synchronized(this) { residentPack(context, packId) }
    }

    /**
     * [customId] is the [SoundStore] id to play when [style] is
     * [KeySoundStyle.CUSTOM] and the [SoundPackStore] id when it is
     * [KeySoundStyle.PACK]; it is ignored otherwise. A sound that has been
     * deleted, or will not decode, falls back to a system effect rather than
     * to silence — a keystroke that makes no sound reads as a missed keystroke.
     * One still decoding is played the moment it is ready (#1711): the system
     * click in its place was the wrong sound, which is worse than a late one.
     *
     * [target] only means anything for [KeySoundStyle.PACK], and only for a
     * pack that filled that role or named that key; everything else plays one
     * sound for every key.
     *
     * [phase] likewise. [KeySoundPhase.RELEASE] is the one call that may end in
     * silence on purpose: only a pack can have recorded a key coming back up,
     * and most have not, so a release with nothing behind it returns without
     * the system-click fallback a press would get. Falling back there would
     * give every style on the list a second click it never had.
     */
    fun play(
        context: Context,
        style: KeySoundStyle,
        volume: Float,
        customId: String = "",
        target: KeySoundTarget = KeySoundTarget.DEFAULT,
        phase: KeySoundPhase = KeySoundPhase.PRESS,
    ) {
        val vol = volume.coerceIn(MIN_VOLUME, MAX_VOLUME)
        val rate = pitchRate()
        if (phase == KeySoundPhase.RELEASE) {
            if (style != KeySoundStyle.PACK) return
            val shot = synchronized(this) { packShot(context, customId, target, phase) } ?: return
            val packVol = vol * shot.second
            playOrQueue(context, shot.first, packVol, rate)
            return
        }
        when (style) {
            KeySoundStyle.CLICK -> systemFx(context, AudioManager.FX_KEY_CLICK, vol, rate)
            KeySoundStyle.STANDARD -> systemFx(context, AudioManager.FX_KEYPRESS_STANDARD, vol, rate)
            KeySoundStyle.PACK -> {
                // Resolved and played under the lock: picking the variant reads
                // and writes the pack's per-role cursor, so two fingers landing
                // together must not both read the same "last played" value and
                // both avoid it.
                val shot = synchronized(this) { packShot(context, customId, target, phase) }
                // The click only for a pack that is not there or a sample that
                // would not decode; one still decoding is waited for.
                if (shot == null || !playOrQueue(context, shot.first, vol * shot.second, rate)) {
                    systemFx(context, AudioManager.FX_KEY_CLICK, vol, rate)
                }
            }
            KeySoundStyle.CUSTOM -> {
                val id = synchronized(this) { customSampleId(context, customId) }
                if (id == null || !playOrQueue(context, id, vol, rate)) {
                    systemFx(context, AudioManager.FX_KEY_CLICK, vol, rate)
                }
            }
            else -> {
                val id = synchronized(this) {
                    ensurePool(context)
                    soundIds[style]
                }
                if (id == null || !playOrQueue(context, id, vol, rate)) {
                    // No waveform on disk (a cache that could not be written)
                    // or one that would not decode: the nearest system effect
                    // rather than silence.
                    systemFx(context, AudioManager.FX_KEYPRESS_STANDARD, vol, rate)
                }
            }
        }
    }

    /**
     * Plays [sampleId] now when it is decoded, or when it finishes decoding
     * (see [pending]). False when the pool could not decode it, which is the
     * caller's cue to fall back.
     *
     * A [volume] past 1 plays the sample's louder copy ([boosted]) once there
     * is one, and the sample itself at full volume until then.
     */
    private fun playOrQueue(context: Context, sampleId: Int, volume: Float, rate: Float = 1f): Boolean {
        var playId = sampleId
        var playVolume = volume.coerceAtMost(1f)
        val ready = synchronized(this) {
            // 0 is what load() hands back for a file it could not even open.
            if (sampleId <= 0 || sampleId in failedIds) return false
            if (volume > 1f) {
                boostedSample(context, sampleId)?.let {
                    playId = it
                    playVolume = (volume / BOOST_GAIN).coerceAtMost(1f)
                }
            }
            val loaded = playId in loadedIds
            if (!loaded) pending[playId] = Pending(playVolume, playVolume, rate, SystemClock.uptimeMillis())
            loaded
        }
        if (ready) pool?.play(playId, playVolume, playVolume, 1, 0, rate)
        return true
    }

    /**
     * The pool id of [sampleId]'s louder copy when it is decoded, else null,
     * starting the copy the first time it is asked for. A pack's samples are
     * all started together, so the variants after the first are not each a
     * quiet press first. Caller holds the monitor.
     */
    private fun boostedSample(context: Context, sampleId: Int): Int? {
        boosted[sampleId]?.let { return it.takeIf { id -> id > 0 && id in loadedIds } }
        val group = loadedPack?.samples?.values?.takeIf { sampleId in it } ?: listOf(sampleId)
        for (each in group) {
            if (each !in boosted) startBoost(context.applicationContext, each)
        }
        return null
    }

    /** Queues the louder copy of [sampleId] on [boostWorker]. Caller holds the monitor. */
    private fun startBoost(context: Context, sampleId: Int) {
        val source = sources[sampleId]
        val p = pool
        if (source == null || p == null) {
            boosted[sampleId] = -1
            return
        }
        boosted[sampleId] = 0
        boostWorker.execute {
            val target = runCatching { boostFileFor(context, source) }.getOrNull()
            val made = target != null &&
                (target.exists() || SoundDecoder.toWav(source, target, BOOST_GAIN).also { if (it) trimBoostCache(target) })
            synchronized(this) {
                // Dropped meanwhile: the sample was unloaded, or the pool was
                // rebuilt for another volume slider and its ids mean nothing.
                if (pool !== p || boosted[sampleId] != 0) return@synchronized
                boosted[sampleId] = if (made && target != null) p.load(target.path, 1) else -1
            }
        }
    }

    /**
     * Where [source]'s louder copy lives: the ordinary cache, never the
     * device-protected one, since a Custom sound or a pack is the user's own
     * file. Before the first unlock there is no such cache, and the boost
     * waits for it.
     */
    private fun boostFileFor(context: Context, source: File): File? {
        if (!DirectBoot.isUserUnlocked(context)) return null
        val dir = File(context.cacheDir, "keysounds_boost").apply { mkdirs() }
        val name = "${Integer.toHexString(source.path.hashCode())}_${source.length()}_${source.lastModified()}.wav"
        return File(dir, name)
    }

    /** Keeps the cache of louder copies to [MAX_BOOST_FILES], dropping the oldest. */
    private fun trimBoostCache(written: File) {
        val files = written.parentFile?.listFiles() ?: return
        if (files.size <= MAX_BOOST_FILES) return
        files.sortedBy { it.lastModified() }.take(files.size - MAX_BOOST_FILES).forEach { it.delete() }
    }

    /** Loads [file] into [p], remembering where each id came from for [boosted]. */
    private fun load(p: SoundPool, file: File): Int =
        p.load(file.path, 1).also { if (it > 0) sources[it] = file }

    /** Forgets one sample and its louder copy. Caller holds the monitor. */
    private fun drop(sampleId: Int) {
        pool?.unload(sampleId)
        loadedIds.remove(sampleId)
        failedIds.remove(sampleId)
        pending.remove(sampleId)
        sources.remove(sampleId)
        boosted.remove(sampleId)?.takeIf { it > 0 }?.let { copy ->
            pool?.unload(copy)
            loadedIds.remove(copy)
            failedIds.remove(copy)
            pending.remove(copy)
        }
    }

    /**
     * Starts decoding whatever [style] with [id] plays, so the first press
     * finds it ready (#1711). The keyboard calls it whenever the sound it would
     * play changes, the first time as it starts; it is cheap for anything
     * already resident.
     */
    fun prepare(context: Context, style: KeySoundStyle, id: String) {
        when (style) {
            KeySoundStyle.CUSTOM -> synchronized(this) { customSampleId(context, id) }
            KeySoundStyle.PACK -> preload(context, id)
            KeySoundStyle.CLICK -> synchronized(this) { systemSampleId(context, AudioManager.FX_KEY_CLICK) }
            KeySoundStyle.STANDARD -> synchronized(this) { systemSampleId(context, AudioManager.FX_KEYPRESS_STANDARD) }
            else -> ensurePool(context)
        }
    }

    /**
     * Whether [style] with [id] has a sound behind it at all.
     *
     * Asked of the *store*, not of the pool: a sample still decoding is
     * playable and will be audible a keystroke or two from now, while one that
     * was never installed — or has been deleted — never will be. The caller
     * uses this to decide whether a theme's sound stands or whether the user's
     * own pick takes over ([com.wasimaster.wmkeyboard.core.settings.keySound]),
     * and that answer must not flip mid-burst because the decoder is behind.
     *
     * True for every style that renders itself or borrows a system effect;
     * only Custom and Pack can name something that is not there.
     */
    fun canPlay(context: Context, style: KeySoundStyle, id: String): Boolean =
        canPlay(SoundStore.get(context), SoundPackStore.get(context), style, id)

    /** [canPlay] against stores handed in, so it can be answered without a context. */
    fun canPlay(
        sounds: SoundStore,
        packs: SoundPackStore,
        style: KeySoundStyle,
        id: String,
    ): Boolean = when (style) {
        KeySoundStyle.CUSTOM -> resolveCustom(sounds, id) != null
        KeySoundStyle.PACK -> packs.resolve(id)?.let { packs.existingDirFor(it) } != null
        else -> true
    }

    /**
     * An installed sound's store id and file, or null when [soundId] names
     * nothing this device has.
     *
     * [soundId] resolves by the store id first, then by the sound's display
     * name. The id is minted per device at install time, so a *distributed*
     * theme has no way to know it — but an addon-installed sound keeps its
     * catalogue name on every device, which is what a theme's `soundCustomId`
     * can carry ("Typewriter") next to a `requires` on that sound's addon.
     *
     * Takes no lock and caches nothing, so [canPlay] can ask it from anywhere.
     */
    private fun resolveCustom(store: SoundStore, soundId: String): Pair<String, File>? {
        if (soundId.isBlank()) return null
        // Resolved to the store id before anything is cached, so forgetCustom
        // (which speaks store ids) still evicts a name-resolved sample.
        val resolvedId = if (store.existingFileFor(soundId) != null) {
            soundId
        } else {
            store.sounds().firstOrNull { it.name.equals(soundId, ignoreCase = true) }?.id
        } ?: return null
        val file = store.existingFileFor(resolvedId) ?: return null
        return resolvedId to file
    }

    /**
     * The pool's sample id for an installed sound, loading it on first use.
     * Null only when no such sound is installed; one still decoding has its
     * id, and [playOrQueue] waits for it.
     */
    private fun customSampleId(context: Context, soundId: String): Int? {
        val (resolvedId, file) = resolveCustom(SoundStore.get(context), soundId) ?: return null
        val key = "$resolvedId:${file.lastModified()}"
        customIds[key]?.let { return it }
        val p = ensurePool(context)
        return load(p, file).also { customIds[key] = it }
    }

    /**
     * The pool id and gain for one keystroke of a pack, or null to fall back.
     *
     * Null when the pack is not installed or has nothing for this key and
     * phase. A sample still decoding comes back all the same, for
     * [playOrQueue] to wait on. Only ever called under this object's monitor.
     */
    private fun packShot(
        context: Context,
        packId: String,
        target: KeySoundTarget,
        phase: KeySoundPhase,
    ): Pair<Int, Float>? {
        val pack = residentPack(context, packId) ?: return null
        // Asked in two steps rather than one so the cursor can follow the list
        // that won: a key the pack named keeps its own "not that one again"
        // memory, and a key it did not shares its role's.
        val perKey = pack.manifest.keySamplesFor(target, phase)
        val names = perKey.ifEmpty { pack.manifest.samplesFor(target.role, phase) }
        if (names.isEmpty()) return null

        val index: Int
        if (perKey.isEmpty()) {
            val cursor = pack.lastIndex[phase.ordinal]
            val slot = target.role.ordinal
            index = nextVariant(names.size, cursor[slot])
            cursor[slot] = index
        } else {
            index = nextVariant(names.size, pack.lastKeyIndex(target.key, phase))
            pack.rememberKeyIndex(target.key, phase, index)
        }

        val sampleId = pack.samples[names[index]] ?: return null
        return sampleId to pack.manifest.gainFor(target)
    }

    /**
     * A variant index that is never [last].
     *
     * Monkeytype picks uniformly across the whole list, which on a three-variant
     * set repeats the previous sample about a third of the time — and a repeat
     * is precisely what having variants is supposed to prevent. Drawing from the
     * other `n - 1` instead is still uniform among them and costs one integer
     * per role.
     */
    private fun nextVariant(size: Int, last: Int): Int {
        if (size <= 1) return 0
        if (last !in 0 until size) return Random.nextInt(size)
        val drawn = Random.nextInt(size - 1)
        return if (drawn >= last) drawn + 1 else drawn
    }

    /**
     * The requested pack, decoded into the pool, loading it on first use.
     *
     * Returns the pack as soon as its samples are *queued*: the caller checks
     * [loadedIds] for the one variant it actually wants, so a pack whose first
     * three samples are ready plays them while the rest are still decoding.
     */
    private fun residentPack(context: Context, packId: String): LoadedPack? {
        if (packId.isBlank()) return null
        val store = SoundPackStore.get(context)
        // Resolved to the store id before anything is cached, so forgetPack
        // (which speaks store ids) still evicts a name-resolved pack. A theme
        // or a repository can only know the pack's catalogue name, never the
        // id minted on this device at install time.
        val resolved = store.resolve(packId) ?: return null
        loadedPack?.let { if (it.packId == resolved) return it }

        val manifest = store.manifestFor(resolved) ?: return null
        val p = ensurePool(context)
        unloadPack()

        val samples = HashMap<String, Int>()
        // Every sample the pack has, per-key sets included. What bounds this is
        // the pack's own size: the importer counts bytes as it extracts and
        // refuses a pack past [SoundPackFile.MAX_TOTAL_BYTES], so a pack that
        // installed at all is one this can decode whole.
        for (name in manifest.allSamples()) {
            val file = store.sampleFile(resolved, name) ?: continue
            samples[name] = load(p, file)
        }
        if (samples.isEmpty()) return null
        return LoadedPack(resolved, manifest, samples).also { loadedPack = it }
    }

    /** Releases the resident pack's samples. Caller holds the monitor. */
    private fun unloadPack() {
        loadedPack?.samples?.values?.forEach { drop(it) }
        loadedPack = null
    }

    /**
     * Drops a pack the user deleted or replaced, for the same reason
     * [forgetCustom] exists: the pool's copy outlives the files.
     */
    @Synchronized
    fun forgetPack(packId: String) {
        if (loadedPack?.packId == packId) unloadPack()
    }

    /**
     * Drops a sound the user deleted or replaced. The [SoundPool] holds the
     * decoded sample independently of the file, so without this a deleted sound
     * would keep playing until the process restarted.
     */
    @Synchronized
    fun forgetCustom(soundId: String) {
        val stale = customIds.keys.filter { it.substringBeforeLast(':') == soundId }
        for (key in stale) {
            customIds.remove(key)?.let { drop(it) }
        }
    }

    private fun systemFx(context: Context, effect: Int, volume: Float, rate: Float = 1f) {
        // The system's click file through our own pool, not playSoundEffect:
        // that one always plays on the system stream, at its own pitch and no
        // louder than the file, and Samsung's plays every volume it is handed
        // the same, so 5% was as loud as 100% (#1780). A device whose file
        // cannot be found still gets the system effect: a click at the wrong
        // volume beats a keystroke that makes no sound.
        val id = synchronized(this) { systemSampleId(context, effect) }
        if (id != null && playOrQueue(context, id, volume, rate)) return
        val am = audio ?: (
            context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            ).also { audio = it }
        am.playSoundEffect(effect, volume.coerceAtMost(1f))
    }

    /**
     * The pool id of the system's file for [effect], loading it on first use.
     * Null only when the device keeps no such file where we look; one still
     * decoding has its id, and [playOrQueue] waits for it. Caller holds the
     * monitor.
     */
    private fun systemSampleId(context: Context, effect: Int): Int? {
        systemIds[effect]?.let { return it.takeIf { id -> id > 0 } }
        val names = listOfNotNull(deviceFxFile(effect), SYSTEM_FX_FILES[effect]?.second)
        val file = names.flatMap { name -> SYSTEM_UI_DIRS.map { File(it, name) } }.firstOrNull { it.canRead() }
        val id = if (file == null) -1 else load(ensurePool(context), file)
        systemIds[effect] = id
        return id.takeIf { it > 0 }
    }

    /**
     * The file this device plays for [effect], from the framework's own table
     * of them (`res/xml/audio_assets.xml`), which a vendor may point at a
     * sound of its own. Null when the table cannot be read or leaves it out.
     */
    @SuppressLint("DiscouragedApi") // The framework's own table has no public id.
    private fun deviceFxFile(effect: Int): String? = runCatching {
        val wanted = SYSTEM_FX_FILES[effect]?.first
        val system = Resources.getSystem()
        val table = system.getIdentifier("audio_assets", "xml", "android")
        if (wanted == null || table == 0) return@runCatching null
        system.getXml(table).use { xml ->
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.eventType == XmlPullParser.START_TAG && xml.name == "asset" &&
                    xml.getAttributeValue(null, "id") == wanted
                ) {
                    return@use xml.getAttributeValue(null, "file")
                }
            }
            null
        }
    }.getOrNull()

    /**
     * Where AOSP's sound-effect player finds its files: `/product` first on
     * current releases (OEMs override there), then `/system`.
     */
    private val SYSTEM_UI_DIRS = listOf("/product/media/audio/ui", "/system/media/audio/ui")

    /** Each effect's name in the framework's table, and the file AOSP's own table gives it. */
    private val SYSTEM_FX_FILES = mapOf(
        AudioManager.FX_KEY_CLICK to ("FX_KEY_CLICK" to "Effect_Tick.ogg"),
        AudioManager.FX_KEYPRESS_STANDARD to ("FX_KEYPRESS_STANDARD" to "KeypressStandard.ogg"),
    )

    private fun usageFor(stream: KeySoundStream): Int = when (stream) {
        KeySoundStream.SYSTEM -> AudioAttributes.USAGE_ASSISTANCE_SONIFICATION
        KeySoundStream.NOTIFICATION -> AudioAttributes.USAGE_NOTIFICATION
        KeySoundStream.MEDIA -> AudioAttributes.USAGE_MEDIA
    }

    @Synchronized
    private fun ensurePool(context: Context): SoundPool {
        pool?.let { return it }
        val p = SoundPool.Builder()
            // Eight rather than four: a pack with release samples puts two
            // sounds in the air per keystroke, and the release of the key
            // before last is still ringing while the next one goes down. At
            // four, a fast run on a long-tailed pack starts cutting its own
            // oldest stream — audible as keys that stop finishing.
            .setMaxStreams(8)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(usageFor(stream))
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
        p.setOnLoadCompleteListener { loaded, sampleId, status ->
            val waiting = synchronized(this) {
                if (status == 0) loadedIds.add(sampleId) else failedIds.add(sampleId)
                pending.remove(sampleId)
            }
            // The press that found it still decoding (#1711), unless it has
            // gone stale. Played on the pool that loaded it, which is this one
            // even if [useStream] has since dropped it from [pool].
            if (status == 0 && waiting != null && SystemClock.uptimeMillis() - waiting.at <= PENDING_MS) {
                loaded.play(sampleId, waiting.left, waiting.right, 1, 0, waiting.rate)
            }
        }
        // Runs on the keystroke path, so nothing here may throw: before the
        // first unlock (direct boot) the cache directory can be missing or
        // unwritable, and a failed write here used to take the whole IME
        // down (#1509). A style whose file is not on disk simply gets no id,
        // and play() already falls back to the system click for that.
        val dir = runCatching { cacheDir(context) }.getOrNull()
        if (dir != null) {
            for (style in SYNTHESIZED_STYLES) {
                val file = cacheFileFor(dir, style)
                if (!file.exists()) runCatching { writeWav(file, synthesize(style)) }
                if (file.exists()) soundIds[style] = load(p, file)
            }
        }
        pool = p
        return p
    }

    /** The three styles this object renders itself, rather than borrowing from the system. */
    private val SYNTHESIZED_STYLES =
        listOf(KeySoundStyle.POP, KeySoundStyle.THOCK, KeySoundStyle.CHIME)

    /**
     * Device-protected, so the chosen sound plays on the lock screen too:
     * before the first unlock the ordinary cache does not exist, and every
     * synthesized style fell back to the system click there. Three generated
     * waveforms, nothing of the user's, so nothing for the credential to guard.
     */
    private fun cacheDir(context: Context): File =
        File(DirectBoot.deviceContext(context).cacheDir, "keysounds").apply { mkdirs() }

    private fun cacheFileFor(dir: File, style: KeySoundStyle): File =
        File(dir, "${style.name.lowercase()}_v$CACHE_VERSION.wav")

    /**
     * Renders any missing waveform to the cache, taking no lock.
     *
     * Idempotent and safe to race with [ensurePool]: both skip a file that is
     * already there, and both write the same bytes for one that is not. See
     * [warmFiles] for why it is worth keeping out of the monitor.
     */
    private fun prepareCacheFiles(context: Context) {
        val dir = runCatching { cacheDir(context) }.getOrNull() ?: return
        for (style in SYNTHESIZED_STYLES) {
            val file = cacheFileFor(dir, style)
            if (!file.exists()) runCatching { writeWav(file, synthesize(style)) }
        }
    }

    // ---- synthesis ----

    /** One sine component: frequency sweeps [startHz] → [endHz] over the sound. */
    private class Partial(val startHz: Double, val endHz: Double, val gain: Double)

    /** Only the three synthesised styles reach here; the rest never call it. */
    private fun synthesize(style: KeySoundStyle): ShortArray = when (style) {
        // Low sine with a quick downward pitch bend: a soft bubble-pop thump.
        KeySoundStyle.POP -> render(
            durationMs = 55, decayMs = 16.0,
            partials = listOf(Partial(175.0, 110.0, 1.0)),
        )
        // Deeper fundamental plus a quiet octave, slower decay: the woody
        // bottomed-out sound of a lubed mechanical board.
        KeySoundStyle.THOCK -> render(
            durationMs = 120, decayMs = 38.0,
            partials = listOf(
                Partial(92.0, 80.0, 1.0),
                Partial(184.0, 160.0, 0.35),
            ),
        )
        // Two high inharmonic sines ringing out: a small bell strike.
        KeySoundStyle.CHIME -> render(
            durationMs = 150, decayMs = 50.0,
            partials = listOf(
                Partial(1568.0, 1568.0, 1.0),
                Partial(2093.0, 2093.0, 0.6),
            ),
        )
        else -> error("$style uses the system sound pack")
    }

    private fun render(durationMs: Int, decayMs: Double, partials: List<Partial>): ShortArray {
        val n = SAMPLE_RATE * durationMs / 1000
        val attack = SAMPLE_RATE * 2 / 1000 // 2 ms fade-in kills the onset click
        val phases = DoubleArray(partials.size)
        val mix = DoubleArray(n)
        var peak = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            var env = exp(-t * 1000.0 / decayMs)
            if (i < attack) env *= i.toDouble() / attack
            var sample = 0.0
            partials.forEachIndexed { j, part ->
                val hz = part.startHz + (part.endHz - part.startHz) * i / n
                phases[j] += 2.0 * PI * hz / SAMPLE_RATE
                sample += part.gain * sin(phases[j])
            }
            mix[i] = sample * env
            if (abs(mix[i]) > peak) peak = abs(mix[i])
        }
        val norm = if (peak > 0) 0.85 / peak else 0.0
        return ShortArray(n) { (mix[it] * norm * Short.MAX_VALUE).toInt().toShort() }
    }

    /** Minimal 16-bit mono PCM WAV container around [samples]. */
    private fun writeWav(file: File, samples: ShortArray) {
        val dataSize = samples.size * 2
        val header = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)               // PCM chunk size
        header.putShort(1)              // PCM format
        header.putShort(1)              // mono
        header.putInt(SAMPLE_RATE)
        header.putInt(SAMPLE_RATE * 2)  // byte rate
        header.putShort(2)              // block align
        header.putShort(16)             // bits per sample
        header.put("data".toByteArray())
        header.putInt(dataSize)
        val pcm = java.nio.ByteBuffer.allocate(dataSize).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        samples.forEach { pcm.putShort(it) }
        // Written to a sibling and renamed into place, never straight to the
        // destination. [prepareCacheFiles] runs this off the object's monitor
        // while [ensurePool] may be testing the same path with exists() and
        // handing it to SoundPool.load from the main thread — and an
        // outputStream() on the real path truncates it first, so that reader
        // could see a header with no samples behind it. SoundPool fails such a
        // load silently: the style would keep falling back to the system click
        // for the life of the process, with nothing to say why. A rename is
        // atomic within the directory, so a reader sees the old file or the
        // whole new one.
        val dir = file.parentFile ?: return
        val tmp = File.createTempFile(file.nameWithoutExtension, ".tmp", dir)
        try {
            tmp.outputStream().use {
                it.write(header.array())
                it.write(pcm.array())
            }
            if (!tmp.renameTo(file)) tmp.delete()
        } catch (e: java.io.IOException) {
            // Leave no partial sibling behind; the destination is untouched, so
            // the next ensurePool writes it under the lock the way it always did.
            tmp.delete()
            throw e
        }
    }
}
