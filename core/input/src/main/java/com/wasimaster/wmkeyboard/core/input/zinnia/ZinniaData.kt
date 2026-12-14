package com.wasimaster.wmkeyboard.core.input.zinnia

import com.wasimaster.wmkeyboard.core.input.composer.CjkDictPack
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictStore
import com.wasimaster.wmkeyboard.input.R
import java.io.File

/**
 * zinnia's handwriting models for Japanese, Simplified Chinese and
 * Traditional Chinese, published in the data repository. Japanese is the
 * Tegaki project's 0.3 release byte for byte. The Chinese two are trained by
 * `native/zinnia-jni/train` on the drawings Tegaki trained its own on: one a
 * character, some in an order nobody writes, so that 好 written the usual way
 * was not among the first thousand readings. The recogniser itself
 * (libwmzinnia, `:core:intelligence`) reads one of these per language; the
 * handwriting panel offers the download.
 *
 * Ordinary [CjkDictPack]s, so they go through the CJK pack path unchanged:
 * `CjkDictDownloadManager` fetches each resumably, checks the pinned SHA-256
 * and moves it into `cjk_dicts/<id>/`, and the offline import installs the
 * same file by its published name. They are listed only with the
 * handwriting models, never on a language's dictionary screen.
 *
 * Licence: LGPL 2.1, inherited from the Tomoe stroke data the models are
 * trained on (data repository `cjk/zinnia/COPYING`). The drawings, and the
 * Japanese model, are the files in Debian's `tegaki-zinnia-japanese` and
 * `tegaki-zinnia-simplified-chinese` 0.3 source packages and in
 * `tegaki-zinnia-traditional-chinese-0.3.zip`, whose SHA-1 OpenMandriva's
 * and pkgsrc's packaging records agree on.
 */
object ZinniaData {

    /** The Tegaki release the Japanese model is, and the Chinese ones were until [CHINESE_VERSION]. */
    const val TEGAKI_VERSION = "0.3"

    /** Our own training of the Chinese models. A new one goes out under a new name. */
    const val CHINESE_VERSION = "wm1"

    val japanese: CjkDictPack = CjkDictPack(
        id = "zinnia_ja",
        langId = "ja",
        displayNameRes = R.string.core_input_zinnia_ja_pack_title,
        descriptionRes = R.string.core_input_zinnia_pack_subtitle,
        path = "cjk/zinnia/handwriting-ja-$TEGAKI_VERSION.model",
        sizeBytes = 26_068_668L,
        sha256 = "d58618576d12c1ea38992606f30d19158a0a3beda3ac23bacccf1e48e651f2b2",
        fileName = "handwriting-ja-$TEGAKI_VERSION.model",
    )

    val simplifiedChinese: CjkDictPack = CjkDictPack(
        id = "zinnia_zh_hans",
        langId = "zh",
        displayNameRes = R.string.core_input_zinnia_zh_hans_pack_title,
        descriptionRes = R.string.core_input_zinnia_pack_subtitle,
        path = "cjk/zinnia/handwriting-zh_CN-$CHINESE_VERSION.model",
        sizeBytes = 27_238_824L,
        sha256 = "7ec73ff5706170d4833cabc3d581f9b6eeff11a3a38e01ade4b258d54227c649",
        fileName = "handwriting-zh_CN-$CHINESE_VERSION.model",
        legacyFileNames = listOf("handwriting-zh_CN-$TEGAKI_VERSION.model"),
    )

    val traditionalChinese: CjkDictPack = CjkDictPack(
        id = "zinnia_zh_hant",
        langId = "zh",
        displayNameRes = R.string.core_input_zinnia_zh_hant_pack_title,
        descriptionRes = R.string.core_input_zinnia_pack_subtitle,
        path = "cjk/zinnia/handwriting-zh_TW-$CHINESE_VERSION.model",
        sizeBytes = 51_533_864L,
        sha256 = "e966d2a3c8ff0354e2cc3f7c8e3181bf24e407aa95ce7e6b233bd440e39fa0e6",
        fileName = "handwriting-zh_TW-$CHINESE_VERSION.model",
        legacyFileNames = listOf("handwriting-zh_TW-$TEGAKI_VERSION.model"),
        alsoLangIds = setOf("yue"),
    )

    val packs: List<CjkDictPack> = listOf(japanese, simplifiedChinese, traditionalChinese)

    /** [pack]'s downloaded model, an earlier version of it while that is all there is, or null. */
    fun file(filesDir: File, pack: CjkDictPack): File? =
        CjkDictStore.packFile(filesDir, pack).takeIf(File::isFile) ?: CjkDictStore.legacyFile(filesDir, pack)
}
