package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Base64OutputStream
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.fonts.FontStore
import com.wasimaster.wmkeyboard.core.settings.ThemeFonts
import com.wasimaster.wmkeyboard.core.settings.ThemeSetup
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.withPhotoOnShow
import com.wasimaster.wmkeyboard.core.theme.ThemeCodec
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.embeddedImageCount
import com.wasimaster.wmkeyboard.core.theme.localImagePaths
import com.wasimaster.wmkeyboard.core.theme.selfAndVariants
import com.wasimaster.wmkeyboard.core.theme.withEmbeddedImages
import com.wasimaster.wmkeyboard.core.theme.withExtractedImages
import com.wasimaster.wmkeyboard.core.theme.withFreshIds
import com.wasimaster.wmkeyboard.core.util.MAX_THEME_BYTES
import com.wasimaster.wmkeyboard.core.util.requireOutputStream
import com.wasimaster.wmkeyboard.core.util.safeQuantityString
import com.wasimaster.wmkeyboard.core.util.safeString
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FilterOutputStream
import java.io.OutputStream
import kotlinx.coroutines.flow.first

/**
 * A zip of theme files, as Export selected writes it ([PackBundle]), read for
 * the theme screen's import and for one opened from a file manager or shared
 * from a chat app.
 *
 * Read a theme at a time: each one's pictures go to files as it is read, so
 * what is kept is the theme without them. Saving is the caller's, in one
 * write for the whole zip (`replaceCustomThemes`): a write per theme rewrote
 * the whole settings store and re-encoded the growing theme library each
 * time, and a zip of 193 themes did that 193 times over.
 */
internal object ThemeBundles {

    /** Whether [uri] is a zip of theme files, by its first entry. Blocking. */
    fun isBundle(context: Context, uri: Uri): Boolean = PackBundle.isBundle(context, uri, ThemeCodec.FILE_EXTENSION)

    /** What a zip gave: its themes, the names of the files in it that did not read, and the pictures left out. */
    class Read(val themes: List<ThemeSpec>, val failed: List<String>, val lostPictures: Int)

    /**
     * Every theme in the zip at [uri], with fresh ids from [idStem] and its
     * pictures already in the theme images folder. [onRead] gets the count so
     * far, for a progress line. An entry that is not a theme is named in
     * [Read.failed]. Blocking: call it off the main thread.
     */
    fun read(context: Context, uri: Uri, idStem: String, onRead: (Int) -> Unit = {}): Read {
        val themes = ArrayList<ThemeSpec>()
        val failed = ArrayList<String>()
        var lost = 0
        runCatching {
            PackBundle.forEachPack(context, uri, ThemeCodec.FILE_EXTENSION) { name, input ->
                val parsed = runCatching { input?.use { it.readBytes().decodeToString() } }.getOrNull()
                    ?.let(ThemeCodec::decode)
                if (parsed == null) {
                    failed += name
                } else {
                    val unpacked = UnpackedTheme.of(context, parsed, "${idStem}_z${themes.size}")
                    themes += unpacked.theme
                    lost += unpacked.lostPictures
                    onRead(themes.size)
                }
            }
        }
        return Read(themes, failed, lost)
    }
}

/**
 * A theme read from a file, ready to store: fresh ids, its pictures written to
 * the theme images folder, and how many of them could not be.
 */
internal class UnpackedTheme(val theme: ThemeSpec, val lostPictures: Int) {

    /** The id of the look the file says to switch to; see [ThemeCodec.encodeFileTo]. */
    fun lookId(openLook: Int): String = (theme.selfAndVariants().getOrNull(openLook) ?: theme).id

    companion object {
        /** Blocking: call it off the main thread. */
        fun of(context: Context, parsed: ThemeSpec, id: String): UnpackedTheme {
            // Its fonts join the Fonts screen first, so the pictures are what is left to count.
            val spec = ThemeFonts.install(parsed, FontStore.get(context))
            val carried = spec.embeddedImageCount()
            val stored = spec.withFreshIds(id).withExtractedImages(themeImagesDir(context))
            val written = stored.localImagePaths().count { File(it).isFile }
            return UnpackedTheme(stored, (carried - written).coerceAtLeast(0))
        }
    }
}

/**
 * What an import says about a theme it took: its name, then that it holds
 * several looks, since only one of them is on the keyboard, then any picture
 * that stayed behind.
 */
internal fun themeImportedMessage(context: Context, name: String, unpacked: UnpackedTheme): String = buildString {
    append(context.safeString(R.string.theme_import_done_message, name))
    val looks = unpacked.theme.selfAndVariants().size
    if (looks > 1) {
        append(' ').append(context.resources.safeQuantityString(R.plurals.theme_import_looks, looks, looks))
    }
    appendLostPictures(context, unpacked.lostPictures, R.plurals.theme_import_lost_pictures)
}

/** The line about [lost] pictures, from [message], on a paragraph of its own; nothing when none were lost. */
internal fun StringBuilder.appendLostPictures(context: Context, lost: Int, message: Int) {
    if (lost > 0) append("\n\n").append(context.resources.safeQuantityString(message, lost, lost))
}

/** Each theme with the photo the rotation shows on it, where it has none of its own; see [withPhotoOnShow]. */
internal suspend fun List<ThemeSpec>.withPhotosOnShow(repository: SettingsRepository): List<ThemeSpec> {
    val settings = repository.settings.first()
    val states = repository.photoRotationStates.first()
    return map { theme ->
        theme.withPhotoOnShow(states, settings.photoBackground, settings.keyboardThemeId) { File(it).isFile }
    }
}

/** Writing themes to files, and what there is to say about it afterwards. */
internal object ThemeExport {

    /**
     * [theme] written to [out] with its pictures inside, naming [openLook] as
     * the look to switch to, and with [setup] the fonts, icons and shapes the
     * settings add. Answers how many pictures could not be read.
     */
    fun write(theme: ThemeSpec, openLook: Int, out: OutputStream, setup: ThemeSetup? = null): Int {
        val wanted = theme.localImagePaths().size
        // Each picture goes in as a stand-in first and is streamed into its
        // place below. Read whole and turned into base64 text in memory, a
        // 37 MB GIF ran the phone out of memory, and the export left it out
        // as unreadable (#1825).
        val pictures = ArrayList<File>()
        val packed = (setup?.filled(theme) ?: theme).withEmbeddedImages { path ->
            val file = File(path)
            if (!file.isFile || !file.canRead()) return@withEmbeddedImages null
            pictures += file
            "$PICTURE_MARK${pictures.lastIndex}$PICTURE_MARK_END"
        }
        val json = ByteArrayOutputStream().also { buffer ->
            ThemeCodec.encodeFileTo(setup?.embedInto(packed) ?: packed, buffer, openLook)
        }.toByteArray()
        splicePictures(json, pictures, out)
        return (wanted - packed.embeddedImageCount()).coerceAtLeast(0)
    }

    /**
     * Writes [json] to [out] with every stand-in [write] left in it replaced
     * by its picture from [pictures], as base64 streamed straight from the
     * file: never more than a buffer of it in memory.
     */
    private fun splicePictures(json: ByteArray, pictures: List<File>, out: OutputStream) {
        val mark = PICTURE_MARK.toByteArray(Charsets.US_ASCII)
        var from = 0
        var at = json.indexOf(mark, from)
        while (at >= 0) {
            out.write(json, from, at - from)
            var end = at + mark.size
            var index = 0
            while (json[end] != PICTURE_MARK_END.code.toByte()) {
                index = index * DECIMAL + (json[end] - '0'.code.toByte())
                end++
            }
            pictures[index].inputStream().use { input ->
                Base64OutputStream(KeepOpen(out), Base64.NO_WRAP).use { encoder -> input.copyTo(encoder) }
            }
            from = end + 1
            at = json.indexOf(mark, from)
        }
        out.write(json, from, json.size - from)
    }

    /** Where [mark] first starts in this array at or after [from]; -1 when it never does. */
    private fun ByteArray.indexOf(mark: ByteArray, from: Int): Int {
        var start = from
        while (start <= size - mark.size) {
            var i = 0
            while (i < mark.size && this[start + i] == mark[i]) i++
            if (i == mark.size) return start
            start++
        }
        return -1
    }

    /**
     * The stand-in for a picture: the mark, its number in the list, then
     * [PICTURE_MARK_END]. Letters JSON writes as they are, so it comes out of
     * the encoder unchanged, and nothing a theme holds looks like it.
     */
    private const val PICTURE_MARK = "wmkb-picture-to-come-7f3a9c-"
    private const val PICTURE_MARK_END = '~'
    private const val DECIMAL = 10

    /** Passes writes through to [out] but leaves it open when closed, for the base64 encoder's close. */
    private class KeepOpen(out: OutputStream) : FilterOutputStream(out) {
        override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)

        override fun close() = out.flush()
    }

    /**
     * Writes one theme to [uri]. Null when there is nothing to say; a message
     * when the file was not written, came out without a picture, or is larger
     * than an import reads. All three used to pass without a word and show up
     * as a plain keyboard on the other phone (#1825). Blocking.
     */
    fun toFile(context: Context, uri: Uri, theme: ThemeSpec, openLook: Int, setup: ThemeSetup? = null): String? {
        var bytes = 0L
        val lost = runCatching {
            context.contentResolver.requireOutputStream(uri).use { raw ->
                val counted = Counting(raw.buffered())
                val lost = write(theme, openLook, counted, setup)
                counted.flush()
                bytes = counted.count
                lost
            }
        }.getOrNull() ?: return context.getString(R.string.pick_export_error)
        if (lost == 0 && bytes <= MAX_THEME_BYTES) return null
        return buildString {
            append(context.resources.safeQuantityString(R.plurals.pick_exported_message, 1, 1))
            appendLostPictures(context, lost, R.plurals.theme_export_lost_pictures)
            if (bytes > MAX_THEME_BYTES) {
                append("\n\n").append(
                    context.safeString(R.string.theme_export_too_large, (MAX_THEME_BYTES / BYTES_PER_MB).toInt()),
                )
            }
        }
    }

    private const val BYTES_PER_MB = 1024L * 1024

    private class Counting(out: OutputStream) : FilterOutputStream(out) {
        var count = 0L
            private set

        override fun write(b: Int) {
            out.write(b)
            count++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            count += len
        }
    }
}
