package com.wasimaster.wmkeyboard.core.notes

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.wasimaster.wmkeyboard.core.media.gallery.MediaPrep
import java.io.ByteArrayOutputStream

/** Pictures on their way into a note, from the notes editor or from a copied picture (#1997). */
object NotePictures {

    /** The longest side a note's picture is kept at. */
    private const val EDGE = 2048
    private const val JPEG_QUALITY = 85

    /**
     * The picture at [uri] into the notes' attachments: decoded upright, no
     * wider or taller than [EDGE], and stored as a JPEG (a PNG when it has
     * transparency). Returns its name, or null when it could not be read or
     * written. Blocking.
     */
    fun store(context: Context, uri: Uri): String? {
        val bitmap = MediaPrep.decode(context, uri, EDGE) ?: return null
        return try {
            val out = ByteArrayOutputStream()
            val png = bitmap.hasAlpha()
            bitmap.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            NoteAttachments.save(context.filesDir, out.toByteArray(), if (png) "png" else "jpg")
        } catch (_: Exception) {
            null
        } finally {
            bitmap.recycle()
        }
    }

    /** The picture [name], as a note's text shows it. */
    fun link(name: String): String = "![](${NoteAttachments.URL_PREFIX}$name)"
}
