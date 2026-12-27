package com.wasimaster.wmkeyboard.core.emoji

/**
 * The catalog as the keyboard holds it: which emoji there are, their
 * categories, parents and names, packed, and the [EmojiEntry] objects made
 * only while something draws them. Their keywords are empty: words are looked
 * up in [EmojiSuggester] and [EmojiSearch], which carry them.
 *
 * A list like any other to the panel, and the same list from one opening to
 * the next, which is what its `remember` calls key on: [release] drops the
 * entries, never the list's identity. The first read after it makes them
 * again, in memory, so no reader has to wait for a file or meet an empty
 * catalog.
 *
 * As plain entries the bundled catalog was 324 KB beside the suggester and
 * 700 KB with the keywords it kept alive, held through all the typing that
 * never reads it (ART object sizes modelled on a desktop JVM, 2026-12-28).
 */
class PackedEmojiCatalog private constructor(
    private val emoji: PackedStrings,
    private val categories: List<String>,
    /** Entry `i`'s place in [categories]. */
    private val categoryOf: CharArray,
    /** Entry `i`'s parent: its place in [emoji], [NO_PARENT], or [strays] counted down from [FIRST_STRAY]. */
    private val parentOf: IntArray,
    /** Parents the catalog has no entry for. */
    private val strays: PackedStrings,
    /** Entry `i`'s name, empty for one without. */
    private val names: PackedStrings,
) : AbstractList<EmojiEntry>(), RandomAccess {

    @Volatile
    private var held: List<EmojiEntry>? = null

    override val size: Int get() = categoryOf.size

    override fun get(index: Int): EmojiEntry = hold()[index]

    // Over one set of entries, however often [release] runs meanwhile.
    override fun iterator(): Iterator<EmojiEntry> = hold().iterator()

    override fun listIterator(index: Int): ListIterator<EmojiEntry> = hold().listIterator(index)

    override fun subList(fromIndex: Int, toIndex: Int): List<EmojiEntry> = hold().subList(fromIndex, toIndex)

    /** The entries, for one pass over them: the ones held now if any are, else a set that is not kept. */
    fun decoded(): List<EmojiEntry> = held ?: decode()

    /** Every emoji in catalog order, without making the entries. */
    fun emoji(): List<String> = emoji.toList()

    /** Lets go of the entries; the next read of the list makes them again. */
    fun release() {
        held = null
    }

    /** One entry on its own, without making the others. */
    internal fun entryAt(index: Int): EmojiEntry = entry(index) { emoji[it] }

    private inline fun entry(index: Int, face: (Int) -> String): EmojiEntry {
        val parent = parentOf[index]
        return EmojiEntry(
            emoji = face(index),
            category = categories[categoryOf[index].code],
            keywords = emptyList(),
            parent = when {
                parent == NO_PARENT -> null
                parent <= FIRST_STRAY -> strays[FIRST_STRAY - parent]
                else -> face(parent)
            },
            name = names[index].ifEmpty { null },
        )
    }

    private fun hold(): List<EmojiEntry> = held ?: synchronized(this) {
        held ?: decode().also { held = it }
    }

    private fun decode(): List<EmojiEntry> {
        // A variant's parent is the base's own string, not another copy.
        val faces = emoji.toList()
        return List(size) { entry(it, faces::get) }
    }

    /** By what is packed when both are, so comparing two keyboard states never makes the entries. */
    override fun equals(other: Any?): Boolean = when {
        other === this -> true
        other is PackedEmojiCatalog ->
            categories == other.categories && categoryOf.contentEquals(other.categoryOf) &&
                parentOf.contentEquals(other.parentOf) && emoji.sameAs(other.emoji) &&
                strays.sameAs(other.strays) && names.sameAs(other.names)
        else -> super.equals(other)
    }

    override fun hashCode(): Int = super.hashCode()

    companion object {
        private const val NO_PARENT = -1
        private const val FIRST_STRAY = -2

        val EMPTY: PackedEmojiCatalog = of(emptyList())

        fun of(catalog: List<EmojiEntry>): PackedEmojiCatalog {
            val categories = StringNumbers()
            val strays = StringNumbers()
            val placeOf = HashMap<String, Int>(catalog.size * 2)
            catalog.forEachIndexed { i, entry -> placeOf.putIfAbsent(entry.emoji, i) }
            return PackedEmojiCatalog(
                emoji = PackedStrings.of(catalog.map { it.emoji }),
                categoryOf = CharArray(catalog.size) { categories.of(catalog[it].category).toChar() },
                parentOf = IntArray(catalog.size) { i ->
                    val parent = catalog[i].parent
                    if (parent == null) NO_PARENT else placeOf[parent] ?: (FIRST_STRAY - strays.of(parent))
                },
                // Named after the two arrays above, which fill these lists.
                categories = categories.list,
                strays = PackedStrings.of(strays.list),
                names = PackedStrings.of(catalog.map { it.name.orEmpty() }),
            )
        }
    }
}
