package com.wasimaster.wmkeyboard.core.input.mozc

import com.wasimaster.wmkeyboard.core.input.composer.CjkDictPack
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictStore
import com.wasimaster.wmkeyboard.input.R
import java.io.File

/**
 * Mozc's system dictionary: the `mozc.data` file its own Android build
 * loads, built from Mozc's sources at the release libwmmozc is built from
 * (native/mozc-jni/build.sh --data) and published in the data repository.
 * Beside it are two packs whose files are not published yet, so nothing
 * offers them ([CjkDictPack.available]): the extended dictionary, and the
 * model "Neural conversion" uses.
 * Kept out of the library so the library stays small and the dictionary
 * downloads only for whoever picks Mozc.
 *
 * An ordinary [CjkDictPack], so it goes through the CJK pack path
 * unchanged: `CjkDictDownloadManager` fetches it resumably, checks the
 * pinned SHA-256 and moves it into `cjk_dicts/mozc/`, and the offline import
 * installs the same file by its published name. The built-in Japanese
 * composer never reads it.
 *
 * The dictionary has to come from the same Mozc release as the library: its
 * format is the library's. A Mozc update therefore publishes a new file
 * under a new name, and the old name moves to `legacyFileNames` only if the
 * old data still loads in the new library.
 */
object MozcData {

    /** The Mozc release the library and these dictionaries are built from. */
    const val MOZC_VERSION = "3.35.6354"

    /**
     * The build of WM Keyboard's additions (native/mozc-jni/extras) that the
     * next dictionaries will carry; [pack] is still Mozc's own: collocations counted in a Leipzig corpus and
     * a suggestion filter in place of Mozc's placeholders, and in the extended
     * one the UT dictionaries' words. A new build of them is a new name.
     */
    private const val EXTRAS = "wm1"

    /** Mozc's own dictionary, as its release builds it. */
    val pack: CjkDictPack = CjkDictPack(
        id = "mozc",
        langId = "ja",
        displayNameRes = R.string.core_input_mozc_pack_title,
        descriptionRes = R.string.core_input_mozc_pack_subtitle,
        path = "cjk/mozc/mozc-$MOZC_VERSION.data",
        sizeBytes = 19_001_738L,
        sha256 = "7a47a2b3958baeb0796345aec2c3f380b1d783d6fa399c8a0c358a197bee6046",
        fileName = "mozc-$MOZC_VERSION.data",
    )

    /**
     * [pack] with some two million more words: the Mozc UT dictionaries'
     * (Japanese Wikipedia's titles, SudachiDict, mecab-ipadic-NEologd, EDICT2,
     * place names), without the GPL ones.
     */
    val extendedPack: CjkDictPack = CjkDictPack(
        id = "mozc_extended",
        langId = "ja",
        displayNameRes = R.string.core_input_mozc_extended_pack_title,
        descriptionRes = R.string.core_input_mozc_extended_pack_subtitle,
        path = "", // not published yet, so [CjkDictPack.available] is false
        sizeBytes = 0L,
        sha256 = "",
        fileName = "mozc-$MOZC_VERSION-$EXTRAS-extended.data",
    )

    /**
     * zenz-v3.2-xsmall (Keita Miwa, CC BY-SA 4.0), the neural model "Neural
     * conversion" runs on llama.cpp ([MozcNeural]): Hugging Face's file at
     * revision 42cab83 with two header fields fixed for upstream llama.cpp
     * (native/mozc-jni/extras/zenz_pretokenizer.py), the weights untouched.
     */
    val zenzPack: CjkDictPack = CjkDictPack(
        id = "zenz",
        langId = "ja",
        displayNameRes = R.string.core_input_zenz_pack_title,
        descriptionRes = R.string.core_input_zenz_pack_subtitle,
        path = "", // not published yet, so [CjkDictPack.available] is false
        sizeBytes = 0L,
        sha256 = "",
        fileName = "zenz-v3.2-xsmall-Q5_K_M-wm1.gguf",
    )

    val packs: List<CjkDictPack> = listOf(pack, extendedPack, zenzPack)

    /** Whether the user picked the extended dictionary; pushed in by [MozcEngine.configure]. */
    @Volatile
    var extended: Boolean = false

    /**
     * The dictionary to open: the one picked, else the other one when only
     * it is on the device, so switching never leaves Mozc with nothing while
     * the picked one downloads. Null while there is neither.
     */
    fun file(filesDir: File): File? {
        val first = if (extended) extendedPack else pack
        val second = if (extended) pack else extendedPack
        return present(filesDir, first) ?: present(filesDir, second)
    }

    /** zenz's model file, or null while it is not downloaded. */
    fun zenzFile(filesDir: File): File? = present(filesDir, zenzPack)

    /** [pack]'s file, or a copy of an earlier version of it, which still opens. */
    private fun present(filesDir: File, pack: CjkDictPack): File? =
        CjkDictStore.packFile(filesDir, pack).takeIf(File::isFile)
            ?: pack.legacyFileNames.map { File(CjkDictStore.packDir(filesDir, pack), it) }.firstOrNull(File::isFile)
}
