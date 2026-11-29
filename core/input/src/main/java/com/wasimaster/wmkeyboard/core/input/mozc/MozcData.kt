package com.wasimaster.wmkeyboard.core.input.mozc

import com.wasimaster.wmkeyboard.core.input.composer.CjkDictPack
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictStore
import com.wasimaster.wmkeyboard.input.R
import java.io.File

/**
 * Mozc's system dictionary: the `mozc.data` file its own Android build
 * loads, built from Mozc's sources at the release libwmmozc is built from
 * (native/mozc-jni/build.sh --data) and published in the data repository,
 * in two sizes, beside the model "Neural conversion" uses.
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
     * Which build of WM Keyboard's additions the dictionaries carry
     * (native/mozc-jni/extras): collocations counted in a Leipzig corpus and
     * a suggestion filter in place of Mozc's placeholders, and in the extended
     * one the UT dictionaries' words. A new build of them is a new name.
     */
    private const val EXTRAS = "wm1"

    /** Mozc's own words, with the additions. A copy of the file before them still opens. */
    val pack: CjkDictPack = CjkDictPack(
        id = "mozc",
        langId = "ja",
        displayNameRes = R.string.core_input_mozc_pack_title,
        descriptionRes = R.string.core_input_mozc_pack_subtitle,
        path = "cjk/mozc/mozc-$MOZC_VERSION-$EXTRAS.data",
        sizeBytes = 19_913_255L,
        sha256 = "d1ffda9ee4b838c21b46f6e50c4f51afee85e49e5e66c61175f3f3b7df39cb39",
        fileName = "mozc-$MOZC_VERSION-$EXTRAS.data",
        legacyFileNames = listOf("mozc-$MOZC_VERSION.data"),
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
        path = "cjk/mozc/mozc-$MOZC_VERSION-$EXTRAS-extended.data",
        sizeBytes = 51_136_831L,
        sha256 = "ea51a8a80186719abfbc59075e4e2f101ea2690238c6104bda4f2eadd2f1a1c4",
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
        path = "cjk/mozc/zenz-v3.2-xsmall-Q5_K_M-wm1.gguf",
        sizeBytes = 20_970_272L,
        sha256 = "ab18e7ab8a22959435b0f83e4f1cad6f452b84ef38a98362ee0f41f107a8f713",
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
