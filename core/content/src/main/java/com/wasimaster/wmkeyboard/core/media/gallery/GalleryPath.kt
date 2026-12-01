package com.wasimaster.wmkeyboard.core.media.gallery

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.MediaStore
import java.io.File

/**
 * Where a photo or video is on the phone, as a full path (#1658), or nothing
 * when that isn't known.
 *
 * Read for the one item whose details are open and never kept with it, so it
 * cannot go out with a copy that is sent. Not logged.
 *
 * MediaStore's `_data` column holds the path, but it is deprecated and can be
 * empty, or out of step with the rest of the row. So it is checked against the
 * row's own folder and name, and then against the storage itself. With the
 * column empty, the path is built from the row's volume, folder and name, and
 * is used only when a file is there.
 */
object GalleryPath {

    // Spelled out, as in GalleryStore: the first is deprecated and the others are Android 10's.
    private const val DATA = "_data"
    private const val RELATIVE_PATH = "relative_path"
    private const val VOLUME_NAME = "volume_name"

    /** What MediaStore's row says about where its file is. Null is a column that is missing or empty. */
    data class Row(
        val data: String?,
        /** From the top of the volume, such as `DCIM/Camera/`; `/` is the top itself. */
        val relativePath: String?,
        val name: String?,
        /** Where the row's volume is mounted. */
        val volumeRoot: String?,
    )

    /**
     * [item]'s path, or null. Blocks, so not on the main thread. A picked file
     * and a server's picture aren't library rows and have none, not even once
     * the keyboard has fetched a copy of its own.
     */
    fun of(context: Context, item: GalleryItem): String? {
        if (item.isPicked || item.sourceUri != null) return null
        return runCatching { read(context, item)?.let { known(it, ::isThere) } }.getOrNull()
    }

    /**
     * The path [row] gives. [isThere] says whether a file is at a path, or
     * null when Android won't let the keyboard look: `_data` then has to agree
     * with the row's folder and name, and a path that was built isn't used.
     */
    fun known(row: Row, isThere: (String) -> Boolean?): String? {
        val name = row.name?.takeIf { it.isNotBlank() }
        val folder = row.relativePath?.takeIf { it.isNotBlank() }?.trim('/')
        val end = when {
            name == null -> null
            folder.isNullOrEmpty() -> "/$name"
            else -> "/$folder/$name"
        }
        val stored = row.data?.takeIf { it.isNotBlank() }
        if (stored != null) {
            if (!isPlain(stored) || (end != null && !stored.endsWith(end))) return null
            val agrees = end != null && folder != null
            return stored.takeIf { isThere(it) ?: agrees }
        }
        val root = row.volumeRoot?.trimEnd('/')?.takeIf { it.isNotEmpty() }
        if (root == null || end == null || folder == null) return null
        return (root + end).takeIf { isPlain(it) && isThere(it) == true }
    }

    /** A full path to something, with no step back up in it. */
    private fun isPlain(path: String): Boolean =
        path.startsWith('/') && !path.endsWith('/') && path.split('/').none { it == "." || it == ".." }

    private fun read(context: Context, item: GalleryItem): Row? {
        val scoped = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val columns = buildList {
            add(DATA)
            // Before Android 10 there is no folder column, and the name can be a title of its own.
            if (scoped) {
                add(RELATIVE_PATH)
                add(MediaStore.MediaColumns.DISPLAY_NAME)
                add(VOLUME_NAME)
            }
        }.toTypedArray()
        return context.contentResolver.query(item.uri, columns, null, null, null)?.use { c ->
            if (!c.moveToFirst()) return@use null
            fun text(column: String): String? {
                val index = c.getColumnIndex(column)
                return if (index < 0 || c.isNull(index)) null else c.getString(index)
            }
            if (!scoped) return@use Row(text(DATA), null, null, null)
            Row(
                data = text(DATA),
                relativePath = text(RELATIVE_PATH),
                name = text(MediaStore.MediaColumns.DISPLAY_NAME),
                volumeRoot = rootOf(context, text(VOLUME_NAME)),
            )
        }
    }

    /** Where MediaStore's volume [name] is mounted: the phone's own storage, an SD card or a USB drive. */
    private fun rootOf(context: Context, name: String?): String? {
        if (name.isNullOrBlank() || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return context.getSystemService(StorageManager::class.java)?.storageVolumes.orEmpty()
            .firstOrNull { it.mediaStoreVolumeName == name }?.directory?.path
    }

    /** Whether a file is at [path]; null on an Android 10 phone that keeps other apps' files out of sight. */
    private fun isThere(path: String): Boolean? {
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && !Environment.isExternalStorageLegacy()) return null
        return File(path).isFile
    }
}
