package com.wasimaster.wmkeyboard.core.addons

import java.io.File

/**
 * The file behind an installed add-on whose [InstalledAddon.localRef] is a
 * file's path: a word list, an emoji keyword pack or a vocabulary pack.
 *
 * A word list and a vocabulary pack are switched off by renaming their file,
 * with [OFF_SUFFIX] on the end, and the record keeps the path it was
 * installed at. So the file may be at either name, and a record whose file
 * is at the other one is of an add-on that is still there.
 */
object AddonFiles {

    /** `CustomDictionaries.DISABLED_SUFFIX` and `VocabPacks.DISABLED_SUFFIX`, which this module can't see. */
    const val OFF_SUFFIX = ".off"

    /** Whether an add-on of [type] can be switched off by renaming its file. */
    private fun renames(type: AddonType): Boolean = type == AddonType.Dictionary || type == AddonType.Vocabulary

    /** [path] as it is while switched on: the same for one file on or off, and for its record. */
    fun onPath(path: String): String = path.removeSuffix(OFF_SUFFIX)

    /** [record]'s file where it is now, switched on or off; null when it is gone. */
    fun find(record: InstalledAddon): File? {
        if (record.localRef.isBlank()) return null
        if (!renames(record.type)) return File(record.localRef).takeIf { it.isFile }
        val on = File(onPath(record.localRef))
        return listOf(on, File(on.path + OFF_SUFFIX)).firstOrNull { it.isFile }
    }

    /** Whether [record]'s file is there and switched off. */
    fun isOff(record: InstalledAddon): Boolean =
        renames(record.type) && find(record)?.name?.endsWith(OFF_SUFFIX) == true
}
