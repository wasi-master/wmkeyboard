package com.wasimaster.wmkeyboard.ime

/** Merges extra suggestions at positions in the composer's list and maps taps back to that list. */
internal class ConversionCandidateOrder(
    private val moved: List<Int>,
    private val movedWords: Set<String>,
    insertions: List<Pair<Int, List<String>>>,
) {
    private val placement = insertions.filter { (_, words) -> words.isNotEmpty() }
        .sortedBy { (index, _) -> index }
        .map { (index, words) -> index - moved.count { it < index } to words }

    fun into(candidates: List<String>): List<String> {
        if (placement.isEmpty()) return candidates
        val base = if (moved.isEmpty()) candidates else candidates.filterNot { it in movedWords }
        return buildList {
            var next = 0
            for ((index, words) in placement) {
                val end = index.coerceAtMost(base.size)
                addAll(base.subList(next, end))
                addAll(words)
                next = end
            }
            addAll(base.subList(next, base.size))
        }
    }

    fun composerIndex(index: Int): Int {
        var original = index
        for ((at, words) in placement) {
            if (original < at) break
            if (original < at + words.size) return -1
            original -= words.size
        }
        for (position in moved) if (position <= original) original++
        return original
    }
}
