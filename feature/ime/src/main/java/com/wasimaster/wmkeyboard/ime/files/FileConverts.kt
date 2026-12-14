package com.wasimaster.wmkeyboard.ime.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import com.wasimaster.wmkeyboard.core.files.DocFiles
import com.wasimaster.wmkeyboard.core.files.FileEntry
import com.wasimaster.wmkeyboard.core.files.FileOpProgress
import com.wasimaster.wmkeyboard.core.files.FilePlaces
import com.wasimaster.wmkeyboard.core.files.RemoteFiles
import com.wasimaster.wmkeyboard.core.media.gallery.MediaPrep
import com.wasimaster.wmkeyboard.core.plugins.PluginConverters
import com.wasimaster.wmkeyboard.core.plugins.PluginConverters.Reply
import com.wasimaster.wmkeyboard.core.plugins.PluginProviderRef
import com.wasimaster.wmkeyboard.core.plugins.PluginProviderRunner
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.ime.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The work behind the Files tool's Convert… (#1663): each picked file read
 * for a plugin's converter, the converter asked, and what it answered written
 * as a new file next to the original.
 *
 * A converter answers with text or small bytes, or with a recipe the keyboard
 * carries out with Android's own encoders: a picture re-encoded or resized
 * ([Reply.Image]), or pictures as the pages of a PDF ([Reply.Pdf]). Re-encoding
 * keeps no metadata, as the gallery's own re-encode keeps none.
 *
 * Blocking work on the caller's IO dispatcher; the file manager's op queue
 * runs it, with its progress bar and its Stop.
 */
internal class FileConverts(private val app: Context, private val plugins: FilePlugins) {

    /** What one Convert made, and the words for why it stopped short, if it did. */
    class Outcome(val made: List<String>, val failure: String?)

    private class Failed(message: String) : Exception(message)

    /**
     * Runs converter [ref] over [entries] with the option [values], writing
     * each result into the folder [dirOf] gives for its original. A converter with `multiple` is asked once with every file;
     * any other once a file. The first failure stops the rest. Stopped by the
     * user, it takes back what it had made.
     */
    suspend fun run(
        ref: PluginProviderRef,
        entries: List<FileEntry>,
        values: Map<String, String>,
        dirOf: (FileEntry) -> String?,
        progress: (FileOpProgress) -> Unit,
    ): Outcome {
        val spec = ref.provider
        val calls = if (spec.multiple) listOf(entries) else entries.map { listOf(it) }
        val made = ArrayList<String>()
        val job = currentCoroutineContext()[Job]
        try {
            calls.forEachIndexed { i, batch ->
                currentCoroutineContext().ensureActive()
                progress(FileOpProgress(i, calls.size, batch.first().name))
                val inputs = batch.map(::inputOf)
                val request = PluginConverters.request(spec, inputs, values)
                val answer = try {
                    plugins.convert(ref.key, request) { job?.isActive != false }
                } catch (e: PluginProviderRunner.ProviderException) {
                    currentCoroutineContext().ensureActive()
                    throw Failed(e.message.orEmpty())
                }
                currentCoroutineContext().ensureActive()
                val reply = PluginConverters.parse(answer)
                made += save(ref, reply, batch, inputs, dirOf)
            }
            progress(FileOpProgress(calls.size, calls.size, ""))
            return Outcome(made, null)
        } catch (e: CancellationException) {
            withContext(NonCancellable) { if (made.isNotEmpty()) DocFiles.delete(app, made) }
            throw e
        } catch (e: Failed) {
            return Outcome(made, e.message.orEmpty())
        } catch (@Suppress("TooGenericExceptionCaught") e: RuntimeException) {
            return Outcome(made, app.getString(R.string.ime_files_convert_went_wrong))
        } catch (e: OutOfMemoryError) {
            return Outcome(made, app.getString(R.string.ime_files_convert_too_big))
        }
    }

    /** [reply] for [batch] written next to the originals: the new files' paths. */
    private suspend fun save(
        ref: PluginProviderRef,
        reply: Reply,
        batch: List<FileEntry>,
        inputs: List<PluginConverters.Input>,
        dirOf: (FileEntry) -> String?,
    ): List<String> {
        val spec = ref.provider
        val first = batch.first()
        val dir = dirOf(first)
        val stem = PluginConverters.stemOf(first.name)
        val ext = PluginConverters.extensionFor(reply, spec)
        return when (reply) {
            Reply.Empty -> throw Failed(app.getString(R.string.ime_files_convert_nothing))
            Reply.Unreadable -> throw Failed(app.getString(R.string.ime_files_convert_unreadable))
            is Reply.Text -> listOf(write(dir, PluginConverters.outputName(reply.name, stem, ext)) { it.writeText(reply.text) })
            is Reply.Bytes -> listOf(write(dir, PluginConverters.outputName(reply.name, stem, ext)) { it.writeBytes(reply.bytes) })
            is Reply.Image -> batch.mapIndexed { i, entry ->
                currentCoroutineContext().ensureActive()
                val asked = reply.name.takeIf { batch.size == 1 }
                val name = PluginConverters.outputName(asked, PluginConverters.stemOf(entry.name), ext)
                write(dirOf(entry), name) { out -> encode(entry, inputs[i], reply, out) }
            }
            is Reply.Pdf -> listOf(write(dir, PluginConverters.outputName(reply.name, stem, ext)) { out -> pdf(batch, reply, out) })
        }
    }

    /** [fill] makes a file in the cache, which then goes to [dir] as [name]. */
    private suspend fun write(dir: String?, name: String, fill: suspend (File) -> Unit): String {
        if (dir == null) throw Failed(app.getString(R.string.ime_files_convert_not_saved))
        val temp = File(File(app.cacheDir, "convert").apply { mkdirs() }, "out-" + System.nanoTime())
        try {
            fill(temp)
            val mime = FilePlaces.mimeOf(name) ?: OCTET
            return DocFiles.saveNew(app, temp, dir, name, mime) ?: throw Failed(app.getString(R.string.ime_files_convert_not_saved))
        } finally {
            temp.delete()
        }
    }

    // ---- Reading -------------------------------------------------------------

    /** [entry] as the request describes it: its facts, a picture's upright size, a small file's bytes. */
    private fun inputOf(entry: FileEntry): PluginConverters.Input {
        val mime = entry.mime.ifEmpty { FilePlaces.mimeOf(entry.name).orEmpty() }
        val bytes = if (entry.size in 0..PluginConverters.INLINE_MAX.toLong()) readSmall(entry.path) else null
        val (w, h) = if (mime.startsWith("image/")) uprightSize(entry.path, bytes) else 0 to 0
        return PluginConverters.Input(entry.name, mime.ifEmpty { null }, entry.size, entry.modifiedMs, w, h, bytes)
    }

    private fun readSmall(path: String): ByteArray? = runCatching {
        DocFiles.input(app, path)?.use { input ->
            val bytes = input.readNBytesCompat(PluginConverters.INLINE_MAX + 1)
            bytes.takeIf { it.size <= PluginConverters.INLINE_MAX }
        }
    }.getOrNull()

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER)
        while (out.size() < limit) {
            val n = read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    /** A picture's width and height the way it is seen, its EXIF turn applied; 0 by 0 when Android cannot read it. */
    private fun uprightSize(path: String, bytes: ByteArray?): Pair<Int, Int> = runCatching {
        fun open() = bytes?.inputStream() ?: DocFiles.input(app, path)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching 0 to 0
        val orientation = open()?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
            ?: ExifInterface.ORIENTATION_NORMAL
        val turned = orientation in TURNED
        if (turned) bounds.outHeight to bounds.outWidth else bounds.outWidth to bounds.outHeight
    }.getOrDefault(0 to 0)

    /** Where Android's decoders can read [entry] from: the file, the document, or a server's file fetched into the cache. */
    private fun uriOf(entry: FileEntry): Uri? = when {
        RemoteFiles.isRemote(entry.path) -> RemoteFiles.cached(app, entry.path)?.let(Uri::fromFile)
        DocFiles.isDoc(entry.path) -> Uri.parse(entry.path)
        else -> Uri.fromFile(File(entry.path))
    }

    private fun decode(entry: FileEntry, maxEdge: Int): Bitmap =
        uriOf(entry)?.let { MediaPrep.decode(app, it, maxEdge) }
            ?: throw Failed(app.safeString(R.string.ime_files_convert_not_picture, entry.name))

    // ---- Recipes -------------------------------------------------------------

    /** [entry] re-encoded as [recipe] says, into [out]. */
    private fun encode(entry: FileEntry, input: PluginConverters.Input, recipe: Reply.Image, out: File) {
        val known = input.width > 0 && input.height > 0
        val (w, h) = if (known) PluginConverters.imageSize(input.width, input.height, recipe) else 0 to 0
        val decoded = decode(entry, if (known) maxOf(w, h) else PluginConverters.IMAGE_MAX_EDGE)
        val (tw, th) = if (known) w to h else PluginConverters.imageSize(decoded.width, decoded.height, recipe)
        var picture = decoded
        if (kotlin.math.abs(decoded.width - tw) > 1 || kotlin.math.abs(decoded.height - th) > 1) {
            picture = Bitmap.createScaledBitmap(decoded, tw, th, true)
            if (picture !== decoded) decoded.recycle()
        }
        val format = when (recipe.format) {
            "png" -> Bitmap.CompressFormat.PNG
            "webp" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            else -> Bitmap.CompressFormat.JPEG
        }
        // JPEG has no transparency: what was clear comes out white, not black.
        if (format == Bitmap.CompressFormat.JPEG && picture.hasAlpha()) {
            val flat = Bitmap.createBitmap(picture.width, picture.height, Bitmap.Config.ARGB_8888)
            Canvas(flat).apply {
                drawColor(Color.WHITE)
                drawBitmap(picture, 0f, 0f, null)
            }
            picture.recycle()
            picture = flat
        }
        try {
            val ok = out.outputStream().use { picture.compress(format, recipe.quality, it) }
            if (!ok) throw Failed(app.safeString(R.string.ime_files_convert_not_picture, entry.name))
        } finally {
            picture.recycle()
        }
    }

    /** [batch]'s pictures as the pages of one PDF, in order, into [out]. */
    private suspend fun pdf(batch: List<FileEntry>, recipe: Reply.Pdf, out: File) {
        val document = PdfDocument()
        try {
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            batch.forEachIndexed { i, entry ->
                currentCoroutineContext().ensureActive()
                val picture = decode(entry, PDF_EDGE)
                try {
                    val (pw, ph) = PluginConverters.pageSize(recipe.page, picture.width, picture.height)
                    val page = document.startPage(PdfDocument.PageInfo.Builder(pw, ph, i + 1).create())
                    val box = PluginConverters.placement(pw, ph, recipe.marginMm, picture.width, picture.height)
                    page.canvas.drawBitmap(picture, null, RectF(box[0], box[1], box[2], box[3]), paint)
                    document.finishPage(page)
                } finally {
                    picture.recycle()
                }
            }
            out.outputStream().use { document.writeTo(it) }
        } finally {
            document.close()
        }
    }

    private companion object {
        const val OCTET = "application/octet-stream"
        const val BUFFER = 8 * 1024

        /** The longest side a PDF page's picture is kept at: about 170 dots an inch on A4. */
        const val PDF_EDGE = 2000

        /** EXIF orientations that swap width and height. */
        val TURNED = setOf(
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_TRANSVERSE,
            ExifInterface.ORIENTATION_ROTATE_270,
        )
    }
}
