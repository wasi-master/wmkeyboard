package com.wasimaster.wmkeyboard.core.gesture.latinime

import com.wasimaster.wmkeyboard.core.prediction.LexiconTrie
import com.wasimaster.wmkeyboard.core.prediction.TrieWalker
import java.lang.ref.WeakReference

/**
 * Which walkers were read, to tell whether the next ones hold the same words,
 * without keeping them in memory. The learned words come as a copy the
 * keyboard lets go of while it is hidden and makes again afterwards
 * ([com.wasimaster.wmkeyboard.core.prediction.UserLexicon.releaseWalk]), so
 * that one is known by its lexicon and version; any other by identity.
 */
internal class SeenWalkers(walkers: List<TrieWalker> = emptyList()) {

    private val seen = walkers.map(::Seen)

    fun matches(walkers: List<TrieWalker>): Boolean =
        walkers.size == seen.size && walkers.indices.all { seen[it].matches(walkers[it]) }

    private class Seen(walker: TrieWalker) {
        private val learned = (walker as? LexiconTrie)?.let { it.nativeHandle to it.version }
        private val other = if (learned == null) WeakReference(walker) else null

        fun matches(walker: TrieWalker): Boolean =
            if (walker is LexiconTrie) learned == walker.nativeHandle to walker.version else other?.get() === walker
    }
}
