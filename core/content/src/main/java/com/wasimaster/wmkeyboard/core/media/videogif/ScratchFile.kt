package com.wasimaster.wmkeyboard.core.media.videogif

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.io.RandomAccessFile

/**
 * A temporary file that cannot be left behind. Its name is deleted as soon as
 * it is open, and the system frees its space when it is closed, including
 * when Android ends the app in the middle of the work.
 */
class ScratchFile private constructor(private val file: RandomAccessFile) : Closeable {

    /** Writes to the end of the file. It needs no closing of its own. */
    val out: OutputStream = object : OutputStream() {
        override fun write(b: Int) = file.write(b)

        override fun write(b: ByteArray, off: Int, len: Int) = file.write(b, off, len)
    }

    val size: Long get() = file.length()

    /** Empties the file, to write it again from the start. */
    fun reset() {
        file.setLength(0)
        file.seek(0)
    }

    /** Copies the whole file to [target]. [check] runs before each piece, and stops the copy by throwing. */
    fun copyTo(target: OutputStream, check: () -> Unit = {}) {
        file.seek(0)
        val buffer = ByteArray(BUFFER_BYTES)
        while (true) {
            check()
            val read = file.read(buffer)
            if (read < 0) return
            target.write(buffer, 0, read)
        }
    }

    override fun close() = file.close()

    companion object {
        private const val BUFFER_BYTES = 64 * 1024

        /** A new, empty one, on the storage that holds [dir]. */
        fun create(dir: File): ScratchFile {
            dir.mkdirs()
            val path = File.createTempFile("video_gif", ".part", dir)
            try {
                val file = RandomAccessFile(path, "rw")
                if (path.delete()) return ScratchFile(file)
                file.close()
                throw IOException("the temporary file's name could not be removed")
            } finally {
                path.delete()
            }
        }
    }
}
