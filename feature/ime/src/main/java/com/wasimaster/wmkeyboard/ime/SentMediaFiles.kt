package com.wasimaster.wmkeyboard.ime

import java.io.File
import java.security.MessageDigest

/**
 * Names for the files the media cache makes out of a picture on its way into
 * an app: the GIF, PNG or square made from it, and the copy of an imported
 * GIF that is sent in its place.
 *
 * They were named by the picture's own file name alone. Every offline GIF
 * pack numbers its files from one, so the first GIF of each was `000001`: the
 * first one ever converted stayed in the cache under that name and went out
 * for all the others, until the cache was cleared (#1842). The receiving app
 * may keep a picture by its address as well, so an address is never used for
 * a second picture either.
 */
internal object SentMediaFiles {

    private const val TAG_BYTES = 6

    /**
     * [file]'s name without its extension, and a tag of where it is, how long
     * it is and when it was written, so another file of that name, or the same
     * one written again, gets a name of its own. The name comes first, since
     * [ProviderMediaCleanup] goes by how it starts.
     */
    fun stem(file: File): String {
        val identity = "${file.path}|${file.length()}|${file.lastModified()}"
        val digest = MessageDigest.getInstance("SHA-256").digest(identity.toByteArray())
        val tag = digest.take(TAG_BYTES).joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
        return "${file.nameWithoutExtension}_$tag"
    }

    /**
     * A copy of [file] in [mediaDir] under its own [stem], made once, or
     * [file] itself when it cannot be copied. Blocking.
     */
    fun copyOf(file: File, mediaDir: File): File {
        val copy = File(mediaDir, "${stem(file)}.${file.extension}")
        if (copy.isFile && copy.length() == file.length()) {
            // The cache keeps its newest files.
            copy.setLastModified(System.currentTimeMillis())
            return copy
        }
        return runCatching { file.copyTo(copy, overwrite = true) }.getOrDefault(file)
    }
}
