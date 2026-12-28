package com.wasimaster.wmkeyboard.core.snippets

import androidx.annotation.StringRes
import com.wasimaster.wmkeyboard.content.R
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * How a trigger's leading capital is carried into the expansion.
 *
 * Only consulted when [Snippet.propagateCase] is on and the trigger was typed
 * with its first letter capitalized. An all-caps trigger always gives an
 * all-caps expansion whatever this says, since there is nothing else it could
 * reasonably mean.
 *
 * The serial names are Espanso's `uppercase_style` values, so the two formats
 * agree without a translation table.
 */
@Serializable
enum class UppercaseStyle {
    /** "Alh" gives "Although": the first letter only. */
    @SerialName("capitalize")
    CAPITALIZE,

    /** "Alh" gives "Although Etc": every word's first letter. */
    @SerialName("capitalize_words")
    CAPITALIZE_WORDS,

    /** "Alh" gives "ALTHOUGH", the same as an all-caps trigger would. */
    @SerialName("uppercase")
    UPPERCASE,
}

/**
 * What the keyboard does when a matched snippet has more than one thing to say
 * — several expansions of its own, or snippets linked to it.
 *
 * The app-wide answer. A snippet may override it with its own [MultiExpand].
 */
@Serializable
enum class MultiExpandMode {
    /**
     * Nothing is inserted. Every expansion becomes a chip on the suggestion
     * strip and the text stays as it was typed until one is tapped.
     */
    @SerialName("chips_only")
    CHIPS_ONLY,

    /**
     * The first expansion replaces the trigger straight away, exactly as a
     * single-expansion snippet does, and the rest wait on the strip as chips
     * that swap what was just inserted.
     */
    @SerialName("insert_first")
    INSERT_FIRST,
}

/**
 * One snippet's answer to [MultiExpandMode], or [DEFAULT] to follow the app's.
 *
 * A separate enum from [MultiExpandMode] so the app-wide setting can never hold
 * "follow the app-wide setting".
 */
@Serializable
enum class MultiExpand {
    @SerialName("default")
    DEFAULT,

    @SerialName("chips_only")
    CHIPS_ONLY,

    @SerialName("insert_first")
    INSERT_FIRST;

    /** This snippet's mode, given [global] is what the app is set to. */
    fun resolve(global: MultiExpandMode): MultiExpandMode = when (this) {
        DEFAULT -> global
        CHIPS_ONLY -> MultiExpandMode.CHIPS_ONLY
        INSERT_FIRST -> MultiExpandMode.INSERT_FIRST
    }
}

/**
 * A reusable text snippet inserted from the keyboard's snippet panel.
 *
 * A snippet may also carry a trigger that expands it as the user types: either
 * [trigger], one exact word, or [triggerPattern], a regular expression over the
 * words behind the cursor. A snippet that somehow carries both keeps the word,
 * which is the more specific and the cheaper of the two.
 *
 * [confirm] turns that trigger from a rewrite into an offer: the keyboard shows
 * a chip and waits to be tapped rather than replacing what was typed.
 *
 * The optional fields are written only when they are set. Every published pack
 * is a hand-maintained file, and [SnippetFile] encodes defaults, so without that
 * a plain snippet would grow half a dozen empty keys it never uses.
 */
@Serializable
@OptIn(ExperimentalSerializationApi::class)
data class Snippet(
    val id: Long,
    val label: String,
    val text: String,
    val createdAt: Long = 0,
    /**
     * Word or phrase that, typed on its own and finished with a
     * space/punctuation/enter, auto-expands to [text].
     *
     * May carry a leading run of punctuation, as in `:shrug` or `//date`, and
     * may hold spaces, as in `gr db`. The first form is how nearly every
     * Espanso package spells its triggers; the second is how a trigger becomes
     * a phrase. Both are matched by their own path in [SnippetIndex] rather
     * than by the plain whole-word lookup, because the composing buffer only
     * ever holds the last word; see [SnippetMatcher.splitPrefix]. It must still
     * end in a word: `->` has nothing to look up.
     */
    val trigger: String? = null,
    /**
     * Extra spellings of [trigger], each matched exactly as [trigger] is.
     *
     * Espanso's `triggers:` list maps onto this: the first becomes [trigger] and
     * the rest land here.
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val aliases: List<String> = emptyList(),
    /**
     * Carry the trigger's own capitalization into the expansion.
     *
     * With this off, "OMW" and "omw" both expand to whatever [text] says. With
     * it on, "OMW" expands to an all-caps version and "Omw" to a version capitalized
     * per [uppercaseStyle]. Espanso calls this `propagate_case`, and packages
     * that expand ordinary words rather than codes lean on it heavily: without
     * it a package that fixes "a bas" to "à bas" mangles "A Bas" at the start of
     * a sentence.
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val propagateCase: Boolean = false,
    /** What a leading capital means when [propagateCase] is on. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val uppercaseStyle: UppercaseStyle = UppercaseStyle.CAPITALIZE,
    /**
     * Regular expression matched against the words behind the cursor. Capture
     * groups reach [text] as `$1` to `$9`; see [SnippetMatcher].
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val triggerPattern: String? = null,
    /**
     * How many words back the match may reach. 0 asks for
     * [SnippetMatcher.DEFAULT_WORDS].
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val triggerWords: Int = 0,
    /**
     * Ask before expanding. The trigger still matches, but instead of rewriting
     * the text the keyboard offers the expansion as a chip on the suggestion
     * strip and inserts nothing until it is tapped.
     *
     * For text somebody else wrote — a downloaded pack of replies — this is the
     * difference between a keyboard that helps and one that rewrites sentences
     * out from under the person typing them.
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val confirm: Boolean = false,
    /**
     * Expand on the keystroke that finishes the trigger, with no space,
     * punctuation or Enter after it.
     *
     * Espanso's default, and what its `word: true` turns off. A trigger that
     * expands this way is never looked up again when the word ends: if it did
     * not fire on its last letter it was escaped or taken back, and the space
     * after it must leave it alone. Inert for a pattern, which is matched over
     * whole words, and for a snippet that [asks], which has nothing to fire.
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val immediate: Boolean = false,
    /**
     * With [immediate], fire in the middle of a word as well as at its start.
     *
     * Off, a trigger that begins with a letter or a digit needs something
     * other than a letter or a digit in front of it, the same boundary every
     * other trigger needs, so `btw` leaves "subtwig" alone. On, it fires
     * wherever the text ends with it, which is what an Espanso match with no
     * `word`, `left_word` or `right_word` does.
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val insideWords: Boolean = false,
    /**
     * The [SnippetFolder] this snippet belongs to, or 0 for none.
     *
     * Folders are one level deep and a snippet is in at most one of them, so
     * this is an id rather than a list. 0 rather than null because "no folder"
     * is the overwhelmingly common case and a null would be written as an
     * explicit key by every exporter that encodes defaults.
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val folderId: Long = 0,
    /**
     * Further things this snippet may insert, beyond [text].
     *
     * [text] is always the first expansion and the default one: everything that
     * inserts a snippet without asking — a panel tap, an add-on preview, an
     * export to a format that has no word for "several" — keeps meaning exactly
     * what it meant before this list existed. Order is meaning, so moving an
     * alternate to the front is how the default changes.
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val alternates: List<String> = emptyList(),
    /**
     * Ids of snippets this one leads to, which the strip offers alongside its
     * own expansions.
     *
     * A graph and not a tree: "Tehran" belongs under "Iran", under "Capitals"
     * and under "Cities" at once, so a snippet may have any number of parents.
     * Cycles and ids of snippets that no longer exist are both tolerated when
     * the list is read — see [SnippetStore.childrenOf] — because a store shared
     * by two processes cannot promise otherwise.
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val children: List<Long> = emptyList(),
    /** Free-form labels, for finding and filtering a long list. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val tags: List<String> = emptyList(),
    /** This snippet's override of the app-wide [MultiExpandMode]. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val multiExpand: MultiExpand = MultiExpand.DEFAULT,
    /**
     * A picture this snippet inserts instead of text: a file name under
     * [SnippetStore.IMAGES_DIR], never a path, so a hand-edited or restored
     * file cannot point the keyboard anywhere else. See [SnippetStore.imageFile].
     * It may be any other kind of file, a PDF say, which goes in as an
     * attachment; its name then says so ([SnippetStore.isFileName]).
     *
     * [text] stays as the snippet's words for the picture. It is what goes in
     * when the file has gone missing, which is what a snippet exported to a
     * `.wmsnippets.json` (text only) and imported elsewhere becomes.
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val image: String? = null,
    /**
     * Offer this snippet on the strip once this many characters of one of
     * its expansions are typed, or 0 never (#1714, #1740). Works beside the
     * trigger rather than instead of it: `id` can still expand to an ID
     * number while typing its first three digits offers it too. See
     * [SnippetStarts].
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val offerFrom: Int = 0,
    /**
     * The languages (by id: `en`, `es`) this snippet's trigger works in, or
     * empty for every one (Telegram group): `be` can mean `me` in Spanish and
     * stay `be` in English. The language is the one the keyboard is on.
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val languages: List<String> = emptyList(),
) {

    /**
     * Every way this snippet may be typed: [trigger] then each of [aliases],
     * trimmed and with the empty ones dropped.
     *
     * One list rather than two call sites, so nothing that consults triggers can
     * quietly forget about aliases.
     */
    fun spellings(): List<String> {
        val first = trigger?.trim()?.takeIf { it.isNotEmpty() }
        if (aliases.isEmpty()) return listOfNotNull(first)
        val out = ArrayList<String>(aliases.size + 1)
        first?.let(out::add)
        aliases.mapNotNullTo(out) { it.trim().takeIf(String::isNotEmpty) }
        return out
    }

    /**
     * Everything this snippet may insert: [text] then each non-blank
     * [alternates] entry. Never empty, and the first is always the default.
     *
     * One list rather than two call sites, for the same reason [spellings] is
     * one: nothing that inserts a snippet can quietly forget the alternates.
     */
    fun expansions(): List<String> {
        if (alternates.isEmpty()) return listOf(text)
        val out = ArrayList<String>(alternates.size + 1)
        out.add(text)
        alternates.filterTo(out) { it.isNotBlank() }
        return out
    }

    /** True when a match of this snippet has more than one thing to offer. */
    fun hasChoices(): Boolean = alternates.isNotEmpty() || children.isNotEmpty()

    /**
     * True when a match of this snippet offers itself instead of rewriting the
     * text, given [global] is what the app is set to.
     *
     * Two reasons a snippet only offers: it was told to ask first, or it has
     * several things to say and neither it nor the app wants one of them
     * chosen for the user. The index partitions on this and the commit path
     * reads it, so the strip and the space bar always agree.
     */
    fun asks(global: MultiExpandMode): Boolean =
        confirm || (hasChoices() && multiExpand.resolve(global) == MultiExpandMode.CHIPS_ONLY)

    /**
     * This snippet with [expansions] as its expansions: the first becomes
     * [text] and the rest [alternates]. An empty list changes nothing, since a
     * snippet with nothing to insert is not a snippet.
     */
    fun withExpansions(expansions: List<String>): Snippet {
        val kept = expansions.filter { it.isNotBlank() }
        if (kept.isEmpty()) return this
        return copy(text = kept.first(), alternates = kept.drop(1))
    }
}

/**
 * One thing the keyboard may insert after a snippet matched: an expansion of
 * the snippet itself, or the default expansion of a snippet linked to it.
 *
 * [text] is already expanded — variables resolved, capture references filled
 * in, casing applied, the `{cursor}` marker stripped — so a caller inserts it
 * verbatim and puts the caret at [cursorOffset].
 */
data class SnippetCandidate(
    /** The snippet the text belongs to: the matched one, or one of its children. */
    val snippetId: Long,
    val label: String,
    val text: String,
    val cursorOffset: Int,
    /** True when this came from a linked snippet rather than the matched one. */
    val viaChild: Boolean,
    /** True when tapping into that linked snippet would show more. */
    val drillable: Boolean,
    /**
     * The picture this candidate inserts instead of [text], as a
     * [Snippet.image] file name, or null for text.
     */
    val image: String? = null,
)

/**
 * One fill-in field of a snippet: `{ask:Name}` or `{ask:Name:default}`.
 *
 * [name] is how the field is asked for and how a second `{ask:}` with the same
 * name (in any case) is known to be the same field.
 */
data class SnippetAsk(val name: String, val default: String = "")

/**
 * A named group of snippets, and the switch that arms or disarms their
 * triggers together.
 *
 * [enabled] is about *automatic* behaviour only: a snippet in a folder that is
 * switched off never expands as you type and never offers itself as a chip,
 * but it is still listed in the snippets panel and still inserts when tapped.
 * That is the whole point of the switch — a folder of work replies that must
 * not fire mid-message is still a folder you want to reach for on purpose.
 *
 * Folders are drawn in list order, which [SnippetStore.reorderFolders] rewrites.
 */
@Serializable
@OptIn(ExperimentalSerializationApi::class)
data class SnippetFolder(
    val id: Long,
    val name: String,
    /** Whether the folder's snippets may expand on their own. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val enabled: Boolean = true,
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val createdAt: Long = 0,
    /**
     * Id of the icon the folder wears, from the same catalogue a keyboard mode
     * picks from, or null for the plain folder glyph.
     *
     * The id and never the drawing, exactly as `KeyboardMode.icon` does: a file
     * written by a build whose catalogue has since changed still loads, and an
     * id this build does not know falls back to the plain folder rather than
     * failing to draw.
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val icon: String? = null,
)

/**
 * User-defined snippets with template variables, persisted as JSON in
 * app-private storage (same offline-first pattern as ClipboardStore).
 *
 * Supported variables, expanded at insertion time — see [SnippetVariable] for
 * the full list, which covers date/time parts, the clipboard, the app being
 * typed into, the current selection, and a `{cursor}` placement marker.
 *
 * Snippets may be grouped into [SnippetFolder]s, one level deep. A folder that
 * is switched off keeps its snippets out of the trigger index and nowhere else;
 * see [SnippetFolder].
 */
class SnippetStore(private val storageFile: File?) {

    @Serializable
    private data class Snapshot(
        val snippets: List<Snippet> = emptyList(),
        val folders: List<SnippetFolder> = emptyList(),
    )

    private val snippets = ArrayList<Snippet>()
    private val folders = ArrayList<SnippetFolder>()
    // Unknown keys are ignored so a file written by a newer build still loads.
    // Unknown *enum values* are coerced to the default for the same reason: a
    // single unrecognised word must not turn a whole file of snippets into
    // "this is not a snippet file".
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private var nextId = 1L
    private var nextFolderId = 1L

    /**
     * The triggers, prepared for lookup. Built on first use and thrown away by
     * every mutator, so the keyboard never pays for a scan on the typing path
     * and never has to be told the list changed.
     */
    @Volatile
    private var lookup: SnippetIndex? = null

    /**
     * What the app is set to do with a snippet that has several expansions.
     *
     * The index partitions snippets into the ones that rewrite text and the
     * ones that only offer to, so it has to know this. Set from the IME's
     * settings; until it is, the safe half of the choice applies.
     */
    private var multiExpandMode = MultiExpandMode.CHIPS_ONLY

    init {
        reload()
    }

    @Synchronized
    fun items(): List<Snippet> = snippets.toList()

    @Synchronized
    fun add(label: String, text: String, trigger: String? = null, now: Long = System.currentTimeMillis()): Snippet =
        add(Snippet(id = 0, label = label, text = text, trigger = trigger), now)

    /**
     * Adds [snippet] under a fresh id, keeping every other field it carries.
     *
     * Import and add-on installation both go through here. Rebuilding a snippet
     * out of a handful of named values instead would quietly drop whatever
     * field was added last, with no error and no repair note.
     */
    @Synchronized
    fun add(snippet: Snippet, now: Long = System.currentTimeMillis()): Snippet {
        val id = freshId(nextId, now)
        nextId = id + 1
        val added = normalize(snippet, id = id, createdAt = now)
        snippets.add(added)
        lookup = null
        return added
    }

    /**
     * [snippet] as it is stored: trimmed, capped, and with the lists it carries
     * cleaned of blanks, duplicates and links that point at itself.
     *
     * Shared by [add] and [update] so a field can never be normalised on one
     * path and stored raw on the other.
     */
    private fun normalize(snippet: Snippet, id: Long, createdAt: Long): Snippet {
        val trigger = normalizeSpelling(snippet.trigger)
        return snippet.copy(
            id = id,
            label = snippet.label.trim(),
            createdAt = createdAt,
            trigger = trigger,
            aliases = normalizeAliases(snippet.aliases, trigger),
            triggerPattern = normalizeTrigger(snippet.triggerPattern),
            triggerWords = snippet.triggerWords.coerceIn(0, SnippetMatcher.MAX_WORDS),
            folderId = knownFolder(snippet.folderId),
            alternates = normalizeAlternates(snippet.alternates, snippet.text),
            children = normalizeChildren(snippet.children, id),
            tags = normalizeTags(snippet.tags),
            languages = snippet.languages.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            image = snippet.image?.takeIf(::isStoredName),
        )
    }

    /**
     * Adds a whole file's worth of snippets, recreating the folders they came
     * in and keeping which snippet sat in which one.
     *
     * Folder ids in a file are as untrustworthy as snippet ids — two files
     * written on two phones both start at 1 — so every folder here is created
     * afresh and the snippets are re-pointed at the new ids. A snippet naming a
     * folder the file never declared, and a snippet that named none, both land
     * in [fallbackFolderId]: 0 for an ordinary import, and the pack's own folder
     * when an add-on is being installed.
     *
     * Returns the snippets as stored, in the order they were given.
     *
     * [images] are the pictures the file carried, by the [Snippet.image] name
     * each snippet already holds; see [writeImages].
     */
    @Synchronized
    fun addAll(
        snippets: List<Snippet>,
        folders: List<SnippetFolder> = emptyList(),
        fallbackFolderId: Long = 0,
        now: Long = System.currentTimeMillis(),
        images: Map<String, ByteArray> = emptyMap(),
    ): List<Snippet> {
        if (images.isNotEmpty()) writeImages(images)
        val remapped = HashMap<Long, Long>(folders.size)
        for (folder in folders) {
            remapped[folder.id] = addFolder(folder.name, folder.enabled, now).id
        }
        // Two passes, for the reason the folder ids need one: a file's snippet
        // ids are as untrustworthy as its folder ids, so every link has to be
        // re-pointed at the id this store handed out. The links go in on the
        // second pass because the first has not met the later snippets yet.
        val ids = HashMap<Long, Long>(snippets.size)
        val added = snippets.map { snippet ->
            val stored = add(
                snippet.copy(
                    folderId = remapped[snippet.folderId] ?: fallbackFolderId,
                    children = emptyList(),
                ),
                now,
            )
            // First wins: two files merged into one list may both start at id 1.
            ids.putIfAbsent(snippet.id, stored.id)
            stored
        }
        var relinked = false
        val out = added.mapIndexed { i, stored ->
            // A link to something the file never declared means nothing here:
            // that id belongs to whatever this store happened to store under it.
            val links = snippets[i].children.mapNotNull { ids[it] }
            if (links.isEmpty()) return@mapIndexed stored
            relinked = true
            val linked = stored.copy(children = normalizeChildren(links, stored.id))
            this.snippets[this.snippets.indexOfFirst { it.id == stored.id }] = linked
            linked
        }
        if (relinked) lookup = null
        return out
    }

    /**
     * Rewrites the stored snippet whose id [snippet] carries, from every field
     * [snippet] carries.
     *
     * A whole snippet rather than a list of named values: a snippet has grown
     * fields four times now, and each time the editor's save path silently
     * dropped whichever one the signature had not caught up with. The stored id
     * and creation time win, so an editor need not carry them faithfully.
     */
    @Synchronized
    fun update(snippet: Snippet) {
        val index = snippets.indexOfFirst { it.id == snippet.id }
        if (index < 0) return
        snippets[index] = normalize(snippet, id = snippet.id, createdAt = snippets[index].createdAt)
        lookup = null
    }

    /**
     * Writes [edit] into every snippet of folder [folderId] (#1122) and says how
     * many changed. Ids, order and links stay as they are, so the list before
     * the call is the undo ([replaceAll]).
     */
    @Synchronized
    fun editFolder(folderId: Long, edit: SnippetBulkEdit): Int {
        if (edit.isEmpty) return 0
        var changed = 0
        for (i in snippets.indices) {
            val snippet = snippets[i]
            if (snippet.folderId != folderId) continue
            val next = edit.applyTo(snippet)
            if (next == snippet) continue
            snippets[i] = normalize(next, id = snippet.id, createdAt = snippet.createdAt)
            changed++
        }
        if (changed > 0) lookup = null
        return changed
    }

    /**
     * Replaces the whole list with [items], exactly as given.
     *
     * The undo behind a delete. Putting one snippet back is not enough on its
     * own: [remove] also strips the removed id out of every other snippet's
     * [Snippet.children], and [add] would hand the snippet a fresh id that
     * those links would not point at anyway. Restoring the list the delete was
     * made against puts the ids, the order and the links back together.
     *
     * `nextId` is deliberately left where it is. Winding it back would hand the
     * next new snippet an id a restored one already has.
     */
    @Synchronized
    fun replaceAll(items: List<Snippet>) {
        snippets.clear()
        snippets.addAll(items)
        lookup = null
    }

    /**
     * Stores the whole list a [SnippetText.Plan] worked out, in its order:
     * the folders it names that do not exist yet are made, new snippets get
     * fresh ids and the links to them follow, and everything is normalised as
     * [update] would. Returns the folders made, so an undo can take them away.
     */
    @Synchronized
    fun replaceFromText(plan: SnippetText.Plan, now: Long = System.currentTimeMillis()): List<SnippetFolder> {
        val made = plan.newFolders.map { addFolder(it, now = now) }
        val ids = HashMap<Long, Long>()
        for (snippet in plan.snippets) {
            if (snippet.id > 0) continue
            val id = freshId(nextId, now)
            nextId = id + 1
            ids[snippet.id] = id
        }
        val out = plan.snippets.map { snippet ->
            val id = ids[snippet.id] ?: snippet.id
            val folderId = if (snippet.folderId < 0) made.getOrNull((-snippet.folderId - 1).toInt())?.id ?: 0L else snippet.folderId
            normalize(
                snippet.copy(folderId = folderId, children = snippet.children.map { ids[it] ?: it }),
                id = id,
                createdAt = if (snippet.id > 0) snippet.createdAt else now,
            )
        }
        snippets.clear()
        snippets.addAll(out)
        lookup = null
        return made
    }

    @Synchronized
    fun remove(id: Long) {
        if (!snippets.removeAll { it.id == id }) return
        unlink(setOf(id))
        lookup = null
    }

    /** Drops [ids] from every surviving snippet's [Snippet.children]. */
    private fun unlink(ids: Set<Long>) {
        if (ids.isEmpty()) return
        for (i in snippets.indices) {
            val children = snippets[i].children
            if (children.none { it in ids }) continue
            snippets[i] = snippets[i].copy(children = children.filterNot { it in ids })
        }
    }

    /**
     * Rewrites the stored order to [ids], which is also the order the snippets
     * panel draws in.
     *
     * The list was creation order everywhere, and the panel has no search, so a
     * snippet used every day sank under a year of one-off ones with no way to
     * lift it back. New snippets still append; this is the only thing that
     * moves an existing one.
     *
     * Ids the store does not know are dropped and ids missing from [ids] keep
     * their relative order at the end, so a reorder raced against a delete or
     * an import can neither lose a snippet nor resurrect one.
     */
    @Synchronized
    fun reorder(ids: List<Long>) {
        val byId = snippets.associateBy { it.id }
        val moved = ids.mapNotNull(byId::get)
        val movedIds = moved.mapTo(HashSet()) { it.id }
        val rest = snippets.filter { it.id !in movedIds }
        snippets.clear()
        snippets.addAll(moved)
        snippets.addAll(rest)
        lookup = null
    }

    // ---- folders ---------------------------------------------------------

    @Synchronized
    fun folders(): List<SnippetFolder> = folders.toList()

    @Synchronized
    fun folder(id: Long): SnippetFolder? = folders.firstOrNull { it.id == id }

    /**
     * Adds a folder under a fresh id and returns it.
     *
     * The name is taken as given beyond a trim; an empty one is the caller's
     * problem, since only a screen knows what to call an unnamed folder.
     */
    @Synchronized
    fun addFolder(
        name: String,
        enabled: Boolean = true,
        now: Long = System.currentTimeMillis(),
    ): SnippetFolder {
        val added = SnippetFolder(
            id = freshId(nextFolderId, now).also { nextFolderId = it + 1 },
            name = name.trim(),
            enabled = enabled,
            createdAt = now,
        )
        folders.add(added)
        // A folder arrives switched off often enough — an installed pack that
        // must not fire yet — that the index cannot be assumed still good.
        lookup = null
        return added
    }

    @Synchronized
    fun renameFolder(id: Long, name: String) {
        val index = folders.indexOfFirst { it.id == id }
        if (index >= 0) folders[index] = folders[index].copy(name = name.trim())
    }

    /**
     * Sets the folder's icon, or clears it with null. Appearance only — the
     * index never reads it, so the lookup stays good.
     */
    @Synchronized
    fun setFolderIcon(id: Long, icon: String?) {
        val index = folders.indexOfFirst { it.id == id }
        if (index >= 0) folders[index] = folders[index].copy(icon = icon?.takeIf { it.isNotBlank() })
    }

    /** Arms or disarms every trigger in the folder. See [SnippetFolder]. */
    @Synchronized
    fun setFolderEnabled(id: Long, enabled: Boolean) {
        val index = folders.indexOfFirst { it.id == id }
        if (index >= 0 && folders[index].enabled != enabled) {
            folders[index] = folders[index].copy(enabled = enabled)
            lookup = null
        }
    }

    /**
     * Deletes a folder. Its snippets survive it and become ungrouped unless
     * [withSnippets], which is the "delete the pack and everything in it" case.
     *
     * Losing a folder must never quietly lose the text inside it, so the
     * surviving-snippets path is the default and the destructive one has to be
     * asked for by name.
     */
    @Synchronized
    fun removeFolder(id: Long, withSnippets: Boolean = false) {
        if (!folders.removeAll { it.id == id }) return
        if (withSnippets) {
            val gone = snippets.mapNotNullTo(HashSet()) { if (it.folderId == id) it.id else null }
            snippets.removeAll { it.folderId == id }
            unlink(gone)
        } else {
            for (i in snippets.indices) {
                if (snippets[i].folderId == id) snippets[i] = snippets[i].copy(folderId = 0)
            }
        }
        lookup = null
    }

    /**
     * Deletes [id] if nothing is left in it.
     *
     * What uninstalling a pack does after removing the pack's own snippets: the
     * folder goes too, unless the user has moved something else into it, in
     * which case it is now theirs.
     */
    @Synchronized
    fun removeFolderIfEmpty(id: Long) {
        if (snippets.none { it.folderId == id }) removeFolder(id)
    }

    /** Rewrites folder order, the order every list of folders draws in. */
    @Synchronized
    fun reorderFolders(ids: List<Long>) {
        val byId = folders.associateBy { it.id }
        val moved = ids.mapNotNull(byId::get)
        val movedIds = moved.mapTo(HashSet()) { it.id }
        val rest = folders.filter { it.id !in movedIds }
        folders.clear()
        folders.addAll(moved)
        folders.addAll(rest)
    }

    /** Moves one snippet into [folderId], or out of every folder when it is 0. */
    @Synchronized
    fun moveToFolder(snippetId: Long, folderId: Long) {
        val index = snippets.indexOfFirst { it.id == snippetId }
        if (index >= 0) {
            snippets[index] = snippets[index].copy(folderId = knownFolder(folderId))
            lookup = null
        }
    }

    /** [id] itself when a folder has it, else 0 — no snippet points at nothing. */
    private fun knownFolder(id: Long): Long =
        if (id != 0L && folders.any { it.id == id }) id else 0L

    /** The stored snippet with this id, or null. */
    @Synchronized
    fun item(id: Long): Snippet? = snippets.firstOrNull { it.id == id }

    /**
     * The snippets [snippet] links to, in the order it lists them.
     *
     * Ids that name nothing, and one that names [snippet] itself, are skipped
     * rather than treated as an error: the store is shared by two processes and
     * a link can outlive what it pointed at.
     *
     * Resolved against every snippet, not only the armed ones. Switching a
     * folder off disarms its *triggers*; a snippet in it that some other
     * snippet points at is still that snippet's content.
     */
    @Synchronized
    fun childrenOf(snippet: Snippet): List<Snippet> {
        if (snippet.children.isEmpty()) return emptyList()
        val seen = HashSet<Long>()
        return snippet.children.mapNotNull { id ->
            if (id == snippet.id || !seen.add(id)) null else snippets.firstOrNull { it.id == id }
        }
    }

    /** Every tag in the store, each once, sorted for a stable filter row. */
    @Synchronized
    fun tags(): List<String> {
        val seen = HashMap<String, String>()
        for (snippet in snippets) {
            for (tag in snippet.tags) seen.putIfAbsent(tag.lowercase(Locale.ROOT), tag)
        }
        return seen.values.sortedBy { it.lowercase(Locale.ROOT) }
    }

    /**
     * How many things a match of [snippet] has to offer: its own expansions
     * plus one for each snippet it links to. 1 for an ordinary snippet.
     *
     * Counted rather than expanded, so a list of tiles can ask it about every
     * snippet it draws.
     */
    @Synchronized
    fun candidateCount(snippet: Snippet): Int =
        snippet.expansions().size + childrenOf(snippet).size

    /**
     * While true no trigger matches, of any kind, since every route asks [index]:
     * a keyboard mode that wants them off. The snippets themselves are untouched.
     */
    @Volatile
    var triggersPaused: Boolean = false

    private val noTriggers by lazy { SnippetIndex.of(emptyList(), MultiExpandMode.CHIPS_ONLY) }

    /**
     * Tells the store what the app is set to do with a snippet that has several
     * expansions. Throws the index away, since it partitions on the answer.
     */
    @Synchronized
    fun setMultiExpandMode(mode: MultiExpandMode) {
        if (multiExpandMode == mode) return
        multiExpandMode = mode
        lookup = null
    }

    /** What the app is currently set to. See [setMultiExpandMode]. */
    @Synchronized
    fun multiExpandMode(): MultiExpandMode = multiExpandMode

    /**
     * True when a match of [snippet] must offer itself rather than rewrite the
     * text: it was told to ask first, or it has more than one thing to say and
     * the resolved mode is [MultiExpandMode.CHIPS_ONLY].
     *
     * The commit path asks this instead of reading [Snippet.confirm] directly,
     * and the index partitions on the same answer, so the two can never
     * disagree about which snippets fire on the space bar.
     */
    @Synchronized
    fun offers(snippet: Snippet): Boolean = snippet.asks(multiExpandMode)

    /**
     * What a match of [snippet] may insert, in the order the strip offers it:
     * this snippet's own expansions, then the default expansion of each snippet
     * it links to.
     *
     * [typed] is the trigger as it was actually typed, which is what decides
     * whether the whole set is re-cased; it applies to the linked snippets too,
     * since the user shouted the word that reached them. [groups] are a pattern
     * match's captures, group 0 first: when they are given, every expansion is
     * templated with the same ones, so `$1` means the same thing in the second
     * expansion as in the first. [blank] is the panel's version, where a
     * capture reference becomes a blank for the user to type into.
     *
     * One level deep, and a snippet is never its own child, so a cycle costs
     * nothing and cannot recurse. Two expansions that come out the same after
     * expansion are offered once.
     */
    @Synchronized
    @Suppress("LongParameterList")
    fun candidates(
        snippet: Snippet,
        typed: String? = null,
        now: Long = System.currentTimeMillis(),
        context: Companion.Context = Companion.Context(),
        groups: List<String?> = emptyList(),
        blank: Boolean = false,
    ): List<SnippetCandidate> {
        val casing = typed?.let { casingFor(snippet, it) } ?: TriggerCasing.NONE
        val out = ArrayList<SnippetCandidate>()
        val seen = HashSet<String>()
        fun emit(source: Snippet, raw: String, viaChild: Boolean) {
            val expanded = expandCandidate(raw, now, context, casing, groups, blank)
            // A picture is told apart by its file, not by its words, which
            // may well be empty for every picture a snippet links to.
            if (!seen.add(source.image?.let { "\u0000$it" } ?: expanded.text)) return
            out += SnippetCandidate(
                snippetId = source.id,
                label = source.label,
                text = expanded.text,
                cursorOffset = expanded.cursorOffset,
                viaChild = viaChild,
                drillable = viaChild && source.hasChoices(),
                image = source.image,
            )
        }
        // A picture snippet has one thing to insert, the picture: its
        // alternates are words, and a chip offering words in place of the
        // picture the trigger asked for would be a different snippet.
        if (snippet.image != null) {
            emit(snippet, snippet.text, viaChild = false)
        } else {
            for (raw in snippet.expansions()) emit(snippet, raw, viaChild = false)
        }
        for (child in childrenOf(snippet)) emit(child, child.expansions().first(), viaChild = true)
        return out
    }

    /**
     * [candidates] for a pattern hit.
     *
     * The first candidate is [match]'s own text rather than the same template
     * expanded a second time: `{random}` and `{uuid}` answer differently every
     * time they are asked, and a chip that claims to have replaced what was
     * inserted has to be talking about the same string.
     */
    @Synchronized
    fun candidates(
        match: SnippetMatch,
        now: Long = System.currentTimeMillis(),
        context: Companion.Context = Companion.Context(),
        blank: Boolean = false,
    ): List<SnippetCandidate> {
        val all = candidates(
            match.snippet,
            now = now,
            context = context,
            groups = match.groups,
            blank = blank,
        )
        if (all.isEmpty()) return all
        val first = all.first().copy(text = match.text, cursorOffset = match.cursorOffset)
        return listOf(first) + all.drop(1).filter { it.text != first.text }
    }

    /**
     * What tapping into a linked snippet shows: that snippet's own expansions
     * and, one level further, the snippets it links to.
     *
     * The trigger's casing is not carried down. A drill is a choice the user
     * made after the word was typed, not part of expanding it.
     */
    @Synchronized
    fun drillIn(
        childId: Long,
        now: Long = System.currentTimeMillis(),
        context: Companion.Context = Companion.Context(),
        blank: Boolean = false,
    ): List<SnippetCandidate> =
        item(childId)?.let { candidates(it, now = now, context = context, blank = blank) }.orEmpty()

    /** One expansion, by whichever of the two paths the caller is on. */
    private fun expandCandidate(
        raw: String,
        now: Long,
        context: Companion.Context,
        casing: TriggerCasing,
        groups: List<String?>,
        blank: Boolean,
    ): Companion.Expanded {
        if (groups.isEmpty() && !blank) {
            return expandWithCursor(raw, now, context, casing)
        }
        // The template path resolves capture references and template variables
        // in one scan, and must not be handed text that has already been
        // through [expand] — see [SnippetMatcher.expandTemplate].
        val expansion = SnippetMatcher.expandTemplate(raw, now, context) { index ->
            if (blank) null else groups.getOrNull(index)
        }
        return Companion.Expanded(
            text = expansion.text,
            cursorOffset = if (blank) expansion.blankCaret else expansion.caret,
        )
    }

    /** The snippet whose trigger matches [word] exactly (case-insensitive), if any. */
    fun matchTrigger(word: String): Snippet? = index().matchTrigger(word)

    /** [startOfferSnippets]'s last answer, and the index it was read beside. */
    private var startOffering: Pair<SnippetIndex, List<Snippet>>? = null

    /**
     * The snippets that may fire which offer themselves by the start of an
     * expansion ([Snippet.offerFrom]). Read again only when the index is, so
     * asking on every keystroke costs an identity check.
     */
    @Synchronized
    fun startOfferSnippets(): List<Snippet> {
        val now = index()
        startOffering?.let { (from, list) -> if (from === now) return list }
        val list = if (triggersPaused) emptyList() else armed().filter { it.offerFrom > 0 && it.image == null }
        startOffering = now to list
        return list
    }

    /** True when some snippet offers itself by its start, the strip's gate for reading the field. */
    fun hasStartOffers(): Boolean = startOfferSnippets().isNotEmpty()

    /** The expansions [typed] is the start of. See [SnippetStarts.find]. */
    fun matchStarts(typed: String): List<SnippetStarts.Hit> = SnippetStarts.find(startOfferSnippets(), typed)

    /** Plain triggers that expand without asking. See [SnippetIndex.expandingTriggers]. */
    fun expandingTriggers(): Set<String> = index().expandingTriggers

    /** True when an expanding trigger opens with a digit. See [SnippetIndex.hasDigitLedTriggers]. */
    fun hasDigitLedTriggers(): Boolean = index().hasDigitLedTriggers

    /** True when any trigger reaches back past its last word, the prefix path's gate. */
    fun hasPrefixTriggers(): Boolean = index().hasPrefixTriggers

    /** True when some prefix trigger offers itself instead of expanding. */
    fun hasConfirmPrefixTriggers(): Boolean = index().hasConfirmPrefixTriggers

    /** True when some trigger expands on its own last keystroke. */
    fun hasImmediateTriggers(): Boolean = index().hasImmediateTriggers

    /** Longest immediate trigger, in characters. See [SnippetIndex.immediateReach]. */
    fun immediateReach(): Int = index().immediateReach

    /**
     * True when typing [last] could finish an immediate trigger, given [buffer]
     * is the composing word, asked without reading the field.
     */
    fun couldFinishImmediate(last: Char, buffer: CharSequence): Boolean =
        index().couldFinishImmediate(last, buffer)

    /** The immediate trigger [before] ends with, or null. See [SnippetIndex.matchImmediate]. */
    fun matchImmediate(before: CharSequence): ImmediateTrigger? = index().matchImmediate(before)

    /** The snippet whose one-word immediate trigger is [word], for a glide. */
    fun matchImmediateWord(word: String): Snippet? = index().matchImmediateWord(word)

    /** True when some trigger ends in a symbol (#471), the suffix path's gate. */
    fun hasSuffixTriggers(): Boolean = index().hasSuffixTriggers

    /** True when a trigger ends in [symbol], asked without reading the field. */
    fun couldEndWith(symbol: Char): Boolean = index().couldEndWith(symbol)

    /** The symbol-ending trigger [before] ends with, or null. See [SnippetIndex.matchSuffix]. */
    fun matchSuffix(before: CharSequence): SuffixTrigger? = index().matchSuffix(before)

    /** True when [word] could finish a prefix trigger, asked without reading the field. */
    fun couldFinishPrefix(word: String): Boolean = index().prefixCandidates(word).isNotEmpty()

    /**
     * The prefix trigger [word] completes, given [before] is the text in front
     * of it. See [SnippetIndex.matchPrefix].
     */
    fun matchPrefix(word: String, before: CharSequence, confirm: Boolean = false): PrefixTrigger? =
        index().matchPrefix(word, before, confirm)

    /**
     * The pattern snippet that fits the end of [window], or null.
     *
     * See [SnippetIndex.matchPattern] for what the window has to be and what
     * [atFieldStart] promises.
     */
    fun matchPattern(
        window: CharSequence,
        atFieldStart: Boolean = false,
        now: Long = System.currentTimeMillis(),
        context: Companion.Context = Companion.Context(),
        confirm: Boolean = false,
        isName: ((String) -> Boolean)? = null,
    ): SnippetMatch? = index().matchPattern(window, atFieldStart, now, context, confirm, isName)

    /** A dictated phrase against the patterns, whole (#1550). See [SnippetIndex.matchUtterance]. */
    fun matchUtterance(
        phrase: String,
        now: Long = System.currentTimeMillis(),
        context: Companion.Context = Companion.Context(),
        isName: ((String) -> Boolean)? = null,
    ): SnippetMatch? = index().matchUtterance(phrase, now, context, isName)

    /** True when any snippet carries a pattern, so the keyboard need not look. */
    fun hasPatterns(): Boolean = index().hasPatterns

    /** True when some pattern expands on its own, the commit path's question. */
    fun hasAutoPatterns(): Boolean = index().hasAutoPatterns

    /** True when some pattern offers itself instead, the strip's question. */
    fun hasConfirmPatterns(): Boolean = index().hasConfirmPatterns

    /** True when some plain trigger offers itself instead of expanding. */
    fun hasConfirmTriggers(): Boolean = index().hasConfirmTriggers

    /** True when a word starting with [first] could begin a gated pattern. */
    fun couldStartPattern(first: Char): Boolean = index().let { it.hasUngated || it.couldStartAt(first) }

    /** Ids of the patterns the app stopped for taking too long. */
    fun stoppedPatterns(): Set<Long> = index().stopped()

    private fun index(): SnippetIndex = if (triggersPaused) noTriggers else lookup ?: build()

    @Synchronized
    private fun build(): SnippetIndex =
        lookup ?: SnippetIndex.of(armed(), multiExpandMode).also { lookup = it }

    /** The language the keyboard is on, or null where there is none to ask about: the settings app. */
    private var language: String? = null

    /**
     * Says which language the keyboard is on, for the snippets kept to some
     * languages ([Snippet.languages]). The index is thrown away only when one
     * of them has something to do with the change.
     */
    @Synchronized
    fun setLanguage(id: String?) {
        if (language == id) return
        val before = language
        language = id
        val turns = snippets.any { it.languages.isNotEmpty() && worksIn(it, before) != worksIn(it, id) }
        if (turns) lookup = null
    }

    private fun worksIn(snippet: Snippet, id: String?): Boolean =
        id == null || snippet.languages.isEmpty() || id in snippet.languages

    /**
     * The snippets whose triggers may fire: everything outside a folder that is
     * switched off, and not kept to other languages ([setLanguage]).
     *
     * Filtering here rather than inside [SnippetIndex] keeps the matcher's one
     * job — decide what the text behind the cursor matches — free of a second
     * notion of whether a snippet counts. A disarmed snippet is simply not in
     * the index, so every one of the index's questions (`hasPatterns`,
     * `couldStartPattern`, the confirm-chip gates) answers correctly without
     * being told about folders at all.
     */
    private fun armed(): List<Snippet> {
        val off = folders.mapNotNullTo(HashSet()) { if (it.enabled) null else it.id }
        return snippets.filter { it.folderId !in off && worksIn(it, language) }
    }

    private fun normalizeTrigger(trigger: String?): String? =
        trigger?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * A trigger or alias as the index will hold it: trimmed, with every run of
     * whitespace inside it collapsed to one space.
     *
     * A trigger is matched literally against text in a field, so two spaces in
     * the saved spelling would be two spaces the user has to type — and a
     * double space is the one thing a phone keyboard turns into something else.
     * A tab or a newline in an imported trigger is unreachable for the same
     * reason. Not applied to [Snippet.triggerPattern]: there whitespace is
     * regular-expression source, and collapsing it would change what it means.
     */
    private fun normalizeSpelling(trigger: String?): String? =
        trigger?.trim()?.replace(WHITESPACE_RUN, " ")?.takeIf { it.isNotEmpty() }

    /**
     * Trims the aliases, drops the empty ones, and drops any that repeats
     * [trigger] or an earlier alias.
     *
     * A duplicate is dropped rather than rejected: an Espanso `triggers:` list
     * with the same spelling twice is a typo in somebody else's file, not a
     * reason to refuse the whole snippet. [MAX_ALIASES] bounds what one imported
     * match can add to the trigger index.
     */
    private fun normalizeAliases(aliases: List<String>, trigger: String?): List<String> {
        if (aliases.isEmpty()) return emptyList()
        val seen = HashSet<String>()
        trigger?.let { seen.add(it.lowercase(Locale.ROOT)) }
        val out = ArrayList<String>(aliases.size)
        for (alias in aliases) {
            val clean = normalizeSpelling(alias) ?: continue
            if (!seen.add(clean.lowercase(Locale.ROOT))) continue
            out.add(clean)
            if (out.size >= MAX_ALIASES) break
        }
        return out
    }

    /**
     * Drops the blank alternates, and any that repeats [text] or an earlier
     * one. [MAX_ALTERNATES] bounds what one imported match can put on the strip.
     */
    private fun normalizeAlternates(alternates: List<String>, text: String): List<String> {
        if (alternates.isEmpty()) return emptyList()
        val seen = HashSet<String>()
        seen.add(text)
        val out = ArrayList<String>(alternates.size)
        for (alternate in alternates) {
            if (alternate.isBlank()) continue
            if (!seen.add(alternate)) continue
            out.add(alternate)
            if (out.size >= MAX_ALTERNATES) break
        }
        return out
    }

    /**
     * Drops the placeholder id, [self], and repeats.
     *
     * An id no snippet currently has is *kept*: an import adds its snippets one
     * at a time, and a link forward would be lost if it had to name something
     * that already existed. [childrenOf] skips it for as long as it names
     * nothing.
     */
    private fun normalizeChildren(children: List<Long>, self: Long): List<Long> {
        if (children.isEmpty()) return emptyList()
        val seen = HashSet<Long>()
        val out = ArrayList<Long>(children.size)
        for (id in children) {
            if (id == 0L || id == self) continue
            if (!seen.add(id)) continue
            out.add(id)
            if (out.size >= MAX_CHILDREN) break
        }
        return out
    }

    /** Trims the tags, shortens the long ones, and drops repeats ignoring case. */
    private fun normalizeTags(tags: List<String>): List<String> {
        if (tags.isEmpty()) return emptyList()
        val seen = HashSet<String>()
        val out = ArrayList<String>(tags.size)
        for (tag in tags) {
            val clean = tag.trim().take(MAX_TAG_LENGTH)
            if (clean.isEmpty()) continue
            if (!seen.add(clean.lowercase(Locale.ROOT))) continue
            out.add(clean)
            if (out.size >= MAX_TAGS) break
        }
        return out
    }

    @Synchronized
    fun save() {
        val file = storageFile ?: return
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(json.encodeToString(Snapshot(snippets.toList(), folders.toList())))
        }
        pruneImages()
    }

    /** Where this store's pictures live: beside its file. Null for a store with no file. */
    fun imagesDir(): File? = storageFile?.parentFile?.let { File(it, IMAGES_DIR_NAME) }

    /**
     * Writes pictures an import brought with it, under the names its snippets
     * already carry ([Snippet.image]). Called before [addAll], so the snippets
     * never point at a file that is not there yet. A name that is not one this
     * store could have made is skipped, and so is anything over [MAX_IMAGE_BYTES].
     */
    @Synchronized
    fun writeImages(images: Map<String, ByteArray>) {
        val dir = imagesDir() ?: return
        for ((name, bytes) in images) {
            if (!isStoredName(name) || bytes.isEmpty() || bytes.size > MAX_IMAGE_BYTES) continue
            runCatching {
                dir.mkdirs()
                File(dir, name).writeBytes(bytes)
            }
        }
    }

    /**
     * Deletes pictures no snippet points at any more.
     *
     * Only ones older than [IMAGE_GRACE_MS]: a delete in settings is undone by
     * putting the old list back ([replaceAll]), and the picture has to still be
     * there when it is. A day is long past any undo, and a picture picked in
     * the editor and then abandoned is gone by the next save after it.
     */
    @Synchronized
    fun pruneImages(now: Long = System.currentTimeMillis()) {
        val dir = imagesDir() ?: return
        val files = dir.listFiles() ?: return
        val used = snippets.mapNotNullTo(HashSet()) { it.image }
        for (file in files) {
            if (file.name in used) continue
            if (now - file.lastModified() < IMAGE_GRACE_MS) continue
            runCatching { file.delete() }
        }
    }

    /** Re-reads the backing file (settings app and IME share the store). */
    @Synchronized
    fun reload() {
        snippets.clear()
        folders.clear()
        lookup = null
        val file = storageFile ?: return
        if (!file.exists()) return
        runCatching {
            val snapshot = json.decodeFromString<Snapshot>(file.readText())
            folders.addAll(snapshot.folders)
            // Read after the folders, so a file hand-edited to point a snippet
            // at a folder it never declared lands ungrouped rather than at an
            // id a later addFolder would hand out to something else.
            snippets.addAll(snapshot.snippets.map { it.copy(folderId = knownFolder(it.folderId)) })
        }
        nextId = (snippets.maxOfOrNull { it.id } ?: 0) + 1
        nextFolderId = (folders.maxOfOrNull { it.id } ?: 0) + 1
    }

    companion object {

        /** Where the snippets live, under the app's files directory. */
        const val FILE_PATH = "snippets/snippets.json"

        /**
         * An id for something new, and one that another device is very
         * unlikely to hand out too: the time in milliseconds times a thousand,
         * plus a random part, and never below the running counter.
         *
         * Plain counting gave every phone the same ids, which was harmless
         * while a store lived on one phone. Sync merges two phones' snippets
         * by id, and two different snippets both numbered 6 would be one of
         * them lost. Still below 2^53, so a JSON reader that goes through a
         * double keeps it exact.
         */
        internal fun freshId(counter: Long, now: Long): Long =
            maxOf(counter, now * ID_SPREAD + kotlin.random.Random.nextLong(ID_SPREAD))

        private const val ID_SPREAD = 1000L

        // Built on first use: each compiled Regex holds native ICU sets for the
        // life of the process, about 36 KB across this file's patterns.
        /** Any run of whitespace, which a saved trigger spelling holds as one space. */
        private val WHITESPACE_RUN by lazy { Regex("\\s+") }

        /**
         * Marker for where the cursor should land after insertion. [expand]
         * leaves it in place; [expandWithCursor] strips it and reports the
         * offset. Chosen from a private-use code point so it can never collide
         * with snippet text.
         */
        const val CURSOR_MARKER = "\uE000"

        /** Expansion inputs the IME knows and the settings preview doesn't. */
        data class Context(
            /** Most recent clipboard entry. */
            val clipboard: String? = null,
            /** Label of the app being typed into, e.g. "Messages". */
            val appName: String? = null,
            /** Package name of the app being typed into. */
            val packageName: String? = null,
            /** Text currently selected in the field. */
            val selection: String? = null,
            /**
             * `{location}` and `{location:format}` (#350): where the phone is,
             * in a Location tool format (`link`, `address`, `plus_code`…), or
             * null when there is no reading.
             */
            val location: ((format: String?) -> String?)? = null,
            /** `{place:Home}` and `{place:Home:format}`: a saved place, by name. */
            val place: ((name: String, format: String?) -> String?)? = null,
            /**
             * `{ha:sensor.outside}` and `{ha:sensor.outside:unit_of_measurement}`:
             * a Home Assistant entity's state, or one of its attributes, as last
             * seen; null when the tool is off or knows nothing about the entity.
             */
            val homeAssistant: ((entityId: String, attribute: String?) -> String?)? = null,
            /**
             * What the user typed for each `{ask:Name}` field, by name. Null
             * leaves every field in the text as it is, which is what the
             * keyboard wants: it asks only once it knows what is being
             * inserted, then fills them with [fillAsks].
             */
            val answers: Map<String, String>? = null,
            /** `{battery}`: the charge in percent, read only when a snippet asks. */
            val battery: (() -> Int?)? = null,
            /** `{language}`: the keyboard language's name, as the language picker shows it. */
            val language: String? = null,
            /**
             * The keyboard language's BCP 47 tag (`bn-BD`, `hi-Latn`), which
             * picks the words `{greeting}` uses. Null means English.
             */
            val languageTag: String? = null,
            /**
             * The values `{get:name}` reads and `{set:name=value}` writes
             * (#1913); null reads none and keeps nothing. See [SnippetValues].
             */
            val values: SnippetValueAccess? = null,
        )

        /** Expanded text plus where the cursor should end up inside it. */
        data class Expanded(val text: String, val cursorOffset: Int)

        /**
         * `{date}`, `{date:pattern}`, `{date+3600}` and `{date-86400:pattern}`,
         * and `{date@islamic:d MMMM y}` in another calendar.
         *
         * The offset sits before the colon so it can never be mistaken for part
         * of a `SimpleDateFormat` pattern, which may contain almost anything.
         * It is in seconds, which is the unit Espanso's `date` extension uses.
         * The calendar goes there too, after the offset: one of ICU's calendar
         * types, or an alias from [CALENDAR_ALIASES].
         */
        private val CUSTOM_DATE by lazy {
            Regex("""\{date(?:([+-]\d{1,9})([smhdwMy])?)?(?:@([A-Za-z][A-Za-z-]{1,23}))?(?::([^}\n]{1,40}))?\}""")
        }

        /**
         * Names people use for a calendar that ICU calls something else. The
         * Hijri date as Saudi Arabia's Umm al-Qura tables give it, which is
         * the one most phones and sites show (Telegram 12043).
         */
        private val CALENDAR_ALIASES = mapOf("hijri" to "islamic-umalqura", "jalali" to "persian")

        /** `{location}` or `{location:link}`. */
        private val LOCATION by lazy { Regex("""\{location(?::([a-z_]{1,20}))?\}""") }

        /** `{place:Home}` or `{place:Home:address}`. */
        private val PLACE by lazy { Regex("""\{place:([^}:\n]{1,60})(?::([a-z_]{1,20}))?\}""") }

        /** `{ha:light.kitchen}` or `{ha:sensor.outside:unit_of_measurement}`. */
        private val HOME_ASSISTANT by lazy { Regex("""\{ha:([a-z0-9_]{1,40}\.[a-z0-9_]{1,80})(?::([a-z0-9_]{1,40}))?\}""") }

        /**
         * `{bullets:3}` and `{list:3}`: that many bulleted or numbered lines.
         * A keyword of their own, so they never meet the `{clip:…}` and
         * `{selection:…}` modifiers or an `{ask:…}` field.
         */
        private val LIST by lazy { Regex("""\{(bullets|list)(?::(\d{1,3}))?\}""") }

        /** Most lines one `{bullets:N}` or `{list:N}` writes. */
        const val MAX_LIST_LINES = 50

        /** Lines a bare `{bullets}` or `{list}` writes. */
        private const val DEFAULT_LIST_LINES = 3

        /** `{random:one|two|three}`, one alternative picked per insertion. */
        private val RANDOM by lazy { Regex("""\{random:([^}\n]{1,400})\}""") }

        /** Default pattern for a bare `{date}` or `{date+n}`. */
        private const val DEFAULT_DATE = "d MMM yyyy"

        /**
         * Most aliases one snippet may carry.
         *
         * Generous rather than tight: a snippet is meant to gather every way a
         * person spells a thing, so the cap is here to bound what one hostile
         * imported pack can put in the trigger index, not to ration what
         * somebody types.
         */
        const val MAX_ALIASES = 256

        /** Most alternates one snippet may carry, beyond its default. */
        const val MAX_ALTERNATES = 64

        /** Most snippets one snippet may link to. */
        const val MAX_CHILDREN = 64

        /** Most tags one snippet may carry. */
        const val MAX_TAGS = 32

        /** Longest tag, in characters. */
        const val MAX_TAG_LENGTH = 40

        /**
         * Whether a `{date:…}` pattern in [text] has a capital `Y` or `D`
         * outside quotes (#1916). Both are real pattern letters, the week's
         * year and the day of the year, and both are nearly always meant as
         * the `yyyy` and `dd` of "YYYY-MM-DD": the date comes out right for
         * most of the year and wrong at New Year, so the editor says so.
         */
        fun hasDateLetterSlip(text: String): Boolean {
            if (!text.contains("{date")) return false
            return CUSTOM_DATE.findAll(text).any { match ->
                var quoted = false
                match.groupValues[4].any { c ->
                    if (c == '\'') quoted = !quoted
                    !quoted && (c == 'Y' || c == 'D')
                }
            }
        }

        /** Expands template variables, leaving [CURSOR_MARKER] in place. */
        fun expand(
            text: String,
            now: Long = System.currentTimeMillis(),
            clipboard: String? = null,
            context: Context = Context(),
        ): String {
            val ctx = if (clipboard != null) context.copy(clipboard = clipboard) else context

            // Random first, so an alternative may itself contain a date or any
            // other token. It is the only variable whose value is more template.
            var out = RANDOM.replace(text) { pickRandom(it.groupValues[1]) }

            // Sums (#1550) next, so an alternative may hold one and nothing
            // later can leave a `{=` that looks like a variable.
            out = SnippetMath.expandAll(out)

            // Then {date...}, so a literal pattern can't be eaten by {date}.
            out = CUSTOM_DATE.replace(out) { match ->
                val shift = match.groupValues[1].toLongOrNull() ?: 0L
                val pattern = match.groupValues[4].ifEmpty { DEFAULT_DATE }
                val calendar = match.groupValues[3].lowercase()
                if (calendar.isEmpty()) {
                    format(pattern, shifted(now, shift, match.groupValues[2]))
                } else {
                    formatIn(calendar, pattern, now, shift, match.groupValues[2])
                }
            }
            // Lists before {cursor} is resolved, so they can tell whether the
            // snippet already chose where the caret goes.
            out = expandLists(out)
            // The Location tool's places (#350). Before the plain tokens so an
            // address can never be read as one.
            out = LOCATION.replace(out) { match -> ctx.location?.invoke(match.groupValues[1].ifEmpty { null }).orEmpty() }
            out = HOME_ASSISTANT.replace(out) { match ->
                ctx.homeAssistant?.invoke(match.groupValues[1], match.groupValues[2].ifEmpty { null }).orEmpty()
            }
            out = PLACE.replace(out) { match ->
                ctx.place?.invoke(match.groupValues[1].trim(), match.groupValues[2].ifEmpty { null }).orEmpty()
            }
            // {clip:clean:singleline} and {selection:snake}: the plain tokens
            // reshaped on the way in. Before the plain tokens, which would
            // otherwise never see the colon form at all.
            out = TextModifiers.TOKEN.replace(out) { match ->
                val source = if (match.groupValues[1] == "clip") ctx.clipboard else ctx.selection
                TextModifiers.apply(source.orEmpty(), match.groupValues[2])
            }
            val fmt: (String) -> String = { format(it, now) }
            for (variable in SnippetVariable.entries) {
                if (!out.contains(variable.token)) continue
                out = out.replace(variable.token, variable.value(fmt, ctx, now))
            }
            // Saved values (#1913) once everything else is worked out, so a
            // `{set:last={clip}}` keeps the clip and not the token.
            out = SnippetValueTokens.apply(out, ctx.values ?: SnippetValueTokens.NONE)
            // Last, so what the user typed is never read as a variable: an
            // answer of "{clip}" is those six characters, not the clipboard.
            ctx.answers?.let { out = fillAsks(out, it) }
            return out
        }

        /**
         * [text] with every `{bullets:N}` and `{list:N}` written out, one line
         * each, joined by newlines and with nothing after the last.
         *
         * The caret goes after the first bullet of the first list, unless the
         * snippet put a `{cursor}` of its own somewhere: that one wins, as it
         * would anywhere else.
         */
        private fun expandLists(text: String): String {
            if (!text.contains('{')) return text
            var caretPlaced = text.contains(SnippetVariable.CURSOR.token) || text.contains(CURSOR_MARKER)
            return LIST.replace(text) { match ->
                val count = (match.groupValues[2].toIntOrNull() ?: DEFAULT_LIST_LINES).coerceIn(1, MAX_LIST_LINES)
                val numbered = match.groupValues[1] == "list"
                buildString {
                    for (i in 1..count) {
                        if (i > 1) append('\n')
                        append(if (numbered) "$i. " else "• ")
                        if (!caretPlaced) {
                            append(CURSOR_MARKER)
                            caretPlaced = true
                        }
                    }
                }
            }
        }

        /**
         * Good morning, afternoon or evening at [now], in the language [tag]
         * names where this table has its words, otherwise in English.
         *
         * Morning runs from 04:00 to noon and afternoon to 18:00; the rest is
         * evening, since "good night" is a goodbye rather than a greeting.
         * A romanized keyboard (`hi-Latn`) gets English rather than words in
         * a script the keyboard does not type.
         */
        fun greeting(now: Long, tag: String?): String {
            val hour = java.util.Calendar.getInstance().apply { timeInMillis = now }
                .get(java.util.Calendar.HOUR_OF_DAY)
            val slot = when (hour) {
                in 4..11 -> 0
                in 12..17 -> 1
                else -> 2
            }
            val lower = tag?.lowercase(Locale.ROOT).orEmpty()
            val language = lower.substringBefore('-').substringBefore('_')
            val words = GREETINGS[if (language == "no") "nb" else language]
                ?.takeUnless { words -> isLatinOnly(lower) && words.any { !isLatinText(it) } }
                ?: GREETINGS.getValue("en")
            return words[slot]
        }

        private fun isLatinOnly(tag: String): Boolean =
            tag.split('-', '_').any { it == "latn" } || tag.endsWith("_rom")

        private fun isLatinText(text: String): Boolean = text.all { it.code < 0x250 }

        /** Morning, afternoon and evening, by language subtag. */
        private val GREETINGS: Map<String, List<String>> = mapOf(
            "en" to listOf("Good morning", "Good afternoon", "Good evening"),
            "es" to listOf("Buenos días", "Buenas tardes", "Buenas noches"),
            "fr" to listOf("Bonjour", "Bonjour", "Bonsoir"),
            "de" to listOf("Guten Morgen", "Guten Tag", "Guten Abend"),
            "it" to listOf("Buongiorno", "Buon pomeriggio", "Buonasera"),
            "pt" to listOf("Bom dia", "Boa tarde", "Boa noite"),
            "nl" to listOf("Goedemorgen", "Goedemiddag", "Goedenavond"),
            "sv" to listOf("God morgon", "God eftermiddag", "God kväll"),
            "da" to listOf("God morgen", "God eftermiddag", "God aften"),
            "nb" to listOf("God morgen", "God ettermiddag", "God kveld"),
            "fi" to listOf("Hyvää huomenta", "Hyvää iltapäivää", "Hyvää iltaa"),
            "pl" to listOf("Dzień dobry", "Dzień dobry", "Dobry wieczór"),
            "cs" to listOf("Dobré ráno", "Dobré odpoledne", "Dobrý večer"),
            "ro" to listOf("Bună dimineața", "Bună ziua", "Bună seara"),
            "hu" to listOf("Jó reggelt", "Jó napot", "Jó estét"),
            "tr" to listOf("Günaydın", "İyi günler", "İyi akşamlar"),
            "id" to listOf("Selamat pagi", "Selamat siang", "Selamat malam"),
            "ms" to listOf("Selamat pagi", "Selamat petang", "Selamat malam"),
            "vi" to listOf("Chào buổi sáng", "Chào buổi chiều", "Chào buổi tối"),
            "ru" to listOf("Доброе утро", "Добрый день", "Добрый вечер"),
            "uk" to listOf("Доброго ранку", "Добрий день", "Добрий вечір"),
            "el" to listOf("Καλημέρα", "Καλησπέρα", "Καλησπέρα"),
            "he" to listOf("בוקר טוב", "צהריים טובים", "ערב טוב"),
            "ar" to listOf("صباح الخير", "مساء الخير", "مساء الخير"),
            "bn" to listOf("সুপ্রভাত", "শুভ অপরাহ্ন", "শুভ সন্ধ্যা"),
            "hi" to listOf("सुप्रभात", "शुभ दोपहर", "शुभ संध्या"),
            "th" to listOf("สวัสดีตอนเช้า", "สวัสดีตอนบ่าย", "สวัสดีตอนเย็น"),
            "ja" to listOf("おはようございます", "こんにちは", "こんばんは"),
            "ko" to listOf("좋은 아침이에요", "안녕하세요", "좋은 저녁이에요"),
            "zh" to listOf("早上好", "下午好", "晚上好"),
        )

        // ---- fill-in fields --------------------------------------------

        /**
         * `{ask:Name}` or `{ask:Name:default}`.
         *
         * The keyword in any case, because a snippet whose trigger was shouted
         * is upper-cased whole before the keyboard looks for its fields. The
         * name stops at the first colon, so the default may hold colons of its
         * own (`{ask:Time:9:30}`), and neither may hold a brace or a newline.
         */
        private val ASK by lazy { Regex("""\{(?i:ask):([^}:\n]{1,40})(?::([^}\n]{0,200}))?\}""") }

        /** Most fields one snippet asks for; past this the tokens stay as typed. */
        const val MAX_ASKS = 12

        /**
         * The fields [text] asks for, in the order they first appear, each
         * once: the same name used twice, in any case, is one question. The
         * first default given for a name is the one used.
         */
        fun asks(text: String): List<SnippetAsk> {
            if (!text.contains('{')) return emptyList()
            val out = ArrayList<SnippetAsk>()
            val seen = HashSet<String>()
            for (match in ASK.findAll(text)) {
                val name = match.groupValues[1].trim()
                if (name.isEmpty() || !seen.add(name.lowercase(Locale.ROOT))) continue
                out += SnippetAsk(name, match.groupValues[2])
                if (out.size >= MAX_ASKS) break
            }
            return out
        }

        /** True when [text] has at least one fill-in field. */
        fun hasAsks(text: String): Boolean = text.contains('{') && asks(text).isNotEmpty()

        /** Where the fill-in field that opens at [at] in [text] ends, or null when none opens there. */
        internal fun askEndAt(text: String, at: Int): Int? =
            if (text.startsWith("{", at)) ASK.matchAt(text, at)?.range?.last?.plus(1) else null

        /**
         * [text] with every fill-in field replaced by its answer from
         * [answers], looked up by name in any case; a field with no answer, or
         * a blank one, gets its default, and one with neither becomes nothing.
         *
         * One pass, so an answer that itself looks like a field is inserted as
         * the user typed it rather than asked about again.
         */
        fun fillAsks(text: String, answers: Map<String, String>): String {
            if (!text.contains('{')) return text
            val byName = answers.entries.associate { (k, v) -> k.trim().lowercase(Locale.ROOT) to v }
            val known = asks(text).mapTo(HashSet()) { it.name.lowercase(Locale.ROOT) }
            val answer = { match: MatchResult ->
                val key = match.groupValues[1].trim().lowercase(Locale.ROOT)
                // Past [MAX_ASKS] nothing was asked, so nothing is filled.
                if (key !in known) match.value else byName[key]?.takeIf { it.isNotEmpty() } ?: match.groupValues[2]
            }
            // A sum that reads a field first (#1913), so the answer goes in as
            // a number and never as part of the sum: `{= {ask:Amount} * 2}`.
            val summed = SnippetMath.expandAnswered(text) { field -> ASK.matchEntire(field)?.let(answer) }
            return ASK.replace(summed, answer)
        }

        /**
         * [expanded] with its fields filled, the caret still where the
         * `{cursor}` marker put it: an answer longer or shorter than its token
         * moves everything after it.
         */
        fun fillAsks(expanded: Expanded, answers: Map<String, String>): Expanded {
            val at = expanded.cursorOffset.coerceIn(0, expanded.text.length)
            val marked = expanded.text.substring(0, at) + CURSOR_MARKER + expanded.text.substring(at)
            val filled = fillAsks(marked, answers)
            val index = filled.indexOf(CURSOR_MARKER)
            if (index < 0) return Expanded(filled, filled.length)
            return Expanded(filled.replace(CURSOR_MARKER, ""), index)
        }

        // ---- pictures ---------------------------------------------------

        /** The pictures' folder, under the app's files directory. */
        const val IMAGES_DIR = "snippets/images"

        /** [IMAGES_DIR] relative to the snippets file's own folder. */
        private const val IMAGES_DIR_NAME = "images"

        /** Largest picture a snippet may carry. A sticker or a screenshot, not a film. */
        const val MAX_IMAGE_BYTES = 8 * 1024 * 1024

        /** How long an unused picture is kept, for the undo of a delete. See [pruneImages]. */
        private const val IMAGE_GRACE_MS = 24L * 60 * 60 * 1000

        /** File names this app gives pictures: no separators, no leading dot. */
        private val IMAGE_NAME by lazy { Regex("""[A-Za-z0-9_-]{1,64}\.(png|jpe?g|gif|webp)""", RegexOption.IGNORE_CASE) }

        /** True when [name] is a picture name this app could have made. */
        fun isImageName(name: String?): Boolean = name != null && IMAGE_NAME.matches(name)

        /**
         * The name a file that is not a picture is kept under: `f_`, twelve
         * hex digits, `_`, then the name it had, which is the name the app it
         * is sent to sees. Letters of any script, never a separator.
         */
        private val FILE_NAME by lazy { Regex("""f_[0-9a-f]{12}_[\p{L}\p{M}\p{N} ._()-]{1,200}""") }
        private const val FILE_PREFIX_CHARS = 15
        private const val FILE_STEM_BYTES = 160
        private const val FILE_EXTENSION_CHARS = 10

        /** True when [name] is a file snippet's file rather than a picture. */
        fun isFileName(name: String?): Boolean = name != null && FILE_NAME.matches(name)

        /** True when [name] is one this app could have given a snippet's picture or file. */
        fun isStoredName(name: String?): Boolean = isImageName(name) || isFileName(name)

        /** The name the file kept as [stored] had when it was picked. */
        fun fileNameOf(stored: String): String = if (isFileName(stored)) stored.drop(FILE_PREFIX_CHARS) else stored

        /** A fresh name to keep the picked file [original] under; [fileNameOf] gives its own name back. */
        fun newFileName(original: String): String {
            val clean = original.map { c ->
                val mark = when (Character.getType(c).toByte()) {
                    Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK -> true
                    else -> false
                }
                if (c.isLetterOrDigit() || mark || c in " ._()-") c else '_'
            }.joinToString("").trim()
            val dot = clean.lastIndexOf('.')
            val extension = if (dot >= 0) clean.substring(dot + 1).take(FILE_EXTENSION_CHARS) else ""
            var stem = if (dot >= 0) clean.substring(0, dot) else clean
            while (stem.toByteArray(Charsets.UTF_8).size > FILE_STEM_BYTES) stem = stem.dropLast(1)
            val name = stem.ifBlank { "file" } + if (extension.isEmpty()) "" else ".$extension"
            return "f_" + java.util.UUID.randomUUID().toString().replace("-", "").take(FILE_PREFIX_CHARS - 3) + "_" + name
        }

        /** The picture or file [name] names under [filesDir], or null when the name is not one of ours. */
        fun imageFile(filesDir: File, name: String?): File? =
            if (isStoredName(name)) File(File(filesDir, IMAGES_DIR), name!!) else null

        /**
         * The picture files [snippets] use, read from [filesDir] by name, for an
         * export to carry ([SnippetFile.encode]). Missing files are left out.
         */
        fun imageBytes(filesDir: File, snippets: List<Snippet>): Map<String, ByteArray> {
            val out = LinkedHashMap<String, ByteArray>()
            for (name in snippets.mapNotNull { it.image }.distinct()) {
                val file = imageFile(filesDir, name)?.takeIf { it.isFile && it.length() <= MAX_IMAGE_BYTES } ?: continue
                runCatching { file.readBytes() }.getOrNull()?.let { out[name] = it }
            }
            return out
        }

        /** The MIME type a picture name's extension says, image/png when unsure. */
        fun imageMime(name: String): String = when (name.substringAfterLast('.').lowercase(Locale.ROOT)) {
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            else -> "image/png"
        }

        /**
         * A fresh picture name with [mime]'s extension, or one sniffed from
         * the file's first bytes ([head]) when the MIME type says nothing.
         */
        fun newImageName(mime: String?, head: ByteArray = ByteArray(0)): String {
            val ext = extensionFor(mime) ?: sniffExtension(head) ?: "png"
            return "s_" + java.util.UUID.randomUUID().toString().replace("-", "") + "." + ext
        }

        private fun extensionFor(mime: String?): String? = when (mime?.lowercase(Locale.ROOT)) {
            "image/png" -> "png"
            "image/jpeg", "image/jpg" -> "jpg"
            "image/gif" -> "gif"
            "image/webp" -> "webp"
            else -> null
        }

        /** The extension the magic bytes in [head] say, or null. */
        fun sniffExtension(head: ByteArray): String? {
            fun at(i: Int) = head.getOrNull(i)?.toInt()?.and(0xFF) ?: -1
            return when {
                at(0) == 0x89 && at(1) == 0x50 && at(2) == 0x4E && at(3) == 0x47 -> "png"
                at(0) == 0xFF && at(1) == 0xD8 -> "jpg"
                at(0) == 'G'.code && at(1) == 'I'.code && at(2) == 'F'.code -> "gif"
                at(0) == 'R'.code && at(1) == 'I'.code && at(8) == 'W'.code && at(9) == 'E'.code -> "webp"
                else -> null
            }
        }

        /**
         * [now] moved by [amount] of [unit]: a bare number is seconds, as it
         * always was, and a letter names a calendar unit (#1439), so
         * `{date-1M:MMMM}` is last month's name whatever its length in days.
         */
        private fun shifted(now: Long, amount: Long, unit: String): Long {
            val field = when (unit) {
                "m" -> Calendar.MINUTE
                "h" -> Calendar.HOUR_OF_DAY
                "d" -> Calendar.DAY_OF_MONTH
                "w" -> Calendar.WEEK_OF_YEAR
                "M" -> Calendar.MONTH
                "y" -> Calendar.YEAR
                else -> return now + amount * 1000L
            }
            return Calendar.getInstance().apply {
                timeInMillis = now
                add(field, amount.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt())
            }.timeInMillis
        }

        private fun format(pattern: String, at: Long): String =
            runCatching { SimpleDateFormat(pattern, Locale.getDefault()).format(Date(at)) }
                .getOrDefault("")

        /**
         * [pattern] for [now] moved by [amount] of [unit], in [calendar]: an
         * ICU calendar type such as `islamic-umalqura`, `persian` or `hebrew`,
         * or an alias. The shift counts in that calendar, so
         * `{date+1M@hijri:MMMM}` is next Hijri month. The pattern letters are
         * the same; `y` is the year and `MMMM` the month's name in that
         * calendar. An unknown calendar expands to nothing, like a bad pattern.
         */
        private fun formatIn(calendar: String, pattern: String, now: Long, amount: Long, unit: String): String =
            runCatching {
                val type = CALENDAR_ALIASES[calendar] ?: calendar
                val known = android.icu.util.Calendar.getKeywordValuesForLocale(
                    "calendar",
                    android.icu.util.ULocale.ROOT,
                    false,
                )
                if (type !in known) return@runCatching ""
                val locale = android.icu.util.ULocale.forLocale(Locale.getDefault()).setKeywordValue("calendar", type)
                val cal = android.icu.util.Calendar.getInstance(locale)
                cal.timeInMillis = now
                val field = when (unit) {
                    "m" -> android.icu.util.Calendar.MINUTE
                    "h" -> android.icu.util.Calendar.HOUR_OF_DAY
                    "d" -> android.icu.util.Calendar.DAY_OF_MONTH
                    "w" -> android.icu.util.Calendar.WEEK_OF_YEAR
                    "M" -> android.icu.util.Calendar.MONTH
                    "y" -> android.icu.util.Calendar.YEAR
                    else -> null
                }
                if (field != null) {
                    cal.add(field, amount.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt())
                } else {
                    cal.timeInMillis = now + amount * 1000L
                }
                val formatter = android.icu.text.SimpleDateFormat(pattern, locale)
                formatter.calendar = android.icu.util.Calendar.getInstance(locale)
                formatter.format(Date(cal.timeInMillis))
            }.getOrDefault("")

        /**
         * One of the pipe-separated alternatives in [body], or the whole of it
         * when there is only one.
         *
         * `\|` is a literal pipe, so an alternative may contain one.
         */
        private fun pickRandom(body: String): String {
            val parts = ArrayList<String>()
            val current = StringBuilder()
            var i = 0
            while (i < body.length) {
                val c = body[i]
                when {
                    c == '\\' && body.getOrNull(i + 1) == '|' -> {
                        current.append('|')
                        i += 2
                    }
                    c == '|' -> {
                        parts.add(current.toString())
                        current.setLength(0)
                        i++
                    }
                    else -> {
                        current.append(c)
                        i++
                    }
                }
            }
            parts.add(current.toString())
            return parts.random()
        }

        /** Expands, then strips the cursor marker and reports its offset. */
        fun expandWithCursor(
            text: String,
            now: Long = System.currentTimeMillis(),
            context: Context = Context(),
            casing: TriggerCasing = TriggerCasing.NONE,
        ): Expanded {
            // One expansion's writes to saved values (#1913) wait for the text
            // it comes out as to be typed.
            val run = context.values?.begin()
            val ctx = if (run != null) context.copy(values = run) else context
            // Re-cased before the marker is located, not after: a case mapping
            // may change a string's length (ß uppercases to SS), and the marker
            // is a private-use code point that no mapping touches.
            val expanded = casing.apply(expand(text, now, context = ctx))
            run?.done(expanded)
            val index = expanded.indexOf(CURSOR_MARKER)
            if (index < 0) return Expanded(expanded, expanded.length)
            return Expanded(expanded.replace(CURSOR_MARKER, ""), index)
        }

        /**
         * How [snippet] should be re-cased given that its trigger was actually
         * typed as [typed].
         *
         * Matches Espanso's `propagate_case` rule: an all-caps trigger gives an
         * all-caps expansion, a leading capital gives the snippet's own
         * [Snippet.uppercaseStyle], and anything else is left alone. Only the
         * letters count, so a trigger's punctuation is ignored and `:Omw` reads
         * as capitalized.
         */
        fun casingFor(snippet: Snippet, typed: String): TriggerCasing {
            if (!snippet.propagateCase) return TriggerCasing.NONE
            val letters = typed.filter(Char::isLetter)
            if (letters.isEmpty()) return TriggerCasing.NONE
            if (letters.length > 1 && letters.all(Char::isUpperCase)) return TriggerCasing.UPPER
            if (!letters[0].isUpperCase()) return TriggerCasing.NONE
            return when (snippet.uppercaseStyle) {
                UppercaseStyle.UPPERCASE -> TriggerCasing.UPPER
                UppercaseStyle.CAPITALIZE_WORDS -> TriggerCasing.CAPITALIZE_WORDS
                UppercaseStyle.CAPITALIZE -> TriggerCasing.CAPITALIZE
            }
        }
    }
}

/** What [SnippetStore.casingFor] decided a typed trigger asks for. */
enum class TriggerCasing {
    NONE,
    UPPER,
    CAPITALIZE,
    CAPITALIZE_WORDS;

    fun apply(text: String): String {
        val locale = Locale.getDefault()
        return when (this) {
            NONE -> text
            UPPER -> text.uppercase(locale)
            CAPITALIZE -> capitalize(text, locale, everyWord = false)
            CAPITALIZE_WORDS -> capitalize(text, locale, everyWord = true)
        }
    }

    /**
     * Upper-cases the first letter, and every word's first letter when
     * [everyWord]. The rest of the text is left exactly as the snippet wrote it:
     * a snippet that deliberately contains an acronym keeps it.
     */
    private fun capitalize(text: String, locale: Locale, everyWord: Boolean): String {
        val out = StringBuilder(text.length)
        var atStart = true
        for (i in text.indices) {
            val c = text[i]
            if (atStart && c.isLetter()) {
                out.append(c.uppercase(locale))
                atStart = false
                if (!everyWord) {
                    // Indexed against the source, not the builder: an uppercase
                    // mapping may be longer than what it replaced (ß gives SS),
                    // so the builder's length is not a position in [text].
                    out.append(text, i + 1, text.length)
                    return out.toString()
                }
                continue
            }
            out.append(c)
            if (everyWord && !c.isLetterOrDigit() && c != '\'') atStart = true
        }
        return out.toString()
    }
}

/**
 * The template variables a snippet may contain. Kept as an enum so the
 * expander and the settings screen's reference table can never drift apart.
 *
 * The variables that take an argument are handled separately in
 * [SnippetStore.expand] rather than listed here: `{date:pattern}` with any
 * SimpleDateFormat pattern and an optional seconds offset
 * (`{date+86400:dd/MM/yy}` is tomorrow), `{random:one|two|three}`, which
 * picks one alternative per insertion, and `{bullets:N}` / `{list:N}`, which
 * write N bulleted or numbered lines with the caret in the first.
 */
enum class SnippetVariable(
    val token: String,
    /** What the settings screen shows next to the token. */
    @StringRes val descriptionRes: Int,
) {
    DATE("{date}", R.string.core_content_snippet_var_date_info),
    TIME("{time}", R.string.core_content_snippet_var_time_info),
    TIME12("{time12}", R.string.core_content_snippet_var_time12_info),
    DATETIME("{datetime}", R.string.core_content_snippet_var_datetime_info),
    ISODATE("{isodate}", R.string.core_content_snippet_var_isodate_info),
    ISOTIME("{isotime}", R.string.core_content_snippet_var_isotime_info),
    WEEKDAY("{weekday}", R.string.core_content_snippet_var_weekday_info),
    DAY("{day}", R.string.core_content_snippet_var_day_info),
    MONTH("{month}", R.string.core_content_snippet_var_month_info),
    YEAR("{year}", R.string.core_content_snippet_var_year_info),
    TIMEZONE("{timezone}", R.string.core_content_snippet_var_timezone_info),
    TIMESTAMP("{timestamp}", R.string.core_content_snippet_var_timestamp_info),
    CLIP("{clip}", R.string.core_content_snippet_var_clip_info),
    SELECTION("{selection}", R.string.core_content_snippet_var_selection_info),
    APP("{app}", R.string.core_content_snippet_var_app_info),
    PACKAGE("{package}", R.string.core_content_snippet_var_package_info),
    UUID("{uuid}", R.string.core_content_snippet_var_uuid_info),
    GREETING("{greeting}", R.string.core_content_snippet_var_greeting_info),
    BATTERY("{battery}", R.string.core_content_snippet_var_battery_info),
    LANGUAGE("{language}", R.string.core_content_snippet_var_language_info),
    TAB("{tab}", R.string.core_content_snippet_var_tab_info),
    CURSOR("{cursor}", R.string.core_content_snippet_var_cursor_info);

    internal fun value(
        fmt: (String) -> String,
        context: SnippetStore.Companion.Context,
        now: Long,
    ): String = when (this) {
        DATE -> fmt("d MMM yyyy")
        TIME -> fmt("HH:mm")
        TIME12 -> fmt("h:mm a")
        DATETIME -> fmt("d MMM yyyy HH:mm")
        ISODATE -> fmt("yyyy-MM-dd")
        ISOTIME -> fmt("yyyy-MM-dd'T'HH:mm:ssXXX")
        WEEKDAY -> fmt("EEEE")
        DAY -> fmt("d")
        MONTH -> fmt("MMMM")
        YEAR -> fmt("yyyy")
        TIMEZONE -> fmt("zzzz")
        TIMESTAMP -> (now / 1000).toString()
        CLIP -> context.clipboard.orEmpty()
        SELECTION -> context.selection.orEmpty()
        APP -> context.appName.orEmpty()
        PACKAGE -> context.packageName.orEmpty()
        UUID -> java.util.UUID.randomUUID().toString()
        GREETING -> SnippetStore.greeting(now, context.languageTag)
        BATTERY -> context.battery?.invoke()?.takeIf { it in 0..100 }?.let { "$it%" }.orEmpty()
        LANGUAGE -> context.language.orEmpty()
        TAB -> "\t"
        CURSOR -> SnippetStore.CURSOR_MARKER
    }
}
