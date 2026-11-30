package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.text.VietnameseTones

/**
 * The words a Vietnamese list spells in one tone style, spelled in the other
 * ([VietnameseTones]).
 *
 * Lists mix the two. The downloadable one has hòa 3,490 times and hoà 101,
 * and lòa 24 times with no loà at all, so a word typed in the style its list
 * uses less was ranked as a rare word or was no word. Both spellings get the larger count here, and the engine offers the
 * one that is asked for ([SuggestionEngine.oldToneStyle]).
 *
 * Public so its tests in `:app` can reach it.
 */
object VietnameseToneWords {

    /**
     * [list] for [langId], with those spellings beside it. The list itself is
     * left alone, so what it holds, and what can be deleted from it, is the same.
     */
    fun beside(langId: String, list: WordSource): WordSource {
        if (langId != VietnameseForms.LANGUAGE) return list
        val twins = twins(list::frequencyOf) ?: return list
        return CompositeWordSource.of(listOf(list, twins))
    }

    /**
     * The spellings [count] has less often than their other one, under the
     * other one's count, or null when there are none. A few hundred lookups
     * at most, one for each spelling a syllable can have.
     */
    fun twins(count: (String) -> Int): PackedTrie? {
        val entries = ArrayList<Pair<String, Int>>()
        for ((new, old) in VietnameseTones.PAIRS) {
            val newCount = count(new)
            val oldCount = count(old)
            if (newCount > oldCount) entries += old to newCount
            if (oldCount > newCount) entries += new to oldCount
        }
        return if (entries.isEmpty()) null else PackedTrie.of(entries)
    }
}
