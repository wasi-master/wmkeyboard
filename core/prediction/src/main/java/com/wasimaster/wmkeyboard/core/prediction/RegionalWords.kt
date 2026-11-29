package com.wasimaster.wmkeyboard.core.prediction

/**
 * Everyday spoken words a language's downloaded list is missing, or counts so
 * low that its size cap or its noise floor drops them.
 *
 * Vietnamese's list is counted on written, mostly northern text: tui ("I" in
 * the south) six times, rứa and nác (central "so" and "water") once each, which
 * the download throws away, and chừ or nớ not at all. So a word typed every
 * day in Huế, Vinh or Cần Thơ was never offered, and was learned as if it
 * were a made-up one (#1593).
 *
 * Written by hand for this keyboard, not taken from any list. The counts are
 * on the downloaded list's scale and sit well under the standard words a
 * reading would compete with. A word the list counts higher keeps its own
 * count, the two being searched as one ([CompositeWordSource]).
 */
object RegionalWords {

    /** Said constantly where they are said at all. */
    private const val COMMON = 300

    /** The rest. */
    private const val FAMILIAR = 90

    private const val VIETNAMESE_COMMON =
        "mô tê răng rứa chừ ni nớ mần mạ mi tui hông hổng nầy mầy vầy ổng bả ảnh trển nhiêu má tía thiệt xài bự vô lẹ"

    private const val VIETNAMESE_FAMILIAR =
        "nác mệ bọ eng choa tau hỉ nỏ cươi trốc tru ngái rú chộ đọi gấy cấy mụ hung bây " +
            "nghen hén nè hen dìa dô dzô dzậy ngoải trỏng bển hổm nẫy xạo rầu dĩa mền mùng hột bắp " +
            "xỉu quẹo nhậu kiếng chớ nhứt hường cưng ghe xuồng giỡn bịnh ưng ráng dòm ngó dóc rớt mướn mập"

    private val vietnamese: PackedTrie by lazy {
        PackedTrie.of(
            VIETNAMESE_COMMON.split(' ').map { it to COMMON } +
                VIETNAMESE_FAMILIAR.split(' ').map { it to FAMILIAR },
        )
    }

    /**
     * [downloaded], a language's own list, with its regional words beside it
     * when there are any. Nothing is added where there is no list: a hundred
     * words on their own would pass for one.
     */
    fun beside(langId: String, downloaded: WordSource?): WordSource? = when {
        downloaded == null -> null
        langId == VietnameseForms.LANGUAGE -> CompositeWordSource.of(listOf(downloaded, vietnamese))
        else -> downloaded
    }
}
